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
 * 2. Para atualizar o conteúdo de Comercial, WMS e Financeiro, edite:
 *      app/src/main/assets/base_conhecimento_solidcon.txt
 * 3. Para atualizar o conteúdo reforçado de Loja 2 e PDVServidor, edite:
 *      app/src/main/assets/base_reforcada_loja2_pdvservidor.txt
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
        resumoEscopoInterno = "Comercial (escritório/matriz): cadastro de produtos, mix, compras, cotações, pedidos, entrada de notas fiscais, acordos com fornecedores, formação de preços e promoções, vendas atacado, transferências entre lojas, controle de estoque, custo médio e integrações.",
        mensagemBoasVindas = "Olá! Vamos falar sobre o **Comercial**. O que você precisa fazer hoje?",
        sugestoesIniciais = listOf(
            "Me ajuda com compras e pedidos",
            "Como dar entrada em uma nota?",
            "Dúvida sobre estoque ou transferência"
        )
    ),
    WMS(
        appTag = "WMS",
        nomeAmigavel = "Depósito (WMS)",
        descricaoCurta = "Recebimento, endereços, reposição e separação",
        resumoEscopoInterno = "WMS (depósito/centro de distribuição): recebimento de mercadorias, entradas pendentes, endereçamento no depósito, paletes e movimentação, reposição, contagem de estoque no depósito, separação de cargas, rotas, caminhões e notas logísticas.",
        mensagemBoasVindas = "Olá! Vamos falar sobre o **Depósito (WMS)**. Como posso te ajudar agora?",
        sugestoesIniciais = listOf(
            "Como receber mercadoria no depósito?",
            "Me ajuda com separação de cargas",
            "Como fazer contagem de estoque?"
        )
    ),
    FINANCEIRO(
        appTag = "FINANCEIRO",
        nomeAmigavel = "Financeiro",
        descricaoCurta = "Contas a pagar e receber, boletos e fechamento de caixa",
        resumoEscopoInterno = "Financeiro: contas a pagar, conferência de notas, baixas, prorrogações, contas a receber, permutas, cobrança e boletos bancários, boletim de caixa e turnos vindos dos caixas, bancos, conciliação de extratos, cheques devolvidos, balanço e retenções fiscais.",
        mensagemBoasVindas = "Olá! Vamos falar sobre o **Financeiro**. Em que posso te ajudar hoje?",
        sugestoesIniciais = listOf(
            "Me ajuda com contas a pagar",
            "Como conferir o boletim de caixa?",
            "Dúvida sobre boletos ou conciliação"
        )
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
    val isReinforced: Boolean = false
)

object BaseDeConhecimento {

    /** Base geral (Comercial, Depósito WMS, Financeiro e visão integrada) */
    const val ARQUIVO_ASSET = "base_conhecimento_solidcon.txt"

    /** Base reforçada e 100% amigável para Loja 2 e PDVServidor */
    const val ARQUIVO_ASSET_REFORCADO = "base_reforcada_loja2_pdvservidor.txt"

    /** Nome exibido na tela de login e no seletor inicial */
    const val NOME_DO_ASSISTENTE = "I.A do T.I Rede Economia"

    /** Texto curto de status */
    const val SUBTITULO_STATUS = "Online agora"

    private val REINFORCED_APPS = setOf("LOJA2", "PDVSERVIDOR")

    fun mensagemForaDoEscopo(app: SolidconApp): String =
        "Desculpe, eu sou a I.A do T.I Rede Economia e ajudo com suporte de informações aos aplicativos Solidcon — nesta conversa estou focado no **${app.nomeAmigavel}**. Se quiser falar sobre outro módulo, é só tocar na setinha lá em cima!"

    /**
     * Carrega a base unificada:
     * - Comercial, Depósito (WMS), Financeiro e trechos gerais da base principal
     *   (ignorando os blocos antigos de Loja 2 e PDVServidor para não diluir a busca).
     * - Toda a base reforçada amigável de Loja 2 e PDVServidor.
     */
    fun carregarSecoesDoAsset(context: Context): List<SecaoConhecimento> {
        val sections = mutableListOf<SecaoConhecimento>()
        sections.addAll(carregarBasePrincipal(context))
        sections.addAll(carregarBaseReforcada(context))
        return sections
    }

