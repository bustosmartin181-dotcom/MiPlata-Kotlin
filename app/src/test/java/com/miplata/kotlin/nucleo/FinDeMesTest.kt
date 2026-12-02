package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/** 🗓️ Fin de mes: repartir gastos grandes en los días que quedan hasta el cobro. */
class FinDeMesTest {
    private fun S(fondo: Boolean, gasto: String = "", extra: String = "", start: String = "2026-11-05", end: String = "2026-12-04") =
        Estado.desdeJson(Json.parseToJsonElement("""
        {"sueldo":310000,"previo":0,"start":"$start","end":"$end","items":[],"modoFondo":$fondo,"fondoDesde":"$start",
         "reparteGastosDesde29":true$extra,"spent":[$gasto]}""").jsonObject)
    private val compra = """{"id":10,"date":"2026-11-29","amt":6000,"note":"compra","rep":true}"""

    /** Con o sin fondo, el 29 se descuenta 1.200 (6.000 / 5 días: 29, 30, 1, 2 y 3). */
    @Test fun repartoConYSinFondo() {
        for (fondo in listOf(false, true)) {
            val c0 = Nucleo.calcular(S(fondo), "2026-11-29")
            val c1 = Nucleo.calcular(S(fondo, compra), "2026-11-29")
            assertEquals("hoy (fondo=$fondo)", 1200.0, c0.quedaHoy - c1.quedaHoy, 0.01)
            assertEquals("gastaste (fondo=$fondo)", 1200.0, c1.gastoHoy, 0.01)
            /* mañana también se descuenta su parte (sin fondo, además, lo de hoy pasa a mañana) */
            assertEquals("mañana (fondo=$fondo)", if (fondo) 1200.0 else 2400.0, c0.manana!! - c1.manana!!, 0.01)
        }
    }

    @Test fun manianaEsElNumeroReal() {
        for (fondo in listOf(false, true)) {
            val ayer = Nucleo.calcular(S(fondo, compra), "2026-11-29")
            val hoy = Nucleo.calcular(S(fondo, compra), "2026-11-30")
            val esperado = ayer.manana!!
            assertEquals("lo que dijo ayer que ibas a tener = lo que tenés hoy (fondo=$fondo)", esperado, hoy.quedaHoy, 0.01)
        }
    }

    @Test fun desdeQueDia() {
        assertEquals("2026-11-29", Nucleo.finMesDesde(S(false)))                                        // día 29 (como antes)
        assertEquals("2026-11-29", Nucleo.finMesDesde(S(false, extra = ""","finMesModo":"dias","finMesN":5""")))  // 29, 30, 1, 2, 3
        assertEquals("2026-12-01", Nucleo.finMesDesde(S(false, extra = ""","finMesModo":"dias","finMesN":3""")))
        assertEquals("2026-12-02", Nucleo.finMesDesde(S(false, extra = ""","finMesDia":2""")))
        // febrero no tiene 29: arranca el 28
        assertEquals("2027-02-28", Nucleo.finMesDesde(S(false, start = "2027-02-04", end = "2027-03-04")))
        assertNull(Nucleo.finMesDesde(S(false, extra = ""","reparteGastosDesde29":false""").let { it.copy(reparteGastosDesde29 = false) }))
    }

    /** Con la ventanita: los gastos nuevos solo se reparten si dijiste que sí; los viejos (antes de la ventanita) siguen como estaban. */
    @Test fun soloLosElegidos() {
        val nuevoSinElegir = """{"id":20,"date":"2026-11-29","amt":6000,"note":"compra"}"""
        val corte = ""","finMesCorte":15"""
        val s1 = S(false, nuevoSinElegir, corte)
        assertFalse(Nucleo.seReparte(s1, s1.spent[0], "2026-11-29"))
        val viejo = """{"id":12,"date":"2026-11-29","amt":6000,"note":"compra"}"""
        val s2 = S(false, viejo, corte)
        assertTrue(Nucleo.seReparte(s2, s2.spent[0], "2026-11-29"))
        val dijoNo = """{"id":12,"date":"2026-11-29","amt":6000,"note":"compra","rep":false}"""
        val s3 = S(false, dijoNo, corte)
        assertFalse(Nucleo.seReparte(s3, s3.spent[0], "2026-11-29"))
        // sin la ventanita (preguntar apagado) se reparten todos
        val s4 = S(false, nuevoSinElegir, corte + ""","finMesAviso":"nunca"""")
        assertTrue(Nucleo.seReparte(s4, s4.spent[0], "2026-11-29"))
        // antes del día elegido, no
        val antes = """{"id":21,"date":"2026-11-28","amt":6000,"note":"compra","rep":true}"""
        val s5 = S(false, antes)
        assertFalse(Nucleo.seReparte(s5, s5.spent[0], "2026-11-29"))
    }

    @Test fun partesEnDias() {
        val s = S(true, compra)
        val p = Nucleo.partesDelDia(s, "2026-12-01")
        assertEquals(1, p.size); assertEquals(1200.0, p[0].parte, 0.01)
        assertTrue(Nucleo.partesDelDia(s, "2026-11-28").isEmpty())
        val dias = Nucleo.diasDelPeriodo(s, "2026-11-30")
        assertEquals(1200.0, dias.first { it.iso == "2026-11-29" }.gasto, 0.01)
    }

    @Test fun opcionesDeLaVentanita() {
        assertEquals("grandes", S(false).finMesAviso)                                        // de fábrica
        assertEquals("nunca", S(false, extra = ""","finMesPreg":false""").finMesAviso)       // la opción vieja "apagado"
        assertEquals("todos", S(false, extra = ""","finMesAviso":"todos"""").finMesAviso)
        // con "En todos", un gasto nuevo sin elegir todavía no se reparte (se reparte si en la ventanita decís que sí)
        val s = S(false, """{"id":20,"date":"2026-11-30","amt":1500,"note":"pan"}""", ""","finMesAviso":"todos","finMesCorte":15""")
        assertFalse(Nucleo.seReparte(s, s.spent[0], "2026-11-29"))
    }

    /** "Para el próximo período": total de cuentas (anotadas a mano + gastos importantes con monto próximo). */
    @Test fun totalDelProximoPeriodo() {
        val e = Estado.desdeJson(Json.parseToJsonElement("""{"sueldo":1871828,"start":"2026-11-05","end":"2026-12-04","spent":[],
            "proximos":[{"n":"Musimundo","a":80000},{"n":"cubiertas moto","a":48668}],
            "items":[{"n":"Telecom personal","a":45000,"f":true,"prox":46054},{"n":"Luz","a":30000,"f":true}],
            "planes":[{"id":3,"n":"Radiador","total":205000,"meses":1,"activo":false,"prox":true}]}""").jsonObject)
        assertEquals(80000.0 + 48668 + 46054, PlanesSim.totalCuentasProximo(e), 0.01)
        assertEquals(205000.0, PlanesSim.paraProximo(e).sumOf { it.cuota }, 0.01)
    }
}
