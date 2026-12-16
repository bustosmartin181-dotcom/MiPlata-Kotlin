package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Aguinaldo
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Nucleo
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

/** 💸 Cobra $870.000 de aguinaldo y pasa $60.000 al dinero del mes, después de "Empezar de hoy". */
class PasarAguinaldoTest {
    private val hoy = Fechas.hoy()
    private fun nuevo(conCuenta: Boolean): Almacen {
        val copia = """{"sueldo":600000,"previo":0,"start":"${Fechas.iso(Fechas.dia(hoy) - 10)}","end":"${Fechas.iso(Fechas.dia(hoy) + 20)}",
          "items":[],"spent":[{"id":1,"date":"${Fechas.iso(Fechas.dia(hoy) - 5)}","amt":500000,"note":"arreglos"}],"recal":null,"nombre":"Martín"}"""
        val a = Almacen(Files.createTempDirectory("agu").toFile())
        assertNull(a.importar(copia))
        val cuentas = listOf(Almacen.CuentaEditable("Mercado Pago", 100000.0, true), Almacen.CuentaEditable("Efectivo", 0.0, true)) +
            (if (conCuenta) listOf(Almacen.CuentaEditable("Aguinaldo", 870000.0, false)) else emptyList())
        a.guardarCuentas(cuentas)
        a.arrancarDeHoy()
        a.guardarAguinaldo(870000.0, Aguinaldo.DE_FABRICA)
        return a
    }
    private fun Almacen.c() = Nucleo.calcular(estado!!, hoy)
    private fun Almacen.cuenta(n: String) = estado!!.cuentas.first { it.n == n }.m

    @Test fun subeElDiaYMueveLaCuenta() {
        val a = nuevo(conCuenta = true)
        val antes = a.c()
        assertEquals(100000.0 / 20, antes.quedaHoy, 0.5)            // Empezar de hoy: 100.000 en 20 días
        a.pasarAguinaldoAMP(60000.0)
        val despues = a.c()
        assertEquals("el día sube 60.000 / 20", 3000.0, despues.quedaHoy - antes.quedaHoy, 0.5)
        assertEquals("mañana también", 3000.0, despues.baseManana!! - antes.baseManana!!, 0.5)
        assertEquals(160000.0, a.cuenta("Mercado Pago"), 0.01)
        assertEquals(810000.0, a.cuenta("Aguinaldo"), 0.01)
        assertEquals("Mis cuentas sigue cuadrando", 0.0, Nucleo.conciliar(a.estado!!, despues).diferencia, 0.5)
        val ag = Aguinaldo.desde(a.crudo)
        assertEquals(810000.0, ag.queda, 0.01)

        a.deshacerUsoAguinaldo(ag.usos.single().id)                  // deshacer deja todo como antes
        assertEquals(antes.quedaHoy, a.c().quedaHoy, 0.5)
        assertEquals(100000.0, a.cuenta("Mercado Pago"), 0.01)
        assertEquals(870000.0, a.cuenta("Aguinaldo"), 0.01)
        assertTrue(Aguinaldo.desde(a.crudo).partes.none { it.n == PARTE_AL_MES })
    }

    @Test fun sinCuentaAguinaldoNoTocaCuentas() {
        val a = nuevo(conCuenta = false)
        a.pasarAguinaldoAMP(60000.0)
        assertEquals(100000.0, a.cuenta("Mercado Pago"), 0.01)
        assertEquals(60000.0, Aguinaldo.desde(a.crudo).usado, 0.01)
    }
}
