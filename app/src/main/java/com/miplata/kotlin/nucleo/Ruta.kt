package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/* 📍 Los km por ruta hasta el destino, con mapas gratis (sin cuenta ni clave):
   - OpenStreetMap (Nominatim) para encontrar el lugar ("Las Grutas" → coordenadas)
   - OSRM para medir el camino por ruta entre los dos lugares.
   Necesita internet. Si algo falla, se cargan los km a mano como siempre. */
object Ruta {
    data class Lugar(val lat: Double, val lon: Double, val nombre: String)
    /** puntos = el camino (lat, lon), para buscar las estaciones de servicio que quedan en la ruta */
    data class Resultado(val kmIda: Double, val desde: Lugar, val hasta: Lugar, val puntos: List<Pair<Double, Double>> = emptyList())

    /** Lee la respuesta de Nominatim: el primer lugar encontrado. */
    fun leerLugar(json: String): Lugar? = runCatching {
        val o = Json.parseToJsonElement(json).jsonArray.firstOrNull() as? JsonObject ?: return null
        Lugar(o["lat"].num(), o["lon"].num(), o["display_name"].texto() ?: "")
            .takeIf { it.lat != 0.0 || it.lon != 0.0 }
    }.getOrNull()

    /** Lee la respuesta de OSRM: los km del camino, redondeados. */
    fun leerKm(json: String): Double? = runCatching {
        val o = Json.parseToJsonElement(json).jsonObject
        if (o["code"].texto() != "Ok") return null
        val metros = (o["routes"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("distance").num()
        if (metros <= 0) null else Math.round(metros / 1000.0).toDouble()
    }.getOrNull()

    /** Lee los puntos del camino que manda OSRM (geojson: [lon, lat]) y los da como (lat, lon). */
    fun leerPuntos(json: String): List<Pair<Double, Double>> = runCatching {
        val r = (Json.parseToJsonElement(json).jsonObject["routes"] as? JsonArray)?.firstOrNull()?.jsonObject ?: return emptyList()
        val coords = r["geometry"]?.jsonObject?.get("coordinates") as? JsonArray ?: return emptyList()
        coords.mapNotNull { p -> (p as? JsonArray)?.takeIf { it.size >= 2 }?.let { it[1].num() to it[0].num() } }
    }.getOrDefault(emptyList())

    /** Nombre corto para mostrar: "Las Grutas, Río Negro" en vez de toda la dirección. */
    fun corto(nombre: String): String {
        val partes = nombre.split(",").map { it.trim() }.filter { it.isNotEmpty() && it.none(Char::isDigit) }
        val sinPais = partes.filter { !it.equals("Argentina", true) }
        return (if (sinPais.size <= 2) sinPais else listOf(sinPais.first(), sinPais.last())).joinToString(", ").ifEmpty { nombre }
    }

    private fun bajar(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Language", "es")
            setRequestProperty("User-Agent", "MiPlata-Android/1.0 (app personal de finanzas)")   // OpenStreetMap pide identificarse
        }
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    /** Busca el lugar: primero en Argentina; si no aparece, en cualquier país. */
    fun buscarLugar(texto: String): Lugar? {
        val q = URLEncoder.encode(texto.trim(), "UTF-8")
        val base = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q=$q"
        return leerLugar(bajar("$base&countrycodes=ar")) ?: run { Thread.sleep(1100); leerLugar(bajar(base)) }
    }

    /** Los km de ida por ruta. Llamar fuera del hilo principal. Tira error con un mensaje claro si algo falla. */
    fun calcular(desde: String, hasta: String): Resultado {
        val a = runCatching { buscarLugar(desde) }.getOrElse { throw Exception("No hay conexión a internet") }
            ?: throw Exception("No encontré \"$desde\"")
        Thread.sleep(1100)   // OpenStreetMap pide no más de una búsqueda por segundo
        val b = runCatching { buscarLugar(hasta) }.getOrElse { throw Exception("No hay conexión a internet") }
            ?: throw Exception("No encontré \"$hasta\". Probá agregando la provincia (ej. Las Grutas, Río Negro)")
        val url = "https://router.project-osrm.org/route/v1/driving/${a.lon},${a.lat};${b.lon},${b.lat}?overview=full&geometries=geojson"
        val json = runCatching { bajar(url) }.getOrElse { throw Exception("No pude medir la ruta (sin conexión)") }
        val km = leerKm(json)
            ?: throw Exception("No encontré un camino por ruta hasta ahí")
        return Resultado(km, a, b, leerPuntos(json))
    }

    /* 🔎 Links para buscar alojamiento (se abren en el navegador) */
    private fun cod(t: String) = URLEncoder.encode(t.trim(), "UTF-8")
    fun linkTurismo(destino: String) = "https://www.google.com/search?q=" + cod("alojamientos habilitados dirección de turismo $destino")
    /* Siempre en pesos argentinos (ARS), aunque el teléfono o la cuenta tengan otra moneda */
    fun linkBooking(destino: String) = "https://www.booking.com/searchresults.es-ar.html?ss=" + cod(destino) + "&selected_currency=ARS&lang=es-ar"
    fun linkAirbnb(destino: String) = "https://www.airbnb.com.ar/s/" + cod(destino).replace("+", "%20") + "/homes?currency=ARS&locale=es-419"
}
