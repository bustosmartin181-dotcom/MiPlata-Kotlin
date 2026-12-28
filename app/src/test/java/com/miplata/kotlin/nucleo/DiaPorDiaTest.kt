package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class DiaPorDiaTest {
    private val v = Vacaciones(dias = 5, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1500.0, conTarjeta = false,
        destino = "Viña del Mar, Chile", desde = "Perdriel, Mendoza", fechaIda = "2028-02-07", destLat = -33.02, destLon = -71.55,
        rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 380.0, kmPorLitro = 14.0, precioLitro = 2000.0, idaYVuelta = true,
            kmAr = 180.0, frontera = "Cristo Redentor", precioAfuera = 1400.0, tanque = 45.0))))
    private val paradas = EnElCamino.paradas(v)
    private val b = DiaPorDia.base(v, null)!!
    private fun plan(usd: Double, clp: Double, gastos: List<DiaPorDia.Gasto>, hoy: String, sacados: Set<String> = emptySet()) = DiaPorDia.calcular(b,
        ParaGastar.calcular(v, mapOf("USD" to usd, "CLP" to clp), gastos.map { it.parada }.toSet(), 1000.0, hoy)!!, paradas, gastos, hoy, sacados)!!

    @Test fun antesDeSalirRestaDiaPorDia() {
        val p = plan(300.0, 0.0, emptyList(), "2028-02-01")
        assertEquals(6, p.dias.size)
        assertEquals("2028-02-07", p.dias.first().fecha); assertEquals("2028-02-12", p.dias.last().fecha)
        assertEquals(300_000.0, p.arranca, 0.01)
        assertEquals(p.arranca - p.dias.sumOf { d -> d.plan }, p.sobra, 0.01)
        assertEquals(listOf(0.0, 0.0, 42_700.0, 5_000.0, 21_000.0, 10_500.0), p.dias.map { d -> d.cosas.filter { it.tipo == "pas" }.sumOf { it.monto } })
        /* el último día no lleva comida del plan; el primero, los peajes de ida, y el último, la vuelta */
        assertEquals(listOf("ida", "com", "pas"), p.dias.first().cosas.map { it.tipo }); assertEquals(listOf("vue", "pas"), p.dias.last().cosas.map { it.tipo })
        assertTrue(p.dias.first().cosas.first().monto >= paradas.filter { it.moneda == "CLP" && !it.vuelta }.sumOf { it.monto })
    }

    @Test fun elDiaDePlayaSeEligeEnMicroOEnAuto() {
        val micro = plan(400.0, 0.0, emptyList(), "2028-02-01"); val d = micro.dias[3]
        assertEquals(listOf(1, 3), micro.dias.indices.filter { micro.dias[it].playas.isNotEmpty() })
        assertEquals(listOf("12:00", "15:15", "17:00"), d.playas.map { it.hora })
        /* 40 km a 14 km por litro, a 1.400 el litro = 4.000, más 8.000 de estacionar */
        assertEquals(DiaPorDia.Moverse(false, 5_000.0, 12_000.0), d.moverse); assertNull(micro.dias[1].moverse)
        val auto = plan(400.0, 0.0, emptyList(), "2028-02-01", setOf(Paseos.enAuto(d.fecha)))
        assertTrue(auto.dias[3].moverse!!.enAuto); assertEquals(micro.sobra - 7_000, auto.sobra, 0.01); assertEquals(0.0, auto.ahorro, 0.01)
        assertEquals(listOf("Bencina", "Estacionar"), auto.dias[3].cosas.last().lineas.filter { it.monto > 0 }.map { it.nombre })
        val plan = Paseos.itinerario(v, setOf(Paseos.enAuto(d.fecha)))[3]
        assertEquals(12_000, plan.paraDos); assertTrue(plan.paseos.all { it.como == Paseos.Como.AUTO && "icro" !in it.llegar })
        assertTrue(Guia.camino(plan.paseos.first(), false).endsWith("driving"))
        assertFalse(DiaPorDia.hayAlgoSacado(setOf(Paseos.enAuto(d.fecha), DiaPorDia.REPARTIR)))
    }

    @Test fun elCambioMinimoEsElQueDejaJustoEnCero() {
        val p = plan(400.0, 0.0, emptyList(), "2028-02-01")
        assertTrue(p.alcanza); assertTrue(p.sobraA(p.cambioMinimo) >= 0); assertTrue(p.sobraA(p.cambioMinimo - 10) < 0)
        val poco = plan(100.0, 0.0, emptyList(), "2028-02-01")
        assertFalse(poco.alcanza)
    }

    @Test fun losDiasQuePasaronCuentanLoAnotado() {
        val ida = paradas.filter { it.moneda == "CLP" && !it.vuelta }.map { DiaPorDia.Gasto(it.monto, "CLP", "2028-02-07", it.id) }
        val gastos = ida + DiaPorDia.Gasto(30_000.0, "CLP", "2028-02-07") + DiaPorDia.Gasto(20.0, "USD", "2028-02-08") + DiaPorDia.Gasto(9_000.0, "ARS", "2028-02-08")
        val gastado = ida.sumOf { it.monto } + 30_000 + 20_000
        /* cambiaron 200 dólares y pagaron: les queda lo que arrancó menos lo gastado */
        val p = plan(180.0, 200_000 - ida.sumOf { it.monto } - 30_000, gastos, "2028-02-09")
        assertEquals(400_000.0, p.arranca, 0.01)
        assertEquals(400_000 - gastado, p.dias[1].queda, 0.01)
        assertEquals(DiaPorDia.Cuando.PASO, p.dias[1].cuando); assertEquals(DiaPorDia.Cuando.HOY, p.dias[2].cuando)
        assertEquals(p.dias[2].plan, p.dias[2].cuesta, 0.01)
    }

    @Test fun hoyCuentaLoMasGrandeEntreElPlanYLoGastado() {
        val p = plan(300.0, 0.0, listOf(DiaPorDia.Gasto(100.0, "USD", "2028-02-08")), "2028-02-08")
        assertEquals(100_000.0, p.dias[1].cuesta, 0.01)
    }

    @Test fun laBencinaPagadaAntesNoSeCuentaDosVeces() {
        val nafta = paradas.first { it.id == "alla" }
        val sin = plan(400.0, 0.0, emptyList(), "2028-02-10")
        val con = plan(400.0 - nafta.monto / 1000, 0.0, listOf(DiaPorDia.Gasto(nafta.monto, "CLP", "2028-02-08", "alla")), "2028-02-10")
        assertTrue(con.dias.last().cosas.first { it.tipo == "vue" }.monto < sin.dias.last().cosas.first { it.tipo == "vue" }.monto)
    }

    private fun DiaPorDia.Dia.extra() = cosas.filter { it.tipo == "ext" }.sumOf { it.monto }

    private fun prod(n: String) = b.lineasComida.first { it.nombre == n }

    @Test fun loQueSacanQuedaParaImprevistos() {
        val antes = plan(400.0, 0.0, emptyList(), "2028-02-01"); val sac = setOf("todos|com|Café", "2028-02-09|com|Fideos")
        val p = plan(400.0, 0.0, emptyList(), "2028-02-01", sac); val saca = 5 * prod("Café").monto + prod("Fideos").monto
        assertEquals(antes.sobra + saca, p.sobra, 0.01); assertEquals(saca, p.ahorro, 0.01); assertTrue(p.dias.all { it.extra() == 0.0 })
        /* repartido, los imprevistos vuelven a lo de antes: es una sola plata */
        val r = plan(400.0, 0.0, emptyList(), "2028-02-01", sac + DiaPorDia.REPARTIR)
        assertEquals(0.0, r.ahorro, 0.01); assertTrue(r.sobra - antes.sobra in 0.0..300.0)
    }

    @Test fun losProductosSumanElDia() {
        val com = PreciosDestino.dia(PreciosDestino.SIN_PRECIOS)
        assertEquals(b.lineasComida.size, b.lineasComida.map { it.nombre }.toSet().size)
        assertEquals(com.total, b.lineasComida.sumOf { it.monto }, 60.0)
        assertEquals(listOf("Desayuno", "Almuerzo", "Merienda", "Cena", "Micro"), b.lineasComida.map { it.grupo }.distinct())
    }

    @Test fun loQueNoGastaronUnDiaSeReparteEntreLosQueSiguen() {
        val antes = plan(400.0, 0.0, emptyList(), "2028-02-08"); val menu = prod("Menú del día")
        val p = plan(400.0, 0.0, emptyList(), "2028-02-08", setOf("2028-02-08|com|Menú del día", DiaPorDia.REPARTIR))
        val parte = Math.floor(menu.monto / 3 / 100) * 100
        assertEquals(listOf(0.0, 0.0, parte, parte, parte, 0.0), p.dias.map { it.extra() })
        assertEquals(b.comida - menu.monto, p.dias[1].cosas.first { it.tipo == "com" }.monto, 0.01); assertEquals(listOf(menu), p.dias[1].cosas.first { it.tipo == "com" }.sacadas)
        /* no cambia con cuánto vuelven: esa plata es para gastarla allá */
        assertTrue(p.sobra - antes.sobra in 0.0..300.0)
        /* el último día de comida no tiene a quién pasarle: vuelve con ellos */
        val fin = plan(400.0, 0.0, emptyList(), "2028-02-11", setOf("2028-02-11|com|Menú del día", DiaPorDia.REPARTIR))
        assertEquals(menu.monto, fin.sobra - plan(400.0, 0.0, emptyList(), "2028-02-11").sobra, 0.01)
    }

    @Test fun siIgualGastaronSeReparteSoloElResto() {
        val menu = prod("Menú del día"); val sac = setOf("2028-02-08|com|Menú del día", DiaPorDia.REPARTIR)
        val justo = plan(400.0, 0.0, emptyList(), "2028-02-08", sac).dias[1].plan
        val p = plan(300.0, 0.0, listOf(DiaPorDia.Gasto(justo + 10_000, "CLP", "2028-02-08")), "2028-02-08", sac)
        assertEquals(Math.floor((menu.monto - 10_000) / 3 / 100) * 100, p.dias[2].extra(), 0.01)
        assertTrue(plan(300.0, 0.0, listOf(DiaPorDia.Gasto(100_000.0, "CLP", "2028-02-08")), "2028-02-08", sac).dias.all { it.extra() == 0.0 })
    }

    @Test fun loQueLlevanDeCasaQuedaParaUnGustoCadaDia() {
        val antes = plan(400.0, 0.0, emptyList(), "2028-02-01"); val cafe = prod("Café"); val fideos = prod("Fideos")
        val p = plan(400.0, 0.0, emptyList(), "2028-02-01", setOf("todos|com|Café", "todos|com|Fideos", DiaPorDia.REPARTIR))
        assertEquals(List(5) { cafe.monto + fideos.monto } + 0.0, p.dias.map { it.extra() }); assertEquals(antes.sobra, p.sobra, 0.01)
        assertTrue(p.dias.take(5).all { d -> d.cosas.first { it.tipo == "com" }.sacadas == listOf(cafe, fideos) })
        /* los peajes y la vuelta no se sacan */
        assertEquals(antes, plan(400.0, 0.0, emptyList(), "2028-02-01", antes.dias.flatMap { d -> d.cosas.filter { it.tipo in listOf("ida", "vue") }.flatMap { c -> c.lineas.map { DiaPorDia.clave(d.fecha, c, it) } } }.toSet()))
    }

    @Test fun siNoAlcanzaLoSacadoTapaLoQueFalta() {
        val sin = plan(200.0, 0.0, emptyList(), "2028-02-01"); assertFalse(sin.alcanza)
        val p = plan(200.0, 0.0, emptyList(), "2028-02-01", setOf("todos|com|Menú del día", DiaPorDia.REPARTIR))
        assertTrue(p.dias.all { it.extra() == 0.0 }); assertTrue(p.sobra > sin.sobra)
    }

    @Test fun soloParaChileYConFecha() {
        assertNull(DiaPorDia.base(v.copy(moneda = "BRL"), null)); assertNull(DiaPorDia.base(v.copy(fechaIda = ""), null))
    }

    @Test fun losSellosSalenDeLoQueEstaHecho() {
        val lista = ListaSalir.deFabrica(true, true, "CLP")
        val s = DiaPorDia.sellos(v.copy(tanqueMariela = true), lista, emptySet()).associateBy { it.clave }
        assertTrue(s["soapex"]!!.falta); assertEquals("con tarjeta", s["tanque"]!!.estado); assertNull(s["balanceo"])
        val c = CargaViaje("Viña", hechos = listOf("SOAPEX", "Matafuego", "Balanceo de las gomas"))
        val dos = c.enLaLista(c.enLaLista(lista))
        assertEquals(lista.total + 1, dos.total)
        assertEquals(listOf(false, false, false), DiaPorDia.sellos(v, dos, emptySet()).filter { it.clave in listOf("soapex", "matafuego", "balanceo") }.map { it.falta })
    }

    @Test fun elLinkLlevaLoNuevo() {
        val c = CargaViaje("Viña", contaron = mapOf("USD" to 200.0, "ARS" to 90_000.0), id = "a1", porDolar = 1010.0, tanqueMariela = true, hechos = listOf("SOAPEX"), cambianAlla = true)
        assertEquals(c, CargaViaje.leer("misvacaciones://cargar#" + c.aLink()))
        assertTrue(c.enElViaje(v).tanqueMariela)
    }
}
