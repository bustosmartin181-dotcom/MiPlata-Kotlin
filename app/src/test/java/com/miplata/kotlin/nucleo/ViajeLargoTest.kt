package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class ViajeLargoTest {
    /* Mendoza → Río Grande, a grandes rasgos (ciudades reales de la ruta) */
    private val rioGrande = listOf(-33.08 to -68.93, -34.62 to -68.33, -37.38 to -68.0, -38.95 to -68.06, -40.73 to -65.0, -42.77 to -65.10, -43.25 to -65.31,
        -45.86 to -67.48, -46.79 to -67.96, -49.31 to -67.73, -49.99 to -68.91, -51.62 to -69.22, -52.02 to -69.42, -52.17 to -69.52, -52.38 to -69.50, -52.455 to -69.545,
        -52.497 to -69.545, -52.70 to -69.30, -53.10 to -68.95, -53.30 to -68.70, -53.32 to -68.45, -53.79 to -67.71)
    private val balsa = Balsas.Balsa("Primera Angostura", 4.0, 26_000.0, "CLP", "nota", 1.65)
    private fun viaje(kmIda: Double = 3_060.0, tanque: Double = 45.0) = Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = kmIda, kmPorLitro = 18.0, precioLitro = 2_100.0, tanque = tanque))

    @Test fun paisDeUnPunto() {
        assertEquals("AR", PaisesRuta.pais(-32.89, -68.84)); assertEquals("CL", PaisesRuta.pais(-33.04, -71.40))
        assertEquals("AR", PaisesRuta.pais(-53.79, -67.75)); assertEquals("CL", PaisesRuta.pais(-52.9, -69.1))
        assertEquals("UY", PaisesRuta.pais(-34.4, -56.4)); assertEquals("BR", PaisesRuta.pais(-27.6, -48.8))
        assertEquals("PY", PaisesRuta.pais(-25.4, -57.2)); assertEquals("BO", PaisesRuta.pais(-19.0, -65.3))
        assertNull(PaisesRuta.pais(-40.0, -50.0))
    }

    @Test fun rioGrandeCruzaPorChile() {
        val t = PaisesRuta.tramos(rioGrande, 3_060.0)
        assertEquals(listOf("AR", "CL", "AR"), t.map { it.pais })
        assertEquals(3_060.0, t.sumOf { it.km }, 3.0)
        assertTrue("km en Chile: ${t[1].km}", t[1].km in 120.0..260.0)
        assertEquals(listOf("CL"), PaisesRuta.dePaso(t))
        assertEquals(listOf("Integración Austral", "San Sebastián"), PaisesRuta.fronteras(rioGrande, 3_060.0))
    }

    @Test fun unViajePorArgentinaNoCruzaNada() {
        val lasGrutas = listOf(-33.08 to -68.93, -34.62 to -68.33, -37.38 to -68.0, -38.95 to -68.06, -39.1 to -67.1, -40.81 to -65.08)
        assertEquals(listOf("AR"), PaisesRuta.tramos(lasGrutas, 1_300.0).map { it.pais })
        assertTrue(PaisesRuta.fronteras(lasGrutas, 1_300.0).isEmpty())
    }

    @Test fun aVinaSoloLlegaAChile() {
        val vina = listOf(-33.08 to -68.93, -32.59 to -69.35, -32.82 to -69.92, -32.823 to -70.07, -32.83 to -70.60, -32.84 to -70.95, -33.02 to -71.55)
        val t = PaisesRuta.tramos(vina, 400.0)
        assertEquals(listOf("AR", "CL"), t.map { it.pais }); assertTrue(PaisesRuta.dePaso(t).isEmpty())
        assertEquals(listOf("Cristo Redentor"), PaisesRuta.fronteras(vina, 400.0))
    }

    private fun osrm(modo: String, nombre: String, lon: Double, lat: Double) =
        """{"code":"Ok","routes":[{"distance":1,"legs":[{"steps":[{"mode":"driving","distance":9000,"name":"RN 3","maneuver":{"location":[-69.5,-52.3]}},
        {"mode":"$modo","distance":4200.4,"name":"$nombre","maneuver":{"location":[$lon,$lat]}},{"mode":"driving","distance":10,"name":"","maneuver":{"location":[-69.5,-52.6]}}]}]}]}"""

    @Test fun balsaMarcadaPorElMapa() {
        val b = Balsas.deRuta(osrm("ferry", "Punta Delgada - Bahía Azul", -69.547, -52.457), rioGrande)
        assertEquals(1, b.size); assertEquals(26_000.0, b[0].monto, 0.1); assertEquals("CLP", b[0].moneda); assertEquals(4.2, b[0].km, 0.01)
    }

    @Test fun balsaDesconocidaQuedaSinPrecioYNoSuma() {
        val b = Balsas.deRuta(osrm("ferry", "Balsa X", -72.60, -42.56), listOf(-42.5 to -72.55, -42.8 to -72.7))
        assertEquals("Balsa X", b.single().nombre); assertTrue(b.single().sinPrecio); assertEquals("CLP", b.single().moneda); assertEquals(0.0, b.single().pesos, 0.0)
    }

    @Test fun balsaConocidaAunqueElMapaNoLaMarque() {
        assertEquals(1, Balsas.deRuta(osrm("driving", "", -69.0, -52.0), rioGrande).size)
        assertEquals(1, Balsas.deRuta("roto", rioGrande).size)
        assertTrue(Balsas.deRuta("{}", listOf(-33.0 to -68.9, -34.6 to -68.3)).isEmpty())
    }

    @Test fun laBalsaSumaIdaYVuelta() {
        val sin = Vacaciones(rubros = listOf(viaje()), imprevistos = 0); val con = sin.copy(balsas = listOf(balsa))
        assertEquals(85_800.0, con.costoBalsas, 0.1); assertEquals(85_800.0, con.total - sin.total, 0.1)
        assertEquals(85_800.0, con.desglose().single { it.icono == "⛴️" }.pesos, 0.1)
        assertEquals(con.total, con.desglose().sumOf { it.pesos }, 1.0)
        val t = RutaPorTramo.tramos(con)
        assertEquals(2, t.size); t.forEach { x -> assertEquals(42_900.0, x.pasos.single { it.icono == "⛴️" }.pesos, 0.1) }
        assertEquals(con.costoAuto, t.sumOf { it.subtotal }, 2.0)
        assertEquals(2, EnElCamino.paradas(con).count { it.titulo.startsWith("Balsa") })
        assertEquals(0.0, con.copy(rubros = listOf(Rubro("Viaje", 5.0, false, Viaje(Viaje.AVION)))).costoBalsas, 0.0)
    }

    @Test fun seGuardaYSeLee() {
        val v = Vacaciones(rubros = listOf(viaje()), paises = PaisesRuta.tramos(rioGrande, 3_060.0), pasos = listOf("San Sebastián"), balsas = listOf(balsa), compartido = "K7Q4M2")
        val l = Vacaciones.desde(kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to v.aJson())))
        assertEquals(v.paises, l.paises); assertEquals(v.pasos, l.pasos); assertEquals(v.balsas, l.balsas); assertEquals("K7Q4M2", l.compartido)
    }

    @Test fun laCopiaParaCompararNoSeComparte() {
        val v = Vacaciones(destino = "Viña del Mar", rubros = listOf(viaje(400.0)), compartido = "K7Q4M2")
        val c = kotlinx.serialization.json.JsonObject(Vacaciones.cambiar(null, v, Vacaciones.COPIAR))
        assertEquals("", Vacaciones.desde(c).compartido); assertEquals("K7Q4M2", Vacaciones.otros(c).single().compartido)
        val n = kotlinx.serialization.json.JsonObject(Vacaciones.cambiar(null, v, null))
        assertEquals("", Vacaciones.desde(n).compartido); assertEquals("K7Q4M2", Vacaciones.otros(n).single().compartido)
    }

    @Test fun queHaceFalta() {
        val v = Vacaciones(destino = "Río Grande", rubros = listOf(viaje()), horasIda = 38.0, horasMax = 8, paises = PaisesRuta.tramos(rioGrande, 3_060.0),
            pasos = listOf("Integración Austral", "San Sebastián"), balsas = listOf(balsa), huecos = listOf(ViajeRuta.Hueco(900.0, 1_120.0, "Chelforó, Río Negro")))
        val t = ViajeLargo.hacenFalta(v)
        assertTrue(t.any { "por Chile" in it.titulo }); assertTrue(t.any { "SOAPEX" in it.detalle }); assertTrue(t.any { "alcanza" in it.detalle && !it.ojo })
        val chico = v.copy(rubros = listOf(viaje(tanque = 10.0)))
        assertTrue(ViajeLargo.hacenFalta(chico).any { it.icono == "⛽" && it.ojo })
        assertTrue(ViajeLargo.hacenFalta(Vacaciones(rubros = listOf(viaje(400.0)), horasIda = 5.0)).isEmpty())
        assertTrue(ViajeLargo.hacenFalta(Vacaciones()).isEmpty())
    }

    @Test fun elPlanDeUspallataEsSoloDelCristoRedentor() {
        fun v(f: String) = Vacaciones(fuera = true, moneda = "CLP", cambio = 1.6, rubros = listOf(Rubro("Viaje", 0.0, false,
            Viaje(Viaje.AUTO, 2_800.0, 18.0, 2_100.0, kmAr = 2_600.0, frontera = f, precioAfuera = 1_500.0, tanque = 45.0))))
        assertNotNull(v("Cristo Redentor").planCarga); assertNull(v("Integración Austral").planCarga); assertTrue(v("Integración Austral").naftaPartida)
    }

    @Test fun comidaDeLaPatagonia() {
        assertTrue(GuiaGastos.enPatagonia(-53.79, -67.71)); assertTrue(GuiaGastos.enPatagonia(-40.81, -65.08)); assertTrue(GuiaGastos.enPatagonia(-38.95, -68.06))
        assertFalse(GuiaGastos.enPatagonia(-38.0, -57.55)); assertFalse(GuiaGastos.enPatagonia(-36.62, -64.29)); assertFalse(GuiaGastos.enPatagonia(0.0, 0.0))
        assertEquals(71_500.0, GuiaGastos.para("ARS", -53.79, -67.71)[1].comida, 0.1); assertEquals(GuiaGastos.CHILE, GuiaGastos.para("CLP", -53.16, -70.9))
    }

    @Test fun lasFechasCuentanLosDiasDeManejo() {
        val v = Vacaciones(fechaIda = "2027-02-10", dias = 7, rubros = listOf(viaje()), horasIda = 37.0, horasMax = 8)
        assertEquals(6, v.diasManejoIda); assertEquals("2027-02-15", v.fechaLlegada); assertEquals("2027-02-22", v.fechaVuelta)
        assertEquals("2027-02-17", v.copy(alojPagado = true).fechaVuelta); assertEquals("2027-02-17", v.copy(linkAloj = "https://airbnb.com/x").fechaVuelta)
        val vina = Vacaciones(fechaIda = "2027-01-04", dias = 5, rubros = listOf(viaje(400.0)), horasIda = 6.0)
        assertEquals("2027-01-04", vina.fechaLlegada); assertEquals("2027-01-09", vina.fechaVuelta)
    }

    @Test fun laPlataDeCadaPaisSeDiceBien() {
        val t = ViajeLargo.hacenFalta(Vacaciones(rubros = listOf(viaje()), paises = PaisesRuta.tramos(rioGrande, 3_060.0)))
        assertTrue(t.any { "llevá pesos chilenos en efectivo" in it.detalle })
    }

    /* ⏱️ el mapa de estaciones que no contesta no puede dejar la medición esperando */
    private val largo = (0..2600).map { -33.0 - it * 0.0071 to -68.8 }
    @Test(timeout = 5000) fun unMapaQueNoContestaNoTraba() {
        val t = System.nanoTime()
        val r = runCatching { ViajeRuta.estacionesEnRuta(largo, limiteMs = 400) { _, _ -> Thread.sleep(60_000); "" } }
        assertTrue(r.isFailure); assertTrue((System.nanoTime() - t) / 1_000_000 < 2_000)
    }
    @Test(timeout = 5000) fun unServidorMudoSeSaltea() {
        java.net.ServerSocket(0).use { mudo ->   // acepta la conexión y nunca contesta
            val r = runCatching { ViajeRuta.estacionesEnRuta(largo, limiteMs = 500) { q, i ->
                DondeCargo.pedirOsm(q, apurado = true, desde = i, servidores = listOf("http://127.0.0.1:${mudo.localPort}/")) } }
            assertTrue(r.isFailure)
        }
    }
    @Test fun lasEstacionesDeTodosLosPedazosSeJuntan() {
        val pedidos = java.util.concurrent.atomic.AtomicInteger()
        val e = ViajeRuta.estacionesEnRuta(largo) { _, i -> pedidos.incrementAndGet(); """{"elements":[{"lat":${-34.0 - i},"lon":-68.8}]}""" }
        assertTrue(pedidos.get() >= 3); assertEquals(pedidos.get(), e.size); assertEquals(-34.0, e.first().first, 0.001)
        /* si falla uno solo, no se da por bueno un camino con un hueco que no existe */
        assertTrue(runCatching { ViajeRuta.estacionesEnRuta(largo) { _, i -> if (i == 1) throw Exception("429") else "{\"elements\":[]}" } }.isFailure)
    }
}
