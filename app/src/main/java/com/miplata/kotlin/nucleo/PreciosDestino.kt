package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🔎 Precios del destino al día: los arma todos los días el robot de GitHub (robot-precios/) con lo que la gente
   publica en TikTok y en la web, y Mis vacaciones los baja con wifi (precios-vina.json). Acá se leen y se arma
   "tu día allá": 2 adultos, depto con cocina, desayuno y cena en el depto, almuerzo afuera. */
object PreciosDestino {
    const val URL = "https://github.com/bustosmartin181-dotcom/MiPlata-Kotlin/releases/download/precios-vina/precios-vina.json"

    data class Fuente(val clp: Double, val tipo: String, val url: String?, val fecha: String?, val cita: String)
    data class Item(val clave: String, val nombre: String, val grupo: String, val precio: Double, val min: Double, val max: Double,
                    val n: Int, val antes: Double?, val fuentes: List<Fuente>)
    data class Descartado(val clave: String, val clp: Double, val tipo: String, val fecha: String?, val motivo: String)
    /** Una zona (Viña del Mar, Concón, Valparaíso, Reñaca): solo lo que se vio publicado EN esa zona
        (comer afuera y alojamiento por noche). Nunca trae precios prestados de otra. */
    data class Zona(val nombre: String, val items: List<Item>, val n: Int) {
        fun precio(clave: String): Double? = items.firstOrNull { it.clave == clave }?.precio
        fun item(clave: String): Item? = items.firstOrNull { it.clave == clave }
    }
    data class Lista(val actualizado: String, val destino: String, val publicaciones: Int, val items: List<Item>,
                     val descartados: List<Descartado>, val zonas: List<Zona> = emptyList()) {
        fun precio(clave: String): Double? = items.firstOrNull { it.clave == clave }?.precio
        /** La fuente más vieja de las que se usaron (yyyy-mm-dd), para decir "el más viejo es de hace N días". */
        val masVieja: String? get() = items.flatMap { it.fuentes }.mapNotNull { it.fecha }.minOrNull()
        /** Lo que más subió desde la vez anterior (solo si subió). */
        val masSubio: Item? get() = items.filter { (it.antes ?: 0.0) > 0 && it.precio > it.antes!! }.maxByOrNull { it.precio / it.antes!! }
    }

