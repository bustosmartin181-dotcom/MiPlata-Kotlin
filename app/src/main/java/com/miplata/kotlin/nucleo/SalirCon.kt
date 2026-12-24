package com.miplata.kotlin.nucleo

/* 💵 "Salí de Mendoza con…": cuánta plata de allá (pesos chilenos) comprar antes de salir, partida en dos sobres:
   🚗 el de la ida (peajes y, si se paga así, el alojamiento) y 🏠 el de la vuelta (bencina allá y peajes de vuelta).
   Todo en efectivo. Los montos de la ruta salen de [RutaPorTramo], así coinciden con la pantalla de La ruta. */
object SalirCon {

    /**
     * @param alla código de la moneda de allá ("CLP").
     * @param allaIda / [allaVuelta] lo de cada sobre, en la moneda de allá.
     * @param alojamiento lo que sale todo el alojamiento en [alojMoneda] (0 = no está cargado).
     * @param alojDolares el alojamiento en dólares (null = no se puede pasar). @param alojAlla en la moneda de allá (null = falta el cambio).
     * @param pesosParaComprar cuántos pesos argentinos sale comprar los de allá en una casa de cambio de acá (redondeado a mil).
     * @param dolaresResto dólares para lo demás (comida, salidas, imprevistos), sin el alojamiento.
     */
    data class Resultado(val alla: String, val allaIda: Double, val allaVuelta: Double, val pesosParaComprar: Double,
                         val peajesIda: Int, val peajesVuelta: Int, val bencinaVuelta: Boolean,
                         val alojamiento: Double, val alojMoneda: String, val alojDolares: Double?, val alojAlla: Double?, val alojEnAlla: Boolean,
                         val dolaresResto: Double?, val pesosIda: Double, val pesosVuelta: Double, val idaYVuelta: Boolean,
                         /** pesos que cobra una casa de cambio de acá por 1 unidad de allá (0 = no se sabe). */
                         val porUnidadAca: Double = 0.0,
                         /** 🎉 dólares de más para gastar allá, con la plata que se liberó (ver [PlataLibre]). */
                         val dolaresLibres: Double = 0.0) {
        val allaTotal: Double get() = allaIda + allaVuelta
        /** 🇺🇸 Los dólares para llevar: el alojamiento (si se paga en dólares) + comida, salidas e imprevistos. */
        val dolaresTotal: Double get() = (if (alojEnAlla) 0.0 else alojDolares ?: 0.0) + (dolaresResto ?: 0.0) + dolaresLibres
        /** Suma la plata libre, en dólares enteros al precio del banco. */
        fun conLibre(pesos: Double, pesosPorDolarBanco: Double) =
            if (pesos <= 0 || pesosPorDolarBanco <= 0) this else copy(dolaresLibres = Math.floor(pesos / pesosPorDolarBanco))
        /** Cuánto se ahorra pagando el alojamiento con dólares del banco (cambiados allá) en vez de comprar los de allá acá.
            null = no aplica (se paga con los de allá, o faltan cotizaciones). Puede ser negativo (sale más caro). */
        fun ahorroConDolares(pesosPorDolarBanco: Double): Double? {
            if (alojEnAlla || pesosPorDolarBanco <= 0 || porUnidadAca <= 0) return null
            val enAlla = alojAlla ?: return null
            val dol = alojDolares ?: return null
            return enAlla * porUnidadAca - dol * pesosPorDolarBanco
        }
    }

    /**
     * @param alojEnAlla true = el alojamiento se paga con la moneda de allá (va al sobre de la ida); false = en dólares.
     * @param allaPorDolar cuánto de la moneda de allá te dan por 1 dólar (para pasar el alojamiento). 0 = se usa el cambio del viaje.
     * @param pesosPorUnidadAca lo que cobra una casa de cambio de acá por 1 unidad de allá (0 = el cambio del viaje + 16%).
     * null = el viaje no es en auto a otro país con su propia moneda, o falta medir la ruta.
     */
    fun calcular(v: Vacaciones, alojEnAlla: Boolean, allaPorDolar: Double = 0.0, pesosPorUnidadAca: Double = 0.0): Resultado? {
        val mon = v.moneda
        if (!v.fuera || mon == "ARS" || mon == "USD") return null
        val tramos = RutaPorTramo.tramos(v).takeIf { it.isNotEmpty() } ?: return null
        val ida = tramos.first(); val vuelta = tramos.getOrNull(1)
        val porDolar = allaPorDolar.takeIf { it > 0 } ?: (if (v.cambio > 0 && v.dolar > 0) v.dolar / v.cambio else 0.0)

        /* el alojamiento: lo que dice la reserva, en su moneda (si ya está pagado, no se lleva) */
        val r = v.rubros.firstOrNull { it.n.startsWith("Alojamiento") && it.viaje == null && !v.alojPagado }
        val mAloj = r?.let { it.moneda.ifEmpty { if (it.extranjera) mon else "ARS" } } ?: "ARS"
        val aloj = r?.let { it.monto * (if (it.porDia) v.dias.coerceAtLeast(1) else 1) } ?: 0.0
        val alojDol: Double? = when {
            aloj <= 0 -> null
            mAloj == "USD" -> aloj
            mAloj == mon -> if (porDolar > 0) Math.ceil(aloj / porDolar - 1e-9) else null
            else -> null   // en pesos: se paga desde acá
        }
        val alojAlla: Double? = when {
            aloj <= 0 || mAloj == "ARS" -> null
            mAloj == mon -> aloj
            else -> alojDol?.takeIf { porDolar > 0 }?.let { Math.ceil(it * porDolar - 1e-9) }
        }
        val enAlla = alojEnAlla && alojAlla != null

        val allaIda = (ida.enOtras[mon] ?: 0.0) + (if (enAlla) alojAlla!! else 0.0)
        val allaVuelta = vuelta?.enOtras?.get(mon) ?: 0.0
        val porUnidad = pesosPorUnidadAca.takeIf { it > 0 } ?: (v.cambio * (1 + InformeViaje.MARGEN_CASA_ACA))
        val comprar = if (porUnidad > 0) Math.ceil((allaIda + allaVuelta) * porUnidad / 1000.0) * 1000.0 else 0.0

        /* los dólares para lo demás: todo lo de allá menos el alojamiento (que va aparte, en dólares o en el sobre) */
        val alojPesos = r?.takeIf { mAloj != "ARS" }?.let { v.copy(conTarjeta = false).totalRubro(it) } ?: 0.0
        val resto = InformeViaje.dolaresParaAfuera(v)?.let { (it - alojPesos / v.dolar).coerceAtLeast(0.0) }

        fun pasadas(t: RutaPorTramo.Tramo?) = t?.pasos?.filter { it.moneda == mon }?.sumOf { it.pasadas } ?: 0
        return Resultado(mon, allaIda, allaVuelta, comprar, pasadas(ida), pasadas(vuelta),
            vuelta?.pasos?.any { it.moneda == mon && it.litros > 0 } == true,
            aloj, mAloj, alojDol, alojAlla, enAlla, resto, ida.enPesos, vuelta?.enPesos ?: 0.0, vuelta != null, porUnidad)
    }
}
