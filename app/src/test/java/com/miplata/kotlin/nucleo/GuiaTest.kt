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
        assertEquals("2027-01-05T09:00", l.first().cuando.toString()); assertNull(l.first().turno)
        assertEquals("2027-01-08", l.last().cuando.toLocalDate().toString())
        assertEquals(4 + dias.filter { it.dia in 2..5 }.sumOf { it.turnos.size }, l.size)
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
}
