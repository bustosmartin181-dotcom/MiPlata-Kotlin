package com.miplata.kotlin.datos

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/* Las copias de cada noche van en su archivo, pero nadie pierde nada. */
class AlmacenLivianoTest {
    private val datos = """{"sueldo":1000,"start":"2026-12-04","end":"2027-01-07","items":[],"spent":[],"copias":[{"iso":"2026-12-05","json":"{}"}]}"""
    private fun nuevo(): File = Files.createTempDirectory("mp").toFile()

    @Test fun aparteEnElDisco_juntasParaTodosLosDemas() {
        val d = nuevo(); val a = Almacen(d); assertNull(a.importar(datos))
        assertFalse(File(d, "estado.json").readText().contains("copias"))
        assertEquals(1, a.crudo!!["copias"]!!.jsonArray.size)
        assertEquals(1, Almacen(d).crudo!!["copias"]!!.jsonArray.size)
        assertTrue(a.exportar().contains("2026-12-05"))
        val antes = File(d, "estado.copias.json").lastModified(); Thread.sleep(20)
        a.cambiarCampo("nombre", JsonPrimitive("X"))
        assertEquals(antes, File(d, "estado.copias.json").lastModified())
    }
    @Test fun elArchivoViejoConTodoAdentroSeLeeIgual() {
        val d = nuevo(); File(d, "estado.json").writeText(datos)
        val a = Almacen(d); assertEquals(1, a.crudo!!["copias"]!!.jsonArray.size)
        a.cambiarCampo("nombre", JsonPrimitive("X"))
        /* leído de cero, sin lo guardado en memoria */
        val otro = nuevo(); d.copyRecursively(otro, overwrite = true)
        val b = Almacen(otro); assertEquals(1, b.crudo!!["copias"]!!.jsonArray.size); assertEquals("X", b.crudo!!["nombre"]!!.jsonPrimitive.content)
    }
    @Test fun demoYVuelta() {
        val d = nuevo(); val a = Almacen(d); a.importar(datos)
        a.entrarDemo(Json.parseToJsonElement("""{"start":"2026-12-04","end":"2027-01-07","items":[],"spent":[],"demo":true}""").jsonObject)
        assertNull(a.crudo!!["copias"]); a.salirDemo()
        assertEquals(1, Almacen(d).crudo!!["copias"]!!.jsonArray.size)
    }
    @Test fun otroCambiaElArchivo_seVuelveALeer() {
        val d = nuevo(); val a = Almacen(d); a.importar(datos); val b = Almacen(d); Thread.sleep(20)
        b.cambiarCampo("nombre", JsonPrimitive("Otro")); assertTrue(a.recargarSiCambio()); assertEquals("Otro", a.crudo!!["nombre"]!!.jsonPrimitive.content)
    }
    @Test fun volverAUnDiaConservaLasDeCadaNoche() {
        val d = nuevo(); val a = Almacen(d); a.importar(datos); a.cambiarCampo("nombre", JsonPrimitive("X"))
        assertNull(a.restaurarDia(a.diasHistorial().first())); assertEquals(1, a.crudo!!["copias"]!!.jsonArray.size)
    }
}
