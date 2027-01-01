package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

/* Montos inventados */
class ComprasTest {
    private val hoy = "2027-01-01"
    private val o = Json.parseToJsonElement("""{"sueldo":1000000,"ingresos":[{"cat":"Sueldo","a":1000000}],"start":"2026-12-04","end":"2027-01-07","spent":[],
        "items":[{"n":"Alquiler","a":300000,"p":true},{"n":"Farmacia","a":8000,"p":true,"f":true,"q":{"actual":2,"total":4}},{"n":"Seguro","a":40000,"p":true}]}""").jsonObject
    private fun compra(n: String, m: Double, c: Int, de: Int, v: String) = Compras.Compra(Compras.GOCUOTAS, n, "algo", m, c, de, v)
    private val conDos = Compras.poner(Compras.poner(o, 1, compra("Farmacia I", 8100.0, 3, 4, "2027-01-08"), hoy), null, compra("Motos", 20000.0, 2, 3, "2027-01-08"), hoy)
    private fun S(x: JsonObject) = Estado.desdeJson(x)
    private fun cobrar(x: JsonObject, i: String, f: String) = Dique.alEmpezar(Periodo.iniciar(Dique.alCerrar(x, i), i, 0.0, i, f).estado)

    @Test fun elGastoViejoPasaASerUnaCompraSinTocarEsteMes() {
        assertEquals(Nucleo.calcular(S(o), hoy).quedaHoy, Nucleo.calcular(S(conDos), hoy).quedaHoy, 0.01)
        val l = Compras.de(S(conDos)); assertEquals(listOf("Farmacia I", "Motos"), l.map { it.nombre }); assertEquals(listOf(3, 2), l.map { it.proxima })
        assertEquals(listOf(8100.0, 20000.0), l.map { it.monto }); assertEquals(56200.0, l.sumOf { it.falta }, 0.01)
    }
    @Test fun elProximoCobroLasJuntaYLaFechaAvanzaSola() {
        assertEquals(listOf("GOcuotas" to 28100.0), Dique.proximo(conDos, hoy).cuotas)
        val enero = cobrar(conDos, "2027-01-07", "2027-02-04"); assertEquals(listOf("2027-01-08", "2027-01-08"), Compras.de(S(enero)).map { it.vence })
        val feb = cobrar(enero, "2027-02-04", "2027-03-04"); assertEquals(listOf(4 to "2027-02-08", 3 to "2027-02-08"), Compras.de(S(feb)).map { it.proxima to it.vence })
        assertTrue(Compras.de(S(cobrar(feb, "2027-03-04", "2027-04-06"))).isEmpty())
    }
    @Test fun siVenceAntesDeCobrarSaleDeLaPlataDeAhora() {
        val x = Compras.poner(o, null, compra("Otra", 6000.0, 2, 4, "2027-01-05"), hoy); val i = S(x).items.last()
        assertFalse(i.p); assertEquals(6000.0, i.a, 0.01); assertEquals(1000.0, Nucleo.calcular(S(o), hoy).let { it.extra(it.hoyIdx) } - Nucleo.calcular(S(x), hoy).let { it.extra(it.hoyIdx) }, 1.0)
        /* le cambiaron la fecha para después de cobrar: vuelve la plata de ahora y pasa al próximo cobro */
        val y = Compras.poner(x, 3, Compras.de(S(x)).first { it.nombre == "Otra" }.copy(vence = "2027-01-08"), hoy)
        assertEquals(Nucleo.calcular(S(o), hoy).quedaHoy, Nucleo.calcular(S(y), hoy).quedaHoy, 0.01); assertEquals(2, Compras.de(S(y)).first { it.nombre == "Otra" }.proxima)
        assertEquals(6000.0, Dique.proximo(y, hoy).cuotas.first { it.first == "GOcuotas" }.second, 0.01)
    }
    /** Se corrió una sola cuota, con recargo: las demás siguen con su monto y su fecha. */
    @Test fun unaCuotaDistintaNoCambiaLasDemas() {
        val x = Compras.poner(o, null, compra("Farmacia II", 7000.0, 2, 4, "2027-01-08").copy(montoDemas = 6000.0, vence1 = "2026-12-05"), hoy)
        assertEquals(19000.0, Compras.de(S(x))[0].falta, 0.01); assertEquals("2027-03-05", Compras.de(S(x))[0].venceCuota(4))
        val enero = cobrar(x, "2027-01-07", "2027-02-04"); assertEquals(7000.0 to "2027-01-08", Compras.de(S(enero))[0].let { it.monto to it.vence })
        val feb = cobrar(enero, "2027-02-04", "2027-03-04"); assertEquals(6000.0 to "2027-02-05", Compras.de(S(feb))[0].let { it.monto to it.vence })
        assertEquals(6000.0, Dique.esteMes(feb, "2027-02-04").cuotas.filter { it.first == "GOcuotas" }.sumOf { it.second }, 0.01); assertFalse(Compras.de(S(feb))[0].distinta)
        /* ya paga la de enero: la que sigue es la 3, con lo suyo */
        val paga = JsonObject(enero + ("items" to JsonArray((enero["items"] as JsonArray).map { JsonObject(it.jsonObject + ("p" to JsonPrimitive(true))) })))
        assertEquals(Triple(3, 6000.0, "2027-02-05"), Compras.de(S(paga))[0].let { Triple(it.proxima, it.monto, it.vence) }); assertEquals(12000.0, Compras.de(S(paga))[0].falta, 0.01)
        /* preparar el mes sin tocar nada no cambia la cuenta */
        assertEquals(6000.0, Dique.proximo(Preparar.guardar(enero, Preparar.filas(enero)), "2027-01-10").cuotas.filter { it.first == "GOcuotas" }.sumOf { it.second }, 0.01)
    }
    @Test fun avisaDosDiasAntesYElDiaAunqueNoHayasEmpezadoElMes() {
        val l = Recordatorios.lista(conDos, LocalDateTime.parse("2027-01-05T08:00")).filter { it.clave.startsWith("cuota") }
        assertEquals(listOf("Pagar: GOcuotas: Farmacia I", "Pagar: GOcuotas: Motos"), l.map { it.titulo })
        assertEquals(listOf("2027-01-06T10:00", "2027-01-08T10:00"), l[1].momentos.map { it.toString() })
        val e = Recordatorios.lista(cobrar(conDos, "2027-01-07", "2027-02-04"), LocalDateTime.parse("2027-01-07T16:00")).filter { "Motos" in it.titulo }
        assertEquals(1, e.size); assertEquals("item:3", e[0].hecho)
    }
    @Test fun sacarlaNoDevuelveLoYaPagado() {
        assertEquals(Nucleo.calcular(S(o), hoy).quedaHoy, Nucleo.calcular(S(Compras.quitar(conDos, 1)), hoy).quedaHoy, 0.01)
        assertEquals(listOf("Motos"), Compras.de(S(Compras.quitar(conDos, 1))).map { it.nombre }); assertEquals(3, S(Compras.quitar(conDos, 3)).items.size)
        assertEquals(20000.0, Dique.proximo(Compras.quitar(conDos, 1), hoy).cuotas.sumOf { it.second }, 0.01)
    }

