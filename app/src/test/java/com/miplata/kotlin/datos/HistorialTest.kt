package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Fechas
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class HistorialTest {
    @Test fun guardaUnaPorDiaYSoloLasUltimas7() {
        val base = Files.createTempDirectory("hist").toFile()
        val actual = File(base, "estado.json")
        actual.writeText("{\"v\":1}")
        Historial.anotar(base, actual, "2026-12-01")
        actual.writeText("{\"v\":2}")
        Historial.anotar(base, actual, "2026-12-01")              // mismo día: no se pisa
        assertEquals("{\"v\":1}", Historial.leer(base, "2026-12-01"))
        for (d in 2..10) Historial.anotar(base, actual, "2026-12-%02d".format(d))
        val dias = Historial.dias(base)
        assertEquals(7, dias.size)
        assertEquals("2026-12-10", dias.first()); assertEquals("2026-12-04", dias.last())
        assertNull(Historial.leer(base, "2026-12-01"))
    }

    @Test fun sinDatosNoGuardaNada() {
        val base = Files.createTempDirectory("hist2").toFile()
        Historial.anotar(base, File(base, "estado.json"), "2026-12-01")
        assertTrue(Historial.dias(base).isEmpty())
    }

    /** El primer cambio del día guarda cómo estaba antes, y se puede volver a eso. */
    @Test fun almacenGuardaElDiaYRestaura() {
        val hoy = Fechas.hoy()
        val copia = """{"sueldo":300000,"previo":0,"start":"${Fechas.iso(Fechas.dia(hoy) - 5)}","end":"${Fechas.iso(Fechas.dia(hoy) + 25)}",
          "items":[],"spent":[],"recal":null,"nombre":"Martín"}"""
        val dir = Files.createTempDirectory("hist3").toFile()
        val a = Almacen(dir)
        assertNull(a.importar(copia))                     // no había datos: no hay copia del día
        assertTrue(a.diasHistorial().isEmpty())
        a.anotar(1000.0, "nafta", null, false, false)     // primer cambio con datos: copia de antes del gasto
        a.anotar(2000.0, "súper", null, false, false)
        assertEquals(1, a.diasHistorial().size)
        assertEquals(2, a.estado!!.spent.size)
        assertNull(a.restaurarDia(a.diasHistorial().first()))
        assertEquals(0, a.estado!!.spent.size)
        assertEquals("No encontré la copia de ese día.", a.restaurarDia("2000-01-01"))
    }

    @Test fun enModoDemoNoSeGuarda() {
        val dir = Files.createTempDirectory("hist4").toFile()
        val a = Almacen(dir)
        assertNull(a.importar("""{"items":[],"spent":[],"sueldo":1}"""))
        File(dir, "historial").deleteRecursively()
        File(dir, "estado.real.json").writeText("{}")      // así marca el almacén que está en demo
        a.cambiarCampo("nombre", kotlinx.serialization.json.JsonPrimitive("x"))
        assertTrue(a.diasHistorial().isEmpty())
    }
}
