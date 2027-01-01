package com.miplata.kotlin.nucleo


/* 🚗 En el camino: durante el viaje, lo que dice el plan (paradas para cargar nafta, peajes) contra lo que pasó de verdad.
   Todo sale de lo que ya está guardado en el viaje: anda sin internet. */
object EnElCamino {
    /** La parada del primer tanque, cerca de casa. */
    const val SALIDA = "salida"
    /** El pago del alojamiento (no es una parada: se anota desde Alojamiento, aunque sea antes de salir). */
    const val ALOJAMIENTO = "aloj"

    /** Los tipos de gasto que se anotan en el camino. [clave] es lo que se guarda. */
    enum class Tipo(val clave: String, val icono: String, val nombre: String) {
        NAFTA("nafta", "⛽", "Nafta"), PEAJE("peaje", "🛣️", "Peaje"), COMIDA("comida", "🍽️", "Comida"),
        SUPER("super", "🛒", "Súper"), SALIDA("salida", "🎡", "Salida"), OTRO("otro", "🧾", "Otro");
        companion object {
            fun de(clave: String): Tipo? = entries.firstOrNull { it.clave == clave }
        }
    }

    /**
     * Un paso del plan: cargar nafta en tal lado, pagar tal peaje.
     * @param monto lo que dice el plan, en [moneda] (0 = el plan no sabe cuánto).
     * @param litros para la nafta: cuántos litros dice el plan.
     */
    data class Parada(val id: String, val tipo: Tipo, val titulo: String, val detalle: String, val monto: Double, val moneda: String,
                      val litros: Double = 0.0, val vuelta: Boolean = false)

    /** Las paradas del plan, en el orden en que van a pasar: salir lleno, llenar en Uspallata, peajes de ida,
        bencina allá antes de volver, peajes de vuelta y lo justo en Uspallata a la vuelta. */
    fun paradas(v: Vacaciones): List<Parada> {
        val vj = v.viaje?.takeIf { it.medio == Viaje.AUTO } ?: return emptyList()
        val lista = if (v.peajesDeLista) v.peajesDelCamino.orEmpty().filter { !it.sinPrecio } else emptyList()
        val plan = v.planCarga
        val pl = vj.precioLitro
        val desde = Ruta.corto(v.desde).substringBefore(',').ifBlank { "casa" }
        fun peaje(p: PeajesRuta.Peaje, i: Int, vuelta: Boolean) = Parada((if (vuelta) "pv" else "pi") + "$i:${p.nombre}", Tipo.PEAJE,
            "Peaje ${p.nombre}", p.donde, p.monto, p.moneda, vuelta = vuelta)
        /* ⛴️ las balsas se pagan como un peaje: una vez de ida y otra de vuelta */
        fun balsas(vuelta: Boolean) = v.balsas.filter { !it.sinPrecio }.let { if (vuelta) it.reversed() else it }.mapIndexed { i, b ->
            Parada((if (vuelta) "bv" else "bi") + "$i:${b.nombre}", Tipo.PEAJE, "Balsa ${b.nombre}", b.nota, b.monto, b.moneda, vuelta = vuelta) }
        val r = mutableListOf<Parada>()
        if (plan != null && vj.kmPorLitro > 0) {
            val usp = plan.ultimaEstacion
            /* lo que se gasta de casa a Uspallata (subiendo) es lo que se vuelve a cargar en Uspallata */
            val llano = plan.hastaUltima
            val uspVuelta = (plan.desdeUltima - plan.litrosAlla).coerceAtLeast(0.0)
            /* a la vuelta no hace falta llenar: con lo que gasta hasta casa alcanza, y los pesos rinden más */
            val vueltaJusta = Math.min(uspVuelta, Math.ceil(plan.aCasa - 1e-9))
            val salida = (plan.litrosAca - llano - (if (vj.idaYVuelta) uspVuelta else 0.0)).coerceAtLeast(0.0)
            r += Parada(SALIDA, Tipo.NAFTA, "Salir con el tanque lleno", "en $desde, lo que le falte", Math.round(salida * pl).toDouble(), "ARS", salida)
            r += Parada("usp-ida", Tipo.NAFTA, "Llenar en $usp", "es la última estación antes de la frontera", Math.round(llano * pl).toDouble(), "ARS", llano)
            lista.filter { it.vaDeIda }.forEachIndexed { i, p -> r += peaje(p, i, false) }
            r += balsas(false); if (vj.idaYVuelta) r += balsas(true)
            if (plan.litrosAlla > 0) r += Parada("alla", Tipo.NAFTA, "Cargar bencina allá", "antes de volver, en efectivo",
                Math.ceil(plan.litrosAlla * vj.precioAfuera), v.moneda, plan.litrosAlla, vuelta = true)
            if (vj.idaYVuelta) {
                lista.filter { it.vaDeVuelta }.reversed().forEachIndexed { i, p -> r += peaje(p, i, true) }
                r += Parada("usp-vuelta", Tipo.NAFTA, "Cargar lo justo en $usp", "a la vuelta, para llegar a casa con la reserva; el tanque lo llenan después",
                    Math.round(vueltaJusta * pl).toDouble(), "ARS", vueltaJusta, vuelta = true)
            }
        } else {
            val litros = v.litrosAca
            r += Parada(SALIDA, Tipo.NAFTA, "Salir con el tanque lleno", "en $desde", Math.round(litros * pl).toDouble(), "ARS", litros)
            lista.filter { it.vaDeIda }.forEachIndexed { i, p -> r += peaje(p, i, false) }
            r += balsas(false); if (vj.idaYVuelta) r += balsas(true)
            if (vj.idaYVuelta) lista.filter { it.vaDeVuelta }.reversed().forEachIndexed { i, p -> r += peaje(p, i, true) }
        }
        return r
    }

