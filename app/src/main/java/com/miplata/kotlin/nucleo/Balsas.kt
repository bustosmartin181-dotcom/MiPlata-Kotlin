package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* ⛴️ Las balsas (transbordadores) del camino. El mapa (OSRM) marca esos pedazos con "mode": "ferry": así aparecen en cualquier lugar.
   El precio solo lo tengo de las de la lista; las demás se muestran "sin precio" para cargarlo a mano. */
object Balsas {
    /** Una balsa del camino. [monto] = un cruce, en [moneda] (0 = no sé cuánto sale). [porUnidad] = cuántos pesos vale 1 de esa moneda. */
    data class Balsa(val nombre: String, val km: Double, val monto: Double, val moneda: String, val nota: String = "", val porUnidad: Double = 0.0) {
        val sinPrecio: Boolean get() = monto <= 0
        /** Un cruce en pesos argentinos. 0 = falta el precio o el cambio. */
        val pesos: Double get() = Math.round(monto * (if (moneda == "ARS") 1.0 else porUnidad)).toDouble()

        fun aJson(): JsonObject = JsonObject(mapOf("n" to JsonPrimitive(nombre), "k" to num(km), "m" to num(monto), "mo" to JsonPrimitive(moneda),
            "no" to JsonPrimitive(nota), "u" to num(porUnidad)))
        companion object {
            fun desde(o: JsonObject) = Balsa(o["n"].texto() ?: "Balsa", o["k"].num(), o["m"].num(), o["mo"].texto()?.takeIf { it.length == 3 } ?: "ARS",
                o["no"].texto() ?: "", o["u"].num())
        }
    }

    private class Conocida(val nombre: String, val lat: Double, val lon: Double, val monto: Double, val moneda: String, val nota: String)

    private val CONOCIDAS = listOf(
        Conocida("Primera Angostura (Estrecho de Magallanes)", -52.475, -69.545, 26_000.0, "CLP",
            "Auto hasta 6 m, los pasajeros no pagan (tarifa desde 9/4/2026, Radio Magallanes). Con mucho viento no sale: dejá un día de margen."),
        Conocida("Canal de Chacao (Chiloé)", -41.81, -73.49, 16_000.0, "CLP", "Auto o camioneta chica (Naviera Cruz del Sur, desde 1/10/2026, Redimin)"),
    )
    /** Qué tan cerca tiene que quedar para ser la de la lista. */
    private const val CERCA_KM = 12.0

    private fun conocida(lat: Double, lon: Double) = CONOCIDAS.firstOrNull { NaftaRuta.km(lat, lon, it.lat, it.lon) <= CERCA_KM }

    /** Las balsas de la respuesta del mapa (pedida con steps=true), con las conocidas que cruza el camino aunque el mapa no las marque. */
    fun deRuta(json: String, puntos: List<Pair<Double, Double>>): List<Balsa> {
        val marcadas = runCatching { leer(json, puntos) }.getOrDefault(emptyList())
        val pts = NaftaRuta.densificar(NaftaRuta.adelgazar(puntos, 1.0), 2.0)
        val faltan = CONOCIDAS.filter { c -> marcadas.none { it.nombre == c.nombre } && pts.any { NaftaRuta.km(it.first, it.second, c.lat, c.lon) <= 3.0 } }
        return marcadas + faltan.map { Balsa(it.nombre, 0.0, it.monto, it.moneda, it.nota) }
    }

    private fun leer(json: String, puntos: List<Pair<Double, Double>>): List<Balsa> {
        val ruta = (Json.parseToJsonElement(json).jsonObject["routes"] as? JsonArray)?.firstOrNull()?.jsonObject ?: return emptyList()
        val pasos = (ruta["legs"] as? JsonArray).orEmpty().flatMap { ((it as? JsonObject)?.get("steps") as? JsonArray).orEmpty() }.mapNotNull { it as? JsonObject }
        val r = ArrayList<Balsa>(); var seguida = false
        for (p in pasos) {
            if (p["mode"].texto() != "ferry") { seguida = false; continue }
            val km = p["distance"].num() / 1000
            if (seguida) { r[r.lastIndex] = r.last().let { it.copy(km = it.km + km) }; continue }
            val l = (p["maneuver"] as? JsonObject)?.get("location") as? JsonArray
            val lon = l?.getOrNull(0).num(); val lat = l?.getOrNull(1).num()
            val c = conocida(lat, lon)
            /* la moneda, por el país donde se sube */
            val moneda = Divisas.dePais(PaisesRuta.pais(lat, lon) ?: puntos.minByOrNull { NaftaRuta.km(it.first, it.second, lat, lon) }?.let { PaisesRuta.pais(it.first, it.second) })
            r += if (c != null) Balsa(c.nombre, km, c.monto, c.moneda, c.nota)
                else Balsa(p["name"].texto()?.takeIf { it.isNotBlank() } ?: "Balsa", km, 0.0, moneda, "No tengo el precio: averigualo y cargalo.")
            seguida = true
        }
        return r.map { it.copy(km = Math.round(it.km * 10) / 10.0) }
    }
}
