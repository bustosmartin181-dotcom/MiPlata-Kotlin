package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class GuiaGastosTest {
    @Test fun vinaEsUnPocoMasCaraQueLaSerena() {
        val serena = GuiaGastos.para("CLP", "La Serena, Coquimbo, Chile")
        val vina = GuiaGastos.para("CLP", "Viña del Mar, Valparaíso, Chile")
        assertEquals(GuiaGastos.CHILE, serena)
        assertTrue(vina.zip(serena).all { (a, b) -> a.comida > b.comida && a.comida <= b.comida * 1.06 })
        assertEquals(0.0, vina[0].comida % 500, 0.0)
        assertNull(GuiaGastos.zona("ARS", "Viña del Mar"))
        assertEquals("Viña del Mar y alrededores", GuiaGastos.zona("CLP", "Concón, Valparaíso, Chile")?.nombre)
    }

    private fun viaje(comida: Double, salidas: Double, destino: String = "La Serena, Chile") = Vacaciones(
        dias = 5, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1500.0, destino = destino,
        rubros = listOf(Rubro("Comida (por día)", comida, true, extranjera = true), Rubro("Salidas y paseos (por día)", salidas, true, extranjera = true)))

    @Test fun elNivelViejoPasaAlNuevo() {
        val v = GuiaGastos.actualizar(viaje(25_000.0, 5_000.0))
        assertEquals(34_000.0, v.rubros[0].monto, 0.0)
        assertEquals(6_000.0, v.rubros[1].monto, 0.0)
        assertEquals(v.guiaGastos[0].comida, v.rubros[0].monto, 0.0)
        /* lo cargado a mano no se toca */
        val mano = viaje(31_000.0, 5_000.0)
        assertEquals(mano, GuiaGastos.actualizar(mano))
        /* en Viña, al nivel ajustado del lugar */
        val vina = GuiaGastos.actualizar(viaje(42_000.0, 15_000.0, "Viña del Mar, Chile"))
        assertEquals(GuiaGastos.para("CLP", "Viña del Mar")[1].comida, vina.rubros[0].monto, 0.0)
    }
}
