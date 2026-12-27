package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class PaseosTest {
    @Test fun soloParaVina() {
        val l = Paseos.para("Viña del Mar, Valparaíso, Chile")
        assertEquals(21, l.size); assertEquals(l.size, l.map { it.nombre }.distinct().size)
        assertTrue(l.all { it.horario.isNotEmpty() })
        assertTrue(Paseos.para("La Serena, Chile").isEmpty())
    }

    @Test fun elCaminoSaleDelAlojamiento() {
        val p = Paseos.para("viña del mar").first { it.nombre == "Quinta Vergara" }
        assertTrue(Paseos.camino(p, "Calle Falsa 123", "Viña del Mar, Chile").contains("origin=Calle+Falsa+123%2C+Vi%C3%B1a+del+Mar&travelmode=walking"))
        assertFalse(Paseos.camino(p, "", "Viña del Mar, Chile").contains("origin"))
    }

    @Test fun itinerarioOpcional() {
        val d = Paseos.itinerario("Viña del Mar, Chile", 5)
        assertEquals((1..6).toList(), d.map { it.dia })
        assertEquals(listOf(0, 0, 42_700, 5_000, 23_000, 10_500), d.map { it.paraDos })
        assertEquals(81_200, d.sumOf { it.paraDos })
        assertEquals(listOf("Mercado El Cardonal"), Paseos.siSobraTiempo("Viña del Mar, Chile", 5).map { it.nombre })
        assertEquals(3, Paseos.itinerario("Viña del Mar", 2).size)
        assertEquals("CLP 4.500", Paseos.para("Viña del Mar").first { it.nombre == "Museo Fonck" }.precio)
    }
}
