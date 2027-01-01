package com.miplata.kotlin.nucleo

/* 🍽️ Comer cerca: abre Google Maps ya buscando (gratis, sin clave). La página de Mariela hace lo mismo
   (herramientas/web-viaje/inicio.js, COMER): si se cambia una búsqueda acá, cambiarla allá. */
object ComerCerca {
    class Opcion(val icono: String, val nombre: String, val busca: String)

    val OPCIONES = listOf(
        Opcion("🦐", "Mariscos y pescado", "restaurante de mariscos"),
        Opcion("🍛", "Menú del día", "restaurante menú del día"),
        Opcion("🥟", "Empanadas", "empanadas"),
        Opcion("☕", "Café y algo dulce", "cafetería"))

    /** De viaje, sin lugar: Maps busca donde está el teléfono. Antes de salir, en la ciudad a la que van. */
    fun link(o: Opcion, destino: String, enViaje: Boolean): String {
        val ciudad = destino.substringBefore(',').trim()
        val q = if (enViaje || ciudad.isEmpty()) o.busca else "${o.busca} en $ciudad"
        return "https://www.google.com/maps/search/?api=1&query=" + java.net.URLEncoder.encode(q, "UTF-8").replace("+", "%20")
    }
}
