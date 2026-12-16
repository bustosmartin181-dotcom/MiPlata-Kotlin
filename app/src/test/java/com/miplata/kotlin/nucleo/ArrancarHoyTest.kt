package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/** 🔄 Empezar de hoy: con la plata real de hoy, el saldo queda justo y cada día vale lo mismo hasta el cobro. */
class ArrancarHoyTest {
    /* Período del 5/12 al 5/1 (31 días). Sueldo 600.000, un fijo de 100.000 sin pagar y otro de 50.000 pagado.
       Anotó poquito: 20.000 el 6/12 y 3.000 hoy. Tiene de verdad 260.000 (MP) + 15.000 (efectivo). */
    private val json = Json.parseToJsonElement("""
        {"sueldo":600000,"previo":0,"start":"2026-12-05","end":"2027-01-05",
         "items":[{"n":"Alquiler","a":100000,"p":false},{"n":"Luz","a":50000,"p":true}],
         "spent":[{"id":1,"date":"2026-12-06","amt":20000,"note":"súper"},{"id":2,"date":"2026-12-16","amt":3000,"note":"pan"}],
         "cuentas":[{"n":"Mercado Pago","m":260000},{"n":"Efectivo","m":15000},{"n":"Ahorro dólares","m":999999,"x":true}],
         "planes":[{"id":5,"n":"Radiador","total":40000,"meses":1,"activo":true}]}""").jsonObject
    private val hoy = "2026-12-16"

    @Test fun cuentas() {
        val S = Estado.desdeJson(json)
        val v = ArrancarHoy.vista(S, Nucleo.calcular(S, hoy), hoy)
        assertEquals(275000.0, v.tengo, 0.01)                 // la cuenta destildada no cuenta
        assertEquals(100000.0, v.fijosSinPagar, 0.01)
        assertEquals(40000.0, v.planesSinPagar, 0.01)
        assertEquals(135000.0, v.libre, 0.01)                 // 275.000 − 100.000 − 40.000
        assertEquals(20, v.faltan)                            // del 16/12 al 4/1
        assertEquals((135000.0 + 3000) / 20, v.porDia, 0.01)  // lo de hoy ya está gastado
        assertTrue(v.alcanza && v.enPeriodo)
    }

    @Test fun aplicar() {
        val r = ArrancarHoy.aplicar(json, hoy, 99)
        val S = Estado.desdeJson(r)
        val c = Nucleo.calcular(S, hoy)
        assertEquals("el saldo del período es lo libre", 135000.0, c.saldo, 0.5)
        assertEquals("hoy: lo del día menos lo que ya gastaste", 138000.0 / 20 - 3000, c.quedaHoy, 0.5)
        assertEquals("mañana vale lo mismo", 138000.0 / 20, c.baseManana!!, 0.5)
        assertEquals("Mis cuentas coincide (salvo el fijo sin pagar, como siempre)", 100000.0, Nucleo.conciliar(S, c).diferencia, 0.5)
        assertEquals(2, S.spent.size)                         // el historial no se toca
        assertEquals(ArrancarHoy.NOTA, S.ajustes.single().note)
        /* gastar justo lo que toca todos los días deja el saldo en cero el día antes del cobro */
        val porDia = 138000.0 / 20
        val gastos = (0 until 20).map { d -> JsonObject(mapOf("id" to JsonPrimitive(1000 + d), "date" to JsonPrimitive(Fechas.iso(Fechas.dia(hoy) + d)),
            "amt" to JsonPrimitive(if (d == 0) porDia - 3000 else porDia), "note" to JsonPrimitive("día"))) }
        val todo = JsonObject(r + ("spent" to JsonArray((r["spent"] as JsonArray) + gastos)))
        assertEquals(0.0, Nucleo.calcular(Estado.desdeJson(todo), "2027-01-04").saldo, 1.0)
    }

    @Test fun conFondo() {
        val conFondo = JsonObject(json + mapOf("modoFondo" to JsonPrimitive(true), "fondoDesde" to JsonPrimitive("2026-12-05")))
        val r = ArrancarHoy.aplicar(conFondo, hoy, 99)
        val S = Estado.desdeJson(r); val c = Nucleo.calcular(S, hoy)
        val v = ArrancarHoy.vista(Estado.desdeJson(conFondo), Nucleo.calcular(Estado.desdeJson(conFondo), hoy), hoy)
        assertEquals("lo disponible es lo libre", v.libre, c.fondo.disponible, 0.5)
        assertEquals(c.recal!!.base, (v.libre + 3000) / 20, 0.5)
    }

    @Test fun conFondoYReserva() {
        /* el fondo de la app está inflado (no anotaba), pero en la Reserva hay 30.000 de verdad */
        val cuentas = Json.parseToJsonElement("""[{"n":"Mercado Pago","m":260000},{"n":"Efectivo","m":15000},{"n":"Reserva","m":30000}]""")
        val o = JsonObject(json + mapOf("modoFondo" to JsonPrimitive(true), "fondoDesde" to JsonPrimitive("2026-12-05"), "cuentas" to cuentas))
        val S0 = Estado.desdeJson(o)
        val v = ArrancarHoy.vista(S0, Nucleo.calcular(S0, hoy), hoy)
        assertEquals(135000.0, v.libre, 0.5)                  // la reserva no se gasta
        val S = Estado.desdeJson(ArrancarHoy.aplicar(o, hoy, 99)); val c = Nucleo.calcular(S, hoy)
        assertEquals("el fondo queda igual que la reserva", 30000.0, c.fondo.total, 0.5)
        assertEquals(135000.0, c.fondo.disponible, 0.5)
        assertEquals("no queda nada por pasar a la reserva", 0.0, Nucleo.faltaPasar(S, c), 0.5)
    }

    @Test fun fueraDelPeriodoNoHaceNada() {
        assertSame(json, ArrancarHoy.aplicar(json, "2027-01-06", 99))
    }
}
