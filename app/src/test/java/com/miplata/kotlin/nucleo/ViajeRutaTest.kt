package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class ViajeRutaTest {
    @Test fun diasDeManejo() {
        // Luján de Cuyo → Florianópolis: el mapa da ≈ 30,6 h sin paradas (+15% = 35,2 h)
        assertEquals(5, ViajeRuta.diasManejo(30.6, 8))
        assertEquals(4, ViajeRuta.diasManejo(30.6, 10))
        assertEquals(3, ViajeRuta.diasManejo(30.6, 12))
        assertEquals(1, ViajeRuta.diasManejo(5.0, 8))          // 5,75 h: un solo día
        assertEquals(1, ViajeRuta.diasManejo(6.9, 8))          // 7,9 h: entra justo en 8
        assertEquals(0, ViajeRuta.diasManejo(0.0, 8))          // sin ruta todavía
    }

    @Test fun dondeTerminaCadaDia() {
        assertEquals(listOf(492.0, 984.0, 1477.0, 1969.0), ViajeRuta.cortes(2461.0, 5))
        assertTrue(ViajeRuta.cortes(400.0, 1).isEmpty())
    }

    @Test fun tramosSinEstaciones() {
        // estaciones en el km 100, 200 y 500 de un camino de 600 km: el hueco largo es del 200 al 500
        assertEquals(listOf(200.0 to 500.0), ViajeRuta.huecos(listOf(100.0, 200.0, 500.0), 600.0))
        // sin ninguna estación: todo el camino (salís con el tanque lleno)
        assertEquals(listOf(0.0 to 600.0), ViajeRuta.huecos(emptyList(), 600.0))
        // todo cubierto
        assertTrue(ViajeRuta.huecos(listOf(100.0, 220.0, 340.0, 460.0, 580.0), 600.0).isEmpty())
    }

    @Test fun ubicaLasEstacionesEnElCamino() {
        // camino recto hacia el este por el ecuador: 1° de longitud ≈ 111 km
        val camino = (0..20).map { 0.0 to it * 0.1 }
        val est = listOf(0.001 to 0.5, 0.0 to 1.5, 2.0 to 1.0)   // la última queda lejísimos: no cuenta
        val km = ViajeRuta.kmDeEstaciones(est, camino)
        assertEquals(2, km.size)
        assertEquals(55.6, km[0], 1.5); assertEquals(166.8, km[1], 1.5)
    }

    @Test fun leeLasEstacionesDeOpenStreetMap() {
        val js = """{"elements":[{"type":"node","lat":-33.1,"lon":-68.5},{"type":"way","center":{"lat":-33.2,"lon":-68.4}},{"type":"node"}]}"""
        assertEquals(listOf(-33.1 to -68.5, -33.2 to -68.4), ViajeRuta.leerEstaciones(js))
        assertTrue(ViajeRuta.leerEstaciones("basura").isEmpty())
        val q = ViajeRuta.consulta(listOf(-33.04 to -68.87, -32.9 to -68.4))
        assertTrue(q.contains("around:2500,-33.0400,-68.8700,-32.9000,-68.4000") && q.contains("amenity"))
    }

    @Test fun leeLasHorasYElPais() {
        assertEquals(30.645, Ruta.leerHoras("""{"code":"Ok","routes":[{"distance":2461236.7,"duration":110323.2}]}"""), 0.01)
        assertEquals(0.0, Ruta.leerHoras("""{"code":"NoRoute"}"""), 0.0)
        assertEquals("BR", Ruta.leerPais("""{"features":[{"properties":{"countrycode":"br","name":"Florianópolis"}}]}"""))
        assertNull(Ruta.leerPais("{}"))
    }

    @Test fun elViajeCuentaLasNochesEnElCamino() {
        val auto = Viaje(Viaje.AUTO, 2461.0, 18.1, 1500.0, true, 40000.0)
        val v = Vacaciones(7, listOf(Rubro("Viaje", 0.0, false, auto), Rubro("Alojamiento (por noche)", 50000.0, true),
            Rubro("Comida (por día)", 30000.0, true), Rubro("Salidas y paseos (por día)", 10000.0, true)), 0, true,
            horasMax = 8, horasIda = 30.6, nochePaso = 40000.0)
        assertEquals(5, v.diasManejoIda)
        assertEquals(8, v.nochesPaso)            // 4 noches de ida + 4 de vuelta
        assertEquals(15, v.diasViaje)
        assertEquals(320000.0, v.totalNochesPaso, 1e-9)
        // nafta: 4922 km / 18,1 = 271,93 L × 1500 = 407.901 + peajes 40.000
        val esperado = 447901.0 + 350000.0 + 30000.0 * 15 + 10000.0 * 7 + 320000.0
        assertEquals(esperado, v.total, 1.0)
        // solo ida: noches de paso solo de ida
        assertEquals(4, v.copy(rubros = listOf(Rubro("Viaje", 0.0, false, auto.copy(idaYVuelta = false)))).nochesPaso)
        // en avión no hay noches en la ruta
        assertEquals(0, v.copy(rubros = listOf(Rubro("Viaje", 900000.0, false, Viaje(Viaje.AVION)))).nochesPaso)
    }

    @Test fun seGuardaYSeLeeLaRuta() {
        val v = Vacaciones(5, destino = "Florianópolis, Santa Catarina, Brasil", fechaIda = "2027-01-10", horasMax = 10, horasIda = 30.6,
            etapas = listOf("San Luis", "Rosario"), huecos = listOf(ViajeRuta.Hueco(120.0, 330.0, "Uspallata")), nochePaso = 35000.0, fuera = true)
        val crudo = kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to v.aJson()))
        assertEquals(v, Vacaciones.desde(crudo))
    }

    @Test fun mesesParaJuntar() {
        val v = Vacaciones(fechaIda = "2027-01-10")
        assertEquals(1, v.mesesHasta("2026-12-05"))
        assertEquals(3, Vacaciones(fechaIda = "2027-03-01").mesesHasta("2026-12-05"))
        assertNull(v.mesesHasta("2027-02-01"))      // ya pasó
        assertNull(Vacaciones().mesesHasta("2026-12-05"))
    }

    @Test fun paradasParaDescansar() {
        // Luján de Cuyo → Las Grutas: 1264 km, 14,7 h de mapa, máximo 10 h por día = 2 días (duerme en el km 632)
        val sin = ViajeRuta.kmDescansos(1264.0, 14.7, 2, 2.0)
        assertEquals(listOf(1 to 172.0, 1 to 344.0, 1 to 516.0, 2 to 804.0, 2 to 976.0, 2 to 1148.0), sin)
        // ninguna parada pegada a la noche ni a la llegada
        assertTrue(sin.none { it.second in 560.0..700.0 || it.second > 1200.0 })
        // con estaciones cerca, la parada se corre hasta la estación (y desde ahí cuenta la próxima)
        val con = ViajeRuta.kmDescansos(1264.0, 14.7, 2, 2.0, listOf(160.0, 470.0, 900.0))
        assertEquals(1 to 160.0, con[0]); assertEquals(1 to 332.0, con[1]); assertEquals(1 to 470.0, con[2])
        // un viaje corto (2 h) no necesita parada; sin ruta, tampoco
        assertTrue(ViajeRuta.kmDescansos(180.0, 2.0, 1).isEmpty())
        assertTrue(ViajeRuta.kmDescansos(0.0, 0.0, 0).isEmpty())
        // cada 3 h: menos paradas que cada 1½ h
        assertTrue(ViajeRuta.kmDescansos(1264.0, 14.7, 2, 3.0).size < ViajeRuta.kmDescansos(1264.0, 14.7, 2, 1.5).size)
    }

    @Test fun avisaCargarAntesDeUnTramoLargo() {
        val huecos = listOf(ViajeRuta.Hueco(0.0, 160.0, "la salida"), ViajeRuta.Hueco(610.0, 802.0, "Victorica"))
        assertEquals(192.0, ViajeRuta.cargarEn(603.0, huecos), 0.01)
        assertEquals(0.0, ViajeRuta.cargarEn(400.0, huecos), 0.01)
        assertEquals(0.0, ViajeRuta.cargarEn(5.0, huecos), 0.01)   // el de la salida ya lo avisa la tarjeta de la nafta
    }

    @Test fun linkDeGoogleMapsYCoordenadas() {
        // link largo de un lugar: el punto exacto (!3d!4d) gana al centro del mapa (@)
        val l = Ruta.leerLinkMaps("https://www.google.com/maps/place/Complejo+Sue%C3%B1os+Dorados/@-36.5400,-56.6800,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d-36.5412165!4d-56.689829")!!
        assertEquals(-36.5412165, l.lat, 1e-6); assertEquals(-56.689829, l.lon, 1e-6)
        assertEquals("Complejo Sueños Dorados", l.nombre)
        // un pin suelto
        val p = Ruta.leerLinkMaps("https://maps.google.com/?q=-40.8086,-65.0870")!!
        assertEquals(-40.8086, p.lat, 1e-6); assertEquals(-65.087, p.lon, 1e-6)
        // un link sin ubicación
        assertNull(Ruta.leerLinkMaps("https://www.google.com/maps/place/data=!4m2!3m1!1s0x95"))
        // el texto que comparte Google Maps trae el nombre y el link
        assertEquals("https://maps.app.goo.gl/AbC123", Ruta.linkEn("Complejo Sueños Dorados\nhttps://maps.app.goo.gl/AbC123"))
        assertNull(Ruta.linkEn("https://www.booking.com/hotel"))
        // coordenadas copiadas de Google Maps
        assertEquals(-36.5412 to -56.6898, Ruta.leerCoordenadas("-36.5412, -56.6898"))
        assertNull(Ruta.leerCoordenadas("Las Grutas, Río Negro"))
        assertTrue(Ruta.esLinkOCoordenadas("-36.5412,-56.6898"))
        assertFalse(Ruta.esLinkOCoordenadas("Santa Teresita"))
    }

    @Test fun linksCompartidosConDireccionOEnLaPagina() {
        /* al compartir una dirección, Maps a veces manda el texto y no los números */
        assertNull(Ruta.leerLinkMaps("https://maps.google.com/?q=Av.+Libertad+1348,+Vi%C3%B1a+del+Mar,+Valpara%C3%ADso,+Chile&ftid=0x9689de:0x1&entry=gps&g_st=aw"))
        assertEquals("Av. Libertad 1348, Viña del Mar, Valparaíso, Chile",
            Ruta.direccionDeLink("https://maps.google.com/?q=Av.+Libertad+1348,+Vi%C3%B1a+del+Mar,+Valpara%C3%ADso,+Chile&ftid=0x9689de:0x1&entry=gps&g_st=aw"))
        assertNull(Ruta.direccionDeLink("https://maps.google.com/?q=-33.02,-71.55"))
        /* la página de cookies vuelve a codificar el link */
        val c = Ruta.leerLinkMaps("https://consent.google.com/ml?continue=https://www.google.com/maps/place/Depto/%4033.0%2C-71.5,17z/data%3D!3m1!4b1!8m2!3d-33.0245!4d-71.5518&gl=AR")!!
        assertEquals(-33.0245, c.lat, 0.0001)
        val s = Ruta.leerLinkMaps("https://www.google.com/maps/search/-33.0245,+-71.5518?entry=tts")!!
        assertEquals(-71.5518, s.lon, 0.0001)
        assertEquals(-33.0245, Ruta.leerPagina("<meta content=\"https://maps.google.com/maps/api/staticmap?center=-33.0245%2C-71.5518&amp;zoom=15\">")!!.lat, 0.0001)
        assertNull(Ruta.leerPagina("<html>nada</html>"))
    }

    @Test fun linkCortoQueRedirigeRaro() {
        /* el link corto puede mandar a abrir la app de Maps ("intent://") en vez de a una página */
        assertEquals("https://www.google.com/maps/place/X/@-33.02,-71.55,17z",
            Ruta.siguiente("https://maps.app.goo.gl/abc", "intent://maps.app.goo.gl/abc#Intent;package=com.google.android.apps.maps;S.browser_fallback_url=https%3A%2F%2Fwww.google.com%2Fmaps%2Fplace%2FX%2F%40-33.02%2C-71.55%2C17z;end"))
        assertEquals("https://maps.google.com/maps?q=-33.02,-71.55", Ruta.siguiente("https://maps.app.goo.gl/abc", "intent://maps.google.com/maps?q=-33.02,-71.55#Intent;scheme=https;end"))
        assertEquals("https://www.google.com/maps?q=1", Ruta.siguiente("https://www.google.com/x", "/maps?q=1"))
        assertNull(Ruta.siguiente("https://a.com", null))
        /* o contestar con una página intermedia que trae el link largo adentro */
        val html = """<html><head><meta http-equiv="refresh" content="0; url=https://www.google.com/maps/place/Hotel/@-33.0245,-71.5518,17z/data=!3d-33.0245!4d-71.5518"></head></html>"""
        assertEquals(-71.5518, Ruta.leerLinkMaps(Ruta.linkEnPagina(html)!!)!!.lon, 0.0001)
        val js = """<script>var u="https:\/\/maps.google.com\/?q=Av.+Libertad+1348,+Vi%C3%B1a+del+Mar\u0026ftid=0x1:0x2";</script>"""
        assertEquals("Av. Libertad 1348, Viña del Mar", Ruta.direccionDeLink(Ruta.linkEnPagina(js)!!))
        assertNull(Ruta.linkEnPagina("<html>nada</html>"))
        /* la página de Maps de compu: primero la longitud */
        val p = Ruta.leerPagina("window.APP_INITIALIZATION_STATE=[[[2523.9,-71.5518,-33.0245],[0,0,0],[1024,768],13.1]")!!
        assertEquals(-33.0245, p.lat, 0.0001); assertEquals(-71.5518, p.lon, 0.0001)
        assertEquals("255", Ruta.cidDeLink("https://maps.google.com/?q=x&ftid=0x9689de:0xff"))
        assertEquals(listOf("Hotel X, Av. Libertad 1348, Viña del Mar, Chile", "Av. Libertad 1348, Viña del Mar, Chile", "Viña del Mar, Chile"),
            Ruta.variantesDireccion("Hotel X, Av. Libertad 1348, Viña del Mar, Chile"))
    }
}
