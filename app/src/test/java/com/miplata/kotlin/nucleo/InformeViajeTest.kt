package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class InformeViajeTest {
    private val v = Vacaciones(
        dias = 5, fuera = true, moneda = "CLP", cambio = 1.5, dolar = 1500.0, conTarjeta = false,
        destino = "La Serena, Coquimbo, Chile", desde = "Perdriel, Mendoza", fechaIda = "2027-01-02",
        destLat = -29.9027, destLon = -71.2519, nombreAloj = "A pasos de todos", linkAloj = "https://www.airbnb.com.ar/rooms/1",
        rubros = listOf(
            Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 700.0, kmPorLitro = 18.1, precioLitro = 1600.0, idaYVuelta = true,
                kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1590.0)),
            Rubro("Alojamiento (por noche)", 41.8, true, moneda = "USD"),
            Rubro("Comida (por día)", 40_000.0, true, extranjera = true),
            Rubro("Salidas y paseos (por día)", 20_000.0, true, extranjera = true)),
        imprevistos = 10)

    @Test fun elInformeTraeTodo() {
        val t = InformeViaje.texto(v, "2026-12-15")
        println(t)
        listOf("*Viaje a La Serena", "Del 02/01 al 07/01", "TOTAL DEL VIAJE", "A pasos de todos", "airbnb.com.ar",
            "Combustible", "Cristo Redentor", "Peajes*: 7 de ida y 7 de vuelta", "Panquehue", "Llevar en efectivo: CLP 42.500",
            "Dólares a comprar", "A tener en cuenta", "Faltan 18 días").forEach { assertTrue("falta: $it", it in t) }
    }

    @Test fun conLoQueTienenDaLaMismaCuentaQueElInicio() {
        val pg = ParaGastar.calcular(v, mapOf("USD" to 200.0), false, emptySet(), 1000.0, "2026-12-15")!!
        val t = InformeViaje.texto(v, "2026-12-15", "Mis vacaciones", 1.8, pg, 100_000.0)
        println(t)
        fun clp(n: Double) = "CLP " + "%,d".format(Math.round(n)).replace(',', '.')
        listOf("PARA GASTAR EN CHILE: ${clp(pg.total)}", "${clp(pg.porDia)} por día", "Salir de casa con", clp(pg.comprar), "Todo el viaje sale").forEach { assertTrue("falta: $it", it in t) }
        /* los únicos dólares que nombra son los que tienen */
        assertEquals(setOf("200"), Regex("US\\$ ([\\d.]+)").findAll(t.lines().filterNot { "la noche ×" in it }.joinToString("\n")).map { it.groupValues[1] }.toSet())
        assertFalse("Dólares a comprar" in t); assertFalse("Llevar en efectivo" in t); assertFalse("paréntesis" in t)
        /* ya de viaje: sin "salir de casa con" */
        assertFalse("Salir de casa con" in InformeViaje.texto(v, "2027-01-03", pg = pg))
    }

    @Test fun losDolaresParaAllaNoCuentanLaNaftaArgentina() {
        val d = InformeViaje.dolaresParaAfuera(v)!!
        val total = v.total / v.dolar
        assertTrue(d < total)
        assertEquals(total - v.naftaAca / v.dolar, d, 0.01)
    }
}

class ArreglosPanelTest {
    @Test fun limpiaElSaludoDeCozycozy() {
        assertEquals("", LinkAlojamiento.limpiarNombre("¡Hola! Mira lo que he encontrado en cozycozy."))
        assertEquals("A pasos de todos", LinkAlojamiento.limpiarNombre("A pasos de todos"))
        val c = LinkAlojamiento.extraer("¡Hola! Mira lo que he encontrado en cozycozy. https://www.cozycozy.com/ar/shared?path=x")!!
        assertEquals("", c.nombre)
    }

    @Test fun conPocosDiasSeJuntaPorSemana() {
        val v = Vacaciones(fechaIda = "2027-01-03")
        val (cada, n, monto) = v.cuantoJuntar("2026-12-15", 1_096_438.0)!!
        assertEquals("por semana", cada); assertEquals(3, n); assertEquals(Math.ceil(1_096_438.0 / 3), monto, 1e-9)
        assertEquals("por mes", Vacaciones(fechaIda = "2027-03-10").cuantoJuntar("2026-12-15", 300_000.0)!!.first)
    }
}
