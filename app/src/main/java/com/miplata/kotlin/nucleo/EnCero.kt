package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 0️⃣ "No tengo nada hasta que cobre": las cuentas, el dique y el día a día quedan en $0 hasta el próximo cobro. No se borra
   ningún gasto: va un ajuste ("Arranque de hoy") que lleva el saldo justo a cero. Al empezar el período nuevo se va solo. */
object EnCero {
    /** El cobro hasta el que está en cero ("2027-01-07"). */
    const val CLAVE = "enCero"

    /** ¿Está en cero ahora? Deja de estarlo cuando cobra o cuando entra plata. */
    fun es(S: Estado, c: Calculo): Boolean = S.crudo[CLAVE].texto().let { !it.isNullOrEmpty() && it == S.end } && c.quedaHoy < 0.5

    /** [todo]: también da por usado lo que quedaba del aguinaldo y apaga los rendimientos. Lo cobrado del aguinaldo no cambia
        (Mis vacaciones lo lee). */
    fun poner(o: JsonObject, hoy: String, todo: Boolean): JsonObject {
        val inicio = Estado.desdeJson(o)
        if (hoy < inicio.start || hoy >= inicio.end) return o
        val m = o.toMutableMap()
        m["cuentas"] = JsonArray((o["cuentas"] as? JsonArray).orEmpty().map { if (it is JsonObject) JsonObject(it + ("m" to num(0.0))) else it })
        if (todo) {
            m["rendOn"] = JsonPrimitive(false); m["rendDispOn"] = JsonPrimitive(false); m["rendPrev"] = num(0.0)
            m["rendCta"] = JsonObject(mapOf("d" to num(0.0), "f" to num(0.0), "s" to JsonPrimitive(inicio.start)))
            val a = Aguinaldo.desde(o); val base = idBase(hoy)
            val usos = a.partes.filter { a.quedaDe(it.n) >= 1 }.mapIndexed { i, p -> UsoAgui(base + i, p.n, NOTA_AGUI, a.quedaDe(p.n), hoy, "gasto") }
            if (usos.isNotEmpty()) m[Aguinaldo.CLAVE] = a.copy(usos = a.usos + usos).aJson()
        }
        m["resPasado"] = num(0.0); m["objetivo"] = JsonPrimitive(0); m["objetivoDesde"] = JsonPrimitive("")
        m["arranque"] = JsonPrimitive(hoy); m[CLAVE] = JsonPrimitive(inicio.end)
        /* desde hoy, cada día vale cero (lo que ya se anotó hoy queda cubierto) */
        fun recalibrar() { m.remove("recal"); val c = Nucleo.calcular(Estado.desdeJson(JsonObject(m)), hoy)
            m["recal"] = JsonObject(mapOf("day" to JsonPrimitive(c.hoyIdx), "base" to num(0.0), "ext" to JsonPrimitive(c.extra(c.hoyIdx)), "ya" to num(c.gastoHoy))) }
        recalibrar()
        var c = Nucleo.calcular(Estado.desdeJson(JsonObject(m)), hoy)
        val rend = if (c.fondo.activo && c.fondo.rendEnMP) c.fondo.rend else 0.0
        m["fondoPrev"] = num(redondear2(if (c.fondo.activo) inicio.fondoPrev - c.fondo.total - rend else 0.0))
        c = Nucleo.calcular(Estado.desdeJson(JsonObject(m)), hoy)
        val sobra = redondear2(if (c.fondo.activo) c.fondo.disponible else c.saldo)
        if (Math.abs(sobra) >= 0.01) {
            m["ajustes"] = JsonArray((o["ajustes"] as? JsonArray).orEmpty() + JsonObject(mapOf("id" to JsonPrimitive(idBase(hoy) + 50), "date" to JsonPrimitive(hoy),
                "desde" to JsonPrimitive(hoy), "amt" to num(-sobra), "note" to JsonPrimitive(ArrancarHoy.NOTA), "arr" to JsonPrimitive(true))))
            recalibrar()
        }
        return JsonObject(m)
    }

    /** Un número que no choca con los demás (se usa una sola vez por día). */
    private fun idBase(hoy: String) = Fechas.dia(hoy) * 86_400_000L + 77

    const val NOTA_AGUI = "Ya lo usé"
}
