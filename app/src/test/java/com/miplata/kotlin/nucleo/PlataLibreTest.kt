package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class PlataLibreTest {
    private val v = Vacaciones(
        dias = 5, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1500.0, conTarjeta = false,
        destino = "Viña del Mar, Chile", desde = "Perdriel, Mendoza", fechaIda = "2027-01-03", destLat = -33.02, destLon = -71.55,
        rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 380.0, kmPorLitro = 14.0, precioLitro = 2187.0, idaYVuelta = true,
            kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1486.0, tanque = 45.0)),
            Rubro("Alojamiento (por noche)", 41.8, true, moneda = "USD"),
            Rubro("Comida (por día)", 40_000.0, true, extranjera = true),
            Rubro("Salidas y paseos (por día)", 10_000.0, true, extranjera = true)), imprevistos = 10)
    private val fondo = 2_000_000.0

    @Test fun sinTocarNadaNoHayNadaLibre() {
        val p = PlataLibre.calcular(v, fondo)
        assertEquals(0.0, p.liberado, 0.0); assertEquals(0.0, p.libre, 0.0)
        assertEquals(400_000.0, p.disponible, 0.5)      // 50.000 CLP × 5 días × 1,6
        assertEquals(80_000.0, p.porDia, 0.5)
    }

    @Test fun laCruzPasaLosImprevistosALibre() {
        val sin = v.copy(imprevistos = 0, impQuitados = 10)
        val p = PlataLibre.calcular(sin, fondo)
        assertEquals(v.montoImprevistos, p.libre, 1.0)
        assertEquals(v.total, sin.total + p.libre, 1.0)  // la plata no se crea: cambia de lugar
        assertEquals(400_000 + v.montoImprevistos, p.disponible, 1.0)
        /* y se vuelve atrás igualito */
        assertEquals(v.total, sin.copy(imprevistos = 10, impQuitados = 0).total, 0.0)
    }

    @Test fun elPrimerTanqueNoSaleDelViaje() {
        val m = v.copy(tanqueMariela = true)
        assertTrue(v.primerTanque > 1000)
        assertEquals(v.primerTanque, m.primerTanque, 0.0)
        assertEquals(v.naftaAca - v.primerTanque, m.naftaAca, 0.0)
        val p = PlataLibre.calcular(m, fondo)
        assertEquals(v.primerTanque, p.tanque, 0.0)
        assertEquals(v.total - m.total, p.liberado, 1.0)
        /* la ruta por tramos dice lo mismo que el total de la nafta */
        fun nafta(x: Vacaciones) = RutaPorTramo.tramos(x).flatMap { it.pasos }.filter { it.icono == "⛽" && it.moneda == "ARS" }.sumOf { it.pesos }
        assertEquals(nafta(v) - v.primerTanque, nafta(m), 1.0)
        /* el resto del viaje no cambia */
        assertEquals(v.naftaAfuera, m.naftaAfuera, 0.0)
    }

    @Test fun siAlFondoLeFaltabaPrimeroTapaEso() {
        val sin = v.copy(imprevistos = 0, impQuitados = 10)
        val justo = PlataLibre.calcular(sin, sin.total + 1000)
        assertEquals(1000.0, justo.libre, 0.01)
        val falta = PlataLibre.calcular(sin, sin.total - 5000)
        assertEquals(0.0, falta.libre, 0.0); assertEquals(5000.0, falta.falta, 0.01)
    }

    @Test fun loLibreSeLlevaEnDolares() {
        val sin = v.copy(imprevistos = 0, impQuitados = 10, tanqueMariela = true)
        val p = PlataLibre.calcular(sin, fondo)
        val s = SalirCon.calcular(sin, false, 995.0)!!
        val con = s.conLibre(p.libre, 1645.0)
        assertEquals(Math.floor(p.libre / 1645), con.dolaresLibres, 0.0)
        assertEquals(s.dolaresTotal + con.dolaresLibres, con.dolaresTotal, 0.001)
    }

    @Test fun seGuardaYSeLee() {
        val g = v.copy(tanqueMariela = true, imprevistos = 0, impQuitados = 10)
        val r = Vacaciones.desde(kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to g.aJson())))
        assertTrue(r.tanqueMariela); assertEquals(10, r.impQuitados); assertEquals(0, r.imprevistos)
        assertEquals(g.total, r.total, 0.0)
    }
}
