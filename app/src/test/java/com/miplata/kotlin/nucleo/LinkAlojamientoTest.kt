package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LinkAlojamientoTest {
    @Test fun saca_el_link_y_el_nombre_de_lo_que_comparte_airbnb() {
        val c = LinkAlojamiento.extraer("Mirá este alojamiento en Airbnb: Cabaña en Las Grutas · ★4,93 · 1 dormitorio https://www.airbnb.com.ar/rooms/12345?source=share.")!!
        assertEquals("https://www.airbnb.com.ar/rooms/12345?source=share", c.link)
        assertEquals("Cabaña en Las Grutas · ★4,93 · 1 dormitorio", c.nombre)
        assertEquals("Cabaña en Las Grutas" to "★4,93 · 1 dormitorio", LinkAlojamiento.partes(c.nombre))
    }

    @Test fun asunto_y_texto_en_renglones_distintos() {
        val c = LinkAlojamiento.extraer("Depto frente al mar\nCheck out this place on Airbnb: https://abnb.me/AbCd")!!
        assertEquals("https://abnb.me/AbCd", c.link)
        assertEquals("Depto frente al mar", c.nombre)
        assertEquals("Airbnb", LinkAlojamiento.sitio(c.link).nombre)
    }

    @Test fun solo_el_link() {
        val c = LinkAlojamiento.extraer("https://www.booking.com/Share-xY12z")!!
        assertEquals("", c.nombre)
        assertEquals("Booking", LinkAlojamiento.sitio(c.link).nombre)
        assertEquals("booking.com", LinkAlojamiento.dominio(c.link))
        assertNull(LinkAlojamiento.extraer("hola, sin link"))
    }

    @Test fun otros_sitios_usan_el_dominio() {
        assertEquals("Cabanaslasgrutas", LinkAlojamiento.sitio("https://cabanaslasgrutas.com.ar/x").nombre)
        assertEquals("Google Maps", LinkAlojamiento.sitio("https://maps.app.goo.gl/abc").nombre)
    }

    @Test fun lee_la_ubicacion_de_la_pagina() {
        assertEquals(-40.8105 to -65.0862, LinkAlojamiento.leerUbicacion("""..."pdpType":"x","lat":-40.8105,"lng":-65.0862,"zoom":14..."""))
        assertEquals(-40.81 to -65.09, LinkAlojamiento.leerUbicacion("""<a data-atlas-latlng="-40.810,-65.090" href>"""))
        assertEquals(-40.81 to -65.09, LinkAlojamiento.leerUbicacion("""{"@type":"Place","latitude":"-40.810","longitude":"-65.090"}"""))
        assertNull(LinkAlojamiento.leerUbicacion("""{"lat":0.000,"lng":0.000}"""))
        assertEquals(-40.81 to -65.09, LinkAlojamiento.leerUbicacion("""<meta name="geo.position" content="-40.810;-65.090">"""))
        assertEquals(-40.81 to -65.09, LinkAlojamiento.leerUbicacion("""<iframe src="https://maps.google.com/maps?q=-40.810,-65.090&z=15">"""))
        assertEquals(-40.81 to -65.09, LinkAlojamiento.leerUbicacion("""{"coordinates":{"latitude":-40.810,"longitude":-65.090}}"""))
        assertEquals("Vrbo", LinkAlojamiento.sitio("https://www.vrbo.com/123").nombre)
        assertEquals("Hoteles.com", LinkAlojamiento.sitio("https://ar.hoteles.com/ho1").nombre)
        assertNull(LinkAlojamiento.leerUbicacion("<html>nada</html>"))
    }

    @Test fun guarda_el_link_en_el_viaje_y_lo_conserva() {
        val grutas = Vacaciones(destino = "Las Grutas", linkAloj = "", dias = 7)
        val bari = Vacaciones(destino = "Bariloche", dias = 5)
        val o = JsonObject(mapOf(Vacaciones.CLAVE to grutas.aJson(), Vacaciones.CLAVE_OTROS to JsonArray(listOf(bari.aJson()))))
        /* en el abierto */
        val a = JsonObject(o + Vacaciones.conLink(o, null, "https://abnb.me/x", "Cabaña"))
        assertEquals("https://abnb.me/x", Vacaciones.desde(a).linkAloj)
        assertEquals("Cabaña", Vacaciones.desde(a).nombreAloj)
        assertFalse(Vacaciones.desde(a).alojBuscado)
        /* en otro viaje: queda guardado ahí y pasa a ser el abierto */
        val b = JsonObject(o + Vacaciones.conLink(o, 0, "https://booking.com/y", ""))
        assertEquals("Bariloche", Vacaciones.desde(b).destino)
        assertEquals("https://booking.com/y", Vacaciones.desde(b).linkAloj)
        assertEquals(listOf("Las Grutas"), Vacaciones.otros(b).map { it.destino })
        /* ida y vuelta por JSON */
        val v = grutas.copy(linkAloj = "https://abnb.me/x", alojLat = -40.81, alojLon = -65.09, alojBuscado = true)
        assertEquals(v, Vacaciones.desde(JsonObject(mapOf(Vacaciones.CLAVE to v.aJson()))))
    }
}
