package com.miplata.kotlin.nucleo

import com.miplata.kotlin.datos.Almacen
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

/* Los montos son inventados. */
class DiqueTest {
    private val hoy = "2027-01-02"
    private fun estado(mas: String = "", items: String = """{"n":"Alquiler","a":300000,"p":true},{"n":"Tarjeta Naranja","a":50000,"p":true},{"n":"Luz","a":40000,"p":true,"v":true}""") =
        Json.parseToJsonElement("""{"sueldo":1000000,"previo":0,"start":"2026-12-04","end":"2027-01-07","cobroOn":true,"cobroDia":4,
            "ingresos":[{"cat":"Sueldo","a":1000000}],"items":[$items],"spent":[] $mas}""").jsonObject
    private fun conDique(o: JsonObject = estado(), ah: Double = 80000.0, meta: Double = 0.0) = Dique.configurar(o, hoy, "El auto", meta, ah, sobras = true)
    private fun calc(o: JsonObject, d: String = hoy) = Nucleo.calcular(Estado.desdeJson(o), d)
    private fun hayEn(o: JsonObject, d: String = hoy) = Dique.total(Estado.desdeJson(o), calc(o, d))

    @Test fun `prenderlo no cambia lo que podes gastar hoy ni separa nada todavia`() {
        val antes = estado(); val o = conDique(antes)
        assertEquals(calc(antes).quedaHoy, calc(o).quedaHoy, 0.01)
        assertEquals(0.0, hayEn(o), 0.01)
        assertEquals(0.0, Dique.separado(Estado.desdeJson(o)), 0.01)
        assertTrue(Estado.desdeJson(o).modoFondo)
        assertEquals("El auto", Dique.desde(o).nombre)
    }

    @Test fun `al cobrar el ahorro sale primero y el resto se reparte`() {
        val o = conDique()
        val carpeta = Files.createTempDirectory("dique").toFile()
        val a = Almacen(carpeta); a.importar(o.toString())
        a.periodoNuevoConSueldo(1000000.0, 0.0, "2027-01-07", "2027-02-04")
        val n = a.crudo!!; val S = Estado.desdeJson(n); val c = Nucleo.calcular(S, "2027-01-07")
        assertEquals(80000.0, Dique.separado(S), 0.01)
        /* sueldo − dique − alquiler − naranja (la luz cambia cada mes: vuelve a 0) */
        assertEquals(1000000.0 - 80000 - 300000 - 50000, c.disp, 0.01)
        /* lo juntado antes (sobras del período cerrado) más lo nuevo */
        assertEquals(c.fondo.total, Dique.total(S, c), 0.01)
        assertEquals(S.fondoPrev, Dique.desde(n).cierres["2026-12"]!! + 80000, 0.01)
        /* la plata no se cuenta dos veces: lo que tenés en total es el sueldo más lo que ya estaba en el dique */
        assertEquals(1000000.0 - 350000 + Dique.desde(n).cierres["2026-12"]!!, Nucleo.deberiaTener(S, c), 0.01)
    }

    @Test fun `el periodo siguiente separa una sola vez`() {
        var o = conDique()
        fun cobrar(x: JsonObject, d: String, fin: String) = Dique.alEmpezar(Periodo.iniciar(Dique.alCerrar(x, d), d, 0.0, d, fin).estado)
        o = cobrar(o, "2027-01-07", "2027-02-04"); o = cobrar(o, "2027-02-04", "2027-03-04")
        assertEquals(1, Estado.desdeJson(o).items.count { Dique.esDelDique(it) })
        assertEquals(setOf("2026-12", "2027-01"), Dique.desde(o).cierres.keys)
    }

    @Test fun `la naranja en cuotas termina en junio y desde julio su cuota va al dique`() {
        val k = Dique.naranjaSinCuotas(Estado.desdeJson(estado()))!!
        var o = Dique.ponerEnCuotas(conDique(), k, "Tarjeta Naranja", 50000.0, 12, "2027-06", true)
        val q = Dique.cuotas(Estado.desdeJson(o)).single()
        assertEquals(6, q.actual); assertEquals("2027-06", q.ultimo); assertEquals("2027-07", q.libera); assertEquals(6, q.faltan)
        assertNull(Dique.naranjaSinCuotas(Estado.desdeJson(o)))
        var ini = "2027-01-07"
        repeat(7) { n ->   // enero a julio
            val fin = Cobro.siguienteCobro(ini, 4)
            o = Dique.alEmpezar(Periodo.iniciar(Dique.alCerrar(o, ini), ini, 0.0, ini, fin).estado)
            val S = Estado.desdeJson(o)
            if (n < 6) { assertEquals(7 + n, Dique.cuotas(S).single().actual); assertEquals(80000.0, Dique.separado(S), 0.01) }
            else { assertTrue(Dique.cuotas(S).isEmpty()); assertEquals(130000.0, Dique.separado(S), 0.01) }
            ini = fin
        }
    }

