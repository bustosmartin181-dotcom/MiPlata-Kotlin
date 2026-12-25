package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🗺️ Vacaciones: el viaje en auto, día por día.
   - Cuántos días de manejo son (con las horas máximas al volante que elegís).
   - Dónde termina cada día (para dormir), repartiendo el camino en partes iguales.
   - Dónde hay tramos largos sin estaciones de servicio (mapa mundial de OpenStreetMap, sirve también en Brasil o Chile).
   Todo gratis y sin clave. Si algo falla, el viaje se arma igual: solo falta ese dato. */
object ViajeRuta {
    /** Las horas del mapa son sin paradas: se suma un 15% para cargar nafta, comer y descansar. */
    const val PARADAS = 1.15
    /** Una noche en el camino para 2, si no se cargó otra: hoteles de Comodoro Rivadavia desde US$ 40 a 59 (Booking y Kayak, dic 2026). Estimado. */
    const val NOCHE_USD = 50.0
    /** Desde cuántos km sin estaciones conviene avisar que llenes el tanque antes. */
    const val TRAMO_LARGO_KM = 150.0

    /** Un tramo largo sin estaciones: desde el km tal hasta el km tal; lugar = dónde cargar antes. */
    data class Hueco(val desdeKm: Double, val hastaKm: Double, val lugar: String) {
        val km: Double get() = hastaKm - desdeKm
    }

    /** Cada cuántas horas de manejo conviene parar a estirar las piernas (de fábrica). */
    const val DESCANSO_HORAS = 2.0

    /** Una parada para descansar: en qué día y km, dónde, y si conviene cargar (cargar = km sin estaciones que siguen; 0 = no hace falta). */
    data class Parada(val dia: Int, val km: Double, val lugar: String, val cargar: Double = 0.0)

    /** Dónde parar a descansar, día por día (pura, sin internet): cada `cadaHoras` al volante, empezando de nuevo
        cada mañana. Si hay una estación de servicio cerca de esa hora, la parada se corre hasta ahí (baño, café y nafta).
        No para si falta menos de media parada para dormir o llegar. Devuelve (día, km). */
    fun kmDescansos(kmTotal: Double, horasMapa: Double, dias: Int, cadaHoras: Double = DESCANSO_HORAS,
                    estaciones: List<Double> = emptyList()): List<Pair<Int, Double>> {
        if (kmTotal <= 0 || horasMapa <= 0 || cadaHoras <= 0) return emptyList()
        val paso = kmTotal / horasMapa * cadaHoras            // km que hacés en ese rato
        val limites = listOf(0.0) + cortes(kmTotal, dias.coerceAtLeast(1)) + listOf(kmTotal)
        val salida = ArrayList<Pair<Int, Double>>()
        for (d in 1 until limites.size) {
            val a = limites[d - 1]; val b = limites[d]
            var k = a + paso
            while (k < b - paso * 0.5) {
                val cerca = estaciones.filter { it > a + paso * 0.5 && it < b - paso * 0.3 && Math.abs(it - k) <= paso * 0.25 }
                    .minByOrNull { Math.abs(it - k) }
                val km = Math.round(cerca ?: k).toDouble()
                salida += d to km
                k = km + paso
            }
        }
        return salida
    }

    /** Si arrancando desde esa parada viene un tramo largo sin estaciones: cuántos km son (0 = no). */
    fun cargarEn(km: Double, huecos: List<Hueco>): Double =
        huecos.firstOrNull { it.desdeKm > 0 && Math.abs(it.desdeKm - km) <= 15.0 }?.km ?: 0.0

    /** Cuántos días de manejo para hacer el camino sin pasar las horas máximas por día. */
    fun diasManejo(horasMapa: Double, horasMax: Int): Int {
        if (horasMapa <= 0) return 0
        val horas = horasMapa * PARADAS
        return Math.ceil(horas / horasMax.coerceIn(2, 16) - 0.05).toInt().coerceAtLeast(1)
    }

    /** Dónde termina cada día de manejo (km desde la salida), menos el último que es la llegada. Partes iguales. */
    fun cortes(kmTotal: Double, dias: Int): List<Double> =
        if (dias <= 1 || kmTotal <= 0) emptyList() else (1 until dias).map { Math.round(kmTotal * it / dias).toDouble() }

    /** Km acumulados en cada punto del camino. */
    fun acumulado(puntos: List<Pair<Double, Double>>): DoubleArray {
        val a = DoubleArray(puntos.size)
        for (i in 1 until puntos.size) a[i] = a[i - 1] + NaftaRuta.km(puntos[i - 1].first, puntos[i - 1].second, puntos[i].first, puntos[i].second)
        return a
    }