    /** ⛽ A qué parada del plan corresponde una carga anotada desde la pantalla Nafta ("" = a ninguna).
        Así, si el otro la marca en su teléfono, no queda anotada dos veces. */
    fun paradaDeCarga(paradas: List<Parada>, moneda: String, ida: Boolean, estacion: String): String {
        val id = when {
            moneda != "ARS" -> "alla"
            !ida -> "usp-vuelta"
            estacion.contains("uspallata", true) -> "usp-ida"
            else -> SALIDA
        }
        return if (paradas.any { it.id == id && it.tipo == Tipo.NAFTA }) id else ""
    }

    /** Un rubro de "Plan vs. real", en pesos. */
    data class Rubro(val clave: String, val icono: String, val nombre: String, val plan: Double, val real: Double) {
        val sobra: Double get() = plan - real
        val pasado: Boolean get() = real > plan + 0.5
    }

    /** A qué rubro del plan va cada tipo anotado (el súper va con la comida). */
    fun rubroDe(tipo: String): String = when (tipo) {
        "super" -> "comida"
        "nafta", "peaje", "comida", "salida", ALOJAMIENTO -> tipo
        else -> "otro"
    }

    /** El plan por rubro (en efectivo, sin el 30%) contra lo real. [reales] = (tipo, pesos) de cada gasto anotado.
        Los imprevistos no son un rubro: quedan en el total del plan como colchón. */
    fun comparar(v: Vacaciones, reales: List<Pair<String, Double>>): List<Rubro> {
        val plan = linkedMapOf<String, Pair<String, Double>>()
        val nombres = mapOf("nafta" to ("⛽" to "Nafta"), "peaje" to ("🛣️" to "Peajes"), "aloj" to ("🏡" to "Alojamiento"),
            "comida" to ("🍽️" to "Comida y súper"), "salida" to ("🎡" to "Salidas"), "otro" to ("🧾" to "Otros"))
        v.desglose().forEach { p ->
            val c = when (p.icono) { "⛽" -> "nafta"; "🛣️", "⛴️" -> "peaje"; "🏡", "🛏️" -> "aloj"; "🍽️" -> "comida"; "🎡" -> "salida"; "🧯" -> null; else -> "otro" }
            if (c != null) plan[c] = "" to ((plan[c]?.second ?: 0.0) + p.sinTarjeta)
        }
        val real = reales.groupBy({ rubroDe(it.first) }, { it.second }).mapValues { it.value.sum() }
        return nombres.keys.filter { (plan[it]?.second ?: 0.0) > 0.5 || (real[it] ?: 0.0) > 0.5 }.map { c ->
            Rubro(c, nombres[c]!!.first, nombres[c]!!.second, plan[c]?.second ?: 0.0, real[c] ?: 0.0)
        }
    }

    /** Lo que llevan encima de cada moneda: con lo que salieron, más lo que cambiaron, menos lo que gastaron. */
    data class Cambio(val de: String, val montoDe: Double, val a: String, val montoA: Double, val fecha: String = "")

    fun bolsillo(inicio: Map<String, Double>, gastos: List<Pair<String, Double>>, cambios: List<Cambio>): Map<String, Double> {
        val r = linkedMapOf<String, Double>()
        inicio.forEach { (m, n) -> r[m] = (r[m] ?: 0.0) + n }
        cambios.forEach { c -> r[c.de] = (r[c.de] ?: 0.0) - c.montoDe; r[c.a] = (r[c.a] ?: 0.0) + c.montoA }
        gastos.forEach { (m, n) -> r[m] = (r[m] ?: 0.0) - n }
        return r
    }

    /** Para lo que se anotó sin tipo (desde Gastos o la cámara): lo adivina por el nombre. */
    fun adivinar(nombre: String): String {
        val n = nombre.lowercase()
        fun hay(vararg p: String) = p.any { it in n }
        return when {
            hay("nafta", "bencina", "ypf", "copec", "shell", "axion", "petrobras", "combustible", "carga") -> "nafta"
            hay("peaje", "balsa", "barcaza", "transbordador", "ferry") -> "peaje"
            hay("jumbo", "lider", "líder", "unimarc", "tottus", "santa isabel", "súper", "super", "almac", "carrefour", "vea") -> "super"
            hay("cena", "almuerzo", "desayuno", "merienda", "comida", "resto", "café", "cafe", "helado", "empanada", "pizza", "parrilla") -> "comida"
            hay("entrada", "paseo", "excursi", "museo", "salida", "playa", "parque") -> "salida"
            else -> "otro"
        }
    }

    /** El día del viaje (1 = el día que salen). null = todavía no salieron o ya volvieron. */
    fun diaDelViaje(v: Vacaciones, hoy: String): Int? {
        val dia = runCatching { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(v.fechaIda), java.time.LocalDate.parse(hoy)).toInt() + 1 }
            .getOrNull() ?: return null
        return dia.takeIf { it in 1..(v.diasViaje + 1) }
    }
}
