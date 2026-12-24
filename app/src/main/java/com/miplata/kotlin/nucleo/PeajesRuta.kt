package com.miplata.kotlin.nucleo

/* 🛣️ Peajes y frontera para viajar en auto de Mendoza a Chile.
   No hay una API gratis de peajes, así que acá va la lista a mano, con de dónde salió cada precio y de cuándo es.
   Por ahora: cruzando por el Cristo Redentor y subiendo por la Ruta 5 Norte (Los Vilos, La Serena, Coquimbo).
   Los peajes de Chile se pagan en efectivo en pesos chilenos. Chile cambia las tarifas cada 1° de enero. */
object PeajesRuta {
    enum class Sentido { AMBOS, IDA, VUELTA }

    /** Un peaje. [lat] sirve para saber si queda antes del destino (la Ruta 5 va de sur a norte). */
    data class Peaje(val nombre: String, val donde: String, val monto: Double, val moneda: String, val sentido: Sentido, val lat: Double,
                     /** true = la plaza está en el camino pero no tengo su tarifa (no se suma: se avisa). */
                     val sinPrecio: Boolean = false) {
        val vaDeIda: Boolean get() = sentido != Sentido.VUELTA
        val vaDeVuelta: Boolean get() = sentido != Sentido.IDA
    }

    /** Un paso de frontera: dónde queda, para medir cuántos km se hacen en Argentina. */
    data class Frontera(val nombre: String, val lat: Double, val lon: Double)

    val CRISTO_REDENTOR = Frontera("Cristo Redentor", -32.8226, -70.0717)
    val FRONTERAS = listOf(
        CRISTO_REDENTOR,
        Frontera("Agua Negra", -30.1920, -69.8260),
        Frontera("Pehuenche", -35.9800, -70.3900),
    )

    /** Fecha de los precios que están en la lista (para mostrarla siempre al lado). */
    const val FECHA_PRECIOS = "2026"
    /** Para qué destinos tengo la lista (para explicarlo cuando no hay). */
    const val DONDE_HAY = "Mendoza → Cristo Redentor → Viña del Mar / Valparaíso, y → Ruta 5 Norte hasta La Serena / Coquimbo"
    const val FUENTE = "Tarifas 2026 de autos: Diario Los Andes (2/1/2026 y 13/1/2025) y El Maule Informa (1/1/2026). " +
        "Chile las actualiza cada 1° de enero: en enero 2027 pueden subir un poco. Son estimados: llevá un poco de más."
    const val NOTA_MENDOZA = "En Mendoza, los peajes nuevos de la Ruta 7 (Variante Palmira y Potrerillos) todavía no cobraban " +
        "según la última noticia que encontré (El Sol, julio 2026). Si ya cobran, sumalos a mano."

    /** El peaje argentino del Cristo Redentor (solo de ida). */
    val LAS_CUEVAS = Peaje("Las Cuevas (Cristo Redentor)", "Ruta 7 km 1234, Mendoza · $1.900 desde 9/10/2026 (Sitio Andino) · llevá efectivo y tarjeta", 1_900.0, "ARS", Sentido.IDA, -32.81)

    /** Mendoza → Cristo Redentor → Ruta 60 → Ruta 5 Norte. De sur a norte. */
    val CRISTO_RUTA5 = listOf(
        LAS_CUEVAS,
        Peaje("Guardia Vieja", "Ruta 60, subiendo a la cordillera", 3_300.0, "CLP", Sentido.VUELTA, -32.90),
        Peaje("Panquehue", "Ruta 60, Autopista Los Andes", 2_300.0, "CLP", Sentido.AMBOS, -32.80),
        Peaje("Las Vegas", "Ruta 5, Llay Llay", 2_900.0, "CLP", Sentido.AMBOS, -32.84),
        Peaje("El Melón", "Ruta 5, Nogales (túnel El Melón)", 2_900.0, "CLP", Sentido.AMBOS, -32.68),
        Peaje("Pichidangui", "Ruta 5, Los Vilos", 2_900.0, "CLP", Sentido.AMBOS, -32.13),
        Peaje("Troncal Sur (Ruta del Elqui)", "Ruta 5, Canela", 4_250.0, "CLP", Sentido.AMBOS, -31.40),
        Peaje("Troncal Norte (Ruta del Elqui)", "Ruta 5, antes de Coquimbo", 4_250.0, "CLP", Sentido.AMBOS, -30.30),
    )

    /** Mendoza → Cristo Redentor → Ruta 60 → Las Vegas → Ruta 60 hacia la costa (Viña, Valparaíso, Concón).
        Los cuatro de la ida según pasoshoy.com (nov 2026) y el MOP; Guardia Vieja, Diario Los Andes, 2/1/2026. */
    val CRISTO_VINA = listOf(
        LAS_CUEVAS,
        Peaje("Guardia Vieja", "Ruta 60, subiendo a la cordillera", 3_300.0, "CLP", Sentido.VUELTA, -32.90),
        Peaje("Panquehue", "Ruta 60, Autopista Los Andes", 2_300.0, "CLP", Sentido.AMBOS, -32.80),
        Peaje("Las Vegas", "Ruta 5, Llay Llay", 2_900.0, "CLP", Sentido.AMBOS, -32.84),
        Peaje("Quillota", "Ruta 60, bajando a la costa", 5_350.0, "CLP", Sentido.AMBOS, -32.93),
        Peaje("Troncal Sur (Ruta 68)", "entrando a Viña", 1_100.0, "CLP", Sentido.AMBOS, -33.06),
    )

