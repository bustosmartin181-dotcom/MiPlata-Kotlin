package com.miplata.kotlin.ia

import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PoeTest {
    @Test fun elPedidoTieneFormatoOpenAIConImagen() {
        val c = Json.parseToJsonElement(Poe.cuerpo("Gemini-3.5-Flash", "Sos útil",
            listOf(Gemini.Mensaje(true, "hola"), Gemini.Mensaje(false, "qué tal"), Gemini.Mensaje(true, "leé esto")),
            byteArrayOf(1, 2, 3), "image/png", 0.1, 100)).jsonObject
        assertEquals("Gemini-3.5-Flash", c["model"]!!.jsonPrimitive.content)
        val m = c["messages"]!!.jsonArray
        assertEquals(listOf("system", "user", "assistant", "user"), m.map { it.jsonObject["role"]!!.jsonPrimitive.content })
        val ultima = m.last().jsonObject["content"]!!.jsonArray
        assertEquals("leé esto", ultima[0].jsonObject["text"]!!.jsonPrimitive.content)
        assertEquals("data:image/png;base64,AQID", ultima[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content)
        assertEquals("hola", m[1].jsonObject["content"]!!.jsonPrimitive.content)
    }

    @Test fun leeLaRespuesta() {
        assertEquals("Hola!", Poe.leerTexto("""{"choices":[{"message":{"role":"assistant","content":" Hola! "}}]}"""))
        assertEquals("", Poe.leerTexto("""{"error":{"message":"x"}}"""))
    }

    @Test fun eligeModelosBaratosQueVenImagenes() {
        val lista = """{"data":[{"id":"GPT-5.5","architecture":{"input_modalities":["text","image"]}},
            {"id":"Claude-Haiku-9","architecture":{"input_modalities":["text","image"]}},
            {"id":"Gemini-9-Flash","architecture":{"input_modalities":["text","image"]}},
            {"id":"Texto-mini","architecture":{"input_modalities":["text"]}},
            {"id":"GPT-Image-mini","architecture":{"input_modalities":["text","image"]}}]}"""
        assertEquals(listOf("Gemini-9-Flash", "Claude-Haiku-9"), Poe.elegirDeLaLista(lista))
    }

    @Test fun elModeloQueAndovoVaPrimero() {
        assertEquals("GPT-5-mini", Poe.ordenModelos("GPT-5-mini").first())
        assertEquals(Poe.MODELOS.size, Poe.ordenModelos("GPT-5-mini").size)
    }

    @Test fun siGeminiFallaUsaPoe() {
        assertEquals("poe", IA.conRespaldo(true, { throw Gemini.ErrorLimite() }, { "poe" }))
        assertEquals("Poe", IA.ultima)
        assertEquals("gemini", IA.conRespaldo(true, { "gemini" }, { fail("no debía llamar a Poe"); "" }))
    }

    @Test fun sinClaveDePoeQuedaElErrorDeGemini() {
        try { IA.conRespaldo(false, { throw Gemini.ErrorLimite() }, { "poe" }); fail() }
        catch (e: Gemini.ErrorLimite) { }
    }

    @Test fun siFallanLosDosExplicaAmbos() {
        try { IA.conRespaldo(true, { throw Gemini.ErrorIA("g mal") }, { throw Gemini.ErrorIA("p mal") }); fail() }
        catch (e: Gemini.ErrorIA) { assertTrue(e.message!!.contains("g mal") && e.message!!.contains("p mal")) }
    }
}
