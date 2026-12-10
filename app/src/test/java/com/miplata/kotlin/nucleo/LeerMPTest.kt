package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

/** Con el texto de capturas reales de Mercado Pago (como lo arma el lector, renglón por renglón). */
class LeerMPTest {
    private val hoy = "2026-12-10"

    @Test fun saldoDePesos() {
        val l = LeerMP.leer(listOf("17:06 234,3 K/s 12", "Hola, Martin", "Pesos Dólares Reservas Inversiones", "$ 318.520 77",
            "Los últimos 12 meses rindió $ 12.101,44", "Ingresar Transferir Tus alias", "Herramientas de cobro"), hoy)
        assertEquals(318_520.77, l.saldo!!, 1e-6)
        assertTrue(l.movimientos.isEmpty())
        assertEquals(318_520.77, LeerMP.leer(listOf("Pesos Dólares Reservas", "$318.52077", "Los últimos 12 meses rindió $ 12.101,44"), hoy).saldo!!, 1e-6)
    }

    @Test fun reservas() {
        val l = LeerMP.leer(listOf("Hola, Martin", "Pesos Dólares Reservas Inversiones", "$ 167.141 95", "Rinde 19,7%",
            "Reserva Radiador $ 115.930,78", "Asados laburo $ 51.211,17", "Reserva Mercadería $ 0", "Herramientas de cobro"), hoy)
        assertNull(l.saldo)
        assertEquals(listOf("Reserva Radiador" to 115_930.78, "Asados laburo" to 51_211.17, "Reserva Mercadería" to 0.0), l.reservas)
    }

    private val captura1 = listOf("Actividad", "Buscar", "Filtros Transferencias Pagos y compras Ingr", "4 de diciembre",
        "Electronica Megatone Srl - $ 165.794,30", "Compra 18:47", "Dinero disponible",
        "Martin Enrique Bustos - $ 46.331", "Transferencia enviada 18:45", "Dinero disponible",
        "Go Santaanai 2 4 - $ 8.743,70", "Pago online 18:44", "Mastercard prepaga",
        "Martin Enrique Bustos - $ 216.757", "Transferencia enviada 18:42", "Dinero disponible",
        "Reserva MP - $ 2", "Dinero reservado 18:41", "Dinero disponible",          // tapado por la burbuja
        "Asados laburo - $ 50.800", "Dinero reservado 18:40", "Dinero disponible",
        "Aseguradora Total Motovehicul... - $ 16.766,36", "Compra 18:39", "Dinero disponible")
    private val captura2 = listOf("Actividad", "Buscar", "Filtros Transferencias Pagos y compras Ingr",
        "Transferencia enviada 18:42", "Dinero disponible",
        "Reserva MP - $ 250.000", "Dinero reservado 18:41", "Dinero disponible",
        "Asados laburo - $ 50.800", "Dinero reservado 18:40", "Dinero disponible",
        "Aseguradora Total Motovehicul... - $ 16.766,36", "Compra 18:39", "Dinero disponible",
        "Martin Enrique Bustos - $ 53.905", "Transferencia enviada 18:33", "Dinero disponible",
        "Mariela Carina Villegas - $ 1", "Transferencia enviada 18:32", "Dinero disponible",
        "Personal - $ 46.054,05", "Pago de servicio 18:28", "Dinero disponible",
        "Claude Ai - $ 39.199,21", "Pago online 17:05", "Mastercard prepaga",
        "Gustavo Raúl Gola $ 10.000", "Transferencia recibida 16:50", "Dinero disponible")

    @Test fun actividad() {
        val l = LeerMP.leer(captura1, hoy)
        val m = l.movimientos.first()
        assertEquals("Electronica Megatone Srl", m.nombre); assertEquals(-165_794.30, m.monto, 1e-6)
        assertEquals("2026-12-04", m.fecha); assertEquals("18:47", m.hora); assertEquals("Compra", m.tipo)
        assertEquals("Mastercard prepaga", l.movimientos[2].medio)
        assertEquals("Aseguradora Total Motovehicul", l.movimientos.last().nombre)
        assertTrue(l.movimientos.first { it.nombre == "Asados laburo" }.esReserva)
    }

