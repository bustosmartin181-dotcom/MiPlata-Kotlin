package com.miplata.kotlin.nucleo

/* 💰 "La plata": para qué sirve cada parte de lo que tienen.
   1) Lo que tienen, igual que el banco, y cuánto da por día (ParaGastar). 2) Falta comprar: no cuenta hasta tocar "Ya compré".
   3) Los pesos argentinos, siempre partidos: para comprar lo que falta, para la nafta y los peajes de acá, y sin tocar. */
object PlataDelViaje {
    /** Lo que falta comprar antes de salir: [monto] de [moneda], a [precio] pesos cada uno. */
    data class Compra(val moneda: String, val monto: Double, val precio: Double) {
        val pesos: Double get() = Math.round(monto * precio).toDouble()
    }

    /**
     * Lo que conviene comprar antes de salir (vacío = nada, o ya salieron).
     * @param elegido lo que decidieron por moneda (0 = ya lo compraron). De la moneda de allá, si no está ahí, la app sugiere
     * unos pocos para arrancar. Dólares no manda a comprar: eso lo deciden.
     * De la moneda de allá, un "ya lo compraron" vale solo si la tienen: si les quedó en cero (borraron la compra, corrigieron la cuenta), vuelve a faltar.
     * @param cambianAlla decidieron no comprar acá la moneda de allá: la sacan de los dólares al cruzar.
     */
    fun faltaComprar(v: Vacaciones, pg: ParaGastar.Resultado, elegido: Map<String, Double>,
                     precioDolar: Double, precioAlla: Double, hoy: String, cambianAlla: Boolean = false): List<Compra> {
        if (v.fechaIda.isNotEmpty() && hoy >= v.fechaIda) return emptyList()
        val alla = Compra(pg.moneda, if (cambianAlla) 0.0 else elegido[pg.moneda]?.takeIf { it > 0 } ?: if (pg.local > 0) 0.0 else ParaGastar.paraArrancar(pg.ida), precioAlla)
        val dolares = Compra("USD", elegido["USD"] ?: 0.0, precioDolar)
        return listOf(dolares, alla).filter { it.monto > 0 }
    }

    /** Lo elegido, después de anotar un cambio: lo que se compró con pesos deja de faltar.
        [listo] = tocaron "Ya compré": no falta más, aunque hayan comprado otro monto. */
    fun trasComprar(elegido: Map<String, Double>, c: EnElCamino.Cambio, listo: Boolean): Map<String, Double> = when {
        listo -> elegido + (c.a to 0.0)
        c.de == "ARS" && c.a in elegido -> elegido + (c.a to (elegido.getValue(c.a) - c.montoA).coerceAtLeast(0.0))
        else -> elegido
    }

    /** Lo elegido, después de borrar un cambio que no hicieron: lo que se había comprado con pesos vuelve a faltar. */
    fun trasQuitar(elegido: Map<String, Double>, c: EnElCamino.Cambio): Map<String, Double> =
        if (c.de == "ARS" && c.a in elegido) elegido + (c.a to elegido.getValue(c.a) + c.montoA) else elegido

    /** ⛽ La nafta y los peajes de acá que faltan pagar, ida y vuelta, con un margen y redondeado para arriba.
        El primer tanque no cuenta si va con la tarjeta de Mariela. La página de Mariela hace la misma cuenta (rutaDeAca en app.js). */
    fun rutaDeAca(v: Vacaciones, hechas: Set<String>): Double = conMargen(EnElCamino.paradas(v)
        .filter { it.moneda == "ARS" && it.id !in hechas && !(v.tanqueMariela && it.id == EnElCamino.SALIDA) }.sumOf { it.monto })

    fun conMargen(n: Double): Double = if (n <= 0) 0.0 else Math.ceil(n * 1.05 / 10_000 - 1e-9) * 10_000

    /** Los pesos argentinos, partidos. [sinTocar] negativo = no alcanza. */
    data class Pesos(val total: Double, val comprar: Double, val ruta: Double) {
        val sinTocar: Double get() = total - comprar - ruta
    }

    /** 🧳 Cómo llevar la plata: dólares en billetes, plata de allá en billetes y dólares en Prex. */
    data class Llevar(val billetesUsd: Double, val billetesAlla: Double, val prex: Double)

    /** 💵 Los dólares que conviene dejar en billetes si todavía no dijeron cuánto va en Prex. */
    const val EN_MANO = 100.0
    /** Cuánto llevar en Prex: lo que eligieron o, si no dijeron nada, todo menos [EN_MANO]. */
    fun enPrex(elegido: Double?, dolares: Double): Double = (elegido ?: Math.floor(dolares - EN_MANO)).coerceIn(0.0, dolares.coerceAtLeast(0.0))

    /** Reparte lo que tienen (lo que falta comprar no cuenta). [prex] = los dólares que van a Prex, nunca más de los que hay.
        La página de Mariela hace la misma cuenta (comoLlevarla en app.js). */
    fun comoLlevarla(pg: ParaGastar.Resultado, prex: Double): Llevar {
        val usd = pg.dolares.coerceAtLeast(0.0); val enPrex = enPrex(prex, usd)
        return Llevar(usd - enPrex, pg.local.coerceAtLeast(0.0), enPrex)
    }

    fun pesos(v: Vacaciones, tienen: Map<String, Double>, faltan: List<Compra>, hechas: Set<String>) =
        Pesos(tienen["ARS"] ?: 0.0, faltan.sumOf { it.pesos }, rutaDeAca(v, hechas))
}