    /** ¿El robot sirve para este destino? Por ahora busca Viña del Mar y alrededores. */
    fun sirvePara(destino: String, moneda: String = ""): Boolean {
        if (moneda == "CLP") return true   // cualquier viaje a Chile: los precios de comida y súper son de todo Chile
        val d = java.text.Normalizer.normalize(destino.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return listOf("vina del mar", "valparaiso", "renaca", "concon").any { it in d }
    }

    private fun JsonObject.txt(k: String) = this[k]?.jsonPrimitive?.contentOrNull
    private fun JsonObject.num(k: String) = this[k]?.jsonPrimitive?.doubleOrNull

    /** Lee el archivo del robot. Lo que no entiende lo saltea; si no sirve nada, devuelve null. */
    private fun items(a: JsonArray?): List<Item> = a.orEmpty().mapNotNull { e ->
            val i = e as? JsonObject ?: return@mapNotNull null
            val precio = i.num("precio")?.takeIf { it > 0 } ?: return@mapNotNull null
            Item(i.txt("clave") ?: return@mapNotNull null, i.txt("nombre") ?: "", i.txt("grupo") ?: "", precio,
                i.num("min") ?: precio, i.num("max") ?: precio, i.num("n")?.toInt() ?: 1, i.num("antes"),
                i["fuentes"]?.jsonArray.orEmpty().mapNotNull { f ->
                    (f as? JsonObject)?.let { Fuente(it.num("clp") ?: 0.0, it.txt("tipo") ?: "web", it.txt("url"), it.txt("fecha"), it.txt("cita") ?: "") }
                })
        }

    fun leer(texto: String?): Lista? = runCatching {
        val o = Json.parseToJsonElement(texto ?: return null).jsonObject
        val items = items(o["items"]?.jsonArray)
        if (items.isEmpty()) return null
        val zonas = o["zonas"]?.jsonArray.orEmpty().mapNotNull { z ->
            (z as? JsonObject)?.let { Zona(it.txt("nombre") ?: return@mapNotNull null, items(it["items"]?.jsonArray), it.num("n")?.toInt() ?: 0) }
        }
        Lista(o.txt("actualizado") ?: "", o.txt("destino") ?: "", o.num("publicaciones")?.toInt() ?: 0, items,
            o["descartados"]?.jsonArray.orEmpty().mapNotNull { d ->
                (d as? JsonObject)?.let { Descartado(it.txt("clave") ?: "", it.num("clp") ?: 0.0, it.txt("tipo") ?: "web", it.txt("fecha"), it.txt("motivo") ?: "") }
            }, zonas)
    }.getOrNull()

    /* Si el robot no encontró algo, se usa este valor de referencia (CLP, dic 2026) y se avisa que es estimado. */
    private val REFERENCIA = mapOf(
        "pan_kg" to 2_400.0, "leche_l" to 1_150.0, "cafe_tarro" to 6_000.0, "manteca" to 2_800.0, "huevos_12" to 4_000.0,
        "menu_dia" to 9_500.0, "helado" to 3_500.0, "cafe" to 2_500.0, "pollo_kg" to 3_800.0, "tomate_kg" to 1_500.0,
        "fideos" to 1_100.0, "bebida_15" to 1_900.0, "micro" to 800.0,
        "cerveza" to 3_500.0, "empanada" to 3_500.0, "cafe_medialuna" to 4_000.0, "pizza" to 14_000.0,
        "plato_restaurante" to 12_000.0, "completo" to 3_000.0,
    )

    /** Una lista vacía: todo sale de los valores de referencia (cuando todavía no se bajaron precios). */
    val SIN_PRECIOS = Lista("", "", 0, emptyList(), emptyList())

    /** Un renglón de "tu día": cuánto es y si salió todo de precios de verdad o hubo que completar con referencia. */
    data class Renglon(val icono: String, val nombre: String, val monto: Double, val detalle: String, val todoReal: Boolean, val comida: Boolean = true,
                       val productos: List<Producto> = emptyList())
    /** Cada cosa que se compra ese día, con cuánto sale lo que usan (para sacar de a una lo que llevan de casa). */
    data class Producto(val icono: String, val nombre: String, val monto: Double, val detalle: String, val grupo: String)
    private val PRODUCTOS = mapOf(
        "pan_kg" to Triple("🥖", "Pan", "300 g"), "leche_l" to Triple("🥛", "Leche", "medio litro"), "cafe_tarro" to Triple("☕", "Café", "lo que se usa del tarro"),
        "manteca" to Triple("🧈", "Manteca", "20 g"), "huevos_12" to Triple("🥚", "Huevos", "2"), "menu_dia" to Triple("🍽️", "Menú del día", "2, afuera"),
        "helado" to Triple("🍦", "Helados", "2"), "cafe" to Triple("☕", "Café afuera", "2"), "pollo_kg" to Triple("🍗", "Pollo", "600 g"),
        "tomate_kg" to Triple("🍅", "Tomate", "medio kilo"), "fideos" to Triple("🍝", "Fideos", "medio paquete"), "bebida_15" to Triple("🥤", "Gaseosa", "una de litro y medio"),
        "micro" to Triple("🚌", "Micro", "2 viajes cada uno"))
    data class Dia(val renglones: List<Renglon>) {
        val total get() = renglones.sumOf { it.monto }
        /** Solo la comida (sin micro), para comparar con la guía "Comida por día". */
        val comida get() = renglones.filter { it.comida }.sumOf { it.monto }
    }

    /** Tu día allá, para los dos. Las cantidades son de un día normal cocinando en el depto. */
    fun dia(l: Lista): Dia {
        fun parte(vararg usos: Pair<String, Double>): Pair<Double, Boolean> {
            var real = true
            val s = usos.sumOf { (k, cant) -> (l.precio(k) ?: REFERENCIA.getValue(k).also { real = false }) * cant }
            return s to real
        }
        fun r(icono: String, nombre: String, detalle: String, comida: Boolean = true, vararg usos: Pair<String, Double>): Renglon {
            val (m, real) = parte(*usos)
            val productos = usos.map { u -> PRODUCTOS.getValue(u.first).let { (i, n, d) -> Producto(i, n, Math.round(parte(u).first / 10.0) * 10.0, d, nombre.substringBefore(':').substringBefore(' ')) } }
            return Renglon(icono, nombre, Math.round(m / 10.0) * 10.0, detalle, real, comida, productos)
        }
        val merienda = if (l.precio("helado") != null || l.precio("cafe") == null) "helado" else "cafe"
        return Dia(listOf(
            r("🍳", "Desayuno en el depto", "pan, leche, café, manteca y huevos (súper)", true,
                "pan_kg" to 0.3, "leche_l" to 0.5, "cafe_tarro" to 1.0 / 15, "manteca" to 1.0 / 10, "huevos_12" to 1.0 / 6),
            r("🍽️", "Almuerzo: menú del día x2", "el del medio de lo publicado, por persona", true, "menu_dia" to 2.0),
            r(if (merienda == "helado") "🍦" else "☕", if (merienda == "helado") "Merienda: 2 helados" else "Merienda: 2 cafés", "afuera", true, merienda to 2.0),
            r("🥘", "Cena cocinando", "pollo, tomate, fideos y una gaseosa (súper)", true,
                "pollo_kg" to 0.6, "tomate_kg" to 0.5, "fideos" to 0.5, "bebida_15" to 1.0),
            r("🚌", "Micro", "2 viajes cada uno", false, "micro" to 4.0),
        ))
    }

    /** Días entre una fecha (yyyy-mm-dd) y hoy; null si no se entiende. */
    fun diasDesde(fecha: String?, hoy: String): Long? = runCatching { Fechas.dia(hoy) - Fechas.dia(fecha!!.take(10)) }.getOrNull()

    /* 🎡 Salidas y paseos: ideas de lo que entra en la plata de salidas, con los mismos precios (para los dos). */
    data class Idea(val icono: String, val nombre: String, val monto: Double, val todoReal: Boolean)

    fun ideasSalidas(l: Lista): List<Idea> {
        fun idea(icono: String, nombre: String, vararg usos: Pair<String, Double>): Idea {
            var real = true
            val m = usos.sumOf { (k, cant) -> (l.precio(k) ?: REFERENCIA.getValue(k).also { real = false }) * cant }
            return Idea(icono, nombre, Math.round(m / 10.0) * 10.0, real)
        }
        return listOf(
            idea("🚌", "Ir y volver a Valparaíso en micro", "micro" to 4.0),
            idea("🥟", "Una empanada de pino cada uno en la playa", "empanada" to 2.0),
            idea("☕", "Café con medialuna para los dos", "cafe_medialuna" to 2.0),
            idea("🍺", "Un schop cada uno en la costanera", "cerveza" to 2.0),
            idea("🍕", "Una pizza familiar a la noche", "pizza" to 1.0),
            idea("🍽️", "Una cena afuera en restaurante", "plato_restaurante" to 2.0),
        ).sortedBy { it.monto }
    }

    /** Un ejemplo de cómo repartir [total] en todo el viaje: primero una de cada (de la más cara que entra a la más barata),
        después se repiten las baratas mientras alcance. Devuelve (idea, veces) y lo que sobra. */
    fun ejemploSalidas(ideas: List<Idea>, total: Double, maxVeces: Int = 5): Pair<List<Pair<Idea, Int>>, Double> {
        val veces = LinkedHashMap<Idea, Int>()
        var queda = total
        ideas.sortedByDescending { it.monto }.forEach { i -> if (i.monto in 1.0..queda) { veces[i] = 1; queda -= i.monto } }
        var sumo = true
        while (sumo) {
            sumo = false
            ideas.sortedBy { it.monto }.forEach { i ->
                val n = veces[i] ?: 0
                if (i.monto in 1.0..queda && n < maxVeces) { veces[i] = n + 1; queda -= i.monto; sumo = true }
            }
        }
        return ideas.filter { it in veces }.map { it to veces.getValue(it) } to queda
    }
}
