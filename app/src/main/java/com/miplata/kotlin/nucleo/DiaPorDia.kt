package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🏔️ "¿Alcanza para todo?": la plata del viaje día por día. Arranca con lo que tienen para gastar allá y le va restando
   lo que sale cada día: peajes, comida y micro, paseos y la vuelta. Los días que ya pasaron cuentan lo que anotaron de verdad.
   La página de Mariela hace esta misma cuenta (herramientas/web-viaje/dias.js) con lo que manda [aJson]. */
object DiaPorDia {
    /** Un renglón de la ventanita. */
    data class Linea(val icono: String, val nombre: String, val monto: Double, val sub: String = "")
    /** Algo que se paga ese día, para los dos. [tipo]: ida, com, pas, vue o aloj. */
    data class Cosa(val tipo: String, val icono: String, val nombre: String, val monto: Double, val lineas: List<Linea> = emptyList())
    /** Lo que se sabe de cada día antes de salir. */
    data class Guion(val fecha: String, val titulo: String, val come: Boolean, val paseos: Double, val lineas: List<Linea>)
    /** [comida] = un día de comida y micro para los dos, redondeado para arriba. */
    data class Base(val comida: Double, val lineasComida: List<Linea>, val guion: List<Guion>)

    enum class Cuando { PASO, HOY, FALTA }
    /** [real] = lo que anotaron ese día. [cuesta] = lo que se le resta a la plata. [queda] = lo que les queda esa noche. */
    data class Dia(val fecha: String, val titulo: String, val cuando: Cuando, val cosas: List<Cosa>, val real: Double, val cuesta: Double, val queda: Double) {
        val plan: Double get() = cosas.sumOf { it.monto }
    }
    /** Todo en la moneda de allá. [arranca] = con lo que empiezan el primer día. */
    data class Plan(val arranca: Double, val porDolar: Double, val moneda: String, val dolares: Double, val local: Double, val dias: List<Dia>) {
        val sobra: Double get() = dias.last().queda
        val alcanza: Boolean get() = sobra >= 0
        val gastan: Double get() = arranca - sobra
        /** En dólares enteros, para abajo: nunca se promete un dólar de más. */
        fun enDolares(n: Double): Long = Math.floor(n / porDolar + 1e-6).toLong()
        /** Lo que sobra si por cada dólar les dan [otro]. */
        fun sobraA(otro: Double): Double = sobra + dolares * (otro - porDolar)
        /** El cambio más bajo con el que todavía alcanza (de a 10). 0 = alcanza igual. */
        val cambioMinimo: Double get() = if (dolares <= 0) 0.0 else Math.ceil((porDolar - sobra / dolares) / 10 - 1e-9).coerceAtLeast(0.0) * 10
    }

    /** Lo que ya anotaron: cuánto, en qué moneda, qué día y qué parada del plan cumple. */
    data class Gasto(val monto: Double, val moneda: String, val fecha: String, val parada: String = "")

    private fun mil(n: Double) = Math.ceil(n / 1000 - 1e-9) * 1000

    /** null = no es un viaje a Chile con fecha: para otros lugares no hay precios ni itinerario. */
    fun base(v: Vacaciones, precios: PreciosDestino.Lista?): Base? {
        if (v.moneda != "CLP" || v.fechaIda.isEmpty() || v.dias < 1) return null
        val com = PreciosDestino.dia(precios ?: PreciosDestino.SIN_PRECIOS)
        val itinerario = Paseos.itinerario(v.destino, v.dias).associateBy { it.dia }
        val ida = Fechas.dia(v.fechaIda); val n = v.diasViaje + 1
        return Base(mil(com.total), com.renglones.map { Linea(it.icono, it.nombre, it.monto, it.detalle) }, (1..n).map { d ->
            val i = itinerario[d]
            Guion(Fechas.iso(ida + d - 1), if (d == n) "La vuelta a casa" else i?.titulo ?: if (d == 1) "Cruzar y llegar" else "Día $d", d < n,
                (i?.paraDos ?: 0).toDouble(), i?.let { x ->
                    x.turnos.map { t -> Linea(t.paseo.icono, t.paseo.nombre, if (t.paseo.clp < 0) -1.0 else t.paraDos.toDouble(), if (t.paseo.clp < 0) "sale de la comida" else "a las ${t.hora}") } +
                        listOfNotNull(if (x.aparte > 0) Linea("🚌", "Para moverse", x.aparte.toDouble(), x.aparteDe) else null)
                }.orEmpty())
        })
    }

    /** Los peajes de ida con margen por si toca el horario caro, y la vuelta para arriba (igual que [ParaVolver]). */
    fun conMargen(ida: Double): Double = mil(ida * ParaGastar.MARGEN_IDA)

