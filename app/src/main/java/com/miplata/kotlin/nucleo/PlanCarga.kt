package com.miplata.kotlin.nucleo

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/* ⛽ El plan de carga para cruzar a Chile: salir lleno, llenar en la última estación argentina (Uspallata, a unos 95 km
   del Cristo Redentor), ver si con ese tanque alcanza para ir, pasear allá y volver hasta Uspallata con reserva,
   y si no alcanza, cuántos litros cargar en Chile antes de volver (en Los Andes, que está al pie de la cordillera).
   Subiendo el auto gasta más y bajando menos: la cuenta sigue la altura de la ruta, de ida y de vuelta (Relieve). */
object PlanCarga {
    /** Km entre la última estación argentina y la frontera (Uspallata → Cristo Redentor). */
    const val KM_ULTIMA_AR = 95.0
    /** Km de cordillera del lado de allá (Cristo Redentor → Los Andes). */
    const val KM_CORDILLERA_ALLA = 70.0
    /** Cuánto más gasta en la cordillera por otro paso, del que no se tienen las alturas (15% parejo). */
    const val CORDILLERA = 1.15
    /** Litros que conviene tener siempre de reserva al llegar a la estación de vuelta. */
    const val RESERVA = 8.0
    /** Km de paseo allá (ir y venir dentro del destino), si no se cargó otro. */
    const val PASEO = 100.0
    const val NOTA = "La cuenta ya suma lo que gasta de más subiendo y resta un poco bajando. Se vuelve a Uspallata con ${RESERVA.toInt()} L de reserva."

    /**
     * @param litrosAca litros que se cargan en Argentina (salir lleno + Uspallata + Uspallata a la vuelta).
     * @param litrosAlla litros que hay que cargar en Chile (0 = con el tanque de Uspallata alcanza).
     * @param hastaUltima litros de casa a Uspallata, de ida (en subida): lo que se llena ahí.
     * @param desdeUltima litros que se gastan desde Uspallata hasta volver a Uspallata (con paseo, sin reserva).
     */
    data class Plan(val litrosAca: Double, val litrosAlla: Double, val desdeUltima: Double, val tanque: Double, val kmPaseo: Double,
                    val ultimaEstacion: String, val hastaUltima: Double = 0.0,
                    /** Litros de Uspallata a casa, bajando: a la vuelta alcanza con cargar eso, porque se llega ahí con la reserva. */
                    val aCasa: Double = 0.0) {
        val alcanza: Boolean get() = litrosAlla <= 0.0
        val litros: Double get() = litrosAca + litrosAlla
    }

    /** null = faltan datos (km, rendimiento o tanque) o el viaje no cruza la frontera. */
    fun calcular(kmIda: Double, kmAr: Double, kmPorLitro: Double, tanque: Double, idaYVuelta: Boolean,
                 kmPaseo: Double = PASEO, ultimaEstacion: String = "Uspallata"): Plan? {
        if (kmIda <= 0 || kmAr <= 0 || kmAr >= kmIda || kmPorLitro <= 0 || tanque <= 0) return null
        val kmAlla = kmIda - kmAr
        val usp = -min(KM_ULTIMA_AR, kmAr)
        fun l(de: Double, a: Double) = Relieve.planos(de, a) / kmPorLitro
        val llanoIda = l(-kmAr, usp)
        val llanoVuelta = if (idaYVuelta) l(usp, -kmAr) else 0.0
        /* desde que llenás en Uspallata hasta que volvés a Uspallata (o hasta el destino, si es solo ida) */
        val desdeUltima = l(usp, kmAlla) + kmPaseo / kmPorLitro + (if (idaYVuelta) l(kmAlla, usp) else 0.0)
        val cargarAlla = ceil(max(0.0, desdeUltima + RESERVA - tanque))
        val total = llanoIda + llanoVuelta + desdeUltima
        return Plan(total - cargarAlla, cargarAlla, desdeUltima, tanque, kmPaseo, ultimaEstacion, llanoIda, llanoVuelta)
    }
}
