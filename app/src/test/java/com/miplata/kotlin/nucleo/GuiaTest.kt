package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class GuiaTest {
    private val lista = Paseos.para("Viña del Mar")
    private val dias = Paseos.itinerario("Viña del Mar", 5)
    private fun turnos(d: Int) = dias.first { it.dia == d }.turnos
    private val muelle = -33.011293 to -71.554629
    private val casa = -33.02525 to -71.55661
    private fun h(t: String) = Paseos.minutos(t)

    /** Lo que pidió Martin: están en el Muelle Vergara, la app se da cuenta sola y después dice a dónde ir. */
    @Test fun enElMuelleDiceComoSeguir() {
        var e = Guia.Estado().en("2027-01-08"); val avisos = mutableListOf<Pair<Int, Guia.Aviso>>()
        for (m in h("16:00")..h("16:45")) { val (n, a) = Guia.paso(e, lista, turnos(5), muelle.first, muelle.second, 5, m, 0.0); e = n; a?.let { avisos += m to it } }
        assertEquals(listOf(h("16:03"), h("16:30")), avisos.map { it.first })
        assertTrue(avisos[0].second.titulo.contains("Muelle Vergara"))
        /* aunque se hayan salteado los museos de la mañana, sigue lo que viene en el plan */
        assertEquals("La Gran Rueda", avisos[1].second.destino!!.nombre)
        assertTrue(avisos[1].second.texto, avisos[1].second.titulo.startsWith("Ahora podrían ir a…") && avisos[1].second.texto.contains("a pie"))
    }

    @Test fun otraIdeaNoRepite() {
        var e = Guia.Estado("2027-01-08", hechos = setOf("Muelle Vergara")); val vistos = mutableListOf<String>()
        repeat(4) { val (n, a) = Guia.otra(e, lista, turnos(5), muelle.first, muelle.second, 5, h("16:30")); e = n; vistos += a.destino!!.nombre }
        assertEquals(4, vistos.distinct().size); assertFalse("Muelle Vergara" in vistos)
    }

    @Test fun siSeVanAntesTambienAvisa() {
        val e = Guia.Estado("2027-01-05", setOf("Castillo Wulff"), "Castillo Wulff", h("11:00"), true)
        val (n, a) = Guia.paso(e, lista, turnos(2), -33.0160, -71.5600, 2, h("11:08"), 4.0)
        assertEquals("", n.lugar); assertEquals("Centro de Viña", a!!.destino!!.nombre)
    }

    @Test fun pasarEnMicroNoCuenta() {
        var e = Guia.Estado().en("2027-01-07"); val (r1, r2) = -32.96849 to -71.5463
        for ((m, la) in listOf(600 to r1, 601 to r1, 602 to -32.99)) { val (n, a) = Guia.paso(e, lista, turnos(4), la, r2, 4, m, 35.0); e = n; assertNull(a) }
        assertTrue(e.hechos.isEmpty())
    }

    @Test fun cadaLugarSeReconoceSolo() {
        lista.forEach { p -> p.punto?.let { assertEquals(p.nombre, Guia.donde(lista, it.lat, it.lon)?.nombre) } }
        assertNull(Guia.donde(lista, casa.first, casa.second))   // el alojamiento no es un paseo
    }

    @Test fun nadaCerradoNiLejos() {
        /* lunes: museos cerrados */
        assertTrue(Guia.ideas(Guia.Estado(), lista, emptyList(), casa.first, casa.second, 1, h("11:00")).none { it.paseo.nombre in setOf("Palacio Rioja", "Museo Palacio Vergara", "La Sebastiana, casa de Neruda") })
        /* de madrugada no hay nada, y en Mendoza tampoco */
        assertNull(Guia.siguiente(Guia.Estado(), lista, emptyList(), casa.first, casa.second, 3, h("3:00")).second.destino)
        assertFalse(Guia.enLaZona(lista, -32.89, -68.84))
        assertTrue(Guia.ideas(Guia.Estado(), lista, turnos(3), -32.89, -68.84, 3, 660).isEmpty())
    }

    @Test fun elPlanEntraEnLosHorarios() {
        dias.filter { it.dia in 2..5 }.forEach { d -> d.turnos.forEach { t ->
            assertTrue("${t.paseo.nombre} ${t.hora}", Guia.abierto(t.paseo, d.dia, h(t.hora)))   // el 4/1/2027 es lunes: día 2 = martes
            assertTrue(h(t.salir) <= h(t.hora)) }
            assertEquals(d.turnos.map { h(it.hora) }.sorted(), d.turnos.map { h(it.hora) }) }
        assertEquals(1, java.time.LocalDate.parse("2027-01-04").dayOfWeek.value)
    }

    @Test fun avisosPorHora() {
        val l = Guia.eventos(dias, "2027-01-04", 5)
        assertEquals(listOf("2027-01-04T09:00", "2027-01-04T16:40", "2027-01-05T09:00"), l.take(3).map { it.cuando.toString() }); assertTrue(l.take(3).all { it.turno == null })
        assertTrue(Guia.avisoDe(l[1], dirAloj = "Calle 1, Viña").destino!!.busqueda == "Calle 1, Viña" && l[1].checkIn)
        assertFalse(Guia.avisarPorHora(l[1], Guia.Estado(sugerido = Guia.ALOJAMIENTO), true))
        /* lo que adelantaron no aparece más en el resumen de la mañana */
        assertFalse(Guia.avisoDe(l[2], setOf("Centro de Viña")).texto.contains("Centro"))
        assertEquals("2027-01-08", l.last().cuando.toLocalDate().toString())
        assertEquals(6 + dias.filter { it.dia in 2..5 }.sumOf { it.turnos.size }, l.size)
        val ev = l.first { it.turno?.paseo?.nombre == "La Gran Rueda" }
        assertTrue(Guia.avisarPorHora(ev, Guia.Estado(), false))
        assertFalse(Guia.avisarPorHora(ev, Guia.Estado(hechos = setOf("La Gran Rueda")), false))
        assertFalse(Guia.avisarPorHora(ev, Guia.Estado(lugar = "Muelle Vergara", llego = true), true))
        assertTrue(Guia.eventos(dias, "", 5).isEmpty())
    }

    @Test fun seGuardaYSeLee() {
        val e = Guia.Estado("2027-01-05", setOf("Reloj de Flores", "La Sebastiana, casa de Neruda"), "Quinta Vergara", 700, true, "x", setOf("a"), setOf("b"), 705)
        assertEquals(e, Guia.Estado.desde(e.aJson().toString())); assertEquals(Guia.Estado(), Guia.Estado.desde(null))
        assertEquals(setOf("Reloj de Flores", "La Sebastiana, casa de Neruda"), e.en("2027-01-06").hechos); assertEquals("", e.en("2027-01-06").lugar)
    }

    /* ---- 🕔 el lunes, si llegan antes del check-in de las 17 ---- */
    private val espera = Guia.Espera(h("17:00"), casa.first, casa.second, "Calle 1, Viña del Mar")
    private val centro = lista.first { it.nombre == "Centro de Viña" }.punto!!

    @Test fun llegadaTemprano() {
        var e = Guia.Estado().en("2027-01-04"); val av = mutableListOf<Pair<Int, Guia.Aviso>>()
        for (m in h("12:30") until h("17:00")) {
            /* todavía en la ruta hasta las 13; después, siempre van a lo que les sugirió 15 minutos después */
            val donde = if (m < h("13:00")) null else av.lastOrNull { it.first <= m - 15 && it.second.destino?.punto != null }?.second?.destino?.punto
            val (a, b) = if (m < h("13:00")) -32.85 to -70.60 else if (donde != null) donde.lat to donde.lon else casa
            val (n, x) = Guia.paso(e, lista, turnos(1), a, b, 1, m, 0.0, espera); e = n; x?.let { av += m to it }
        }
        assertEquals(h("13:00"), av.first().first); assertTrue(av.first().second.titulo.contains("17:00") && av.first().second.texto.contains("4 h"))
        assertEquals("Centro de Viña", av.first().second.destino!!.nombre)
        assertEquals(1, av.count { it.second.destino?.nombre == Guia.ALOJAMIENTO })
        assertTrue(av.last().second.destino!!.nombre == Guia.ALOJAMIENTO && av.last().first in h("16:20")..h("16:55"))
        /* nada de Valparaíso ni Concón con las valijas en el auto */
        assertTrue(av.mapNotNull { it.second.destino }.all { it.como != Paseos.Como.TREN && it.como != Paseos.Como.MICRO })
        assertTrue("Centro de Viña" in e.hechos)
    }

    @Test fun llegadaSobreLaHora() {
        val (e, a) = Guia.paso(Guia.Estado().en("2027-01-04"), lista, turnos(1), casa.first, casa.second, 1, h("16:25"), 0.0, espera)
        assertEquals(Guia.ALOJAMIENTO, a!!.destino!!.nombre); assertEquals(Guia.ALOJAMIENTO, e.sugerido)
        /* después de las 17 no hay espera: guía normal */
        assertNull(Guia.paso(Guia.Estado().en("2027-01-04"), lista, turnos(1), casa.first, casa.second, 1, h("17:30"), 0.0).second)
    }

    @Test fun estarPocoNoCuenta() {
        var e = Guia.Estado().en("2027-01-05")
        for (m in 660..670) e = Guia.paso(e, lista, turnos(2), centro.lat, centro.lon, 2, m, 0.0).first
        assertTrue(e.llego && e.hechos.isEmpty())                        // 10 minutos en el centro: todavía no
        val (f, a) = Guia.paso(e, lista, turnos(2), -33.0200, -71.5570, 2, 672, 4.0)
        assertTrue(f.hechos.isEmpty()); assertNotEquals("Centro de Viña", a!!.destino!!.nombre)
        assertTrue("Centro de Viña" in Guia.ideas(f.en("2027-01-06"), lista, emptyList(), casa.first, casa.second, 3, 660).map { it.paseo.nombre })   // otro día lo vuelve a sugerir
        for (m in 660..690) e = Guia.paso(e, lista, turnos(2), centro.lat, centro.lon, 2, m, 0.0).first
        assertTrue("Centro de Viña" in e.hechos)
    }
}
