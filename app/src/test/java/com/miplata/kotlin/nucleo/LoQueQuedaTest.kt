package com.miplata.kotlin.nucleo

import org.junit.Assert.assertEquals
import org.junit.Test

class LoQueQuedaTest {
    @Test fun comprarDolaresNoEsGastar() {
        val r = LoQueQueda.calcular(mapOf("ARS" to 1_150_000.0), emptyList(),
            listOf(EnElCamino.Cambio("ARS", 600_000.0, "USD", 400.0)), dolarHoy = 1600.0)
        val usd = r.monedas.first { it.codigo == "USD" }
        assertEquals(400.0, usd.queda, 0.01)
        assertEquals(1500.0, usd.aPrecioDe, 0.01)          // al precio que pagaron, no al de hoy
        assertEquals(550_000.0, r.monedas.first { it.codigo == "ARS" }.queda, 0.01)
        assertEquals(1_150_000.0, r.totalPesos, 0.01)       // la misma plata, repartida
    }

    @Test fun gastarDolaresBajaElTotal() {
        val r = LoQueQueda.calcular(mapOf("ARS" to 1_000_000.0), listOf("USD" to 100.0),
            listOf(EnElCamino.Cambio("ARS", 600_000.0, "USD", 400.0)), dolarHoy = 1600.0)
        assertEquals(300.0, r.monedas.first { it.codigo == "USD" }.queda, 0.01)
        assertEquals(850_000.0, r.totalPesos, 0.01)
    }

    @Test fun chilenosCompradosConDolares() {
        val r = LoQueQueda.calcular(mapOf("ARS" to 1_000_000.0), emptyList(),
            listOf(EnElCamino.Cambio("ARS", 600_000.0, "USD", 400.0), EnElCamino.Cambio("USD", 100.0, "CLP", 93_000.0)), dolarHoy = 1600.0)
        val clp = r.monedas.first { it.codigo == "CLP" }
        assertEquals(93_000.0, clp.queda, 0.01)
        assertEquals(150_000.0, clp.enPesos, 1.0)           // 100 dólares a $1.500
        assertEquals(1_000_000.0, r.totalPesos, 1.0)
    }

    @Test fun sinCambiosUsaLaCotizacionDeHoy() {
        val r = LoQueQueda.calcular(mapOf("ARS" to 100_000.0, "USD" to 50.0), emptyList(), emptyList(), dolarHoy = 1600.0)
        assertEquals(180_000.0, r.totalPesos, 0.01)
    }
}
