package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class PeajesRutaTest {
    private val serena = -29.9027 to -71.2519

    @Test fun mendozaLaSerenaTieneLosPeajesDeLaRuta5() {
        val l = PeajesRuta.para("Cristo Redentor", serena.first, serena.second)!!
        assertEquals(8, l.size)
        assertEquals(7 to 7, PeajesRuta.cantidad(l))                       // 7 de ida (con Las Cuevas), 7 de vuelta (con Guardia Vieja)
        assertEquals(19_500.0, PeajesRuta.suma(l, "CLP", idaYVuelta = false), 1e-9)
        assertEquals(19_500.0 * 2 + 3_300, PeajesRuta.suma(l, "CLP", idaYVuelta = true), 1e-9)
        assertEquals(1_900.0, PeajesRuta.suma(l, "ARS", idaYVuelta = true), 1e-9)   // Las Cuevas $1.900 (oct 2026), solo de ida
        /* 1 CLP = $1,5: ida y vuelta = 42.300 × 1,5 + 1.900 */
        assertEquals(42_300 * 1.5 + 1_900, PeajesRuta.totalPesos(l, true, 1.5)!!, 1e-9)
        assertNull(PeajesRuta.totalPesos(l, true, 0.0))                   // falta el cambio
    }

    @Test fun losVilosNoPagaLosDeLaRutaDelElqui() {
        val l = PeajesRuta.para("Cristo Redentor", -31.91, -71.51)!!
        assertTrue(l.none { it.nombre.contains("Elqui") })
        assertTrue(l.any { it.nombre == "Pichidangui" })
    }

    @Test fun otroCaminoNoTieneLista() {
        assertNull(PeajesRuta.para("Agua Negra", serena.first, serena.second))

        assertNull(PeajesRuta.para("Cristo Redentor", -36.8, -73.05))   // Concepción: sin lista
    }

    @Test fun midoLosKmHastaLaFrontera() {
        /* Mendoza → Cristo Redentor → Los Andes, en línea */
        val pts = listOf(-32.89 to -68.84, -32.85 to -69.50, -32.8226 to -70.0717, -32.83 to -70.60)
        val (f, km) = PeajesRuta.frontera(pts, kmIda = 200.0)!!
        assertEquals("Cristo Redentor", f.nombre)
        assertTrue("km=$km", km in 125.0..155.0)
        assertNull(PeajesRuta.frontera(listOf(-34.6 to -58.4, -38.0 to -57.5), 400.0))
    }

    private fun viajeSerena(conTarjeta: Boolean, peajesAuto: Boolean = true) = Vacaciones(
        dias = 5, fuera = true, moneda = "CLP", cambio = 1.5, dolar = 1500.0, conTarjeta = conTarjeta,
        destLat = serena.first, destLon = serena.second,
        rubros = listOf(
            Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 700.0, kmPorLitro = 10.0, precioLitro = 2000.0, idaYVuelta = true,
                peajes = 99_999.0, kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1600.0, peajesAuto = peajesAuto)),
            Rubro("Alojamiento (por noche)", 40.0, true, moneda = "USD"),
            Rubro("Comida (por día)", 50_000.0, true, extranjera = true)),
        imprevistos = 0)

    @Test fun laNaftaSeParteEnArgentinaYChile() {
        val v = viajeSerena(conTarjeta = true)
        assertTrue(v.naftaPartida)
        assertEquals(400.0, v.kmAca, 1e-9); assertEquals(1000.0, v.kmAfuera, 1e-9)
        assertEquals(80_000.0, v.naftaAca, 1e-9)                          // 40 L × $2.000
        assertEquals(Math.round(100 * 1600 * 1.5 * 1.3).toDouble(), v.naftaAfuera, 1e-9)   // 100 L de bencina con tarjeta
        /* los peajes salen de la lista (no los 99.999 a mano), en efectivo: sin el 30% */
        assertEquals(42_300 * 1.5 + 1_900, v.costoPeajes, 1e-9)
        assertEquals(v.peajesDeLista, true)
        assertEquals(99_999.0, viajeSerena(true, peajesAuto = false).costoPeajes, 1e-9)
    }

    @Test fun elResumenTraeCadaCosaEnPesosYSinTarjeta() {
        val v = viajeSerena(conTarjeta = true)
        val d = v.desglose().associateBy { it.nombre }
        assertEquals(listOf("Nafta en Argentina", "Bencina allá", "Peajes", "Alojamiento", "Comida"), v.desglose().map { it.nombre })
        val aloj = d.getValue("Alojamiento")
        assertEquals(40 * 5 * 1500 * 1.3, aloj.pesos, 1e-6)             // US$ 200 con el 30%
        assertEquals(40 * 5 * 1500.0, aloj.sinTarjeta, 1e-6)             // US$ 200 comprando dólares
        assertEquals(200.0, v.dolares(aloj.sinTarjeta)!!, 1e-9)
        assertEquals(v.total, v.desglose().sumOf { it.pesos }, 1.0)      // el resumen suma lo mismo que el total
    }

    @Test fun guardaYLeeLosCamposNuevos() {
        val v = viajeSerena(conTarjeta = false)
        val o = kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to v.aJson()))
        val vj = Vacaciones.desde(o).viaje!!
        assertEquals(200.0, vj.kmAr, 1e-9); assertEquals("Cristo Redentor", vj.frontera)
        assertEquals(1600.0, vj.precioAfuera, 1e-9); assertTrue(vj.peajesAuto)
    }
}