    @Test fun `una cuota que no va al dique queda libre para los dias`() {
        val o = Dique.ponerEnCuotas(conDique(), 1, "Tarjeta Naranja", 50000.0, 12, "2026-12", false)
        val n = Dique.alCerrar(o, "2027-01-07")
        assertEquals(0.0, Dique.desde(n).liberado, 0.01)
    }

    @Test fun `corregir el monto de la cuota vale desde el proximo cobro`() {
        val o = Dique.ponerEnCuotas(conDique(), 1, "Tarjeta Naranja", 70000.0, 12, "2027-06", true)
        assertEquals(calc(conDique()).quedaHoy, calc(o).quedaHoy, 0.01)
        assertEquals(70000.0, Dique.proximo(o, hoy).cuotas.single().second, 0.01)
    }

    @Test fun `cuotas nuevas no tocan este periodo`() {
        val o = Dique.ponerEnCuotas(conDique(), null, "Heladera", 20000.0, 6, "2027-05", false)
        assertEquals(calc(conDique()).disp, calc(o).disp, 0.01)
        assertEquals(listOf("Heladera" to 20000.0), Dique.proximo(o, hoy).cuotas)
    }

    @Test fun `que cuota toca segun el ultimo mes`() {
        assertEquals(7, Dique.cuotaDe("2027-01", 12, "2027-06"))
        assertEquals(12, Dique.cuotaDe("2027-06", 12, "2027-06"))
        assertNull(Dique.cuotaDe("2027-07", 12, "2027-06"))
        assertNull(Dique.cuotaDe("2027-01", 3, "2027-12"))
    }

    @Test fun `el proximo cobro cierra al peso y no toca los datos`() {
        val o = JsonObject(conDique() + ("proximos" to Json.parseToJsonElement("""[{"n":"Viaje","a":60000}]""")))
        val copia = o.toString()
        val r = Dique.proximo(o, hoy)
        assertEquals(copia, o.toString())
        assertEquals("2027-01-07", r.inicio); assertEquals(1000000.0, r.total, 0.01)
        assertEquals(80000.0, r.dique, 0.01); assertEquals(listOf("Viaje" to 60000.0), r.unaVez)
        assertTrue("la luz se estima con lo último", r.fijos.contains("Luz" to 40000.0))
        assertEquals(1000000.0 - 80000 - 60000 - 390000, r.libre, 0.01)
        assertEquals(r.libre - 20000, Dique.proximo(o, hoy, 100000.0).libre, 0.01)
    }

    @Test fun `lo que hay que devolver entra como algo de una vez`() {
        val o = JsonObject(conDique() + ("leDebo" to Json.parseToJsonElement("""[{"id":"a","vj":"v","n":"Nafta","m":30000,"f":"2027-01-04","ve":"2027-01-30"}]""")))
        assertEquals(30000.0, Dique.proximo(o, hoy).unaVez.single().second, 0.01)
    }

    @Test fun `este mes tambien cierra`() {
        val r = Dique.esteMes(conDique(), hoy)
        assertEquals(1000000.0, r.total, 0.01); assertEquals(0.0, r.dique, 0.01)
    }

    @Test fun `cambiar cuanto separo con el periodo ya separado mueve solo la diferencia`() {
        val o = Dique.alEmpezar(Periodo.iniciar(Dique.alCerrar(conDique(), "2027-01-07"), "2027-01-07", 0.0, "2027-01-07", "2027-02-04").estado)
        val dia = "2027-01-10"
        for (nuevo in listOf(120000.0, 50000.0, 0.0)) {
            val m = Dique.fijarPorMes(o, dia, nuevo)
            assertEquals(nuevo, Dique.separado(Estado.desdeJson(m)), 0.01)
            assertEquals(Estado.desdeJson(o).fondoPrev + nuevo - 80000, Estado.desdeJson(m).fondoPrev, 0.01)
            assertEquals(calc(o, dia).disp - (nuevo - 80000), calc(m, dia).disp, 0.01)
        }
    }