    private fun carregarBasePrincipal(context: Context): List<SecaoConhecimento> {
        val sections = mutableListOf<SecaoConhecimento>()
        var currentMajorSection = "Suite Solidcon"
        var currentTitle = "Visao Geral"
        var currentAppTag = "GERAL"
        val buffer = StringBuilder()

        fun flushBuffer() {
            val content = buffer.toString().trim()
            if (content.isNotEmpty() && currentAppTag !in REINFORCED_APPS) {
                sections.add(
                    SecaoConhecimento(
                        secaoPai = currentMajorSection,
                        titulo = currentTitle,
                        conteudo = content,
                        appTag = currentAppTag,
                        isReinforced = false
                    )
                )
            }
            buffer.setLength(0)
        }

        context.assets.open(ARQUIVO_ASSET).use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    val trimmed = line.trim()
                    when {
                        trimmed.startsWith("=== ") && trimmed.endsWith(" ===") -> {
                            flushBuffer()
                            currentMajorSection = trimmed.removePrefix("=== ").removeSuffix(" ===").trim()
                            currentTitle = currentMajorSection
                            currentAppTag = inferAppTag(currentMajorSection)
                        }

                        trimmed.startsWith("--- ") && trimmed.endsWith(" ---") -> {
                            flushBuffer()
                            currentTitle = trimmed.removePrefix("--- ").removeSuffix(" ---").trim()
                            currentAppTag = inferAppTag("$currentMajorSection $currentTitle")
                        }

                        trimmed.startsWith("[TELA] ") ||
                            trimmed.startsWith("[CADEIA] ") ||
                            trimmed.startsWith("[CASO] ") ||
                            trimmed.startsWith("[MODULO] ") -> {
                            flushBuffer()
                            currentTitle = trimmed
                            currentAppTag = inferAppTag("$currentMajorSection $trimmed")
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
            }
        }
        return sections
    }

    private fun carregarBaseReforcada(context: Context): List<SecaoConhecimento> {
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
                    inferReinforcedTagFromBody(content, currentMajorAppTag)
                } else {
                    currentAppTag
                }
                sections.add(
                    SecaoConhecimento(
                        secaoPai = currentMajorSection,
                        titulo = currentTitle,
                        conteudo = content,
                        appTag = resolvedTag,
                        isReinforced = true
                    )
                )
            }
            buffer.setLength(0)
        }

        context.assets.open(ARQUIVO_ASSET_REFORCADO).use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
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
                            currentMajorAppTag = inferReinforcedMajorTag(currentMajorSection)
                            currentTitle = currentMajorSection
                            currentAppTag = currentMajorAppTag
                        }

                        inRulesSection -> {
                            // Meta header / internal formatting rules — already reflected in system instructions
                        }

                        inSynonymIndex && trimmed.startsWith("- ") -> {
                            // Each synonym routing line becomes a crisp, high-signal routing entry
                            val routeBody = trimmed.removePrefix("- ").trim()
                            val routeTitle = "[ROTA] " + routeBody.substringBefore("->").trim()
                            val tags = inferSynonymTargets(routeBody)
                            for (tag in tags) {
                                sections.add(
                                    SecaoConhecimento(
                                        secaoPai = currentMajorSection,
                                        titulo = routeTitle,
                                        conteudo = routeBody,
                                        appTag = tag,
                                        isReinforced = true
                                    )
                                )
                            }
                        }

                        trimmed.startsWith("--- ") && trimmed.endsWith(" ---") -> {
                            flushBuffer()
                            currentTitle = trimmed.removePrefix("--- ").removeSuffix(" ---").trim()
                            currentAppTag = inferReinforcedSectionTag(currentTitle, currentMajorAppTag)
                        }

                        trimmed.startsWith("[TUTORIAL] ") ||
                            trimmed.startsWith("[CASO] ") ||
                            trimmed.startsWith("[GRUPO] ") ||
                            trimmed.startsWith("[ABA CLASSICA] ") ||
                            trimmed.startsWith("[SUBTELA] ") ||
                            trimmed.startsWith("[TELA] ") -> {
                            flushBuffer()
                            currentTitle = trimmed
                            currentAppTag = inferReinforcedSectionTag(trimmed, currentMajorAppTag)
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
            }
        }
        return sections
    }

    private fun inferReinforcedMajorTag(majorHeader: String): String {
        val upper = majorHeader.uppercase()
        return when {
            "SECAO 05" in upper || "SECAO 06" in upper -> "LOJA2"
            "SECAO 07" in upper || "SECAO 08" in upper -> "PDVSERVIDOR"
            else -> "GERAL"
        }
    }

    private fun inferReinforcedSectionTag(title: String, majorDefault: String): String {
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

    private fun inferReinforcedTagFromBody(body: String, majorDefault: String): String {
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

    private fun inferSynonymTargets(routeLine: String): List<String> {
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

    private fun inferAppTag(header: String): String {
        val upper = header.uppercase()
        return when {
            "PDVSERVIDOR" in upper || "SISTEMA: PDV" in upper || "PDV." in upper -> "PDVSERVIDOR"
            "LOJA 2" in upper || "LOJA2" in upper || "SISTEMA: LOJA" in upper -> "LOJA2"
            "WMS" in upper -> "WMS"
            "FINANCEIRO" in upper -> "FINANCEIRO"
            "COMERCIAL" in upper -> "COMERCIAL"
            else -> "GERAL"
        }
    }
}
