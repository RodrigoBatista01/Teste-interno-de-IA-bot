package com.example.data

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * ============================================================================
 * BASE DE CONHECIMENTO DO ROBÔ DE ATENDIMENTO — SUÍTE SOLIDCON
 * ============================================================================
 *
 * COMO EDITAR DEPOIS DE EXPORTAR O CÓDIGO:
 * 1. Para alterar textos da tela, nomes ou sugestões rápidas de cada sistema,
 *    edite este arquivo.
 * 2. Para atualizar o conteúdo reforçado de Loja 2 e PDVServidor, edite:
 *      app/src/main/assets/base_reforcada_loja2_pdvservidor.txt
 * 3. Para atualizar o conteúdo reforçado de WMS, Financeiro, Comercial e
 *    interligações entre os 5 aplicativos, edite:
 *      app/src/main/assets/base_reforcada_wms_financeiro_comercial.txt
 * ============================================================================
 */

enum class SolidconApp(
    val appTag: String,
    val nomeAmigavel: String,
    val descricaoCurta: String,
    val resumoEscopoInterno: String,
    val mensagemBoasVindas: String,
    val sugestoesIniciais: List<String>,
    val baseReforcada: Boolean = false
) {
    COMERCIAL(
        appTag = "COMERCIAL",
        nomeAmigavel = "Comercial",
        descricaoCurta = "Produtos, compras, notas, estoque e transferências",
        resumoEscopoInterno = "Comercial (escritório/matriz): cadastro de produtos, mix, compras, cotações, pedidos, entrada de notas fiscais, baixar XML e manifestação SEFAZ, conferência cega, acordos com fornecedores, gestão de descarga, formação de preços e promoções, vendas atacado, transferências entre lojas, cargas WMS, controle de estoque, custo médio e integrações.",
        mensagemBoasVindas = "Olá! Vamos falar sobre o **Comercial**. O que você precisa fazer hoje?",
        sugestoesIniciais = listOf(
            "Me ajuda com compras e pedidos",
            "Como dar entrada em uma nota?",
            "Dúvida sobre estoque ou transferência"
        ),
        baseReforcada = true
    ),
    WMS(
        appTag = "WMS",
        nomeAmigavel = "Depósito (WMS)",
        descricaoCurta = "Recebimento, endereços, reposição e separação",
        resumoEscopoInterno = "WMS (depósito/centro de distribuição): agendamento e liberação de recebimento, conferência cega, validade e Shelf Life, geração e impressão de U.M.A.s, endereçamento, endereços bloqueados, reposição de picking, formação/separação/corte de cargas e U.M.E., carregamento, C.M.T., MDF-e, coletores, inventário de depósito e parâmetros (Tela Nova e Clássica).",
        mensagemBoasVindas = "Olá! Vamos falar sobre o **Depósito (WMS)**. Como posso te ajudar agora?",
        sugestoesIniciais = listOf(
            "Como receber mercadoria no depósito?",
            "Me ajuda com separação de cargas",
            "Como fazer contagem de estoque?"
        ),
        baseReforcada = true
    ),
    FINANCEIRO(
        appTag = "FINANCEIRO",
        nomeAmigavel = "Financeiro",
        descricaoCurta = "Contas a pagar e receber, boletos e fechamento de caixa",
        resumoEscopoInterno = "Financeiro: contas a pagar, conferência e destravamento de notas, baixas, prorrogações, conta corrente fornecedor, contas a receber, permutas, cobrança bancária e lotes CNAB, boletim de caixa/turnos/sangria/depósito, conferência de cartões POS/TEF/SiTef, conciliação bancária, cheques e lista negra, crediário, encerramento fiscal, SPED/Sintegra/GIA/Reinf, contabilidade e contratos de serviço.",
        mensagemBoasVindas = "Olá! Vamos falar sobre o **Financeiro**. Em que posso te ajudar hoje?",
        sugestoesIniciais = listOf(
            "Me ajuda com contas a pagar",
            "Como conferir o boletim de caixa?",
            "Dúvida sobre boletos ou conciliação"
        ),
        baseReforcada = true
    ),
    LOJA2(
        appTag = "LOJA2",
        nomeAmigavel = "Loja 2",
        descricaoCurta = "Preços da loja, promoções, cartazes e etiquetas",
        resumoEscopoInterno = "Loja 2 (chão de loja): consulta de produtos (Venda, Balança, Promoção e Receitas), alteração de preços locais da loja, tabelas de preços, promoções e promoção combinada, impressão de cartazes, etiquetas (gôndola, código de barras, nutricional, produção, promoção relâmpago, mata-burros), inventário na loja com coletores, parâmetros da loja, envio para caixas e integração com a matriz.",
        mensagemBoasVindas = "Olá! Vamos falar sobre o **Loja 2**. O que você precisa fazer na loja hoje?",
        sugestoesIniciais = listOf(
            "Quero mudar o preço de um produto",
            "Como imprimir cartazes ou etiquetas?",
            "Me ajuda com promoções na loja"
        ),
        baseReforcada = true
    ),
    PDVSERVIDOR(
        appTag = "PDVSERVIDOR",
        nomeAmigavel = "Frente de Loja (PDVSERVIDOR)",
        descricaoCurta = "Caixas, cupons, crediário, PIX, balança e delivery",
        resumoEscopoInterno = "Frente de Loja (PDVSERVIDOR): envio de carga para os caixas e monitor, tolerância/margem da balança (caixa normal e Self-Checkout), teclado e atalhos diretos, modalidades de pagamento, TEF, POS/maquininha (NSU, ECONF), PIX bancário, clube de desconto, NFC-e/NF-e/contingência/rejeições/inutilização, crediário, vale-compra, vasilhame, sangria e despesa, cardápio/comandas, iFood/99Food, telemarketing/DAV/cargas de entrega e relatórios.",
        mensagemBoasVindas = "Olá! Vamos falar sobre a **Frente de Loja (PDVSERVIDOR)**. Como posso te ajudar?",
        sugestoesIniciais = listOf(
            "Como mudar a tolerância da balança?",
            "Me ajuda com POS / maquininha ou PIX",
            "Como configurar o teclado do caixa?"
        ),
        baseReforcada = true
    )
}

