package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LeDeboTest {
    @get:Rule val carpeta = TemporaryFolder()
    private val hoy = Fechas.hoy()
    private fun mas(n: Int) = Fechas.iso(Fechas.dia(hoy) + n)
    private fun almacen() = Almacen(carpeta.root).apply {
        assertNull(importar("""{"sueldo":1000000,"start":"${mas(-10)}","end":"${mas(20)}","items":[{"n":"Luz","a":20000,"p":false}],"spent":[],
            "cuentas":[{"n":"Mercado Pago","m":500000},{"n":"Efectivo","m":100000}]}"""))
    }
    private fun d(id: String, m: Double, vence: String) = DeudaMia(id, "viña|x", "Primer tanque", m, hoy, vence)
    private fun Almacen.item() = estado!!.items.firstOrNull { it.n == LeDebo.NOMBRE }

    @Test fun venceEl30() {
        assertEquals("2027-01-30", LeDebo.venceDe("2027-01-03"))
        assertEquals("2027-02-28", LeDebo.venceDe("2027-01-31"))
        assertEquals("2027-02-28", LeDebo.venceDe("2027-02-10"))
        assertEquals("2027-04-30", LeDebo.venceDe("2027-04-30"))
    }

    @Test fun entraEnPagarAlCobrarYAlDevolverSeCierra() {
        val a = almacen()
        assertTrue(a.recibirDeudas("viña|x", listOf(d("1", 60000.0, mas(10)))))
        assertFalse("mandar lo mismo no cambia nada", a.recibirDeudas("viña|x", listOf(d("1", 60000.0, mas(10)))))
        assertEquals(60000.0, a.item()!!.a, 0.0); assertEquals(hoy, a.item()!!.d)
        /* se suma otro gasto: sigue siendo un solo renglón */
        a.recibirDeudas("viña|x", listOf(d("1", 60000.0, mas(10)), d("2", 5000.0, mas(10))))
        assertEquals(65000.0, a.item()!!.a, 0.0); assertEquals(2, a.estado!!.items.size)
        a.devolverDeudas(MEDIO_MP, 65000.0)
        assertTrue(LeDebo.pendientes(a.crudo).isEmpty()); assertTrue(a.item()!!.p)
        assertEquals(435000.0, a.estado!!.cuentas.first { it.n == "Mercado Pago" }.m, 0.0)
        /* aunque Mis vacaciones la mande de nuevo, no vuelve */
        a.recibirDeudas("viña|x", listOf(d("1", 60000.0, mas(10)), d("2", 5000.0, mas(10))))
        assertTrue(LeDebo.pendientes(a.crudo).isEmpty()); assertEquals(2, a.estado!!.items.size)
        /* me equivoqué: marcarlo pendiente la trae de vuelta, con la plata */
        a.marcarPagado(a.estado!!.items.indexOfFirst { it.n == LeDebo.NOMBRE }, false)
        assertEquals(2, LeDebo.pendientes(a.crudo).size)
        assertEquals(500000.0, a.estado!!.cuentas.first { it.n == "Mercado Pago" }.m, 0.0)
    }

    @Test fun siSeArrepientenDesaparece() {
        val a = almacen()
        a.recibirDeudas("viña|x", listOf(d("1", 60000.0, mas(10))))
        a.recibirDeudas("viña|x", emptyList())
        assertNull(a.item()); assertTrue(LeDebo.leer(a.crudo).isEmpty()); assertEquals(1, a.estado!!.items.size)
    }

    @Test fun quitarNoVuelveYCorregirNoSePisa() {
        val a = almacen()
        val l = listOf(d("1", 60000.0, mas(10)), d("2", 5000.0, mas(10)))
        a.recibirDeudas("viña|x", l)
        a.corregirDeuda("1", 70000.0, mas(12)); assertEquals(75000.0, a.item()!!.a, 0.0)
        a.recibirDeudas("viña|x", l); assertEquals(75000.0, a.item()!!.a, 0.0)
        a.quitarDeudas(listOf("2")); assertEquals(70000.0, a.item()!!.a, 0.0)
        /* borrar el gasto desde la lista también la quita */
        a.quitarItem(a.estado!!.items.indexOfFirst { it.n == LeDebo.NOMBRE })
        a.recibirDeudas("viña|x", l)
        assertNull(a.item()); assertTrue(LeDebo.pendientes(a.crudo).isEmpty())
    }

    @Test fun siVenceDespuesEntraEnElPeriodoQueViene() {
        val a = almacen()
        a.recibirDeudas("viña|x", listOf(d("1", 60000.0, mas(25))))
        assertNull(a.item()); assertEquals(1, LeDebo.pendientes(a.crudo).size)
        a.periodoNuevo(0.0, mas(20), mas(50))
        assertEquals(60000.0, a.item()!!.a, 0.0); assertNull(a.item()!!.d)
        /* termina el período sin devolverla: sigue apareciendo */
        a.periodoNuevo(0.0, mas(50), mas(80))
        assertEquals(1, a.estado!!.items.count { it.n == LeDebo.NOMBRE })
    }

    @Test fun avisaAntesYElDia() {
        val o = JsonObject(mapOf(LeDebo.CLAVE to LeDebo.aJson(listOf(d("1", 1.0, "2027-01-30")))))
        assertEquals("2027-01-27", LeDebo.proximoAviso(o, "2027-01-05", false))
        assertEquals("2027-01-30", LeDebo.proximoAviso(o, "2027-01-27", true))
        assertNull(LeDebo.proximoAviso(o, "2027-01-30", true))
        assertEquals(1, LeDebo.paraAvisar(o, "2027-01-30").size); assertEquals(0, LeDebo.paraAvisar(o, "2027-01-29").size)
    }
}
