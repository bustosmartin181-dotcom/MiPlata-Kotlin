package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class PlanCargaTest {
    /* el viaje de Martín: Perdriel → Concón, 367 km de ida (188 en Argentina), 17 km/l, tanque de 45 L */
    @Test fun concónConTanqueDe45() {
        val p = PlanCarga.calcular(367.0, 188.0, 17.0, 45.0, idaYVuelta = true)!!
        /* desde Uspallata: subir al túnel, bajar a la costa, 100 de paseo, subir de nuevo y bajar a Uspallata ≈ 41,6 L */
        assertEquals(41.6, p.desdeUltima, 0.1)
        assertEquals(5.0, p.litrosAlla, 0.0)                    // 41,6 + 8 de reserva = 49,6 > 45: cargar 5 L allá
        assertFalse(p.alcanza)
        assertEquals(53.4, p.litros, 0.3)
        assertNotNull(PlanCarga.calcular(367.0, 188.0, 17.0, 60.0, true)?.takeIf { it.alcanza })
        assertNull(PlanCarga.calcular(367.0, 188.0, 17.0, 0.0, true))   // sin tanque, no hay plan
    }

    @Test fun conPlanLaBencinaVaEnEfectivoYSaleEnElInforme() {
        val v = Vacaciones(dias = 5, fuera = true, moneda = "CLP", cambio = 1.6, dolar = 1650.0, conTarjeta = true,
            destino = "Concón", destLat = -32.92, destLon = -71.52,
            rubros = listOf(Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 367.0, kmPorLitro = 17.0, precioLitro = 2180.0,
                idaYVuelta = true, kmAr = 188.0, frontera = "Cristo Redentor", precioAfuera = 1590.0, tanque = 45.0)),
                Rubro("Comida (por día)", 50_000.0, true, extranjera = true)))
        assertEquals(5.0, v.litrosAfuera, 0.0)
        assertEquals(Math.round(5 * 1590 * 1.6).toDouble(), v.naftaAfuera, 1.0)          // sin el 30%: CLP comprados en efectivo
        val ef = InformeViaje.efectivo(v, pesosAca = 1.75)!!
        val clp = PeajesRuta.suma(v.peajesDelCamino!!, "CLP", true)
        assertEquals(5 * 1590.0 + clp, ef.alla, 1.0)                                       // bencina + peajes de Chile
        assertEquals(Math.ceil((5 * 1590.0 + clp) * 1.75 / 1000) * 1000, ef.pesosParaComprarAlla, 0.0)
        assertEquals(v.naftaAca + 1_900, ef.pesos, 1.0)                                    // nafta + Las Cuevas
        val t = InformeViaje.texto(v, "2026-12-15", "Mis vacaciones", 1.75)
        assertTrue(t, t.contains("Uspallata")); assertTrue(t.contains("Plata para separar")); assertTrue(t.endsWith("Mis vacaciones 📱"))
    }
}
