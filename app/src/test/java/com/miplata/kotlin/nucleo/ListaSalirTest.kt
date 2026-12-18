package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test

class ListaSalirTest {
    @Test fun deFabricaParaChileEnAuto() {
        val l = ListaSalir.deFabrica(fuera = true, enAuto = true, moneda = "CLP")
        assertEquals(listOf("Frontera", "Plata", "El auto", "Valija", "Botiquín"), l.grupos.map { it.n })
        assertTrue(l.grupos[0].items.any { it.t.startsWith("Cédula") })
        assertTrue(l.grupos[1].items.any { it.t.contains("CLP") })
        assertEquals(0, l.hechos)
        assertEquals(l.total, l.faltan)
    }

    @Test fun enElPaisYSinAutoNoHayFronteraNiAuto() {
        val l = ListaSalir.deFabrica(fuera = false, enAuto = false, moneda = "ARS")
        assertEquals(listOf("Plata", "Valija", "Botiquín"), l.grupos.map { it.n })
        assertFalse(l.grupos[0].items.any { it.t.contains("peajes") })
    }

    @Test fun tildarAgregarBorrarYDestildar() {
        var l = ListaSalir.deFabrica(true, true, "CLP")
        l = l.tildar(0, 0).tildar(0, 1)
        assertEquals(2, l.hechos)
        assertEquals(2, l.grupos[0].hechos)
        l = l.tildar(0, 1)
        assertEquals(1, l.hechos)
        l = l.agregar(3, "  Termo y mate ").agregar(3, "   ")
        assertEquals("Termo y mate", l.grupos[3].items.last().t)
        val antes = l.total
        l = l.borrar(3, l.grupos[3].items.lastIndex)
        assertEquals(antes - 1, l.total)
        l = l.agregarGrupo("", "Playa").agregar(5, "Sombrilla")
        assertEquals("📦", l.grupos[5].icono)
        l = l.tildar(5, 0)
        val limpia = l.destildarTodo()
        assertEquals(0, limpia.hechos)
        assertEquals(l.total, limpia.total)
        assertEquals(l, l.tildar(99, 0))   // índices fuera de rango no rompen
        assertEquals(5, l.borrarGrupo(5).grupos.size)
    }

    @Test fun idaYVueltaPorJson() {
        val l = ListaSalir.deFabrica(true, true, "CLP").tildar(0, 2).agregarGrupo("🎒", "Mochila").agregar(5, "Agua")
        val o = JsonObject(mapOf(ListaSalir.CLAVE to l.aJson()))
        assertTrue(ListaSalir.hayGuardada(o))
        assertEquals(l, ListaSalir.desde(o, fuera = false, enAuto = false, moneda = "ARS"))
        /* sin nada guardado arma la de fábrica */
        assertFalse(ListaSalir.hayGuardada(JsonObject(emptyMap())))
        assertEquals(ListaSalir.deFabrica(false, true, "ARS"), ListaSalir.desde(null, false, true, "ARS"))
    }
}
