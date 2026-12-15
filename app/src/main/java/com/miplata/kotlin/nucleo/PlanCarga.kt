package com.miplata.kotlin.nucleo

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/* ⛽ El plan de carga para cruzar a Chile: salir lleno, llenar en la última estación argentina (Uspallata, a unos 95 km
   del Cristo Redentor), ver si con ese tanque alcanza para ir, pasear allá y volver hasta Uspallata con reserva,
   y si no alcanza, cuántos litros cargar en Chile antes de volver (en Los Andes, que está al pie de la cordillera).
   En la cordillera el auto gasta más (subida y altura): se cuenta un 15% de más en ese tramo, de los dos lados. */
object PlanCarga {
    /** Km entre la última estación argentina y la frontera (Uspallata → Cristo Redentor). */
    const val KM_ULTIMA_AR = 95.0
    /** Km de cordillera del lado de allá (Cristo Redentor → Los Andes). */
    const val KM_CORDILLERA_ALLA = 70.0
    /** Cuánto más gasta en la cordillera (15%). */
    const val CORDILLERA = 1.15
    /** Litros que conviene tener siempre de reserva al llegar a la estación de vuelta. */
    const val RESERVA = 8.0
    /** Km de paseo allá (ir y venir dentro del destino), si no se cargó otro. */
    const val PASEO = 100.0
    const val NOTA = "En la cordillera se cuenta un 15% más de gasto. Se vuelve a Uspallata con ${RESERVA.toInt()} L de reserva."

    /**
     * @param litrosAca litros que se cargan en Argentina (salir lleno + Uspallata + Uspallata a la vuelta).
     * @param litrosAlla litros que hay que cargar en Chile (0 = con el tanque de Uspallata alcanza).
     * @param desdeUltima litros que se gastan desde Uspallata hasta volver a Uspallata (con paseo, sin reserva).
     */
    data class Plan(val litrosAca: Double, val litrosAlla: Double, val desdeUltima: Double, val tanque: Double, val kmPaseo: Double,
                    val ultimaEstacion: String) {
        val alcanza: Boolean get() = litrosAlla <= 0.0
        val litros: Double get() = litrosAca + litrosAlla
    }

    /** null = faltan datos (km, rendimiento o tanque) o el viaje no cruza la frontera. */
    fun calcular(kmIda: Double, kmAr: Double, kmPorLitro: Double, tanque: Double, idaYVuelta: Boolean,
                 kmPaseo: Double = PASEO, ultimaEstacion: String = "Uspallata"): Plan? {
        if (kmIda <= 0 || kmAr <= 0 || kmAr >= kmIda || kmPorLitro <= 0 || tanque <= 0) return null
        val kmAlla = kmIda - kmAr
        val montAr = min(KM_ULTIMA_AR, kmAr)
        val montAlla = min(KM_CORDILLERA_ALLA, kmAlla)
        fun l(km: Double, f: Double = 1.0) = km * f / kmPorLitro
        /* de ida: llano hasta Uspallata, cordillera hasta la frontera, cordillera allá y llano hasta el destino */
        val llanoAr = l(kmAr - montAr); val cordAr = l(montAr, CORDILLERA)
        val unaVueltaAlla = l(montAlla, CORDILLERA) + l(kmAlla - montAlla)
        val vueltas = if (idaYVuelta) 2.0 else 1.0
        val allaTotal = unaVueltaAlla * vueltas + l(kmPaseo)
        /* desde que llenás en Uspallata hasta que volvés a Uspallata (o hasta el destino, si es solo ida) */
        val desdeUltima = cordAr * vueltas + allaTotal
        val cargarAlla = ceil(max(0.0, desdeUltima + RESERVA - tanque))
        val total = llanoAr * vueltas + desdeUltima
        return Plan(total - cargarAlla, cargarAlla, desdeUltima, tanque, kmPaseo, ultimaEstacion)
    }
}
