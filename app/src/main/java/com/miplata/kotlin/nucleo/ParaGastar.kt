package com.miplata.kotlin.nucleo

/* 🏖️ "Para gastar en Chile": UNA sola cuenta, en la moneda de allá y con lo que tienen de verdad (no con el plan):
   los dólares que les quedan + los de allá que tienen − lo que falta pagar de la ruta allá (peajes y bencina).
   Los pesos argentinos van aparte: allá no sirven. La página de Mariela hace esta misma cuenta (paraGastar en app.js). */
object ParaGastar {
    /** Para la primera noche, además de los peajes de la ida. */
    private const val PRIMERA_NOCHE_USD = 20.0

    /**
     * @param dolares / [local] lo que les queda de cada moneda ([local] puede ser negativo: pagaron allá con los dólares o con tarjeta).
     * @param porDolar cuánto de la moneda de allá dan por 1 dólar.
     * @param comprar los de allá que conviene comprar antes de salir y todavía no compraron (0 = ya está, o ya salieron).
     * @param ida / [vuelta] lo que falta pagar de la ruta en la moneda de allá.
     */
    data class Resultado(val moneda: String, val dolares: Double, val local: Double, val porDolar: Double, val comprar: Double,
                         val ida: Double, val vuelta: Double, val dias: Int,
                         /** el alojamiento, si todavía hay que pagarlo allá (0 = pagado). */
                         val alojamiento: Double = 0.0) {
        val ruta: Double get() = ida + vuelta
        val dolaresAlla: Double get() = dolares * porDolar
        val total: Double get() = dolaresAlla + local + comprar - ruta - alojamiento
        val porDia: Double get() = total.coerceAtLeast(0.0) / dias
    }

    /** Lo que falta pagar de la ruta en [moneda]: (ida, vuelta), sin las paradas ya marcadas. */
    fun rutaPendiente(paradas: List<EnElCamino.Parada>, hechas: Set<String>, moneda: String): Pair<Double, Double> {
        val (vuelta, ida) = paradas.filter { it.moneda == moneda && it.id !in hechas }.partition { it.vuelta }
        return ida.sumOf { it.monto } to vuelta.sumOf { it.monto }
    }

    /** Pocos, solo para arrancar: los peajes de la ida y algo para la primera noche, redondeado para arriba. */
    fun paraArrancar(ida: Double, porDolar: Double): Double {
        val n = ida + PRIMERA_NOCHE_USD * porDolar
        val paso = Math.pow(10.0, Math.floor(Math.log10(n.coerceAtLeast(1.0))))
        return Math.ceil(n / paso - 1e-9) * paso
    }

    /** null = el viaje no es a otro país con su moneda, falta la cotización o no cargaron dólares ni plata de allá.
        [queda] = lo que les queda por moneda (LoQueQueda). [compraron] = ya anotaron una compra de la moneda de allá. */
    fun calcular(v: Vacaciones, queda: Map<String, Double>, compraron: Boolean, hechas: Set<String>, porDolar: Double, hoy: String): Resultado? {
        val mon = v.moneda
        if (!v.fuera || mon == "ARS" || mon == "USD" || porDolar <= 0) return null
        val usd = queda["USD"] ?: 0.0; val local = queda[mon] ?: 0.0
        if (usd <= 0 && local <= 0) return null
        val (ida, vuelta) = rutaPendiente(EnElCamino.paradas(v), hechas, mon)
        val dia = EnElCamino.diaDelViaje(v, hoy)
        val antes = dia == null && (v.fechaIda.isEmpty() || hoy < v.fechaIda)
        val comprar = if (antes && !compraron && local <= 0) paraArrancar(ida, porDolar) else 0.0
        val a = v.alojamiento
        val aloj = if (a == null || v.alojPagado) 0.0 else when (a.moneda.ifEmpty { if (a.extranjera) mon else "ARS" }) {
            "USD" -> v.alojTotal * porDolar; mon -> v.alojTotal; else -> 0.0 }
        return Resultado(mon, usd, local, porDolar, comprar, ida, vuelta, (v.diasViaje - (dia ?: 1) + 1).coerceAtLeast(1), aloj)
    }
}
