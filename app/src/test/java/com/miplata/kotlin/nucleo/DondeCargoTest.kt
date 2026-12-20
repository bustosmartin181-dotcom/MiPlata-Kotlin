package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class DondeCargoTest {
    /* Un camino de juguete, recto hacia el oeste: Perdriel (km 0) → Viña (km 380), frontera en el km 190.
       1 grado de longitud a -33° ≈ 93,3 km. */
    private val km1 = 1 / (111.32 * Math.cos(Math.toRadians(33.0)))
    private val puntos = (0..380).map { -33.0 to -68.8 - it * km1 }
    private fun est(n: String, lugar: String, km: Int, pais: String, precio: Double = 0.0) =
        DondeCargo.Estacion(n, -33.0, -68.8 - km * km1, km.toDouble(), pais, precio, lugar = lugar)
    private val estaciones = listOf(
        est("YPF", "Luján", 15, "AR"), est("Shell", "Potrerillos", 55, "AR"), est("YPF", "Uspallata", 95, "AR"),
        est("Copec", "Los Andes", 260, "CL"), est("Shell", "Llay Llay", 300, "CL"), est("Copec", "Viña", 375, "CL"))
    private val mapa = DondeCargo.Mapa(puntos, 190.0, estaciones, "Perdriel", "Viña del Mar", "2026-12-19")
    /* súper $2.150 en Argentina; bencina CLP 1.490 × 1,61 = $2.399 */
    private val enPesos: (DondeCargo.Estacion) -> Double = { if (it.pais == "AR") 2150.0 else 1490.0 * 1.61 }

    @Test fun elCaminoMideLoQueTieneQueMedir() {
        assertEquals(380.0, mapa.total, 2.0)
        assertEquals(95.0, mapa.ubicar(-33.0, -68.8 - 95 * km1).first, 1.5)
        /* 0 → 95 llano: 95/17; 95 → 260 cordillera: 165 × 1,15 / 17 */
        assertEquals(95 / 17.0, mapa.litros(0.0, 95.0, 17.0), 0.01)
        assertEquals(165 * 1.15 / 17.0, mapa.litros(260.0, 95.0, 17.0), 0.01)
    }

    @Test fun deIdaLlenaEnUspallataAntesDeLaCordillera() {
        val c = DondeCargo.aconsejar(mapa, 0.0, ida = true, litros = 45.0, kmPorLitro = 17.0, tanque = 45.0, precioEnPesos = enPesos)
        assertEquals("Uspallata · YPF", c.estacion?.titulo)
        assertTrue(c.lleno)
        assertEquals(6.0, c.litros, 0.0)
        assertTrue(c.porque, c.porque.contains("cordillera"))
        assertFalse(c.deVuelta)
        assertEquals(95.0, c.kmHasta, 0.5)
    }

    @Test fun deVueltaEnChileCargaLoJustoParaLlegarAUspallata() {
        val c = DondeCargo.aconsejar(mapa, 375.0, ida = false, litros = 20.0, kmPorLitro = 17.0, tanque = 45.0, precioEnPesos = enPesos)
        assertEquals("Los Andes · Copec", c.estacion?.titulo)
        assertFalse(c.lleno)
        /* en Los Andes quedan 20 − 115/17 ≈ 13,2 L; a Uspallata se gastan 11,2 L; + 8 de reserva → 6 L */
        assertEquals(6.0, c.litros, 0.0)
        assertTrue(c.porque, c.porque.contains("Uspallata") && c.porque.contains("Argentina"))
    }

    @Test fun conElTanqueBajoTeMandaALaPrimera() {
        val c = DondeCargo.aconsejar(mapa, 100.0, ida = true, litros = 5.0, kmPorLitro = 17.0, tanque = 45.0, precioEnPesos = enPesos)
        assertEquals("Los Andes · Copec", c.estacion?.titulo)
        assertTrue(c.apurado)
        assertFalse(c.otras.first().llega)
    }

    @Test fun siAlcanzaNoTeHaceParar() {
        val solo = mapa.copy(kmFrontera = 0.0, estaciones = estaciones.map { it.copy(pais = "AR") })
        val c = DondeCargo.aconsejar(solo, 0.0, ida = true, litros = 45.0, kmPorLitro = 17.0, tanque = 45.0,
            precioEnPesos = { 2150.0 }, idaYVuelta = false)
        assertNull(c.estacion)
        assertEquals(45 - 380 / 17.0, c.llegasAlFinCon, 0.5)
        assertTrue(c.porque.contains("No hace falta"))
    }

    @Test fun elConsumoRealSeMideEntreTanquesLlenos() {
        val cargas = listOf(DondeCargo.Carga(0.0, 40.0, true), DondeCargo.Carga(200.0, 5.0, false), DondeCargo.Carga(316.0, 15.0, true))
        val (kml, km) = DondeCargo.kmPorLitroReal(cargas)!!
        assertEquals(316 / 20.0, kml, 0.01); assertEquals(316.0, km, 0.0)
        /* 316 de 300 km medidos: ya manda el real */
        assertEquals(15.8, DondeCargo.kmPorLitro(17.0, cargas), 0.01)
        /* con pocos km, mitad y mitad */
        val poco = listOf(DondeCargo.Carga(0.0, 40.0, true), DondeCargo.Carga(150.0, 10.0, true))
        assertEquals(17.0 * 0.5 + 15.0 * 0.5, DondeCargo.kmPorLitro(17.0, poco), 0.01)
        assertNull(DondeCargo.kmPorLitroReal(listOf(DondeCargo.Carga(0.0, 40.0, true))))
        assertEquals(30.0, DondeCargo.litrosAhora(45.0, 100.0, 355.0, 17.0, 45.0), 0.01)
    }

    @Test fun elMapaSeGuardaYSeLee() {
        val m = DondeCargo.Mapa.desde(mapa.copy(precios = listOf("AR")).aJson())!!
        assertEquals(mapa.puntos.size, m.puntos.size)
        assertEquals(6, m.estaciones.size)
        assertEquals("Los Andes · Copec", m.estaciones[3].titulo)
        assertEquals(listOf("AR"), m.precios)
        assertEquals(190.0, m.kmFrontera, 0.0)
    }

    @Test fun leeLasEstacionesDeOpenStreetMap() {
        val json = """{"elements":[
            {"type":"node","lat":-33.0,"lon":${-68.8 - 95 * km1},"tags":{"amenity":"fuel","brand":"YPF"}},
            {"type":"way","center":{"lat":-33.0005,"lon":${-68.8 - 95 * km1}},"tags":{"amenity":"fuel","name":"YPF Uspallata"}},
            {"type":"node","lat":-33.3,"lon":-69.0,"tags":{"amenity":"fuel","brand":"Shell"}},
            {"type":"node","lat":-33.02,"lon":${-68.8 - 94 * km1},"tags":{"place":"village","name":"Uspallata"}}]}"""
        val (crudas, pueblos) = DondeCargo.leerOsm(json)
        assertEquals(3, crudas.size); assertEquals(1, pueblos.size)
        val e = DondeCargo.armar(crudas, pueblos, puntos, 190.0)
        assertEquals(1, e.size)                                     // la repetida y la lejana (30 km) se van
        assertEquals("Uspallata · YPF", e[0].titulo); assertEquals("AR", e[0].pais)
    }

    @Test fun leeBencinaEnLineaComoVenga() {
        val a = """{"data":[{"razon_social":"Copec","latitud":"-32.83","longitud":"-70.59","combustibles":[
            {"nombre_corto":"93","precio":"1492.0","fecha_actualizacion":"2027-01-02 08:10"},{"nombre_corto":"97","precio":"1560"}]}]}"""
        val b = """[{"ubicacion":{"lat":-32.9,"lng":-71.5},"precios":{"gasolina 93":1479,"gasolina 97":1530}}]"""
        val c = """[{"lat":-32.9,"lon":-71.5,"diesel":1100}]"""
        assertEquals(1492.0, BencinaChile.leer(a).single().precio, 0.0)
        assertEquals("2027-01-02", BencinaChile.leer(a).single().fecha)
        assertEquals(1479.0, BencinaChile.leer(b).single().precio, 0.0)
        assertTrue(BencinaChile.leer(c).isEmpty())
        val conPrecio = DondeCargo.conPrecios(listOf(DondeCargo.Estacion("Copec", -32.8301, -70.5901, 260.0, "CL")), BencinaChile.leer(a), "CL")
        assertEquals(1492.0, conPrecio[0].precio, 0.0)
    }

    @Test fun elPlanEnteroTienePocasParadas() {
        val plan = DondeCargo.planEntero(mapa, 17.0, 45.0, enPesos)
        println(plan.paradas.joinToString("\n") { "${if (it.vuelta) "VUELTA" else "IDA"} ${it.estacion.titulo} ${it.litros} lleno=${it.lleno} llega=${"%.1f".format(it.llegasCon)}" })
        println("destino=${plan.llegasAlDestinoCon} casa=${plan.llegasACasaCon}")
        /* de ida: salís lleno, NO en Potrerillos, sí en Uspallata (lleno) y con eso llegás a Viña */
        assertEquals(listOf("Uspallata · YPF"), plan.ida.map { it.estacion.titulo })
        assertTrue(plan.ida.first().lleno)
        /* de vuelta: lo justo en Chile para cruzar, y a casa llegás con reserva */
        assertTrue(plan.vuelta.isNotEmpty() && plan.vuelta.size <= 2)
        assertTrue(plan.llegasAlDestinoCon > 8)
        assertTrue((plan.llegasACasaCon ?: 0.0) >= 4)
        assertTrue(plan.paradas.size <= 3)
        /* paseando 300 km allá hace falta cargar en Chile, pero siguen siendo pocas paradas y a casa se llega con reserva */
        val mucho = DondeCargo.planEntero(mapa, 17.0, 45.0, enPesos, paseo = 300.0)
        println(mucho.paradas.joinToString(" | ") { "${if (it.vuelta) "V" else "I"} ${it.estacion.titulo} ${it.litros}" })
        assertTrue(mucho.paradas.size <= 4)
        assertTrue((mucho.llegasACasaCon ?: 0.0) >= 4)
    }
}
