package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class ViajeJsonTest {
    private val v = Vacaciones(dias = 5, destino = "Concón, Valparaíso, Chile", desde = "Perdriel", fechaIda = "2027-01-03",
        moneda = "CLP", cambio = 1.5, dolar = 1450.0, fuera = true, destLat = -32.93, destLon = -71.52,
        rubros = listOf(
            Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 420.0, kmPorLitro = 17.0, precioLitro = 2150.0, kmAr = 210.0, precioAfuera = 1590.0, tanque = 45.0)),
            Rubro("Comida", 40000.0, true, extranjera = true),
            Rubro("Excursiones", 50.0, false, moneda = "USD")))

    private fun bien(r: ViajeJson.Resultado) = (r as? ViajeJson.Resultado.Bien) ?: error("Esperaba Bien y vino $r")

    @Test fun idaYVueltaSinCambiosNoCambiaNada() {
        val r = bien(ViajeJson.importar(v, ViajeJson.paraGemini(v)))
        assertEquals(v, r.viaje)
        assertTrue(r.cambios.isEmpty())
    }

    @Test fun leeLaRespuestaDeGeminiEntreComillasYActualizaPrecios() {
        val json = ViajeJson.paraGemini(v).substringAfter("\n\n")
            .replace("\"dolarOficialVenta\": 1450.0", "\"dolarOficialVenta\": 1495")
            .replace("\"precioLitroArgentina\": 2150.0", "\"precioLitroArgentina\": \"2.230\"")
            .replace("\"monto\": 40000.0", "\"monto\": 45000")
            .replace("\"notasGemini\": \"\"", "\"notasGemini\": \"Dólar del BNA de hoy\"")
        val r = bien(ViajeJson.importar(v, "Acá tenés:\n```json\n$json\n```"))
        assertEquals(1495.0, r.viaje.dolar, 0.0)
        assertEquals(2230.0, r.viaje.viaje!!.precioLitro, 0.0)
        assertEquals(45000.0, r.viaje.rubros.first { it.n == "Comida" }.monto, 0.0)
        assertTrue(r.viaje.rubros.first { it.n == "Comida" }.extranjera)
        assertEquals(420.0, r.viaje.viaje!!.kmIda, 0.0)   // los km no se tocan
        assertEquals("Dólar del BNA de hoy", r.notas)
        assertEquals(3, r.cambios.size)
        assertTrue(r.cambios.any { it.contains("1.450 → 1.495") })
    }

    @Test fun gastoNuevoEnLaMonedaDeAllaSeAgrega() {
        val json = ViajeJson.paraGemini(v).replace("\"gastos\": [", "\"gastos\": [ {\"nombre\": \"Estacionamiento\", \"monto\": 8000, \"porDia\": true, \"moneda\": \"CLP\"},")
        val r = bien(ViajeJson.importar(v, json))
        val e = r.viaje.rubros.first { it.n == "Estacionamiento" }
        assertTrue(e.extranjera); assertTrue(e.porDia); assertEquals("", e.moneda)
        assertTrue(r.cambios.any { it.startsWith("➕ Estacionamiento") })
    }

    @Test fun jsonRotoNoRompeNada() {
        assertTrue(ViajeJson.importar(v, "No pude buscar los precios, perdón") is ViajeJson.Resultado.Mal)
        assertTrue(ViajeJson.importar(v, "{ \"dolarOficialVenta\": 1500, ") is ViajeJson.Resultado.Mal)
        assertTrue(ViajeJson.importar(v, "{\"hola\": 1}") is ViajeJson.Resultado.Mal)
    }

    @Test fun otroDestinoSeRechaza() {
        val json = ViajeJson.paraGemini(v).replace("Concón, Valparaíso, Chile", "Mar del Plata")
        val r = ViajeJson.importar(v, json)
        assertTrue(r is ViajeJson.Resultado.Mal)
    }

    @Test fun valoresDisparatadosSeIgnoran() {
        val json = ViajeJson.paraGemini(v).replace("\"dolarOficialVenta\": 1450.0", "\"dolarOficialVenta\": -3")
            .replace("\"kmPorLitro\": 17.0", "\"kmPorLitro\": 0")
        val r = bien(ViajeJson.importar(v, json))
        assertEquals(1450.0, r.viaje.dolar, 0.0)
        assertEquals(17.0, r.viaje.viaje!!.kmPorLitro, 0.0)
    }

    @Test fun gemini_corrigeUnPeajeYLaCasaDeCambio() {
        assertTrue(v.peajesDelCamino!!.any { it.nombre == "Panquehue" })
        val json = ViajeJson.paraGemini(v, ViajeJson.Extras(porDolarAlla = 900.0, pesosAca = 1.62))
        assertTrue(json.contains("\"peajes\""))
        val nuevo = json.replace(Regex("(\"nombre\": \"Panquehue\",[^}]*\"tarifa\": )2400.0"), "$12300")
            .replace("\"monedaAllaPorDolarEnCasaDeCambioAlla\": 900.0", "\"monedaAllaPorDolarEnCasaDeCambioAlla\": 920")
        val r = bien(ViajeJson.importar(v, nuevo, ViajeJson.Extras(900.0, 1.62)))
        assertEquals(2300.0, r.viaje.peajesDelCamino!!.first { it.nombre == "Panquehue" }.monto, 0.0)
        assertEquals(mapOf("Panquehue" to 2300.0), r.viaje.tarifas)
        assertEquals(920.0, r.extras.porDolarAlla, 0.0); assertEquals(1.62, r.extras.pesosAca, 0.0)
        assertTrue(r.cambios.any { it.startsWith("🛣️ Panquehue: 2.400 → 2.300") })
        /* se guarda y se vuelve a leer */
        assertEquals(r.viaje.tarifas, Vacaciones.desde(kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to r.viaje.aJson()))).tarifas)
        /* volver al precio de la app borra la corrección */
        val atras = bien(ViajeJson.importar(r.viaje, ViajeJson.paraGemini(r.viaje).replace("2300.0", "2400")))
        assertTrue(atras.viaje.tarifas.isEmpty())
    }

    @Test fun gemini_corrigeLaGuiaYLaComida() {
        val json = ViajeJson.paraGemini(v)
        assertTrue(json.contains("cocina"))
        val nuevo = json.replace("\"comidaPorDia\": 52500.0", "\"comidaPorDia\": 30000")
            .replace("\"imprevistosPorciento\": 10", "\"imprevistosPorciento\": 5")
        val r = bien(ViajeJson.importar(v, nuevo))
        assertEquals(30000.0, r.viaje.guiaGastos.first { it.nombre == "Normal" }.comida, 0.0)
        assertEquals("CLP", r.viaje.guiaMoneda); assertEquals(5, r.viaje.imprevistos)
        assertTrue(r.cambios.any { it.contains("Normal, comida por día: 52.500 → 30.000 CLP") })
        val leido = Vacaciones.desde(kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to r.viaje.aJson())))
        assertEquals(r.viaje.guiaGastos, leido.guiaGastos)
        /* sin corregir, la guía es la de la app */
        assertEquals(GuiaGastos.para("CLP", v.destino), v.guiaGastos)
    }
}
