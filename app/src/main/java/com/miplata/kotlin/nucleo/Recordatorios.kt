package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/* 🔔 "Que no se me pase": qué hay que recordar y cuándo. Acá no hay Android: solo fechas, así se puede probar.
   Cada recordatorio trae sus momentos y se repite hasta que la cosa está hecha (pagada, separada, devuelta o marcada).
   El texto corto no lleva montos: es el que se ve con el teléfono bloqueado si no se pidió otra cosa. */
object Recordatorios {
    const val CLAVE = "recuerda"
    /** Día del mes en que vence un gasto ("venceDia" en el gasto; 0 = sin fecha). */
    const val VENCE = "venceDia"
    private const val HORIZONTE = 45L

    /** Algo propio para no olvidarse. [rep]: 0 una vez, 1 cada semana, 2 cada mes. */
    data class Propio(val id: Long, val n: String, val dia: String, val hora: String = "10:00", val rep: Int = 0)
    data class Config(val on: Boolean = true, val hora: String = "10:00", val montos: Boolean = false, val propios: List<Propio> = emptyList())

    /** [hecho]: qué hace "Ya lo hice" sin abrir la app ("" = ese botón no va). */
    data class Aviso(val clave: String, val titulo: String, val corto: String, val conMontos: String, val momentos: List<LocalDateTime>, val hecho: String = "")