class PeajesVinaTest {
    @Test fun vinaTieneSusPeajes() {
        val l = PeajesRuta.para("Cristo Redentor", -33.02, -71.55)!!
        assertEquals(5 to 5, PeajesRuta.cantidad(l))
        assertEquals(2_300.0 + 2_900 + 5_350 + 1_100, PeajesRuta.suma(l, "CLP", false), 1e-9)
        /* sin medir todavía por dónde cruza: se supone el Cristo Redentor */
        assertNotNull(PeajesRuta.para("", -33.02, -71.55))
        assertNull(PeajesRuta.para("Agua Negra", -33.02, -71.55))
    }

    @Test fun mendozaMarDelPlataDetectaLosDeArgentina() {
        /* un camino que pasa por La Paz (Mza), Vicuña Mackenna, Hinojo y La Vasconia */
        val pts = listOf(-32.89 to -68.84, -33.455 to -67.575, -34.0 to -66.0, -34.905 to -64.370, -36.0 to -62.0,
            -36.88 to -60.18, -37.5 to -58.6, -37.90 to -57.80, -38.0 to -57.55)
        val nombres = PeajesArgentina.enRuta(pts).map { it.nombre }
        assertEquals(listOf("La Paz", "Vicuña Mackenna", "Hinojo", "La Vasconia"), nombres)
        val l = PeajesRuta.deRuta(nombres)
        assertTrue(l.all { it.moneda == "ARS" })
        assertEquals((1_850.0 + 1_835 + 3_608 + 1_802) * 2, PeajesRuta.suma(l, "ARS", idaYVuelta = true), 1e-9)
        /* viaje dentro de Argentina: los peajes salen de la lista aunque no haya cambio de otra moneda */
        val v = Vacaciones(dias = 5, fuera = false, rubros = listOf(Rubro("Viaje", 0.0, false,
            Viaje(Viaje.AUTO, kmIda = 1000.0, kmPorLitro = 10.0, precioLitro = 2000.0, idaYVuelta = true, peajes = 9_000.0, peajesRuta = nombres))))
        assertTrue(v.peajesDeLista)
        assertEquals((1_850.0 + 1_835 + 3_608 + 1_802) * 2, v.costoPeajes, 1e-9)
    }

    @Test fun aChileConPlazasArgentinasSumaLaListaFija() {
        val l = PeajesRuta.para("", -29.9027, -71.2519, listOf("La Paz"))!!
        assertTrue(l.any { it.nombre == "La Paz" }); assertTrue(l.any { it.moneda == "CLP" })
    }
}
