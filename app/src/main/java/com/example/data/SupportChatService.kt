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
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "SupportChatService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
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
    FLASH_3_8(
        modelId = "gemini-3.8-flash",
        shortLabel = "Flash 3.8",
        fullLabel = "Gemini 3.8 Flash",
        description = "Padrão — equilíbrio entre custo e escrita",
        thinkingLevel = ThinkingLevel.LOW
    ),
    HYDROGEN(
        modelId = "gemini-4-hydrogen",
        shortLabel = "Flash",
        fullLabel = "Gemini Flash",
        description = "Escrita mais natural e inteligente",
        thinkingLevel = ThinkingLevel.LOW
    ),
    FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        shortLabel = "Lite",
        fullLabel = "Flash Lite",
        description = "Mais barato e mais rápido",
        thinkingLevel = ThinkingLevel.MINIMAL
    );

    fun fallbackOption(): AiModelOption = when (this) {
        FLASH_3_8 -> FLASH_LITE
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
                2. ZERO CÓDIGOS TÉCNICOS: NUNCA escreva nomes internos de telas ou programação (como "frm...", "mni...", "tb...", "Ctr...", ".dll", ".exe", "SQL", "TCP", "XML", "API"). Fale apenas o nome do menu e dos botões que a pessoa realmente vê na tela (ex.: **Parametrização > Teclado**, clicar em **Configurar**, **OK**, **Salvar**).
                3. NUNCA DIGA DE ONDE TIROU A INFORMAÇÃO: proibido dizer "segundo a base", "conforme o manual", "nas anotações", "no documento" ou "na seção X". Apenas responda com naturalidade.
                4. PERGUNTAS VAGAS OU ABERTAS -> RESUMO CURTO + BOTÕES CLICÁVEIS:
                   - Quando a pergunta for aberta (ex.: "como funciona o pos?", "me ajuda com preço", "estou com um erro", "como uso isso?"), escreva apenas 1 ou 2 frases curtas resumindo o assunto e coloque de 3 a 4 opções diretas dentro de [OPCOES]...[/OPCOES] (sem repetir em lista de texto!).
                5. PERGUNTAS DIRETAS -> RESUMO DE 1 LINHA + PASSO A PASSO NUMERADO:
                   - Comece com 1 frase curta e amigável resumindo o que vai explicar, depois mostre passos numerados bem claros e fáceis de seguir.
                   - Ao indicar um parâmetro no **Loja 2** ou no **Frente de Loja (PDVSERVIDOR)**, cite o nome exato do grupo/campo e, quando constar nas anotações, também a aba da tela clássica.
                   - Sempre que uma alteração de produto, preço, modalidade, teclado ou parâmetro afetar os caixas, inclua no passo final o lembrete de enviar a carga (ex.: **Comunicação > PDV (Exporta)** no PDVServidor, ou **Comunicação > Exportação** no Loja 2).
                   - Se houver mais de um cenário (ex.: caixa normal e Self-Checkout), apresente os dois de forma separada e fácil de ler.
                   - Se houver 1 ou 2 próximos passos úteis, coloque em [OPCOES]...[/OPCOES] no final.
                6. PROCESSOS PARECIDOS EM OUTROS MÓDULOS (IMPORTANTE):
                   - Se nas anotações aparecer um bloco "PROCESSOS PARECIDOS EM OUTROS MÓDULOS" que tenha relação real com a dúvida da pessoa, inclua 1 ou 2 dessas opções como botões clicáveis dentro de [OPCOES]...[/OPCOES], SEMPRE mencionando claramente o nome do outro módulo no texto do botão!
                   - Exemplo de formato do botão de outro módulo:
                     No Financeiro: Conferir e baixar vendas POS
                     No Comercial: Alterar preço na matriz
                     No Depósito (WMS): Conferir recebimento de mercadoria
                     No Loja 2: Imprimir cartazes e etiquetas
                     Na Frente de Loja (PDVSERVIDOR): Enviar carga para os caixas
                   - Se a pessoa tocar em um desses botões de outro módulo (ex.: "No Financeiro: ..."), responda normalmente de forma clara e amigável, começando sempre avisando: "Esse processo acontece lá no **[Nome do Outro Módulo]** — veja como fazer:".
                7. FOCO NOS APLICATIVOS SOLIDCON:
                   - Use somente as informações reais disponíveis nas anotações silenciosas e no escopo acima; nunca invente menus ou funções.
                   - Para perguntas que não têm relação com nenhum dos 5 módulos ($otherApps ou ${selectedApp.nomeAmigavel}), responda: "${BaseDeConhecimento.mensagemForaDoEscopo(selectedApp)}"

                EXEMPLO 1 (PERGUNTA VAGA COM OPÇÃO DE OUTRO MÓDULO):
                Usuário: Como funciona o pos?
                Resposta ideal:
                As vendas passadas na maquininha avulsa (POS) ficam ligadas aos cupons do caixa, e depois você pode completar os dados do comprovante ou enviar para conferência. Sobre qual parte você quer ajuda?
                [OPCOES]
                Preencher NSU e autorização do POS
                Enviar conciliação fiscal (ECONF)
                Consultar vendas POS por operadora
                No Financeiro: Conferir e baixar vendas POS
                [/OPCOES]

                EXEMPLO 2 (PERGUNTA DIRETA):
                Usuário: Como configuro o teclado?
                Resposta ideal:
                Vou te mostrar como configurar o teclado e os atalhos dos caixas de um jeito simples:

                1. Abra **Parametrização > Teclado** (ou entre pelo cadastro do caixa em **Parametrização > PDV**).
                2. Escolha a **Filial**, o **Grupo** ou o **Caixa** e selecione o modelo do teclado.
                3. Clique em **Configurar** para abrir o mapa das teclas.
                4. Para reconhecer uma tecla física, clique em **Scan** e aperte a tecla desejada.
                5. Arraste as **Funções**, **Seções** ou **Produtos Diretos** para cima da tecla e clique em **OK** para salvar.
                6. Para copiar para outros caixas, use **Exportar** e **Importar**, e depois envie a carga para os caixas.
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

    private fun shouldFailover(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg } ||
                "not found" in msg ||
                "404" in msg ||
                "model" in msg
        }
        return false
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

    suspend fun streamReply(
        selectedApp: SolidconApp,
        modelOption: AiModelOption,
        question: String,
        recentHistory: List<SupportMessage>,
        onFailover: (from: AiModelOption, to: AiModelOption) -> Unit,
        onVisibleChunk: (String) -> Unit
    ): ParsedBotReply {
        val index = ensureIndex()
        val effectiveApp = detectExplicitTargetApp(question, selectedApp)
        val searchResult = withContext(Dispatchers.Default) {
            index.searchWithCrossModule(
                query = question,
                primaryAppTag = effectiveApp.appTag
            )
        }

        val historyContents = recentHistory.takeLast(6).map { msg ->
            content(role = if (msg.fromUser) "user" else "model") {
                text(msg.text)
            }
        }

        val crossBlock = if (searchResult.relatedOtherModulesContext.isNotBlank()) {
            """

            PROCESSOS PARECIDOS EM OUTROS MÓDULOS (se fizer sentido, inclua 1 ou 2 como botão em [OPCOES] mencionando o nome do outro módulo):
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

        val primary = getModel(selectedApp, modelOption)
        val fallbackOption = modelOption.fallbackOption()
        val fallback = getModel(selectedApp, fallbackOption)

        val rawReply = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                executeTurn(primary, historyContents, groundedPrompt, onVisibleChunk)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "${modelOption.modelId} timed out; failing over to ${fallbackOption.modelId}", e)
            onFailover(modelOption, fallbackOption)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeTurn(fallback, historyContents, groundedPrompt, onVisibleChunk)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!shouldFailover(e)) throw e
            Log.w(TAG, "${modelOption.modelId} failed; failing over to ${fallbackOption.modelId}", e)
            onFailover(modelOption, fallbackOption)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeTurn(fallback, historyContents, groundedPrompt, onVisibleChunk)
            }
        }

        return parseBotReply(rawReply)
    }

    private suspend fun executeTurn(
        model: GenerativeModel,
        history: List<Content>,
        prompt: String,
        onVisibleChunk: (String) -> Unit
    ): String {
        val chat = model.startChat(history = history)
        val buffer = StringBuilder()
        chat.sendMessageStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
                val visible = stripOptionsForStreaming(buffer.toString())
                if (visible.isNotEmpty()) {
                    onVisibleChunk(visible)
                }
            }
        }
        return buffer.toString().trim()
    }
}
