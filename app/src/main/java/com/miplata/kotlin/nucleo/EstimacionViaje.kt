package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🤖 Lo que la IA estima para el viaje (buscando en internet), para 2 personas y gastando "normal":
   ni lujo ni mochilero. Todo en pesos argentinos. 0 = no lo pudo estimar. */
data class EstimacionViaje(
    val comidaDia: Double,          // comida para 2 personas por día
    val salidasDia: Double,         // salidas y paseos para 2 por día
    val alojamientoNoche: Double,   // alojamiento para 2 por noche (depto/cabaña/hotel sencillo)
    val peajesIda: Double,          // todos los peajes del camino, solo ida, en auto
    val naftaSuper: Double,         // precio del litro de súper en la zona (por si la base oficial no responde)
    val explicacion: String,
    val fuentes: List<String> = emptyList(),
) {
    companion object {
        const val PERSONAS = 2

        /** hoy = "2026-12-15" (para que no use precios viejos); cambio = la cotización que tiene la app, ej.
            "1 CLP = $ 1,60 y 1 US$ = $ 1.450 (oficial)". Vacío = que la IA use la suya. */
        fun pregunta(desde: String, destino: String, dias: Int, kmIda: Double, hoy: String = "", cambio: String = ""): String = """
${if (hoy.isNotBlank()) "Hoy es $hoy. Usá precios de esta temporada, no de años anteriores.\n" else ""}Voy de vacaciones en auto (Fiat Duna, nafta súper) desde "$desde" hasta "$destino"${if (kmIda > 0) " (unos ${kmIda.toLong()} km de ida)" else ""}, $dias días, somos $PERSONAS personas adultas. Vivo en Argentina.
Buscá en internet precios ACTUALES (de este mes o lo más reciente posible) y estimá, en pesos argentinos, un gasto NORMAL de clase media: sin lujos, pero tampoco lo más barato posible.
1) comida_dia: comida para las $PERSONAS personas por día (desayuno, almuerzo y cena, mezclando súper, rotisería y alguna comida afuera).
2) salidas_dia: salidas y paseos para las $PERSONAS por día (un helado, un café, alguna excursión barata o entrada, promedio por día).
3) alojamiento_noche: departamento, cabaña u hotel sencillo para $PERSONAS por noche en temporada en "$destino".
4) peajes_ida: suma de TODOS los peajes en auto en el camino de ida (0 si no hay).
5) nafta_super: precio del litro de nafta súper en la zona.
${if (cambio.isNotBlank()) "Si el destino o parte del camino queda fuera de Argentina, pasá TODO a pesos argentinos con ESTE cambio, que es el real de hoy (no uses otro): $cambio. No hace falta repetirlo en la explicación."
  else "Si el destino o parte del camino queda fuera de Argentina, pasá TODO a pesos argentinos al cambio actual y decí en la explicación qué cambio usaste."}
Respondé SOLO con este JSON, sin nada más (números enteros, sin puntos de miles):
{"comida_dia":0,"salidas_dia":0,"alojamiento_noche":0,"peajes_ida":0,"nafta_super":0,"explicacion":"en 2 o 3 frases, de dónde salen los números y de qué fecha son"}
""".trim()

        fun leerNumero(e: JsonElement?): Double = numero(e)
        private fun numero(e: JsonElement?): Double {
            val p = e as? JsonPrimitive ?: return 0.0
            if (!p.isString) return p.doubleOrNull?.coerceAtLeast(0.0) ?: 0.0
            val t = p.content.filter { it.isDigit() || it == ',' || it == '.' }
            val limpio = if (t.contains(',')) t.replace(".", "").replace(',', '.') else if (Regex("\\.\\d{3}(\\.|$)").containsMatchIn(t)) t.replace(".", "") else t
            return limpio.toDoubleOrNull() ?: 0.0
        }

        /** Saca el JSON de la respuesta (aunque venga con texto o ```json alrededor). null = no se entendió. */
        fun leer(texto: String, fuentes: List<String> = emptyList()): EstimacionViaje? = runCatching {
            val i = texto.indexOf('{'); val f = texto.lastIndexOf('}')
            if (i < 0 || f <= i) return null
            val o = Json.parseToJsonElement(texto.substring(i, f + 1)).jsonObject
            val e = EstimacionViaje(numero(o["comida_dia"]), numero(o["salidas_dia"]), numero(o["alojamiento_noche"]),
                numero(o["peajes_ida"]), numero(o["nafta_super"]), o["explicacion"].texto()?.trim() ?: "", fuentes)
            e.takeIf { it.comidaDia > 0 || it.salidasDia > 0 || it.alojamientoNoche > 0 }
        }.getOrNull()
    }
}

/* 🔎 Opciones de alojamiento que encontró la IA buscando en varios sitios (las más baratas primero). */
data class OpcionAlojamiento(val nombre: String, val tipo: String, val precioNoche: Double, val mascotas: Boolean?, val sitio: String, val link: String) {
    companion object {
        fun pregunta(destino: String, ida: String, vuelta: String, dias: Int, mascota: Boolean): String = """
Buscá en internet alojamiento en "$destino" para 2 personas adultas, ${if (ida.length == 10) "del $ida al $vuelta" else "$dias noches en temporada de verano"}.
SOLO cabañas o departamentos (no hoteles caros)${if (mascota) ", que ACEPTEN MASCOTAS (perro)" else ""}.
Buscá en Booking, Airbnb, Trivago, Despegar, AlquilerArgentina y en la dirección de turismo del lugar, y elegí las 6 opciones MÁS BARATAS que encuentres, con precio por noche en pesos argentinos (si está en otro país, pasalo a pesos argentinos al cambio actual).
Respondé SOLO con este JSON, sin nada más (precios enteros sin puntos de miles; mascotas true, false o null si no se sabe; link a la página del alojamiento o a la búsqueda, "" si no tenés):
{"opciones":[{"nombre":"","tipo":"cabaña o departamento","precio_noche":0,"mascotas":null,"sitio":"","link":""}]}
""".trim()

        /** Lee la lista y la ordena de la más barata a la más cara (sin las que no tienen precio). */
        fun leer(texto: String): List<OpcionAlojamiento> = runCatching {
            val i = texto.indexOf('{'); val f = texto.lastIndexOf('}')
            if (i < 0 || f <= i) return emptyList()
            val o = Json.parseToJsonElement(texto.substring(i, f + 1)).jsonObject
            o.lista("opciones").mapNotNull { x ->
                val precio = EstimacionViaje.leerNumero(x["precio_noche"])
                val nombre = x["nombre"].texto()?.trim().orEmpty()
                if (precio <= 0 || nombre.isEmpty()) return@mapNotNull null
                val link = x["link"].texto()?.trim().orEmpty().takeIf { it.startsWith("http") } ?: ""
                OpcionAlojamiento(nombre, x["tipo"].texto()?.trim().orEmpty(), precio, (x["mascotas"] as? JsonPrimitive)?.booleanOrNull,
                    x["sitio"].texto()?.trim().orEmpty(), link)
            }.sortedBy { it.precioNoche }
        }.getOrDefault(emptyList())
    }
}
