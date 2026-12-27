package com.miplata.kotlin.nucleo

import com.miplata.kotlin.nucleo.DondeCargo.Carga
import com.miplata.kotlin.nucleo.DondeCargo.Marca
import org.junit.Assert.*
import org.junit.Test

/* El viaje de Martin: Perdriel (km 0) → frontera (km 190) → Viña (km 380), Duna a 14 km/l en llano y tanque de 45 L. */
class RelieveTest {
    private val gr = 1 / (111.32 * Math.cos(Math.toRadians(32.8226)))
    private fun lon(km: Double) = -70.0717 - (km - 190) * gr
    private fun est(n: String, lugar: String, km: Double, pais: String) = DondeCargo.Estacion(n, -32.8226, lon(km), km, pais, lugar = lugar)
    private val m = DondeCargo.Mapa((0..380).map { -32.8226 to lon(it.toDouble()) }, 190.0, listOf(
        est("YPF", "Luján", 10.0, "AR"), est("YPF", "Potrerillos", 52.0, "AR"), est("YPF", "Uspallata", 95.0, "AR"),
        est("Copec", "Los Andes", 260.0, "CL"), est("Shell", "Llay Llay", 295.0, "CL"), est("Copec", "Viña", 375.0, "CL")), "Perdriel", "Viña")
    private val enPesos: (DondeCargo.Estacion) -> Double = { if (it.pais == "AR") 2150.0 else 1490.0 * 1.61 }
    private fun kml(a: Double, b: Double) = Math.abs(b - a) / m.litros(a, b, 14.0)

    @Test fun lasAlturasYLosFactores() {
        assertTrue(m.conRelieve)
        assertEquals(3_190.0, Relieve.altura(0.0), 0.0)
        assertEquals(1_930.0, Relieve.altura(-95.0), 0.0)
        assertEquals(900.0, Relieve.altura(-900.0), 0.0); assertEquals(10.0, Relieve.altura(900.0), 0.0)
        assertEquals(1.0, Relieve.factor(0.0), 0.0); assertEquals(2.0, Relieve.factor(5.0), 1e-9)
        assertEquals(0.70, Relieve.factor(-7.0), 0.0)
        /* nunca por debajo de lo que midió el NREL en un sedán (salvo redondeo) */
        listOf(-5 to .69, -4 to .738, -3 to .779, -2 to .822, 1 to 1.18, 2 to 1.36, 3 to 1.567, 4 to 1.741, 5 to 1.903)
            .forEach { (g, f) -> assertTrue("$g%", Relieve.factor(g.toDouble()) >= f - 0.02) }
    }

    @Test fun losCaracolesSubiendoYBajando() {
        val sube = kml(208.0, 199.0); val baja = kml(199.0, 208.0)     // la ruta: Juncal ↔ Portillo
        println("Caracoles: sube ${"%.1f".format(sube)} km/l, baja ${"%.1f".format(baja)}")
        println("tramos (km/l): casa→Usp ${kml(0.0, 95.0)}, Usp→túnel ${kml(95.0, 190.0)}, túnel→LosAndes ${kml(190.0, 260.0)}, " +
            "LosAndes→túnel ${kml(260.0, 190.0)}, túnel→Usp ${kml(190.0, 95.0)}, Usp→casa ${kml(95.0, 0.0)}, Viña→LosAndes ${kml(380.0, 260.0)}")
        assertTrue(sube < 6.5); assertEquals(20.0, baja, 0.01)
        assertTrue(kml(260.0, 190.0) < 9)                          // la trepada fuerte es a la vuelta
        /* partir el tramo no cambia la cuenta, y el viaje entero gasta más que con el 15% parejo de antes */
        assertEquals(m.planos(20.0, 350.0), m.planos(20.0, 201.3) + m.planos(201.3, 350.0), 1e-6)
        assertTrue(m.planos(0.0, 380.0) + m.planos(380.0, 0.0) > 760 + 330 * 0.15 + 10)
    }

