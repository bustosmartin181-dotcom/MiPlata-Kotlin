package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class BuscarTest {
    private val nafta = Movimiento(1, "2026-12-10", 15000.0, "Nafta YPF", "Auto")
    private val juan = Movimiento(2, "2026-12-11", 3500.0, "Almuerzo", null, dev = 1, extra = JsonObject(mapOf("tp" to JsonPrimitive("Juan Pérez"))))

    @Test fun buscaEnNotaCategoriaYExtras() {
        assertTrue(Buscar.coincide(nafta, "nafta"))
        assertTrue(Buscar.coincide(nafta, "AUTO"))
        assertTrue(Buscar.coincide(juan, "perez"))            // sin tilde igual encuentra
        assertFalse(Buscar.coincide(juan, "nafta"))
    }

    @Test fun buscaPorMontoYVariasPalabras() {
        assertTrue(Buscar.coincide(nafta, "15.000"))
        assertTrue(Buscar.coincide(nafta, "$15000"))
        assertFalse(Buscar.coincide(nafta, "3500"))
        assertTrue(Buscar.coincide(nafta, "nafta 15000"))
        assertFalse(Buscar.coincide(nafta, "nafta juan"))
        assertTrue(Buscar.coincide(nafta, "   "))
    }
}
