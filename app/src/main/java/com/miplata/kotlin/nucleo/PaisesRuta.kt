package com.miplata.kotlin.nucleo

/* 🌎 Por qué países pasa una ruta y cuántos km hace en cada uno, sin internet (con ContornosPaises).
   Sirve para los viajes que cruzan otro país aunque el destino quede en Argentina (Tierra del Fuego se llega por Chile). */
object PaisesRuta {
    /** Un pedazo seguido de la ruta adentro de un país ("AR", "CL"…). */
    data class Tramo(val pais: String, val km: Double)
    /** Un paso de frontera con nombre conocido (ubicación aproximada: solo se usa para ponerle nombre al cruce). */
    private class Paso(val nombre: String, val a: String, val b: String, val lat: Double, val lon: Double)

    /** Un pedazo más corto que esto es la ruta bordeando el límite (o la imprecisión del contorno), no un cruce. */
    const val MINIMO_KM = 8.0

    private val PASOS = listOf(
        Paso("Integración Austral", "AR", "CL", -52.15, -69.52), Paso("San Sebastián", "AR", "CL", -53.32, -68.62),
        Paso("Cristo Redentor", "AR", "CL", -32.82, -70.07), Paso("Cardenal Samoré", "AR", "CL", -40.71, -71.95),
        Paso("Agua Negra", "AR", "CL", -30.19, -69.83), Paso("Pehuenche", "AR", "CL", -35.98, -70.39),
        Paso("Pino Hachado", "AR", "CL", -38.66, -70.90), Paso("Icalma", "AR", "CL", -38.83, -71.28),
        Paso("Mamuil Malal", "AR", "CL", -39.58, -71.47), Paso("Hua Hum", "AR", "CL", -40.12, -71.66),
        Paso("Futaleufú", "AR", "CL", -43.18, -71.75), Paso("Coyhaique Alto", "AR", "CL", -45.48, -71.60),
        Paso("Huemules", "AR", "CL", -45.92, -71.65), Paso("Dorotea", "AR", "CL", -51.58, -72.33),
        Paso("Jama", "AR", "CL", -23.23, -67.03), Paso("Sico", "AR", "CL", -23.83, -67.25), Paso("San Francisco", "AR", "CL", -26.88, -68.30),
        Paso("Gualeguaychú–Fray Bentos", "AR", "UY", -33.10, -58.25), Paso("Colón–Paysandú", "AR", "UY", -32.26, -58.10),
        Paso("Concordia–Salto", "AR", "UY", -31.27, -57.93), Paso("Puerto Iguazú–Foz", "AR", "BR", -25.59, -54.56),
        Paso("Paso de los Libres–Uruguaiana", "AR", "BR", -29.75, -57.10), Paso("Santo Tomé–São Borja", "AR", "BR", -28.60, -56.00),
        Paso("Posadas–Encarnación", "AR", "PY", -27.37, -55.87), Paso("Clorinda–Falcón", "AR", "PY", -25.25, -57.72),
        Paso("La Quiaca–Villazón", "AR", "BO", -22.10, -65.60),
    )

    fun nombre(pais: String): String = when (pais) {
        "AR" -> "Argentina"; "CL" -> "Chile"; "UY" -> "Uruguay"; "BR" -> "Brasil"; "PY" -> "Paraguay"; "BO" -> "Bolivia"; "PE" -> "Perú"; else -> pais
    }

    private class Contorno(val lat: DoubleArray, val lon: DoubleArray) {
        val minLa = lat.min(); val maxLa = lat.max(); val minLo = lon.min(); val maxLo = lon.max()
        fun adentro(la: Double, lo: Double): Boolean {
            if (la < minLa || la > maxLa || lo < minLo || lo > maxLo) return false
            var si = false; var j = lat.size - 1
            for (i in lat.indices) {
                if ((lat[i] > la) != (lat[j] > la) && lo < (lon[j] - lon[i]) * (la - lat[i]) / (lat[j] - lat[i]) + lon[i]) si = !si
                j = i
            }
            return si
        }
    }

