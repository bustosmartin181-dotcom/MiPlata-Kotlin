package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class HomeToGoTest {
    private val final = "https://www.hometogo.com/rental/f28a9e24ed3cb94f?adults=2&arrival=2027-01-03&c=ARS&campaign=app%2Fandroid%2Fshare%2Fshare_from_details%2Fsingle_offer&duration=5&ept=bf&freeCancellation=1&hl=es_ES&location=5c17cae4d5ea6&maxPricePerNight=87454ARS&pricetype=totalPrice&properties%5B%5D=internet"

    @Test fun leeFechasYHuespedes() {
        val l = LinkAlojamiento.leerUrl(final)
        assertEquals("2027-01-03", l.entrada); assertEquals("2027-01-08", l.salida); assertEquals(5, l.noches)
        assertEquals(2, l.huespedes)
        assertNull(l.lugar)                                   // "5c17cae4d5ea6" no es un lugar
        assertNull(l.total)                                   // maxPricePerNight es un filtro, no el precio
    }

    @Test fun conoceElSitioYElLinkCorto() {
        val c = LinkAlojamiento.extraer("Échale un vistazo al alquiler vacacional que he encontrado en HomeToGo: https://home.tg/go/v05vz35sy")!!
        assertEquals("https://home.tg/go/v05vz35sy", c.link)
        assertEquals("HomeToGo", LinkAlojamiento.sitio(c.link).nombre)
        assertTrue(LinkAlojamiento.esComparador(final))
        assertEquals("", c.nombre)
    }
}
