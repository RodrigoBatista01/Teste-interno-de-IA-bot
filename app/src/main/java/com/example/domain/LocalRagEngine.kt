package com.example.domain

import com.example.data.SecaoConhecimento
import java.text.Normalizer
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
    val isReinforced: Boolean,
    val priorityBoost: Double
)

private data class Posting(
    val docIndex: Int,
    val bodyFreq: Int,
    val titleFreq: Int
)

data class RagSearchResult(
    val primaryContext: String,
    val relatedOtherModulesContext: String
)

/**
 * Índice invertido local (BM25 em memória) compilado uma única vez.
 * Prioriza os roteiros reforçados, sinônimos do dia a dia, tutoriais passo a passo
 * e casos de diagnóstico, removendo linhas técnicas cruas apenas da base legada.
 */
class SolidconRagIndex private constructor(
    private val chunks: List<KnowledgeChunk>,
    private val invertedIndex: Map<String, List<Posting>>,
    private val docLengths: IntArray,
    private val avgDocLength: Double
) {
    fun searchWithCrossModule(
        query: String,
        primaryAppTag: String,
        maxPrimaryChunks: Int = 7,
        maxPrimaryChars: Int = 8400,
        maxCrossChunks: Int = 2,
        maxCrossChars: Int = 2000
    ): RagSearchResult {
        if (chunks.isEmpty()) return RagSearchResult("", "")

        val baseTokens = tokenize(query)
        val expandedTokens = expandQuerySynonyms(baseTokens)
        if (expandedTokens.isEmpty()) {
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

        val prefersTroubleshooting = isTroubleshootingQuery(query)
        val originalTokenSet = baseTokens.toSet()
        val uniqueQuery = expandedTokens.distinct()

        val rawScores = DoubleArray(chunks.size)
        val docCount = chunks.size.toDouble()
        val k1 = 1.5
        val b = 0.75

        for (qTerm in uniqueQuery) {
            val termWeight = if (qTerm in originalTokenSet) 1.0 else 0.72
            val exactPostings = invertedIndex[qTerm]
            if (exactPostings != null) {
                accumulateScore(exactPostings, docCount, k1, b, weightMultiplier = termWeight, scores = rawScores)
            }

            // Light prefix matching for Portuguese inflections on original user words
            if (qTerm in originalTokenSet && qTerm.length >= 4) {
                var prefixHits = 0
                for ((vocabTerm, postings) in invertedIndex) {
                    if (vocabTerm == qTerm) continue
                    if (vocabTerm.startsWith(qTerm) || (vocabTerm.length >= 5 && qTerm.startsWith(vocabTerm))) {
                        accumulateScore(postings, docCount, k1, b, weightMultiplier = 0.60, scores = rawScores)
                        prefixHits++
                        if (prefixHits >= 8) break
                    }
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

            if (chunk.appTag == primaryAppTag || chunk.appTag == "GERAL") {
                val primaryWeight = if (chunk.appTag == primaryAppTag) 1.65 else 0.90
                primaryScored.add(i to (adjusted * primaryWeight))
            } else {
                crossScored.add(i to adjusted)
            }
        }

        primaryScored.sortByDescending { it.second }
        crossScored.sortByDescending { it.second }

        val topPrimaryRaw = primaryScored.firstOrNull()?.let { rawScores[it.first] } ?: 0.0
        val primaryChunks = if (primaryScored.isNotEmpty()) {
            primaryScored.take(maxPrimaryChunks).map { chunks[it.first] }
        } else {
            chunks
                .filter { it.appTag == primaryAppTag }
                .sortedByDescending { it.priorityBoost }
                .take(maxPrimaryChunks)
        }

        // Only surface cross-module chunks when they genuinely match the user's topic strongly
        val crossThreshold = (topPrimaryRaw * 0.50).coerceAtLeast(2.2)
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

        private val PORTUGUESE_STOPWORDS = setOf(
            "a", "o", "as", "os", "de", "da", "do", "das", "dos", "e", "em", "no", "na",
            "nos", "nas", "para", "por", "com", "sem", "um", "uma", "uns", "umas", "que",
            "qual", "quais", "como", "onde", "quando", "porque", "se", "ou", "mas", "mais",
            "menos", "muito", "sobre", "isso", "isto", "esse", "essa", "este", "esta",
            "seu", "sua", "meu", "minha", "ao", "aos", "pelo", "pela", "tem", "ter",
            "ser", "foi", "sao", "pode", "fazer", "faz", "usar", "funciona", "quero",
            "preciso", "ajuda", "sistema", "solidcon", "programa", "tela"
        )

        // Everyday store slang -> exact Solidcon terms so searches hit tutorials/params reliably
        private val STORE_SYNONYMS: Map<String, List<String>> = mapOf(
            "maquininha" to listOf("pos", "nsu", "econf", "cartao"),
            "maquininhas" to listOf("pos", "nsu", "econf", "cartao"),
            "maquina" to listOf("pos", "tef"),
            "tolerancia" to listOf("margem", "limite", "gramas", "peso", "verificacao"),
            "diferenca" to listOf("margem", "limite", "gramas", "divergencia"),
            "caixa" to listOf("pdv", "checkout"),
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
            "fechamento" to listOf("sangria", "boletim", "reducao", "cupom"),
            "contagem" to listOf("inventario", "coletor", "coletagem"),
            "balanca" to listOf("peso", "tara", "fracionado", "gramas"),
            "clube" to listOf("fidelidade", "mercafacil", "desconto", "cpf"),
            "fidelidade" to listOf("clube", "bins", "cpf", "desconto"),
            "nota" to listOf("nfce", "nfe", "cupom", "contingencia", "rejeitada"),
            "notas" to listOf("nfce", "nfe", "cupom", "contingencia", "rejeitada"),
            "pagamento" to listOf("modalidade", "tef", "pos", "pix"),
            "pagamentos" to listOf("modalidade", "tef", "pos", "pix"),
            "convenio" to listOf("crediario", "baixa", "cliente"),
            "cracha" to listOf("operador", "biometria", "digital"),
            "biometria" to listOf("operador", "digital", "cracha"),
            "travado" to listOf("unlock", "destravar", "contingencia"),
            "travada" to listOf("unlock", "destravar", "contingencia")
        )

        private val NON_ALNUM_REGEX = Regex("[^a-z0-9_]+")
        private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

        // Programmer-only lines stripped ONLY from legacy [TELA] entries
        private val TECHNICAL_LINE_PREFIXES = listOf(
            "- Metodos",
            "- Ligacoes Logicas:",
            "- Tabelas SQL:",
            "- Grupos:",
            "- Combos",
            "- Campos",
            "- Flags/Checks",
            "- Botoes:",
            "- Grids:",
            "- Abas:",
            "- Opcoes Radio:"
        )

        fun build(sections: List<SecaoConhecimento>): SolidconRagIndex {
            val chunks = chunkSections(sections)
            val docLengths = IntArray(chunks.size)
            val postingLists = HashMap<String, MutableList<Posting>>(8192)
            var totalLen = 0L

            for (docIdx in chunks.indices) {
                val chunk = chunks[docIdx]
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
            return SolidconRagIndex(
                chunks = chunks,
                invertedIndex = postingLists,
                docLengths = docLengths,
                avgDocLength = avgLen
            )
        }

        private fun sanitizeBlockForAi(section: SecaoConhecimento): String {
            val raw = section.conteudo.trim()
            if (section.isReinforced) {
                // Reinforced entries are already 100% friendly Portuguese
                return if (raw.startsWith(section.titulo)) raw else "${section.titulo}\n$raw"
            }

            if (!section.titulo.startsWith("[TELA]")) {
                return "${section.titulo}\n$raw"
            }

            // Legacy base: strip programmer-only dump lines from [TELA]
            val keptLines = raw.lines().filter { line ->
                val trimmed = line.trim()
                trimmed.isNotEmpty() && TECHNICAL_LINE_PREFIXES.none { trimmed.startsWith(it) }
            }
            return keptLines.joinToString("\n").trim()
        }

        private fun computePriorityBoost(section: SecaoConhecimento): Double {
            val t = section.titulo
            if (section.isReinforced) {
                return when {
                    t.startsWith("[TUTORIAL]") -> 1.85
                    t.startsWith("[ROTA]") -> 1.70
                    t.startsWith("[CASO]") -> 1.65
                    t.startsWith("[SUBTELA]") -> 1.50
                    t.startsWith("[GRUPO]") || t.startsWith("[ABA CLASSICA]") -> 1.40
                    t.startsWith("[TELA]") -> 1.05
                    else -> 1.35
                }
            }
            val isRawScreenDump = t.startsWith("[TELA]")
            val isRawModuleDump = t.startsWith("[MODULO]")
            return when {
                t.startsWith("[CASO]") -> 1.50
                !isRawScreenDump && !isRawModuleDump -> 1.55
                else -> 1.0
            }
        }

        private fun chunkSections(sections: List<SecaoConhecimento>): List<KnowledgeChunk> {
            val result = ArrayList<KnowledgeChunk>(sections.size + 128)
            for (section in sections) {
                val isRawScreenDump = section.titulo.startsWith("[TELA]")
                val isRawModuleDump = section.titulo.startsWith("[MODULO]")
                val isCase = section.titulo.startsWith("[CASO]") ||
                    section.secaoPai.contains("DIAGNOSTICO", ignoreCase = true)
                val isTutorial = section.titulo.startsWith("[TUTORIAL]") ||
                    (!isRawScreenDump && !isRawModuleDump)
                val boost = computePriorityBoost(section)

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
                            isReinforced = section.isReinforced,
                            priorityBoost = boost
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
                                    isReinforced = section.isReinforced,
                                    priorityBoost = boost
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

        private fun expandQuerySynonyms(tokens: List<String>): List<String> {
            if (tokens.isEmpty()) return tokens
            val out = ArrayList<String>(tokens.size + 8)
            out.addAll(tokens)
            for (t in tokens) {
                val syns = STORE_SYNONYMS[t]
                if (syns != null) {
                    out.addAll(syns)
                }
            }
            return out
        }

        private fun normalizeText(text: String): String {
            return Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
                .replace(DIACRITICS_REGEX, "")
        }

        private fun tokenize(text: String): List<String> {
            val normalized = normalizeText(text)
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
                "barra" in q ||
                "divergencia" in q ||
                "rejeitad" in q ||
                "falh" in q ||
                "travad" in q ||
                "problema" in q
        }
    }
}
