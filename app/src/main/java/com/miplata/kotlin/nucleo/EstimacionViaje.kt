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

        fun pregunta(desde: String, destino: String, dias: Int, kmIda: Double): String = """
Voy de vacaciones en auto (Fiat Duna, nafta súper) desde "$desde" hasta "$destino", Argentina${if (kmIda > 0) " (unos ${kmIda.toLong()} km de ida)" else ""}, $dias días, somos $PERSONAS personas adultas.
Buscá en internet precios ACTUALES (de este mes o lo más reciente posible) y estimá, en pesos argentinos, un gasto NORMAL de clase media: sin lujos, pero tampoco lo más barato posible.
1) comida_dia: comida para las $PERSONAS personas por día (desayuno, almuerzo y cena, mezclando súper, rotisería y alguna comida afuera).
2) salidas_dia: salidas y paseos para las $PERSONAS por día (un helado, un café, alguna excursión barata o entrada, promedio por día).
3) alojamiento_noche: departamento, cabaña u hotel sencillo para $PERSONAS por noche en temporada en "$destino".
4) peajes_ida: suma de TODOS los peajes en auto en el camino de ida (0 si no hay).
5) nafta_super: precio del litro de nafta súper en la zona.
Respondé SOLO con este JSON, sin nada más (números enteros, sin puntos de miles):
{"comida_dia":0,"salidas_dia":0,"alojamiento_noche":0,"peajes_ida":0,"nafta_super":0,"explicacion":"en 2 o 3 frases, de dónde salen los números y de qué fecha son"}
""".trim()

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
