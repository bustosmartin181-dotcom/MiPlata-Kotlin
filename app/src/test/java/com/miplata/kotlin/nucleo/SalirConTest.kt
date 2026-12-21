package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class SalirConTest {
    private val v = Vacaciones(
        dias = 5, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1500.0, conTarjeta = false,
        destino = "Concón, Valparaíso, Chile", desde = "Perdriel, Mendoza", fechaIda = "2027-01-03", destLat = -32.93, destLon = -71.52,
        rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 380.0, kmPorLitro = 14.0, precioLitro = 2187.0, idaYVuelta = true,
            kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1486.0, tanque = 45.0)),
            Rubro("Alojamiento (por noche)", 41.8, true, moneda = "USD"),
            Rubro("Comida (por día)", 40_000.0, true, extranjera = true)), imprevistos = 0)

    @Test fun losSobresSonLosDeLaRuta() {
        val s = SalirCon.calcular(v, alojEnAlla = false, allaPorDolar = 930.0)!!
        val t = RutaPorTramo.tramos(v)
        assertEquals(t[0].enOtras["CLP"]!!, s.allaIda, 0.0)
        assertEquals(t[1].enOtras["CLP"]!!, s.allaVuelta, 0.0)
        assertTrue(s.bencinaVuelta)
        assertEquals(209.0, s.alojDolares!!, 0.01)
        assertEquals(Math.ceil(209.0 * 930), s.alojAlla!!, 0.0)
        assertTrue(s.pesosParaComprar >= s.allaTotal * 1.6)
        /* comida en dólares, sin el alojamiento */
        assertEquals(40_000.0 * 5 * 1.6 / 1500.0, s.dolaresResto!!, 5.0)
    }

    @Test fun alojamientoEnChilenosVaAlSobreDeLaIda() {
        val d = SalirCon.calcular(v, alojEnAlla = false, allaPorDolar = 930.0)!!
        val c = SalirCon.calcular(v, alojEnAlla = true, allaPorDolar = 930.0)!!
        assertEquals(d.allaIda + c.alojAlla!!, c.allaIda, 0.0)
        assertEquals(d.allaVuelta, c.allaVuelta, 0.0)
        assertEquals(d.dolaresResto!!, c.dolaresResto!!, 0.01)
    }

    @Test fun conDolaresDelBancoSeAhorra() {
        val d = SalirCon.calcular(v, alojEnAlla = false, allaPorDolar = 995.0, pesosPorUnidadAca = 1.75)!!
        assertEquals(d.alojDolares!! + d.dolaresResto!!, d.dolaresTotal, 0.01)
        /* 209 dólares a $1.645 contra 209×995 chilenos a $1,75 */
        assertEquals(Math.ceil(209.0 * 995) * 1.75 - 209.0 * 1645, d.ahorroConDolares(1645.0)!!, 1.0)
        val c = SalirCon.calcular(v, alojEnAlla = true, allaPorDolar = 995.0, pesosPorUnidadAca = 1.75)!!
        assertNull(c.ahorroConDolares(1645.0))
        assertEquals(c.dolaresResto!!, c.dolaresTotal, 0.01)
    }

    @Test fun enArgentinaNoHaceFalta() {
        assertNull(SalirCon.calcular(v.copy(fuera = false, moneda = "ARS"), false))
    }
}