    private fun leer(t: String): Contorno {
        val la = ArrayList<Double>(); val lo = ArrayList<Double>()
        var i = 0; var a = 0; var o = 0
        fun n(): Int {
            var r = 0; var s = 0
            while (true) { val b = t[i++].code - 63; r = r or ((b and 31) shl s); s += 5; if (b < 32) break }
            return if (r and 1 != 0) (r shr 1).inv() else r shr 1
        }
        while (i < t.length) { a += n(); o += n(); la += a / 1000.0; lo += o / 1000.0 }
        return Contorno(la.toDoubleArray(), lo.toDoubleArray())
    }

    private val contornos: List<Pair<String, List<Contorno>>> by lazy { ContornosPaises.DATOS.map { (p, l) -> p to l.map { leer(it) } } }

    /** El país de un punto. null = en el agua, o en un país que no está en la lista. */
    fun pais(lat: Double, lon: Double): String? = contornos.firstOrNull { (_, l) -> l.any { it.adentro(lat, lon) } }?.first

    /** Los países del camino, en orden. [kmIda] = los km de la ruta medida (los de los puntos se llevan a esa escala). */
    fun tramos(puntos: List<Pair<Double, Double>>, kmIda: Double): List<Tramo> = crudos(puntos, kmIda).map { Tramo(it.pais, Math.round(it.km).toDouble()) }

    private class Pedazo(val pais: String, var km: Double, val lat: Double, val lon: Double)

    private fun crudos(puntos: List<Pair<Double, Double>>, kmIda: Double): List<Pedazo> {
        if (puntos.size < 2 || kmIda <= 0) return emptyList()
        /* las rectas largas (la estepa, una balsa) vienen con pocos puntos: se agregan intermedios */
        val pts = NaftaRuta.densificar(NaftaRuta.adelgazar(puntos, 1.0), 2.0)
        val acum = ViajeRuta.acumulado(pts)
        val largo = acum.last().takeIf { it > 0 } ?: return emptyList()
        val lista = ArrayList<Pedazo>()
        var ahora: String? = null
        for (i in pts.indices) {
            val p = pais(pts[i].first, pts[i].second) ?: ahora ?: continue   // en el agua sigue siendo el de antes
            val paso = if (i == 0) 0.0 else (acum[i] - acum[i - 1]) * kmIda / largo
            if (lista.isEmpty()) lista += Pedazo(p, acum[i] * kmIda / largo, pts[i].first, pts[i].second)
            else if (p == ahora) lista.last().km += paso
            else lista += Pedazo(p, paso, pts[i].first, pts[i].second)
            ahora = p
        }
        /* los pedacitos se suman al de al lado */
        val r = ArrayList<Pedazo>()
        lista.forEach { x ->
            when {
                r.isNotEmpty() && (x.pais == r.last().pais || x.km < MINIMO_KM) -> r.last().km += x.km
                r.size == 1 && r[0].km < MINIMO_KM -> { val antes = r[0]; r[0] = Pedazo(x.pais, x.km + antes.km, antes.lat, antes.lon) }
                else -> r += x
            }
        }
        return r
    }

    /** Los nombres de los pasos de frontera que cruza, en orden ("Integración Austral"; "frontera con Chile" si no lo conozco). */
    fun fronteras(puntos: List<Pair<Double, Double>>, kmIda: Double): List<String> = crudos(puntos, kmIda).zipWithNext().map { (a, b) ->
        PASOS.filter { (it.a == a.pais && it.b == b.pais) || (it.a == b.pais && it.b == a.pais) }
            .map { it to NaftaRuta.km(it.lat, it.lon, b.lat, b.lon) }.filter { it.second < 25 }.minByOrNull { it.second }?.first?.nombre
            ?: "frontera con ${nombre(if (b.pais == "AR") a.pais else b.pais)}"
    }

    /** Los países que solo se atraviesan: ni el de salida ni el del destino. */
    fun dePaso(tramos: List<Tramo>): List<String> =
        if (tramos.size < 3) emptyList() else tramos.map { it.pais }.distinct().filter { it != tramos.first().pais && it != tramos.last().pais }

    /** Km de ida adentro de Argentina. */
    fun kmEn(pais: String, tramos: List<Tramo>): Double = tramos.filter { it.pais == pais }.sumOf { it.km }
}
