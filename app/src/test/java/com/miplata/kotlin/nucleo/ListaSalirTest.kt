package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ListaSalirTest {
    @Test fun deFabricaParaChileEnAuto() {
        val l = ListaSalir.deFabrica(fuera = true, enAuto = true, moneda = "CLP")
        assertEquals(listOf("Frontera", "Plata", "El auto", "Para el camino", "Valija", "Playa", "Salud", "Antes de irte de casa"), l.grupos.map { it.n })
        val frontera = l.grupos[0].items.map { it.t }
        assertTrue(frontera.any { it.startsWith("SOAPEX") })
        assertTrue(frontera.any { it.startsWith("Declaración Jurada del SAG") })
        assertTrue(frontera.any { it.startsWith("Cédula verde") })
        assertTrue(l.grupos[1].items.any { it.t.contains("CLP") })
        assertTrue(l.grupos[2].items.any { it.t.startsWith("Botiquín") })
        assertTrue(l.total > 50)
        assertEquals(0, l.hechos)
        /* nada repetido (al completar se busca por texto) */
        val todos = l.grupos.flatMap { g -> g.items.map { it.t } }
        assertEquals(todos.size, todos.toSet().size)
    }

    @Test fun enElPaisYSinAutoNoHayFronteraNiAuto() {
        val l = ListaSalir.deFabrica(fuera = false, enAuto = false, moneda = "ARS")
        assertEquals(listOf("Plata", "Para el camino", "Valija", "Playa", "Salud", "Antes de irte de casa"), l.grupos.map { it.n })
        assertFalse(l.grupos[0].items.any { it.t.contains("peajes") })
        assertFalse(l.grupos.flatMap { it.items }.any { it.t.contains("SOAPEX") || it.t.contains("Cobertura médica") })
    }

    @Test fun tildarAgregarBorrarYDestildar() {
        var l = ListaSalir.deFabrica(true, true, "CLP")
        l = l.tildar(0, 0).tildar(0, 1)
        assertEquals(2, l.hechos)
        l = l.tildar(0, 1)
        assertEquals(1, l.hechos)
        l = l.agregar(4, "  Termo y mate ").agregar(4, "   ")
        assertEquals("Termo y mate", l.grupos[4].items.last().t)
        val antes = l.total
        l = l.borrar(4, l.grupos[4].items.lastIndex)
        assertEquals(antes - 1, l.total)
        val n = l.grupos.size
        l = l.agregarGrupo("", "Pesca").agregar(n, "Caña")
        assertEquals("📦", l.grupos[n].icono)
        l = l.tildar(n, 0)
        val limpia = l.destildarTodo()
        assertEquals(0, limpia.hechos)
        assertEquals(l.total, limpia.total)
        assertEquals(l, l.tildar(99, 0))
        assertEquals(n, l.borrarGrupo(n).grupos.size)
    }

    @Test fun idaYVueltaPorJson() {
        val l = ListaSalir.deFabrica(true, true, "CLP").tildar(0, 2).agregarGrupo("🎒", "Mochila")
        val l2 = l.agregar(l.grupos.lastIndex, "Agua")
        val o = JsonObject(mapOf(ListaSalir.CLAVE to l2.aJson()))
        assertTrue(ListaSalir.hayGuardada(o))
        assertEquals(l2, ListaSalir.desde(o, fuera = false, enAuto = false, moneda = "ARS"))
        assertEquals(ListaSalir.deFabrica(false, true, "ARS"), ListaSalir.desde(null, false, true, "ARS"))
    }

    /** Una lista guardada con la primera versión (sin "v") se completa con la nueva, sin perder tildes ni lo propio. */
    @Test fun completaLaListaVieja() {
        val vieja = Json.parseToJsonElement("""{"listaSalir":{"g":[
            {"i":"🛂","n":"Frontera","it":[{"t":"DNI o pasaporte de todos (vigentes)","h":true},{"t":"Cédula del auto","h":true},{"t":"Seguro que cubra el otro país"}]},
            {"i":"💵","n":"Plata","it":[{"t":"Efectivo en la moneda de allá (CLP)","h":true},{"t":"Billetes chicos para los peajes"}]},
            {"i":"👕","n":"Valija","it":[{"t":"Malla y toallón","h":true},{"t":"Termo y mate","h":true}]},
            {"i":"🐶","n":"Mascota","it":[{"t":"Correa"}]}]}}""").jsonObject
        val l = ListaSalir.desde(vieja, fuera = true, enAuto = true, moneda = "CLP")
        val hechos = l.grupos.flatMap { g -> g.items.filter { it.hecho }.map { it.t } }.toSet()
        assertTrue("DNI tarjeta o pasaporte de cada uno (vigente)" in hechos)
        assertTrue("Cédula verde original" in hechos)
        assertTrue("Efectivo en CLP para todo el viaje" in hechos)
        assertTrue("Mallas y toallones" in hechos)
        assertTrue("Termo y mate" in hechos)
        assertFalse(hechos.any { it.startsWith("SOAPEX") })
        /* lo propio sigue en su grupo; los textos viejos de fábrica no quedan repetidos */
        assertTrue(l.grupos.first { it.n == "Valija" }.items.any { it.t == "Termo y mate" })
        assertEquals(listOf("Correa"), l.grupos.first { it.n == "Mascota" }.items.map { it.t })
        assertFalse(l.grupos.flatMap { it.items }.any { it.t == "Malla y toallón" || it.t == "Cédula del auto" })
        /* al guardarla queda en la versión nueva y no se vuelve a tocar */
        val guardada = JsonObject(mapOf(ListaSalir.CLAVE to l.aJson()))
        assertEquals(ListaSalir.VERSION, guardada[ListaSalir.CLAVE]!!.jsonObject["v"]!!.jsonPrimitive.int)
        assertEquals(l, ListaSalir.desde(guardada, true, true, "CLP"))
    }
}
