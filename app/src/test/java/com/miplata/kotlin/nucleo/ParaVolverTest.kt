package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class ParaVolverTest {
    /* un viaje de ejemplo: sale el lunes 7/2/2028, 5 noches, vuelve el sábado 12/2 */
    private val v = Vacaciones(dias = 5, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1_500.0, destino = "Viña del Mar, Chile", desde = "Mendoza",
        fechaIda = "2028-02-07", destLat = -33.02, destLon = -71.55, rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 420.0, kmPorLitro = 17.0,
            precioLitro = 2_000.0, idaYVuelta = true, kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1_486.0, tanque = 45.0))))
    private val vuelta = EnElCamino.paradas(v).filter { it.vuelta && it.moneda == "CLP" }
    private fun a(hoy: String, hechas: Set<String> = emptySet(), listo: Boolean = false) = ParaVolver.calcular(v, hechas, hoy, listo)

    @Test fun sePrendeDosDiasAntesYSeApagaAlVolver() {
        assertEquals("2028-02-12", v.fechaVuelta)
        listOf("2028-01-30", "2028-02-07", "2028-02-09", "2028-02-13").forEach { assertNull(it, a(it)) }
        listOf("2028-02-10", "2028-02-11", "2028-02-12").forEach { assertNotNull(it, a(it)) }
    }

    @Test fun elMontoSaleDeLoQueFaltaPagarDeLaVuelta() {
        val r = a("2028-02-10")!!; val suma = vuelta.sumOf { it.monto }
        assertEquals(ParaGastar.rutaPendiente(EnElCamino.paradas(v), emptySet(), "CLP").second, suma, 0.0)
        assertTrue(r.monto >= suma && r.monto - suma < 5_000 && r.monto % 5_000 == 0.0)
        assertEquals("los peajes y la bencina", r.para)
        /* ya cargaron la bencina: queda menos, y solo los peajes */
        val b = a("2028-02-12", setOf("alla"))!!
        assertTrue(b.monto < r.monto); assertEquals("los peajes", b.para)
        /* todo pagado: no hay nada que recordar */
        assertNull(a("2028-02-12", vuelta.map { it.id }.toSet()))
    }

    @Test fun yaLosTengo() { assertTrue(a("2028-02-10", listo = true)!!.listo); assertFalse(a("2028-02-10")!!.listo) }

    @Test fun redondeaParaArriba() {
        assertEquals(40_000.0, ParaVolver.redondear(37_750.0), 0.0); assertEquals(40_000.0, ParaVolver.redondear(38_750.0), 0.0)
        assertEquals(40_000.0, ParaVolver.redondear(40_000.0), 0.0); assertEquals(3_500.0, ParaVolver.redondear(3_300.0), 0.0)
    }

    @Test fun cuando() {
        assertEquals("el sábado", ParaVolver.cuando("2028-02-12", "2028-02-10")); assertEquals("mañana", ParaVolver.cuando("2028-02-12", "2028-02-11"))
        assertEquals("hoy", ParaVolver.cuando("2028-02-12", "2028-02-12"))
    }

    @Test fun enElPaisOSinFechaNoAvisa() {
        assertNull(ParaVolver.calcular(v.copy(fuera = false, moneda = "ARS"), emptySet(), "2028-02-10", false))
        assertNull(ParaVolver.calcular(v.copy(fechaIda = ""), emptySet(), "2028-02-10", false))
    }
}