    fun calcular(b: Base, pg: ParaGastar.Resultado, paradas: List<EnElCamino.Parada>, gastos: List<Gasto>, hoy: String): Plan? {
        if (b.guion.isEmpty() || pg.porDolar <= 0) return null
        val sale = b.guion.first().fecha
        fun enLocal(g: Gasto) = when (g.moneda) { pg.moneda -> g.monto; "USD" -> g.monto * pg.porDolar; else -> 0.0 }
        val alla = gastos.filter { it.monto > 0 && it.parada != EnElCamino.ALOJAMIENTO && it.fecha >= sale && it.fecha <= hoy }
        val arranca = pg.dolares * pg.porDolar + pg.local + alla.sumOf { enLocal(it) }
        var queda = arranca
        val ultimo = b.guion.last().fecha
        val dias = b.guion.map { d ->
            val cuando = if (d.fecha < hoy) Cuando.PASO else if (d.fecha == hoy) Cuando.HOY else Cuando.FALTA
            /* lo que se pagó otro día no se vuelve a contar en este */
            fun faltan(vuelta: Boolean) = paradas.filter { p -> p.moneda == pg.moneda && p.vuelta == vuelta && p.monto > 0 &&
                gastos.none { it.parada == p.id && it.fecha != d.fecha } }
            fun lineas(l: List<EnElCamino.Parada>) = l.map { Linea(if (it.tipo == EnElCamino.Tipo.NAFTA) "⛽" else "🛣️", it.titulo, it.monto) }
            val cosas = listOfNotNull(
                faltan(false).takeIf { d.fecha == sale && it.isNotEmpty() }?.let { Cosa("ida", "🛣️", "Peajes hasta allá", conMargen(it.sumOf { p -> p.monto }), lineas(it)) },
                if (d.fecha == sale && pg.alojamiento > 0) Cosa("aloj", "🏠", "Alojamiento sin pagar", pg.alojamiento) else null,
                if (d.come) Cosa("com", "🍽️", "Comida y micro", b.comida, b.lineasComida) else null,
                faltan(true).takeIf { d.fecha == ultimo && it.isNotEmpty() }?.let { l ->
                    Cosa("vue", "🛣️", if (l.any { it.tipo == EnElCamino.Tipo.NAFTA }) "Peajes y bencina" else "Peajes", ParaVolver.redondear(l.sumOf { it.monto }), lineas(l)) },
                if (d.lineas.isNotEmpty()) Cosa("pas", d.lineas.first().icono, if (d.fecha == ultimo) d.lineas.first().nombre + ", si hay tiempo" else "Paseos del día", d.paseos, d.lineas) else null)
            val real = alla.filter { it.fecha == d.fecha }.sumOf { enLocal(it) }
            val plan = cosas.sumOf { it.monto }
            val cuesta = when (cuando) { Cuando.PASO -> real; Cuando.HOY -> maxOf(plan, real); Cuando.FALTA -> plan }
            queda -= cuesta
            Dia(d.fecha, d.titulo, cuando, cosas, real, cuesta, queda)
        }
        return Plan(arranca, pg.porDolar, pg.moneda, pg.dolares, pg.local, dias)
    }

    /** Los precios del dólar para jugar en "¿y si baja?": el de ahora, 5% y 10% menos, de a 10. */
    fun cambiosParaProbar(r: Double): List<Double> = listOf(r, Math.round(r * 0.095) * 10.0, Math.round(r * 0.09) * 10.0)

    /** Lo que necesita la página de Mariela para hacer la misma cuenta sola, aunque esta app esté cerrada. */
    fun aJson(b: Base): JsonObject {
        fun l(x: List<Linea>) = JsonArray(x.map { JsonObject(mapOf("i" to JsonPrimitive(it.icono), "n" to JsonPrimitive(it.nombre), "m" to JsonPrimitive(it.monto), "s" to JsonPrimitive(it.sub))) })
        return JsonObject(mapOf("com" to JsonPrimitive(b.comida), "comL" to l(b.lineasComida), "margen" to JsonPrimitive(ParaGastar.MARGEN_IDA),
            "dias" to JsonArray(b.guion.map { JsonObject(mapOf("f" to JsonPrimitive(it.fecha), "t" to JsonPrimitive(it.titulo), "come" to JsonPrimitive(it.come),
                "p" to JsonPrimitive(it.paseos), "l" to l(it.lineas))) })))
    }

    /** 🏷️ Un sello: lo que ya está resuelto y no sale de los dólares. [falta] = todavía no. */
    data class Sello(val clave: String, val icono: String, val nombre: String, val estado: String, val falta: Boolean = false)

    /** Lo del auto y los papeles que se muestra como sello cuando está tildado en la Lista para salir: (texto, ícono, nombre, estado). */
    private val DE_LA_LISTA = listOf(listOf("soapex", "📄", "SOAPEX", "pagado"), listOf("matafuego", "🧯", "Matafuegos", "listo"),
        listOf("balanceo", "🛞", "Balanceo", "listo"))

    fun sellos(v: Vacaciones, lista: ListaSalir?, hechas: Set<String>): List<Sello> {
        val items = lista?.grupos.orEmpty().flatMap { it.items }
        val paradas = EnElCamino.paradas(v)
        return listOfNotNull(if (v.alojTotal > 0) Sello("aloj", "🏠", "Alojamiento", if (v.alojPagado) "pagado" else "falta pagar", !v.alojPagado) else null) +
            DE_LA_LISTA.mapNotNull { (busca, icono, nombre, estado) ->
                items.filter { busca in it.t.lowercase() }.takeIf { it.isNotEmpty() }?.let { l -> l.any { it.hecho }.let { Sello(busca, icono, nombre, if (it) estado else "falta", !it) } }
            } + listOfNotNull(
                if (paradas.any { it.id == EnElCamino.SALIDA && it.monto > 0 }) Sello("tanque", "💳".takeIf { v.tanqueMariela } ?: "⛽", "Primer tanque",
                    if (EnElCamino.SALIDA in hechas) "cargado" else if (v.tanqueMariela) "con tarjeta" else "de los pesos", EnElCamino.SALIDA !in hechas) else null,
                paradas.filter { it.moneda == "ARS" && it.id != EnElCamino.SALIDA && it.monto > 0 }.takeIf { it.isNotEmpty() }?.let { l ->
                    l.any { it.id !in hechas }.let { Sello("pesos", "🇦🇷", if (v.planCarga?.ultimaEstacion?.contains("Uspallata") == true) "Uspallata" else "Ruta de acá", if (it) "de los pesos" else "pagado", it) } })
    }
}
