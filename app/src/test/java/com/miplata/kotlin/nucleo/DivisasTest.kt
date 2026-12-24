package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test

class DivisasTest {
    /* dólar oficial $1.450; 1 US$ = 950 pesos chilenos → 1 CLP = $1,526… */
    private val cot = Divisas.armar(1450.0, mapOf("CLP" to 950.0, "BRL" to 5.0, "ARS" to 1400.0), "2026-12-15")!!

    @Test fun tarjetaSumaElTreintaPorCiento() {
        val c = Divisas.cuanto(25000.0, "CLP", cot)!!
        assertEquals(25000 * 1450 / 950.0, c.tarjetaEnDolares, 1e-6)
        assertEquals(c.tarjetaEnDolares * 1.3, c.tarjetaEnPesos, 1e-6)
        assertEquals(25000 / 950.0, c.dolares, 1e-9)
    }

    @Test fun dolaresDirecto() {
        val c = Divisas.cuanto(100.0, "USD", cot)!!
        assertEquals(145000.0, c.tarjetaEnDolares, 1e-9)
        assertEquals(188500.0, c.tarjetaEnPesos, 1e-9)
        assertEquals(100.0, c.dolares, 1e-9)
    }

    @Test fun sinCotizacionNoInventa() {
        assertNull(Divisas.cuanto(10.0, "EUR", cot))
        assertNull(Divisas.armar(null, emptyMap(), "x"))
    }

    @Test fun sinOficialUsaElDeMercadoYAvisa() {
        val c = Divisas.armar(null, mapOf("ARS" to 1400.0, "CLP" to 950.0), "x")!!
        assertTrue(c.aproximado); assertEquals(1400.0, c.oficial, 1e-9)
    }

    @Test fun convierteEntreMonedas() {
        assertEquals(950.0, Divisas.convertir(1450.0, "ARS", "CLP", cot)!!, 1e-6)
        assertEquals(5.0, Divisas.convertir(950.0, "CLP", "BRL", cot)!!, 1e-6)
    }

    @Test fun leeLasRespuestas() {
        assertEquals(1450.0, Divisas.leerOficial("""{"moneda":"USD","casa":"oficial","nombre":"Oficial","compra":1400,"venta":1450,"fechaActualizacion":"2026-12-15T10:00:00.000Z"}""")!!, 1e-9)
        val m = Divisas.leerPorDolar("""{"result":"success","base_code":"USD","rates":{"USD":1,"ARS":1420.5,"CLP":951.2}}""")
        assertEquals(951.2, m["CLP"]!!, 1e-9)
        assertNull(Divisas.leerOficial("<html>error</html>"))
        assertTrue(Divisas.leerPorDolar("nada").isEmpty())
    }

    @Test fun seGuardaYSeLee() {
        val otra = Divisas.Cotizaciones.desde(cot.aJson())!!
        assertEquals(cot.pesosPor, otra.pesosPor); assertEquals("2026-12-15", otra.fecha)
        assertNull(Divisas.Cotizaciones.desde(JsonObject(emptyMap())))
    }

    @Test fun monedaPorPais() {
        assertEquals("CLP", Divisas.dePais("cl")); assertEquals("ARS", Divisas.dePais("AR"))
        assertEquals("BRL", Divisas.dePais("BR")); assertEquals("USD", Divisas.dePais("US"))
    }

    @Test fun vacacionesConGastosEnPesosChilenos() {
        val clp = 1450 / 950.0
        val v = Vacaciones(7, listOf(Rubro("Viaje", 100000.0, false), Rubro("Alojamiento (por noche)", 50000.0, true, extranjera = true)), 0,
            moneda = "CLP", cambio = clp, dolar = 1450.0, conTarjeta = true)
        assertEquals(100000.0 + 50000 * 7 * clp * 1.3, v.subtotal, 1e-6)
        assertEquals(100000.0 + 50000 * 7 * clp, v.copy(conTarjeta = false).subtotal, 1e-6)
        /* sin cambio guardado no se multiplica por nada raro */
        assertEquals(100000.0 + 50000 * 7, v.copy(cambio = 0.0).subtotal, 1e-6)
        /* se guarda y se lee igual */
        val leida = Vacaciones.desde(JsonObject(mapOf(Vacaciones.CLAVE to v.aJson())))
        assertEquals(v.subtotal, leida.subtotal, 1e-6)
        assertTrue(leida.rubros[1].extranjera); assertEquals("CLP", leida.moneda)
    }

