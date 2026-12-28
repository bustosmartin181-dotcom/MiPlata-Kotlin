package com.miplata.kotlin.nucleo

/* 🚗 Por qué parte del viaje van: con el lugar que da el GPS (anda sin señal de internet) se sabe en qué km del camino
   están y entre qué dos paradas del dibujo. Usa el camino guardado al medir; si no se guardó, une las paradas con líneas. */
class Avance private constructor(private val camino: List<Pair<Double, Double>>, private val acum: DoubleArray, private val escala: Double,
                                 /** En qué km queda cada parada, en el orden en que pasan. */ val kms: List<Double>) {
    val total: Double get() = (acum.lastOrNull() ?: 0.0) * escala

    /** @param indice entre qué paradas: 2,5 = a mitad de camino entre la tercera y la cuarta. [lejos] = a cuántos km del camino están.
        [proxima] = la parada que viene (null = ya llegaron), a [faltan] km. */
    data class Lugar(val indice: Double, val km: Double, val lejos: Double, val proxima: Int?, val faltan: Double)

    private fun ubicar(lat: Double, lon: Double, vuelta: Boolean): Pair<Double, Double> {
        val (km, d) = proyectar(camino, acum, lat, lon)
        return (if (vuelta) acum.last() - km else km) * escala to d
    }
    private var deVuelta = false

    fun donde(lat: Double, lon: Double): Lugar { val (km, d) = ubicar(lat, lon, deVuelta); return enKm(km, d) }

    /** Lo mismo para un km cualquiera del camino (para el ensayo). */
    fun enKm(km: Double, lejos: Double = 0.0): Lugar {
        val i = kms.indexOfLast { it <= km + LLEGO }.coerceAtLeast(0)
        if (i >= kms.lastIndex) return Lugar(kms.lastIndex.toDouble(), km, lejos, null, 0.0)
        val largo = kms[i + 1] - kms[i]
        return Lugar(i + if (largo > 0) ((km - kms[i]) / largo).coerceIn(0.0, 1.0) else 0.0, km, lejos, i + 1, (kms[i + 1] - km).coerceAtLeast(0.0))
    }

    companion object {
        /** A menos de esto de una parada, están ahí. */
        private const val LLEGO = 0.2
        /** Más lejos que esto del camino no están viajando (o van por otro lado). */
        const val EN_CAMINO = 30.0

        /**
         * @param paradas dónde queda cada una (null = no se sabe: va repartida entre las vecinas). La primera y la última hacen falta si no hay [camino].
         * @param camino el camino de la IDA guardado al medir (vacío = se unen las paradas).
         * @param kmMedidos los km de la ruta, para que la suma dé lo mismo que muestra la pantalla (0 = no se midió).
         */
        fun de(paradas: List<Pair<Double, Double>?>, camino: List<Pair<Double, Double>>, vuelta: Boolean, kmMedidos: Double = 0.0): Avance? {
            if (paradas.size < 2) return null
            val puntos = if (camino.size >= 2) camino else paradas.filterNotNull().let { if (vuelta) it.reversed() else it }.distinct()
            if (puntos.size < 2) return null
            val acum = ViajeRuta.acumulado(puntos)
            val largo = acum.last(); if (largo <= 0) return null
            val escala = if (kmMedidos > 0) kmMedidos / largo else 1.0
            val total = largo * escala
            val a = Avance(puntos, acum, escala, emptyList()).also { it.deVuelta = vuelta }
            /* la primera es la salida y la última la llegada; las del medio, donde caen en el camino, siempre para adelante */
            val sabidos = paradas.mapIndexed { i, p -> when (i) { 0 -> 0.0; paradas.lastIndex -> total; else -> p?.let { a.ubicar(it.first, it.second, vuelta).takeIf { u -> u.second < EN_CAMINO }?.first } } }
            var antes = 0.0
            val firmes = sabidos.map { k -> k?.coerceIn(antes, total)?.also { antes = it } }
            val kms = firmes.mapIndexed { i, k -> k ?: run {
                val x = (i downTo 0).first { firmes[it] != null }; val y = (i..firmes.lastIndex).first { firmes[it] != null }
                firmes[x]!! + (firmes[y]!! - firmes[x]!!) * (i - x) / (y - x) } }
            return Avance(puntos, acum, escala, kms).also { it.deVuelta = vuelta }
        }

        /** El punto del camino más cercano: (km desde el principio, a cuántos km queda). */
        internal fun proyectar(puntos: List<Pair<Double, Double>>, acum: DoubleArray, lat: Double, lon: Double): Pair<Double, Double> {
            val kx = 111.32 * Math.cos(Math.toRadians(lat)); val ky = 110.95
            var mejor = 0.0; var dist = Double.MAX_VALUE
            for (i in 0 until puntos.lastIndex) {
                val ax = (puntos[i].second - lon) * kx; val ay = (puntos[i].first - lat) * ky
                val dx = (puntos[i + 1].second - lon) * kx - ax; val dy = (puntos[i + 1].first - lat) * ky - ay
                val l = dx * dx + dy * dy
                val t = if (l <= 0) 0.0 else (-(ax * dx + ay * dy) / l).coerceIn(0.0, 1.0)
                val d = Math.hypot(ax + dx * t, ay + dy * t)
                if (d < dist) { dist = d; mejor = acum[i] + (acum[i + 1] - acum[i]) * t }
            }
            return mejor to dist
        }

        /** Dónde quedan las paradas conocidas del camino Mendoza → Viña, por su nombre. */
        fun lugar(nombre: String): Pair<Double, Double>? = when {
            nombre.contains("Uspallata") -> -32.5930 to -69.3460
            nombre.contains("Las Cuevas") -> -32.8130 to -70.0480
            nombre.contains("Cristo Redentor") -> PeajesRuta.CRISTO_REDENTOR.lat to PeajesRuta.CRISTO_REDENTOR.lon
            nombre.contains("Los Andes") -> -32.8340 to -70.5980
            else -> PeajesChile.TRONCALES.firstOrNull { it.nombre == nombre }?.let { it.lat to it.lon }
        }
    }
}