data class SecaoConhecimento(
    val secaoPai: String,
    val titulo: String,
    val conteudo: String,
    val appTag: String,
    val isReinforced: Boolean = true,
    val origem: String = ""
)

object BaseDeConhecimento {

    /** Base reforçada para Loja 2 e PDVServidor */
    const val ARQUIVO_ASSET_LOJA2_PDV = "base_reforcada_loja2_pdvservidor.txt"

    /** Base reforçada para WMS, Financeiro, Comercial e interligações */
    const val ARQUIVO_ASSET_WMS_FIN_COM = "base_reforcada_wms_financeiro_comercial.txt"

    const val ORIGEM_LOJA2_PDV = "LOJA2_PDV"
    const val ORIGEM_WMS_FIN_COM = "WMS_FIN_COM"

    /** Nome exibido na tela de login e no seletor inicial */
    const val NOME_DO_ASSISTENTE = "I.A do T.I Rede Economia"

    /** Texto curto de status */
    const val SUBTITULO_STATUS = "Online agora"

    fun mensagemForaDoEscopo(app: SolidconApp): String =
        "Desculpe, eu sou a I.A do T.I Rede Economia e ajudo com suporte de informações aos aplicativos Solidcon — nesta conversa estou focado no **${app.nomeAmigavel}**. Se quiser falar sobre outro módulo, é só tocar na setinha lá em cima!"

    /**
     * Carrega as duas bases reforçadas da suíte Solidcon:
     * - base_reforcada_loja2_pdvservidor.txt (Loja 2 e PDVServidor)
     * - base_reforcada_wms_financeiro_comercial.txt (WMS, Financeiro, Comercial e interligações)
     * Mantém fallback seguro caso algum arquivo ainda não exista em assets/.
     */
    fun carregarSecoesDoAsset(context: Context): List<SecaoConhecimento> {
        val sections = mutableListOf<SecaoConhecimento>()
        sections.addAll(
            carregarAssetComFallback(context, ARQUIVO_ASSET_LOJA2_PDV) { reader ->
                carregarBaseLoja2Pdv(reader)
            }
        )
        sections.addAll(
            carregarAssetComFallback(context, ARQUIVO_ASSET_WMS_FIN_COM) { reader ->
                carregarBaseWmsFinCom(reader)
            }
        )
        return sections
    }

