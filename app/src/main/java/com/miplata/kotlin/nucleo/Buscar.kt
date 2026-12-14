package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/* Buscador de la lista de gastos: busca en la nota, la categoría, los datos extra
   (por ejemplo el nombre de quien te debe) y en el monto. Sin importar mayúsculas ni tildes. */
object Buscar {
    fun normal(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").trim()

    private fun textos(e: JsonElement?): List<String> = when (e) {
        is JsonPrimitive -> if (e.isString) listOf(e.content) else emptyList()
        is JsonObject -> e.values.flatMap(::textos)
        is kotlinx.serialization.json.JsonArray -> e.flatMap(::textos)
        else -> emptyList()
    }

    /** true si el movimiento coincide con lo buscado (todas las palabras tienen que aparecer). */
    fun coincide(m: Movimiento, buscado: String): Boolean {
        val palabras = normal(buscado).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (palabras.isEmpty()) return true
        val texto = normal((listOf(m.note, m.cat ?: "") + textos(m.extra)).joinToString(" "))
        val monto = Math.round(Math.abs(m.amt)).toString()
        return palabras.all { p ->
            val cifras = p.replace(Regex("[$.,]"), "")
            texto.contains(p) || (cifras.isNotEmpty() && cifras.all(Char::isDigit) && monto.contains(cifras))
        }
    }
}
