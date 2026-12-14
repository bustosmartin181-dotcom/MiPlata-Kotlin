package com.miplata.kotlin.ia

import com.miplata.kotlin.nucleo.Estado
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiTest {
    @Test fun elContextoTieneLosDatos() {
        val S = Estado.desdeJson(Json.parseToJsonElement("""{"sueldo":300000,"previo":0,"start":"2026-11-01","end":"2026-12-01","nombre":"Martín",
            "ingresos":[{"cat":"Sueldo","a":300000}],"items":[{"n":"Alquiler","a":60000,"p":true}],
            "spent":[{"id":1,"date":"2026-11-02","amt":5000,"note":"tortas","cat":"Comida"},{"id":2,"date":"2026-11-03","amt":-2000,"note":"Orlando"}],"recal":null}""").jsonObject)
        val c = Gemini.contexto(S)
        listOf("Martín", "Alquiler $60.000 (pagado)", "2026-11-02 $5.000 Comida tortas", "-$2.000", "Base por día").forEach {
            assertTrue("falta: $it\n$c", c.contains(it)) }
    }

    @Test fun paraBuscarEnGooglePrimeroLos25YDespuesLos3() {
        /* Los 2.5 buscan gratis (si tu clave todavía los tiene); si Google los apagó, se prueban los Gemini 3 */
        val orden = Gemini.ordenModelos(null, buscar = true)
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-flash-lite"), orden.take(2))
        assertTrue(orden.contains("gemini-3.5-flash-lite"))
        assertEquals(orden.size, orden.distinct().size)
    }

    @Test fun elModeloDeLaCharlaNoSeMeteEnLaBusqueda() {
        /* Si para charlar anduvo "gemini-3.6-flash" (no está en la lista para buscar), no cambia el orden para buscar */
        assertEquals(Gemini.MODELOS_BUSQUEDA, Gemini.ordenModelos("gemini-3.6-flash", buscar = true))
        /* El que anduvo buscando se prueba primero la próxima vez */
        val o = Gemini.ordenModelos("gemini-3.5-flash-lite", buscar = true)
        assertEquals("gemini-3.5-flash-lite", o.first()); assertEquals(Gemini.MODELOS_BUSQUEDA.size, o.size)
    }

    @Test fun paraCharlarSigueIgualQueAntes() {
        val orden = Gemini.ordenModelos(null, buscar = false)
        assertEquals("gemini-flash-latest", orden.first())
        assertEquals("gemini-3.6-flash", Gemini.ordenModelos("gemini-3.6-flash", buscar = false).first())
    }

    @Test fun siGoogleCambiaLosNombresSeEligenLosFlashQueEscriben() {
        val lista = """{"models":[
            {"name":"models/gemini-4.0-flash","supportedGenerationMethods":["generateContent","countTokens"]},
            {"name":"models/gemini-4.0-flash-lite","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-4.1-flash-preview-02-2027","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-3.9-flash","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-4.0-pro","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-4.0-flash-tts","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-4.0-flash-live","supportedGenerationMethods":["bidiGenerateContent"]},
            {"name":"models/gemini-embedding-001","supportedGenerationMethods":["embedContent"]},
            {"name":"models/gemini-4.2-flash","supportedActions":["generateContent"]},
            {"name":"models/gemini-4.3-flash","supportedActions":["countTokens"]}
        ]}"""
        assertEquals(listOf("gemini-4.2-flash", "gemini-4.0-flash", "gemini-4.0-flash-lite", "gemini-3.9-flash", "gemini-4.1-flash-preview-02-2027"),
            Gemini.elegirDeLaLista(lista))
    }

    @Test fun siLaListaVieneRotaNoSeRompeNada() {
        assertEquals(emptyList<String>(), Gemini.elegirDeLaLista("no es json"))
        assertEquals(emptyList<String>(), Gemini.elegirDeLaLista("""{"error":{"code":403}}"""))
    }

    @Test fun paraLaCharlaPorVozSeEligenLosQueHablanEnVivo() {
        val lista = """{"models":[
            {"name":"models/gemini-4.0-flash","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-3.5-flash-live-preview","supportedGenerationMethods":["bidiGenerateContent","countTokens"]},
            {"name":"models/gemini-4.0-flash-live","supportedGenerationMethods":["bidiGenerateContent"]},
            {"name":"models/gemini-4.0-flash-preview-tts","supportedGenerationMethods":["bidiGenerateContent"]},
            {"name":"models/gemini-4.1-flash-native-audio"}
        ]}"""
        assertEquals(listOf("gemini-4.1-flash-native-audio", "gemini-4.0-flash-live", "gemini-3.5-flash-live-preview"),
            Gemini.elegirDeLaLista(lista, vivo = true))
        /* Y para escribir no se meten los de voz */
        assertEquals(listOf("gemini-4.0-flash"), Gemini.elegirDeLaLista(lista))
    }
}
