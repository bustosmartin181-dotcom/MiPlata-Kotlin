package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

/* Montos inventados. */
class RecordatoriosTest {
    private fun t(s: String) = LocalDateTime.parse(s)
    private fun o(items: String = "[]", mas: String = "") = Json.parseToJsonElement("""{"sueldo":1000000,"previo":0,"start":"2027-01-07","end":"2027-02-04","cobroOn":true,"cobroDia":4,"cobroHora":"15:30",
      "ingresos":[{"cat":"Sueldo","a":1000000}],"items":$items,"spent":[]$mas}""").jsonObject
    private fun l(x: JsonObject, ahora: String) = Recordatorios.lista(x, t(ahora))

    @Test fun laNaranjaInsisteHastaQueSePaga() {
        val x = o("""[{"n":"Naranja","a":200000,"p":false,"venceDia":10}]""")
        val a = l(x, "2027-01-07T18:00").first { it.clave.startsWith("item") }
        assertEquals(listOf("2027-01-08T10:00", "2027-01-10T10:00", "2027-01-11T10:00").map(::t), a.momentos.take(3))
        assertFalse(a.corto.contains("200")); assertTrue(a.conMontos.contains("$200.000"))
        assertEquals(t("2027-01-08T10:00"), Recordatorios.proximo(l(x, "2027-01-07T18:00"), t("2027-01-07T18:00")))
        val paga = o("""[{"n":"Naranja","a":200000,"p":true,"venceDia":10}]""")
        assertTrue(l(paga, "2027-01-07T18:00").none { it.clave.startsWith("item") })
    }
    @Test fun venceAntesDelDiaDeCobro_caeElMesSiguiente() {
        assertEquals("2027-02-03", Recordatorios.venceEl(Estado.desdeJson(o("""[{"n":"A","a":1,"venceDia":3}]""")).items[0], java.time.LocalDate.parse("2027-01-07")).toString())
        assertEquals("2027-01-31", Recordatorios.venceEl(Estado.desdeJson(o("""[{"n":"A","a":1,"venceDia":31}]""")).items[0], java.time.LocalDate.parse("2027-01-07")).toString())
    }
    @Test fun lasSinFechaVanJuntas() {
        val a = l(o("""[{"n":"Luz","a":10,"p":false},{"n":"Gas","a":20,"p":false},{"n":"Agua","a":30,"p":true}]"""), "2027-01-08T09:00").first { it.clave == "cuentas" }
        assertEquals("Te faltan pagar 2 cuentas", a.titulo); assertEquals("Luz, Gas.", a.corto); assertEquals(t("2027-01-10T10:00"), a.momentos.first())
    }
    @Test fun ahorroPrimero() {
        val antes = Dique.configurar(Json.parseToJsonElement("""{"sueldo":1000000,"previo":0,"start":"2026-12-04","end":"2027-01-07","cobroOn":true,"cobroDia":4,"cobroHora":"15:30","ingresos":[{"cat":"Sueldo","a":1000000}],"items":[],"spent":[{"id":1,"date":"2026-12-10","amt":5}]}""").jsonObject, "2027-01-01", "El auto", 0.0, 50000.0, false, 0.0)
        val x = Dique.alEmpezar(Periodo.iniciar(Dique.alCerrar(antes, "2027-01-07"), "2027-01-07", 0.0, "2027-01-07", "2027-02-04").estado)
        val a = l(x, "2027-01-07T15:40").first { it.clave == "ahorro" }
        assertEquals("Primero, el ahorro para el auto", a.titulo); assertEquals(t("2027-01-07T16:30"), a.momentos.first()); assertEquals("pase:50000.0", a.hecho)
        assertTrue(l(JsonObject(x + ("resPasado" to num(50000.0))), "2027-01-07T15:40").none { it.clave == "ahorro" })
    }
    @Test fun marielaHastaDevolver() {
        val x = o(mas = ""","leDebo":[{"id":"a","vj":"v","n":"Nafta","m":70000,"f":"2027-01-04","ve":"2027-01-30"}]""")
        val a = l(x, "2027-01-20T09:00").first { it.clave.startsWith("mariela") }
        assertEquals(listOf("2027-01-27T10:00", "2027-01-30T10:00", "2027-01-31T10:00").map(::t), a.momentos.take(3))
    }
    @Test fun aConfirmarDespuesDelViaje() {
        val a = l(o("""[{"n":"Internet","a":20,"p":true,"duda":true}]"""), "2027-01-08T09:00").first { it.clave == "dudas" }
        assertEquals(t("2027-01-10T10:00"), a.momentos.first())
    }
    @Test fun propiosYPosponer() {
        val c = Recordatorios.Config(propios = listOf(Recordatorios.Propio(5, "Turno del dentista", "2027-01-12", "18:00"), Recordatorios.Propio(6, "Alquiler", "2027-01-31", "09:00", 2)))
        val x = Recordatorios.poner(o(), c); assertEquals(c, Recordatorios.config(x))
        val l = l(x, "2027-01-12T18:00")
        assertEquals(listOf("propio:5"), Recordatorios.tocan(l, t("2027-01-12T17:00"), t("2027-01-12T18:00")).map { it.clave })
        val p = mapOf("propio:5" to t("2027-01-12T19:00"))
        assertTrue(Recordatorios.tocan(l, t("2027-01-12T17:00"), t("2027-01-12T18:00"), p).isEmpty())
        assertEquals(t("2027-01-12T19:00"), Recordatorios.proximo(l, t("2027-01-12T18:01"), p))
        assertEquals(1, Recordatorios.tocan(l, t("2027-01-12T18:01"), t("2027-01-12T19:00"), p).size)
        val h = Recordatorios.config(Recordatorios.hecho(Recordatorios.hecho(x, 5, "2027-01-12"), 6, "2027-02-01")).propios
        assertEquals(listOf("2027-02-28"), h.map { it.dia })
    }
    @Test fun alDiaSiguienteDelCobroInsiste() {
        assertEquals(t("2027-02-05T10:00"), l(o(), "2027-02-04T20:00").first { it.clave == "cobro" }.momentos.first())
        assertTrue(l(JsonObject(o() + ("demo" to JsonPrimitive(true))), "2027-02-04T20:00").isEmpty())
    }
}
