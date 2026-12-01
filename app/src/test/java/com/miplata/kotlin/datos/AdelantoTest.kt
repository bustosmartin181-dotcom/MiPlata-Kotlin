package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Muchacho
import com.miplata.kotlin.nucleo.Nucleo
import com.miplata.kotlin.nucleo.deudasTallerDe
import com.miplata.kotlin.nucleo.favoresTaller
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

/** "Pásenme la plata antes": la misma plata no se cuenta dos veces (antes y después de anotar el pedido). */
class AdelantoTest {
    private val gustavo = Muchacho("g", "Gustavo Bazán")

    private fun nuevo(spent: String = "[]"): Almacen {
        val hoy = Fechas.hoy()
        val copia = """{"sueldo":300000,"previo":0,"start":"${Fechas.iso(Fechas.dia(hoy) - 5)}","end":"${Fechas.iso(Fechas.dia(hoy) + 25)}",
          "items":[],"spent":$spent,"recal":null,"nombre":"Martín"}"""
        val a = Almacen(Files.createTempDirectory("adel").toFile())
        assertNull(a.importar(copia))
        a.guardarCuentas(listOf(Almacen.CuentaEditable("Mercado Pago", 100000.0, true), Almacen.CuentaEditable("Efectivo", 1000.0, true)))
        return a
    }
    private fun Almacen.mp() = estado!!.cuentas.first { it.n == "Mercado Pago" }.m
    private fun Almacen.quedaHoy() = Nucleo.calcular(estado!!, Fechas.hoy()).quedaHoy

    /** Arreglo 1: te pasa la plata antes (sin pedido) → queda a su favor; al anotar el pedido se descuenta solo. */
    @Test fun adelantoQuedaAFavorYPagaElPedido() {
        val a = nuevo()
        val hoy0 = a.quedaHoy()
        a.favorPorMP("g", "Gustavo Bazán", 2000.0)
        assertEquals(102000.0, a.mp(), 1e-6)                    // la plata entró a Mercado Pago
        assertEquals(hoy0, a.quedaHoy(), 1e-6)                  // pero no es tuya: no suma a tu día
        assertEquals(2000.0, a.estado!!.favoresTaller()["g"]!!, 1e-6)
        a.anotarTaller(Fechas.hoy(), 0.0, "", listOf(gustavo to 2000.0))   // compraste sus galletas
        assertEquals(100000.0, a.mp(), 1e-6)
        assertTrue(a.estado!!.deudasTallerDe(Fechas.hoy()).isEmpty())   // ya está pagado: no hay que tocar "ya me pagó"
        assertTrue(a.estado!!.favoresTaller().isEmpty())
        assertEquals(hoy0, a.quedaHoy(), 1e-6)
    }

    @Test fun noEsParaMiLoSumaAlDia() {
        val a = nuevo()
        val hoy0 = a.quedaHoy()
        val id = a.favorPorMP("g", "Gustavo Bazán", 2000.0)
        assertTrue(a.favorAEntrada(id, "Gustavo Bazán"))
        assertEquals(hoy0 + 2000.0, a.quedaHoy(), 1e-6)
        assertEquals(102000.0, a.mp(), 1e-6)
        assertTrue(a.estado!!.favoresTaller().isEmpty())
    }

    /** Arreglo 2 (taller): la entrada ya anotada sola se usa como pago y no se duplica. */
    @Test fun entradaYaAnotadaPagaElPedido() {
        val a = nuevo()
        val hoy0 = a.quedaHoy()
        val e = a.anotarEntradaMP(2000.0, "Entrada MP · Gustavo Bazán")
        a.anotarTaller(Fechas.hoy(), 0.0, "", listOf(gustavo to 2000.0))
        val suelta = a.entradaMPSuelta { com.miplata.kotlin.aviso.EntradasMP.coincide(it, "Gustavo Bazán", flexible = true) }
        assertNotNull(suelta); assertEquals(e, suelta!!.id); assertEquals(2000.0, suelta.monto, 1e-6)
        a.entradaAFavor(e, "g", "Gustavo Bazán")
        assertTrue(a.estado!!.deudasTallerDe(Fechas.hoy()).isEmpty())
        assertEquals(100000.0, a.mp(), 1e-6)                    // +2.000 que entraron, −2.000 de las galletas
        assertEquals(hoy0, a.quedaHoy(), 1e-6)                  // ya no suma a tu día
        assertNull(a.entradaMPSuelta { com.miplata.kotlin.aviso.EntradasMP.coincide(it, "Gustavo Bazán", flexible = true) })
    }

    /** Arreglo 2 (deuda anotada a mano): la entrada paga la deuda; Mercado Pago cuenta la plata una sola vez. */
    @Test fun entradaPagaDeudaAMano() {
        val hoy = Fechas.hoy()
        val a = nuevo("""[{"id":11,"date":"$hoy","amt":3000,"note":"Tortas Gustavo Lemus","dev":1}]""")
        val mp0 = a.mp()
        val e = a.anotarEntradaMP(3000.0, "Entrada MP · Gustavo Lemus")
        assertEquals(mp0 + 3000.0, a.mp(), 1e-6)
        val suelta = a.entradaMPSuelta { com.miplata.kotlin.aviso.EntradasMP.notaEsDe("Tortas Gustavo Lemus", it) }
        assertEquals(e, suelta!!.id)
        a.entradaPagaDeuda(e, 11)
        assertEquals(2, a.estado!!.spent.first { it.id == 11L }.dev)
        assertTrue(a.estado!!.spent.none { it.id == e })
        assertEquals(mp0 + 3000.0, a.mp(), 1e-6)                // la plata entró una sola vez
    }

    @Test fun entradaChicaPagaACuenta() {
        val hoy = Fechas.hoy()
        val a = nuevo("""[{"id":11,"date":"$hoy","amt":3000,"note":"Tortas Gustavo Lemus","dev":1}]""")
        val mp0 = a.mp()
        val e = a.anotarEntradaMP(1000.0, "Entrada MP · Gustavo Lemus")
        a.entradaPagaDeuda(e, 11)
        assertEquals(2000.0, a.estado!!.spent.first { it.id == 11L && it.dev == 1 }.amt, 1e-6)   // todavía te debe 2.000
        assertEquals(mp0 + 1000.0, a.mp(), 1e-6)
    }
}
