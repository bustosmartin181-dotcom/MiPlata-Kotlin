package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🤖 Exportar el viaje como JSON fácil de leer para pasárselo a Gemini (u otra IA), que actualice los precios
   viejos, y volver a importarlo. Solo van los datos que se pueden editar; lo demás (la ruta, el alojamiento,
   los peajes de la lista) queda como está. Al importar se lee con cuidado: lo que no se entiende se ignora. */
object ViajeJson {
    val INSTRUCCIONES = """
        Sos un asistente de viajes. Abajo va un viaje en JSON. Actualizá con datos de HOY (buscá en internet) los valores que estén
        viejos: dolarOficialVenta (dólar oficial en bancos de Argentina, venta), pesosPorUnidadMonedaAlla (cuántos pesos argentinos
        vale 1 unidad de la moneda de allá, al oficial), auto.precioLitroArgentina (nafta súper en la zona de salida),
        auto.precioLitroAlla (bencina 93 en el destino, en su moneda) y los montos de gastos si te parecen fuera de precio.
        NO cambies destino, desde, fechaIda, noches ni los nombres. Devolveme SOLO el JSON completo, con la misma forma
        y las mismas claves, sin texto antes ni después. Si cambiás algo, agregá una frase en "notasGemini" explicando de dónde sacaste el dato.
    """.trimIndent()

    private val bonito = Json { prettyPrint = true }

    /** El viaje como JSON para editar. */
    fun exportar(v: Vacaciones): JsonObject {
        val vj = v.viaje
        return buildJsonObject {
            put("app", "Mis vacaciones"); put("version", 1)
            put("destino", v.destino); put("desde", v.desde); put("fechaIda", v.fechaIda); put("noches", v.dias)
            put("monedaAlla", v.moneda)
            put("dolarOficialVenta", v.dolar); put("pesosPorUnidadMonedaAlla", v.cambio)
            put("pagaConTarjeta", v.conTarjeta); put("imprevistosPorciento", v.imprevistos)
            if (vj != null && vj.medio == Viaje.AUTO) putJsonObject("auto") {
                put("kmIda", vj.kmIda); put("kmHastaFrontera", vj.kmAr); put("kmPorLitro", vj.kmPorLitro); put("tanqueLitros", vj.tanque)
                put("precioLitroArgentina", vj.precioLitro); put("precioLitroAlla", vj.precioAfuera)
                put("peajesCargadosAMano", vj.peajes); put("idaYVuelta", vj.idaYVuelta)
            }
            putJsonArray("gastos") {
                v.rubros.filter { it.viaje == null || it.viaje.medio == Viaje.AVION }.forEach { r ->
                    addJsonObject {
                        put("nombre", r.n); put("monto", r.monto); put("porDia", r.porDia)
                        put("moneda", r.moneda.ifEmpty { if (r.extranjera) v.moneda else "ARS" })
                        if (r.viaje != null) put("esPasajeDeAvion", true)
                    }
                }
            }
            put("notasGemini", "")
        }
    }

    /** Lo que se copia/comparte: las instrucciones y el JSON, listos para pegar en Gemini. */
    fun paraGemini(v: Vacaciones): String = INSTRUCCIONES + "\n\n" + bonito.encodeToString(JsonObject.serializer(), exportar(v))

    /** El primer { … } del texto (Gemini a veces lo devuelve entre ``` o con una frase antes). */
    fun extraerJson(texto: String): JsonObject? {
        val i = texto.indexOf('{'); val f = texto.lastIndexOf('}')
        if (i < 0 || f <= i) return null
        return runCatching { Json.parseToJsonElement(texto.substring(i, f + 1)).jsonObject }.getOrNull()
    }

    sealed class Resultado {
        data class Bien(val viaje: Vacaciones, val cambios: List<String>, val notas: String) : Resultado()
        data class Mal(val motivo: String) : Resultado()
    }

    private fun JsonObject.d(c: String): Double? = (this[c] as? JsonPrimitive)?.let { p -> if (!p.isString) p.doubleOrNull else numeroEnTexto(p.content) }
    /** "2.230" = dos mil doscientos treinta (como se escribe acá); "1.495,50" y "1495.5" también se entienden. */
    private fun numeroEnTexto(t: String): Double? {
        val s = t.trim().removePrefix("$").replace(" ", "")
        return when {
            s.contains(',') -> s.replace(".", "").replace(',', '.').toDoubleOrNull()
            Regex("""\d{1,3}(\.\d{3})+""").matches(s) -> s.replace(".", "").toDoubleOrNull()
            else -> s.toDoubleOrNull()
        }
    }
    private fun JsonObject.b(c: String): Boolean? = (this[c] as? JsonPrimitive)?.booleanOrNull
    private fun JsonObject.t(c: String): String? = (this[c] as? JsonPrimitive)?.contentOrNull
    private fun ok(n: Double?, max: Double = 1e12) = n?.takeIf { it >= 0 && it < max && !it.isNaN() }

