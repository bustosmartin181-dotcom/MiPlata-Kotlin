package com.miplata.kotlin.nucleo

import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/* ⛽ Cuánto sale la nafta súper en el camino.
   Usa la base oficial de la Secretaría de Energía (precios en surtidor, Res. 314/2016):
   cada estación del país informa sus precios con su ubicación. La app toma las estaciones
   que quedan cerca de tu ruta y saca el promedio de la súper. Si la base no responde
   o el dato es viejo, avisa y el precio se carga a mano. Nunca inventa un precio. */
object NaftaRuta {
    private val URLS = listOf(
        "https://datos.energia.gob.ar/dataset/1c181390-5045-475e-94dc-410429be4b17/resource/80ac25de-a44a-4445-9215-090cf55cfda5/download/precios-en-surtidor-resolucin-3142016.csv",
        "http://datos.energia.gob.ar/dataset/1c181390-5045-475e-94dc-410429be4b17/resource/80ac25de-a44a-4445-9215-090cf55cfda5/download/precios-en-surtidor-resolucin-3142016.csv",
    )
    const val DIAS_VIEJO = 60   // igual que precionafta.com.ar
    const val RADIO_KM = 5.0

    data class Estacion(val lat: Double, val lon: Double, val precio: Double, val fecha: String, val lugar: String, val marca: String = "")
    data class Resultado(val promedio: Double, val estaciones: Int, val fechaMasNueva: String, val diasDelDato: Long, val minimo: Double, val maximo: Double) {
        val viejo: Boolean get() = diasDelDato > DIAS_VIEJO
    }

