package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate

/* 💰 Cobro automático: "cobro el 4º día hábil de cada mes, depositado a las 15:30".
   La app calcula sola qué día cobrás cada mes (con los feriados) y a esa hora te pregunta el sueldo nuevo
   para empezar el período. Con "Todavía no depositaron" te vuelve a preguntar más tarde.
   Lo mismo para el aguinaldo: desde la fecha legal (18/12 y 30/6), una vez por día hábil, hasta que lo cargues. */
object Cobro {
    data class Config(val on: Boolean, val dia: Int, val hora: String)

    private fun JsonElement?.bool() = (this as? JsonPrimitive)?.booleanOrNull == true
    private fun JsonElement?.str() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonElement?.long() = (this as? JsonPrimitive)?.longOrNull ?: (this as? JsonPrimitive)?.doubleOrNull?.toLong()

    fun config(o: JsonObject): Config = Config(
        on = o["cobroOn"].bool(),
        dia = ((o["cobroDia"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 4).coerceIn(1, 20),
        hora = o["cobroHora"].str()?.takeIf { Regex("""\d{1,2}:\d{2}""").matches(it) } ?: "15:30",
    )

    /** El n-ésimo día hábil (bancario) de ese mes. */
    fun diaHabil(anio: Int, mes: Int, n: Int): String {
        var d = LocalDate.of(anio, mes, 1).toEpochDay(); var cuenta = 0
        while (true) { if (Fechas.esHabil(d)) { cuenta++; if (cuenta == n) return Fechas.iso(d) }; d++ }
    }
    /** El día de cobro del mes de `iso`. */
    fun cobroDelMes(iso: String, n: Int): String { val f = LocalDate.parse(iso.take(10)); return diaHabil(f.year, f.monthValue, n) }
    /** El primer día de cobro estrictamente después de `iso`. */
    fun siguienteCobro(iso: String, n: Int): String {
        val esteMes = cobroDelMes(iso, n)
        if (esteMes > iso.take(10)) return esteMes
        val f = LocalDate.parse(iso.take(10)).withDayOfMonth(1).plusMonths(1)
        return diaHabil(f.year, f.monthValue, n)
    }
    /** El último día de cobro que ya llegó (hoy incluido). */
    fun ultimoCobro(iso: String, n: Int): String {
        val esteMes = cobroDelMes(iso, n)
        if (esteMes <= iso.take(10)) return esteMes
        val f = LocalDate.parse(iso.take(10)).withDayOfMonth(1).minusMonths(1)
        return diaHabil(f.year, f.monthValue, n)
    }

    private val DIAS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
    /** "viernes 4/12" */
    fun conNombre(iso: String) = DIAS[LocalDate.parse(iso.take(10)).dayOfWeek.value - 1] + " " +
        iso.substring(8, 10).trimStart('0') + "/" + iso.substring(5, 7).trimStart('0')

    private fun minutos(hora: String) = hora.split(":").let { (it[0].toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }

    /** ¿Hay que preguntar el sueldo nuevo? Devuelve el día de cobro (inicio del período nuevo) o null.
        Pregunta si ya llegó el día y la hora de cobro, el período actual empezó antes de ese día
        y no tocaste "Todavía no depositaron" hace poco (`ahoraMs` < "cobroNo"). */
    fun sueldoPendiente(o: JsonObject, hoy: String, hora: String, ahoraMs: Long): String? {
        val cfg = config(o); if (!cfg.on) return null
        val start = o["start"].str() ?: return null
        val cobro = ultimoCobro(hoy, cfg.dia)
        if (cobro <= start.take(10)) return null                      // ese cobro ya tiene su período
        if (cobro == hoy.take(10) && minutos(hora) < minutos(cfg.hora)) return null   // todavía no es la hora
        if (ahoraMs < (o["cobroNo"].long() ?: 0L)) return null
        return cobro
    }
    /** Fin del período que empieza ese día de cobro: el próximo cobro. */
    fun finDelPeriodo(inicio: String, n: Int) = siguienteCobro(inicio, n)
    /** "Todavía no depositaron": volver a preguntar en una hora. */
    const val ESPERA_MS = 60 * 60 * 1000L

    /* ---------- Aguinaldo ---------- */
    /** La temporada en la que estamos para preguntar ("2026-12" para 18/12 al 31/1, "2027-06" para 30/6 al 31/7), o null. */
    fun temporadaAgui(hoy: String): String? {
        val f = LocalDate.parse(hoy.take(10))
        return when {
            f.monthValue == 12 && f.dayOfMonth >= 18 -> "${f.year}-12"
            f.monthValue == 1 -> "${f.year - 1}-12"
            f.monthValue == 6 && f.dayOfMonth >= 30 -> "${f.year}-06"
            f.monthValue == 7 -> "${f.year}-06"
            else -> null
        }
    }
    /** ¿Preguntar "¿Te depositaron el aguinaldo?"? Un día hábil, desde la hora de cobro, una vez por día,
        hasta que lo cargues en esta temporada ("aguiTemp"). Devuelve la temporada o null. */
    fun aguinaldoPendiente(o: JsonObject, hoy: String, hora: String): String? {
        val cfg = config(o); if (!cfg.on) return null
        val t = temporadaAgui(hoy) ?: return null
        if (o["aguiTemp"].str() == t) return null
        if (!Fechas.esHabil(Fechas.dia(hoy))) return null
        if (minutos(hora) < minutos(cfg.hora)) return null
        if (o["aguiNo"].str() == hoy.take(10)) return null
        return t
    }
    /** Próximo día (desde mañana o desde hoy si todavía no es la hora) en que se preguntaría el aguinaldo, para la notificación. */
    fun proximoAvisoAgui(o: JsonObject, hoy: String, hora: String): String? {
        val cfg = config(o); if (!cfg.on) return null
        var d = Fechas.dia(hoy)
        val empezar = if (minutos(hora) < minutos(cfg.hora) && o["aguiNo"].str() != hoy.take(10)) 0 else 1
        d += empezar
        repeat(400) {
            val iso = Fechas.iso(d)
            val t = temporadaAgui(iso)
            if (t != null && o["aguiTemp"].str() != t && Fechas.esHabil(d)) return iso
            d++
        }
        return null
    }
}
