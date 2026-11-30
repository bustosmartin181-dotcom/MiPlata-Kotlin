package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Nucleo
import com.miplata.kotlin.nucleo.PlanesSim
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

/** Mis planes: grupos (activos / en espera / ya pagados) y el simulador de "si hacés lo marcado". */
class PlanesSimTest {
    private fun nuevo(): Almacen {
        val hoy = Fechas.hoy()
        val copia = """{"sueldo":300000,"previo":0,"start":"${Fechas.iso(Fechas.dia(hoy) - 5)}","end":"${Fechas.iso(Fechas.dia(hoy) + 25)}",
          "items":[],"spent":[],"recal":null,"nombre":"Martín"}"""
        val a = Almacen(Files.createTempDirectory("mps").toFile())
        assertNull(a.importar(copia))
        return a
    }

    @Test fun elSimuladorDaLoMismoQueActivarDeVerdad() {
        val a = nuevo()
        val hoy = Fechas.hoy()
        a.guardarPlan(null, "Zapatillas", 45000.0, 1)
        Thread.sleep(3)   // cada plan nuevo toma la hora en milisegundos como id
        a.guardarPlan(null, "Regalo", 35000.0, 1)
        val S = a.estado!!
        assertEquals(2, PlanesSim.enEspera(S).size)
        val base0 = Nucleo.calcular(S, hoy).baseHoy
        val ids = S.planes.map { it.id }.toSet()
        val simulado = PlanesSim.baseHoySimulada(S, hoy, ids)
        assertTrue(simulado < base0)
        assertEquals(simulado, PlanesSim.baseHoyConTodoEnEspera(S, hoy)!!, 1e-6)
        // simular no guarda nada
        assertTrue(a.estado!!.planes.none { it.activo })
        ids.forEach { a.activarPlan(it, true) }
        assertEquals(simulado, Nucleo.calcular(a.estado!!, hoy).baseHoy, 1e-6)
        assertEquals(2, PlanesSim.enCurso(a.estado!!).size)
        assertNull(PlanesSim.baseHoyConTodoEnEspera(a.estado!!, hoy))
    }

    @Test fun losPagadosBajanAlGrupoDePagados() {
        val a = nuevo()
        a.guardarPlan(null, "Radiador", 100000.0, 2)
        val id = a.estado!!.planes.first().id
        a.activarPlan(id, true)
        a.marcarPlanPagado(id, true)
        val S = a.estado!!
        assertTrue(PlanesSim.enCurso(S).isEmpty())
        assertEquals(1, PlanesSim.pagados(S).size)
        assertTrue(PlanesSim.enEspera(S).isEmpty())
    }

    @Test fun sinMontoNoSeSimula() {
        val a = nuevo()
        a.guardarPlan(null, "Algo", 0.0, 1)
        assertNull(PlanesSim.baseHoyConTodoEnEspera(a.estado!!, Fechas.hoy()))
    }

    /** "Para el mes que viene": no toca este período y al cobrar se activa solo, desde el primer día. */
    @Test fun paraElMesQueVieneSeActivaAlCobrar() {
        val a = nuevo()
        val hoy = Fechas.hoy()
        a.guardarPlan(null, "Radiador", 205000.0, 1)
        val id = a.estado!!.planes.first().id
        val base0 = Nucleo.calcular(a.estado!!, hoy).baseHoy
        a.planParaProximo(id, true)
        val S = a.estado!!
        assertEquals(base0, Nucleo.calcular(S, hoy).baseHoy, 1e-6)       // no toca este mes
        assertEquals(1, PlanesSim.paraProximo(S).size)
        assertTrue(PlanesSim.enEspera(S).isEmpty())
        assertNull(PlanesSim.baseHoyConTodoEnEspera(S, hoy))               // ya no es "sin tildar"
        a.planParaProximo(id, false)
        assertEquals(1, PlanesSim.enEspera(a.estado!!).size)
        a.planParaProximo(id, true)
        a.activarPlan(id, true)                                            // "Descontarlo ahora" saca la reserva
        assertFalse(a.estado!!.planes.first().prox)
        assertEquals(1, PlanesSim.enCurso(a.estado!!).size)
    }
}
