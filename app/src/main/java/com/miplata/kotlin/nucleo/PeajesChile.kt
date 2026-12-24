package com.miplata.kotlin.nucleo

/* 🇨🇱 Todas las plazas de peaje TRONCALES de Chile (las que están sobre la ruta y se pagan sí o sí al pasar).
   Ubicación: capa "Plazas de Peaje" del MOP (rest-sit.mop.gob.cl, Vialidad, actualizada con la planilla de Concesiones).
   Tarifa: autos, horario normal, 2026 (Chócale, feb 2026; Diario Los Andes 2/1/2026 para la Ruta 60; Troncal Sur: informe de la Ruta 68, MOP, mayo 2026).
   null = la plaza existe pero no encontré su tarifa: se muestra igual y se avisa.
   Las laterales (salidas a pueblos) no van: solo se pagan si salís por ahí. */
object PeajesChile {
    data class Plaza(val nombre: String, val ruta: String, val lat: Double, val lon: Double, val tarifa: Double?)

    const val FECHA = "2026"
    const val FUENTE = "Ubicación: MOP de Chile (plazas de peaje). Tarifas 2026 de autos en horario normal: Chócale (feb 2026) y Diario Los Andes (2/1/2026). " +
        "Chile las actualiza cada 1° de enero: en 2027 pueden subir un poco. Algunas autopistas cobran más en horario punta."

    val TRONCALES = listOf(
        /* Ruta 60 CH (Los Andes → costa) */
        Plaza("Guardia Vieja", "Ruta 60", -32.900609, -70.248963, 3_300.0),
        Plaza("Quillota", "Ruta 60", -32.934939, -71.288300, 5_350.0),
        /* Ruta 5 Norte */
        Plaza("Lampa", "Ruta 5 Norte", -33.235640, -70.758938, 900.0),
        Plaza("Las Vegas", "Ruta 5 Norte", -32.843769, -70.989096, 2_900.0),
        Plaza("El Melón", "Ruta 5 Norte", -32.629604, -71.230791, 2_900.0),
        Plaza("Pichidangui", "Ruta 5 Norte", -32.174941, -71.520772, 2_900.0),
        Plaza("Troncal Sur (Angostura de Gálvez)", "Ruta 5 Norte", -31.420162, -71.570972, 4_250.0),
        Plaza("Troncal Norte (Cerrillos Bajos)", "Ruta 5 Norte", -30.408126, -71.445690, 4_250.0),
        Plaza("Cachiyuyo", "Ruta 5 Norte", -29.087308, -70.917093, 3_150.0),
        Plaza("Totoral", "Ruta 5 Norte", -27.997881, -70.566082, 2_900.0),
        Plaza("Puerto Viejo", "Ruta 5 Norte", -27.348286, -70.636334, null),
        /* Ruta 5 Sur */
        Plaza("Río Maipo", "Ruta 5 Sur", -33.663323, -70.669092, 1_400.0),
        Plaza("Angostura", "Ruta 5 Sur", -33.930814, -70.715415, 3_800.0),
        Plaza("Quinta", "Ruta 5 Sur", -34.796077, -71.048174, 3_800.0),
        Plaza("Río Claro", "Ruta 5 Sur", -35.209249, -71.411148, 3_300.0),
        Plaza("Retiro", "Ruta 5 Sur", -36.009744, -71.732796, 3_300.0),
        Plaza("Santa Clara", "Ruta 5 Sur", -36.909362, -72.341995, 3_400.0),
        Plaza("Las Maicas", "Ruta 5 Sur", -37.806396, -72.330844, 3_400.0),
        Plaza("Púa", "Ruta 5 Sur", -38.362662, -72.385919, 3_600.0),
        Plaza("Quepe", "Ruta 5 Sur", -38.915810, -72.624340, 3_600.0),
        Plaza("Lanco", "Ruta 5 Sur", -39.480401, -72.806597, 3_600.0),
        Plaza("La Unión", "Ruta 5 Sur", -40.228104, -72.938783, 3_600.0),
        Plaza("Cuatro Vientos", "Ruta 5 Sur", -40.959109, -73.134023, 3_600.0),
        Plaza("Bypass Puerto Montt", "Ruta 5 Sur", -41.438494, -72.956770, 1_100.0),
        Plaza("Troncal Puerto Montt–Pargua", "Ruta 5 Sur", -41.617095, -73.273863, 3_100.0),
        /* Ruta 57 (Los Andes → Santiago) */
        Plaza("Chacabuco", "Ruta 57", -33.000815, -70.687276, 3_300.0),
        Plaza("San José", "Ruta 57", -33.270103, -70.735474, 1_400.0),
        Plaza("Las Canteras", "Ruta 57", -33.310777, -70.702431, 1_400.0),
        /* Ruta 68 (Santiago → Valparaíso / Viña) */
        Plaza("Lo Prado", "Ruta 68", -33.456859, -70.898593, 2_700.0),
        Plaza("Zapata", "Ruta 68", -33.371139, -71.299783, 2_700.0),
        Plaza("Troncal Sur (Ruta 68)", "Ruta 68", -33.063153, -71.434049, 1_100.0),
        /* otras */
        Plaza("Nogales–Puchuncaví", "Ruta F-20", -32.752965, -71.253433, 1_950.0),
        Plaza("Agua Amarilla", "Ruta 152", -36.730041, -72.860157, 4_400.0),
        Plaza("Variante Melipilla", "Ruta 78", -33.673409, -71.167599, null),
        Plaza("Ruta F-90", "Ruta F-90", -33.400606, -71.497431, null),
        Plaza("Las Pataguas", "Ruta G-948", -33.482423, -71.581699, null),
        Plaza("Chaimávida", "Ruta 148", -36.750844, -72.586712, null),
        Plaza("Las Raíces", "Ruta 181", -38.558327, -71.497726, null),
        Plaza("Curanilahue", "Ruta 160", -37.383995, -73.339846, null),
        Plaza("Chivilingo", "Ruta 160", -37.149255, -73.174209, null),
        Plaza("Pilpilco", "Ruta 160", -37.552660, -73.413027, null),
        Plaza("San Roque", "Ruta 156", -37.355721, -72.840325, null),
        Plaza("Ruta 1 (Antofagasta)", "Ruta 1", -23.310578, -70.418949, null),
        Plaza("Ruta 5 (Antofagasta)", "Ruta 5", -23.453893, -70.125184, null),
        Plaza("Ruta 1 (Iquique)", "Ruta 1", -20.495636, -70.161634, null),
        Plaza("Ruta 16 (Iquique)", "Ruta 16", -20.216145, -69.903401, null),
    )

