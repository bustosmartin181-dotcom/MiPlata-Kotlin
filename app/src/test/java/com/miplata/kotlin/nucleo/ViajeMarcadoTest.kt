package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ViajeMarcadoTest {
    private val C = "K7Q4M2"
    private val vina = Vacaciones(destino = "Viña del Mar", fechaIda = "2027-01-04", dias = 5)
    private val lejos = Vacaciones(destino = "Río Grande", fechaIda = "2027-02-01")
    private fun datos(abierto: Vacaciones, vararg otros: Vacaciones) =
        JsonObject(mapOf(Vacaciones.CLAVE to abierto.aJson(), Vacaciones.CLAVE_OTROS to JsonArray(otros.map { it.aJson() })))

    @Test fun loQueYaSeCompartiaQuedaMarcado() {
        val a = ViajeMarcado.marcarElDeAntes(datos(vina, lejos), C, vina.aJson())
        assertTrue(ViajeMarcado.abierto(a, C)); assertEquals("", Vacaciones.otros(a).single().compartido)
        /* si justo tenía otro abierto, se marca el que se había mandado */
        val b = ViajeMarcado.marcarElDeAntes(datos(lejos, vina), C, vina.aJson())
        assertFalse(ViajeMarcado.abierto(b, C)); assertEquals("Viña del Mar", ViajeMarcado.viaje(b, C)!!.destino); assertEquals(0, ViajeMarcado.indice(b, C))
        /* sin saber qué se mandó: el abierto; y de nuevo no cambia nada */
        val c = ViajeMarcado.marcarElDeAntes(datos(vina), C, null)
        assertTrue(ViajeMarcado.abierto(c, C)); assertEquals(c, ViajeMarcado.marcarElDeAntes(c, C, lejos.aJson()))
        assertNull(ViajeMarcado.viaje(ViajeMarcado.marcarElDeAntes(datos(Vacaciones()), C, null), C))
    }

    @Test fun armarOtroViajeYVolverNoPierdeLaMarca() {
        var o = ViajeMarcado.marcarAbierto(datos(vina), C)
        o = JsonObject(o + Vacaciones.cambiar(o, Vacaciones.desde(o), null))
        assertFalse(ViajeMarcado.abierto(o, C)); assertEquals("Viña del Mar", ViajeMarcado.viaje(o, C)!!.destino)
        o = JsonObject(o + (Vacaciones.CLAVE to lejos.aJson()))
        o = JsonObject(o + Vacaciones.cambiar(o, Vacaciones.desde(o), ViajeMarcado.indice(o, C)))
        assertTrue(ViajeMarcado.abierto(o, C)); assertEquals("Río Grande", Vacaciones.otros(o).single().destino); assertEquals("", Vacaciones.otros(o).single().compartido)
    }

    @Test fun elegirOtroParaCompartirYSacarLosQueNoVan() {
        /* quedó marcado el de prueba: se abre Viña y se elige ese */
        val mal = datos(vina, lejos.copy(compartido = C), vina.copy(dias = 3))
        val bien = ViajeMarcado.pasarAlAbierto(mal, C)
        assertTrue(ViajeMarcado.abierto(bien, C)); assertNull(ViajeMarcado.indice(bien, C))
        assertTrue(Vacaciones.otros(bien).all { it.compartido.isEmpty() }); assertEquals(5, ViajeMarcado.viaje(bien, C)!!.dias)
        /* el que ve el otro no se saca; los demás sí, y solo ese */
        assertEquals(mal, ViajeMarcado.quitar(mal, 0, C)); assertEquals(mal, ViajeMarcado.quitar(mal, 9, C))
        val sin = ViajeMarcado.quitar(mal, 1, C)
        assertEquals("Río Grande", Vacaciones.otros(sin).single().destino); assertEquals(5, Vacaciones.desde(sin).dias)
    }

    @Test fun elPlanDelOtroNuncaPisaUnoDePrueba() {
        val plan = vina.copy(dias = 7).aJson()
        val sumado = ViajeMarcado.conPlan(datos(lejos), C, plan, primera = true)
        assertEquals(7, Vacaciones.desde(sumado).dias); assertTrue(ViajeMarcado.abierto(sumado, C))
        val probando = datos(lejos, vina.copy(compartido = C))
        val r = ViajeMarcado.conPlan(probando, C, plan, primera = false)
        assertEquals("Río Grande", Vacaciones.desde(r).destino); assertEquals(7, ViajeMarcado.viaje(r, C)!!.dias)
        val borrado = ViajeMarcado.conPlan(datos(lejos), C, plan, primera = false)
        assertEquals("Río Grande", Vacaciones.desde(borrado).destino); assertEquals(7, ViajeMarcado.viaje(borrado, C)!!.dias)
    }

    @Test fun traerLosViajesDeNuevoConservaElCompartido() {
        val antes = vina.copy(dias = 9, compartido = C)
        val a = ViajeMarcado.conservar(datos(vina, lejos), C, antes)
        assertTrue(ViajeMarcado.abierto(a, C)); assertEquals(9, Vacaciones.desde(a).dias)
        val b = ViajeMarcado.conservar(datos(lejos), C, antes)
        assertFalse(ViajeMarcado.abierto(b, C)); assertEquals(9, ViajeMarcado.viaje(b, C)!!.dias)
        assertEquals(datos(lejos), ViajeMarcado.conservar(datos(lejos), "", null))
    }
}
