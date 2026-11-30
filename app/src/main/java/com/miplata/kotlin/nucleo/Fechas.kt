package com.miplata.kotlin.nucleo

import java.time.LocalDate

/* Fechas como texto "AAAA-MM-DD" y como número de día (días desde 1970-01-01). */
object Fechas {
    fun dia(iso: String): Long = LocalDate.parse(iso.take(10)).toEpochDay()
    fun iso(n: Long): String = LocalDate.ofEpochDay(n).toString()
    fun hoy(): String = LocalDate.now().toString()
    fun manana(iso: String) = iso(dia(iso) + 1)
    /** Mismo día del mes siguiente (como Date.UTC de JavaScript: 31/01 -> 03/03). */
    fun mesSiguiente(iso: String): String {
        val (a, m, d) = iso.split("-").map { it.toInt() }
        return LocalDate.of(a, m, 1).plusMonths(1).plusDays((d - 1).toLong()).toString()
    }
    fun diaYMes(iso: String) = iso.substring(8) + "/" + iso.substring(5, 7)
    val NOMBRES_DIA = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
    fun nombreDia(n: Long) = NOMBRES_DIA[LocalDate.ofEpochDay(n).dayOfWeek.value - 1]

    /* Feriados de Argentina y Mendoza. sinBancos = true: ese día Mercado Pago no acredita rendimientos. */
    data class Feriado(val nombre: String, val sinBancos: Boolean)
    val FERIADOS = mapOf(
        "2026-11-06" to Feriado("Día del Bancario", true), "2026-11-09" to Feriado("Visita del Papa", true),
        "2026-11-10" to Feriado("Feriado bancario", true), "2026-11-23" to Feriado("Día de la Soberanía Nacional", true),
        "2026-12-07" to Feriado("Día no laborable (puente)", true), "2026-12-08" to Feriado("Inmaculada Concepción", true),
        "2026-12-25" to Feriado("Navidad", true),
        "2027-01-01" to Feriado("Año Nuevo", true), "2027-02-08" to Feriado("Carnaval", true), "2027-02-09" to Feriado("Carnaval", true),
        "2027-03-24" to Feriado("Día de la Memoria", true), "2027-03-25" to Feriado("Jueves Santo", true),
        "2027-03-26" to Feriado("Viernes Santo", true), "2027-04-02" to Feriado("Malvinas", true),
        "2027-05-01" to Feriado("Día del Trabajador", true), "2027-05-25" to Feriado("Revolución de Mayo", true),
        "2027-06-20" to Feriado("Día de la Bandera", true), "2027-06-21" to Feriado("Paso a la Inmortalidad de Güemes", true),
        "2027-07-09" to Feriado("Día de la Independencia", true), "2027-07-25" to Feriado("Santiago Apóstol (Mendoza)", false),
        "2027-11-06" to Feriado("Día del Bancario", true), "2027-12-08" to Feriado("Inmaculada Concepción", true),
        "2027-12-25" to Feriado("Navidad", true),
    )
    /** Los cargados a mano mandan (puentes y traslados de cada año); si no, se calculan solos los que se repiten. */
    fun feriado(iso: String) = FERIADOS[iso] ?: feriadoCalculado(iso)

    /* Feriados que se repiten todos los años: los de fecha fija y los que dependen de Semana Santa.
       Así la app sigue sabiendo cuándo cobrás en 2028 y después. Los puentes que decide el gobierno se agregan a mano arriba. */
    private val FIJOS = mapOf(
        "01-01" to "Año Nuevo", "03-24" to "Día de la Memoria", "04-02" to "Malvinas", "05-01" to "Día del Trabajador",
        "05-25" to "Revolución de Mayo", "06-20" to "Día de la Bandera", "07-09" to "Día de la Independencia",
        "12-08" to "Inmaculada Concepción", "12-25" to "Navidad",
    )
    /** Domingo de Pascua (algoritmo de Meeus/Butcher, calendario gregoriano). */
    fun pascua(anio: Int): LocalDate {
        val a = anio % 19; val b = anio / 100; val c = anio % 100; val d = b / 4; val e = b % 4
        val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val mes = (h + l - 7 * m + 114) / 31; val dia = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(anio, mes, dia)
    }
    fun feriadoCalculado(iso: String): Feriado? {
        val f = LocalDate.parse(iso.take(10))
        if (iso.length >= 10) FIJOS[iso.substring(5, 10)]?.let { return Feriado(it, true) }
        if (iso.substring(5, 10) == "07-25") return Feriado("Santiago Apóstol (Mendoza)", false)
        val p = pascua(f.year)
        return when (f) {
            p.minusDays(48), p.minusDays(47) -> Feriado("Carnaval", true)
            p.minusDays(3) -> Feriado("Jueves Santo", true)
            p.minusDays(2) -> Feriado("Viernes Santo", true)
            else -> null
        }
    }
    /** Día hábil bancario: lunes a viernes y no feriado nacional/bancario. */
    fun esHabil(n: Long): Boolean {
        val d = LocalDate.ofEpochDay(n).dayOfWeek.value
        val f = feriado(iso(n))
        return d in 1..5 && !(f != null && f.sinBancos)
    }
}
