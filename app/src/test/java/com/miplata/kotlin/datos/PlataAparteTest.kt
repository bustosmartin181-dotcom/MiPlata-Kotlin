package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Nucleo
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

/** 💰 El caso del radiador: plan activo de $205.000, sin pagar, con la plata guardada aparte en una cuenta "Radiador". */
class PlataAparteTest {
    private fun nuevo(): Almacen {
        val hoy = Fechas.hoy()
        val copia = """{"sueldo":600000,"previo":0,"start":"${Fechas.iso(Fechas.dia(hoy) - 1)}","end":"${Fechas.iso(Fechas.dia(hoy) + 33)}",
          "items":[],"spent":[],"recal":null,"nombre":"Martín"}"""
        val a = Almacen(Files.createTempDirectory("mpa").toFile())
        assertNull(a.importar(copia))
        a.guardarCuentas(listOf(Almacen.CuentaEditable("Mercado Pago", 600000.0, true), Almacen.CuentaEditable("Efectivo", 0.0, true)))
        a.guardarPlan(null, "radiador", 205000.0, 1)
        a.activarPlan(a.estado!!.planes.first().id, true)
        return a
    }
    private val Almacen.id get() = estado!!.planes.first().id
    private fun Almacen.cuenta(n: String) = estado!!.cuentas.firstOrNull { it.n == n }
    private fun Almacen.dif() = Nucleo.conciliar(estado!!, Nucleo.calcular(estado!!, Fechas.hoy())).diferencia

    /** Antes la app veía los $205.000 del plan sin pagar como "plata de más" y ofrecía anotarlos como entrada. */
    @Test fun planSinPagarNoEsEntradaQueFalta() {
        val a = nuevo()
        assertEquals(0.0, a.dif(), 0.01)
    }

    @Test fun apartarEnCuentaNuevaYDescartarDevuelve() {
        val a = nuevo()
        a.apartarPlan(a.id, "Radiador", mover = true)
        assertEquals(395000.0, a.cuenta("Mercado Pago")!!.m, 0.01)
        assertEquals(205000.0, a.cuenta("Radiador")!!.m, 0.01)
        assertTrue(a.cuenta("Radiador")!!.excluida)            // no es plata del día a día
        assertEquals("Radiador", a.estado!!.planes.first().cta)
        assertEquals(0.0, a.dif(), 0.01)                        // todo cuadra
        // Descartar el plan: la plata vuelve a Mercado Pago y no aparece como "gasto que me olvidé"
        a.activarPlan(a.id, false); a.moverPlataPlan(a.id, aMercadoPago = true)
        assertEquals(600000.0, a.cuenta("Mercado Pago")!!.m, 0.01)
        assertEquals(0.0, a.cuenta("Radiador")!!.m, 0.01)
        assertEquals(0.0, a.dif(), 0.01)
        // Volver a tildarlo: se aparta de nuevo
        a.activarPlan(a.id, true); a.moverPlataPlan(a.id, aMercadoPago = false)
        assertEquals(395000.0, a.cuenta("Mercado Pago")!!.m, 0.01)
        assertEquals(205000.0, a.cuenta("Radiador")!!.m, 0.01)
        assertEquals(0.0, a.dif(), 0.01)
    }

    /** Si la plata ya está en la cuenta (la pasaste a mano), elegirla sin mover no toca nada. */
    @Test fun cuentaQueYaTieneLaPlata() {
        val a = nuevo()
        a.guardarCuentas(listOf(Almacen.CuentaEditable("Mercado Pago", 395000.0, true), Almacen.CuentaEditable("Efectivo", 0.0, true),
            Almacen.CuentaEditable("Radiador", 205000.0, false)))
        assertEquals(-205000.0, a.dif(), 0.01)                  // sin decirle dónde está, la app la busca en Mercado Pago
        a.apartarPlan(a.id, "Radiador", mover = false)
        assertEquals(395000.0, a.cuenta("Mercado Pago")!!.m, 0.01)
        assertEquals(0.0, a.dif(), 0.01)
    }

    @Test fun pagarSaleDeLaCuentaDelPlanYPendienteVuelve() {
        val a = nuevo()
        a.apartarPlan(a.id, "Radiador", mover = true)
        val hoy0 = Nucleo.calcular(a.estado!!, Fechas.hoy()).quedaHoy
        a.marcarPlanPagado(a.id, true, MEDIO_MP, 205000.0)
        assertEquals(0.0, a.cuenta("Radiador")!!.m, 0.01)
        assertEquals(395000.0, a.cuenta("Mercado Pago")!!.m, 0.01)   // Mercado Pago no se toca
        assertEquals(0.0, a.dif(), 0.01)
        assertEquals(hoy0, Nucleo.calcular(a.estado!!, Fechas.hoy()).quedaHoy, 0.01)
        a.marcarPlanPagado(a.id, false)
        assertEquals(205000.0, a.cuenta("Radiador")!!.m, 0.01)
        assertEquals(0.0, a.dif(), 0.01)
    }

    /** Pagado en efectivo: sale del Efectivo como siempre, aunque el plan tenga cuenta. */
    @Test fun pagarEnEfectivoNoUsaLaCuenta() {
        val a = nuevo()
        a.apartarPlan(a.id, "Radiador", mover = true)
        a.marcarPlanPagado(a.id, true, MEDIO_EFECTIVO, 1000.0)
        assertEquals(205000.0, a.cuenta("Radiador")!!.m, 0.01)
        assertEquals(-1000.0, a.cuenta("Efectivo")!!.m, 0.01)
    }

    /** Volver a "En Mercado Pago": la plata vuelve. */
    @Test fun sacarLaCuentaDelPlan() {
        val a = nuevo()
        a.apartarPlan(a.id, "Radiador", mover = true)
        a.apartarPlan(a.id, null, mover = true)
        assertNull(a.estado!!.planes.first().cta)
        assertEquals(600000.0, a.cuenta("Mercado Pago")!!.m, 0.01)
        assertEquals(0.0, a.cuenta("Radiador")!!.m, 0.01)
        assertEquals(0.0, a.dif(), 0.01)
    }
}
