package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class PreciosDestinoTest {
    private val json = """{"v":1,"destino":"Viña del Mar","actualizado":"2026-12-21T11:00Z","publicaciones":7,
      "items":[{"clave":"menu_dia","nombre":"Menú del día","grupo":"afuera","precio":10500,"min":8900,"max":12000,"n":3,"antes":9000,
        "fuentes":[{"clp":10500,"tipo":"tiktok","url":"https://www.tiktok.com/@x/video/1","fecha":"2026-12-15","cita":"menú a 10.500"}]},
        {"clave":"helado","nombre":"Helado","grupo":"afuera","precio":3500,"n":2,"fuentes":[]},
        {"clave":"micro","nombre":"Micro","grupo":"transporte","precio":0,"fuentes":[]},
        {"rara":true}],
      "descartados":[{"clave":"plato_restaurante","clp":38000,"tipo":"tiktok","fecha":"2026-04-01","motivo":"viejo"}]}"""

    @Test fun leeLoQueSirveYSalteaLoRaro() {
        val l = PreciosDestino.leer(json)!!
        assertEquals(2, l.items.size)                 // el de precio 0 y el sin clave no entran
        assertEquals(10500.0, l.precio("menu_dia")!!, 0.1)
        assertEquals("2026-12-15", l.masVieja)
        assertEquals("menu_dia", l.masSubio?.clave)
        assertEquals(1, l.descartados.size)
        assertNull(PreciosDestino.leer("esto no es json"))
        assertNull(PreciosDestino.leer("""{"items":[]}"""))
    }

    @Test fun armaElDiaConLoRealYCompletaLoQueFalta() {
        val d = PreciosDestino.dia(PreciosDestino.leer(json)!!)
        val almuerzo = d.renglones.first { it.nombre.startsWith("Almuerzo") }
        assertEquals(21000.0, almuerzo.monto, 0.1)
        assertTrue(almuerzo.todoReal)
        assertEquals(7000.0, d.renglones.first { it.nombre.startsWith("Merienda") }.monto, 0.1)
        val micro = d.renglones.first { it.nombre == "Micro" }
        assertFalse(micro.todoReal)                    // no lo encontró: valor de referencia
        assertFalse(micro.comida)
        assertEquals(d.total - micro.monto, d.comida, 0.1)
    }

    @Test fun reconoceElDestino() {
        assertTrue(PreciosDestino.sirvePara("Viña del Mar, Valparaíso, Chile"))
        assertTrue(PreciosDestino.sirvePara("Vina del mar"))
        assertFalse(PreciosDestino.sirvePara("La Serena, Chile"))
        assertTrue(PreciosDestino.sirvePara("Vin\u0303a del Mar"))          // la ñ escrita como n + tilde suelta
        assertTrue(PreciosDestino.sirvePara("Valparai\u0301so"))
        assertTrue(PreciosDestino.sirvePara("Cualquier lugar", "CLP"))
        assertEquals(6L, PreciosDestino.diasDesde("2026-12-15", "2026-12-21"))
    }

    @Test fun ideasDeSalidasYUnEjemploQueNoSePasa() {
        val ideas = PreciosDestino.ideasSalidas(PreciosDestino.leer(json)!!)
        assertEquals(6, ideas.size)
        assertEquals(ideas.sortedBy { it.monto }, ideas)
        val micro = ideas.first { it.icono == "🚌" }
        assertEquals(3200.0, micro.monto, 0.1)          // 4 boletos de referencia (800)
        assertFalse(micro.todoReal)
        val (plan, sobra) = PreciosDestino.ejemploSalidas(ideas, 25_000.0)
        val gastado = plan.sumOf { (i, n) -> i.monto * n }
        assertEquals(25_000.0, gastado + sobra, 0.1)
        assertTrue(sobra >= 0)
        assertTrue(sobra < ideas.minOf { it.monto } || plan.all { it.second == 5 })
        assertTrue(PreciosDestino.ejemploSalidas(ideas, 100.0).first.isEmpty())
    }

    @Test fun sinPreciosUsaLaReferencia() {
        val d = PreciosDestino.dia(PreciosDestino.SIN_PRECIOS)
        assertTrue(d.renglones.none { it.todoReal })
        assertTrue(d.comida > 0)
    }
}
