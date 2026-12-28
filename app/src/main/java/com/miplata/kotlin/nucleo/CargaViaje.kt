package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 📥 Datos del viaje que llegan listos en un link privado: la app los carga sola, sin escribir nada.
   Van en el link y no en el programa, porque el programa es público. Cargarlos dos veces deja todo igual. */
data class CargaViaje(
    /** Parte del nombre del destino, para no cargarlos en otro viaje. */
    val lugar: String,
    val fechaIda: String = "", val noches: Int = 0,
    /** Dólares comprados con plata del viaje (0 = no se cargan). */
    val dolares: Double = 0.0, val pesosPagados: Double = 0.0,
    /** El alojamiento entero, en dólares (0 = no se carga). */
    val alojTotal: Double = 0.0, val alojPagado: Boolean = false, val alojDir: String = "",
    /** El día en que compraron y pagaron. */
    val fecha: String = "",
    /** 💰 Con cuántos pesos arrancaron (0 = no se carga). Si viene, la cuenta de la plata empieza de nuevo desde ahí. */
    val arranque: Double = 0.0,
    /** En qué banco están los pesos y los dólares. */
    val donde: String = "",
    /** 🛒 Lo que falta comprar antes de salir, por moneda. */
    val falta: Map<String, Double> = emptyMap(),
    /** 📱 Cuántos dólares van a llevar en Prex (0 = no se carga). */
    val prex: Double = 0.0,
    /** 🏦 Lo que tenían el día del link, por moneda: solo para reponer una compra de dólares que se haya perdido (ver [compraPerdida]). */
    val tienen: Map<String, Double> = emptyMap(),
    /** No compran acá la moneda de allá: cambian dólares al cruzar. */
    val cambianAlla: Boolean = false,
    /** 👛 Lo que tienen, contado: la cuenta se acomoda para que les quede justo eso. Se aplica una sola vez por [id]. */
    val contaron: Map<String, Double> = emptyMap(),
    /** Para no aplicar dos veces lo contado, aunque vuelvan a tocar el link. */
    val id: String = "",
    /** Cuánto dan allá por un dólar (0 = no se carga). */
    val porDolar: Double = 0.0,
    /** 💳 El primer tanque va con la tarjeta de Mariela. */
    val tanqueMariela: Boolean = false,
    /** 🧳 Lo que ya está listo de la Lista para salir (parte del texto). Lo que no está en la lista se suma, tildado. */
    val hechos: List<String> = emptyList(),
) {
    fun esPara(v: Vacaciones) = v.destino.contains(lugar, true)

    /** El viaje con la fecha, las noches y el alojamiento puestos. Lo demás queda como estaba. */
    fun enElViaje(v: Vacaciones): Vacaciones {
        val dias = if (noches > 0) noches else v.dias
        val a = v.alojamiento
        val rubros = if (alojTotal <= 0) v.rubros else {
            val nuevo = (a ?: Rubro("Alojamiento (por noche)", 0.0, true)).copy(monto = Vacaciones.porNoche(alojTotal, dias), porDia = true, extranjera = false, moneda = "USD")
            if (a == null) v.rubros + nuevo else v.rubros.map { if (it === a) nuevo else it }
        }
        return v.copy(dias = dias, fechaIda = fechaIda.ifEmpty { v.fechaIda }, rubros = rubros,
            alojPagado = v.alojPagado || (alojPagado && alojTotal > 0), alojDir = alojDir.ifEmpty { v.alojDir }, tanqueMariela = v.tanqueMariela || tanqueMariela)
    }

    /** La lista con lo que ya está hecho tildado. Tildar dos veces no cambia nada. */
    fun enLaLista(l: ListaSalir): ListaSalir = hechos.fold(l) { a, t ->
        if (a.grupos.any { g -> g.items.any { t.lowercase() in it.t.lowercase() } })
            a.copy(grupos = a.grupos.map { g -> g.copy(items = g.items.map { if (t.lowercase() in it.t.lowercase()) it.copy(hecho = true) else it }) })
        else {
            val i = a.grupos.indexOfFirst { it.n == "El auto" }.coerceAtLeast(0)
            a.copy(grupos = a.grupos.mapIndexed { j, g -> if (i == j) g.copy(items = g.items + ItemLista(t, hecho = true)) else g })
        }
    }

    enum class Compra { NUEVA, YA_ESTABA, CORREGIDA, NO_TOCADA }

    /** La compra de dólares, sin duplicarla: si ya hay una igual queda, si tiene los mismos dólares con otro precio se corrige,
        y si cargaron otra cosa (otra compra, o dólares a mano en "Con cuánto salimos") no se toca. */
    fun compra(inicio: Map<String, Double>, cambios: List<EnElCamino.Cambio>): Pair<List<EnElCamino.Cambio>, Compra> {
        val mia = EnElCamino.Cambio("ARS", pesosPagados, "USD", dolares, fecha)
        val compras = cambios.filter { it.de == "ARS" && it.a == "USD" }
        val igual = compras.firstOrNull { Math.abs(it.montoA - dolares) < 0.5 }
        return when {
            dolares <= 0 || pesosPagados <= 0 -> cambios to Compra.NO_TOCADA
            igual != null && Math.abs(igual.montoDe - pesosPagados) < 1 -> cambios to Compra.YA_ESTABA
            igual != null -> cambios.map { if (it === igual) mia.copy(fecha = igual.fecha) else it } to Compra.CORREGIDA
            compras.isNotEmpty() || (inicio["USD"] ?: 0.0) > 0 -> cambios to Compra.NO_TOCADA
            else -> cambios + mia to Compra.NUEVA
        }
    }

    /** 🛒 Lo que falta comprar, descontando lo que ya anotaron que compraron con pesos además de los dólares del link.
        [quedan] = lo que tienen ahora: los de allá que ya estén ahí tampoco faltan, aunque no hayan anotado la compra. */
    fun faltaTras(cambios: List<EnElCamino.Cambio>, quedan: Map<String, Double>): Map<String, Double> = falta.mapValues { (m, n) ->
        val anotado = cambios.filter { it.de == "ARS" && it.a == m }.sumOf { it.montoA }
        val compraron = if (m == "USD") anotado - dolares else maxOf(anotado, quedan[m] ?: 0.0)
        (n - compraron.coerceAtLeast(0.0)).coerceAtLeast(0.0)
    }

    /** La compra de dólares que falta en la cuenta: ahora hay menos dólares y más pesos que el día del link, a un precio razonable.
        null = está todo, o la diferencia es otra cosa (gastaron, vendieron dólares) y no se toca. */
    fun compraPerdida(quedan: Map<String, Double>, cambios: List<EnElCamino.Cambio>, dolar: Double): EnElCamino.Cambio? {
        val usd = (tienen["USD"] ?: return null) - (quedan["USD"] ?: 0.0); val ars = (quedan["ARS"] ?: 0.0) - (tienen["ARS"] ?: return null)
        if (usd < 1 || ars < 1 || dolar <= 0 || cambios.any { it.de == "USD" } || ars / usd !in dolar * 0.8..dolar * 1.2) return null
        return EnElCamino.Cambio("ARS", ars, "USD", usd, fecha)
    }

    fun aLink(): String = MARCA + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(JsonObject(mapOf(
        "lugar" to JsonPrimitive(lugar), "ida" to JsonPrimitive(fechaIda), "noches" to JsonPrimitive(noches),
        "usd" to JsonPrimitive(dolares), "ars" to JsonPrimitive(pesosPagados),
        "aloj" to JsonPrimitive(alojTotal), "pag" to JsonPrimitive(alojPagado), "dir" to JsonPrimitive(alojDir), "f" to JsonPrimitive(fecha),
        "arr" to JsonPrimitive(arranque), "donde" to JsonPrimitive(donde), "falta" to JsonObject(falta.mapValues { JsonPrimitive(it.value) }),
        "prex" to JsonPrimitive(prex), "tienen" to JsonObject(tienen.mapValues { JsonPrimitive(it.value) }),
        "alla" to JsonPrimitive(cambianAlla), "cont" to JsonObject(contaron.mapValues { JsonPrimitive(it.value) }), "id" to JsonPrimitive(id),
        "pd" to JsonPrimitive(porDolar), "tm" to JsonPrimitive(tanqueMariela), "hechos" to JsonArray(hechos.map { JsonPrimitive(it) }),
    )).toString().toByteArray())

    companion object {
        /** Lo que va en el link justo antes de los datos. */
        const val MARCA = "cargar="

        /** Los datos que trae el link (o un texto con el link adentro). null = no trae, o están mal. */
        fun leer(texto: String): CargaViaje? = runCatching {
            val b = Regex(MARCA + "([A-Za-z0-9_-]{8,4000})").find(texto)?.groupValues?.get(1) ?: return null
            val o = Json.parseToJsonElement(String(java.util.Base64.getUrlDecoder().decode(b))).jsonObject
            fun t(c: String) = (o[c] as? JsonPrimitive)?.contentOrNull ?: ""
            fun n(c: String) = ((o[c] as? JsonPrimitive)?.doubleOrNull ?: 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0
            fun montos(c: String) = (o[c] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.doubleOrNull ?: 0.0 }
                .filter { (m, x) -> Regex("[A-Z]{3}").matches(m) && x.isFinite() && x >= 0 }
            fun f(c: String) = t(c).takeIf { runCatching { java.time.LocalDate.parse(it) }.isSuccess } ?: ""
            CargaViaje(t("lugar"), f("ida"), n("noches").toInt().coerceIn(0, 60), n("usd"), n("ars"), n("aloj"),
                (o["pag"] as? JsonPrimitive)?.booleanOrNull == true, t("dir").take(120), f("f"),
                n("arr"), t("donde").take(30), montos("falta"), n("prex"), montos("tienen"),
                (o["alla"] as? JsonPrimitive)?.booleanOrNull == true, montos("cont"), t("id").take(20), n("pd"),
                (o["tm"] as? JsonPrimitive)?.booleanOrNull == true,
                (o["hechos"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.take(60)?.ifEmpty { null } }.take(20)).takeIf { it.lugar.isNotBlank() }
        }.getOrNull()
    }
}