    /** Aplica el JSON (editado) sobre el viaje actual. No toca destino, fechas ni la ruta. */
    fun importar(actual: Vacaciones, texto: String): Resultado {
        val o = extraerJson(texto) ?: return Resultado.Mal("No encontré un JSON en lo que pegaste. Copiá toda la respuesta de Gemini.")
        if (o["gastos"] == null && o["auto"] == null && o["dolarOficialVenta"] == null)
            return Resultado.Mal("Ese JSON no parece de un viaje de Mis vacaciones.")
        val destinoJson = o.t("destino")?.trim().orEmpty()
        if (destinoJson.isNotEmpty() && actual.destino.isNotBlank() && !destinoJson.equals(actual.destino.trim(), true))
            return Resultado.Mal("Ese JSON es del viaje a \"$destinoJson\", y el abierto es a \"${actual.destino}\". Abrí ese viaje primero.")

        var v = actual.copy(
            dolar = ok(o.d("dolarOficialVenta"), 1e7) ?: actual.dolar,
            cambio = ok(o.d("pesosPorUnidadMonedaAlla"), 1e6) ?: actual.cambio,
            conTarjeta = o.b("pagaConTarjeta") ?: actual.conTarjeta,
            imprevistos = ok(o.d("imprevistosPorciento"), 101.0)?.toInt() ?: actual.imprevistos,
        )
        /* el auto */
        (o["auto"] as? JsonObject)?.let { a ->
            v = v.copy(rubros = v.rubros.map { r ->
                val vj = r.viaje?.takeIf { it.medio == Viaje.AUTO } ?: return@map r
                r.copy(viaje = vj.copy(
                    kmPorLitro = ok(a.d("kmPorLitro"), 100.0)?.takeIf { it > 0 } ?: vj.kmPorLitro,
                    tanque = ok(a.d("tanqueLitros"), 300.0) ?: vj.tanque,
                    precioLitro = ok(a.d("precioLitroArgentina"), 1e6) ?: vj.precioLitro,
                    precioAfuera = ok(a.d("precioLitroAlla"), 1e6) ?: vj.precioAfuera,
                    peajes = ok(a.d("peajesCargadosAMano"), 1e8) ?: vj.peajes,
                    idaYVuelta = a.b("idaYVuelta") ?: vj.idaYVuelta))
            })
        }
        /* los gastos: se buscan por nombre; los que no existen se agregan, los que faltan quedan como estaban */
        (o["gastos"] as? JsonArray)?.let { lista ->
            var rubros = v.rubros
            lista.mapNotNull { it as? JsonObject }.forEach { g ->
                val nombre = g.t("nombre")?.trim().orEmpty().ifEmpty { return@forEach }
                val monto = ok(g.d("monto"), 1e10) ?: return@forEach
                val moneda = g.t("moneda")?.trim()?.uppercase()?.takeIf { it.length == 3 }
                val i = rubros.indexOfFirst { it.n.trim().equals(nombre, true) && (it.viaje == null || it.viaje.medio == Viaje.AVION) }
                if (i >= 0) {
                    val r = rubros[i]
                    val monedaR = moneda?.takeIf { it != r.moneda.ifEmpty { if (r.extranjera) v.moneda else "ARS" } }
                    rubros = rubros.toMutableList().also { it[i] = r.copy(monto = monto, porDia = g.b("porDia") ?: r.porDia,
                        moneda = monedaR ?: r.moneda) }
                } else rubros = rubros + Rubro(nombre, monto, g.b("porDia") ?: false,
                    extranjera = moneda != null && moneda == v.moneda && moneda != "ARS", moneda = if (moneda == v.moneda) "" else moneda ?: "")
            }
            v = v.copy(rubros = rubros)
        }
        return Resultado.Bien(v, cambios(actual, v), o.t("notasGemini").orEmpty().trim())
    }

    /** Lo que cambió, en palabras ("⛽ Litro de súper: $ 2.150 → $ 2.230"). */
    fun cambios(antes: Vacaciones, despues: Vacaciones): List<String> {
        fun n(x: Double) = if (x % 1.0 == 0.0) String.format(java.util.Locale.US, "%,d", x.toLong()).replace(',', '.') else String.format(java.util.Locale.US, "%,.2f", x).replace(',', 'x').replace('.', ',').replace('x', '.')
        val out = mutableListOf<String>()
        fun ver(nombre: String, a: Double, b: Double) { if (Math.abs(a - b) > 1e-9) out += "$nombre: ${n(a)} → ${n(b)}" }
        ver("💵 Dólar oficial", antes.dolar, despues.dolar)
        ver("💱 1 ${antes.moneda} en pesos", antes.cambio, despues.cambio)
        if (antes.conTarjeta != despues.conTarjeta) out += "💳 Paga con tarjeta: ${if (despues.conTarjeta) "sí" else "no"}"
        ver("🧯 Imprevistos (%)", antes.imprevistos.toDouble(), despues.imprevistos.toDouble())
        val a = antes.viaje; val b = despues.viaje
        if (a != null && b != null) {
            ver("🚗 Km por litro", a.kmPorLitro, b.kmPorLitro); ver("⛽ Tanque (L)", a.tanque, b.tanque)
            ver("⛽ Litro en Argentina", a.precioLitro, b.precioLitro); ver("⛽ Litro allá", a.precioAfuera, b.precioAfuera)
            ver("🛣️ Peajes a mano", a.peajes, b.peajes)
        }
        despues.rubros.filter { it.viaje == null }.forEach { r ->
            val viejo = antes.rubros.firstOrNull { it.viaje == null && it.n.trim().equals(r.n.trim(), true) }
            if (viejo == null) out += "➕ ${r.n}: ${n(r.monto)}"
            else { ver("• ${r.n}", viejo.monto, r.monto); if (viejo.moneda != r.moneda) out += "• ${r.n}: moneda ${viejo.moneda.ifEmpty { "-" }} → ${r.moneda.ifEmpty { "-" }}" }
        }
        return out
    }
}
