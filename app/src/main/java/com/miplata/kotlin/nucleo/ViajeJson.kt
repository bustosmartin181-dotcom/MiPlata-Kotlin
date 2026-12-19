package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🤖 Exportar el viaje como JSON fácil de leer para pasárselo a Gemini (u otra IA), que actualice los precios
   viejos, y volver a importarlo. Solo van los datos que se pueden editar; lo demás (la ruta, el alojamiento,
   los peajes de la lista) queda como está. Al importar se lee con cuidado: lo que no se entiende se ignora. */
object ViajeJson {
    val INSTRUCCIONES = """
        Sos un asistente de viajes. Abajo va un viaje armado con la app Mis vacaciones, en JSON, con los valores que la app usa
        para calcular. Buscá en internet los datos de HOY y actualizá los que estén viejos:
        - dolarOficialVenta: dólar oficial en bancos de Argentina (venta, Banco Nación).
        - pesosPorUnidadMonedaAlla: cuántos pesos argentinos vale 1 unidad de la moneda de allá, al oficial.
        - casaDeCambio.monedaAllaPorDolarEnCasaDeCambioAlla: cuánta moneda de allá te dan por 1 dólar en una casa de cambio del destino.
        - casaDeCambio.pesosArgentinosPor1MonedaAllaComprandoEnArgentina: cuántos pesos argentinos cuesta 1 unidad de la moneda de allá en una casa de cambio de Mendoza (en efectivo).
        - auto.precioLitroArgentina: nafta súper en la zona de salida. auto.precioLitroAlla: bencina 93 en el destino, en su moneda.
        - peajes[].tarifa: tarifa de auto de cada peaje, en su moneda (si es null, buscala).
        - gastos[].monto: lo que se gasta allá. Los que tienen porDia=true son POR DÍA para todo el grupo (somos 2 adultos), en su moneda.
          Revisalos y corregilos si están fuera de precio para la temporada.
        - imprevistosPorciento: cuánto se suma por las dudas (normal 5 a 15).
        - guiaGastos.niveles: los 3 niveles que la app propone (Cuidando, Normal, Dándose gustos), comida y salidas POR DÍA para 2,
          en la moneda de allá, con una frase en "detalle" de cómo se come en ese nivel.
        Tené en cuenta que el alojamiento tiene cocina: compramos en el súper y cocinamos varias comidas, sobre todo en "Cuidando" y "Normal".
        NO cambies destino, desde, fechaIda, noches, los nombres ni los km. No agregues ni saques peajes. Devolveme SOLO el JSON completo,
        con la misma forma y las mismas claves, sin texto antes ni después. En "notasGemini" contá en pocas frases qué cambiaste y de dónde sacaste cada dato.
    """.trimIndent()

    /** Valores de la pantalla Cambio que no se guardan en el viaje (0 = no se sabe). */
    data class Extras(val porDolarAlla: Double = 0.0, val pesosAca: Double = 0.0)

    private val bonito = Json { prettyPrint = true }

