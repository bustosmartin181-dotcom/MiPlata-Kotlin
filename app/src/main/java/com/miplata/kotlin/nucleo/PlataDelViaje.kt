package com.miplata.kotlin.nucleo

/* 💰 "La plata": para qué sirve cada parte de lo que tienen.
   1) Para gastar allá (ParaGastar): solo lo que ya tienen. 2) Falta comprar: no cuenta hasta tocar "Ya compré".
   3) Los pesos argentinos, siempre partidos: para comprar lo que falta, para la nafta y los peajes de acá, y sin tocar. */
object PlataDelViaje {
    /** Lo que falta comprar antes de salir: [monto] de [moneda], a [precio] pesos cada uno. */
    data class Compra(val moneda: String, val monto: Double, val precio: Double) {
        val pesos: Double get() = Math.round(monto * precio).toDouble()
    }

    /**
     * Lo que conviene comprar antes de salir (vacío = nada, o ya salieron).
     * @param elegido lo que decidieron por moneda (0 = ya lo compraron). Lo que no está ahí, lo sugiere la app: unos pocos de los de allá
     * para arrancar, y los dólares que faltan para llegar a la comida y las salidas del plan (sin tocar los pesos de la nafta).
     * @param tienen lo que les queda por moneda.
     * De la moneda de allá, un "ya lo compraron" vale solo si la tienen: si les quedó en cero (borraron la compra, corrigieron la cuenta), vuelve a faltar.
     * @param cambianAlla decidieron no comprar acá la moneda de allá: la sacan de los dólares al cruzar.
     */
    fun faltaComprar(v: Vacaciones, pg: ParaGastar.Resultado, elegido: Map<String, Double>, tienen: Map<String, Double>,
                     hechas: Set<String>, precioDolar: Double, precioAlla: Double, hoy: String, cambianAlla: Boolean = false): List<Compra> {
        if (v.fechaIda.isNotEmpty() && hoy >= v.fechaIda) return emptyList()
        val alla = Compra(pg.moneda, if (cambianAlla) 0.0 else elegido[pg.moneda]?.takeIf { it > 0 } ?: if (pg.local > 0) 0.0 else ParaGastar.paraArrancar(pg.ida), precioAlla)
        val dolares = Compra("USD", elegido["USD"] ?: dolaresParaElPlan(v, pg, alla, (tienen["ARS"] ?: 0.0) - rutaDeAca(v, hechas), precioDolar), precioDolar)
        return listOf(dolares, alla).filter { it.monto > 0 }
    }

    private fun dolaresParaElPlan(v: Vacaciones, pg: ParaGastar.Resultado, alla: Compra, pesosLibres: Double, precio: Double): Double {
        val sin = v.copy(conTarjeta = false); val unidad = sin.factorDe(pg.moneda)
        if (unidad <= 0 || precio <= 0) return 0.0
        val plan = PlataLibre.calcular(sin, 0.0).let { it.comida + it.salidas + it.otros } / unidad
        val faltan = Math.ceil((plan - pg.total - alla.monto) / pg.porDolar / 10 - 1e-9) * 10
        val alcanza = Math.floor((pesosLibres - alla.pesos) / precio / 10) * 10
        return minOf(faltan, alcanza).coerceAtLeast(0.0)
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

    /** Reparte lo que tienen más lo que falta comprar. [prex] = los dólares que van a Prex (nunca más de los que hay). null = no usan Prex.
        La página de Mariela hace la misma cuenta (comoLlevarla en app.js). */
    fun comoLlevarla(pg: ParaGastar.Resultado, faltan: List<Compra>, prex: Double): Llevar? {
        if (prex <= 0) return null
        val usd = (pg.dolares + faltan.filter { it.moneda == "USD" }.sumOf { it.monto }).coerceAtLeast(0.0)
        val alla = (pg.local + faltan.filter { it.moneda == pg.moneda }.sumOf { it.monto }).coerceAtLeast(0.0)
        val enPrex = minOf(prex, usd)
        return Llevar(usd - enPrex, alla, enPrex)
    }

    fun pesos(v: Vacaciones, tienen: Map<String, Double>, faltan: List<Compra>, hechas: Set<String>) =
        Pesos(tienen["ARS"] ?: 0.0, faltan.sumOf { it.pesos }, rutaDeAca(v, hechas))
}
