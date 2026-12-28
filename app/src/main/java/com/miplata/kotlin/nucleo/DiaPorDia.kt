package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🏔️ "¿Alcanza para todo?": la plata del viaje día por día. Arranca con lo que tienen para gastar allá y le va restando
   lo que sale cada día: peajes, comida y micro, paseos y la vuelta. Los días que ya pasaron cuentan lo que anotaron de verdad.
   La página de Mariela hace esta misma cuenta (herramientas/web-viaje/dias.js) con lo que manda [aJson]. */
object DiaPorDia {
    /** Un renglón de la ventanita. [grupo] = de qué comida es (Desayuno, Cena…). */
    data class Linea(val icono: String, val nombre: String, val monto: Double, val sub: String = "", val grupo: String = "",
                     /** A qué hora, si es un lugar del itinerario. */
                     val hora: String = "")
    /** Algo que se paga ese día, para los dos. [tipo]: ida, com, pas, vue, aloj o ext (lo que les sumó un gasto que no hicieron). */
    data class Cosa(val tipo: String, val icono: String, val nombre: String, val monto: Double, val lineas: List<Linea> = emptyList(),
                    /** ✕ Los renglones que sacaron. */
                    val sacadas: List<Linea> = emptyList())
    /** Lo que se sabe de cada día antes de salir. */
    data class Guion(val fecha: String, val titulo: String, val come: Boolean, val paseos: Double, val lineas: List<Linea>,
                     /** 🚗 Lo que se paga en lugar de la micro si van en auto. Vacío = ese día no se elige. */
                     val auto: List<Linea> = emptyList())
    /** [comida] = un día de comida y micro para los dos, redondeado para arriba. */
    data class Base(val comida: Double, val lineasComida: List<Linea>, val guion: List<Guion>)

    /** 🚌🚗 Cómo van ese día, y lo que sale de cada forma. */
    data class Moverse(val enAuto: Boolean, val micro: Double, val auto: Double)

