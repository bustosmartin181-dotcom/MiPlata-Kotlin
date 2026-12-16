package com.miplata.kotlin.nucleo

/* 🇦🇷 Las plazas de peaje de Argentina, con la tarifa de un auto (2 ejes, hasta 2,30 m), pagando con TelePASE o pago
   electrónico (en muchas ya no se acepta efectivo, y sin TelePASE algunas cobran el doble).
   La app se fija por cuáles pasa la ruta medida (como con las de Chile).
   ⚠️ La UBICACIÓN es aproximada (a unos km de la plaza): por eso se busca en un radio más grande que en Chile.
   Tarifas: notas de diarios de 2026 (fuente y fecha en cada grupo). Las tarifas suben seguido: actualizar cada tanto. */
object PeajesArgentina {
    data class Plaza(val nombre: String, val ruta: String, val lat: Double, val lon: Double, val tarifa: Double?, val fuente: String)

    const val FECHA = "oct–dic 2026"
    const val FUENTE = "Tarifas de autos con TelePASE (sin TelePASE algunas cobran el doble): Sitio Andino 7/10/2026 (Ruta 7 Mendoza), " +
        "Diario Democracia y Transporte y Energía (Ruta 7, 188, 9, 33, 8; set 2026), Corredores Viales 26/2/2026, Corresur (Presente Noticias " +
        "30/10/2026), AUBASA (Infobae 10/7/2026 y MDZ 8/10/2026), Caminos de las Sierras (Cadena 3, 7/8/2026), Autovía del Mercosur " +
        "(Letra P, 13/6/2026), Autopistas de CABA (iProfesional, mar 2026). Ubicación aproximada."

    private const val MZA = "Sitio Andino 7/10/2026"
    private const val MED = "Caminos del Plata, Diario Democracia set 2026"
    private const val PSUR = "Transporte y Energía, set 2026"
    private const val PNOR = "Transporte y Energía, set 2026"
    private const val CV = "Corredores Viales 26/2/2026 (puede haber subido)"
    private const val CSUR = "Presente Noticias 30/10/2026"
    private const val AUBASA = "Infobae 10/7/2026 + 7% (MDZ 8/10/2026)"
    private const val CBA = "Cadena 3, 7/8/2026"
    private const val MERC = "Letra P, 13/6/2026"
    private const val GEM = "Referencia de Gemini, dic 2026 (TelePASE / hora pico)"

