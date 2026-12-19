package com.miplata.kotlin.nucleo

/* 💡 Cuánto se gasta allá, para cuando no tenés ni idea. Son valores de REFERENCIA para 2 personas por día,
   en la moneda del lugar, armados con precios publicados (no es una cotización: se puede cambiar todo).
   Chile, dic 2026: menú del día 8.000 a 9.900 por persona, pizza con bebida 18.000,
   cena para dos en un restaurante medio 45.000. Las salidas son una estimación. */
object GuiaGastos {
    data class Nivel(val icono: String, val nombre: String, val comida: Double, val salidas: Double, val detalle: String)

    /* Chile (dic 2026, base La Serena / Coquimbo). Precios publicados: menú del día 9.900, hamburguesa 7.700-9.900,
       empanada de horno 3.200-3.600, desayuno completo ~8.000, café 2.500-3.500, salmón 14.200, "la once" para dos 9.800-17.000.
       Súper para 2 cocinando desayuno y cena: unos 12.000-15.000 por día. */
    val CHILE = listOf(
        Nivel("🛒", "Cuidando", 34_000.0, 6_000.0, "Desayuno y cena cocinados con compras del súper; almuerzo liviano afuera (empanadas, sándwich)"),
        Nivel("🍽️", "Normal", 50_000.0, 15_000.0, "Desayuno en el depto, menú del día al mediodía y algunas cenas afuera"),
        Nivel("🦐", "Dándose gustos", 85_000.0, 30_000.0, "Cafetería, almuerzo y cena en restaurantes"),
    )
    /** La guía de Chile que traía la app hasta 1.0.317 (para pasar a la nueva los viajes que la tenían elegida). */
    val CHILE_VIEJA = listOf(
        Nivel("🛒", "Cuidando", 25_000.0, 5_000.0, ""), Nivel("🍽️", "Normal", 42_000.0, 15_000.0, ""), Nivel("🦐", "Dándose gustos", 75_000.0, 30_000.0, ""))

    /** 📍 Una zona con precios distintos a la base del país. */
    data class Zona(val nombre: String, val factor: Double, val porQue: String)

    private val ZONAS_CHILE = listOf(
        listOf("viña", "vina del mar", "valparaíso", "valparaiso", "concón", "concon", "reñaca", "renaca", "quintero", "quilpué", "villa alemana") to
            Zona("Viña del Mar y alrededores", 1.05, "Comer afuera sale un 8% más que en La Serena y el súper un poco menos: en total, un 5% más."),
        listOf("la serena", "coquimbo", "tongoy", "guanaqueros") to
            Zona("La Serena y Coquimbo", 1.0, "Es la base de la guía: los precios publicados de La Serena."),
    )
    const val FUENTE_ZONAS = "Comparación de precios de restaurantes y súper entre ciudades de Chile (mylifeelsewhere.com, 2026) y precios de cartas de La Serena (Tiempo de San Juan, oct 2025) y Viña (Canal 26, ene 2026)."

    /** La zona del destino (null = no la tengo: se usa la base del país). */
    fun zona(moneda: String, destino: String): Zona? {
        if (moneda != "CLP") return null
        val d = destino.lowercase()
        return ZONAS_CHILE.firstOrNull { (claves, _) -> claves.any { it in d } }?.second
    }

    /** Costa Atlántica argentina (y de referencia para viajes por Argentina), en pesos. */
    val ARGENTINA = listOf(
        Nivel("🛒", "Cuidando", 35_000.0, 10_000.0, "Compras de súper y verdulería, cocinando en el depto"),
        Nivel("🍽️", "Normal", 65_000.0, 25_000.0, "Almuerzo rápido, minutas o rotisería y alguna salida de noche"),
        Nivel("🦐", "Dándose gustos", 120_000.0, 45_000.0, "Restaurantes, parrillas, cafetería y balneario o espectáculos"),
    )
    const val FUENTE = "Referencia de diciembre de 2026 para 2 personas con cocina en el alojamiento, con precios publicados de cartas y súper. Se puede cambiar todo."

    /** Los niveles para esa moneda. Vacío = todavía no hay guía para ese país. */
    fun para(moneda: String): List<Nivel> = when (moneda) { "CLP" -> CHILE; "ARS" -> ARGENTINA; else -> emptyList() }

    /** Los niveles ajustados al lugar (redondeados a 500). */
    fun para(moneda: String, destino: String): List<Nivel> {
        val f = zona(moneda, destino)?.factor ?: 1.0
        fun r(x: Double) = Math.round(x * f / 500.0) * 500.0
        return para(moneda).map { if (f == 1.0) it else it.copy(comida = r(it.comida), salidas = r(it.salidas)) }
    }

    /** Si el viaje tenía elegido un nivel de la guía vieja de Chile, lo pasa al mismo nivel de la guía nueva (del lugar). */
    fun actualizar(v: Vacaciones): Vacaciones {
        if (v.moneda != "CLP" || (v.guia.isNotEmpty() && v.guiaMoneda == v.moneda)) return v
        val ic = v.rubros.indexOfFirst { it.viaje == null && it.n.trim().startsWith("Comida", true) }
        val isal = v.rubros.indexOfFirst { it.viaje == null && it.n.trim().startsWith("Salidas", true) }
        if (ic < 0 || isal < 0) return v
        fun enRubro(r: Rubro, x: Double) = if (r.extranjera || !v.usaOtraMoneda) x else Math.round(x * v.factorMoneda).toDouble()
        fun igual(r: Rubro, x: Double) = Math.abs(r.monto - enRubro(r, x)) < 2
        val c = v.rubros[ic]; val sa = v.rubros[isal]
        val i = CHILE_VIEJA.indexOfFirst { igual(c, it.comida) && igual(sa, it.salidas) }
        if (i < 0) return v
        val n = para(v.moneda, v.destino)[i]
        return v.copy(rubros = v.rubros.mapIndexed { j, r -> when (j) { ic -> r.copy(monto = enRubro(r, n.comida)); isal -> r.copy(monto = enRubro(r, n.salidas)); else -> r } })
    }
}
