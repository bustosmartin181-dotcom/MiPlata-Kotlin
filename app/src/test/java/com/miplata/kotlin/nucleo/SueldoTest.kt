package com.miplata.kotlin.nucleo

import com.miplata.kotlin.datos.Almacen
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class SueldoTest {
    /** Noviembre 2026 de Martín: domingos 1, 15 y 29 (4 h) + feriado 23/11 (4 h). Recibo esperado ≈ $1.960.000 neto. */
    @Test fun cuentaDeNoviembre() {
        var s = MiSueldo()
        s = s.domingoPorMedio("2026-11-01", 4.0)
        assertEquals(setOf("2026-11-01", "2026-11-15", "2026-11-29"), s.dias.keys)
        s = s.marcar("2026-11-23", DiaMarcado("fer", 4.0))
        val e = s.estimar("2026-11")
        assertEquals(3, e.domingos); assertEquals(1, e.feriados); assertEquals(16.0, e.horasExtra, 1e-9)
        assertEquals(216_984.0 + 72_328.0, e.extras, 1.0)
        assertEquals(2_126_442.0, e.remunerativo, 1.0)
        assertEquals(2_126_442.0 * (1 - 0.1888) + 236_430.0 * 23.5 / 24, e.neto, 1.0)
    }

    /** El recibo real de octubre 2026: remunerativo $2.032.383,13 y neto $1.871.828,41. */
    @Test fun reproduceElReciboDeOctubre() {
        val s = MiSueldo().marcar("2026-10-04", DiaMarcado("dom", 4.0)).marcar("2026-10-18", DiaMarcado("dom", 4.0))
            .marcar("2026-10-12", DiaMarcado("fer", 4.0))
        val e = s.estimar("2026-10")
        assertEquals(97_610.17, e.adicional, 0.01)
        assertEquals(52_291.16, e.dia31, 0.01)
        assertEquals(2_032_383.13, e.remunerativo, 0.05)
        assertEquals(383_716.60, e.descuentos, 5.0)          // el recibo redondea cada descuento por separado
        assertEquals(223_161.88, e.noRemunerativo, 0.01)     // refrigerio por 23,5 de 24 días
        assertEquals(1_871_828.41, e.neto, 5.0)
        assertEquals(0.0, s.estimar("2026-11").dia31, 0.0)   // noviembre tiene 30 días
        assertEquals(0.0, MiSueldo().vacaciones("2026-12-21", "2026-12-31").estimar("2026-12").dia31, 0.0)   // el 31 de vacaciones
    }

    /** El recibo real de julio 2026: remunerativo $1.948.293,74 (el 31 fue viernes: día 31 entero). */
    @Test fun reproduceElReciboDeJulio() {
        val s = MiSueldo().marcar("2026-07-05", DiaMarcado("dom", 4.0)).marcar("2026-07-19", DiaMarcado("dom", 4.0))
            .marcar("2026-07-09", DiaMarcado("fer", 4.0))
        val e = s.estimar("2026-07")
        assertEquals(1_563_847.82, e.basico, 0.0)
        assertEquals(97_740.49, e.dia31, 0.01)
        assertEquals(91_224.46, e.adicional, 0.01)
        assertEquals(1_948_293.74, e.remunerativo, 0.05)
        assertEquals(208_562.50, e.noRemunerativo, 0.01)
        assertEquals(1_789_934.65, e.neto, 1_500.0)            // en julio el sindical fue 1,833 % en vez de 1,88 %
    }

    @Test fun escalaNuevaDeFabricaSeSumaUnaVez() {
        // copia guardada antes de que existiera la escala de julio (sin "fab"), con una escala propia
        val vieja = MiSueldo(escalas = MiSueldo.ESCALAS_FABRICA.filter { it.id <= 2L } + Escala(3, "2026-07", List(6) { 1.0 }) + Escala(50, "2027-01", List(6) { 2.0e6 })).aJson()
        val sinFab = kotlinx.serialization.json.JsonObject(vieja - "fab")
        val leida = MiSueldo.desde(kotlinx.serialization.json.JsonObject(mapOf(MiSueldo.CLAVE to sinFab)))
        assertEquals(setOf(1L, 2L, 4L, 5L, 50L), leida.escalas.map { it.id }.toSet())     // la 3 (a medias) se va
        // si después la borrás, no vuelve
        val borrada = leida.copy(escalas = leida.escalas.filter { it.id != 4L }).aJson()
        assertEquals(setOf(1L, 2L, 5L, 50L), MiSueldo.desde(kotlinx.serialization.json.JsonObject(mapOf(MiSueldo.CLAVE to borrada))).escalas.map { it.id }.toSet())
    }

    @Test fun vacacionesPisanDomingosYPasanDeMes() {
        var s = MiSueldo().domingoPorMedio("2026-12-13", 4.0)          // 13 y 27 de diciembre
        assertEquals(setOf("2026-12-13", "2026-12-27"), s.dias.keys)
        s = s.vacaciones("2026-12-21", "2027-01-18")
        val dic = s.estimar("2026-12"); val ene = s.estimar("2027-01")
        assertEquals(11, dic.diasVacaciones); assertEquals(18, ene.diasVacaciones)
        assertEquals(1, dic.domingos)                                    // el 27 se cayó
        assertEquals(4.0, dic.horasPerdidas, 1e-9)
        assertTrue(dic.plusVacaciones > 0)
        assertEquals(dic.neto - 236_430.0 * 23.5 / 24 * 11 / 31, dic.netoRefriProporcional, 1e-6)
        assertEquals(dic.netoRefriProporcional, dic.netoParaPlanear, 1e-6)           // "no sé": planea con el peor caso
        val completo = s.copy(cfg = s.cfg.copy(refriVac = "completo")).estimar("2026-12")
        assertEquals(completo.neto, completo.netoParaPlanear, 1e-6)
        // al revés también funciona
        assertEquals(s.dias, MiSueldo().domingoPorMedio("2026-12-13", 4.0).vacaciones("2027-01-18", "2026-12-21").dias)
    }

    @Test fun enfermoSePagaIgualPeroElRefrigerioPuedeBajar() {
        // jueves 10, viernes 11 y sábado 12 de diciembre
        val sano = MiSueldo().estimar("2026-12")
        val s = MiSueldo().marcar("2026-12-10", DiaMarcado("enf")).marcar("2026-12-11", DiaMarcado("enf")).marcar("2026-12-12", DiaMarcado("enf"))
        val e = s.estimar("2026-12")
        assertEquals(2.5, e.diasEnfermo, 0.0)
        assertEquals(sano.neto, e.neto, 1e-6)                            // el sueldo no cambia
        assertEquals(236_430.0 / 24 * 2.5, e.refriEnfermo, 1e-6)
        assertEquals(sano.neto - 236_430.0 / 24 * 2.5, e.netoParaPlanear, 1e-6)
    }

    @Test fun desmarcarYLimpiar() {
        var s = MiSueldo().marcar("2026-12-13", DiaMarcado("dom", 4.0)).marcar("2026-12-13", DiaMarcado("vac"))
        assertEquals(4.0, s.pisados["2026-12-13"]!!, 1e-9)
        s = s.marcar("2026-12-13", null)
        assertTrue(s.dias.isEmpty()); assertTrue(s.pisados.isEmpty())
        s = s.vacaciones("2026-12-30", "2027-01-02").limpiarMes("2026-12")
        assertEquals(setOf("2027-01-01", "2027-01-02"), s.dias.keys)
    }

    @Test fun aguinaldoUsaElMejorMesYElRecibo() {
        var s = MiSueldo().domingoPorMedio("2026-11-01", 4.0).marcar("2026-11-23", DiaMarcado("fer", 4.0))
        var a = s.aguinaldo("2026-12-10")
        assertEquals("2026-11", a.mejorMes); assertFalse(a.conRecibo)
        assertEquals(1_063_221.0, a.bruto, 1.0)
        s = s.copy(recibos = listOf(ReciboSueldo("2026-10", 2_300_000.0, 1_900_000.0)))
        a = s.aguinaldo("2026-12-10")
        assertEquals("2026-10", a.mejorMes); assertTrue(a.conRecibo); assertEquals(1_150_000.0, a.bruto, 1e-6)
        assertEquals("junio 2027", s.aguinaldo("2027-03-01").semestre)
    }

    @Test fun escalasYAntiguedad() {
        val s = MiSueldo()
        assertEquals(19, s.anios("2027-04")); assertEquals(20, s.anios("2027-05"))
        assertEquals(4, s.fila("2026-12")); assertEquals(5, s.fila("2027-05"))
        assertEquals(1_521_197.43, s.basicoDe("2026-04"), 1e-6)          // escala marzo-abril
        assertEquals(1_563_847.82, s.basicoDe("2026-07"), 1e-6)          // mayo-junio sigue en julio
        assertEquals(1_673_317.16, s.basicoDe("2026-10"), 1e-6)          // escala agosto-octubre
        assertEquals(1_735_871.08, s.basicoDe("2026-11"), 1e-6)          // escala noviembre-diciembre
        assertEquals(1_735_871.08, s.basicoDe("2027-03"), 1e-6)          // todavía no hay otra: sigue la última
        assertEquals(1_808_199.04, s.basicoDe("2027-05"), 1e-6)          // cumple 20 años: pasa de fila
        assertEquals(227_910.0 * 23.5 / 24 + 70_000.0, s.noRemDe("2026-08"), 1e-6)   // la suma fija de agosto
        assertEquals(227_910.0 * 23.5 / 24, s.noRemDe("2026-09"), 1e-6)
        assertEquals(236_430.0 * 23.5 / 24, s.noRemDe("2026-12"), 1e-6)
        assertEquals(1_735_871.08, s.estimar("2026-12").basico, 1e-6)
        assertEquals("2026-11", s.estimar("2026-12").escalaDesde)
        // una escala nueva desde enero manda desde enero
        val t = s.copy(escalas = s.escalas + Escala(9, "2027-01", List(6) { 2_000_000.0 }, 250_000.0))
        assertEquals(1_735_871.08, t.basicoDe("2026-12"), 1e-6); assertEquals(2_000_000.0, t.basicoDe("2027-01"), 1e-6)
        assertEquals(250_000.0 * 23.5 / 24, t.noRemDe("2027-02"), 1e-6)
    }

    @Test fun soloLaCifraSirveParaElAguinaldo() {
        val s = MiSueldo(recibos = listOf(ReciboSueldo("2026-11", 0.0, 2_126_442.0 * (1 - 0.1888) + 236_430.0 * 23.5 / 24)))
        assertEquals(2_126_442.0, s.remunerativoDe(s.recibos[0]), 100.0)
        val a = s.aguinaldo("2026-12-10")
        assertEquals("2026-11", a.mejorMes); assertEquals(1_063_221.0, a.bruto, 100.0)
    }

    @Test fun guardaYLeeIgual() {
        val s = MiSueldo(cfg = ConfigSueldo(basico = 2_000_000.0, plusVacacional = false))
            .domingoPorMedio("2026-12-13", 4.0).vacaciones("2026-12-21", "2026-12-28")
            .copy(recibos = listOf(ReciboSueldo("2026-11", 2_126_442.0, 1_960_000.0, "recibo_2026-11.jpg")),
                deudas = listOf(DeudaMes(5, "Cubierta y cámara moto", 45_000.0, "2026-12-05")),
                diagramas = mapOf("2026-11" to "diagrama_2026-11.jpg"))
        val o = kotlinx.serialization.json.JsonObject(mapOf(MiSueldo.CLAVE to s.aJson()))
        assertEquals(s, MiSueldo.desde(o))
        assertEquals(MiSueldo(), MiSueldo.desde(null))
    }

    @Test fun diaDeCobro() {
        assertEquals("2026-12-04", MiSueldo.diaDeCobro("2026-11"))     // 1, 2, 3 y 4 de diciembre (martes a viernes)
        assertEquals("2027-01-07", MiSueldo.diaDeCobro("2026-12"))     // el 1/1 es feriado
    }

    @Test fun leeElRecibo() {
        assertEquals(1_871_828.41, LeerRecibo.plata("1.871.828,41")!!, 1e-6)
        assertEquals(2_032_383.13, LeerRecibo.plata("$2032383,13")!!, 1e-6)
        assertNull(LeerRecibo.plata("192,00")); assertNull(LeerRecibo.plata("2026"))
        val l = LeerRecibo.leer(listOf("AUTOTRANSPORTES EL TRAPICHE SRL", "Sueldo básico 1.735.871,00",
            "Total no remunerativo 236.430,00", "Total remunerativo 2.032.383,13", "NETO A COBRAR", "$ 1.871.828,41"))
        assertEquals(2_032_383.13, l.remunerativo!!, 1e-6); assertEquals(1_871_828.41, l.neto!!, 1e-6)
    }

    @Test fun devolverConElAguinaldo() {
        val hoy = Fechas.hoy()
        val a = Almacen(Files.createTempDirectory("sueldo").toFile())
        assertNull(a.importar("""{"sueldo":900000,"previo":0,"start":"${Fechas.iso(Fechas.dia(hoy) - 5)}","end":"${Fechas.iso(Fechas.dia(hoy) + 25)}",
          "items":[],"spent":[],"recal":null,"nombre":"Martín"}"""))
        a.guardarMiSueldo(MiSueldo(deudas = listOf(DeudaMes(1, "Cubierta moto", 40_000.0, hoy), DeudaMes(2, "Cámara", 10_000.0, hoy))))
        assertEquals(0.0, a.devolverDeudasConAguinaldo(), 0.0)                 // sin aguinaldo no se puede
        val antes = Nucleo.calcular(a.estado!!, hoy).quedaHoy
        a.guardarAguinaldo(800_000.0, listOf(ParteAgui("Ahorro", 400_000.0)))
        assertEquals(50_000.0, a.devolverDeudasConAguinaldo(), 1e-6)
        val s = MiSueldo.desde(a.estado!!.crudo)
        assertTrue(s.deudas.all { it.devuelto }); assertEquals(0.0, s.pendiente, 0.0)
        val ag = Aguinaldo.desde(a.estado!!.crudo)
        assertEquals(50_000.0, ag.usadoDe("Devuelto al mes"), 1e-6)
        assertEquals(750_000.0, ag.queda, 1e-6)
        assertTrue(Nucleo.calcular(a.estado!!, hoy).quedaHoy > antes)          // la plata volvió al día
    }
}