    /** Separa un renglón de CSV respetando las comillas ("a, b" es un solo campo). */
    fun campos(linea: String, sep: Char): List<String> {
        val out = ArrayList<String>(); val sb = StringBuilder(); var comillas = false; var i = 0
        while (i < linea.length) {
            val c = linea[i]
            when {
                c == '"' && comillas && i + 1 < linea.length && linea[i + 1] == '"' -> { sb.append('"'); i++ }
                c == '"' -> comillas = !comillas
                c == sep && !comillas -> { out.add(sb.toString()); sb.setLength(0) }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    private fun sinAcentos(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

    /** ¿Es nafta súper? (no premium, no gasoil, no GNC) */
    fun esSuper(producto: String): Boolean { val p = sinAcentos(producto); return p.contains("nafta") && p.contains("super") && !p.contains("premium") }

    private fun numero(t: String): Double? {
        val c = t.trim(); if (c.isEmpty()) return null
        return (if (c.contains(',') && !c.contains('.')) c.replace(',', '.') else c.replace(",", "")).toDoubleOrNull()
    }

    /** Lee el CSV oficial y se queda solo con la súper (horario diurno si viene separado). */
    fun leer(r: BufferedReader): List<Estacion> {
        val cab = r.readLine()?.removePrefix("﻿") ?: return emptyList()
        val sep = if (cab.count { it == ';' } > cab.count { it == ',' }) ';' else ','
        val h = campos(cab, sep).map { sinAcentos(it.trim()) }
        fun col(vararg n: String) = n.firstNotNullOfOrNull { x -> h.indexOf(x).takeIf { it >= 0 } } ?: -1
        val iProd = col("producto"); val iPrecio = col("precio"); val iLat = col("latitud", "lat"); val iLon = col("longitud", "lon", "lng")
        val iFecha = col("fecha_vigencia", "fecha", "indice_tiempo"); val iHorario = col("tipohorario", "tipo_horario")
        val iLoc = col("localidad"); val iProv = col("provincia"); val iMarca = col("empresabandera", "bandera", "empresa")
        if (iProd < 0 || iPrecio < 0 || iLat < 0 || iLon < 0) return emptyList()
        val lista = ArrayList<Estacion>()
        while (true) {
            val linea = r.readLine() ?: break
            if (linea.isBlank()) continue
            val f = campos(linea, sep)
            fun c(i: Int) = if (i in f.indices) f[i] else ""
            if (!esSuper(c(iProd))) continue
            if (iHorario >= 0 && sinAcentos(c(iHorario)).contains("noct")) continue
            val precio = numero(c(iPrecio)) ?: continue
            val lat = numero(c(iLat)) ?: continue; val lon = numero(c(iLon)) ?: continue
            if (precio <= 0 || (lat == 0.0 && lon == 0.0)) continue
            lista.add(Estacion(lat, lon, precio, c(iFecha).trim().take(10), listOf(c(iLoc), c(iProv)).filter { it.isNotBlank() }.joinToString(", "), c(iMarca).trim()))
        }
        return lista
    }

    /** Distancia en km entre dos puntos (lat, lon). */
    fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0; val dLat = Math.toRadians(lat2 - lat1); val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(a))
    }

    /** Deja un punto cada ~1 km (el camino completo trae miles). */
    fun adelgazar(puntos: List<Pair<Double, Double>>, pasoKm: Double = 1.0): List<Pair<Double, Double>> {
        if (puntos.size < 3) return puntos
        val out = arrayListOf(puntos.first())
        for (p in puntos.drop(1)) if (km(out.last().first, out.last().second, p.first, p.second) >= pasoKm) out.add(p)
        if (out.last() != puntos.last()) out.add(puntos.last())
        return out
    }

    /** Agrega puntos intermedios para que no queden huecos de más de ~2 km en la ruta. */
    fun densificar(puntos: List<Pair<Double, Double>>, pasoKm: Double = 2.0): List<Pair<Double, Double>> {
        if (puntos.size < 2) return puntos
        val out = ArrayList<Pair<Double, Double>>()
        for (i in 0 until puntos.size - 1) {
            val (a1, o1) = puntos[i]; val (a2, o2) = puntos[i + 1]
            val n = (km(a1, o1, a2, o2) / pasoKm).toInt().coerceAtLeast(1)
            for (j in 0 until n) out.add(a1 + (a2 - a1) * j / n to o1 + (o2 - o1) * j / n)
        }
        out.add(puntos.last())
        return out
    }

    /** Las estaciones que quedan a menos de RADIO_KM de la ruta, y su promedio. null = no hay ninguna. */
    fun enRuta(estaciones: List<Estacion>, ruta: List<Pair<Double, Double>>, hoy: java.time.LocalDate = java.time.LocalDate.now(), radio: Double = RADIO_KM): Resultado? {
        if (ruta.isEmpty()) return null
        val pts = densificar(adelgazar(ruta))
        val margen = radio / 100.0 + 0.05
        val minLat = pts.minOf { it.first } - margen; val maxLat = pts.maxOf { it.first } + margen
        val minLon = pts.minOf { it.second } - margen; val maxLon = pts.maxOf { it.second } + margen
        val cerca = estaciones.filter { e ->
            e.lat in minLat..maxLat && e.lon in minLon..maxLon && pts.any { km(e.lat, e.lon, it.first, it.second) <= radio }
        }
        if (cerca.isEmpty()) return null
        /* se sacan los precios disparatados (cargados mal): más de 40% lejos de la mediana */
        val orden = cerca.map { it.precio }.sorted(); val mediana = orden[orden.size / 2]
        val buenos = cerca.filter { it.precio in mediana * 0.6..mediana * 1.4 }.ifEmpty { cerca }
        val nueva = buenos.map { it.fecha }.filter { it.length == 10 }.maxOrNull() ?: ""
        val dias = runCatching { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(nueva), hoy) }.getOrDefault(9999L)
        return Resultado(Math.round(buenos.sumOf { it.precio } / buenos.size).toDouble(), buenos.size, nueva, dias,
            buenos.minOf { it.precio }, buenos.maxOf { it.precio })
    }

    /** Baja la base oficial (puede tardar: son todas las estaciones del país). Llamar fuera del hilo principal. */
    fun bajar(): List<Estacion> {
        var ultimo: Exception? = null
        for (u in URLS) {
            try {
                val c = (URL(u).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000; readTimeout = 60_000; instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "MiPlata-Android/1.0 (app personal de finanzas)")
                }
                val lista = c.inputStream.bufferedReader(Charsets.UTF_8).use { leer(it) }
                if (lista.isNotEmpty()) return lista
                ultimo = Exception("La base de precios vino vacía")
            } catch (e: Exception) { ultimo = e }
        }
        throw Exception(if (ultimo?.message?.contains("vacía") == true) "La base oficial de precios vino vacía" else "No pude entrar a la base oficial de precios")
    }

    /** Todo junto: precio promedio de la súper en tu ruta. */
    fun buscar(ruta: List<Pair<Double, Double>>): Resultado =
        enRuta(bajar(), ruta) ?: throw Exception("No encontré estaciones con precio de súper cerca de tu ruta")
}
