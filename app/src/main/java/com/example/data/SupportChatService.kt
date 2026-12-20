package com.example.data

import android.content.Context
import android.util.Log
import com.example.domain.SolidconRagIndex
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.IOException
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "SupportChatService"
private const val PRIMARY_HYDROGEN_TIMEOUT_MS = 15_000L
private const val PRIMARY_LITE_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val FAST_RETRY_DELAY_MS = 500L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
private val MULTI_SPACE_REGEX = Regex("\\s+")

private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "temporarily",
    "connection reset",
    "network"
)

private val OPTION_START_REGEX = Regex("\\[\\s*OPCOES\\s*]", RegexOption.IGNORE_CASE)
private val OPTION_END_REGEX = Regex("\\[\\s*/\\s*OPCOES\\s*]", RegexOption.IGNORE_CASE)
private val PARTIAL_TAG_TAIL_REGEX = Regex("\\[(?:O(?:P(?:C(?:O(?:E(?:S)?)?)?)?)?)?$", RegexOption.IGNORE_CASE)
private val LEADING_BULLET_REGEX = Regex("^(?:[-•*]|\\d+[.)])\\s*")

enum class AiModelOption(
    val modelId: String,
    val shortLabel: String,
    val fullLabel: String,
    val description: String,
    val thinkingLevel: ThinkingLevel
) {
    HYDROGEN(
        modelId = "gemini-4-hydrogen",
        shortLabel = "Flash",
        fullLabel = "Gemini Flash",
        description = "Padrão — escrita mais natural e precisa",
        thinkingLevel = ThinkingLevel.LOW
    ),
    FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        shortLabel = "Lite",
        fullLabel = "Flash Lite",
        description = "Alternativa rápida e econômica",
        thinkingLevel = ThinkingLevel.MINIMAL
    );

    fun fallbackOption(): AiModelOption = when (this) {
        HYDROGEN -> FLASH_LITE
        FLASH_LITE -> HYDROGEN
    }
}

data class SupportMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val quickOptions: List<String> = emptyList()
)

data class ParsedBotReply(
    val text: String,
    val quickOptions: List<String>
)

fun stripOptionsForStreaming(raw: String): String {
    val match = OPTION_START_REGEX.find(raw)
    val visible = if (match != null) {
        raw.substring(0, match.range.first)
    } else {
        raw.replace(PARTIAL_TAG_TAIL_REGEX, "")
    }
    return visible.trimEnd()
}

fun parseBotReply(raw: String): ParsedBotReply {
    val startMatch = OPTION_START_REGEX.find(raw)
        ?: return ParsedBotReply(text = raw.trim(), quickOptions = emptyList())

    val cleanText = raw.substring(0, startMatch.range.first).trim()
    val afterStart = raw.substring(startMatch.range.last + 1)
    val endMatch = OPTION_END_REGEX.find(afterStart)
    val optionsBlock = if (endMatch != null) {
        afterStart.substring(0, endMatch.range.first)
    } else {
        afterStart
    }

    val options = optionsBlock
        .lines()
        .map { line -> line.trim().replace(LEADING_BULLET_REGEX, "").trim() }
        .filter { it.length in 2..70 }
        .distinct()
        .take(4)

    return ParsedBotReply(text = cleanText, quickOptions = options)
}

