package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class DocumentosTest {
    @Test fun idaYVueltaPorJson() {
        val l = listOf(Documento("d1", "DNI Martin", "🪪", "", listOf("d1-1.jpg", "d1-2.jpg")),
            Documento("d2", "Seguro para Chile", "🛡️", "vence 31/01/2027"))
        val o = JsonObject(mapOf(Documentos.CLAVE to Documentos.aJson(l)))
        assertEquals(l, Documentos.leer(o))
        assertEquals(emptyList<Documento>(), Documentos.leer(null))
    }

    @Test fun noAceptaRutasRaras() {
        assertTrue(Documentos.nombreSeguro("d1-1734512.jpg"))
        assertFalse(Documentos.nombreSeguro("../viajes.json"))
        assertFalse(Documentos.nombreSeguro("a/b.jpg"))
        assertFalse(Documentos.nombreSeguro(".oculto"))
        assertFalse(Documentos.nombreSeguro(""))
        val o = Json.parseToJsonElement("""{"documentos":[{"id":"d1","n":"x","f":["../../x","ok.jpg"]},{"n":"sin id"}]}""").jsonObject
        val l = Documentos.leer(o)
        assertEquals(1, l.size)
        assertEquals(listOf("ok.jpg"), l[0].fotos)
    }

    @Test fun detalle() {
        assertEquals("sin foto", Documentos.detalle(Documento("a", "x")))
        assertEquals("1 foto", Documentos.detalle(Documento("a", "x", fotos = listOf("a.jpg"))))
        assertEquals("2 fotos · vence 1/2", Documentos.detalle(Documento("a", "x", nota = "vence 1/2", fotos = listOf("a.jpg", "b.jpg"))))
    }
}