    @Test fun elPlanDeMartin() {
        val plan = DondeCargo.planEntero(m, 14.0, 45.0, enPesos, paseo = 50.0)
        println(plan.paradas.joinToString("\n") { "${if (it.vuelta) "VUELTA" else "IDA"} ${it.estacion.titulo} ${it.litros} lleno=${it.lleno} llega=${"%.1f".format(it.llegasCon)}" } +
            "\nViña=${plan.llegasAlDestinoCon} casa=${plan.llegasACasaCon}")
        assertEquals(listOf("Uspallata · YPF"), plan.ida.map { it.estacion.titulo }); assertTrue(plan.ida.first().lleno)
        /* de vuelta, a cada estación se llega con lo mínimo o más, y a Uspallata con la reserva */
        assertTrue(plan.paradas.all { it.llegasCon >= DondeCargo.MINIMO })
        plan.vuelta.firstOrNull { it.estacion.lugar == "Uspallata" }?.let { assertTrue(it.llegasCon >= DondeCargo.RESERVA - 0.01) }
        assertTrue(plan.llegasACasaCon!! >= DondeCargo.RESERVA - 0.01)
        val p = PlanCarga.calcular(380.0, 190.0, 14.0, 45.0, true, kmPaseo = 50.0)!!
        println("plan de plata: $p")
        assertEquals(m.litros(0.0, 95.0, 14.0), p.hastaUltima, 1e-6)
        assertEquals((m.planos(95.0, 380.0) + 50 + m.planos(380.0, 95.0)) / 14, p.desdeUltima, 0.2)
    }

    @Test fun elTanqueBajaSoloSegunDondeEsta() {
        /* llenó en Uspallata; va por el túnel. Con o sin el GPS contando, da lo mismo: alcanza con saber dónde está */
        val usp = Marca(100.0, 95.0, true)
        val conGps = DondeCargo.kmPlanos(m, usp, Marca(195.0, 190.0, true))
        assertEquals(m.planos(95.0, 190.0), conGps, 1e-6)
        assertEquals(conGps, DondeCargo.kmPlanos(m, usp, Marca(100.0, 190.0, true)), 1e-6)
        assertTrue(DondeCargo.litrosAhora(45.0, conGps, 14.0, 45.0) < 45 - 95 / 14.0)
        /* un desvío de 10 km se suma como llano */
        assertEquals(conGps + 10, DondeCargo.kmPlanos(m, usp, Marca(205.0, 190.0, true)), 1e-6)
        /* a la vuelta: si no se midió allá, cuenta el paseo previsto; si se midió, lo medido */
        val t = m.total; val ruta = (t - 95) + (t - 260); val planos = m.planos(95.0, t) + m.planos(t, 260.0)
        assertEquals(planos + 50, DondeCargo.kmPlanos(m, usp, Marca(385.0, 260.0, false), 50.0), 1e-6)
        assertEquals(planos + 12, DondeCargo.kmPlanos(m, usp, Marca(100.0 + ruta + 12, 260.0, false), 50.0), 1e-6)
        /* sin mapa o sin lugar: los km del GPS, como antes */
        assertEquals(95.0, DondeCargo.kmPlanos(null, usp, Marca(195.0, 190.0, true)), 0.0)
        assertEquals(95.0, DondeCargo.kmPlanos(m, Marca(100.0), Marca(195.0, 190.0, true)), 0.0)
    }

    @Test fun medirSubiendoNoHaceGastadorAlAuto() {
        /* un auto de 14 en llano: de casa a Uspallata le entran los litros de la subida. Tiene que dar 14, no 11 */
        val l = m.litros(0.0, 95.0, 14.0)
        val cargas = listOf(Carga(0.0, 40.0, true, 0.0), Carga(95.0, l, true, 95.0))
        val planos = { a: Carga, b: Carga -> DondeCargo.kmPlanos(m, a.marca, b.marca) }
        assertEquals(14.0, DondeCargo.kmPorLitroReal(cargas, planos)!!.first, 1e-6)
        assertEquals(14.0, DondeCargo.kmPorLitro(14.0, cargas, planos), 1e-6)
        assertTrue(DondeCargo.kmPorLitroReal(cargas)!!.first < 12)
    }

    @Test fun otroPasoSigueConEl15ParejoYSinPasoEsLlano() {
        val otro = m.copy(puntos = (0..380).map { -40.7 to -71.0 - it * gr })
        assertFalse(otro.conRelieve)
        assertEquals(165 * 1.15, otro.planos(260.0, 95.0), 1e-6)
        assertEquals(165.0, m.copy(kmFrontera = 0.0).planos(260.0, 95.0), 1e-6)
    }
}
