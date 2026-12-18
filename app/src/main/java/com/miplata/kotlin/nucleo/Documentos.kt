package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 📇 Los documentos del viaje guardados como fotos ADENTRO del teléfono (DNI, cédula del auto, seguro, reserva…),
   para mostrarlos aunque no haya señal (en la cordillera no hay). Acá solo va la lista; las fotos son archivos
   aparte (carpeta "documentos" de la app) y no se copian a la nube. */

data class Documento(val id: String, val n: String, val icono: String = "🪪", val nota: String = "", val fotos: List<String> = emptyList())

object Documentos {
    const val CLAVE = "documentos"
    /** Los íconos para elegir al guardar uno. */
    val ICONOS = listOf("🪪", "🚗", "🛡️", "🏠", "🎫", "💳", "🩺", "📄")

    fun leer(o: JsonObject?): List<Documento> = (o?.get(CLAVE) as? JsonArray).orEmpty().mapNotNull { e ->
        val d = e as? JsonObject ?: return@mapNotNull null
        fun t(c: String) = (d[c] as? JsonPrimitive)?.contentOrNull ?: ""
        val id = t("id").ifEmpty { return@mapNotNull null }
        Documento(id, t("n"), t("i").ifEmpty { "🪪" }, t("no"),
            (d["f"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter { nombreSeguro(it) })
    }

    fun aJson(l: List<Documento>): JsonArray = JsonArray(l.map {
        JsonObject(mapOf("id" to JsonPrimitive(it.id), "n" to JsonPrimitive(it.n), "i" to JsonPrimitive(it.icono),
            "f" to JsonArray(it.fotos.map { f -> JsonPrimitive(f) })) +
            (if (it.nota.isNotEmpty()) mapOf("no" to JsonPrimitive(it.nota)) else emptyMap()))
    })

    /** Solo nombres de archivo simples ("d123-1.jpg"): nunca rutas, así no se puede salir de la carpeta. */
    fun nombreSeguro(f: String): Boolean = f.isNotEmpty() && f.length < 80 && f.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' } && !f.startsWith(".")

    /** Un nombre de archivo nuevo para una foto del documento. */
    fun nombreFoto(d: Documento, ahora: Long): String = "${d.id}-$ahora.jpg"

    /** "2 fotos · frente y dorso", "1 foto"… */
    fun detalle(d: Documento): String {
        val c = d.fotos.size
        val base = when (c) { 0 -> "sin foto"; 1 -> "1 foto"; else -> "$c fotos" }
        return listOf(base, d.nota).filter { it.isNotBlank() }.joinToString(" · ")
    }
}