    fun config(o: JsonObject?): Config {
        val c = o?.get(CLAVE) as? JsonObject ?: return Config()
        return Config(c["on"]?.verdadero() ?: true, horaDe(c["h"].texto()), c["m"].verdadero(), (c["l"] as? JsonArray).orEmpty().mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            Propio(x["id"].num().toLong(), x["n"].texto() ?: "", x["d"].texto() ?: return@mapNotNull null, horaDe(x["h"].texto()), x["r"].num().toInt()) })
    }
    fun poner(o: JsonObject, c: Config): JsonObject = JsonObject(o + (CLAVE to JsonObject(mapOf("on" to JsonPrimitive(c.on), "h" to JsonPrimitive(c.hora), "m" to JsonPrimitive(c.montos),
        "l" to JsonArray(c.propios.map { JsonObject(mapOf("id" to JsonPrimitive(it.id), "n" to JsonPrimitive(it.n), "d" to JsonPrimitive(it.dia), "h" to JsonPrimitive(it.hora), "r" to JsonPrimitive(it.rep))) })))))
    private fun horaDe(t: String?) = t?.takeIf { runCatching { LocalTime.parse(it) }.isSuccess } ?: "10:00"

    private fun pesos(n: Double) = "$" + "%,.0f".format(java.util.Locale.US, n).replace(',', '.')

    /** Todo lo que hoy está sin hacer, con sus momentos entre ayer y los próximos días. */
    fun lista(o: JsonObject, ahora: LocalDateTime): List<Aviso> {
        val cfg = config(o); if (!cfg.on || o["demo"].verdadero()) return emptyList()
        val S = Estado.desdeJson(o); val hoy = ahora.toLocalDate(); val hora = LocalTime.parse(cfg.hora)
        val desde = hoy.minusDays(1); val hasta = hoy.plusDays(HORIZONTE)
        fun a(d: LocalDate) = d.atTime(hora)
        /** Desde [d], cada [cada] días, sin fin. */
        fun cada(d: LocalDate, cada: Long): List<LocalDateTime> {
            var x = d; if (x < desde) x = x.plusDays((java.time.temporal.ChronoUnit.DAYS.between(x, desde) + cada - 1) / cada * cada)
            return generateSequence(x) { it.plusDays(cada) }.takeWhile { it <= hasta }.map(::a).toList()
        }
        val r = mutableListOf<Aviso>()
        val inicio = LocalDate.parse(S.start); val fin = LocalDate.parse(S.end)

        /* 1. Cobraste y todavía no empezaste el período nuevo: al día siguiente insiste (el del mismo día sale a la hora del depósito) */
        r += Aviso("cobro", "¿Ya cobraste?", "Abrí la app y empezá el mes: primero se separa tu ahorro.", "Abrí la app y empezá el mes: primero se separa tu ahorro.", cada(fin.plusDays(1), 1))

        /* 2. El ahorro primero: separarlo en la app y pasarlo de verdad a la Reserva */
        val d = Dique.desde(o)
        if (d.on && d.entra > 0 && hoy < fin) {
            val para = d.nombre.ifBlank { "lo tuyo" }.replaceFirstChar { it.lowercase() }
            val separado = Dique.separado(S); val falta = Dique.paraPasar(S, Nucleo.calcular(S, hoy.toString()), hoy.toString())
            val dias = cada(inicio, 1).filter { it.toLocalDate() <= inicio.plusDays(6) }.map { if (it.toLocalDate() == inicio) inicio.atTime(maxOf(hora, LocalTime.parse(Cobro.config(o).hora.let(::horaDe)).plusHours(1))) else it }
            if (separado > 0 && falta >= separado * 0.9) r += Aviso("ahorro", "Primero, el ahorro para $para", "Pasá el ahorro del mes a tu Reserva antes de gastar.",
                "Pasá ${pesos(falta)} a tu Reserva antes de gastar.", dias, "pase:${redondear2(falta)}")
        }

        /* 3. Lo que falta pagar: lo que tiene día de vencimiento avisa dos días antes, ese día y todos los días hasta pagarlo;
              lo demás va junto, desde tres días después de cobrar y cada tres */
        val faltan = S.items.withIndex().filter { (_, i) -> !i.p && i.a > 0 && !Dique.esDelDique(i) && LeDebo.idsDelItem(i.extra).isEmpty() }
        val (conDia, sinDia) = faltan.partition { venceEl(it.value, inicio) != null }
        conDia.forEach { (k, i) ->
            val v = venceEl(i, inicio)!!; val nombre = Compras.nombre(i)
            val texto = when { v < hoy -> "Venció el ${v.dayOfMonth}/${v.monthValue}"; v == hoy -> "Vence hoy"; else -> "Vence el ${v.dayOfMonth}/${v.monthValue}" }
            r += Aviso("item:$k:${i.n}", "Pagar: $nombre", "$texto.", "$texto: ${pesos(i.a)}.", (listOf(a(v.minusDays(2))) + cada(v, 1)).filter { it.toLocalDate() in desde..hasta }, "item:$k")
        }
        /* las compras con fecha: la cuota que sigue avisa aunque todavía no hayas empezado el mes (o aunque ya lo hayas cambiado) */
        S.items.withIndex().forEach { (k, i) ->
            val q = i.q ?: return@forEach
            listOf(q.actual - 1, q.actual + 1).filter { it in 1..q.total }.forEach { n ->
                val v = Compras.vence(i, n) ?: return@forEach
                if (v < hoy || (n > q.actual && !i.p)) return@forEach
                val m = Compras.monto(i.extra, n); val t = "Cuota $n de ${q.total}. " + if (v == hoy) "Vence hoy" else "Vence el ${v.dayOfMonth}/${v.monthValue}"
                r += Aviso("cuota:$k:$n", "Pagar: ${Compras.nombre(i)}", "$t.", "$t: ${pesos(m)}.", listOf(a(v.minusDays(2)), a(v)).filter { it.toLocalDate() in desde..hasta })
            }
        }
        if (sinDia.isNotEmpty()) {
            val n = sinDia.map { it.value.n.ifBlank { "un gasto" } }; val cuales = n.take(4).joinToString(", ") + if (n.size > 4) " y ${n.size - 4} más" else ""
            r += Aviso("cuentas", if (n.size == 1) "Te falta pagar una cuenta" else "Te faltan pagar ${n.size} cuentas", "$cuales.", "$cuales: ${pesos(sinDia.sumOf { it.value.a })}.", cada(inicio.plusDays(3), 3))
        }

        /* 4. Lo de Mariela: tres días antes, ese día y todos los días hasta devolverlo */
        LeDebo.pendientes(o).filter { it.monto > 0 }.groupBy { it.vence }.forEach { (vence, l) ->
            val v = runCatching { LocalDate.parse(vence) }.getOrNull() ?: return@forEach
            val t = "Lo que pagó con su tarjeta en el viaje. " + if (v < hoy) "Era para el ${v.dayOfMonth}/${v.monthValue}." else if (v == hoy) "Es para hoy." else "Es para el ${v.dayOfMonth}/${v.monthValue}."
            r += Aviso("mariela:$vence", "Devolverle a Mariela", t, "$t Son ${pesos(l.sumOf { it.monto })}.", (listOf(a(v.minusDays(LeDebo.DIAS_ANTES.toLong()))) + cada(v, 1)).filter { it.toLocalDate() in desde..hasta })
        }

        /* 5. Montos "a confirmar": tres días después de cobrar y cada tres */
        Preparar.dudas(S).let { l -> if (l.isNotEmpty() && inicio <= hoy) r += Aviso("dudas", "Confirmá cuánto es", l.joinToString(", ") { it.n } + ".",
            l.joinToString(", ") { "${it.n} (${pesos(it.a)})" } + ".", cada(inicio.plusDays(3), 3)) }

        /* 6. Los propios: a su hora, tres horas después y todas las mañanas hasta marcarlo */
        cfg.propios.forEach { p ->
            val dia = runCatching { LocalDate.parse(p.dia) }.getOrNull() ?: return@forEach; val m = dia.atTime(LocalTime.parse(p.hora))
            r += Aviso("propio:${p.id}", p.n, "No te olvides.", "No te olvides.", (listOf(m, m.plusHours(3)) + cada(dia.plusDays(1), 1)).filter { it.toLocalDate() in desde..maxOf(hasta, dia) }, "propio:${p.id}")
        }
        return r
    }

    /** La fecha en que vence [i] en el período que empezó el [inicio] (un día menor al del cobro cae en el mes siguiente). */
    fun venceEl(i: Item, inicio: LocalDate): LocalDate? {
        i.q?.let { q -> Compras.vence(i, q.actual)?.let { return it } }
        val n = i.extra[VENCE].num().toInt(); if (n !in 1..31) return null
        fun en(m: LocalDate) = m.withDayOfMonth(minOf(n, m.lengthOfMonth()))
        val este = en(inicio.withDayOfMonth(1))
        return if (este < inicio) en(inicio.withDayOfMonth(1).plusMonths(1)) else este
    }

    /** Lo que tocaba avisar después de [desde] y hasta [hasta] ([pospuestos]: clave → cuándo volver a avisar; mientras tanto, callado). */
    fun tocan(l: List<Aviso>, desde: LocalDateTime, hasta: LocalDateTime, pospuestos: Map<String, LocalDateTime> = emptyMap()): List<Aviso> = l.filter { a ->
        val p = pospuestos[a.clave]
        if (p != null && p > hasta) false else (p != null && p > desde) || a.momentos.any { it > desde && it <= hasta } }

    /** El próximo momento en que hay algo para avisar. */
    fun proximo(l: List<Aviso>, ahora: LocalDateTime, pospuestos: Map<String, LocalDateTime> = emptyMap()): LocalDateTime? = l.flatMap { a ->
        val p = pospuestos[a.clave]?.takeIf { it > ahora }
        a.momentos.filter { it > (p ?: ahora) } + listOfNotNull(p) }.minOrNull()

    /** Marca hecho uno propio: el de una sola vez se va; el que se repite pasa a la próxima fecha. */
    fun hecho(o: JsonObject, id: Long, hoy: String): JsonObject {
        val c = config(o)
        return poner(o, c.copy(propios = c.propios.mapNotNull { p ->
            if (p.id != id) p else if (p.rep == 0) null else {
                var d = LocalDate.parse(p.dia); val original = d; var k = 1L
                do { d = if (p.rep == 1) original.plusWeeks(k) else original.plusMonths(k); k++ } while (d <= LocalDate.parse(hoy))
                p.copy(dia = d.toString()) } }))
    }
}
