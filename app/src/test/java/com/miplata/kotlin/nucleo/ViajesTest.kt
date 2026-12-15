package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test

class ViajesTest {
    private val grutas = Vacaciones(dias = 7, destino = "Las Grutas, Río Negro", rubros = listOf(Rubro("Alojamiento (por noche)", 50000.0, true)))
    private val vina = Vacaciones(dias = 5, destino = "Viña del Mar, Chile", rubros = listOf(Rubro("Alojamiento (por noche)", 80000.0, true)))
    private fun aplicar(o: JsonObject, m: Map<String, kotlinx.serialization.json.JsonElement>) = JsonObject(o + m)
    private fun abierto(o: JsonObject) = Vacaciones.desde(o)

    @Test fun viajeNuevoGuardaElAbierto() {
        var o = JsonObject(mapOf(Vacaciones.CLAVE to grutas.aJson()))
        o = aplicar(o, Vacaciones.cambiar(o, grutas, null))
        assertEquals("", abierto(o).destino)
        assertEquals(listOf("Las Grutas, Río Negro"), Vacaciones.otros(o).map { it.destino })
        /* armo Viña y vuelvo a Las Grutas: Viña queda guardada en su lugar */
        o = aplicar(o, Vacaciones.cambiar(o, vina, 0))
        assertEquals("Las Grutas, Río Negro", abierto(o).destino)
        assertEquals(350000.0, abierto(o).subtotal, 1e-9)
        assertEquals(listOf("Viña del Mar, Chile"), Vacaciones.otros(o).map { it.destino })
    }

    @Test fun unViajeVacioNoSeGuarda() {
        var o = JsonObject(mapOf(Vacaciones.CLAVE to Vacaciones().aJson()))
        o = aplicar(o, Vacaciones.cambiar(o, Vacaciones(), null))
        assertTrue(Vacaciones.otros(o).isEmpty())
    }

    @Test fun copiarParaComparar() {
        var o = JsonObject(mapOf(Vacaciones.CLAVE to grutas.aJson()))
        o = aplicar(o, Vacaciones.cambiar(o, grutas, Vacaciones.COPIAR))
        assertEquals("Las Grutas, Río Negro", abierto(o).destino)
        assertEquals(1, Vacaciones.otros(o).size)
    }

    @Test fun borrarAbreElSiguiente() {
        var o = JsonObject(mapOf(Vacaciones.CLAVE to grutas.aJson()))
        o = aplicar(o, Vacaciones.cambiar(o, grutas, null))
        o = aplicar(o, Vacaciones.borrar(o))
        assertEquals("Las Grutas, Río Negro", abierto(o).destino)
        assertTrue(Vacaciones.otros(o).isEmpty())
        o = aplicar(o, Vacaciones.borrar(o))
        assertEquals("", abierto(o).destino)
    }
}