    @Test fun cuentaRegresiva() {
        val v = Vacaciones(fechaIda = "2027-01-10")
        assertEquals(26, v.diasHasta("2026-12-15"))
        assertEquals(0, v.diasHasta("2027-01-10"))
        assertNull(v.diasHasta("2027-01-11")); assertNull(Vacaciones().diasHasta("2026-12-15"))
    }

    @Test fun lasTresFormasDePagar() {
        /* llevás dólares a $1.450 y en Chile te dan 940 por dólar */
        val ops = Divisas.opciones("CLP", cot, 1450.0, 940.0).associate { it.forma to it.pesosPorUnidad }
        assertEquals(1450 / 940.0, ops[Divisas.Forma.EFECTIVO]!!, 1e-9)
        assertEquals(1450 / 950.0, ops[Divisas.Forma.TARJETA_DOLARES]!!, 1e-9)
        assertEquals(1450 / 950.0 * 1.3, ops[Divisas.Forma.TARJETA_PESOS]!!, 1e-9)
        /* si allá te dan más que el mercado, el efectivo pasa a ser lo más barato */
        assertEquals(Divisas.Forma.EFECTIVO, Divisas.opciones("CLP", cot, 1450.0, 980.0).minByOrNull { it.pesosPorUnidad }!!.forma)
        /* sin saber cuánto te dan allá, el efectivo no aparece */
        assertEquals(2, Divisas.opciones("CLP", cot, 1450.0, 0.0).size)
        /* en dólares: efectivo = el dólar del banco */
        assertEquals(1450.0, Divisas.opciones("USD", cot, 1450.0, 0.0).first { it.forma == Divisas.Forma.EFECTIVO }.pesosPorUnidad, 1e-9)
    }

    @Test fun casaDeCambioPorDefecto() {
        assertEquals(950.0, Divisas.porDolarMercado("CLP", cot), 1e-6)
        assertEquals(931.0, Divisas.porDolarCasa("CLP", cot), 1e-6)
    }

    @Test fun cambiarElOficialMueveTodo() {
        val c = Divisas.conOficial(cot, 1500.0, "hoy")
        assertEquals(1500.0, c.oficial, 1e-9)
        assertEquals(950.0, Divisas.porDolarMercado("CLP", c), 1e-6)
    }

    @Test fun losTresValoresDanLoMismoDesdeCualquiera() {
        val casos = listOf(Divisas.tres(100.0, Divisas.Escribe.DOLARES, 931.0, 1450.0),
            Divisas.tres(93100.0, Divisas.Escribe.ALLA, 931.0, 1450.0),
            Divisas.tres(145000.0, Divisas.Escribe.ARGENTINOS, 931.0, 1450.0))
        casos.forEach { t ->
            assertEquals(100.0, t.dolares!!, 1e-9); assertEquals(93100.0, t.alla!!, 1e-6); assertEquals(145000.0, t.argentinos!!, 1e-6)
        }
    }

    @Test fun losTresValoresSinCotizacionNoInventan() {
        val sinAlla = Divisas.tres(100.0, Divisas.Escribe.DOLARES, 0.0, 1450.0)
        assertNull(sinAlla.alla); assertEquals(145000.0, sinAlla.argentinos!!, 1e-6)
        val desdeAlla = Divisas.tres(5000.0, Divisas.Escribe.ALLA, 0.0, 1450.0)
        assertEquals(5000.0, desdeAlla.alla!!, 1e-9); assertNull(desdeAlla.dolares); assertNull(desdeAlla.argentinos)
        assertNull(Divisas.tres(5000.0, Divisas.Escribe.ARGENTINOS, 931.0, 0.0).dolares)
    }

    @Test fun aQueMonedaPasanLosDolares() {
        assertEquals("CLP", Divisas.monedaDeAlla("CLP"))
        assertNull(Divisas.monedaDeAlla("USD")); assertNull(Divisas.monedaDeAlla("ARS")); assertNull(Divisas.monedaDeAlla(""))
    }
}