    /** ¿El destino queda en la costa de Valparaíso (Viña, Valparaíso, Concón, Reñaca…)? */
    fun enCostaValparaiso(lat: Double, lon: Double): Boolean = lat in -33.25..-32.80 && lon in -71.80..-71.30

    /** ¿El destino queda sobre la Ruta 5 Norte, entre Los Vilos y La Serena / Coquimbo (más o menos)? */
    fun enRuta5Norte(lat: Double, lon: Double): Boolean = lat in -32.3..-29.3 && lon in -71.9..-70.9

    /** Los peajes de la ruta, o null si no tengo la lista para ese camino (se cargan a mano). */

    /** Los peajes que encontró la app sobre tu ruta (nombres de [PeajesChile]), como lista para mostrar y sumar. */
    fun deRuta(detectados: List<String>): List<Peaje> = buildList {
        if ("Guardia Vieja" in detectados) add(LAS_CUEVAS)
        detectados.mapNotNull { PeajesArgentina.buscar(it) }.forEach { p ->
            add(Peaje(p.nombre, p.ruta, p.tarifa ?: 0.0, "ARS", Sentido.AMBOS, p.lat, sinPrecio = p.tarifa == null))
        }
        detectados.mapNotNull { PeajesChile.buscar(it) }.forEach { p ->
            add(Peaje(p.nombre, p.ruta, p.tarifa ?: 0.0, "CLP", if (p.nombre == "Guardia Vieja") Sentido.VUELTA else Sentido.AMBOS, p.lat, sinPrecio = p.tarifa == null))
        }
    }

    fun para(frontera: String, destLat: Double, destLon: Double, detectados: List<String> = emptyList()): List<Peaje>? {
        val chilenos = detectados.any { PeajesChile.buscar(it) != null }
        if (chilenos) return deRuta(detectados)
        /* solo plazas argentinas detectadas (o ninguna): las argentinas + la lista fija de Chile si el destino es uno de esos */
        val ar = deRuta(detectados.filter { PeajesArgentina.buscar(it) != null })
        /* "" = todavía no se midió por dónde cruza: para estos destinos se cruza por el Cristo Redentor */
        val fija: List<Peaje>? = when {
            frontera != CRISTO_REDENTOR.nombre && frontera.isNotEmpty() -> null
            enCostaValparaiso(destLat, destLon) -> CRISTO_VINA
            /* los de la Ruta 5 que quedan al sur del destino (un poco de margen: la plaza puede estar pasando la ciudad) */
            enRuta5Norte(destLat, destLon) -> CRISTO_RUTA5.filter { it.lat <= destLat - 0.05 || it.lat < -32.5 }
            else -> null
        }
        return if (fija == null) ar.ifEmpty { null } else ar.filter { a -> fija.none { it.nombre == a.nombre } } + fija
    }

    /** Un peaje en pesos argentinos. Los chilenos se pagan en efectivo: cambio oficial, sin el 30% de la tarjeta. */
    fun enPesos(p: Peaje, pesosPorUnidad: Double): Double = if (p.moneda == "ARS") p.monto else p.monto * pesosPorUnidad

    /** Lo que suman los peajes en su moneda: (ida, vuelta) por moneda. */
    fun suma(lista: List<Peaje>, moneda: String, idaYVuelta: Boolean): Double =
        lista.filter { it.moneda == moneda }.sumOf { (if (it.vaDeIda) it.monto else 0.0) + (if (idaYVuelta && it.vaDeVuelta) it.monto else 0.0) }

    /** Todos los peajes en pesos argentinos. null = falta el cambio de la moneda de allá. */
    fun totalPesos(lista: List<Peaje>, idaYVuelta: Boolean, pesosPorUnidad: Double): Double? {
        if (lista.any { it.moneda != "ARS" } && pesosPorUnidad <= 0) return null
        return Math.round(lista.sumOf { p ->
            val veces = (if (p.vaDeIda) 1 else 0) + (if (idaYVuelta && p.vaDeVuelta) 1 else 0)
            enPesos(p, pesosPorUnidad) * veces
        }).toDouble()
    }

    /** Cuántos peajes se pagan (ida, vuelta). */
    fun cantidad(lista: List<Peaje>): Pair<Int, Int> = lista.count { it.vaDeIda } to lista.count { it.vaDeVuelta }

    /** Por dónde cruza el camino y cuántos km de ida se hacen antes de la frontera (en Argentina).
        null = el camino no pasa por ningún paso conocido. */
    fun frontera(puntos: List<Pair<Double, Double>>, kmIda: Double, radioKm: Double = 8.0): Pair<Frontera, Double>? {
        if (puntos.size < 2 || kmIda <= 0) return null
        val acum = ViajeRuta.acumulado(puntos)
        val largo = acum.last().takeIf { it > 0 } ?: return null
        for (f in FRONTERAS) {
            var mejor = -1; var dist = Double.MAX_VALUE
            puntos.forEachIndexed { i, (la, lo) -> val d = NaftaRuta.km(la, lo, f.lat, f.lon); if (d < dist) { dist = d; mejor = i } }
            if (mejor >= 0 && dist <= radioKm) return f to Math.round(acum[mejor] * kmIda / largo).toDouble()
        }
        return null
    }

    /* ⛽ La bencina en Chile (estimado; se puede cambiar en la app) */
    const val BENCINA_CL = 1_486.0
    const val FUENTE_BENCINA = "Bencina 93: promedio zona central / Valparaíso CLP 1.486 (referencia de Gemini, dic 2026; " +
        "antes Coquimbo CLP 1.625, Mi Radio LS 24/10/2026). Es estimado: cambialo si ves otro precio en el surtidor."
}
