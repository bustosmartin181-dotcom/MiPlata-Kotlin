package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

/** Reajuste con MP y compras en cuotas (GOcuotas): con los casos reales de diciembre 2026. */
class CuotasMPTest {
    private fun mov(nombre: String, monto: Double, fecha: String = "2026-12-10", tipo: String = "Pago online", hora: String = "18:44") =
        MovMP(nombre, tipo, monto, fecha, hora)

    /* Tres compras distintas: dos en el mismo comercio (Santa Ana), que solo se separan por el valor de la cuota. */
    private val estado = Estado(
        start = "2026-12-04", end = "2027-01-06",
        items = listOf(
            Item("Santa Ana", 8_743.70, p = false, q = Cuotas(2, 4, 34_974.80)),
            Item("Reco Motos", 21_000.0, p = true, q = Cuotas(1, 3, 63_000.0)),
            Item("Santa Ana", 6_187.49, p = false, q = Cuotas(1, 4, 24_749.96)),
            Item("Claude", 39_199.0, p = false),
        ),
    )

    @Test fun leeElNumeroDeCuota() {
        assertEquals(LeerMP.CuotaMP("Go Santaanai", 2, 4), LeerMP.cuotaDe("Go Santaanai 2 4"))
        assertEquals(LeerMP.CuotaMP("Reco Motos", 2, 3), LeerMP.cuotaDe("Reco Motos 2/3"))
        assertEquals(LeerMP.CuotaMP("Farmacia", 3, 6), LeerMP.cuotaDe("Farmacia cuota 3 de 6"))
        assertNull(LeerMP.cuotaDe("Claude Ai"))
        assertNull(LeerMP.cuotaDe("Telecom personal"))
        assertNull(LeerMP.cuotaDe("Kiosco 5 2"))          // 5 de 2 no existe
        assertNull(LeerMP.cuotaDe("12 4"))                // sin nombre
        assertEquals("Santaanai", LeerMP.nombreSugerido("Go Santaanai 2 4"))
        assertEquals("Reco Motos", LeerMP.nombreSugerido("Reco Motos 2/3"))
        assertTrue(LeerMP.esGoCuotas("Go Santaanai 2 4"))
        assertFalse(LeerMP.esGoCuotas("Google"))
    }

    @Test fun separaLasDosComprasDeSantaAnaPorElMonto() {
        val movs = listOf(mov("Go Santaanai 2 4", -8_743.70, hora = "18:44"), mov("Go Santaanai 1 4", -6_187.49, hora = "11:02"))
        val s = LeerMP.separarFijos(movs, LeerMP.fijos(estado))
        assertTrue(s.quedan.isEmpty())
        assertEquals(2, s.pendientes.size)
        val porMonto = s.pendientes.associate { Math.abs(it.mov.monto) to it.fijo.indice }
        assertEquals(0, porMonto[8_743.70])
        assertEquals(2, porMonto[6_187.49])
    }

    @Test fun aceptaElRecargoPorMoverLaFechaYUnDescuento() {
        val conRecargo = LeerMP.separarFijos(listOf(mov("Go Santaanai 2 4", -(6_187.49 + 1_392))), LeerMP.fijos(estado))
        assertEquals(2, conRecargo.pendientes.single().fijo.indice)
        val conDescuento = LeerMP.separarFijos(listOf(mov("Go Santaanai 2 4", -(8_743.70 - 880))), LeerMP.fijos(estado))
        assertEquals(0, conDescuento.pendientes.single().fijo.indice)
    }

    @Test fun unaCuotaNoSeConfundeConOtraCompraSoloPorElNombre() {
        /* Si solo cargaste una de las dos de Santa Ana, la otra no se le pega. */
        val soloUna = estado.copy(items = estado.items.take(1))
        val s = LeerMP.separarFijos(listOf(mov("Go Santaanai 1 4", -6_187.49)), LeerMP.fijos(soloUna))
        assertEquals(1, s.quedan.size)
        /* Si los dos dicen en cuántas cuotas es y no coincide, tampoco. */
        val s2 = LeerMP.separarFijos(listOf(mov("Go Santaanai 2 6", -8_743.70)), LeerMP.fijos(estado))
        assertEquals(1, s2.quedan.size)
    }

    @Test fun cuotaAdelantada() {
        /* Reco Motos ya está pagada este mes (cuota 1) y MP muestra la cuota 2: la pagaste antes de tiempo. */
        val s = LeerMP.separarFijos(listOf(mov("Go Reco Motos 2 3", -(21_000.0 + 1_392))), LeerMP.fijos(estado))
        assertEquals(1, s.adelantadas.size)
        assertTrue(s.pagados.isEmpty())
        /* La misma cuota 1 que ya marcaste: es la que ya estaba pagada. */
        val s2 = LeerMP.separarFijos(listOf(mov("Go Reco Motos 1 3", -21_000.0)), LeerMP.fijos(estado))
        assertEquals(1, s2.pagados.size)
        assertTrue(s2.adelantadas.isEmpty())
    }

    @Test fun elAliasSirveParaLaCuotaQueViene() {
        val rec = mapOf(LeerMP.claveAlias("Go Santaanai 2 4") to "Santa Ana")
        assertEquals("go santaanai", LeerMP.claveAlias("Go Santaanai 2 4"))
        assertEquals("Santa Ana", LeerMP.alias("Go Santaanai 3 4", rec))
        /* Los alias que ya tenías guardados con el nombre entero siguen andando. */
        assertEquals("Peluquería", LeerMP.alias("Brian Martin Uloa", mapOf("brian martin uloa" to "Peluquería")))
        /* Un alias recordado reconoce el gasto importante aunque no compartan palabras. */
        val e = Estado(start = "2026-12-04", end = "2027-01-06", items = listOf(Item("Peluquería", 12_000.0)))
        val s = LeerMP.separarFijos(listOf(mov("Brian Martin Uloa", -12_000.0, tipo = "Transferencia enviada")), LeerMP.fijos(e),
            recordados = mapOf("brian martin uloa" to "Peluquería"))
        assertEquals(1, s.pendientes.size)
    }

    @Test fun losDeAntesDelCobroYLosRechazados() {
        assertTrue(LeerMP.antesDelCobro(mov("Go Santaanai 1 4", -8_743.70, fecha = "2026-11-26"), estado))
        assertFalse(LeerMP.antesDelCobro(mov("Claude Ai", -39_199.0, fecha = "2026-12-04"), estado))
        assertFalse(LeerMP.antesDelCobro(mov("Sin día", -100.0).copy(fecha = null), estado))
        assertTrue(LeerMP.esRechazado(mov("Go Santaanai 2 4", -8_743.70, tipo = "Pago rechazado")))
        assertFalse(LeerMP.esRechazado(mov("Claude Ai", -39_199.0)))
    }
}
