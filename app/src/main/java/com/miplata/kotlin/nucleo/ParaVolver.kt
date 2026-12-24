package com.miplata.kotlin.nucleo

/* 🛣️ "Para volver": los últimos días recuerda guardar la plata de allá para los peajes y la bencina de la vuelta.
   Ya está separada de lo que se gasta por día (ParaGastar.ruta): acá solo se avisa, no se vuelve a descontar.
   La página de Mariela hace esta misma cuenta (paraVolver en app.js). */
object ParaVolver {
    /** Cuántos días antes de volver se prende el aviso. */
    const val DIAS_ANTES = 2L

    /** @param listo ya tocaron "Ya los tengo". */
    data class Aviso(val monto: Double, val moneda: String, val fechaVuelta: String, val bencina: Boolean, val peajes: Boolean, val listo: Boolean) {
        val para: String get() = listOfNotNull("los peajes".takeIf { peajes }, "la bencina".takeIf { bencina }).joinToString(" y ")
    }

    /** Para arriba, a billetes fáciles: de a 5.000 en las monedas de muchos ceros. */
    fun redondear(n: Double): Double {
        val paso = if (n >= 5_000) 5_000.0 else if (n >= 500) 500.0 else 10.0
        return Math.ceil(n / paso - 1e-9) * paso
    }

    /** null = no toca avisar: faltan más de [DIAS_ANTES] días, ya volvieron, o no queda nada por pagar de la vuelta. */
    fun calcular(v: Vacaciones, hechas: Set<String>, hoy: String, listo: Boolean): Aviso? {
        val mon = v.moneda; val vuelve = v.fechaVuelta
        if (!v.fuera || mon == "ARS" || mon.isEmpty() || vuelve.isEmpty()) return null
        val dia = Fechas.dia(hoy); val fin = Fechas.dia(vuelve)
        if (dia < maxOf(fin - DIAS_ANTES, Fechas.dia(v.fechaIda)) || dia > fin) return null
        val faltan = EnElCamino.paradas(v).filter { it.vuelta && it.moneda == mon && it.monto > 0 && it.id !in hechas }
        if (faltan.isEmpty()) return null
        return Aviso(redondear(faltan.sumOf { it.monto }), mon, vuelve,
            bencina = faltan.any { it.tipo == EnElCamino.Tipo.NAFTA }, peajes = faltan.any { it.tipo == EnElCamino.Tipo.PEAJE }, listo = listo)
    }

    /** "hoy", "mañana" o "el sábado". */
    fun cuando(fechaVuelta: String, hoy: String): String = when (Fechas.dia(fechaVuelta) - Fechas.dia(hoy)) {
        0L -> "hoy"; 1L -> "mañana"; else -> "el " + Fechas.nombreDia(Fechas.dia(fechaVuelta)).lowercase()
    }
}
