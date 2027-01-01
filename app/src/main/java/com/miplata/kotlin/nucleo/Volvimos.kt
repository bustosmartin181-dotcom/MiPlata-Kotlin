package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🧳 "Volvimos con…": si del viaje volvió plata, entra al mes y cubre primero lo que se le
   devuelve a Mariela (lo que pagó con su tarjeta). Lo que queda va al mes o al dique.
   Hasta que se carga acá no se cuenta en ningún lado. Queda en crudo["volvimos"] para poder deshacerlo. */
object Volvimos {
    const val CLAVE = "volvimos"
    const val NOTA = "🧳 Volvió del viaje"

    /** [mariela]: cuánto cubre de lo que se le debe. [queda]: lo que sobra después de eso. */
    data class Reparto(val total: Double, val mariela: Double) { val queda: Double get() = redondear2(total - mariela) }
    data class Cargado(val id: Long, val total: Double, val alDique: Double)

    /** Lo que el sueldo de este período pone para devolverle. */
    fun mariela(S: Estado) = S.items.filter { LeDebo.idsDelItem(it.extra).isNotEmpty() }.sumOf { it.a }

    fun repartir(S: Estado, total: Double) = Reparto(total, minOf(total, mariela(S)))

    /** Solo con el período corriendo: antes de empezar el mes no hay a qué sumarlo. */
    fun sePuede(o: JsonObject, hoy: String) = hoy >= (o["start"].texto() ?: "9999") && hoy < (o["end"].texto() ?: "")

    /** Lo cargado en este período (null = nada). */
    fun cargado(o: JsonObject): Cargado? = (o[CLAVE] as? JsonObject)?.takeIf { it["per"].texto() == o["start"].texto() }
        ?.let { Cargado(it["id"].num().toLong(), it["m"].num(), it["dq"].num()) }

    /** Suma [total] desde [hoy]; de lo que queda después de cubrir el viaje, [alDique] va al dique y el resto a los días. */
    fun cargar(viejo: JsonObject, total: Double, alDique: Double, hoy: String, id: Long): JsonObject {
        val o = deshacer(viejo)
        if (total <= 0 || !sePuede(o, hoy)) return o
        val S = Estado.desdeJson(o)
        val dq = if (S.modoFondo) redondear2(alDique.coerceIn(0.0, repartir(S, total).queda)) else 0.0
        val m = o.toMutableMap()
        val alMes = redondear2(total - dq)
        if (alMes > 0) m["ajustes"] = JsonArray((o["ajustes"] as? JsonArray).orEmpty() + JsonObject(mapOf("id" to JsonPrimitive(id), "date" to JsonPrimitive(hoy),
            "desde" to JsonPrimitive(hoy), "amt" to num(alMes), "note" to JsonPrimitive(NOTA))))
        if (dq > 0) m["fondoPrev"] = num(redondear2(o["fondoPrev"].num() + dq))
        m[CLAVE] = JsonObject(mapOf("per" to (o["start"] ?: JsonNull), "id" to JsonPrimitive(id), "m" to num(total), "dq" to num(dq)))
        return JsonObject(m)
    }

    fun deshacer(o: JsonObject): JsonObject {
        val c = cargado(o) ?: return o
        return JsonObject(o - CLAVE + mapOf("fondoPrev" to num(redondear2(o["fondoPrev"].num() - c.alDique)),
            "ajustes" to JsonArray((o["ajustes"] as? JsonArray).orEmpty().filter { (it as? JsonObject)?.get("id").num().toLong() != c.id })))
    }
}
