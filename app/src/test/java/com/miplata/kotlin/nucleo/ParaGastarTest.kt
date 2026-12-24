package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class ParaGastarTest {
    private val v = Vacaciones(dias = 5, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1500.0, conTarjeta = false,
        destino = "La Serena, Coquimbo, Chile", desde = "Perdriel, Mendoza", fechaIda = "2028-02-10", destLat = -32.93, destLon = -71.52,
        rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 380.0, kmPorLitro = 14.0, precioLitro = 2187.0, idaYVuelta = true,
            kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1486.0, tanque = 45.0)), Rubro("Comida (por día)", 40_000.0, true, extranjera = true)))
    private val paradas = EnElCamino.paradas(v)
    private val ruta = ParaGastar.rutaPendiente(paradas, emptySet(), "CLP")

    @Test fun saleDeLoQueTienenYNoDelPlan() {
        val r = ParaGastar.calcular(v, mapOf("USD" to 200.0, "ARS" to 500_000.0), false, emptySet(), 1000.0, "2028-02-01")!!
        assertTrue(r.ida > 0 && r.vuelta > 0)
        assertEquals(200_000 + r.comprar - ruta.first - ruta.second, r.total, 0.01)
        assertEquals(r.total / 5, r.porDia, 0.01)
        /* cambiar el plan de comida no cambia lo que tienen */
        val otro = v.copy(rubros = v.rubros.map { if (it.viaje == null) it.copy(monto = 90_000.0) else it })
        assertEquals(r, ParaGastar.calcular(otro, mapOf("USD" to 200.0, "ARS" to 500_000.0), false, emptySet(), 1000.0, "2028-02-01"))
    }

    @Test fun comprarLosDeArranqueNoCambiaLaCuenta() {
        val antes = ParaGastar.calcular(v, mapOf("USD" to 200.0), false, emptySet(), 1000.0, "2028-02-01")!!
        val despues = ParaGastar.calcular(v, mapOf("USD" to 200.0, "CLP" to antes.comprar), true, emptySet(), 1000.0, "2028-02-01")!!
        assertEquals(0.0, despues.comprar, 0.0); assertEquals(antes.total, despues.total, 0.01)
        assertEquals(30_000.0, ParaGastar.paraArrancar(8_150.0, 995.0), 0.0)
    }

    @Test fun pagarUnPeajeDelPlanNoCambiaLoQuePuedenGastar() {
        val p = paradas.first { it.moneda == "CLP" && it.monto > 0 }
        val a = ParaGastar.calcular(v, mapOf("USD" to 200.0, "CLP" to 30_000.0), true, emptySet(), 1000.0, "2028-02-10")!!
        val b = ParaGastar.calcular(v, mapOf("USD" to 200.0, "CLP" to 30_000.0 - p.monto), true, setOf(p.id), 1000.0, "2028-02-10")!!
        assertEquals(a.total, b.total, 0.01)
    }

    @Test fun losDiasQueFaltan() {
        fun dias(hoy: String) = ParaGastar.calcular(v, mapOf("USD" to 200.0), true, emptySet(), 1000.0, hoy)!!.dias
        assertEquals(5, dias("2028-02-10")); assertEquals(3, dias("2028-02-12")); assertEquals(1, dias("2028-02-15"))
        assertNull(ParaGastar.calcular(v, mapOf("ARS" to 900_000.0), false, emptySet(), 1000.0, "2028-02-01"))
    }

    @Test fun corregirLoQueTenemosNoCuentaDosVecesLaCompra() {
        val compra = listOf(EnElCamino.Cambio("ARS", 450_000.0, "USD", 300.0)); val gastos = listOf("USD" to 200.0)
        val tienen = mapOf("ARS" to 350_000.0, "USD" to 100.0)
        val q = EnElCamino.bolsillo(LoQueQueda.inicioPara(tienen, gastos, compra), gastos, compra)
        assertEquals(350_000.0, q["ARS"]!!, 0.01); assertEquals(100.0, q["USD"]!!, 0.01)
    }

    @Test fun laCargaVaASuParada() {
        assertEquals("alla", EnElCamino.paradaDeCarga(paradas, "CLP", true, "Copec"))
        assertEquals("usp-ida", EnElCamino.paradaDeCarga(paradas, "ARS", true, "YPF Uspallata"))
        assertEquals(EnElCamino.SALIDA, EnElCamino.paradaDeCarga(paradas, "ARS", true, "YPF Luján"))
        assertEquals("usp-vuelta", EnElCamino.paradaDeCarga(paradas, "ARS", false, "YPF Uspallata"))
        assertEquals("", EnElCamino.paradaDeCarga(emptyList(), "ARS", true, ""))
    }
}