    /** El punto del camino que queda en el km pedido. */
    fun puntoEnKm(puntos: List<Pair<Double, Double>>, acum: DoubleArray, km: Double): Pair<Double, Double>? {
        if (puntos.isEmpty()) return null
        val i = acum.indexOfFirst { it >= km }
        return if (i < 0) puntos.last() else puntos[i]
    }

    /** En qué km del camino queda cada estación (las que están a menos de `radio` km del camino). */
    fun kmDeEstaciones(estaciones: List<Pair<Double, Double>>, puntos: List<Pair<Double, Double>>, radio: Double = 3.0): List<Double> {
        if (puntos.isEmpty()) return emptyList()
        val pts = NaftaRuta.adelgazar(puntos, 1.0)
        val acum = acumulado(pts)
        return estaciones.mapNotNull { (la, lo) ->
            var mejor = -1; var dist = Double.MAX_VALUE
            for (i in pts.indices) {
                val d = NaftaRuta.km(la, lo, pts[i].first, pts[i].second)
                if (d < dist) { dist = d; mejor = i }
            }
            if (mejor >= 0 && dist <= radio) acum[mejor] else null
        }.sorted()
    }

    /** Los tramos de más de `umbral` km sin estaciones. Salís con el tanque lleno (km 0) y al llegar hay dónde cargar. */
    fun huecos(kmEstaciones: List<Double>, kmTotal: Double, umbral: Double = TRAMO_LARGO_KM): List<Pair<Double, Double>> {
        if (kmTotal <= 0) return emptyList()
        val marcas = (listOf(0.0) + kmEstaciones.filter { it in 0.0..kmTotal } + listOf(kmTotal)).sorted()
        return marcas.zipWithNext().filter { (a, b) -> b - a > umbral }.map { (a, b) -> Math.round(a).toDouble() to Math.round(b).toDouble() }
    }

    /* ---------- Estaciones de servicio de OpenStreetMap (Overpass) ---------- */

    /** La consulta: estaciones (amenity=fuel) a menos de 2,5 km de estos puntos del camino. */
    fun consulta(puntos: List<Pair<Double, Double>>): String {
        val linea = puntos.joinToString(",") { "%.4f,%.4f".format(java.util.Locale.US, it.first, it.second) }
        return "[out:json][timeout:60];nwr(around:2500,$linea)[\"amenity\"=\"fuel\"];out center;"
    }

    /** Lee la respuesta de Overpass: (lat, lon) de cada estación (los edificios traen "center"). */
    fun leerEstaciones(json: String): List<Pair<Double, Double>> = runCatching {
        (Json.parseToJsonElement(json).jsonObject["elements"] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val c = (o["center"] as? JsonObject) ?: o
            val la = c["lat"].num(); val lo = c["lon"].num()
            if (la == 0.0 && lo == 0.0) null else la to lo
        }
    }.getOrDefault(emptyList())

    /** Todas las estaciones cerca del camino (de a pedazos, para no pedir de más). Llamar fuera del hilo principal. */
    fun estacionesEnRuta(puntos: List<Pair<Double, Double>>, limiteMs: Long = LIMITE_ESTACIONES_MS,
                         pedir: (String, Int) -> String = { q, i -> DondeCargo.pedirOsm(q, apurado = true, desde = i) }): List<Pair<Double, Double>> {
        val pts = NaftaRuta.adelgazar(puntos, 5.0)
        /* si falta un pedazo no se usa ninguno: parecería que ahí no hay estaciones */
        val trozos = pts.chunked(120).mapIndexed { i, t -> i to t }
        return enParalelo(trozos, 3, limiteMs) { (i, t) -> leerEstaciones(pedir(consulta(t), i)) }
            .flatMap { it ?: throw Exception("El mapa no contestó a tiempo") }.distinct()
    }

    /** Lo máximo que se espera al mapa de estaciones y a los nombres de los lugares: pasado eso, el viaje sigue sin ese dato. */
    const val LIMITE_ESTACIONES_MS = 60_000L
    const val LIMITE_NOMBRES_MS = 20_000L

    /** Hace varios pedidos a internet a la vez, en el mismo orden. null = ese falló o no llegó antes del límite. */
    fun <T, R> enParalelo(lista: List<T>, hilos: Int, limiteMs: Long, f: (T) -> R): List<R?> {
        if (lista.isEmpty()) return emptyList()
        val grupo = java.util.concurrent.Executors.newFixedThreadPool(hilos) { r -> Thread(r).apply { isDaemon = true } }
        return try {
            grupo.invokeAll(lista.map { x -> java.util.concurrent.Callable { f(x) } }, limiteMs, java.util.concurrent.TimeUnit.MILLISECONDS)
                .map { r -> runCatching { r.get() }.getOrNull() }
        } finally { grupo.shutdownNow() }
    }

