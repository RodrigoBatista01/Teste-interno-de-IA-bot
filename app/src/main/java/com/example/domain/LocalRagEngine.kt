package com.example.domain

import com.example.data.SecaoConhecimento
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

data class KnowledgeChunk(
    val sectionParent: String,
    val sectionTitle: String,
    val text: String,
    val appTag: String,
    val isTutorial: Boolean,
    val isTroubleshooting: Boolean,
    val isChain: Boolean,
    val isReinforced: Boolean,
    val priorityBoost: Double,
    val sourceBase: String = "",
    val tutorialCode: String? = null
)

private data class Posting(
    val docIndex: Int,
    val bodyFreq: Int,
    val titleFreq: Int
)

private data class ExpandedQuery(
    val originalTokens: Set<String>,
    val synonymTokens: Set<String>
)

data class RagSearchResult(
    val primaryContext: String,
    val relatedOtherModulesContext: String
)

/**
 * Índice invertido local (BM25 em memória) compilado uma única vez.
 * Prioriza roteiros reforçados, sinônimos do dia a dia, tutoriais passo a passo,
 * casos de diagnóstico e cadeias de interligação entre módulos.
 */
class SolidconRagIndex private constructor(
    private val chunks: List<KnowledgeChunk>,
    private val invertedIndex: Map<String, List<Posting>>,
    private val sortedVocab: List<String>,
    private val tutorialChunksByKey: Map<Pair<String, String>, List<Int>>,
    private val docLengths: IntArray,
    private val avgDocLength: Double
) {
    val totalChunks: Int
        get() = chunks.size

    fun chunkCountByAppTag(): Map<String, Int> {
        val counts = LinkedHashMap<String, Int>()
        for (chunk in chunks) {
            counts[chunk.appTag] = (counts[chunk.appTag] ?: 0) + 1
        }
        return counts
    }

    fun searchWithCrossModule(
        query: String,
        primaryAppTag: String,
        secondaryQuery: String? = null,
        secondaryQueryWeight: Double = 0.55,
        maxPrimaryChunks: Int = 9,
        maxPrimaryChars: Int = 10500,
        maxCrossChunks: Int = 2,
        maxCrossChars: Int = 1600
    ): RagSearchResult {
        if (chunks.isEmpty()) return RagSearchResult("", "")

        val primaryExpanded = expandQuery(query)
        val secondaryExpanded = if (!secondaryQuery.isNullOrBlank()) {
            expandQuery(secondaryQuery)
        } else {
            ExpandedQuery(emptySet(), emptySet())
        }

        val hasAnyTokens = primaryExpanded.originalTokens.isNotEmpty() ||
            primaryExpanded.synonymTokens.isNotEmpty() ||
            secondaryExpanded.originalTokens.isNotEmpty() ||
            secondaryExpanded.synonymTokens.isNotEmpty()

        if (!hasAnyTokens) {
            val fallback = chunks
                .filter { it.appTag == primaryAppTag || it.appTag == "GERAL" }
                .sortedWith(
                    compareByDescending<KnowledgeChunk> { if (it.appTag == primaryAppTag) 1 else 0 }
                        .thenByDescending { it.priorityBoost }
                )
                .take(maxPrimaryChunks)
            return RagSearchResult(
                primaryContext = formatChunks(fallback, maxPrimaryChars, includeAppLabel = false),
                relatedOtherModulesContext = ""
            )
        }

        val combinedTextForIntent = if (secondaryQuery.isNullOrBlank()) query else "$query $secondaryQuery"
        val prefersTroubleshooting = isTroubleshootingQuery(combinedTextForIntent)
        val prefersIntegration = isIntegrationQuery(combinedTextForIntent)

        val rawScores = DoubleArray(chunks.size)
        val docCount = chunks.size.toDouble()
        val k1 = 1.5
        val b = 0.75

        val scoredExactTerms = HashSet<String>()

        // 1. Termos originais da pergunta atual (peso 1.0) + prefixo determinístico (0.60)
        for (qTerm in primaryExpanded.originalTokens) {
            scoredExactTerms.add(qTerm)
            invertedIndex[qTerm]?.let { postings ->
                accumulateScore(postings, docCount, k1, b, weightMultiplier = 1.0, scores = rawScores)
            }
            if (qTerm.length >= 4) {
                scoreDeterministicPrefixes(
                    qTerm = qTerm,
                    docCount = docCount,
                    k1 = k1,
                    b = b,
                    weightMultiplier = 0.60,
                    maxHits = 8,
                    scores = rawScores
                )
            }
        }

        // 2. Sinônimos expandidos da pergunta atual (peso 0.72)
        for (synTerm in primaryExpanded.synonymTokens) {
            if (!scoredExactTerms.add(synTerm)) continue
            invertedIndex[synTerm]?.let { postings ->
                accumulateScore(postings, docCount, k1, b, weightMultiplier = 0.72, scores = rawScores)
            }
        }

        // 3. Contexto da pergunta anterior (follow-up curto) com peso reduzido (0.55)
        if (secondaryExpanded.originalTokens.isNotEmpty() || secondaryExpanded.synonymTokens.isNotEmpty()) {
            for (qTerm in secondaryExpanded.originalTokens) {
                if (!scoredExactTerms.add(qTerm)) continue
                invertedIndex[qTerm]?.let { postings ->
                    accumulateScore(
                        postings,
                        docCount,
                        k1,
                        b,
                        weightMultiplier = secondaryQueryWeight,
                        scores = rawScores
                    )
                }
                if (qTerm.length >= 4) {
                    scoreDeterministicPrefixes(
                        qTerm = qTerm,
                        docCount = docCount,
                        k1 = k1,
                        b = b,
                        weightMultiplier = 0.60 * secondaryQueryWeight,
                        maxHits = 5,
                        scores = rawScores
                    )
                }
            }
            for (synTerm in secondaryExpanded.synonymTokens) {
                if (!scoredExactTerms.add(synTerm)) continue
                invertedIndex[synTerm]?.let { postings ->
                    accumulateScore(
                        postings,
                        docCount,
                        k1,
                        b,
                        weightMultiplier = 0.72 * secondaryQueryWeight,
                        scores = rawScores
                    )
                }
            }
        }

        val primaryScored = ArrayList<Pair<Int, Double>>()
        val crossScored = ArrayList<Pair<Int, Double>>()

        for (i in chunks.indices) {
            val baseScore = rawScores[i]
            if (baseScore <= 0.0) continue

            val chunk = chunks[i]
            var adjusted = baseScore * chunk.priorityBoost
            if (prefersTroubleshooting && chunk.isTroubleshooting) adjusted *= 1.40
            if (prefersIntegration && chunk.isChain) adjusted *= 1.25

            if (chunk.appTag == primaryAppTag || chunk.appTag == "GERAL") {
                val primaryWeight = if (chunk.appTag == primaryAppTag) 2.15 else 0.95
                primaryScored.add(i to (adjusted * primaryWeight))
            } else {
                crossScored.add(i to adjusted)
            }
        }

        primaryScored.sortByDescending { it.second }
        crossScored.sortByDescending { it.second }

        val topPrimaryRaw = primaryScored.firstOrNull()?.let { rawScores[it.first] } ?: 0.0
        val primaryChunks = if (primaryScored.isNotEmpty()) {
            val initialIndices = primaryScored.take(maxPrimaryChunks).map { it.first }
            val resolvedIndices = resolveRotaTutorials(initialIndices, maxPrimaryChunks)
            resolvedIndices.map { chunks[it] }
        } else {
            chunks
                .filter { it.appTag == primaryAppTag }
                .sortedByDescending { it.priorityBoost }
                .take(maxPrimaryChunks)
        }

        // Only surface cross-module chunks when they genuinely match the user's topic strongly
        val crossThreshold = (topPrimaryRaw * 0.65).coerceAtLeast(3.0)
        val crossChunks = crossScored
            .filter { rawScores[it.first] >= crossThreshold }
            .distinctBy { chunks[it.first].appTag }
            .take(maxCrossChunks)
            .map { chunks[it.first] }

        return RagSearchResult(
            primaryContext = formatChunks(primaryChunks, maxPrimaryChars, includeAppLabel = false),
            relatedOtherModulesContext = formatChunks(crossChunks, maxCrossChars, includeAppLabel = true)
        )
    }

    /**
     * Busca prefixada determinística: ordena candidatos por menor diferença de tamanho
     * e ordem alfabética antes de aplicar o limite de acertos.
     */
    private fun scoreDeterministicPrefixes(
        qTerm: String,
        docCount: Double,
        k1: Double,
        b: Double,
        weightMultiplier: Double,
        maxHits: Int,
        scores: DoubleArray
    ) {
        val candidates = ArrayList<String>(16)
        for (vocabTerm in sortedVocab) {
            if (vocabTerm == qTerm) continue
            if (vocabTerm.startsWith(qTerm) || (vocabTerm.length >= 5 && qTerm.startsWith(vocabTerm))) {
                candidates.add(vocabTerm)
            }
        }
        if (candidates.isEmpty()) return

        candidates.sortWith(
            compareBy<String>({ abs(it.length - qTerm.length) }, { it })
        )

        val limit = min(maxHits, candidates.size)
        for (idx in 0 until limit) {
            val postings = invertedIndex[candidates[idx]] ?: continue
            accumulateScore(postings, docCount, k1, b, weightMultiplier = weightMultiplier, scores = scores)
        }
    }

    /**
     * Se algum bloco [ROTA] entrar nos principais resultados e citar "Veja Tutorial XX.YY",
     * inclui automaticamente o(s) bloco(s) [TUTORIAL] XX.YY correspondente(s) da mesma base
     * nos resultados principais (sem duplicar e respeitando o limite maxPrimaryChunks).
     */
    private fun resolveRotaTutorials(
        initialIndices: List<Int>,
        maxPrimaryChunks: Int
    ): List<Int> {
        val resolved = ArrayList<Int>(maxPrimaryChunks + 4)
        val seen = HashSet<Int>(maxPrimaryChunks * 2)

        for (docIdx in initialIndices) {
            if (seen.add(docIdx)) {
                resolved.add(docIdx)
            }
            val chunk = chunks[docIdx]
            if (chunk.sectionTitle.startsWith("[ROTA]")) {
                val codes = extractReferencedTutorialCodes(chunk.text)
                for (code in codes) {
                    val tutIndices = tutorialChunksByKey[chunk.sourceBase to code] ?: continue
                    for (tutIdx in tutIndices) {
                        if (seen.add(tutIdx)) {
                            resolved.add(tutIdx)
                        }
                    }
                }
            }
        }

        return if (resolved.size <= maxPrimaryChunks) {
            resolved
        } else {
            resolved.take(maxPrimaryChunks)
        }
    }

    private fun accumulateScore(
        postings: List<Posting>,
        docCount: Double,
        k1: Double,
        b: Double,
        weightMultiplier: Double,
        scores: DoubleArray
    ) {
        val n = postings.size.toDouble()
        val idf = ln((docCount - n + 0.5) / (n + 0.5) + 1.0)
        for (p in postings) {
            val docLen = docLengths[p.docIndex].toDouble().coerceAtLeast(1.0)
            var termScore = 0.0
            if (p.bodyFreq > 0) {
                val tf = p.bodyFreq.toDouble()
                termScore += idf * ((tf * (k1 + 1.0)) / (tf + k1 * (1.0 - b + b * (docLen / avgDocLength))))
            }
            if (p.titleFreq > 0) {
                termScore += idf * 2.8 * p.titleFreq
            }
            scores[p.docIndex] += termScore * weightMultiplier
        }
    }

    private fun formatChunks(
        selected: List<KnowledgeChunk>,
        maxTotalChars: Int,
        includeAppLabel: Boolean
    ): String {
        val sb = StringBuilder()
        for (chunk in selected) {
            val prefix = if (includeAppLabel) "[OUTRO MÓDULO: ${friendlyAppName(chunk.appTag)}]\n" else ""
            val block = "$prefix${chunk.text}\n\n"
            if (sb.length + block.length > maxTotalChars && sb.isNotEmpty()) break
            sb.append(block)
        }
        return sb.toString().trim()
    }

    private fun friendlyAppName(appTag: String): String = when (appTag) {
        "COMERCIAL" -> "Comercial"
        "WMS" -> "Depósito (WMS)"
        "FINANCEIRO" -> "Financeiro"
        "LOJA2" -> "Loja 2"
        "PDVSERVIDOR" -> "Frente de Loja (PDVSERVIDOR)"
        else -> "Outro Módulo"
    }

    companion object {
        private const val CHUNK_SIZE_CHARS = 1450
        private const val CHUNK_OVERLAP_CHARS = 160

        private val TUTORIAL_HEADER_CODE_REGEX = Regex("^\\[TUTORIAL]\\s+(\\d{2}\\.\\d{2})\\b")
        private val VEJA_TUTORIAL_REGEX = Regex("(?i)Veja\\s+Tutorial\\s+([0-9.,\\se]+)")
        private val CODE_REGEX = Regex("\\d{2}\\.\\d{2}")

        private val PORTUGUESE_STOPWORDS = setOf(
            "a", "o", "as", "os", "de", "da", "do", "das", "dos", "e", "em", "no", "na",
            "nos", "nas", "para", "por", "com", "sem", "um", "uma", "uns", "umas", "que",
            "qual", "quais", "como", "onde", "quando", "porque", "se", "ou", "mas", "mais",
            "menos", "muito", "sobre", "isso", "isto", "esse", "essa", "este", "esta",
            "seu", "sua", "meu", "minha", "ao", "aos", "pelo", "pela", "tem", "ter",
            "ser", "foi", "sao", "pode", "fazer", "faz", "usar", "funciona", "quero",
            "preciso", "ajuda", "sistema", "solidcon", "programa", "tela"
        )

        // Expressões compostas do dia a dia da operação -> termos exatos da base Solidcon
        private val PHRASE_SYNONYMS: Map<String, List<String>> = mapOf(
            "bater caixa" to listOf("boletim", "turno", "sangria", "fechamento", "conferencia"),
            "bater o caixa" to listOf("boletim", "turno", "sangria", "fechamento", "conferencia"),
            "dar baixa" to listOf("baixa", "pagar", "receber", "boleto", "titulo"),
            "subir xml" to listOf("baixar", "xml", "manifestacao", "ciencia", "entrada", "nota", "fiscal"),
            "entrar nota" to listOf("baixar", "xml", "manifestacao", "ciencia", "entrada", "nota", "fiscal"),
            "entrar com nota" to listOf("baixar", "xml", "manifestacao", "ciencia", "entrada", "nota", "fiscal"),
            "dar entrada" to listOf("baixar", "xml", "manifestacao", "ciencia", "entrada", "nota", "fiscal"),
            "virar preco" to listOf("preco", "alteracao", "pendentes", "carga", "loja"),
            "virar o preco" to listOf("preco", "alteracao", "pendentes", "carga", "loja"),
            "mudar preco" to listOf("preco", "alteracao", "pendentes", "carga", "loja"),
            "mudar o preco" to listOf("preco", "alteracao", "pendentes", "carga", "loja"),
            "cupom preso" to listOf("nfce", "rejeitada", "contingencia", "inutilizacao"),
            "guardar palete" to listOf("enderecamento", "entradas", "uma", "armazenar", "baixa"),
            "guardar o palete" to listOf("enderecamento", "entradas", "uma", "armazenar", "baixa"),
            "passar no cartao" to listOf("tef", "pos", "modalidade", "sitef", "conciliacao"),
            "passar cartao" to listOf("tef", "pos", "modalidade", "sitef", "conciliacao"),
            "vale troca" to listOf("vale", "compra", "presente", "devolucao", "cupom"),
            "trocar produto" to listOf("devolucao", "cupom", "vale", "compra", "nota")
        )

        // Sinônimos de palavra única do dia a dia -> termos exatos da base Solidcon
        private val STORE_SYNONYMS: Map<String, List<String>> = mapOf(
            "vale" to listOf("compra", "presente", "devolucao", "cupom"),
            "devolver" to listOf("devolucao", "cupom", "vale", "compra", "nota"),
            "maquininha" to listOf("pos", "nsu", "econf", "cartao", "comprovante"),
            "maquininhas" to listOf("pos", "nsu", "econf", "cartao", "comprovante"),
            "maquina" to listOf("pos", "tef", "comprovante"),
            "boleto" to listOf("cnab", "cobranca", "remessa", "retorno", "baixa"),
            "boletos" to listOf("cnab", "cobranca", "remessa", "retorno", "baixa"),
            "etiqueta" to listOf("cartaz", "gondola", "codigo", "barras", "uma", "balanca"),
            "etiquetas" to listOf("cartaz", "gondola", "codigo", "barras", "uma", "balanca"),
            "rejeitado" to listOf("nfce", "rejeitada", "contingencia", "inutilizacao"),
            "rejeitada" to listOf("nfce", "rejeitada", "contingencia", "inutilizacao"),
            "rejeitados" to listOf("nfce", "rejeitada", "contingencia", "inutilizacao"),
            "rejeitadas" to listOf("nfce", "rejeitada", "contingencia", "inutilizacao"),
            "separar" to listOf("separacao", "expedicao", "ume", "carga", "corte"),
            "separacao" to listOf("expedicao", "ume", "carga", "corte"),
            "travado" to listOf("unlock", "destravar", "bloqueados", "bloqueado"),
            "travada" to listOf("unlock", "destravar", "bloqueados", "bloqueado"),
            "preso" to listOf("unlock", "destravar", "bloqueados", "bloqueado", "contingencia"),
            "presa" to listOf("unlock", "destravar", "bloqueados", "bloqueado", "contingencia"),
            "palete" to listOf("enderecamento", "entradas", "uma", "armazenar", "baixa"),
            "paletes" to listOf("enderecamento", "entradas", "uma", "armazenar", "baixa"),
            "tolerancia" to listOf("margem", "limite", "gramas", "peso", "verificacao"),
            "diferenca" to listOf("margem", "limite", "gramas", "divergencia"),
            "caixa" to listOf("pdv", "checkout", "boletim"),
            "caixas" to listOf("pdv", "checkout"),
            "atalho" to listOf("teclado", "direto", "funcao", "scan"),
            "atalhos" to listOf("teclado", "direto", "funcao", "scan"),
            "tecla" to listOf("teclado", "scan", "direto"),
            "teclas" to listOf("teclado", "scan", "direto"),
            "gondola" to listOf("etiqueta", "cartaz", "layout"),
            "autoatendimento" to listOf("self", "checkout", "sacola"),
            "selfcheckout" to listOf("self", "checkout", "margem"),
            "delivery" to listOf("ifood", "99food", "entrega", "carga"),
            "entregas" to listOf("dav", "carga", "zoneamento", "entregadores"),
            "cancelar" to listOf("cancelamento", "estorno", "inutilizacao"),
            "fechamento" to listOf("sangria", "boletim", "turno", "conferencia", "reducao"),
            "contagem" to listOf("inventario", "coletor", "coletagem"),
            "balanca" to listOf("peso", "tara", "fracionado", "gramas"),
            "clube" to listOf("fidelidade", "mercafacil", "desconto", "cpf"),
            "fidelidade" to listOf("clube", "bins", "cpf", "desconto"),
            "nota" to listOf("nfce", "nfe", "cupom", "contingencia", "rejeitada", "entrada"),
            "notas" to listOf("nfce", "nfe", "cupom", "contingencia", "rejeitada", "entrada"),
            "pagamento" to listOf("modalidade", "tef", "pos", "pix", "baixa"),
            "pagamentos" to listOf("modalidade", "tef", "pos", "pix", "baixa"),
            "convenio" to listOf("crediario", "baixa", "cliente"),
            "cracha" to listOf("operador", "biometria", "digital"),
            "biometria" to listOf("operador", "digital", "cracha")
        )

        private val NON_ALNUM_REGEX = Regex("[^a-z0-9_]+")
        private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

        fun build(sections: List<SecaoConhecimento>): SolidconRagIndex {
            val chunks = chunkSections(sections)
            val docLengths = IntArray(chunks.size)
            val postingLists = HashMap<String, MutableList<Posting>>(8192)
            val tutorialChunksByKey = HashMap<Pair<String, String>, MutableList<Int>>()
            var totalLen = 0L

            for (docIdx in chunks.indices) {
                val chunk = chunks[docIdx]

                val tutCode = chunk.tutorialCode
                if (tutCode != null) {
                    val key = chunk.sourceBase to tutCode
                    tutorialChunksByKey.getOrPut(key) { ArrayList(2) }.add(docIdx)
                }

                val titleTokens = tokenize("${chunk.sectionParent} ${chunk.sectionTitle}")
                val bodyTokens = tokenize(chunk.text)
                docLengths[docIdx] = bodyTokens.size.coerceAtLeast(1)
                totalLen += docLengths[docIdx]

                val titleCounts = HashMap<String, Int>()
                for (t in titleTokens) {
                    titleCounts[t] = (titleCounts[t] ?: 0) + 1
                }

                val bodyCounts = HashMap<String, Int>()
                for (t in bodyTokens) {
                    bodyCounts[t] = (bodyCounts[t] ?: 0) + 1
                }

                val allDocTerms = HashSet<String>(titleCounts.size + bodyCounts.size)
                allDocTerms.addAll(titleCounts.keys)
                allDocTerms.addAll(bodyCounts.keys)

                for (term in allDocTerms) {
                    val list = postingLists.getOrPut(term) { ArrayList(4) }
                    list.add(
                        Posting(
                            docIndex = docIdx,
                            bodyFreq = bodyCounts[term] ?: 0,
                            titleFreq = titleCounts[term] ?: 0
                        )
                    )
                }
            }

            val avgLen = if (chunks.isEmpty()) 1.0 else (totalLen.toDouble() / chunks.size).coerceAtLeast(1.0)
            val sortedVocab = postingLists.keys.sorted()

            return SolidconRagIndex(
                chunks = chunks,
                invertedIndex = postingLists,
                sortedVocab = sortedVocab,
                tutorialChunksByKey = tutorialChunksByKey,
                docLengths = docLengths,
                avgDocLength = avgLen
            )
        }

        /**
         * Extrai tokens relevantes (sem stopwords) para avaliar se uma pergunta
         * é curta/follow-up e precisa combinar contexto da mensagem anterior.
         */
        fun extractContentTokens(text: String): List<String> = tokenize(text)

        private fun sanitizeBlockForAi(section: SecaoConhecimento): String {
            val raw = section.conteudo.trim()
            // Ambas as bases reforçadas já são 100% amigáveis — preserva texto integral
            // sem remover botões, campos, abas ou quadros.
            return if (raw.startsWith(section.titulo)) raw else "${section.titulo}\n$raw"
        }

        private fun computePriorityBoost(section: SecaoConhecimento): Double {
            val t = section.titulo
            return when {
                t.startsWith("[TUTORIAL]") -> 1.85
                t.startsWith("[ROTA]") -> 1.70
                t.startsWith("[CASO]") -> 1.65
                t.startsWith("[CADEIA]") -> 1.55
                t.startsWith("[SUBTELA]") -> 1.50
                t.startsWith("[GRUPO]") || t.startsWith("[ABA CLASSICA]") -> 1.40
                t.startsWith("[TELA]") -> 1.05
                else -> 1.35
            }
        }

        private fun extractTutorialCode(title: String): String? {
            return TUTORIAL_HEADER_CODE_REGEX.find(title)?.groupValues?.getOrNull(1)
        }

        private fun extractReferencedTutorialCodes(rotaText: String): List<String> {
            val codes = ArrayList<String>(2)
            for (match in VEJA_TUTORIAL_REGEX.findAll(rotaText)) {
                val tail = match.groupValues[1]
                for (codeMatch in CODE_REGEX.findAll(tail)) {
                    codes.add(codeMatch.value)
                }
            }
            return codes
        }

        private fun chunkSections(sections: List<SecaoConhecimento>): List<KnowledgeChunk> {
            val result = ArrayList<KnowledgeChunk>(sections.size + 128)
            for (section in sections) {
                val isRawScreenDump = section.titulo.startsWith("[TELA]")
                val isCase = section.titulo.startsWith("[CASO]") ||
                    section.secaoPai.contains("DIAGNOSTICO", ignoreCase = true)
                val isChain = section.titulo.startsWith("[CADEIA]")
                val isTutorial = section.titulo.startsWith("[TUTORIAL]") || !isRawScreenDump
                val boost = computePriorityBoost(section)
                val tutCode = extractTutorialCode(section.titulo)

                val text = sanitizeBlockForAi(section)
                if (text.isEmpty()) continue

                if (text.length <= CHUNK_SIZE_CHARS) {
                    result.add(
                        KnowledgeChunk(
                            sectionParent = section.secaoPai,
                            sectionTitle = section.titulo,
                            text = text,
                            appTag = section.appTag,
                            isTutorial = isTutorial,
                            isTroubleshooting = isCase,
                            isChain = isChain,
                            isReinforced = section.isReinforced,
                            priorityBoost = boost,
                            sourceBase = section.origem,
                            tutorialCode = tutCode
                        )
                    )
                } else {
                    var start = 0
                    while (start < text.length) {
                        var end = min(text.length, start + CHUNK_SIZE_CHARS)
                        if (end < text.length) {
                            val nl = text.lastIndexOf('\n', end)
                            val dot = text.lastIndexOf(". ", end)
                            val cut = max(nl, dot)
                            if (cut > start + (CHUNK_SIZE_CHARS * 0.55).toInt()) {
                                end = cut + 1
                            }
                        }
                        val slice = text.substring(start, end).trim()
                        if (slice.isNotEmpty()) {
                            result.add(
                                KnowledgeChunk(
                                    sectionParent = section.secaoPai,
                                    sectionTitle = section.titulo,
                                    text = slice,
                                    appTag = section.appTag,
                                    isTutorial = isTutorial,
                                    isTroubleshooting = isCase,
                                    isChain = isChain,
                                    isReinforced = section.isReinforced,
                                    priorityBoost = boost,
                                    sourceBase = section.origem,
                                    tutorialCode = tutCode
                                )
                            )
                        }
                        if (end >= text.length) break
                        start = (end - CHUNK_OVERLAP_CHARS).coerceAtLeast(start + 220)
                    }
                }
            }
            return result
        }

        private fun expandQuery(rawQuery: String): ExpandedQuery {
            val normalized = normalizeText(rawQuery)
            val original = tokenizeNormalized(normalized).toSet()
            val synonyms = LinkedHashSet<String>()

            // 1. Expressões compostas (multi-palavra)
            for ((phrase, expansions) in PHRASE_SYNONYMS) {
                if (phrase in normalized) {
                    synonyms.addAll(expansions)
                }
            }

            // 2. Sinônimos por palavra
            for (token in original) {
                STORE_SYNONYMS[token]?.let { synonyms.addAll(it) }
            }

            synonyms.removeAll(original)
            return ExpandedQuery(originalTokens = original, synonymTokens = synonyms)
        }

        private fun normalizeText(text: String): String {
            return Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
                .replace(DIACRITICS_REGEX, "")
        }

        private fun tokenize(text: String): List<String> = tokenizeNormalized(normalizeText(text))

        private fun tokenizeNormalized(normalized: String): List<String> {
            return normalized
                .split(NON_ALNUM_REGEX)
                .filter { it.length >= 2 && it !in PORTUGUESE_STOPWORDS }
        }

        private fun isTroubleshootingQuery(query: String): Boolean {
            val q = normalizeText(query)
            return "erro" in q ||
                "nao aparece" in q ||
                "nao gera" in q ||
                "nao chega" in q ||
                "nao muda" in q ||
                "nao aplica" in q ||
                "nao obedece" in q ||
                "nao consigo" in q ||
                "nao fecha" in q ||
                "nao baixa" in q ||
                "nao bate" in q ||
                "nao libera" in q ||
                "barra" in q ||
                "divergencia" in q ||
                "rejeitad" in q ||
                "falh" in q ||
                "travad" in q ||
                "preso" in q ||
                "bloquead" in q ||
                "problema" in q
        }

        private fun isIntegrationQuery(query: String): Boolean {
            val q = normalizeText(query)
            return "interlig" in q ||
                "integr" in q ||
                "cadeia" in q ||
                "fluxo" in q ||
                "vai para" in q ||
                "envia para" in q ||
                "chega no" in q ||
                "chega na" in q ||
                "entre os" in q ||
                "entre modulos" in q ||
                "entre apps" in q ||
                "comunica" in q
        }
    }
}