    /** Panquehue (Ruta 60) es nueva y no está en la capa del MOP: se paga si desde Los Andes seguís hacia la costa o la Ruta 5. */
    val PANQUEHUE = Plaza("Panquehue", "Ruta 60", -32.80, -70.83, 2_300.0)  // pasoshoy.com, nov 2026 (Autopista Los Andes)

    fun buscar(nombre: String): Plaza? = TRONCALES.firstOrNull { it.nombre == nombre } ?: PANQUEHUE.takeIf { it.nombre == nombre }

    /** Distancia en km de un punto a un tramo (aproximación plana, sirve para distancias cortas). */
    internal fun aTramo(lat: Double, lon: Double, a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val kx = 111.32 * Math.cos(Math.toRadians(lat)); val ky = 110.57
        val px = (lon - a.second) * kx; val py = (lat - a.first) * ky
        val bx = (b.second - a.second) * kx; val by = (b.first - a.first) * ky
        val l2 = bx * bx + by * by
        val t = if (l2 <= 0) 0.0 else ((px * bx + py * by) / l2).coerceIn(0.0, 1.0)
        val dx = px - t * bx; val dy = py - t * by
        return Math.sqrt(dx * dx + dy * dy)
    }

    /** Las plazas troncales que cruza el camino (en el orden en que aparecen). [radioKm] = qué tan cerca tiene que pasar. */
    fun enRuta(puntos: List<Pair<Double, Double>>, radioKm: Double = 0.35): List<Plaza> {
        if (puntos.size < 2) return emptyList()
        val encontradas = mutableListOf<Pair<Int, Plaza>>()
        for (p in TRONCALES) {
            var i = 0
            while (i < puntos.size - 1) {
                val a = puntos[i]; val b = puntos[i + 1]
                /* atajo: si el tramo queda lejos, ni calcular */
                if (Math.abs(a.first - p.lat) < 0.2 && Math.abs(a.second - p.lon) < 0.2 && aTramo(p.lat, p.lon, a, b) <= radioKm) {
                    encontradas += i to p; break
                }
                i++
            }
        }
        val lista = encontradas.sortedBy { it.first }.map { it.second }.toMutableList()
        /* Panquehue: entre Los Andes y la Ruta 5 / la costa */
        val cruzaCordillera = lista.any { it.nombre == "Guardia Vieja" }
        if (cruzaCordillera && lista.any { it.lon < -70.9 } && PANQUEHUE !in lista) lista.add(lista.indexOfFirst { it.nombre == "Guardia Vieja" } + 1, PANQUEHUE)
        return lista
    }
}
