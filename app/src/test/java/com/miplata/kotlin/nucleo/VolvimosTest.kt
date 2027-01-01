package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/* Montos inventados */
class VolvimosTest {
    private val hoy = "2027-01-09"
    private val o = Json.parseToJsonElement("""{"sueldo":1000000,"ingresos":[{"cat":"Sueldo","a":1000000}],"start":"2027-01-07","end":"2027-02-04","modoFondo":true,"fondoPrev":50000,"resPasado":50000,
        "items":[{"n":"Alquiler","a":300000,"p":true},{"n":"Nafta de la vuelta","a":80000,"p":false,"f":false},{"n":"Devolver","a":40000,"p":false,"f":false,"leDebo":["a"]}],"spent":[]}""").jsonObject
    private fun disp(x: JsonObject) = Nucleo.calcular(Estado.desdeJson(x), hoy)

    @Test fun cubrePrimeroAMarielaYLoDemasQueda() {
        val S = Estado.desdeJson(o)
        assertEquals(Volvimos.Reparto(150000.0, 40000.0), Volvimos.repartir(S, 150000.0)); assertEquals(110000.0, Volvimos.repartir(S, 150000.0).queda, 0.01)
        assertEquals(Volvimos.Reparto(30000.0, 30000.0), Volvimos.repartir(S, 30000.0))
    }
    @Test fun loQueVaAlMesSubeElDiaYLoDelDiqueNo() {
        val antes = disp(o); val mes = disp(Volvimos.cargar(o, 150000.0, 0.0, hoy, 7)); val dq = Volvimos.cargar(o, 150000.0, 30000.0, hoy, 7)
        val quedan = Fechas.dia("2027-02-04") - Fechas.dia(hoy)
        assertEquals(150000.0 / quedan, mes.extra(mes.hoyIdx) - antes.extra(antes.hoyIdx), 1.0)
        assertEquals(120000.0 / quedan, disp(dq).let { it.extra(it.hoyIdx) } - antes.extra(antes.hoyIdx), 1.0)
        assertEquals(80000.0, dq["fondoPrev"].num(), 0.01)
    }
    @Test fun alDiqueVaComoMuchoLoQueQueda() = assertEquals(160000.0, Volvimos.cargar(o, 150000.0, 999999.0, hoy, 7)["fondoPrev"].num(), 0.01)
    @Test fun deshacerDejaTodoComoEstabaYCargarDeNuevoNoSumaDosVeces() {
        val uno = Volvimos.cargar(o, 150000.0, 30000.0, hoy, 7)
        assertEquals(disp(o).quedaHoy, disp(Volvimos.deshacer(uno)).quedaHoy, 0.01); assertEquals(50000.0, Volvimos.deshacer(uno)["fondoPrev"].num(), 0.01)
        assertEquals(1, (Volvimos.cargar(uno, 90000.0, 0.0, hoy, 8)["ajustes"] as JsonArray).size); assertNull(Volvimos.cargado(Volvimos.deshacer(uno)))
    }
    @Test fun sinElMesEmpezadoNoSeCarga() { assertEquals(o, Volvimos.cargar(o, 1000.0, 0.0, "2027-02-04", 7)); assertFalse(Volvimos.sePuede(o, "2027-01-06")) }
    /** Cobró estando de viaje y no anotó nada en el mes nuevo: lo no anotado no aparece como ahorro. */
    @Test fun mesNuevoSinNingunaNotaNoInventaAhorro() {
        val S = Estado.desdeJson(o); val dia = "2027-01-12"
        assertTrue(Dique.sinDatos(S, dia)); assertFalse(Dique.sinDatos(S, hoy))
        assertEquals(50000.0, Dique.total(S, Nucleo.calcular(S, dia), dia), 0.01)
    }
}
