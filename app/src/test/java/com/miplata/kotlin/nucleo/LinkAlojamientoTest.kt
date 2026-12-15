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

class LecturaAlojamientoTest {
    @Test fun fechas_y_huespedes_del_link() {
        val l = LinkAlojamiento.leerUrl("https://www.airbnb.com.ar/rooms/1312645753307844595?check_in=2027-01-02&check_out=2027-01-07&adults=2&children=0&pets=1&s=76")
        assertEquals("2027-01-02", l.entrada); assertEquals("2027-01-07", l.salida)
        assertEquals(5, l.noches); assertEquals(2, l.huespedes); assertEquals(true, l.mascotas)
        val b = LinkAlojamiento.leerUrl("https://www.booking.com/hotel/cl/x.es.html?checkin=2027-01-02;checkout=2027-01-07&group_adults=2")
        assertEquals("2027-01-02", b.entrada)
        assertNull(LinkAlojamiento.leerUrl("https://www.airbnb.com.ar/rooms/1?unique_share_id=d6&s=76").entrada)
    }

    @Test fun precio_por_noches_como_lo_muestra_airbnb() {
        val (total, noche, mon) = LinkAlojamiento.leerPrecio("""<s>$ 230 USD</s> <span>$ 209 USD</span><div>Por 5 noches · 2 – 7 de ene</div>""", "airbnb.com.ar")
        assertEquals(209.0, total!!, 0.001); assertNull(noche); assertEquals("USD", mon)
        val (t2, _, m2) = LinkAlojamiento.leerPrecio("""Total "$ 1.250.000 en total" """, "airbnb.com.ar")
        assertEquals(1_250_000.0, t2!!, 0.001); assertEquals("ARS", m2)
        val (_, n3, m3) = LinkAlojamiento.leerPrecio("""US$ 80 por noche""", "booking.com")
        assertEquals(80.0, n3!!, 0.001); assertEquals("USD", m3)
    }

    @Test fun titulo_de_la_pagina() {
        assertEquals("A pasos de todos", LinkAlojamiento.leerTitulo("""<meta property="og:title" content="A pasos de todos - Airbnb">"""))
    }

    @Test fun captura_leida_por_la_ia() {
        val l = LinkAlojamiento.desdeIA("""```json
{"titulo":"A pasos de todos","lugar":"La Serena, Chile","entrada":"2027-01-02","salida":"2027-01-07","noches":5,"huespedes":2,"total":209,"porNoche":null,"moneda":"usd","limpieza":null,"cargos":null}
```""")!!
        assertEquals(5, l.noches); assertEquals(41.8, l.precioNoche!!, 0.001); assertEquals("USD", l.moneda)
        assertEquals("A pasos de todos · La Serena, Chile", l.titulo)
        assertNull(LinkAlojamiento.desdeIA("no sé"))
    }

    @Test fun lo_leido_se_pasa_al_viaje() {
        val l = LinkAlojamiento.Lectura(titulo = "A pasos de todos", entrada = "2027-01-02", salida = "2027-01-07", total = 209.0, moneda = "USD",
            lugar = Ruta.Lugar(0.0, 0.0, "La Serena, Chile"))
        val v = Vacaciones.conLectura(Vacaciones(), l)
        assertEquals("2027-01-02", v.fechaIda); assertEquals(5, v.dias)
        assertEquals("La Serena, Chile", v.destino); assertEquals("A pasos de todos", v.nombreAloj)
        val a = v.alojamiento!!
        assertEquals(41.8, a.monto, 0.001); assertEquals("USD", a.moneda); assertTrue(a.porDia)
        /* lo que ya tenía el viaje no se pisa con vacío */
        assertEquals("Las Grutas", Vacaciones.conLectura(Vacaciones(destino = "Las Grutas"), l).destino)
    }
}

class ComparadoresTest {
    @Test fun cozycozy_el_link_que_paso_martin() {
        val link = "https://www.cozycozy.com/ar/shared?path=%2Far%2Fsearch%2FLa%2520Serena%252C%2520Chile%2F2027-01-03%2F2027-01-09%2F1-2-0%2Fresults(details%3Adetails%2F72151276%2Fdetails)"
        val l = LinkAlojamiento.leerUrl(link)
        assertEquals("La Serena, Chile", l.lugar!!.nombre)
        assertEquals("2027-01-03", l.entrada); assertEquals("2027-01-09", l.salida)
        assertEquals(6, l.noches); assertEquals(2, l.huespedes)
        assertTrue(LinkAlojamiento.esComparador(link))
        assertEquals("Cozycozy", LinkAlojamiento.sitio(link).nombre)
    }

    @Test fun kayak_y_otros_por_las_fechas_del_link() {
        val l = LinkAlojamiento.leerUrl("https://www.kayak.com.ar/hotels/La-Serena,Chile-c11603/2027-01-03/2027-01-09/2adults")
        assertEquals("2027-01-03", l.entrada); assertEquals(6, l.noches); assertEquals(2, l.huespedes)
        val b = LinkAlojamiento.leerUrl("https://www.booking.com/searchresults.html?ss=La+Serena&checkin=2027-01-03&checkout=2027-01-09&group_adults=2")
        assertEquals("La Serena", b.lugar!!.nombre)
    }

    @Test fun lugar_del_titulo_del_comparador() {
        assertEquals("La Serena", LinkAlojamiento.lugarDeTitulo("La Serena, 03/01 - 09/01"))
        assertNull(LinkAlojamiento.lugarDeTitulo("cozycozy.com: una oferta de más de 20 millones de Hoteles y Alojamientos"))
    }
}
