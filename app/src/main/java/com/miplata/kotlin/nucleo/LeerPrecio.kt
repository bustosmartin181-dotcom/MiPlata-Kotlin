package com.miplata.kotlin.nucleo

/* 📷 Leer un precio de un cartel (lo que reconoce la cámara) y elegir el que está en el recuadro.
   En Chile los precios van con punto de miles: "$39.990", "$ 1.290", "CLP 12.990". Esto no usa internet. */
object LeerPrecio {
    /** Un pedazo de texto que vio la cámara: [cx], [cy] = su centro y [alto] = su altura, en fracción de la pantalla (0 a 1). */
    data class Visto(val texto: String, val cx: Float, val cy: Float, val alto: Float)
    data class Precio(val monto: Double, val conSigno: Boolean)

    private val NUM = Regex("""(\$|CLP|clp)?\s?(\d{1,3}(?:[.,]\d{3})+|\d{2,7})(?:,\d{1,2})?(?!\d)(\s*(%|kg|kilo|gr?|ml|cc|lt?|un|x|cm|mm)\b)?""")

    /** Los precios que hay en un texto. Se saltean porcentajes, pesos de producto (kg, ml…), años y números sueltos chicos. */
    fun precios(texto: String): List<Precio> = NUM.findAll(texto).mapNotNull { m ->
        if (m.groupValues[4].isNotEmpty()) return@mapNotNull null
        val signo = m.groupValues[1].isNotEmpty()
        val crudo = m.groupValues[2]
        val n = crudo.replace(".", "").replace(",", "").toDoubleOrNull() ?: return@mapNotNull null
        val conMiles = crudo.contains('.') || crudo.contains(',')
        when {
            n < 50 || n > 50_000_000 -> null
            !signo && !conMiles && n in 1900.0..2100.0 -> null    // parece un año
            !signo && !conMiles && n < 1000 -> null                // un número suelto chico (talle, código)
            else -> Precio(n, signo)
        }
    }.toList()

    /** El precio que está en el recuadro del medio (o el más cerca). null = no hay ninguno cerca. */
    fun elegir(vistos: List<Visto>, centroX: Float = 0.5f, centroY: Float = 0.45f, radio: Float = 0.28f): Double? =
        vistos.flatMap { v -> precios(v.texto).map { p -> v to p } }
            .map { (v, p) ->
                val d = Math.hypot((v.cx - centroX).toDouble(), ((v.cy - centroY) * 1.4).toDouble())
                Triple(p.monto, d, d - (if (p.conSigno) 0.06 else 0.0) - v.alto * 0.5)
            }
            .filter { it.second <= radio }
            .minByOrNull { it.third }?.first

    /** Para que el número no salte: se acepta cuando se vio [veces] cuadros seguidos. */
    class Estable(private val veces: Int = 2) {
        private var ultimo: Double? = null; private var cuenta = 0
        var actual: Double? = null; private set
        fun ver(n: Double?): Double? {
            if (n == null) { cuenta = 0; ultimo = null; return actual }
            if (n == ultimo) cuenta++ else { ultimo = n; cuenta = 1 }
            if (cuenta >= veces) actual = n
            return actual
        }
    }
}