    private inline fun carregarAssetComFallback(
        context: Context,
        assetName: String,
        parser: (BufferedReader) -> List<SecaoConhecimento>
    ): List<SecaoConhecimento> {
        return runCatching {
            context.assets.open(assetName).use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    parser(reader)
                }
            }
        }.getOrElse { emptyList() }
    }

    internal fun carregarBaseLoja2Pdv(reader: BufferedReader): List<SecaoConhecimento> {
        val sections = mutableListOf<SecaoConhecimento>()
        var currentMajorSection = "Base Reforcada Loja 2 e PDVServidor"
        var currentMajorAppTag = "GERAL"
        var currentTitle = currentMajorSection
        var currentAppTag = "GERAL"
        var inSynonymIndex = false
        var inRulesSection = false
        val buffer = StringBuilder()

        fun flushBuffer() {
            val content = buffer.toString().trim()
            if (content.isNotEmpty() && !inRulesSection) {
                val resolvedTag = if (currentAppTag == "GERAL") {
                    inferLojaPdvTagFromBody(content, currentMajorAppTag)
                } else {
                    currentAppTag
                }
                sections.add(
                    SecaoConhecimento(
                        secaoPai = currentMajorSection,
                        titulo = currentTitle,
                        conteudo = content,
                        appTag = resolvedTag,
                        isReinforced = true,
                        origem = ORIGEM_LOJA2_PDV
                    )
                )
            }
            buffer.setLength(0)
        }

        var line = reader.readLine()
        while (line != null) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("=== ") && trimmed.endsWith(" ===") -> {
                    flushBuffer()
                    currentMajorSection = trimmed.removePrefix("=== ").removeSuffix(" ===").trim()
                    inRulesSection = currentMajorSection.startsWith("TITULO:") ||
                        currentMajorSection.startsWith("SECAO 01:")
                    inSynonymIndex = currentMajorSection.startsWith("SECAO 02:")
                    currentMajorAppTag = inferLojaPdvMajorTag(currentMajorSection)
                    currentTitle = currentMajorSection
                    currentAppTag = currentMajorAppTag
                }

                inRulesSection -> {
                    // Regras meta — ignoradas na indexação
                }

                inSynonymIndex && trimmed.startsWith("- ") -> {
                    val routeBody = trimmed.removePrefix("- ").trim()
                    val routeTitle = "[ROTA] " + routeBody.substringBefore("->").trim()
                    val tags = inferLojaPdvSynonymTargets(routeBody)
                    for (tag in tags) {
                        sections.add(
                            SecaoConhecimento(
                                secaoPai = currentMajorSection,
                                titulo = routeTitle,
                                conteudo = routeBody,
                                appTag = tag,
                                isReinforced = true,
                                origem = ORIGEM_LOJA2_PDV
                            )
                        )
                    }
                }

                trimmed.startsWith("--- ") && trimmed.endsWith(" ---") -> {
                    flushBuffer()
                    currentTitle = trimmed.removePrefix("--- ").removeSuffix(" ---").trim()
                    currentAppTag = inferLojaPdvSectionTag(currentTitle, currentMajorAppTag)
                }

                isStructuralBlockStart(trimmed) -> {
                    flushBuffer()
                    currentTitle = trimmed
                    currentAppTag = inferLojaPdvSectionTag(trimmed, currentMajorAppTag)
                    buffer.append(trimmed).append('\n')
                }

                else -> {
                    if (trimmed.isNotEmpty()) {
                        buffer.append(trimmed).append('\n')
                    }
                }
            }
            line = reader.readLine()
        }
        flushBuffer()
        return sections
    }

    internal fun carregarBaseWmsFinCom(reader: BufferedReader): List<SecaoConhecimento> {
        val sections = mutableListOf<SecaoConhecimento>()
        var currentMajorSection = "Base Reforcada WMS, Financeiro e Comercial"
        var currentMajorAppTag = "GERAL"
        var forceGeralSection = false
        var currentTitle = currentMajorSection
        var currentAppTag = "GERAL"
        var inSynonymIndex = false
        var inRulesSection = false
        val buffer = StringBuilder()

        fun flushBuffer() {
            val content = buffer.toString().trim()
            if (content.isNotEmpty() && !inRulesSection) {
                val resolvedTag = when {
                    forceGeralSection -> "GERAL"
                    currentAppTag != "GERAL" -> currentAppTag
                    else -> inferWmsFinComTagFromBody(content, currentMajorAppTag)
                }
                sections.add(
                    SecaoConhecimento(
                        secaoPai = currentMajorSection,
                        titulo = currentTitle,
                        conteudo = content,
                        appTag = resolvedTag,
                        isReinforced = true,
                        origem = ORIGEM_WMS_FIN_COM
                    )
                )
            }
            buffer.setLength(0)
        }

        var line = reader.readLine()
        while (line != null) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("=== ") && trimmed.endsWith(" ===") -> {
                    flushBuffer()
                    currentMajorSection = trimmed.removePrefix("=== ").removeSuffix(" ===").trim()
                    inRulesSection = currentMajorSection.startsWith("TITULO:") ||
                        currentMajorSection.startsWith("SECAO 01:")
                    inSynonymIndex = currentMajorSection.startsWith("SECAO 02:")
                    forceGeralSection = currentMajorSection.startsWith("SECAO 05:") ||
                        currentMajorSection.startsWith("SECAO 12:")
                    currentMajorAppTag = inferWmsFinComMajorTag(currentMajorSection)
                    currentTitle = currentMajorSection
                    currentAppTag = currentMajorAppTag
                }

                inRulesSection -> {
                    // Regras meta (SECAO 01 e TITULO) — ignoradas na indexação
                }

                inSynonymIndex && trimmed.startsWith("- ") -> {
                    val routeBody = trimmed.removePrefix("- ").trim()
                    val routeTitle = "[ROTA] " + routeBody.substringBefore("->").trim()
                    val tag = inferWmsFinComRouteTag(routeBody)
                    sections.add(
                        SecaoConhecimento(
                            secaoPai = currentMajorSection,
                            titulo = routeTitle,
                            conteudo = routeBody,
                            appTag = tag,
                            isReinforced = true,
                            origem = ORIGEM_WMS_FIN_COM
                        )
                    )
                }

                trimmed.startsWith("--- ") && trimmed.endsWith(" ---") -> {
                    flushBuffer()
                    currentTitle = trimmed.removePrefix("--- ").removeSuffix(" ---").trim()
                    currentAppTag = if (forceGeralSection) {
                        "GERAL"
                    } else {
                        inferWmsFinComSectionTag(currentTitle, currentMajorAppTag)
                    }
                }

                isStructuralBlockStart(trimmed) -> {
                    flushBuffer()
                    currentTitle = trimmed
                    currentAppTag = if (forceGeralSection || trimmed.startsWith("[CADEIA] ")) {
                        "GERAL"
                    } else {
                        inferWmsFinComSectionTag(trimmed, currentMajorAppTag)
                    }
                    buffer.append(trimmed).append('\n')
                }

                else -> {
                    if (trimmed.isNotEmpty()) {
                        buffer.append(trimmed).append('\n')
                    }
                }
            }
            line = reader.readLine()
        }
        flushBuffer()
        return sections
    }

    private fun isStructuralBlockStart(trimmed: String): Boolean {
        return trimmed.startsWith("[TUTORIAL] ") ||
            trimmed.startsWith("[CASO] ") ||
            trimmed.startsWith("[CADEIA] ") ||
            trimmed.startsWith("[GRUPO] ") ||
            trimmed.startsWith("[ABA CLASSICA] ") ||
            trimmed.startsWith("[SUBTELA] ") ||
            trimmed.startsWith("[TELA] ")
    }

    // ---- Classificação de appTag para Loja 2 + PDVServidor ----

    private fun inferLojaPdvMajorTag(majorHeader: String): String {
        val upper = majorHeader.uppercase()
        return when {
            "SECAO 05" in upper || "SECAO 06" in upper -> "LOJA2"
            "SECAO 07" in upper || "SECAO 08" in upper -> "PDVSERVIDOR"
            else -> "GERAL"
        }
    }

    private fun inferLojaPdvSectionTag(title: String, majorDefault: String): String {
        if (majorDefault != "GERAL") {
            if ("GLOSSARIO" in title.uppercase()) return "GERAL"
            return majorDefault
        }
        val upper = title.uppercase()
        val hasLoja = "LOJA 2" in upper || "LOJA2" in upper || "APLICATIVO: LOJA 2" in upper
        val hasPdv = "PDVSERVIDOR" in upper || "PDV" in upper || "SELF-CHECKOUT" in upper ||
            "NFC-E" in upper || "TEF" in upper || "PIX" in upper || "IFOOD" in upper ||
            "DAV" in upper || "SANGRIA" in upper || "VALE COMPRA" in upper || "POS" in upper
        return when {
            hasLoja && !hasPdv -> "LOJA2"
            hasPdv && !hasLoja -> "PDVSERVIDOR"
            else -> "GERAL"
        }
    }

    private fun inferLojaPdvTagFromBody(body: String, majorDefault: String): String {
        if (majorDefault != "GERAL") return majorDefault
        val upper = body.uppercase()
        val hasLojaApp = "APLICATIVO: LOJA 2" in upper || ("LOJA 2" in upper && "PDVSERVIDOR" !in upper)
        val hasPdvApp = "APLICATIVO: PDVSERVIDOR" in upper || ("PDVSERVIDOR" in upper && "LOJA 2" !in upper)
        return when {
            hasLojaApp && !hasPdvApp -> "LOJA2"
            hasPdvApp && !hasLojaApp -> "PDVSERVIDOR"
            else -> "GERAL"
        }
    }

    private fun inferLojaPdvSynonymTargets(routeLine: String): List<String> {
        val upper = routeLine.uppercase()
        val hasLoja = "LOJA 2" in upper || "LOJA2" in upper
        val hasPdv = "PDVSERVIDOR" in upper
        return when {
            hasLoja && hasPdv -> listOf("LOJA2", "PDVSERVIDOR")
            hasLoja -> listOf("LOJA2")
            hasPdv -> listOf("PDVSERVIDOR")
            else -> listOf("LOJA2", "PDVSERVIDOR")
        }
    }

    // ---- Classificação de appTag para WMS + Financeiro + Comercial ----

    private fun inferWmsFinComMajorTag(majorHeader: String): String {
        val upper = majorHeader.uppercase()
        return when {
            "SECAO 05" in upper || "SECAO 12" in upper -> "GERAL"
            "SECAO 06" in upper || "SECAO 07" in upper -> "WMS"
            "SECAO 08" in upper || "SECAO 09" in upper -> "FINANCEIRO"
            "SECAO 10" in upper || "SECAO 11" in upper -> "COMERCIAL"
            else -> "GERAL"
        }
    }

    private fun inferWmsFinComRouteTag(routeLine: String): String {
        val parts = routeLine.split("->")
        // Formato padrão da SECAO 02: "<sinônimos> -> <Aplicativo> -> <menu>"
        if (parts.size >= 3) {
            val targetSegment = parts[1].trim()
            return resolveSingleAppOrGeral(targetSegment)
        }
        return resolveSingleAppOrGeral(routeLine)
    }

    private fun inferWmsFinComSectionTag(title: String, majorDefault: String): String {
        if (majorDefault != "GERAL") {
            if ("GLOSSARIO" in title.uppercase()) return "GERAL"
            return majorDefault
        }
        val upper = title.uppercase()

        // [CASO] ... | Aplicativo: WMS / Financeiro / Comercial / múltiplos
        val appFieldIdx = upper.indexOf("APLICATIVO:")
        if (appFieldIdx >= 0) {
            val appFieldValue = upper.substring(appFieldIdx + "APLICATIVO:".length).trim()
            return resolveSingleAppOrGeral(appFieldValue)
        }

        // [TUTORIAL] ... (WMS) / (Financeiro) / (Comercial) no final do cabeçalho
        when {
            upper.endsWith("(WMS)") -> return "WMS"
            upper.endsWith("(FINANCEIRO)") -> return "FINANCEIRO"
            upper.endsWith("(COMERCIAL)") -> return "COMERCIAL"
        }

        return resolveSingleAppOrGeral(upper)
    }

    private fun inferWmsFinComTagFromBody(body: String, majorDefault: String): String {
        if (majorDefault != "GERAL") return majorDefault
        val firstLine = body.lineSequence().firstOrNull().orEmpty()
        val fromFirstLine = inferWmsFinComSectionTag(firstLine, "GERAL")
        if (fromFirstLine != "GERAL") return fromFirstLine

        val upper = body.uppercase()
        val appFieldIdx = upper.indexOf("APLICATIVO:")
        if (appFieldIdx >= 0) {
            val appLine = upper.substring(appFieldIdx + "APLICATIVO:".length).lineSequence().firstOrNull().orEmpty()
            return resolveSingleAppOrGeral(appLine)
        }
        return "GERAL"
    }

    private fun resolveSingleAppOrGeral(text: String): String {
        val upper = text.uppercase()
        if ("QUALQUER" in upper || "TODOS OS" in upper) return "GERAL"

        val hasWms = "WMS" in upper
        val hasFin = "FINANCEIRO" in upper
        val hasCom = "COMERCIAL" in upper
        val hasOther = "LOJA 2" in upper || "LOJA2" in upper || "PDVSERVIDOR" in upper || "PDV" in upper

        val count = listOf(hasWms, hasFin, hasCom, hasOther).count { it }
        if (count != 1) return "GERAL"
        return when {
            hasWms -> "WMS"
            hasFin -> "FINANCEIRO"
            hasCom -> "COMERCIAL"
            else -> "GERAL"
        }
    }
}
