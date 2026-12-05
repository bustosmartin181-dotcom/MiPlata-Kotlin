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

    @Test fun paraBuscarEnGoogleSoloUsaLosQueBuscanGratis() {
        /* Gemini 3 no busca en Google con la clave gratis: nunca se tiene que probar para buscar */
        val orden = Gemini.ordenModelos(null, buscar = true)
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-flash-lite"), orden)
        assertTrue(orden.none { it.startsWith("gemini-3") || it == "gemini-flash-latest" })
    }

    @Test fun elModeloDeLaCharlaNoSeMeteEnLaBusqueda() {
        /* Si para charlar anduvo "gemini-flash-latest", eso no cambia los modelos para buscar */
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-flash-lite"), Gemini.ordenModelos("gemini-flash-latest", buscar = true))
        /* El que anduvo buscando se prueba primero la próxima vez */
        assertEquals(listOf("gemini-2.5-flash-lite", "gemini-2.5-flash"), Gemini.ordenModelos("gemini-2.5-flash-lite", buscar = true))
    }

    @Test fun paraCharlarSigueIgualQueAntes() {
        val orden = Gemini.ordenModelos(null, buscar = false)
        assertEquals("gemini-flash-latest", orden.first())
        assertEquals("gemini-3.6-flash", Gemini.ordenModelos("gemini-3.6-flash", buscar = false).first())
    }
}