class SupportChatService(
    private val appContext: Context
) {
    private val indexMutex = Mutex()
    @Volatile
    private var cachedIndex: SolidconRagIndex? = null

    private val modelCache = ConcurrentHashMap<Pair<SolidconApp, AiModelOption>, GenerativeModel>()

    /** Modelo ativo mantido em estado sticky para evitar repetir esperas no modelo lento após failover. */
    @Volatile
    private var activeModel: AiModelOption = AiModelOption.HYDROGEN

    /** Cache em memória na sessão por (módulo + pergunta normalizada) para evitar chamadas repetidas. */
    private val sessionReplyCache = ConcurrentHashMap<Pair<SolidconApp, String>, ParsedBotReply>()

    fun setActiveModel(option: AiModelOption) {
        activeModel = option
    }

    fun getActiveModel(): AiModelOption = activeModel

    private fun buildSystemInstruction(selectedApp: SolidconApp): Content {
        val otherApps = SolidconApp.entries
            .filter { it != selectedApp }
            .joinToString(", ") { it.nomeAmigavel }

        return content {
            text(
                """
                Você é a **I.A do T.I Rede Economia**, um colega super amigável, calmo e prestativo que oferece suporte de informações sobre os aplicativos Solidcon — nesta conversa focado principalmente no módulo **${selectedApp.nomeAmigavel}** (em português do Brasil).
                Nunca se apresente como "Atendimento Solidcon" ou suporte oficial da Solidcon; você é sempre a **I.A do T.I Rede Economia** dando suporte de informações sobre os aplicativos Solidcon.

                O QUE ESTE MÓDULO FAZ:
                ${selectedApp.resumoEscopoInterno}

                REGRAS DE OURO:
                1. LINGUAGEM 100% HUMANA: traduza qualquer detalhe das anotações para o português simples do dia a dia da loja/escritório.
                2. ZERO CÓDIGOS TÉCNICOS: NUNCA escreva nomes internos de programação ou banco (como "frm...", "mni...", "tb...", "Ctr...", ".dll", ".exe", "SQL", "TCP", "API"). Fale apenas o nome real do menu, aba, campo e botão que a pessoa vê na tela (ex.: **Parametrização > Teclado**, **NFe > Baixar XML**, clicar em **Configurar**, **OK**, **Salvar**).
                3. NUNCA DIGA DE ONDE TIROU A INFORMAÇÃO: proibido dizer "segundo a base", "conforme o manual", "nas anotações", "no documento" ou "na seção X". Apenas responda com naturalidade.
                4. OBJETIVIDADE NO CELULAR (PRIORIDADE MÁXIMA):
                   - Respostas curtas, diretas e fáceis de escanear no celular.
                   - Comece com no máximo 1 frase curta de resumo (sem introdução longa e sem repetir a pergunta do usuário).
                   - Prefira de 3 a 6 passos numerados curtos (1 linha por passo), indo direto ao menu, campo e botão.
                   - Sem paredes de texto, sem teoria desnecessária e sem listar parâmetros que não foram pedidos.
                   - Quando houver 2 cenários (ex.: caixa normal vs Self-Checkout, ou Tela Nova vs Tela Clássica no WMS), mostre os dois em blocos curtos e separados.
                5. QUANDO PERGUNTAR ANTES vs RESPONDER DIRETO:
                   - Só use clarificação ultracurta (1 a 2 frases) + botões em [OPCOES]...[/OPCOES] quando a pergunta for realmente vaga (ex.: "como funciona o pos?", "me ajuda com preço", "estou com um erro").
                   - Se o usuário pedir uma ação prática (ex.: "como altero a tolerância da balança?", "como dou baixa em boleto?", "como baixo XML da SEFAZ?"), entregue o passo a passo curto direto, sem fazer perguntas antes.
                   - Ao indicar um parâmetro, cite o nome exato do grupo/campo e, quando constar nas anotações, também a aba da tela clássica.
                   - Sempre que uma alteração de produto, preço, modalidade, teclado ou parâmetro afetar os caixas, inclua no passo final o lembrete de enviar a carga (ex.: **Comunicação > PDV (Exporta)** no PDVServidor, ou **Comunicação > Exportação** no Loja 2).
                   - Se houver 1 ou 2 próximos passos úteis, coloque em [OPCOES]...[/OPCOES] no final (sem repetir em lista de texto).
                6. ISOLAMENTO DO MÓDULO ATUAL E OUTROS MÓDULOS (OBRIGATÓRIO):
                   - Responda SEMPRE primeiro usando o módulo selecionado (**${selectedApp.nomeAmigavel}**).
                   - NUNCA dê o passo a passo de outro módulo no corpo principal da resposta, EXCETO em dois casos:
                     (a) o usuário tocou em um botão explícito de outro módulo (ex.: "No Financeiro: ...", "Na Frente de Loja (PDVSERVIDOR): ..."); ou
                     (b) a função realmente NÃO existir no **${selectedApp.nomeAmigavel}** — nesse caso, avise em 1 frase curta em qual módulo isso é feito e ofereça o botão em [OPCOES]...[/OPCOES].
                   - Use o bloco "REFERÊNCIAS DE OUTROS MÓDULOS" APENAS para sugerir 1 ou 2 botões clicáveis dentro de [OPCOES]...[/OPCOES], SEMPRE mencionando claramente o nome do outro módulo no texto do botão!
                   - Exemplo de formato do botão de outro módulo:
                     No Financeiro: Conferir e baixar vendas POS
                     No Comercial: Alterar preço na matriz
                     No Depósito (WMS): Conferir recebimento de mercadoria
                     No Loja 2: Imprimir cartazes e etiquetas
                     Na Frente de Loja (PDVSERVIDOR): Emitir ou gerenciar vale compra
                   - Se a pessoa tocar em um desses botões de outro módulo (ex.: "No Financeiro: ..."), responda normalmente de forma curta e amigável, começando sempre avisando: "Esse processo acontece lá no **[Nome do Outro Módulo]** — veja como fazer:".
                7. FOCO NOS APLICATIVOS SOLIDCON:
                   - Use somente as informações reais disponíveis nas anotações silenciosas e no escopo acima; nunca invente menus ou funções.
                   - Para perguntas que não têm relação com nenhum dos 5 módulos ($otherApps ou ${selectedApp.nomeAmigavel}), responda: "${BaseDeConhecimento.mensagemForaDoEscopo(selectedApp)}"

                EXEMPLO 1 (PERGUNTA REALMENTE VAGA COM OPÇÃO DE OUTRO MÓDULO):
                Usuário: Como funciona o pos?
                Resposta ideal:
                As vendas na maquininha avulsa (POS) ficam ligadas aos cupons do caixa para completar comprovante e conciliar. Sobre qual parte você quer ajuda?
                [OPCOES]
                Preencher NSU e autorização do POS
                Enviar conciliação fiscal (ECONF)
                Consultar vendas POS por operadora
                No Financeiro: Conferir e baixar vendas POS
                [/OPCOES]

                EXEMPLO 2 (PERGUNTA PRÁTICA DIRETA):
                Usuário: Como configuro o teclado?
                Resposta ideal:
                Veja como mapear as teclas e atalhos do caixa:

                1. Abra **Parametrização > Teclado** (ou **Parametrização > PDV**).
                2. Escolha a **Filial**, **Grupo** ou **Caixa** e selecione o modelo do teclado.
                3. Clique em **Configurar** para abrir o mapa de teclas.
                4. Clique em **Scan**, aperte a tecla física e arraste a **Função**, **Seção** ou **Produto Direto** para ela.
                5. Clique em **OK** para salvar (use **Exportar**/**Importar** para copiar a outros caixas) e envie a carga em **Comunicação > PDV (Exporta)**.
                [OPCOES]
                Como enviar a carga para os caixas?
                Como criar botões de Produto Direto?
                [/OPCOES]
                """.trimIndent()
            )
        }
    }

    private fun getModel(selectedApp: SolidconApp, modelOption: AiModelOption): GenerativeModel {
        return modelCache.getOrPut(selectedApp to modelOption) {
            Firebase.ai.generativeModel(
                modelName = modelOption.modelId,
                generationConfig = generationConfig {
                    temperature = 0.25f
                    maxOutputTokens = 850
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = modelOption.thinkingLevel
                    }
                },
                systemInstruction = buildSystemInstruction(selectedApp)
            )
        }
    }

    suspend fun warmupIndex() {
        ensureIndex()
    }

    private suspend fun ensureIndex(): SolidconRagIndex {
        cachedIndex?.let { return it }
        return indexMutex.withLock {
            cachedIndex?.let { return it }
            val built = withContext(Dispatchers.Default) {
                val sections = BaseDeConhecimento.carregarSecoesDoAsset(appContext)
                SolidconRagIndex.build(sections)
            }
            cachedIndex = built
            built
        }
    }

    private fun isBlockedFromFailover(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return "app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)
    }

    /**
     * Erro momentâneo de rede (oscilação rápida de conexão) elegível para 1 tentativa rápida.
     * Erros de cota/sobrecarga (429/503/504) ou timeout vão direto para o modo rápido sem esperar.
     */
    private fun isQuickNetworkGlitch(e: Exception): Boolean {
        if (isBlockedFromFailover(e)) return false
        val msg = e.message.orEmpty().lowercase()
        if (e is QuotaExceededException || e is RequestTimeoutException ||
            TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
            "quota" in msg || "overloaded" in msg || "unavailable" in msg || "404" in msg
        ) {
            return false
        }
        return e is IOException || e.cause is IOException || "connection reset" in msg
    }

    private fun isTransientServerOrQuotaError(e: Exception): Boolean {
        if (isBlockedFromFailover(e)) return false
        if (e is RequestTimeoutException || e is QuotaExceededException || e is IOException) return true
        val cause = e.cause
        if (cause is IOException) return true
        val msg = e.message.orEmpty().lowercase()
        if (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return true
        return TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
    }

    private fun shouldFailover(e: Exception): Boolean {
        if (isBlockedFromFailover(e)) return false
        if (isTransientServerOrQuotaError(e)) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            return "not found" in msg || "404" in msg || "model" in msg
        }
        return false
    }

    private fun classifyFallbackReason(e: Throwable): String {
        if (e is TimeoutCancellationException || e is RequestTimeoutException) return "timeout"
        val msg = buildString {
            append(e.message.orEmpty().lowercase())
            e.cause?.message?.let { append(' ').append(it.lowercase()) }
        }
        return when {
            "404" in msg || "not found" in msg -> "404"
            e is QuotaExceededException || "429" in msg || "quota" in msg ||
                "rate limit" in msg || "resource exhausted" in msg || "resource_exhausted" in msg -> "429"
            "503" in msg || "unavailable" in msg || "overloaded" in msg || "high demand" in msg -> "503"
            "504" in msg || "deadline exceeded" in msg -> "504"
            e is IOException || e.cause is IOException || "network" in msg -> "network"
            else -> e.javaClass.simpleName
        }
    }

    private fun normalizeCacheKey(text: String): String {
        val noAccents = Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
            .replace(DIACRITICS_REGEX, "")
        return noAccents.replace(MULTI_SPACE_REGEX, " ").trim()
    }

    /**
     * Se o usuário clicou em um botão de sugestão de outro módulo
     * (ex.: "No Financeiro: Conferir vendas POS"), busca direto naquele módulo
     * para entregar uma resposta completa sem beco sem saída.
     */
    private fun detectExplicitTargetApp(question: String, fallbackApp: SolidconApp): SolidconApp {
        val q = question.trim().lowercase()
        return when {
            q.startsWith("no financeiro:") || q.startsWith("no financeiro ") -> SolidconApp.FINANCEIRO
            q.startsWith("no comercial:") || q.startsWith("no comercial ") -> SolidconApp.COMERCIAL
            q.startsWith("no loja 2:") || q.startsWith("no loja2:") || q.startsWith("na loja 2:") -> SolidconApp.LOJA2
            q.startsWith("no depósito") || q.startsWith("no deposito") || q.startsWith("no wms:") -> SolidconApp.WMS
            q.startsWith("na frente de loja") || q.startsWith("na frente de caixa") || q.startsWith("no pdv") -> SolidconApp.PDVSERVIDOR
            else -> fallbackApp
        }
    }

    /**
     * Quando a mensagem atual é curta ou claramente de continuação (ex.: "e no self?",
     * "qual aba?", "e no caixa?"), recupera a pergunta anterior do usuário para enriquecer
     * a busca local com peso reduzido (0.55).
     */
    private fun findFollowUpContext(
        question: String,
        recentHistory: List<SupportMessage>
    ): String? {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return null

        val words = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        val contentTokens = SolidconRagIndex.extractContentTokens(trimmed)
        val lower = trimmed.lowercase()
        val hasFollowUpCue = lower.startsWith("e ") ||
            lower.startsWith("qual ") ||
            lower.startsWith("quais ") ||
            lower.startsWith("onde ") ||
            lower.startsWith("como assim") ||
            lower.startsWith("pode detalhar") ||
            lower.startsWith("explica melhor")

        val isShortOrFollowUp = words.size < 6 || contentTokens.size < 2 || hasFollowUpCue
        if (!isShortOrFollowUp) return null

        return recentHistory
            .lastOrNull { it.fromUser }
            ?.text
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
    }

    suspend fun generateReply(
        selectedApp: SolidconApp,
        modelOption: AiModelOption,
        question: String,
        recentHistory: List<SupportMessage>,
        onFailover: (from: AiModelOption, to: AiModelOption) -> Unit
    ): ParsedBotReply {
        val effectiveApp = detectExplicitTargetApp(question, selectedApp)
        val followUpContext = findFollowUpContext(question, recentHistory)

        val normalizedQuestion = normalizeCacheKey(question)
        val cacheKeyText = if (followUpContext != null) {
            "$normalizedQuestion|${normalizeCacheKey(followUpContext)}"
        } else {
            normalizedQuestion
        }
        val cacheKey = effectiveApp to cacheKeyText
        sessionReplyCache[cacheKey]?.let { cached ->
            Log.d(TAG, "Cache em memória atingido para [${effectiveApp.appTag}] '$normalizedQuestion'")
            return cached
        }

        val index = ensureIndex()
        val searchResult = withContext(Dispatchers.Default) {
            index.searchWithCrossModule(
                query = question,
                primaryAppTag = effectiveApp.appTag,
                secondaryQuery = followUpContext,
                secondaryQueryWeight = 0.55
            )
        }

        // Reduz histórico enviado para as últimas 4 mensagens (economia de cota/tokens)
        val historyContents = recentHistory.takeLast(4).map { msg ->
            content(role = if (msg.fromUser) "user" else "model") {
                text(msg.text)
            }
        }

        val crossBlock = if (searchResult.relatedOtherModulesContext.isNotBlank()) {
            """

            REFERÊNCIAS DE OUTROS MÓDULOS (USE APENAS PARA SUGERIR BOTÕES [OPCOES]; NÃO USE COMO RESPOSTA PRINCIPAL DO MÓDULO ATUAL):
            ${searchResult.relatedOtherModulesContext}
            """.trimIndent()
        } else {
            ""
        }

        val groundedPrompt = """
            ANOTAÇÕES INTERNAS DO ${effectiveApp.nomeAmigavel.uppercase()} (apoio silencioso — traduza tudo para linguagem simples e nunca cite estas anotações):
            ${searchResult.primaryContext}
            $crossBlock

            MENSAGEM DO USUÁRIO:
            $question
        """.trimIndent()

        // Pré-aquece o token App Check uma única vez para evitar múltiplas tentativas e capturar eventual erro real
        com.example.firebase.prefetchAppCheckTokenOnce()

        val effectiveModel = activeModel.takeIf { it == modelOption } ?: modelOption
        val primary = getModel(selectedApp, effectiveModel)
        val fallbackOption = effectiveModel.fallbackOption()
        val fallback = getModel(selectedApp, fallbackOption)
        val primaryTimeoutMs = if (effectiveModel == AiModelOption.HYDROGEN) {
            PRIMARY_HYDROGEN_TIMEOUT_MS
        } else {
            PRIMARY_LITE_TIMEOUT_MS
        }

        val rawReply = try {
            withTimeout(primaryTimeoutMs) {
                executePrimaryWithFastRetry(
                    model = primary,
                    modelOption = effectiveModel,
                    history = historyContents,
                    prompt = groundedPrompt
                )
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            val reason = classifyFallbackReason(e)
            Log.w(
                TAG,
                "Fallback sticky para ${fallbackOption.modelId} acionado. Motivo: $reason (modelo principal ${effectiveModel.modelId} excedeu ${primaryTimeoutMs / 1000}s)",
                e
            )
            if (effectiveModel == AiModelOption.HYDROGEN && fallbackOption == AiModelOption.FLASH_LITE) {
                activeModel = fallbackOption
            }
            onFailover(effectiveModel, fallbackOption)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeBufferedTurn(fallback, historyContents, groundedPrompt)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!shouldFailover(e)) throw e
            val reason = classifyFallbackReason(e)
            Log.w(
                TAG,
                "Fallback sticky para ${fallbackOption.modelId} acionado. Motivo: $reason (modelo principal: ${effectiveModel.modelId})",
                e
            )
            if (effectiveModel == AiModelOption.HYDROGEN && fallbackOption == AiModelOption.FLASH_LITE) {
                activeModel = fallbackOption
            }
            onFailover(effectiveModel, fallbackOption)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeBufferedTurn(fallback, historyContents, groundedPrompt)
            }
        }

        val parsed = parseBotReply(rawReply)
        if (parsed.text.isNotBlank() || parsed.quickOptions.isNotEmpty()) {
            sessionReplyCache[cacheKey] = parsed
        }
        return parsed
    }

    /**
     * Sem retentativas demoradas em lentidão/timeout ou 429/503/504:
     * faz no máximo 1 tentativa rápida (500ms) apenas em oscilação momentânea de rede
     * dentro do limite de 15s do modelo principal.
     */
    private suspend fun executePrimaryWithFastRetry(
        model: GenerativeModel,
        modelOption: AiModelOption,
        history: List<Content>,
        prompt: String
    ): String {
        try {
            return executeBufferedTurn(model, history, prompt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuickNetworkGlitch(e)) {
                Log.w(
                    TAG,
                    "Oscilação momentânea de rede no ${modelOption.modelId}. Tentando novamente em ${FAST_RETRY_DELAY_MS}ms.",
                    e
                )
                delay(FAST_RETRY_DELAY_MS)
                return executeBufferedTurn(model, history, prompt)
            }
            throw e
        }
    }

    /**
     * Mantém a resposta inteira em buffer até concluir, evitando exibir texto
     * parcial na tela antes da barra de progresso finalizar.
     */
    private suspend fun executeBufferedTurn(
        model: GenerativeModel,
        history: List<Content>,
        prompt: String
    ): String {
        val chat = model.startChat(history = history)
        val buffer = StringBuilder()
        chat.sendMessageStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString().trim()
    }
}
