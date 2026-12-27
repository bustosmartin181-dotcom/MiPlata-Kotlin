package com.miplata.kotlin.nucleo

import kotlin.math.max
import kotlin.math.min

/* ⛰️ Consumo variable según la subida, para el cruce por el Cristo Redentor (Mendoza ↔ Los Andes ↔ la costa).
   No hace falta tocar nada: con el km de la ruta (GPS) se sabe la altura, y con la altura si se sube o se baja.
   Todo se cuenta en "km planos": los km de llano que gastarían la misma nafta. Subir 1 km al 5% gasta como 2 km de llano;
   bajarlo, como 0,7. Así el km/l que carga la persona es siempre el del llano, y el sentido (ida o vuelta) sale solo.

   Cuánto más o menos gasta por cada 1% de pendiente: medido en autos nafteros por el NREL de EE.UU. (sedán, afdc.energy.gov/data/10601:
   +18% al 1%, +36% al 2%, +74% al 4%, +90% al 5%; bajando −7% al 1%, −22% al 3%, −31% al 5%). Se redondea para el lado de gastar de más.
   Las alturas: Dirección Meteorológica de Chile (Libertadores, Río Blanco, Los Andes, Llay Llay), meteoblue (Uspallata, Punta de Vacas),
   Wikipedia (Potrerillos, Puente del Inca, Portillo) y PJAMM (boca del túnel). La distancia: los mojones de la Ruta 7 y la Ruta 60. */
object Relieve {
    /** Cuánto más gasta por cada 1% de subida. */
    const val SUBIDA = 0.20
    /** Cuánto menos gasta por cada 1% de bajada, y lo mínimo que gasta bajando (el motor nunca gasta cero). */
    const val BAJADA = 0.07
    const val MINIMO_BAJANDO = 0.70

    /** (km desde la frontera, altura en metros). Negativo = del lado argentino. */
    val CRISTO_REDENTOR: List<Pair<Double, Double>> = listOf(
        -200.0 to 900.0,      // el llano, antes de Luján de Cuyo
        -138.0 to 1_380.0,    // Potrerillos
        -95.0 to 1_930.0,     // Uspallata
        -33.0 to 2_374.0,     // Punta de Vacas
        -17.0 to 2_720.0,     // Puente del Inca
        0.0 to 3_190.0,       // el túnel
        5.0 to 2_955.0,       // Los Libertadores (la aduana)
        9.0 to 2_880.0,       // Portillo
        18.0 to 2_250.0,      // Juncal, abajo de los Caracoles
        36.0 to 1_420.0,      // Río Blanco
        70.0 to 820.0,        // Los Andes
        105.0 to 386.0,       // Llay Llay
        190.0 to 10.0)        // la costa

    /** La altura a [x] km de la frontera. */
    fun altura(x: Double): Double {
        val t = CRISTO_REDENTOR
        if (x <= t.first().first) return t.first().second
        if (x >= t.last().first) return t.last().second
        val i = t.indexOfFirst { it.first >= x }
        val (x0, h0) = t[i - 1]; val (x1, h1) = t[i]
        return h0 + (h1 - h0) * (x - x0) / (x1 - x0)
    }

    /** Cuántas veces lo del llano gasta con esa pendiente (en %; negativa = bajada). */
    fun factor(pendiente: Double): Double =
        if (pendiente >= 0) 1 + SUBIDA * pendiente else max(MINIMO_BAJANDO, 1 + BAJADA * pendiente)

    /** Los km planos entre [a] y [b] (km desde la frontera). El orden importa: de [a] hacia [b]. */
    fun planos(a: Double, b: Double): Double {
        val lo = min(a, b); val hi = max(a, b)
        val cortes = listOf(lo) + CRISTO_REDENTOR.map { it.first }.filter { it > lo && it < hi } + hi
        return cortes.zipWithNext().sumOf { (x, y) ->
            val km = y - x
            if (km <= 0) 0.0 else {
                val sube = (altura(y) - altura(x)) * (if (b >= a) 1 else -1)
                km * factor(sube / (km * 10))
            }
        }
    }
}
