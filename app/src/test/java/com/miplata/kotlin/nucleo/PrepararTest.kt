package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/* Montos inventados. */
class PrepararTest {
    private val o = Json.parseToJsonElement("""{"sueldo":1000000,"previo":0,"start":"2026-12-04","end":"2027-01-07","cobroOn":true,"cobroDia":4,
      "ingresos":[{"cat":"Sueldo","a":900000},{"cat":"Extra","a":100000}],
      "items":[{"n":"Internet","a":20000,"p":true,"v":true,"f":true},{"n":"Seguro","a":40000,"p":true},{"n":"Heladera","a":90000,"p":true,"f":false},
        {"n":"Remedio","a":8000,"p":true,"f":true,"q":{"actual":2,"total":4}},{"n":"Última","a":5000,"p":true,"f":true,"q":{"actual":3,"total":3}}],
      "spent":[{"id":1,"date":"2026-12-19","amt":1000}]}""").jsonObject
    private fun item(x: JsonObject, n: String) = x["items"]!!.jsonArray.map { it.jsonObject }.firstOrNull { it["n"].texto() == n }
    private fun cobrar(x: JsonObject) = Dique.alEmpezar(Periodo.iniciar(Dique.alCerrar(x, "2027-01-07"), "2027-01-07", 0.0, "2027-01-07", "2027-02-04").estado)
    private fun porDia(x: JsonObject, hoy: String) = Nucleo.calcular(Estado.desdeJson(x), hoy).disp

    @Test fun vienenPuestos() {
        val f = Preparar.filas(o)
        assertEquals(listOf("Internet", "Seguro", "Heladera", "Remedio"), f.map { it.nombre })
        assertEquals(listOf(20000.0, 40000.0, 90000.0, 8000.0), f.map { it.monto })
        assertEquals(listOf(true, true, false, true), f.map { it.va })
        assertEquals("cuota 3 de 4", f[3].detalle)
    }
    @Test fun prepararNoTocaElPeriodoQueCorre() {
        val antes = Nucleo.calcular(Estado.desdeJson(o), "2027-01-02")
        val p = Preparar.guardar(o, Preparar.filas(o).map { it.copy(monto = it.monto + 1000, va = !it.va) }, 950000.0)
        val desp = Nucleo.calcular(Estado.desdeJson(p), "2027-01-02")
        assertEquals(antes.saldo, desp.saldo, 0.01); assertEquals(antes.quedaHoy, desp.quedaHoy, 0.01)
        assertTrue(Preparar.listo(p)); assertEquals(950000.0, Preparar.sueldo(p), 0.0)
    }
    @Test fun loQueNoVaVuelveAlMesSiguiente() {
        val p = Preparar.guardar(o, Preparar.filas(o).map { if (it.nombre == "Seguro") it.copy(va = false) else if (it.nombre == "Internet") it.copy(monto = 22000.0) else it })
        val e = cobrar(p)
        assertEquals(0.0, item(e, "Seguro")!!["a"].num(), 0.0); assertEquals(22000.0, item(e, "Internet")!!["a"].num(), 0.0)
        assertNull(item(e, "Heladera")); assertFalse(Preparar.listo(e)); assertNull(e[Preparar.CLAVE])
        val f = Periodo.iniciar(e, "2027-02-04", 0.0, "2027-02-04", "2027-03-04").estado
        assertEquals(40000.0, item(f, "Seguro")!!["a"].num(), 0.0); assertFalse(item(f, "Seguro")!!["p"].verdadero())
    }
    @Test fun loDeUnaVezSePuedeRepetir() {
        val e = cobrar(Preparar.guardar(o, Preparar.filas(o).map { it.copy(va = true) }))
        assertEquals(90000.0, item(e, "Heladera")!!["a"].num(), 0.0)
    }
    @Test fun agregar() {
        val p = Preparar.guardar(o, Preparar.filas(o) + Preparar.Fila(Preparar.NUEVO, "Gimnasio", 30000.0, true, true) + Preparar.Fila(Preparar.NUEVO, "Regalo", 7000.0, true, false))
        assertEquals(Nucleo.calcular(Estado.desdeJson(o), "2027-01-02").saldo, Nucleo.calcular(Estado.desdeJson(p), "2027-01-02").saldo, 0.01)
        val e = cobrar(p)
        assertEquals(30000.0, item(e, "Gimnasio")!!["a"].num(), 0.0); assertEquals(7000.0, item(e, "Regalo")!!["a"].num(), 0.0)
    }
    @Test fun corregirDespuesDeCobrar() {
        val e = cobrar(Preparar.guardar(o, Preparar.filas(o)))
        val libre = porDia(e, "2027-01-10")
        val f = Preparar.filasDeAhora(e)
        val g = Preparar.corregir(e, f.map { if (it.nombre == "Internet") it.copy(monto = 25000.0, duda = true) else if (it.nombre == "Seguro") it.copy(va = false) else it } +
            Preparar.Fila(Preparar.NUEVO, "Taller", 10000.0, true, false), "2027-01-10")
        assertEquals(libre - 5000 + 40000 - 10000, porDia(g, "2027-01-10"), 0.01)
        assertEquals(listOf("Internet"), Preparar.dudas(Estado.desdeJson(g)).map { it.n })
        /* y se puede volver a poner */
        val h = Preparar.corregir(g, Preparar.filasDeAhora(g).map { if (it.nombre == "Seguro") it.copy(va = true) else it }, "2027-01-10")
        assertEquals(libre - 5000 - 10000, porDia(h, "2027-01-10"), 0.01); assertEquals(40000.0, item(h, "Seguro")!!["a"].num(), 0.0)
        assertEquals(g, Preparar.corregir(g, Preparar.filasDeAhora(g), "2027-01-11"))
    }
    @Test fun sueldoYProximo() {
        val p = Preparar.guardar(o, Preparar.filas(o), 1_000_000.0)
        assertEquals(1_100_000.0, Dique.proximo(p, "2027-01-02", 0.0).total, 0.01)
    }
    @Test fun diasSinAnotar() {
        assertEquals(13, Preparar.diasSinAnotar(Estado.desdeJson(o), "2027-01-01"))
        val arr = JsonObject(o + ("ajustes" to Json.parseToJsonElement("""[{"id":1,"date":"2026-12-30","desde":"2026-12-30","amt":1,"arr":true}]""")))
        assertEquals(2, Preparar.diasSinAnotar(Estado.desdeJson(arr), "2027-01-01"))
    }
    @Test fun sinAnotarNoInventaAhorro() {
        val x = Dique.configurar(o, "2027-01-01", "El auto", 0.0, 50000.0, true, 3000.0)
        val S = Estado.desdeJson(x); val c = Nucleo.calcular(S, "2027-01-07")
        assertTrue(c.fondo.total > 100000); assertEquals(3000.0, Dique.total(S, c, "2027-01-07"), 0.01); assertEquals(0.0, Dique.paraPasar(S, c, "2027-01-07"), 0.01)
        val n = Estado.desdeJson(cobrar(x)); assertEquals(53000.0, n.fondoPrev, 0.01)
        assertEquals(50000.0, Dique.paraPasar(n, Nucleo.calcular(n, "2027-01-07"), "2027-01-07"), 0.01)
    }
}
