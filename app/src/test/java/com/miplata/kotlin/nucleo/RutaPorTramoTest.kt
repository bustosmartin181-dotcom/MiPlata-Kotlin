package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class RutaPorTramoTest {
    private val v = Vacaciones(
        dias = 5, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1500.0, conTarjeta = false,
        destino = "Concón, Valparaíso, Chile", desde = "Perdriel, Mendoza", fechaIda = "2027-01-03", destLat = -32.93, destLon = -71.52,
        rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 380.0, kmPorLitro = 14.0, precioLitro = 2187.0, idaYVuelta = true,
            kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1486.0, tanque = 45.0))))

    @Test fun conPlanDeCargaSeparaIdaYVuelta() {
        val t = RutaPorTramo.tramos(v)
        t.forEach { println((if (it.vuelta) "VUELTA" else "IDA") + " " + it.subtotal); it.pasos.forEach { p -> println("  $p") } }
        assertEquals(2, t.size)
        val (ida, vuelta) = t
        assertFalse(ida.vuelta); assertTrue(vuelta.vuelta)
        assertEquals("⛽", ida.pasos[0].icono); assertTrue(ida.pasos[1].titulo.contains("Uspallata"))
        assertTrue(vuelta.pasos[vuelta.pasos.size - 2].titulo.contains("Uspallata"))
        /* la bencina de allá va en la vuelta, en pesos chilenos */
        assertTrue(vuelta.pasos.first().moneda == "CLP" || v.planCarga!!.alcanza)
        /* ida + vuelta = lo mismo que el total de la ruta (redondeo de a un peso por peaje) */
        assertEquals(v.costoAuto, ida.subtotal + vuelta.subtotal, 3.0)
        /* los litros de Argentina suman el plan */
        assertEquals(v.litrosAca, t.flatMap { it.pasos }.filter { it.icono == "⛽" && it.moneda == "ARS" && !it.lleno }.sumOf { it.litros }, 0.01)
        /* el primer paso es salir con el tanque lleno (los litros del tanque, sin plata) y la vuelta termina reponiendo lo usado */
        assertTrue(ida.pasos[0].lleno); assertEquals(45.0, ida.pasos[0].litros, 0.0); assertEquals(0.0, ida.pasos[0].pesos, 0.0)
        assertTrue(vuelta.pasos.last().titulo.startsWith("Al llegar"))
    }

    @Test fun soloIda() {
        val s = v.copy(rubros = v.rubros.map { r -> r.viaje?.let { r.copy(viaje = it.copy(idaYVuelta = false)) } ?: r })
        val t = RutaPorTramo.tramos(s)
        assertEquals(1, t.size)
        assertEquals(s.costoAuto, t[0].subtotal, 3.0)
    }

    @Test fun sinTanqueRepartePorMitades() {
        val s = v.copy(rubros = v.rubros.map { r -> r.viaje?.let { r.copy(viaje = it.copy(tanque = 0.0)) } ?: r })
        val t = RutaPorTramo.tramos(s)
        assertEquals(2, t.size)
        assertEquals(s.costoAuto, t.sumOf { it.subtotal }, 3.0)
    }
}