    @Test fun juntaCapturasSinRepetir() {
        val j = LeerMP.juntar(listOf(LeerMP.leer(captura1, hoy), LeerMP.leer(captura2, hoy)))
        assertEquals(1, j.movimientos.count { it.nombre == "Asados laburo" })
        assertEquals(1, j.movimientos.count { it.nombre.startsWith("Aseguradora") })
        assertEquals("2026-12-04", j.movimientos.first { it.nombre.startsWith("Aseguradora") }.fecha)   // la segunda no tenía día
        val recibida = j.movimientos.first { it.nombre == "Gustavo Raúl Gola" }
        assertTrue(recibida.entrada); assertEquals(10_000.0, recibida.monto, 1e-6)
        assertFalse(LeerMP.tildarDeEntrada(j.movimientos.first { it.nombre == "Martin Enrique Bustos" }, "Martín Bustos"))
        assertFalse(LeerMP.tildarDeEntrada(j.movimientos.first { it.nombre == "Reserva MP" && it.monto < -100 }, "Martín"))
        assertTrue(LeerMP.tildarDeEntrada(j.movimientos.first { it.nombre == "Personal" }, "Martín Bustos"))
    }

    @Test fun separaLoQueYaEstaAnotado() {
        val movs = LeerMP.leer(captura2, hoy).movimientos
        val anotados = listOf(Movimiento(1, "2026-12-04", 46_054.05, "Telecom personal"), Movimiento(2, "2026-12-05", -10_000.0, "Gustavo"))
        val (nuevos, ya) = LeerMP.nuevos(movs, anotados, hoy)
        assertEquals(setOf("Personal", "Gustavo Raúl Gola"), ya.map { it.nombre }.toSet())
        assertTrue(nuevos.none { it.nombre == "Personal" })
    }

    @Test fun reajustaLasCuentas() {
        val h = Fechas.hoy()
        val a = com.miplata.kotlin.datos.Almacen(java.nio.file.Files.createTempDirectory("mp").toFile())
        assertNull(a.importar("""{"sueldo":900000,"previo":0,"start":"${Fechas.iso(Fechas.dia(h) - 5)}","end":"${Fechas.iso(Fechas.dia(h) + 25)}",
          "items":[],"spent":[],"recal":null,"nombre":"Martín","cuentas":[{"n":"Mercado Pago","m":400000},{"n":"Reserva Radiador","m":100000,"x":true}]}"""))
        val movs = listOf(MovMP("Personal", "Pago de servicio", -46_054.05, h, "18:28"), MovMP("Gustavo", "Transferencia recibida", 10_000.0, h, "16:50"))
        assertEquals(2, a.reajustarConMP(movs, 318_520.77, 5_000.0, listOf("Reserva Radiador" to 115_930.78, "Otra" to 1.0), anotarDiferencia = false))
        val s = a.estado!!
        assertEquals(2, s.spent.size)
        assertEquals(46_054.05, s.spent.first { it.note == "Personal" }.amt, 1e-6)
        assertEquals(-10_000.0, s.spent.first { it.note == "Gustavo" }.amt, 1e-6)
        assertEquals(318_520.77, s.cuentas.first { it.n == "Mercado Pago" }.m, 1e-6)
        assertEquals(5_000.0, s.cuentas.first { it.n == "Efectivo" }.m, 1e-6)
        assertEquals(115_930.78, s.cuentas.first { it.n == "Reserva Radiador" }.m, 1e-6)
        assertTrue(s.cuentas.first { it.n == "Reserva Radiador" }.excluida)
        assertEquals(3, s.cuentas.size)
    }

    private fun almacenCon(cuentas: String, ajustes: String = "[]"): com.miplata.kotlin.datos.Almacen {
        val h = Fechas.hoy()
        val a = com.miplata.kotlin.datos.Almacen(java.nio.file.Files.createTempDirectory("mp").toFile())
        assertNull(a.importar("""{"sueldo":900000,"previo":0,"start":"${Fechas.iso(Fechas.dia(h) - 5)}","end":"${Fechas.iso(Fechas.dia(h) + 25)}",
          "items":[],"spent":[],"ajustes":$ajustes,"recal":null,"nombre":"Martín","cuentas":$cuentas}"""))
        return a
    }

