package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class AvanceTest {
    private val casa = -33.08 to -68.93; private val vina = -33.02 to -71.55
    private fun p(n: String) = Avance.lugar(n)
    /* Panquehue sin lugar conocido: queda repartido entre Los Andes y Las Vegas */
    private val ida = listOf(casa, p("Uspallata"), p("Las Cuevas (Cristo Redentor)"), p("Cristo Redentor"), p("Los Andes"), null, p("Las Vegas"), p("Quillota"), vina)

    @Test fun sinCaminoGuardadoIgualSabePorDondeVan() {
        val a = Avance.de(ida, emptyList(), false, 380.0)!!
        assertEquals(380.0, a.total, 0.01)
        assertEquals(a.kms, a.kms.sorted()); assertEquals(0.0, a.kms.first(), 0.0); assertEquals(380.0, a.kms.last(), 0.01)
        assertEquals(0.0, a.donde(casa.first, casa.second).indice, 0.05)
        assertEquals(1.0, a.donde(-32.593, -69.346).indice, 0.05)
        /* Potrerillos: entre la casa y Uspallata, y falta Uspallata */
        val pot = a.donde(-32.96, -69.20)
        assertTrue("$pot", pot.indice in 0.2..0.9); assertEquals(1, pot.proxima); assertTrue(pot.faltan > 20)
        val fin = a.donde(vina.first, vina.second)
        assertEquals(8.0, fin.indice, 0.05); assertNull(fin.proxima)
    }

    @Test fun aLaVueltaVaAlReves() {
        val a = Avance.de(ida.reversed(), emptyList(), true, 380.0)!!
        assertEquals(0.0, a.donde(vina.first, vina.second).indice, 0.05)
        assertEquals(8.0, a.donde(casa.first, casa.second).indice, 0.05)
        assertEquals(7.0, a.donde(-32.593, -69.346).indice, 0.05)
    }

    @Test fun conElCaminoGuardadoUsaSusKm() {
        val camino = (0..380).map { -33.0 to -68.8 - it / 93.36 }
        val paradas = listOf(camino[0], camino[95], camino[190], camino[380])
        val a = Avance.de(paradas, camino, false)!!
        assertEquals(listOf(0.0, 95.0, 190.0, 380.0), a.kms.map { Math.round(it).toDouble() })
        val medio = a.donde(-33.0, -68.8 - 142.5 / 93.36)
        assertEquals(1.5, medio.indice, 0.02); assertEquals(47.5, medio.faltan, 0.6)
        /* siempre para adelante cuando avanzan */
        var antes = -1.0
        (0..380).forEach { val i = a.donde(camino[it].first, camino[it].second).indice; assertTrue(i >= antes - 1e-6); antes = i }
        /* lejos del camino: se avisa */
        assertTrue(a.donde(-34.6, -58.4).lejos > Avance.EN_CAMINO)
    }
}
