package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

/** Reajuste con MP: los gastos importantes (pagados o pendientes) no se ofrecen como gasto nuevo. */
class FijosMPTest {
    private fun mov(nombre: String, tipo: String, monto: Double, hora: String = "10:00") = MovMP(nombre, tipo, monto, "2026-12-10", hora)

    private val estado = Estado(
        start = "2026-12-04", end = "2027-01-06",
        items = listOf(
            Item("Alejandro Bustos", 138_310.0, p = true),
            Item("Telecom personal", 0.0, p = false, v = true),
            Item("Claude", 39_199.0, p = false),
            Item("Luz", 25_000.0, p = false),
        ),
        planes = listOf(Plan(7, "Radiador", 100_000.0, meses = 2, activo = true)),
    )

    @Test fun reconoceLosDeLaCaptura() {
        val movs = listOf(
            mov("Personal", "personal Pago de servicio", -46_054.0, "18:28"),
            mov("Claude Ai", "Pago online", -39_199.0, "17:05"),
            mov("Vera Bazan Pablo Gabriel", "Transferencia enviada", -30_000.0, "16:34"),
            mov("Martin Enrique Bustos", "Transferencia enviada", -138_310.0, "15:30"),
            mov("Alejandro Agustin Bustos", "Transferencia enviada", -138_310.0, "15:29"),
            mov("Taller Radiadores Sur", "Compra", -50_000.0, "12:00"),
        )
        val (quedan, pagados, pendientes) = LeerMP.separarFijos(movs, LeerMP.fijos(estado), "Martin Enrique Bustos")

        assertEquals(listOf("Alejandro Bustos"), pagados.map { it.fijo.nombre })
        assertEquals(setOf("Telecom personal", "Claude", "Radiador"), pendientes.map { it.fijo.nombre }.toSet())
        /* la transferencia a uno mismo con el mismo monto NO es el pago a Alejandro */
        assertEquals(listOf("Vera Bazan Pablo Gabriel", "Martin Enrique Bustos"), quedan.map { it.nombre })
        assertEquals(2, pendientes.first { it.fijo.nombre == "Claude" }.fijo.indice)
        assertEquals(7L, pendientes.first { it.fijo.nombre == "Radiador" }.fijo.planId)
    }

    @Test fun cadaGastoSeUsaUnaVez() {
        val movs = listOf(mov("Claude Ai", "Pago online", -39_199.0, "17:05"), mov("Claude Ai", "Pago online", -39_199.0, "17:06"))
        val (quedan, _, pendientes) = LeerMP.separarFijos(movs, LeerMP.fijos(estado))
        assertEquals(1, pendientes.size); assertEquals(1, quedan.size)
    }

    @Test fun noConfundeEntradasNiOtrosNombres() {
        val movs = listOf(
            mov("Claude Ai", "Reintegro", 39_199.0),
            mov("Luciana Perez", "Transferencia enviada", -25_000.0),      // mismo monto que Luz, otro nombre
        )
        val (quedan, pagados, pendientes) = LeerMP.separarFijos(movs, LeerMP.fijos(estado))
        assertEquals(2, quedan.size); assertTrue(pagados.isEmpty()); assertTrue(pendientes.isEmpty())
    }

    @Test fun planesTerminadosOInactivosNoCuentan() {
        val s = estado.copy(planes = listOf(Plan(1, "Radiador", 100_000.0, activo = false), Plan(2, "Cubiertas", 80_000.0, activo = true, fin = true)))
        assertTrue(LeerMP.fijos(s).none { it.planId != null })
    }
}