    val PLAZAS = listOf(
        /* Ruta 7 en Mendoza (la de Las Cuevas va aparte, con el Cristo Redentor) */
        Plaza("La Paz", "Ruta 7, Mendoza (km 902)", -33.455, -67.575, 1_850.0, MZA),
        /* Tramo Mediterráneo: Ruta 7 de Córdoba a Luján y Ruta 35 */
        Plaza("Vicuña Mackenna", "Ruta 7, Córdoba", -34.905, -64.370, 1_835.0, MED),
        Plaza("Junín (Ruta 7)", "Ruta 7, Buenos Aires", -34.600, -60.880, 1_835.0, MED),
        Plaza("Villa Espil", "Ruta 7, Buenos Aires", -34.500, -59.600, 1_835.0, MED),
        /* Portuario Sur / Norte: Ruta 188, Ruta 9 */
        Plaza("Junín (Ruta 188)", "Ruta 188, Buenos Aires", -34.540, -61.040, 1_520.0, PSUR),
        Plaza("Zárate (Ruta 9)", "Ruta 9, Buenos Aires", -34.120, -59.080, 1_520.0, PSUR),
        Plaza("General Lagos", "Ruta 9, Santa Fe", -33.110, -60.570, 2_246.0, PNOR),
        /* Tramo Puntano: Ruta 8 y 193 */
        Plaza("Solís", "Ruta 8, Buenos Aires", -34.300, -59.330, 1_500.0, CV),
        Plaza("Venado Tuerto", "Ruta 8, Santa Fe", -33.750, -61.970, 1_500.0, CV),
        Plaza("Sampacho", "Ruta 8, Córdoba", -33.380, -64.720, 1_500.0, CV),
        /* Autopista Rosario–Córdoba (Ruta 9) */
        Plaza("Carcarañá", "Ruta 9, Santa Fe", -32.860, -61.150, 1_500.0, CV),
        Plaza("James Craik", "Ruta 9, Córdoba", -32.160, -63.460, 1_500.0, CV),
        /* Ruta 5 */
        Plaza("Olivera", "Ruta 5, Luján", -34.630, -59.250, 1_500.0, CV),
        Plaza("9 de Julio", "Ruta 5, Buenos Aires", -35.440, -60.880, 1_500.0, CV),
        Plaza("Trenque Lauquen", "Ruta 5, Buenos Aires", -35.970, -62.730, 1_500.0, CV),
        /* Ruta 19 y 34 */
        Plaza("Franck", "Ruta 19, Santa Fe", -31.590, -60.940, 1_500.0, CV),
        Plaza("Devoto", "Ruta 19, Córdoba", -31.400, -62.300, 1_500.0, CV),
        Plaza("Ceres", "Ruta 34, Santa Fe", -29.880, -61.940, 1_500.0, CV),
        Plaza("Fernández", "Ruta 34, Santiago del Estero", -27.920, -63.890, 1_500.0, CV),
        Plaza("La Florida", "Ruta 9, Tucumán", -26.810, -65.100, 1_500.0, CV),
        Plaza("Molle Yaco", "Ruta 9/34, Salta", -25.060, -65.120, 1_500.0, CV),
        Plaza("Cabeza de Buey", "Ruta 9/34, Salta", -24.790, -65.030, 1_500.0, CV),
        /* Ruta 12 y 16 (Litoral) */
        Plaza("Riachuelo", "Ruta 12, Corrientes", -27.580, -58.740, 1_500.0, CV),
        Plaza("Ituzaingó", "Ruta 12, Corrientes", -27.590, -56.700, 1_500.0, CV),
        Plaza("Santa Ana", "Ruta 12, Misiones", -27.370, -55.580, 1_500.0, CV),
        Plaza("Colonia Victoria", "Ruta 12, Misiones", -26.330, -54.620, 1_500.0, CV),
        Plaza("Puente General Belgrano", "Ruta 16, Corrientes–Chaco", -27.470, -58.870, 1_500.0, CV),
        /* Corresur: Ruta 3, 205, 226 y autopista Ezeiza–Cañuelas (sin efectivo) */
        Plaza("Ezeiza–Cañuelas", "Autopista Ezeiza–Cañuelas", -34.900, -58.620, 1_802.0, "Corresur, Cdnoticias 29/10/2026"),
        Plaza("Uribelarrea", "Ruta 205, Buenos Aires", -35.110, -58.870, 3_608.0, CSUR),
        Plaza("Hinojo", "Ruta 226, Olavarría", -36.880, -60.180, 3_608.0, CSUR),
        Plaza("El Dorado", "Ruta 226, Balcarce", -37.720, -58.400, 1_802.0, CSUR),
        Plaza("La Vasconia", "Ruta 226, Mar del Plata", -37.900, -57.800, 1_802.0, CSUR),
        /* AUBASA: rutas a la Costa */
        Plaza("Hudson", "Autopista Buenos Aires–La Plata", -34.800, -58.150, 2_200.0, GEM),
        Plaza("Samborombón", "Autovía 2", -35.460, -57.920, 8_600.0, GEM),
        Plaza("Maipú", "Autovía 2", -36.850, -57.890, 8_600.0, GEM),
        Plaza("La Huella", "Ruta 11, costa", -36.470, -57.330, 8_600.0, GEM),
        Plaza("Mar Chiquita", "Ruta 11, costa", -37.740, -57.430, 4_000.0, GEM),
        Plaza("General Madariaga", "Ruta 74", -37.000, -57.150, 3_600.0, GEM),
        Plaza("Esquina de Crotto", "Ruta 63", -36.230, -57.530, null, "sin tarifa encontrada"),
        /* Caminos de las Sierras (Córdoba) */
        Plaza("Bower", "Ruta 36, Córdoba", -31.580, -64.100, 1_861.0, CBA),
        Plaza("Piedras Moras", "Ruta 36, Almafuerte", -32.170, -64.220, 1_861.0, CBA),
        Plaza("Arroyo Tegua", "Ruta 36, Río Cuarto", -32.880, -64.270, 1_861.0, CBA),
        Plaza("Juárez Celman", "Ruta 9 Norte, Córdoba", -31.250, -64.170, 1_861.0, CBA),
        Plaza("Ruta 20 (Córdoba–Carlos Paz)", "Ruta 20, Córdoba", -31.430, -64.330, 1_861.0, CBA),
        Plaza("Ruta 5 (Alta Gracia)", "Ruta 5, Córdoba", -31.560, -64.300, 1_861.0, CBA),
        Plaza("Córdoba–Pilar", "Ruta 9 Sur, Córdoba", -31.620, -63.950, 1_861.0, CBA),
        Plaza("Ruta 19 (Córdoba)", "Ruta 19, Córdoba", -31.420, -63.950, 1_861.0, CBA),
        /* Autovía del Mercosur (Ruta 12/14) */
        Plaza("Zárate–Brazo Largo", "Ruta 12, puente", -34.060, -59.000, 5_867.0, GEM),
        Plaza("Colonia Elía", "Ruta 14, Entre Ríos", -32.670, -58.310, 2_233.0, MERC),
        Plaza("Yeruá", "Ruta 14, Entre Ríos", -31.470, -58.270, 2_233.0, MERC),
        Plaza("Piedritas", "Ruta 14, Corrientes", -29.950, -57.850, 2_233.0, MERC),
        /* Buenos Aires */
        Plaza("Riccheri", "Autopista Riccheri", -34.720, -58.520, 1_500.0, CV),
        Plaza("25 de Mayo / Perito Moreno", "Autopistas de CABA", -34.640, -58.460, 3_982.0, "iProfesional, mar 2026 (fuera de hora pico)"),
    )

    fun buscar(nombre: String): Plaza? = PLAZAS.firstOrNull { it.nombre == nombre }

    /** Las plazas que quedan sobre la ruta (o a pocos km: la ubicación es aproximada), en el orden del camino. */
    fun enRuta(puntos: List<Pair<Double, Double>>, radioKm: Double = 4.0): List<Plaza> {
        if (puntos.size < 2) return emptyList()
        val encontradas = mutableListOf<Pair<Int, Plaza>>()
        for (p in PLAZAS) {
            for (i in 0 until puntos.size - 1) {
                val a = puntos[i]; val b = puntos[i + 1]
                if (Math.abs(a.first - p.lat) < 0.5 && Math.abs(a.second - p.lon) < 0.5 && PeajesChile.aTramo(p.lat, p.lon, a, b) <= radioKm) {
                    encontradas += i to p; break
                }
            }
        }
        return encontradas.sortedBy { it.first }.map { it.second }
    }
}
