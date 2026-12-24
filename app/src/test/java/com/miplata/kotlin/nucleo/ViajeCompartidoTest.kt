package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class ViajeCompartidoTest {
    private fun lista() = ViajeCompartido.conIds(ListaSalir.deFabrica(fuera = true, enAuto = true, moneda = "CLP"), ahora = 1_000_000)

    @Test fun codigoSeLeeComoSeDicta() {
        val c = ViajeCompartido.nuevoCodigo(kotlin.random.Random(3))
        assertEquals(6, c.length)
        assertEquals(c, ViajeCompartido.normalizarCodigo(ViajeCompartido.mostrarCodigo(c).lowercase() + " "))
        assertEquals("K7Q4M2", ViajeCompartido.normalizarCodigo("k7q-4m2"))
        assertEquals("", ViajeCompartido.normalizarCodigo("K7Q"))
        assertEquals("K7Q-4M2", ViajeCompartido.mostrarCodigo("K7Q4M2"))
    }

    @Test fun idsUnicosYEnOrden() {
        val ids = ViajeCompartido.idsEnOrden(5, ahora = 2_000_000)
        assertEquals(ids, ids.sorted())
        assertEquals(5, ids.toSet().size)
        val l = lista()
        val todos = l.grupos.flatMap { g -> g.items.map { it.id } }
        assertTrue(todos.none { it.isEmpty() })
        assertEquals(todos.size, todos.toSet().size)
        /* los que ya tienen id lo conservan */
        assertEquals(l, ViajeCompartido.conIds(l))
    }

    @Test fun idaYVueltaPorRegistrosDejaLaListaIgual() {
        val l = lista().tildar(0, 1).agregarGrupo("🐶", "Mascota")
        val r = ViajeCompartido.registrosLista(l)
        assertEquals(l, ViajeCompartido.listaDe(r))
        /* el grupo vacío viaja igual */
        assertTrue(ViajeCompartido.listaDe(r).grupos.any { it.n == "Mascota" && it.items.isEmpty() })
    }

    @Test fun quienTildo() {
        val antes = lista()
        val tildada = ViajeCompartido.conQuien(antes, antes.tildar(0, 0), "Mariela")
        assertEquals("Mariela", tildada.grupos[0].items[0].quien)
        assertEquals("", tildada.grupos[0].items[1].quien)
        /* lo que ya estaba tildado no cambia de dueño cuando el otro toca otra cosa */
        val otra = ViajeCompartido.conQuien(tildada, tildada.tildar(0, 1), "Martin")
        assertEquals("Mariela", otra.grupos[0].items[0].quien)
        assertEquals("Martin", otra.grupos[0].items[1].quien)
        /* destildar lo deja sin nadie */
        assertEquals("", ViajeCompartido.conQuien(otra, otra.tildar(0, 0), "Martin").grupos[0].items[0].quien)
    }

    @Test fun soloSeMandaLoQueCambio() {
        val antes = lista()
        val despues = ViajeCompartido.conQuien(antes, antes.tildar(0, 2), "Martin")
        val c = ViajeCompartido.cambios(ViajeCompartido.registrosLista(antes), ViajeCompartido.registrosLista(despues))
        assertEquals(setOf(antes.grupos[0].items[2].id), c.poner.keys)
        assertTrue(c.sacar.isEmpty())
        /* borrar un renglón: se saca ese y se corren los de abajo */
        val sinUno = antes.borrar(1, 0)
        val c2 = ViajeCompartido.cambios(ViajeCompartido.registrosLista(antes), ViajeCompartido.registrosLista(sinUno))
        assertEquals(setOf(antes.grupos[1].items[0].id), c2.sacar)
        assertEquals(antes.grupos[1].items.size - 1, c2.poner.size)
        assertTrue(ViajeCompartido.cambios(c2.poner, c2.poner).vacio)
    }

    @Test fun losDosTildanCosasDistintasYNoSePisan() {
        val base = ViajeCompartido.registrosLista(lista())
        val martin = ViajeCompartido.listaDe(base).let { ViajeCompartido.conQuien(it, it.tildar(0, 0), "Martin") }
        val mariela = ViajeCompartido.listaDe(base).let { ViajeCompartido.conQuien(it, it.tildar(2, 0), "Mariela") }
        /* el servidor junta lo de los dos, registro por registro */
        val servidor = base.toMutableMap()
        ViajeCompartido.cambios(base, ViajeCompartido.registrosLista(martin)).poner.forEach { (k, v) -> servidor[k] = v }
        ViajeCompartido.cambios(base, ViajeCompartido.registrosLista(mariela)).poner.forEach { (k, v) -> servidor[k] = v }
        val junta = ViajeCompartido.listaDe(servidor)
        assertTrue(junta.grupos[0].items[0].hecho)
        assertEquals("Martin", junta.grupos[0].items[0].quien)
        assertTrue(junta.grupos[2].items[0].hecho)
        assertEquals("Mariela", junta.grupos[2].items[0].quien)
        assertEquals(2, junta.hechos)
    }

    @Test fun iniciales() {
        val gente = listOf("Martin", "Mariela")
        assertEquals("M", ViajeCompartido.iniciales("Martin", gente))
        assertEquals("Ma", ViajeCompartido.iniciales("Mariela", gente))
        assertEquals("J", ViajeCompartido.iniciales("juan", listOf("juan", "Mariela")))
        assertEquals("?", ViajeCompartido.iniciales(" ", gente))
        assertEquals("con Mariela", ViajeCompartido.conQuienes(gente, "Martin"))
        assertEquals("", ViajeCompartido.conQuienes(listOf("Martin"), "martin"))
    }

    @Test fun idDeParadaEsSiempreElMismo() {
        assertEquals("pa~pi0:Las Cuevas", ViajeCompartido.idDeParada("pi0:Las Cuevas"))
        assertEquals(ViajeCompartido.idDeParada("usp-ida"), ViajeCompartido.idDeParada("usp-ida"))
        assertEquals("pa~pi1:A_B", ViajeCompartido.idDeParada("pi1:A/B")) // sin "/" (Firestore no lo acepta en un id)
    }
}
