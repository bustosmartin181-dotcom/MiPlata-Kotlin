package com.miplata.kotlin.nucleo

/* 💡 Cuánto se gasta allá, para cuando no tenés ni idea. Son valores de REFERENCIA para 2 personas por día,
   en la moneda del lugar, armados con precios publicados (no es una cotización: se puede cambiar todo).
   Chile, dic 2026: menú del día 8.000 a 9.900 por persona, pizza con bebida 18.000,
   cena para dos en un restaurante medio 45.000. Las salidas son una estimación. */
object GuiaGastos {
    data class Nivel(val icono: String, val nombre: String, val comida: Double, val salidas: Double, val detalle: String)

    val CHILE = listOf(
        Nivel("🛒", "Cuidando", 25_000.0, 5_000.0, "Desayuno y cena cocinados con compras del súper; almuerzo liviano o vianda"),
        Nivel("🍽️", "Normal", 42_000.0, 15_000.0, "Desayuno en el depto, menú del día al mediodía y algunas cenas afuera"),
        Nivel("🦐", "Dándose gustos", 75_000.0, 30_000.0, "Cafetería, almuerzo y cena en restaurantes"),
    )
    /** Costa Atlántica argentina (y de referencia para viajes por Argentina), en pesos. */
    val ARGENTINA = listOf(
        Nivel("🛒", "Cuidando", 35_000.0, 10_000.0, "Compras de súper y verdulería, cocinando en el depto"),
        Nivel("🍽️", "Normal", 65_000.0, 25_000.0, "Almuerzo rápido, minutas o rotisería y alguna salida de noche"),
        Nivel("🦐", "Dándose gustos", 120_000.0, 45_000.0, "Restaurantes, parrillas, cafetería y balneario o espectáculos"),
    )
    const val FUENTE = "Referencia de diciembre de 2026 para 2 personas con cocina en el alojamiento (Gemini). Se puede cambiar todo."

    /** Los niveles para esa moneda. Vacío = todavía no hay guía para ese país. */
    fun para(moneda: String): List<Nivel> = when (moneda) { "CLP" -> CHILE; "ARS" -> ARGENTINA; else -> emptyList() }
    fun para(moneda: String, lat: Double, lon: Double): List<Nivel> = if (moneda == "ARS" && enPatagonia(lat, lon)) PATAGONIA else para(moneda)

    /** ¿Queda en la Patagonia argentina (Neuquén, Río Negro, Chubut, Santa Cruz, Tierra del Fuego)? Más o menos. */
    fun enPatagonia(lat: Double, lon: Double): Boolean = lat < -41.0 || (lat < -40.0 && lon < -62.5) || (lat < -37.0 && lon < -67.5)

    /** La comida un 10% más cara que en la guía de Argentina: en octubre de 2026 el mismo changuito salía entre 5% y 10% más
        en las cinco provincias de la Patagonia que en el interior de Buenos Aires (Analytica, iProfesional 19/11/2026). */
    val PATAGONIA = ARGENTINA.map { it.copy(comida = Math.round(it.comida * 1.10 / 500) * 500.0) }
}
