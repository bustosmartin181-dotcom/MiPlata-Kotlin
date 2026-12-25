package com.miplata.kotlin.nucleo

/* 🏖️ La plata para gastar allá: la comida y las salidas del plan, más lo que se fue liberando
   (los imprevistos que se sacaron con la ✕ y el primer tanque, si va con la tarjeta de Mariela).
   Solo es plata libre de verdad si el fondo alcanza: si al viaje todavía le faltaba plata, primero tapa eso. */
object PlataLibre {
    /**
     * @param imprevistos lo que se liberó al sacar los imprevistos. @param tanque lo que se liberó del primer tanque.
     * @param libre lo que de verdad queda libre (nunca más que lo liberado, ni más de lo que sobra en el fondo).
     * @param falta lo que todavía falta juntar para el viaje (0 = el fondo alcanza).
     * @param sobraAparte lo que sobra en el fondo además de lo liberado.
     */
    data class Resultado(val imprevistos: Double, val tanque: Double, val libre: Double, val comida: Double, val salidas: Double,
                         val otros: Double, val falta: Double, val sobraAparte: Double, val dias: Int) {
        val liberado: Double get() = imprevistos + tanque
        /** Todo lo que pueden gastar allá, sin contar alojamiento ni ruta. */
        val disponible: Double get() = comida + salidas + otros + libre
        val porDia: Double get() = disponible / dias.coerceAtLeast(1)
    }

    fun calcular(v: Vacaciones, fondo: Double): Resultado {
        val antes = v.copy(tanqueMariela = false, imprevistos = if (v.imprevistos > 0) v.imprevistos else v.impQuitados)
        val liberado = (antes.total - v.total).coerceAtLeast(0.0)
        val tanque = if (v.pagaMariela) v.primerTanque.coerceAtMost(liberado) else 0.0
        val sobra = fondo - v.total
        val libre = if (fondo <= 0) liberado else sobra.coerceIn(0.0, liberado)
        fun rubro(n: String) = v.rubros.filter { it.viaje == null && it.n.trim().startsWith(n, true) }.sumOf { v.totalRubro(it) }
        val comida = rubro("Comida"); val salidas = rubro("Salidas")
        val otros = v.rubros.filter { it.viaje == null }.sumOf { v.totalRubro(it) } - comida - salidas - rubro("Alojamiento")
        return Resultado(liberado - tanque, tanque, libre, comida, salidas, otros.coerceAtLeast(0.0),
            if (fondo > 0) (-sobra).coerceAtLeast(0.0) else 0.0, if (fondo > 0) (sobra - liberado).coerceAtLeast(0.0) else 0.0, if (v.conReserva) v.dias else v.diasViaje)
    }
}
