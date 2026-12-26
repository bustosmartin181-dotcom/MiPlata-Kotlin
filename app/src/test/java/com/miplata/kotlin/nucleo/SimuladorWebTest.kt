package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class SimuladorWebTest {
    @Test fun llevaLaSalidaElAutoYElCambio() {
        val v = Vacaciones(desde = "Luján de Cuyo, Mendoza", desdeLat = -33.03, desdeLon = -68.87,
            rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(kmPorLitro = 17.0, precioLitro = 2_176.0))))
        val l = SimuladorWeb.link(v, Divisas.Cotizaciones(mapOf("USD" to 1_655.0, "CLP" to 1.63), "2026-12-26"), "oscuro")
        assertEquals(SimuladorWeb.PAGINA + "#app=1&n=Luj%C3%A1n%20de%20Cuyo%2C%20Mendoza&la=-33.03&lo=-68.87&kml=17.0&litro=2176.0" +
            "&usd=1655.0&CLP=1.63&f=2026-12-26&tema=oscuro", l)
    }

    @Test fun sinDatosAbreIgualYNoMandaLaPlataNiElDestino() {
        assertEquals(SimuladorWeb.PAGINA + "#app=1", SimuladorWeb.link(Vacaciones(rubros = emptyList()), null))
        val l = SimuladorWeb.link(Vacaciones(destino = "Viña del Mar", presupuesto = 1_200_000.0, compartido = "K7Q4M2", rubros = emptyList()), null)
        assertFalse("Vi" in l || "1200000" in l || "K7Q4M2" in l)
    }
}