    /** Lo del 10/12: MP bajó $13.214,99 y el efectivo subió $8.500 sin nada anotado → se anotan las dos diferencias. */
    @Test fun anotaLoQueNoCierra() {
        val a = almacenCon("""[{"n":"Mercado Pago","m":331735.76},{"n":"Efectivo","m":0}]""")
        assertEquals(2, a.reajustarConMP(emptyList(), 318_520.77, 8_500.0, emptyList()))
        val s = a.estado!!
        val mp = s.spent.first { it.note.contains("Mercado Pago") }
        assertEquals(13_214.99, mp.amt, 1e-6)                       // gasto
        val ef = s.spent.first { it.note.contains("efectivo") }
        assertEquals(-8_500.0, ef.amt, 1e-6)                        // entrada
        assertEquals(318_520.77, s.cuentas.first { it.n == "Mercado Pago" }.m, 1e-6)
        assertEquals(8_500.0, s.cuentas.first { it.n == "Efectivo" }.m, 1e-6)
    }

    @Test fun conMovimientosSoloAnotaElResto() {
        val a = almacenCon("""[{"n":"Mercado Pago","m":331735.76},{"n":"Efectivo","m":0}]""")
        val movs = listOf(MovMP("Kiosco", "Compra", -8_500.0, Fechas.hoy(), "10:00"))
        assertEquals(2, a.reajustarConMP(movs, 318_520.77, null, emptyList()))
        val s = a.estado!!
        assertEquals(4_714.99, s.spent.first { it.note.startsWith("Sin anotar") }.amt, 1e-6)
        assertEquals(318_520.77, s.cuentas.first { it.n == "Mercado Pago" }.m, 1e-6)
        assertEquals(0.0, s.cuentas.first { it.n == "Efectivo" }.m, 1e-6)
    }

    @Test fun lasEntradasDeMarielaSeReparten() {
        val a = almacenCon("""[{"n":"Mercado Pago","m":100000}]""")
        val movs = listOf(MovMP("Mariela Carina Villegas", "Transferencia recibida", 10_000.0, Fechas.hoy(), "12:00"))
        a.reajustarConMP(movs, 110_000.0, null, emptyList(), repartirA = listOf("Mariela Villegas"))
        val s = a.estado!!
        assertTrue(s.spent.isEmpty())                                // no suma solo a hoy, y cierra: no hay diferencia
        assertEquals(10_000.0, s.ajustes.single().amt, 1e-6)
        assertEquals(110_000.0, s.cuentas.first().m, 1e-6)
    }

    @Test fun loDeMarielaYaAnotadoNoAparecePorNuevo() {
        val h = Fechas.hoy()
        val a = almacenCon("""[{"n":"Mercado Pago","m":100000}]""",
            """[{"id":5,"date":"$h","desde":"$h","amt":10000,"note":"Entrada MP · Mariela Carina Villegas","mp":true}]""")
        val movs = listOf(MovMP("Mariela Carina Villegas", "Transferencia recibida", 10_000.0, h, "12:00"))
        val (nuevos, ya) = LeerMP.nuevos(movs, LeerMP.anotados(a.estado!!), h)
        assertTrue(nuevos.isEmpty()); assertEquals(1, ya.size)
    }

    @Test fun gastoGrandeAlAguinaldo() {
        val a = almacenCon("""[{"n":"Mercado Pago","m":300000}]""")
        val m = MovMP("Gomería", "Compra", -60_000.0, Fechas.hoy(), "09:00")
        a.reajustarConMP(listOf(m), 240_000.0, null, emptyList(), aguinaldo = setOf(m.clave))
        val s = a.estado!!
        assertEquals(60_000.0, s.spent.single().amt, 1e-6)
        val d = MiSueldo.desde(a.crudo).deudas.single()
        assertEquals("Gomería", d.n); assertEquals(60_000.0, d.amt, 1e-6)
    }

    @Test fun esDeAlguno() {
        assertTrue(LeerMP.esDeAlguno("Mariela Carina Villegas", listOf("Mariela Villegas")))
        assertFalse(LeerMP.esDeAlguno("Mariela Gómez", listOf("Mariela Villegas")))
    }

    @Test fun fechas() {
        assertEquals("2026-12-10", LeerMP.fecha("Hoy", hoy)); assertEquals("2026-12-09", LeerMP.fecha("Ayer", hoy))
        assertEquals("2025-12-25", LeerMP.fecha("25 de diciembre", hoy))      // en el futuro: es del año pasado
        assertEquals("2026-11-30", LeerMP.fecha("30 de noviembre", hoy))
        assertNull(LeerMP.fecha("Dinero disponible", hoy))
    }
}