    @Test fun `separar ahora descuenta desde hoy y una sola vez`() {
        val o = conDique(); val m = Dique.separarAhora(o, hoy)
        assertEquals(calc(o).disp - 80000, calc(m).disp, 0.01)
        assertEquals(hayEn(o) + 80000, hayEn(m), 0.01)
        assertSame(m, Dique.separarAhora(m, hoy))
        /* los días que ya pasaron quedan igual */
        assertEquals(calc(o).presupuestoDia(0), calc(m).presupuestoDia(0), 0.01)
    }

    @Test fun `el anio se llena mes a mes y salta cuando termina la cuota`() {
        val o = Dique.ponerEnCuotas(conDique(), 1, "Tarjeta Naranja", 50000.0, 12, "2027-06", true)
        val l = Dique.anio(o, hoy, 2027)
        assertEquals(12, l.size); assertEquals(80000.0, l[0].total, 0.01); assertEquals(480000.0, l[5].total, 0.01)
        assertEquals(610000.0, l[6].total, 0.01); assertEquals("Tarjeta Naranja", l[6].libera); assertNull(l[7].libera)
        assertEquals(80000.0 * 12 + 50000 * 6, l[11].total, 0.01)
        assertEquals(Dique.Tipo.AHORA, Dique.anio(o, hoy, 2026)[11].tipo)
    }

    @Test fun `llega cuenta con las cuotas y sin monto no promete nada`() {
        assertNull(Dique.llega(conDique(), hoy))
        val o = Dique.ponerEnCuotas(conDique(meta = 610000.0), 1, "Tarjeta Naranja", 50000.0, 12, "2027-06", true)
        assertEquals("2027-07", Dique.llega(o, hoy))
        assertNull(Dique.llega(conDique(ah = 0.0, meta = 500.0), hoy))
    }

    @Test fun `sacar atrasa`() { assertEquals(15, Dique.atrasa(Dique(porMes = 80000.0), 40000.0)); assertEquals(0, Dique.atrasa(Dique(), 100.0)) }

    @Test fun `las sobras van al dique o a los dias`() {
        val si = conDique()
        val no = Dique.configurar(si, hoy, "El auto", 0.0, 80000.0, sobras = false)
        assertEquals(Estado.REPARTE_TODO, Estado.desdeJson(no).sobraReparteDia)
        assertEquals(0, Estado.desdeJson(Dique.configurar(no, hoy, "El auto", 0.0, 80000.0, sobras = true)).sobraReparteDia)
        /* si ya repartía desde el 25, no se le cambia */
        val desde25 = Dique.configurar(estado(""","sobraReparteDia":25"""), hoy, "x", 0.0, 1.0, sobras = true)
        assertEquals(25, Estado.desdeJson(desde25).sobraReparteDia)
    }

    @Test fun `el fondo que ya tenia es el dique`() {
        val o = conDique(estado(""","modoFondo":true,"fondoPrev":12345,"cosaRara":{"z":1}"""))
        assertTrue(hayEn(o) >= 12345.0)
        assertEquals(1, o["cosaRara"]!!.jsonObject["z"]!!.jsonPrimitive.int)
    }

    @Test fun `rubros con tope`() {
        val S = Estado.desdeJson(JsonObject(estado() + ("spent" to Json.parseToJsonElement(
            """[{"id":1,"date":"2026-12-10","amt":700,"cat":"Comida"},{"id":2,"date":"2026-12-11","amt":500,"cat":"Comida"},{"id":3,"date":"2026-12-11","amt":100},{"id":4,"date":"2026-12-11","amt":-900,"cat":"Otro"}]"""))))
        val r = Dique.rubros(S, mapOf("Comida" to 1000.0, "Salidas" to 400.0))
        assertEquals(listOf("Comida", Dique.SIN_RUBRO, "Salidas"), r.map { it.nombre })
        assertTrue(r[0].pasado); assertEquals(400.0, r[2].queda, 0.01)
    }

    @Test fun `apagado no hace nada`() {
        val o = estado()
        assertSame(o, Dique.alCerrar(o, hoy)); assertSame(o, Dique.alEmpezar(o)); assertSame(o, Dique.separarAhora(o, hoy))
    }
}