    /** El viaje como JSON para editar. */
    fun exportar(v: Vacaciones, extras: Extras = Extras()): JsonObject {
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
            if (v.usaOtraMoneda) putJsonObject("casaDeCambio") {
                put("monedaAllaPorDolarEnCasaDeCambioAlla", extras.porDolarAlla)
                put("pesosArgentinosPor1MonedaAllaComprandoEnArgentina", extras.pesosAca)
            }
            v.peajesDelCamino?.let { lista -> putJsonArray("peajes") {
                lista.forEach { p -> addJsonObject {
                    put("nombre", p.nombre); put("donde", p.donde); put("moneda", p.moneda)
                    put("tarifa", if (p.sinPrecio) null else p.monto)
                    put("sentido", when (p.sentido) { PeajesRuta.Sentido.IDA -> "solo ida"; PeajesRuta.Sentido.VUELTA -> "solo vuelta"; else -> "ida y vuelta" })
                } }
            } }
            v.guiaGastos.takeIf { it.isNotEmpty() }?.let { g -> putJsonObject("guiaGastos") {
                put("moneda", v.moneda)
                putJsonArray("niveles") { g.forEach { n -> addJsonObject {
                    put("nombre", n.nombre); put("comidaPorDia", n.comida); put("salidasPorDia", n.salidas); put("detalle", n.detalle)
                } } }
            } }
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
    fun paraGemini(v: Vacaciones, extras: Extras = Extras()): String = INSTRUCCIONES + "\n\n" + bonito.encodeToString(JsonObject.serializer(), exportar(v, extras))

    /** El primer { … } del texto (Gemini a veces lo devuelve entre ``` o con una frase antes). */
    fun extraerJson(texto: String): JsonObject? {
        val i = texto.indexOf('{'); val f = texto.lastIndexOf('}')
        if (i < 0 || f <= i) return null
        return runCatching { Json.parseToJsonElement(texto.substring(i, f + 1)).jsonObject }.getOrNull()
    }

    sealed class Resultado {
        data class Bien(val viaje: Vacaciones, val cambios: List<String>, val notas: String, val extras: Extras = Extras()) : Resultado()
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
    fun importar(actual: Vacaciones, texto: String, extrasActuales: Extras = Extras()): Resultado {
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
        /* las tarifas de los peajes: solo los que ya están en el camino; se guardan si difieren de la lista de la app */
        (o["peajes"] as? JsonArray)?.let { lista ->
            val fabrica = v.peajesDeFabrica.orEmpty()
            var tarifas = v.tarifas
            lista.mapNotNull { it as? JsonObject }.forEach { p ->
                val nombre = p.t("nombre")?.trim() ?: return@forEach
                val base = fabrica.firstOrNull { it.nombre.equals(nombre, true) } ?: return@forEach
                val nueva = ok(p.d("tarifa"), if (base.moneda == "ARS") 1e6 else 1e7) ?: return@forEach
                tarifas = if (!base.sinPrecio && Math.abs(nueva - base.monto) < 0.5) tarifas - base.nombre else tarifas + (base.nombre to nueva)
            }
            v = v.copy(tarifas = tarifas)
        }
        /* la guía Cuidando / Normal / Dándose gustos */
        ((o["guiaGastos"] as? JsonObject)?.get("niveles") as? JsonArray)?.let { lista ->
            val base = v.guiaGastos
            if (base.isNotEmpty()) {
                val nueva = base.map { n ->
                    val g = lista.mapNotNull { it as? JsonObject }.firstOrNull { it.t("nombre")?.trim().equals(n.nombre, true) } ?: return@map n
                    n.copy(comida = ok(g.d("comidaPorDia"), 1e9) ?: n.comida, salidas = ok(g.d("salidasPorDia"), 1e9) ?: n.salidas,
                        detalle = g.t("detalle")?.trim()?.takeIf { it.isNotEmpty() && it.length < 300 } ?: n.detalle)
                }
                v = if (nueva == GuiaGastos.para(v.moneda, v.destino)) v.copy(guia = emptyList(), guiaMoneda = "") else v.copy(guia = nueva, guiaMoneda = v.moneda)
            }
        }
        /* la casa de cambio */
        var extras = extrasActuales
        (o["casaDeCambio"] as? JsonObject)?.let { c ->
            extras = Extras(ok(c.d("monedaAllaPorDolarEnCasaDeCambioAlla"), 1e7)?.takeIf { it > 0 } ?: extras.porDolarAlla,
                ok(c.d("pesosArgentinosPor1MonedaAllaComprandoEnArgentina"), 1e6)?.takeIf { it > 0 } ?: extras.pesosAca)
        }
        val lista = cambios(actual, v).toMutableList()
        fun ver(nombre: String, a: Double, b: Double) { if (Math.abs(a - b) > 1e-9) lista += "$nombre: ${n(a)} → ${n(b)}" }
        ver("🏦 ${actual.moneda} por dólar en la casa de cambio de allá", extrasActuales.porDolarAlla, extras.porDolarAlla)
        ver("🏦 1 ${actual.moneda} comprado acá, en pesos", extrasActuales.pesosAca, extras.pesosAca)
        return Resultado.Bien(v, lista, o.t("notasGemini").orEmpty().trim(), extras)
    }

    private fun n(x: Double) = if (x % 1.0 == 0.0) String.format(java.util.Locale.US, "%,d", x.toLong()).replace(',', '.') else String.format(java.util.Locale.US, "%,.2f", x).replace(',', 'x').replace('.', ',').replace('x', '.')

    /** Lo que cambió, en palabras ("⛽ Litro de súper: $ 2.150 → $ 2.230"). */
    fun cambios(antes: Vacaciones, despues: Vacaciones): List<String> {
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
        val pa = antes.peajesDelCamino.orEmpty()
        despues.peajesDelCamino.orEmpty().forEach { p ->
            val q = pa.firstOrNull { it.nombre == p.nombre } ?: return@forEach
            if (q.sinPrecio != p.sinPrecio || Math.abs(q.monto - p.monto) > 1e-9)
                out += "🛣️ ${p.nombre}: ${if (q.sinPrecio) "sin precio" else n(q.monto)} → ${if (p.sinPrecio) "sin precio" else n(p.monto)} ${p.moneda}"
        }
        val ga = antes.guiaGastos
        despues.guiaGastos.forEach { n ->
            val q = ga.firstOrNull { it.nombre == n.nombre } ?: return@forEach
            if (q.comida != n.comida) out += "${n.icono} ${n.nombre}, comida por día: ${n(q.comida)} → ${n(n.comida)} ${despues.moneda}"
            if (q.salidas != n.salidas) out += "${n.icono} ${n.nombre}, salidas por día: ${n(q.salidas)} → ${n(n.salidas)} ${despues.moneda}"
            if (q.detalle != n.detalle) out += "${n.icono} ${n.nombre}: «${n.detalle}»"
        }
        despues.rubros.filter { it.viaje == null }.forEach { r ->
            val viejo = antes.rubros.firstOrNull { it.viaje == null && it.n.trim().equals(r.n.trim(), true) }
            if (viejo == null) out += "➕ ${r.n}: ${n(r.monto)}"
            else { ver("• ${r.n}", viejo.monto, r.monto); if (viejo.moneda != r.moneda) out += "• ${r.n}: moneda ${viejo.moneda.ifEmpty { "-" }} → ${r.moneda.ifEmpty { "-" }}" }
        }
        return out
    }
}
