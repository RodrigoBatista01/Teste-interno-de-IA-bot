package com.example.domain

import com.example.data.BaseDeConhecimento
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalRagEngineTest {

    private fun loadProductionIndex(): SolidconRagIndex {
        val assetsDir = listOf(
            File("src/main/assets"),
            File("app/src/main/assets")
        ).first { it.isDirectory }

        val lojaPdvFile = File(assetsDir, BaseDeConhecimento.ARQUIVO_ASSET_LOJA2_PDV)
        val wmsFinComFile = File(assetsDir, BaseDeConhecimento.ARQUIVO_ASSET_WMS_FIN_COM)

        val sections = buildList {
            lojaPdvFile.bufferedReader(Charsets.UTF_8).use {
                addAll(BaseDeConhecimento.carregarBaseLoja2Pdv(it))
            }
            wmsFinComFile.bufferedReader(Charsets.UTF_8).use {
                addAll(BaseDeConhecimento.carregarBaseWmsFinCom(it))
            }
        }
        return SolidconRagIndex.build(sections)
    }

    @Test
    fun verifyReinforcedBasesAndRagSearch() {
        val index = loadProductionIndex()
        val counts = index.chunkCountByAppTag()

        println("CHUNK_COUNTS_START")
        for (tag in listOf("COMERCIAL", "WMS", "FINANCEIRO", "LOJA2", "PDVSERVIDOR", "GERAL")) {
            println("$tag=${counts[tag] ?: 0}")
        }
        println("TOTAL=${index.totalChunks}")
        println("CHUNK_COUNTS_END")

        assertTrue((counts["COMERCIAL"] ?: 0) > 100)
        assertTrue((counts["WMS"] ?: 0) > 50)
        assertTrue((counts["FINANCEIRO"] ?: 0) > 100)
        assertTrue((counts["LOJA2"] ?: 0) > 50)
        assertTrue((counts["PDVSERVIDOR"] ?: 0) > 200)
        assertTrue((counts["GERAL"] ?: 0) > 10)

        // 1. Phrase synonym + [ROTA] -> [TUTORIAL] resolution (WMS)
        val wmsRes = index.searchWithCrossModule("como guardar palete no deposito?", "WMS")
        assertTrue(
            "Expected WMS Tutorial 03.03 in primary context",
            wmsRes.primaryContext.contains("[TUTORIAL] 03.03")
        )

        // 2. Phrase synonym + [ROTA] -> [TUTORIAL] resolution (Comercial)
        val comRes = index.searchWithCrossModule("como subir xml da nota?", "COMERCIAL")
        assertTrue(
            "Expected Comercial Tutorial 03.32 in primary context",
            comRes.primaryContext.contains("[TUTORIAL] 03.32")
        )

        // 3. Phrase synonym + [ROTA] -> [TUTORIAL] resolution (Financeiro)
        val finRes = index.searchWithCrossModule("como bater caixa e conferir turno?", "FINANCEIRO")
        assertTrue(
            "Expected Financeiro Tutorial 03.17 in primary context",
            finRes.primaryContext.contains("[TUTORIAL] 03.17")
        )

        // 4. Short follow-up context ("e no self?" after scale tolerance question)
        val followUpRes = index.searchWithCrossModule(
            query = "e no self?",
            primaryAppTag = "PDVSERVIDOR",
            secondaryQuery = "como altero a tolerancia da balanca?",
            secondaryQueryWeight = 0.55
        )
        assertTrue(
            "Expected Self-Checkout scale context",
            followUpRes.primaryContext.contains("Self", ignoreCase = true) &&
                (followUpRes.primaryContext.contains("balança", ignoreCase = true) ||
                    followUpRes.primaryContext.contains("peso", ignoreCase = true))
        )

        // 5. SECAO 01 meta rules must NOT be indexed
        val metaRes = index.searchWithCrossModule("COMO USAR ESTA BASE E REGRAS DE RESPOSTA OBJETIVA", "WMS")
        assertFalse(metaRes.primaryContext.contains("SECAO 01"))

        // 6. [CADEIA] surfaces for integration questions
        val chainRes = index.searchWithCrossModule(
            "como funciona a interligacao de preco do comercial ate o caixa?",
            "COMERCIAL"
        )
        assertTrue(
            "Expected [CADEIA] in primary context for integration query",
            chainRes.primaryContext.contains("[CADEIA]")
        )
    }
}