    enum class Cuando { PASO, HOY, FALTA }
    /** [real] = lo que anotaron ese día. [cuesta] = lo que se le resta a la plata. [queda] = lo que les queda esa noche. */
    data class Dia(val fecha: String, val titulo: String, val cuando: Cuando, val cosas: List<Cosa>, val real: Double, val cuesta: Double, val queda: Double,
                   val moverse: Moverse? = null) {
        /** 🏖️ Las playas de ese día, con su hora. */
        val playas: List<Linea> get() = cosas.flatMap { it.lineas }.filter(::esPlaya)
        val plan: Double get() = cosas.sumOf { it.monto }
    }
    /** Todo en la moneda de allá. [arranca] = con lo que empiezan el primer día. */
    data class Plan(val arranca: Double, val porDolar: Double, val moneda: String, val dolares: Double, val local: Double, val dias: List<Dia>,
                    /** ✕ Cuánto de lo que sobra viene de lo que sacaron (0 si lo reparten en los días). */
                    val ahorro: Double = 0.0) {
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

    /** ✕ Lo que se puede sacar si no lo gastan, de a uno: cada producto de la comida (lo que llevan de casa) y cada paseo.
        Se guarda "2027-01-05|com|Fideos" o, para todo el viaje, "todos|com|Café". */
    const val TODOS = "todos"
    /** 🛟 Lo que sacan queda para imprevistos (es lo que sobra). Con esta marca, en cambio, se reparte en los días. */
    const val REPARTIR = "repartir"
    /** Lo que sacaron con la ✕, sin las otras marcas (repartir, ir en auto). */
    fun hayAlgoSacado(marcas: Set<String>) = marcas.any { it != REPARTIR && !it.startsWith("auto|") }
    const val PARA_MOVERSE = "Para moverse"
    fun esPlaya(l: Linea) = l.hora.isNotEmpty() && l.nombre.startsWith("Playa")
    fun sePuedeSacar(c: Cosa, l: Linea) = l.monto > 0 && (c.tipo == "com" || c.tipo == "pas")
    fun clave(fecha: String, c: Cosa, l: Linea) = "$fecha|${c.tipo}|${l.nombre}"

    private fun mil(n: Double) = Math.ceil(n / 1000 - 1e-9) * 1000

    /** null = no es un viaje a Chile con fecha: para otros lugares no hay precios ni itinerario. */
    fun base(v: Vacaciones, precios: PreciosDestino.Lista?): Base? {
        if (v.moneda != "CLP" || v.fechaIda.isEmpty() || v.dias < 1) return null
        val com = PreciosDestino.dia(precios ?: PreciosDestino.SIN_PRECIOS)
        val itinerario = Paseos.itinerario(v.destino, v.dias).associateBy { it.dia }
        val ida = Fechas.dia(v.fechaIda); val n = v.diasViaje + 1
        return Base(mil(com.total), com.renglones.flatMap { r -> r.productos.map { Linea(it.icono, it.nombre, it.monto, it.detalle, it.grupo) } }, (1..n).map { d ->
            val i = itinerario[d]
            Guion(Fechas.iso(ida + d - 1), if (d == n) "La vuelta a casa" else i?.titulo ?: if (d == 1) "Cruzar y llegar" else "Día $d", d < n,
                (i?.paraDos ?: 0).toDouble(), i?.let { x ->
                    x.turnos.map { t -> Linea(t.paseo.icono, t.paseo.nombre, if (t.paseo.clp < 0) -1.0 else t.paraDos.toDouble(), if (t.paseo.clp < 0) "a las ${t.hora}, sale de la comida" else "a las ${t.hora}", hora = t.hora) } +
                        listOfNotNull(if (x.aparte > 0) Linea("🚌", PARA_MOVERSE, x.aparte.toDouble(), x.aparteDe) else null)
                }.orEmpty(),
                i?.auto?.takeIf { v.enAuto }?.let { a -> listOf(Linea("⛽", "Bencina", a.bencina(v).toDouble(), "unos ${a.km} km"), Linea("🅿️", "Estacionar", a.estacionar.toDouble(), "estimado, para todo el día")) }.orEmpty())
        })
    }

    /** Los peajes de ida con margen por si toca el horario caro, y la vuelta para arriba (igual que [ParaVolver]). */
    fun conMargen(ida: Double): Double = mil(ida * ParaGastar.MARGEN_IDA)

    fun calcular(b: Base, pg: ParaGastar.Resultado, paradas: List<EnElCamino.Parada>, gastos: List<Gasto>, hoy: String,
                 sacados: Set<String> = emptySet()): Plan? {
        if (b.guion.isEmpty() || pg.porDolar <= 0) return null
        val sale = b.guion.first().fecha
        fun enLocal(g: Gasto) = when (g.moneda) { pg.moneda -> g.monto; "USD" -> g.monto * pg.porDolar; else -> 0.0 }
        val alla = gastos.filter { it.monto > 0 && it.parada != EnElCamino.ALOJAMIENTO && it.fecha >= sale && it.fecha <= hoy }
        val arranca = pg.dolares * pg.porDolar + pg.local + alla.sumOf { enLocal(it) }
        val ultimo = b.guion.last().fecha
        val armados = b.guion.map { g ->
            /* 🚗 si ese día van en auto, la bencina y el estacionamiento van en lugar de la micro */
            val micro = g.lineas.filter { it.nombre == PARA_MOVERSE }.sumOf { it.monto }; val auto = g.auto.sumOf { it.monto }
            val enAuto = g.auto.isNotEmpty() && Paseos.enAuto(g.fecha) in sacados
            val d = if (enAuto) g.copy(lineas = g.lineas.filter { it.nombre != PARA_MOVERSE } + g.auto, paseos = g.paseos - micro + auto) else g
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
            val van = cosas.map { c ->
                val l = c.lineas.filter { sePuedeSacar(c, it) && (clave(TODOS, c, it) in sacados || clave(d.fecha, c, it) in sacados) }
                if (l.isEmpty()) c else (c.lineas - l.toSet()).let { siguen -> c.copy(lineas = siguen, sacadas = l,
                    monto = if (siguen.none { it.monto > 0 }) 0.0 else (c.monto - l.sumOf { it.monto }).coerceAtLeast(0.0)) }
            }
            Dia(d.fecha, d.titulo, cuando, van, real, 0.0, 0.0, if (g.auto.isEmpty()) null else Moverse(enAuto, micro, auto))
        }
        /* si eligen repartirlo: lo que sacaron de todos los días queda para darse un gusto cada día. Lo que sacaron de un solo día se reparte parejo entre
           los días de comida que siguen (si ese día igual gastaron algo, solo el resto); si ya no quedan días, vuelve con ellos a casa */
        val extra = armados.map { d -> d.cosas.flatMap { c -> c.sacadas.filter { clave(TODOS, c, it) in sacados }.map { Linea("✨", it.nombre, it.monto, "no lo gastan ningún día") } }.toMutableList() }
        val fijo = extra.map { l -> l.sumOf { it.monto } }
        armados.forEachIndexed { i, d ->
            val deHoy = d.cosas.sumOf { c -> c.sacadas.filter { clave(TODOS, c, it) !in sacados }.sumOf { it.monto } }
            val ahorro = deHoy - (d.real - d.plan - fijo[i]).coerceAtLeast(0.0)
            val siguen = armados.indices.filter { it > i && armados[it].cosas.any { c -> c.tipo == "com" && c.monto > 0 } }
            val parte = if (ahorro <= 0 || siguen.isEmpty()) 0.0 else Math.floor(ahorro / siguen.size / 100 + 1e-9) * 100
            if (parte > 0) siguen.forEach { extra[it] += Linea("✨", "Lo que no gastaron", parte, "el ${Fechas.nombreDia(Fechas.dia(d.fecha)).lowercase()}") }
        }
        fun cerrar(conExtra: Boolean): List<Dia> {
            var queda = arranca
            return armados.mapIndexed { i, d ->
                val cosas = d.cosas + listOfNotNull(extra[i].takeIf { conExtra && it.isNotEmpty() }?.let { Cosa("ext", "✨", "Extra para un gusto", it.sumOf { l -> l.monto }, it) })
                val plan = cosas.sumOf { it.monto }
                val cuesta = when (d.cuando) { Cuando.PASO -> d.real; Cuando.HOY -> maxOf(plan, d.real); Cuando.FALTA -> plan }
                queda -= cuesta
                d.copy(cosas = cosas, cuesta = cuesta, queda = queda)
            }
        }
        /* 🛟 si no lo reparten, queda en lo que sobra: es la plata para imprevistos. Y si no alcanza, primero tapa lo que falta */
        val repartidos = if (REPARTIR in sacados) cerrar(true).takeIf { it.last().queda >= 0 } else null
        val dias = repartidos ?: cerrar(false)
        val ahorro = if (repartidos != null) 0.0 else dias.filter { it.cuando != Cuando.PASO }.sumOf { d -> d.cosas.sumOf { c -> c.sacadas.sumOf { it.monto } } }
        return Plan(arranca, pg.porDolar, pg.moneda, pg.dolares, pg.local, dias, ahorro)
    }

    /** Los precios del dólar para jugar en "¿y si baja?": el de ahora, 5% y 10% menos, de a 10. */
    fun cambiosParaProbar(r: Double): List<Double> = listOf(r, Math.round(r * 0.095) * 10.0, Math.round(r * 0.09) * 10.0)

    /** Lo que necesita la página de Mariela para hacer la misma cuenta sola, aunque esta app esté cerrada. */
    fun aJson(b: Base): JsonObject {
        fun l(x: List<Linea>) = JsonArray(x.map { JsonObject(mapOf("i" to JsonPrimitive(it.icono), "n" to JsonPrimitive(it.nombre), "m" to JsonPrimitive(it.monto), "s" to JsonPrimitive(it.sub)) + (if (it.grupo.isEmpty()) emptyMap() else mapOf("g" to JsonPrimitive(it.grupo))) + (if (it.hora.isEmpty()) emptyMap() else mapOf("h" to JsonPrimitive(it.hora)))) })
        return JsonObject(mapOf("com" to JsonPrimitive(b.comida), "comL" to l(b.lineasComida), "x" to JsonPrimitive(true), "margen" to JsonPrimitive(ParaGastar.MARGEN_IDA),
            "dias" to JsonArray(b.guion.map { JsonObject(mapOf("f" to JsonPrimitive(it.fecha), "t" to JsonPrimitive(it.titulo), "come" to JsonPrimitive(it.come),
                "p" to JsonPrimitive(it.paseos), "l" to l(it.lineas)) + (if (it.auto.isEmpty()) emptyMap() else mapOf("a" to l(it.auto)))) })))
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
