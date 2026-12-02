package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/** Cobro automático (4º día hábil a las 15:30) y aviso del aguinaldo. */
class CobroTest {
    private fun o(start: String, extra: String = "") = Json.parseToJsonElement(
        """{"sueldo":600000,"start":"$start","end":"2026-12-04","items":[],"spent":[],"cobroOn":true,"cobroDia":4,"cobroHora":"15:30"$extra}""").jsonObject

    @Test fun cuartoDiaHabil() {
        assertEquals("2026-12-04", Cobro.diaHabil(2026, 12, 4))   // 1, 2, 3 y 4: viernes
        assertEquals("2027-01-07", Cobro.diaHabil(2027, 1, 4))    // el 1 es feriado y el 2 y 3 fin de semana
        assertEquals("2026-11-05", Cobro.diaHabil(2026, 11, 4))   // noviembre 2026: 2, 3, 4 y 5
        assertEquals("2028-05-05", Cobro.diaHabil(2028, 5, 4))    // 2028 sin cargar a mano: el 1/5 se calcula solo
    }

    @Test fun feriadosCalculados() {
        assertEquals("2026-04-05", Fechas.pascua(2026).toString())
        assertEquals("2027-03-28", Fechas.pascua(2027).toString())
        assertEquals("2028-04-16", Fechas.pascua(2028).toString())
        assertEquals("Carnaval", Fechas.feriado("2028-02-28")?.nombre)
        assertEquals("Viernes Santo", Fechas.feriado("2028-04-14")?.nombre)
        assertEquals("Año Nuevo", Fechas.feriado("2029-01-01")?.nombre)
        assertNull(Fechas.feriado("2028-03-15"))
        assertEquals("Visita del Papa", Fechas.feriado("2026-11-09")?.nombre)   // los cargados a mano siguen mandando
    }

    @Test fun siguienteYFinDelPeriodo() {
        assertEquals("2026-12-04", Cobro.siguienteCobro("2026-11-30", 4))
        assertEquals("2027-01-07", Cobro.siguienteCobro("2026-12-04", 4))
        assertEquals("2027-01-07", Cobro.finDelPeriodo("2026-12-04", 4))
        assertEquals("2026-11-05", Cobro.ultimoCobro("2026-11-30", 4))
    }

    @Test fun ventanitaDelSueldo() {
        val e = o("2026-11-05")
        assertNull(Cobro.sueldoPendiente(e, "2026-12-03", "18:00", 0))         // todavía no es el día
        assertNull(Cobro.sueldoPendiente(e, "2026-12-04", "15:29", 0))         // todavía no es la hora
        assertEquals("2026-12-04", Cobro.sueldoPendiente(e, "2026-12-04", "15:30", 0))
        assertEquals("2026-12-04", Cobro.sueldoPendiente(e, "2026-12-05", "09:00", 0))   // si no abriste la app el viernes
        assertNull(Cobro.sueldoPendiente(o("2026-12-04"), "2026-12-04", "16:00", 0))     // ya empezaste el período
        assertNull(Cobro.sueldoPendiente(o("2026-11-05", ""","cobroNo":2000"""), "2026-12-04", "16:00", 1000))  // "Todavía no depositaron"
        assertEquals("2026-12-04", Cobro.sueldoPendiente(o("2026-11-05", ""","cobroNo":2000"""), "2026-12-04", "16:30", 3000))
        assertNull(Cobro.sueldoPendiente(o("2026-11-05", ""","cobroOn":false""").let { JsonObject(it + ("cobroOn" to JsonPrimitive(false))) }, "2026-12-04", "16:00", 0))
    }

    @Test fun ventanitaDelAguinaldo() {
        val e = o("2026-12-04")
        assertNull(Cobro.aguinaldoPendiente(e, "2026-12-17", "16:00"))
        assertNull(Cobro.aguinaldoPendiente(e, "2026-12-18", "15:00"))
        assertEquals("2026-12", Cobro.aguinaldoPendiente(e, "2026-12-18", "15:30"))
        assertNull(Cobro.aguinaldoPendiente(e, "2026-12-19", "16:00"))           // sábado
        assertEquals("2026-12", Cobro.aguinaldoPendiente(e, "2027-01-11", "16:00"))
        assertNull(Cobro.aguinaldoPendiente(o("2026-12-04", ""","aguiTemp":"2026-12""""), "2026-12-21", "16:00"))   // ya lo cargaste
        assertNull(Cobro.aguinaldoPendiente(o("2026-12-04", ""","aguiNo":"2026-12-21""""), "2026-12-21", "16:00"))  // hoy dijiste que no
        assertEquals("2026-12", Cobro.aguinaldoPendiente(o("2026-12-04", ""","aguiNo":"2026-12-21""""), "2026-12-22", "16:00"))
        assertEquals("2027-06", Cobro.aguinaldoPendiente(o("2027-06-04"), "2027-06-30", "16:00"))
        assertEquals("2026-12-18", Cobro.proximoAvisoAgui(e, "2026-11-30", "15:00"))
        assertEquals("2026-12-21", Cobro.proximoAvisoAgui(e, "2026-12-18", "16:00"))   // el viernes ya pasó la hora: el lunes
    }

    @Test fun nombreDelDia() {
        assertEquals("viernes 4/12", Cobro.conNombre("2026-12-04"))
        assertEquals("jueves 7/1", Cobro.conNombre("2027-01-07"))
    }

    /** Saldo previo automático: lo que sobró del período, nunca negativo. */
    @Test fun sobranteDelPeriodo() {
        fun est(gasto: Int) = Estado.desdeJson(Json.parseToJsonElement("""{"sueldo":300000,"previo":0,"start":"2026-11-05","end":"2026-12-04",
            "items":[],"spent":[{"id":1,"date":"2026-11-10","amt":$gasto,"note":"x"}]}""").jsonObject)
        assertEquals(20000.0, Nucleo.sobranteDelPeriodo(Nucleo.calcular(est(280000), "2026-12-03")), 0.5)
        assertEquals(0.0, Nucleo.sobranteDelPeriodo(Nucleo.calcular(est(320000), "2026-12-03")), 0.001)
    }

    /** Con el cobro automático, el fin del período manual es el próximo cobro de verdad. */
    @Test fun finConCobroAutomatico() = assertEquals("2027-01-07", Cobro.finDelPeriodo("2026-12-04", 4))
}
