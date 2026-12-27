package com.miplata.kotlin.nucleo

/* 🏖️ "Para gastar en Chile": UNA sola cuenta, en la moneda de allá y con lo que tienen de verdad (no con el plan):
   los dólares que les quedan + los de allá que tienen − lo que falta pagar de la ruta allá (peajes y bencina).
   Lo que todavía falta comprar no cuenta (PlataDelViaje), y los pesos argentinos van aparte: allá no sirven. La página de Mariela hace esta misma cuenta (paraGastar en app.js). */
object ParaGastar {

    /**
     * @param dolares / [local] lo que les queda de cada moneda ([local] puede ser negativo: pagaron allá con los dólares o con tarjeta).
     * @param porDolar cuánto de la moneda de allá dan por 1 dólar.
     * @param ida / [vuelta] lo que falta pagar de la ruta en la moneda de allá.
     */
    data class Resultado(val moneda: String, val dolares: Double, val local: Double, val porDolar: Double,
                         val ida: Double, val vuelta: Double, val dias: Int,
                         /** el alojamiento, si todavía hay que pagarlo allá (0 = pagado). */
                         val alojamiento: Double = 0.0) {
        val ruta: Double get() = ida + vuelta
        val dolaresAlla: Double get() = dolares * porDolar
        val total: Double get() = dolaresAlla + local - ruta - alojamiento
        val porDia: Double get() = total.coerceAtLeast(0.0) / dias
        /** Para mostrar: en monedas de muchos ceros, de a 100. */
        fun redondo(n: Double): Double = if (porDolar >= 100) Math.round(n / 100) * 100.0 else Math.round(n).toDouble()
    }

    /** Lo que falta pagar de la ruta en [moneda]: (ida, vuelta), sin las paradas ya marcadas. */
    fun rutaPendiente(paradas: List<EnElCamino.Parada>, hechas: Set<String>, moneda: String): Pair<Double, Double> {
        val (vuelta, ida) = paradas.filter { it.moneda == moneda && it.id !in hechas }.partition { it.vuelta }
        return ida.sumOf { it.monto } to vuelta.sumOf { it.monto }
    }

    const val MARGEN_IDA = 1.35

    /** Los pocos que conviene comprar acá: los peajes de la ida con margen para la tarifa más cara
        (en hora punta, entrar a Viña sale un tercio más), redondeado para arriba. Con pesos argentinos salen más caros
        que cambiando dólares allá, así que el resto se cambia allá. 0 = no hay peajes. */
    fun paraArrancar(ida: Double): Double {
        if (ida <= 0) return 0.0
        val n = ida * MARGEN_IDA
        val paso = Math.pow(10.0, Math.floor(Math.log10(n.coerceAtLeast(1.0)))) / 2
        return Math.ceil(n / paso - 1e-9) * paso
    }

    /** null = el viaje no es a otro país con su moneda, falta la cotización o no cargaron dólares ni plata de allá.
        [queda] = lo que les queda por moneda (LoQueQueda). */
    fun calcular(v: Vacaciones, queda: Map<String, Double>, hechas: Set<String>, porDolar: Double, hoy: String): Resultado? {
        val mon = v.moneda
        if (!v.fuera || mon == "ARS" || mon == "USD" || porDolar <= 0) return null
        val usd = queda["USD"] ?: 0.0; val local = queda[mon] ?: 0.0
        if (usd <= 0 && local <= 0) return null
        val (ida, vuelta) = rutaPendiente(EnElCamino.paradas(v), hechas, mon)
        val dia = EnElCamino.diaDelViaje(v, hoy)
        val a = v.alojamiento
        val aloj = if (a == null || v.alojPagado) 0.0 else when (a.moneda.ifEmpty { if (a.extranjera) mon else "ARS" }) {
            "USD" -> v.alojTotal * porDolar; mon -> v.alojTotal; else -> 0.0 }
        return Resultado(mon, usd, local, porDolar, ida, vuelta, (v.diasViaje - (dia ?: 1) + 1).coerceAtLeast(1), aloj)
    }
}
