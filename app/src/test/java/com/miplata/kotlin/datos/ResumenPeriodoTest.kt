package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Fechas
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class ResumenPeriodoTest {
    @Test fun alEmpezarElPeriodoNuevoQuedaElResumenDelAnterior() {
        val hoy = Fechas.hoy()
        val inicio = Fechas.iso(Fechas.dia(hoy) - 4)
        val fin = Fechas.iso(Fechas.dia(hoy) + 25)
        val a = Almacen(Files.createTempDirectory("res").toFile())
        assertNull(a.importar("""{"sueldo":300000,"previo":0,"start":"$inicio","end":"$fin","items":[],"spent":[],"recal":null}"""))
        assertNull(a.resumenAnterior())
        a.anotar(1000.0, "nafta", "Transporte", false, false)
        a.anotar(500.0, "pan", "Comida", false, false)
        a.anotar(2500.0, "super", "Súper", false, false)
        a.anotar(800.0, "le presté", null, false, true)          // "me lo devuelven": no cuenta como gasto
        a.periodoNuevo(0.0, Fechas.iso(Fechas.dia(hoy) + 1), Fechas.iso(Fechas.dia(hoy) + 30))
        val r = a.resumenAnterior()!!
        assertEquals(inicio, r.inicio); assertEquals(fin, r.fin)
        assertEquals(4000.0, r.gastado, 0.01)
        assertEquals(listOf("Súper", "Transporte", "Comida"), r.categorias.map { it.first })
        assertEquals(hoy to 4000.0, r.peorDia)
        assertEquals(5, r.dias); assertEquals(4, r.diasSinGastos)
        assertNull(r.gastadoAnterior); assertFalse(r.visto)
        a.marcarResumenVisto()
        assertTrue(a.resumenAnterior()!!.visto)
        a.anotar(2000.0, "nafta", "Transporte", false, false)
        a.periodoNuevo(0.0, Fechas.iso(Fechas.dia(hoy) + 31), Fechas.iso(Fechas.dia(hoy) + 60))
        val r2 = a.resumenAnterior()!!
        assertEquals(4000.0, r2.gastadoAnterior!!, 0.01)
        assertEquals(-50.0, r2.cambio!!, 0.01)
    }
}
