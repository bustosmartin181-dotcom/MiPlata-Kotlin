package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class PlataDelViajeTest {
    private val v = Vacaciones(dias = 4, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1500.0, conTarjeta = false,
        destino = "La Serena, Coquimbo, Chile", desde = "Perdriel, Mendoza", fechaIda = "2028-02-10", destLat = -32.93, destLon = -71.52,
        rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 380.0, kmPorLitro = 14.0, precioLitro = 2187.0, idaYVuelta = true,
            kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1486.0, tanque = 45.0)), Rubro("Comida (por día)", 50_000.0, true, extranjera = true)))
    private val hoy = "2028-02-01"
    private val tienen = mapOf("USD" to 150.0, "ARS" to 700_000.0)
    private fun pg(t: Map<String, Double>) = ParaGastar.calcular(v, t, emptySet(), 1000.0, hoy)!!
    private fun faltan(t: Map<String, Double>, elegido: Map<String, Double> = emptyMap(), dia: String = hoy) =
        PlataDelViaje.faltaComprar(v, pg(t), elegido, 1600.0, 1.75, dia)

    @Test fun loQueFaltaComprarNoCuentaHastaComprarlo() {
        val f = faltan(tienen, mapOf("USD" to 40.0)); val antes = PlataDelViaje.pesos(v, tienen, f, emptySet())
        assertEquals(listOf("USD", "CLP"), f.map { it.moneda }); assertEquals(64_000.0, f[0].pesos, 0.0)
        val despues = EnElCamino.bolsillo(tienen, emptyList(), f.map { EnElCamino.Cambio("ARS", it.pesos, it.moneda, it.monto) })
        val ya = f.fold(emptyMap<String, Double>()) { e, c -> PlataDelViaje.trasComprar(e, EnElCamino.Cambio("ARS", c.pesos, c.moneda, c.monto), true) }
        /* lo que se puede gastar sube justo en lo comprado */
        assertEquals(pg(tienen).total + 40_000 + f[1].monto, pg(despues).total, 0.01)
        assertTrue(faltan(despues, ya).isEmpty())
        /* bajan los pesos, y lo que no se toca queda igual */
        val p = PlataDelViaje.pesos(v, despues, faltan(despues, ya), emptySet())
        assertEquals(antes.total - f.sumOf { it.pesos }, p.total, 0.01); assertEquals(0.0, p.comprar, 0.0)
        assertEquals(antes.sinTocar, p.sinTocar, 0.01)
    }

    @Test fun losDolaresSoloSiLoDecidieron() {
        /* con dólares cargados y sin haber decidido nada, no manda a comprar más: solo unos pocos de los de allá */
        assertEquals(listOf("CLP"), faltan(tienen).map { it.moneda })
        assertEquals(40.0, faltan(tienen, mapOf("USD" to 40.0)).first { it.moneda == "USD" }.monto, 0.0)
        /* ya salieron */
        assertTrue(faltan(tienen, dia = "2028-02-10").isEmpty())
    }

    @Test fun losDeAllaFaltanMientrasNoLosTengan() {
        val sugiere = faltan(tienen).first { it.moneda == "CLP" }.monto
        /* quedó marcado "ya compré" pero no tienen ninguno: sigue faltando */
        assertEquals(sugiere, faltan(tienen, mapOf("USD" to 0.0, "CLP" to 0.0)).single().monto, 0.0)
        assertTrue(faltan(tienen + ("CLP" to 5_000.0), mapOf("USD" to 0.0, "CLP" to 0.0)).isEmpty())
        /* decidieron cambiar dólares al cruzar: no se compra ninguno acá */
        assertTrue(PlataDelViaje.faltaComprar(v, pg(tienen), mapOf("USD" to 0.0, "CLP" to 9_000.0), 1600.0, 1.75, hoy, cambianAlla = true).isEmpty())
        /* borrar una compra la deja faltando de nuevo */
        val c = EnElCamino.Cambio("ARS", 64_000.0, "USD", 40.0)
        assertEquals(mapOf("USD" to 40.0), PlataDelViaje.trasQuitar(PlataDelViaje.trasComprar(mapOf("USD" to 40.0), c, true), c))
        assertTrue(PlataDelViaje.trasQuitar(emptyMap(), c).isEmpty())
    }

    @Test fun reparteEntreLaManoYPrex() {
        /* con lo que tienen de verdad: lo que falta comprar no aparece */
        assertEquals(PlataDelViaje.Llevar(80.0, 0.0, 70.0), PlataDelViaje.comoLlevarla(pg(tienen), 70.0))
        assertEquals(PlataDelViaje.Llevar(150.0, 5_000.0, 0.0), PlataDelViaje.comoLlevarla(pg(tienen + ("CLP" to 5_000.0)), 0.0))
        /* nunca más de lo que hay */
        assertEquals(PlataDelViaje.Llevar(0.0, 0.0, 150.0), PlataDelViaje.comoLlevarla(pg(tienen), 500.0))
        /* si no dijeron cuánto, quedan 100 en billetes; si dijeron cero, es cero */
        assertEquals(120.0, PlataDelViaje.enPrex(null, 220.5), 0.0); assertEquals(0.0, PlataDelViaje.enPrex(null, 60.0), 0.0)
        assertEquals(0.0, PlataDelViaje.enPrex(0.0, 220.0), 0.0); assertEquals(0.0, PlataDelViaje.enPrex(null, -5.0), 0.0)
    }

    @Test fun laRutaDeAcaLlevaMargen() {
        assertEquals(120_000.0, PlataDelViaje.conMargen(108_000.0), 0.0); assertEquals(0.0, PlataDelViaje.conMargen(0.0), 0.0)
        assertEquals(210_000.0, PlataDelViaje.conMargen(200_000.0), 0.0)
        val ps = EnElCamino.paradas(v).filter { it.moneda == "ARS" }
        assertTrue(ps.size >= 3)
        assertEquals(PlataDelViaje.conMargen(ps.sumOf { it.monto }), PlataDelViaje.rutaDeAca(v, emptySet()), 0.0)
        assertEquals(0.0, PlataDelViaje.rutaDeAca(v, ps.map { it.id }.toSet()), 0.0)
        assertEquals(PlataDelViaje.conMargen(ps.filter { it.id != EnElCamino.SALIDA }.sumOf { it.monto }), PlataDelViaje.rutaDeAca(v.copy(tanqueMariela = true), emptySet()), 0.0)
    }

    @Test fun comprarPorOtroLadoTambienDescuenta() {
        val e = mapOf("USD" to 40.0)
        fun c(de: String, a: String, n: Double) = EnElCamino.Cambio(de, 1.0, a, n)
        assertEquals(mapOf("USD" to 10.0), PlataDelViaje.trasComprar(e, c("ARS", "USD", 30.0), false))
        assertEquals(mapOf("USD" to 0.0), PlataDelViaje.trasComprar(e, c("ARS", "USD", 100.0), false))
        assertEquals(mapOf("USD" to 0.0), PlataDelViaje.trasComprar(e, c("ARS", "USD", 30.0), true))
        assertEquals(e, PlataDelViaje.trasComprar(e, c("USD", "CLP", 5_000.0), false))
        assertEquals(15_000.0, ParaGastar.paraArrancar(8_150.0), 0.0); assertEquals(15_000.0, ParaGastar.paraArrancar(11_750.0), 0.0); assertEquals(0.0, ParaGastar.paraArrancar(0.0), 0.0)
    }
}
