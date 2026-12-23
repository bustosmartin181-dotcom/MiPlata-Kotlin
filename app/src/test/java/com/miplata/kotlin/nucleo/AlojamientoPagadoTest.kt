package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test

/** ✅ El alojamiento pagado antes de salir: US$ 217 por 5 noches en Viña, de los dólares del viaje. */
class AlojamientoPagadoTest {
    private val v = Vacaciones(
        dias = 5, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1500.0, conTarjeta = false,
        destino = "Viña del Mar, Valparaíso, Chile", desde = "Luján de Cuyo, Mendoza", fechaIda = "2027-01-04", destLat = -33.02, destLon = -71.55,
        rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 380.0, kmPorLitro = 14.0, precioLitro = 2187.0, idaYVuelta = true,
            kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1486.0, tanque = 45.0)),
            Rubro("Alojamiento (por noche)", Vacaciones.porNoche(217.0, 5), true, moneda = "USD"),
            Rubro("Comida (por día)", 40_000.0, true, extranjera = true)), imprevistos = 10)
    private val pagado = v.copy(alojPagado = true)

    @Test fun elTotalDelViajeNoCambia() {
        assertEquals(217.0, v.alojTotal, 0.0)
        assertEquals(v.total, pagado.total, 0.0)
        assertEquals(PlataLibre.calcular(v, 1_200_000.0), PlataLibre.calcular(pagado, 1_200_000.0))
        assertTrue(pagado.desglose().first { it.nombre == "Alojamiento" }.detalle.contains("ya pagado"))
    }

    @Test fun yaNoHayQueLlevarEsosDolares() {
        assertEquals(217.0, InformeViaje.dolaresParaAfuera(v)!! - InformeViaje.dolaresParaAfuera(pagado)!!, 0.01)
        val antes = SalirCon.calcular(v, alojEnAlla = false, allaPorDolar = 995.0)!!
        /* aunque haya quedado elegido "en chilenos": lo pagado no va a ningún sobre */
        listOf(false, true).forEach { enAlla ->
            val s = SalirCon.calcular(pagado, alojEnAlla = enAlla, allaPorDolar = 995.0)!!
            assertEquals(217.0, antes.dolaresTotal - s.dolaresTotal, 0.01)
            assertEquals(antes.allaIda, s.allaIda, 0.0)
            assertNull(s.alojDolares)
        }
    }

    @Test fun conTarjetaLoPagadoNoLlevaEl30() {
        val t = v.copy(conTarjeta = true)
        assertEquals(217 * 1500.0 * 1.3, t.totalRubro(t.alojamiento!!), 0.01)
        assertEquals(217 * 1500.0, t.copy(alojPagado = true).let { it.totalRubro(it.alojamiento!!) }, 0.01)
    }

    @Test fun deCuatrocientosDolaresQuedan183() {
        val compra = listOf(EnElCamino.Cambio("ARS", 640_000.0, "USD", 400.0))
        val r = LoQueQueda.calcular(mapOf("ARS" to 1_200_000.0), listOf("USD" to 217.0), compra, dolarHoy = 1500.0)
        assertEquals(183.0, r.monedas.first { it.codigo == "USD" }.queda, 0.01)
        assertEquals(560_000.0 + 183 * 1600.0, r.totalPesos, 0.01)
        assertTrue(LoQueQueda.descuentaAlojamiento(mapOf("ARS" to 1_200_000.0), "USD"))
        /* si cargaron a mano que salen con 183 dólares, el alojamiento ya no está ahí */
        assertFalse(LoQueQueda.descuentaAlojamiento(mapOf("ARS" to 300_000.0, "USD" to 183.0), "USD"))
    }

    @Test fun planContraRealEnSuRenglon() {
        val r = EnElCamino.comparar(pagado, listOf(EnElCamino.ALOJAMIENTO to 217 * 1500.0)).first { it.clave == "aloj" }
        assertEquals(r.plan, r.real, 1.0)
    }

    @Test fun seGuardaYSeMandaPorWhatsApp() {
        val x = Vacaciones.desde(JsonObject(mapOf(Vacaciones.CLAVE to pagado.copy(alojDir = "Av. Siempreviva 742").aJson())))
        assertTrue(x.alojPagado); assertEquals("Av. Siempreviva 742", x.alojDir)
        assertFalse(Vacaciones.desde(JsonObject(mapOf(Vacaciones.CLAVE to v.aJson()))).alojPagado)
        val t = InformeViaje.texto(x, "2026-12-23")
        assertTrue(t.contains("Ya está pagado")); assertTrue(t.contains("Av. Siempreviva 742"))
    }
}