    private fun link(t: String) = CargaCosas.leer("miscosas://cargar?cosas=" + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(t.toByteArray()))!!
    private val carga = link("""{"id":"x1","dique":{"n":"El auto","m":50000},"compras":[{"n":"Farmacia I","q":"remedios","m":8100,"c":3,"de":4,"v":"2027-01-08","era":"farmacia"},{"n":"Motos","q":"cubierta","m":20000,"c":2,"de":3,"v":"2027-01-08"}],
        "noVan":["Seguro"],"unaVez":[{"n":"Nafta","m":30000}],"recordar":[{"n":"Ver montos","d":"2027-01-11","h":"10:00"}],"para":"2027-01-07"}""")
    @Test fun elLinkSumaLoQueFaltaYNoPisaLoPuesto() {
        val r = carga.aplicar(o, hoy); val p = Dique.proximo(r, hoy)
        assertEquals(50000.0, p.dique, 0.01); assertEquals(listOf("GOcuotas" to 28100.0), p.cuotas); assertEquals(listOf("Alquiler" to 300000.0), p.fijos); assertEquals(listOf("Nafta" to 30000.0), p.unaVez)
        assertTrue(Preparar.listo(r)); assertEquals(1, Recordatorios.config(r).propios.size); assertTrue(carga.yaEsta(r)); assertEquals(r, carga.aplicar(r, hoy))
        /* ya tenía su dique, sus montos y la compra: quedan */
        val suyo = Preparar.guardar(Dique.configurar(conDos, hoy, "La casa", 0.0, 70000.0, false), Preparar.filas(conDos).map { if (it.nombre == "Alquiler") it.copy(monto = 310000.0) else it } + Preparar.Fila(Preparar.NUEVO, "Nafta", 25000.0, true, false))
        val q = Dique.proximo(carga.aplicar(suyo, hoy), hoy)
        assertEquals(70000.0, q.dique, 0.01); assertEquals(310000.0, q.fijos.sumOf { it.second }, 0.01); assertEquals(listOf("Nafta" to 25000.0), q.unaVez); assertEquals(28100.0, q.cuotas.sumOf { it.second }, 0.01)
    }
    /** Sin plata hasta cobrar: todo en cero, sin negativos, hoy y todos los días que quedan, con o sin el dique prendido. */
    @Test fun enCeroHastaElCobro() {
        val movs = Json.parseToJsonElement("""[{"id":1,"date":"2026-12-10","amt":90000},{"id":2,"date":"2027-01-01","amt":3000},{"id":3,"date":"2026-12-19","amt":-2500}]""")
        val con = JsonObject(o + mapOf("spent" to movs, "rendOn" to JsonPrimitive(true), "rendDispOn" to JsonPrimitive(true), "rendDispDesde" to JsonPrimitive("2026-12-04"), "rendDesde" to JsonPrimitive("2026-12-04"), "rendEnMP" to JsonPrimitive(true), "rendTasa" to JsonPrimitive(19.0),
            "fondoPrev" to JsonPrimitive(5000), "recal" to Json.parseToJsonElement("""{"day":14,"base":8000}"""), "cuentas" to Json.parseToJsonElement("""[{"n":"Mercado Pago","m":90000},{"n":"Reserva","m":5}]"""),
            "aguinaldo" to Json.parseToJsonElement("""{"cobrado":500000,"partes":[{"n":"Ahorro","m":100000},{"n":"Vacaciones","m":400000}],"usos":[]}""")))
        listOf(con, Dique.configurar(con, hoy, "El auto", 0.0, 50000.0, true), Dique.configurar(JsonObject(con + ("modoFondo" to JsonPrimitive(true))), hoy, "El auto", 0.0, 50000.0, true), Dique.configurar(con, hoy, "El auto", 0.0, 50000.0, false)).forEach { x ->
            val r = EnCero.poner(x, hoy, true)
            listOf("2027-01-01", "2027-01-02", "2027-01-05", "2027-01-06").forEach { d ->
                val c = Nucleo.calcular(S(r), d); assertEquals(d, 0.0, c.quedaHoy, 0.02); assertTrue(EnCero.es(S(r), c)); assertEquals(0.0, Dique.total(S(r), c, d), 0.02)
                assertEquals(0.0, Nucleo.deberiaTener(S(r), c), 0.02); assertEquals(0.0, Nucleo.sobranteDelPeriodo(c), 1.0); assertEquals(0.0, Dique.paraPasar(S(r), c, d), 0.02) }
            assertEquals(0.0, S(r).cuentas.sumOf { it.m }, 0.0); assertFalse(S(r).rendOn || S(r).rendDispOn); assertEquals(3, S(r).spent.size)
            Aguinaldo.desde(r).let { assertEquals(500000.0, it.cobrado, 0.0); assertEquals(0.0, it.queda, 0.01) }
            /* le entra plata: deja de estar en cero */
            val mas = JsonObject(r + ("spent" to JsonArray((r["spent"] as JsonArray) + Json.parseToJsonElement("""{"id":9,"date":"2027-01-02","amt":-4000}"""))))
            Nucleo.calcular(S(mas), "2027-01-02").let { assertEquals(4000.0, it.quedaHoy, 0.02); assertFalse(EnCero.es(S(mas), it)) }
            /* cobra: el mes arranca con el sueldo entero, sin arrastrar nada */
            val feb = Periodo.iniciar(Dique.alCerrar(r, "2027-01-07"), "2027-01-07", 900000.0, "2027-01-07", "2027-02-04").estado.let { Dique.alEmpezar(it) }
            assertFalse(EnCero.es(S(feb), Nucleo.calcular(S(feb), "2027-01-07"))); assertEquals(if (Dique.desde(r).on) 50000.0 else 0.0, Dique.total(S(feb), Nucleo.calcular(S(feb), "2027-01-07"), "2027-01-07"), 0.02)
        }
    }
    @Test fun alDiaConElTallerSoloSacaLoQueTienenAFavor() {
        val x = JsonObject(o + ("spent" to Json.parseToJsonElement("""[{"id":1,"date":"2026-12-19","amt":-500,"dev":1,"tp":"a","taller":2,"favor":true},{"id":2,"date":"2026-12-19","amt":900,"dev":1,"tp":"b","taller":1},{"id":3,"date":"2026-12-19","amt":-200,"note":"Entrada"}]""")))
        val r = EnCero.poner(saldarFavores(x, hoy), hoy, true)
        assertTrue(S(r).favoresTaller().isEmpty()); assertEquals(3, S(r).spent.size); assertEquals(x["spent"]!!.jsonArray.drop(1), r["spent"]!!.jsonArray.drop(1))
        assertEquals(0.0, Nucleo.calcular(S(r), hoy).let { it.saldo }, 0.02)
    }
    @Test fun elRepetidoQuedaUnaVezConTodoLoSuyo() {
        val x = JsonObject(o + Json.parseToJsonElement("""{"spent":[{"id":1,"date":"2026-12-19","amt":900,"dev":1,"tp":"b2","taller":1}],"taller":{"muchachos":[{"id":"a","nombre":"Uno","apodo":""},{"id":"b","nombre":"Dos","apodo":"Pipa"},{"id":"b2","nombre":"Dos ","apodo":"pipa"},{"id":"c","nombre":"Dos","apodo":"Otro"}],
            "pedidos":{"2026-12-19":{"b":{"Torta":1},"b2":{"Torta":2,"Soda":1}},"2026-12-20":{"b2":{"Soda":1}}},"sinFijo":{"2026-12-19":["b2"]}}}""").jsonObject)
        val r = unirRepetidos(x); val t = r["taller"]!!.jsonObject
        assertEquals(listOf("a", "b", "c"), t["muchachos"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content })
        assertEquals(Json.parseToJsonElement("""{"2026-12-19":{"b":{"Torta":3,"Soda":1}},"2026-12-20":{"b":{"Soda":1}}}"""), t["pedidos"])
        assertFalse(r.toString().contains("b2")); assertEquals(900.0, S(r).spent[0].amt, 0.0); assertEquals(r, unirRepetidos(r))
    }
    @Test fun linkRotoNoCargaNada() { assertNull(CargaCosas.leer("miscosas://cargar?cosas=abcdefghij")); assertNull(CargaCosas.leer("https://airbnb.com/h/x")) }
    @Test fun loDeUnaVezSeCambiaYSeSaca() {
        val x = Preparar.guardar(o, Preparar.filas(o) + Preparar.Fila(Preparar.NUEVO, "Nafta", 30000.0, true, false))
        val f = Preparar.filas(x); assertEquals("Nafta", f.last().nombre)
        assertEquals(listOf("Nafta" to 20000.0), Dique.proximo(Preparar.guardar(x, f.dropLast(1) + f.last().copy(monto = 20000.0)), hoy).unaVez)
        assertTrue(Dique.proximo(Preparar.guardar(x, f.dropLast(1) + f.last().copy(va = false)), hoy).unaVez.isEmpty())
    }
}