    /** Los nombres de varios lugares a la vez (el que no se sabe queda ""). */
    private fun lugares(puntos: List<Pair<Double, Double>?>): List<String> = enParalelo(puntos, 4, LIMITE_NOMBRES_MS) { lugar(it) }.map { it ?: "" }

    /** Dónde termina cada día de manejo, con nombre. Llamar fuera del hilo principal. */
    fun etapas(r: Ruta.Resultado, horasMax: Int): List<String> {
        val pts = NaftaRuta.adelgazar(r.puntos, 1.0); val acum = acumulado(pts)
        val kms = cortes(r.kmIda, diasManejo(r.horasIda, horasMax))
        return lugares(kms.map { puntoEnKm(pts, acum, it * (acum.lastOrNull() ?: 0.0) / r.kmIda) })
            .mapIndexed { i, n -> n.ifEmpty { "km ${kms[i].toLong()}" } }
    }

    /** Lo mismo sin internet, para mostrar mientras se buscan los nombres. */
    fun etapasSinNombre(r: Ruta.Resultado, horasMax: Int): List<String> =
        cortes(r.kmIda, diasManejo(r.horasIda, horasMax)).map { "km ${it.toLong()}" }

    /** Nombre corto del lugar que queda en ese punto del camino (para "dormís en…" o "cargá en…"). */
    fun lugar(p: Pair<Double, Double>?): String {
        if (p == null) return ""
        val l = runCatching { Ruta.dondeEstoy(p.first, p.second) }.getOrNull() ?: return ""
        return if (l.nombre == "Mi ubicación") "" else Ruta.corto(l.nombre)
    }

    /** Resultado completo para la pantalla "La ruta". */
    data class Plan(val etapas: List<String>, val huecos: List<Hueco>, val buscoEstaciones: Boolean,
                    val paradas: List<Parada> = emptyList(), val kmEstaciones: List<Double> = emptyList())

    /** Pone nombre a las paradas para descansar. Llamar fuera del hilo principal. */
    fun paradas(r: Ruta.Resultado, horasMax: Int, cadaHoras: Double, kmEstaciones: List<Double>, huecos: List<Hueco>): List<Parada> {
        val pts = NaftaRuta.adelgazar(r.puntos, 1.0)
        val acum = acumulado(pts)
        val largo = acum.lastOrNull() ?: 0.0
        val kms = kmDescansos(r.kmIda, r.horasIda, diasManejo(r.horasIda, horasMax), cadaHoras, kmEstaciones)
        val nombres = lugares(kms.map { (_, km) -> if (largo > 0) puntoEnKm(pts, acum, km * largo / r.kmIda) else null })
        return kms.mapIndexed { i, (d, km) -> Parada(d, km, nombres[i].ifEmpty { "km ${km.toLong()}" }, cargarEn(km, huecos)) }
    }

    /** Arma las paradas para dormir y los tramos largos sin nafta. Llamar fuera del hilo principal. */
    fun planificar(r: Ruta.Resultado, horasMax: Int, cadaHoras: Double = DESCANSO_HORAS): Plan {
        val pts = NaftaRuta.adelgazar(r.puntos, 1.0)
        val acum = acumulado(pts)
        val etapas = etapas(r, horasMax)
        val estaciones = runCatching { estacionesEnRuta(r.puntos) }
        val largo = acum.lastOrNull() ?: 0.0
        val escala = if (largo > 0) r.kmIda / largo else 1.0
        val kmEst = estaciones.getOrNull()?.let { kmDeEstaciones(it, r.puntos).map { k -> k * escala } }.orEmpty()
        val huecos = estaciones.getOrNull()?.let {
            val tramos = huecos(kmEst, r.kmIda)
            val nombres = lugares(tramos.map { (a, _) -> if (a <= 0.0) null else puntoEnKm(pts, acum, a / escala) })
            tramos.mapIndexed { i, (a, b) -> Hueco(a, b, if (a <= 0.0) "la salida" else nombres[i].ifEmpty { "el km ${a.toLong()}" }) }
        }.orEmpty()
        val paradas = runCatching { paradas(r, horasMax, cadaHoras, kmEst, huecos) }.getOrDefault(emptyList())
        return Plan(etapas, huecos, estaciones.isSuccess, paradas, kmEst)
    }
}
