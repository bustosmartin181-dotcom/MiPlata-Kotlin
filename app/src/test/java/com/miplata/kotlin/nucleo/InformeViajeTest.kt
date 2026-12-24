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
            "Combustible", "Cristo Redentor", "Peajes*: 7 de ida y 7 de vuelta", "Panquehue", "Llevar en efectivo: CLP 42.300",
            "Dólares a comprar", "A tener en cuenta", "Faltan 18 días").forEach { assertTrue("falta: $it", it in t) }
    }

    @Test fun conLoQueTienenDaLaMismaCuentaQueLaPlata() {
        val tienen = mapOf("USD" to 200.0, "ARS" to 600_000.0)
        val pg = ParaGastar.calcular(v, tienen, emptySet(), 1000.0, "2026-12-15")!!
        val faltan = listOf(PlataDelViaje.Compra("USD", 70.0, 1600.0), PlataDelViaje.Compra("CLP", 20_000.0, 1.8))
        val p = PlataDelViaje.pesos(v, tienen, faltan, emptySet())
        val t = InformeViaje.texto(v, "2026-12-15", "Mis vacaciones", 1.8, pg, faltan, p, "el banco")
        println(t)
        fun n(x: Double) = "%,d".format(Math.round(x)).replace(',', '.')
        listOf("LO QUE TIENEN en el banco", "🇺🇸 US$ 200\n", "🇦🇷 $ 600.000\n", "🇨🇱 CLP 0\n", "PARA GASTAR POR DÍA: US$ ${n(pg.porDia / 1000)}* (CLP ${n(pg.redondo(pg.porDia))})", "Falta comprar", "US$ 70: unos $ 112.000", "CLP 20.000: unos $ 36.000",
            "lo que falta: $ 148.000", "Sin tocar, de respaldo: $ ${n(p.sinTocar)}", "Todo el viaje sale").forEach { assertTrue("falta: $it", it in t) }
        assertFalse("Dólares a comprar" in t); assertFalse("Llevar en efectivo" in t); assertFalse("paréntesis" in t)
        assertTrue("ya compraron todo" in InformeViaje.texto(v, "2026-12-15", pg = pg))
        /* ya de viaje no se habla de comprar */
        assertFalse("Falta comprar" in InformeViaje.texto(v, "2027-01-03", pg = pg))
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
