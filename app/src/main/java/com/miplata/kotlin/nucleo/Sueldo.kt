package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate

/* 🧾 Mi sueldo: el diagrama del mes (domingos al 100 %, feriados, vacaciones), la cuenta de cuánto vas a cobrar,
   los recibos de sueldo guardados mes a mes, la estimación del aguinaldo y "Se lo debo al mes"
   (gastos que sacaste de la plata del mes y devolvés cuando cobrás el aguinaldo).
   Todo queda en el teléfono. No toca tu día: es para saber, no mueve tu plata. */

/** Cómo marcaste un día. tipo: "dom" (domingo al 100 %), "fer" (feriado trabajado), "vac" (vacaciones), "fra" (franco/no trabajo),
    "enf" (enfermo con certificado: se paga como trabajado; el refrigerio puede bajar). */
data class DiaMarcado(val tipo: String, val horas: Double = 0.0)

/** Un recibo de sueldo. mes = el mes TRABAJADO ("2026-11"), aunque se cobre en diciembre. */
data class ReciboSueldo(val mes: String, val remunerativo: Double, val neto: Double, val foto: String? = null)

/** Plata que sacaste del mes y vas a devolver con el aguinaldo. */
data class DeudaMes(val id: Long, val n: String, val amt: Double, val date: String, val devuelto: Boolean = false)

/** Una escala salarial del convenio (para tu categoría). Rige desde [desde] hasta que empiece la siguiente.
    filas = básico por antigüedad: Inicial, 2 a 4, 5 a 9, 10 a 14, 15 a 19, más de 20.
    refrigerio = suma fija no remunerativa. fijo/fijoMes = alguna suma fija extra que se paga un solo mes. */
data class Escala(val id: Long, val desde: String, val filas: List<Double>, val refrigerio: Double = 0.0,
                  val fijo: Double = 0.0, val fijoMes: String? = null, val foto: String? = null)

/** Tus datos del convenio (los cambiás vos cuando sale una escala nueva). */
data class ConfigSueldo(
    val basico: Double = 1_735_871.0,        // básico de tu categoría
    val divisor: Double = 192.0,             // horas para sacar el valor de la hora (básico ÷ divisor)
    val adicPct: Double = 700.0 / 120,       // % del básico del Adic. art. 45 (en tus recibos: básico × 7/120 = 5,83 %)
    val noRemunerativo: Double = 236_430.0,  // lo que no tiene descuentos (refrigerio…)
    val descuentos: Double = 18.88,          // % de descuentos (jubilación, obra social, sindicato…)
    val horasDomingo: Double = 4.0,          // horas que hacés cada domingo o feriado
    val plusVacacional: Boolean = true,      // días de vacaciones pagados ÷ 25 en vez de ÷ 30 (ley 20.744, art. 155)
    val ingreso: String = "2007-05",         // mes en que entraste (para la fila de antigüedad)
    /** Refrigerio en vacaciones: "nose" (muestra los dos casos), "completo" o "prop" (se descuenta por los días de vacaciones). */
    val refriVac: String = "nose",
    /** Días de refrigerio que te pagan de 24 (en tus recibos de julio y octubre vino por 23,5). */
    val refriDias: Double = 23.5,
) {
    val valorHora: Double get() = if (divisor > 0) basico / divisor else 0.0
    val remFijo: Double get() = basico * (1 + adicPct / 100)
}

/** La cuenta de un mes. */
data class Estimacion(
    val mes: String,
    val basico: Double, val escalaDesde: String?, val fila: String,
    val domingos: Int, val feriados: Int, val horasExtra: Double, val extras: Double,
    val diasVacaciones: Int, val plusVacaciones: Double,
    val remunerativo: Double, val descuentos: Double, val noRemunerativo: Double, val neto: Double,
    /** Horas extra que se cayeron porque marcaste vacaciones encima. */
    val horasPerdidas: Double,
    /** Lo que te quedaría si el refrigerio se descuenta por los días de vacaciones (el peor caso). */
    val netoRefriProporcional: Double = neto,
    /** El neto que conviene mostrar según lo que elegiste (con "no sé", el peor caso). */
    val netoParaPlanear: Double = neto,
    val adicional: Double = 0.0,
    val dia31: Double = 0.0,
    /** Días de enfermo (el sábado cuenta medio) y cuánto podría bajar el refrigerio por eso. */
    val diasEnfermo: Double = 0.0,
    val refriEnfermo: Double = 0.0,
)

data class EstimacionAguinaldo(val semestre: String, val mejorMes: String?, val mejorRemunerativo: Double, val bruto: Double, val neto: Double, val conRecibo: Boolean)

data class MiSueldo(
    val cfg: ConfigSueldo = ConfigSueldo(),
    val dias: Map<String, DiaMarcado> = emptyMap(),
    val recibos: List<ReciboSueldo> = emptyList(),
    val deudas: List<DeudaMes> = emptyList(),
    /** Días donde había un domingo o feriado y después le pusiste vacaciones (para avisarte cuánto perdiste). */
    val pisados: Map<String, Double> = emptyMap(),
    /** Foto del diagrama de cada mes ("2026-11" → nombre del archivo JPG guardado en el teléfono). */
    val diagramas: Map<String, String> = emptyMap(),
    val escalas: List<Escala> = ESCALAS_FABRICA,
) {
    val pendiente: Double get() = deudas.filter { !it.devuelto }.sumOf { it.amt }

    /* ---------- Marcar días ---------- */

    /** Marca un día. null = lo deja como día normal. Si pisa un domingo/feriado con vacaciones, recuerda las horas perdidas. */
    fun marcar(iso: String, d: DiaMarcado?): MiSueldo {
        val m = dias.toMutableMap(); val p = pisados.toMutableMap()
        val antes = m[iso]
        if (d == null) { m.remove(iso); p.remove(iso) }
        else {
            if (d.tipo == "vac" && antes != null && antes.tipo in EXTRA) p[iso] = antes.horas
            if (d.tipo != "vac") p.remove(iso)
            m[iso] = d
        }
        return copy(dias = m, pisados = p)
    }

    /** Vacaciones de un día a otro (incluidos los dos), aunque pase de un mes a otro. */
    fun vacaciones(desde: String, hasta: String): MiSueldo {
        var r = this
        val a = Fechas.dia(minOf(desde, hasta)); val b = Fechas.dia(maxOf(desde, hasta))
        for (n in a..b) r = r.marcar(Fechas.iso(n), DiaMarcado("vac"))
        return r
    }

    /** Pinta los domingos uno sí, uno no desde el que marcaste, hasta fin de ese mes (no pisa vacaciones ni lo ya marcado). */
    fun domingoPorMedio(desde: String, horas: Double): MiSueldo {
        var r = this
        val ini = LocalDate.parse(desde)
        var d = ini
        while (d.monthValue == ini.monthValue) {
            val iso = d.toString()
            if (d.dayOfWeek.value == 7 && (iso == desde || r.dias[iso] == null)) r = r.marcar(iso, DiaMarcado("dom", horas))
            d = d.plusDays(14)
        }
        return r
    }

    /** Borra todo lo marcado en un mes. */
    fun limpiarMes(mes: String) = copy(dias = dias.filterKeys { !it.startsWith(mes) }, pisados = pisados.filterKeys { !it.startsWith(mes) })

    /* ---------- Cuentas ---------- */

    /* ---------- Escalas y antigüedad ---------- */

    /** Años cumplidos de antigüedad en ese mes. */
    fun anios(mes: String): Int {
        val a = LocalDate.parse("$mes-01"); val i = LocalDate.parse(cfg.ingreso.take(7) + "-01")
        return (java.time.temporal.ChronoUnit.MONTHS.between(i, a) / 12).toInt().coerceAtLeast(0)
    }
    fun fila(mes: String): Int = anios(mes).let { when { it < 2 -> 0; it < 5 -> 1; it < 10 -> 2; it < 15 -> 3; it < 20 -> 4; else -> 5 } }
    fun escalaDe(mes: String): Escala? = escalas.filter { it.desde <= mes }.maxByOrNull { it.desde }
    fun basicoDe(mes: String): Double = escalaDe(mes)?.filas?.getOrNull(fila(mes))?.takeIf { it > 0 } ?: cfg.basico
    /** Refrigerio del mes: el de la escala (o el de Mis datos) por los días que te pagan de 24. */
    fun refrigerioDe(mes: String): Double = (escalaDe(mes)?.refrigerio?.takeIf { it > 0 } ?: cfg.noRemunerativo) * cfg.refriDias.coerceIn(0.0, 24.0) / 24
    fun noRemDe(mes: String): Double {
        val e = escalaDe(mes)
        return refrigerioDe(mes) + escalas.filter { it.fijoMes == mes }.sumOf { it.fijo }
    }

    /* ---------- Cuentas ---------- */

    fun estimar(mes: String): Estimacion {
        val delMes = dias.filterKeys { it.startsWith(mes) }
        val dom = delMes.values.filter { it.tipo == "dom" }
        val fer = delMes.values.filter { it.tipo == "fer" }
        val basico = basicoDe(mes)
        val valorHora = if (cfg.divisor > 0) basico / cfg.divisor else 0.0
        val adicional = basico * cfg.adicPct / 100
        val remFijo = basico + adicional
        /* Meses de 31 días: "Día 31 al 50 %" = el día al 150 % (básico ÷ 24 × 1,5 = básico ÷ 16) por las horas de ese día:
           8 h de lunes a viernes (julio: 1 unidad), 4 h el sábado (octubre: 0,5). Domingo, vacaciones o franco: nada. */
        val diasDelMes = LocalDate.parse("$mes-01").lengthOfMonth()
        val dia31 = if (diasDelMes == 31 && delMes["$mes-31"]?.tipo !in setOf("vac", "fra", "dom")) {
            val horas31 = when (LocalDate.parse("$mes-31").dayOfWeek.value) { 6 -> 4.0; 7 -> 0.0; else -> 8.0 }
            basico / 16 * horas31 / 8
        } else 0.0
        val horas = (dom + fer).sumOf { it.horas }
        val extras = horas * valorHora * 2          // al 100 % (domingo) y doble (feriado): la hora vale el doble
        val vac = delMes.values.count { it.tipo == "vac" }
        val plus = if (cfg.plusVacacional) remFijo * vac * (1.0 / 25 - 1.0 / 30) else 0.0
        val rem = remFijo + dia31 + extras + plus
        val desc = rem * cfg.descuentos / 100
        val noRem = noRemDe(mes)
        val refri = refrigerioDe(mes)
        val descuentoRefri = if (vac > 0) refri * vac.coerceAtMost(diasDelMes) / diasDelMes else 0.0
        val neto = rem - desc + noRem
        /* Enfermo con certificado: el sueldo no cambia (ley 20.744, art. 208); el refrigerio (reintegro de gastos
           "por los 24 días trabajados") puede venir con esos días descontados: sábado medio día, domingo nada. */
        val diasEnf = delMes.filterValues { it.tipo == "enf" }.keys.sumOf {
            when (LocalDate.parse(it).dayOfWeek.value) { 6 -> 0.5; 7 -> 0.0; else -> 1.0 } }
        val refriEnf = (escalaDe(mes)?.refrigerio?.takeIf { it > 0 } ?: cfg.noRemunerativo) / 24 * diasEnf
        val peor = neto - descuentoRefri - refriEnf
        return Estimacion(mes, basico, escalaDe(mes)?.desde, FILAS[fila(mes)], dom.size, fer.size, horas, extras, vac, plus, rem, desc, noRem,
            neto, pisados.filterKeys { it.startsWith(mes) }.values.sum(), peor, if (cfg.refriVac == "completo") neto - refriEnf else peor, adicional, dia31, diasEnf, refriEnf)
    }

    /** Valor de la hora extra al 100 % en ese mes. */
    fun hora100(mes: String) = if (cfg.divisor > 0) basicoDe(mes) / cfg.divisor * 2 else 0.0

    fun recibo(mes: String): ReciboSueldo? = recibos.firstOrNull { it.mes == mes }

    /** Si cargaste solo la cifra que cobraste (sin el remunerativo), lo saca al revés: (neto − no remunerativo) ÷ (1 − descuentos). */
    fun remunerativoDe(r: ReciboSueldo): Double = if (r.remunerativo > 0) r.remunerativo
        else ((r.neto - noRemDe(r.mes)) / (1 - cfg.descuentos / 100)).coerceAtLeast(0.0)

    /** Aguinaldo: la mitad del mejor sueldo remunerativo del semestre (enero-junio o julio-diciembre).
        Usa el recibo si lo cargaste; si no, la cuenta del diagrama. */
    fun aguinaldo(hoy: String): EstimacionAguinaldo {
        val anio = hoy.take(4).toInt(); val mesHoy = hoy.substring(5, 7).toInt()
        val primero = mesHoy <= 6
        val meses = (if (primero) 1..6 else 7..12).map { "%04d-%02d".format(anio, it) }
        val valores = meses.map { m ->
            val r = recibo(m)
            Triple(m, r?.let { remunerativoDe(it) } ?: estimar(m).remunerativo, r != null)
        }
        val mejor = valores.maxByOrNull { it.second }
        val bruto = (mejor?.second ?: 0.0) / 2
        return EstimacionAguinaldo(if (primero) "junio $anio" else "diciembre $anio", mejor?.first, mejor?.second ?: 0.0,
            bruto, bruto * (1 - cfg.descuentos / 100), mejor?.third == true)
    }

    /* ---------- Guardar ---------- */

    fun aJson(): JsonObject = JsonObject(mapOf(
        "cfg" to JsonObject(mapOf("basico" to num(cfg.basico), "divisor" to num(cfg.divisor), "adicPct" to JsonPrimitive(cfg.adicPct),
            "noRem" to num(cfg.noRemunerativo), "desc" to JsonPrimitive(cfg.descuentos), "horas" to num(cfg.horasDomingo),
            "plus" to JsonPrimitive(cfg.plusVacacional), "ingreso" to JsonPrimitive(cfg.ingreso), "refriVac" to JsonPrimitive(cfg.refriVac), "refriDias" to JsonPrimitive(cfg.refriDias))),
        "escalas" to JsonArray(escalas.sortedBy { it.desde }.map { e -> JsonObject(buildMap {
            put("id", JsonPrimitive(e.id)); put("desde", JsonPrimitive(e.desde))
            put("filas", JsonArray(e.filas.map { num(it) })); put("refri", num(e.refrigerio)); put("fijo", num(e.fijo))
            e.fijoMes?.let { put("fijoMes", JsonPrimitive(it)) }; e.foto?.let { put("foto", JsonPrimitive(it)) }
        }) }),
        "dias" to JsonObject(dias.toSortedMap().mapValues { (_, d) -> JsonObject(mapOf("t" to JsonPrimitive(d.tipo), "h" to num(d.horas))) }),
        "pisados" to JsonObject(pisados.mapValues { num(it.value) }),
        "diagramas" to JsonObject(diagramas.mapValues { JsonPrimitive(it.value) }),
        "recibos" to JsonArray(recibos.sortedBy { it.mes }.map { r -> JsonObject(buildMap {
            put("mes", JsonPrimitive(r.mes)); put("rem", num(r.remunerativo)); put("neto", num(r.neto))
            r.foto?.let { put("foto", JsonPrimitive(it)) }
        }) }),
        "fab" to JsonArray(ESCALAS_FABRICA.map { JsonPrimitive(it.id) }),
        "deudas" to JsonArray(deudas.map { d -> JsonObject(mapOf("id" to JsonPrimitive(d.id), "n" to JsonPrimitive(d.n),
            "amt" to num(d.amt), "date" to JsonPrimitive(d.date), "dev" to JsonPrimitive(d.devuelto))) }),
    ))

    companion object {
        const val CLAVE = "miSueldo"
        val EXTRA = setOf("dom", "fer")
        val FILAS = listOf("Inicial", "2 a 4", "5 a 9", "10 a 14", "15 a 19", "Más de 20")

        /** Escalas de corta y media distancia (Si.Pe.M.O.M.), personal de mantenimiento, 5ª categoría. */
        val ESCALAS_FABRICA = listOf(
            Escala(5, "2026-03", listOf(1_267_664.52, 1_299_356.14, 1_343_724.39, 1_445_137.56, 1_521_197.43, 1_584_580.65),
                refrigerio = 185_040.0),
            Escala(4, "2026-05", listOf(1_303_206.52, 1_335_786.68, 1_381_398.91, 1_485_655.43, 1_563_847.82, 1_629_008.15),
                refrigerio = 213_000.0),
            Escala(1, "2026-08", listOf(1_394_430.97, 1_429_291.74, 1_478_096.83, 1_589_651.31, 1_673_317.16, 1_743_038.71),
                refrigerio = 227_910.0, fijo = 70_000.0, fijoMes = "2026-08"),
            Escala(2, "2026-11", listOf(1_446_559.23, 1_482_723.21, 1_533_352.79, 1_649_077.52, 1_735_871.08, 1_808_199.04),
                refrigerio = 236_430.0),
        )

        fun desde(o: JsonObject?): MiSueldo {
            val s = o?.get(CLAVE) as? JsonObject ?: return MiSueldo()
            val c = s["cfg"] as? JsonObject
            val f = ConfigSueldo()
            fun JsonObject?.n(k: String, def: Double) = this?.get(k)?.takeIf { it !is JsonNull }?.num() ?: def
            val cfg = ConfigSueldo(c.n("basico", f.basico), c.n("divisor", f.divisor), c.n("adicPct", f.adicPct),
                c.n("noRem", f.noRemunerativo), c.n("desc", f.descuentos), c.n("horas", f.horasDomingo),
                (c?.get("plus") as? JsonPrimitive)?.booleanOrNull ?: f.plusVacacional, c?.get("ingreso").texto() ?: f.ingreso, c?.get("refriVac").texto() ?: f.refriVac, c.n("refriDias", f.refriDias))
            return MiSueldo(
                cfg = cfg,
                dias = (s["dias"] as? JsonObject).orEmpty().mapNotNull { (k, v) ->
                    (v as? JsonObject)?.let { k to DiaMarcado(it["t"].texto() ?: "dom", it["h"].num()) } }.toMap(),
                recibos = s.lista("recibos").map { ReciboSueldo(it["mes"].texto() ?: "", it["rem"].num(), it["neto"].num(), it["foto"].texto()) },
                deudas = s.lista("deudas").map { DeudaMes(it["id"].num().toLong(), it["n"].texto() ?: "", it["amt"].num(),
                    it["date"].texto() ?: "", (it["dev"] as? JsonPrimitive)?.booleanOrNull ?: false) },
                pisados = (s["pisados"] as? JsonObject).orEmpty().mapValues { it.value.num() },
                escalas = if (s["escalas"] == null) ESCALAS_FABRICA else s.lista("escalas").map { e ->
                    Escala(e["id"].num().toLong(), e["desde"].texto() ?: "", (e["filas"] as? JsonArray).orEmpty().map { it.num() },
                        e["refri"].num(), e["fijo"].num(), e["fijoMes"].texto(), e["foto"].texto()) }
                    .filter { it.id != 3L }   /* la de julio a medias (10.0.169) la reemplaza la de mayo-junio completa */
                    .let { guardadas ->
                    /* escalas de fábrica nuevas (que todavía no viste): se suman una sola vez */
                    val vistas = (s["fab"] as? JsonArray).orEmpty().map { it.num().toLong() }.toSet().ifEmpty { setOf(1L, 2L) }
                    guardadas + ESCALAS_FABRICA.filter { f -> f.id !in vistas && guardadas.none { it.id == f.id || it.desde == f.desde } }
                },
                diagramas = (s["diagramas"] as? JsonObject).orEmpty().mapNotNull { (k, v) -> v.texto()?.let { k to it } }.toMap(),
            )
        }

        /** Qué día cobrás el sueldo de un mes trabajado: el 4º día hábil del mes siguiente. */
        fun diaDeCobro(mes: String): String {
            var d = LocalDate.parse("$mes-01").plusMonths(1)
            var habiles = 0
            while (true) {
                if (Fechas.esHabil(d.toEpochDay())) { habiles++; if (habiles == 4) return d.toString() }
                d = d.plusDays(1)
            }
        }
    }
}

/* ---------- Leer el recibo de la foto ---------- */

/** Lo que se pudo leer del recibo (lo confirmás vos antes de guardar). */
data class LecturaRecibo(val remunerativo: Double?, val neto: Double?)

object LeerRecibo {
    /** Un número de plata como "1.871.828,41" o "1871828.41" (de más de $10.000, para no agarrar horas ni códigos). */
    fun plata(t: String): Double? {
        val s = t.replace("$", "").replace(" ", "").trim().trimEnd('.', ',', '-')
        if (!Regex("""\d{1,3}([.,]\d{3})+([.,]\d{1,2})?|\d{5,}([.,]\d{1,2})?""").matches(s)) return null
        val decimales = Regex("""[.,](\d{1,2})$""").find(s)
        val entero = (if (decimales != null) s.dropLast(decimales.value.length) else s).replace(".", "").replace(",", "")
        val v = (entero + (decimales?.let { "." + it.groupValues[1] } ?: "")).toDoubleOrNull() ?: return null
        return v.takeIf { it >= 10_000 }
    }

    private fun montos(linea: String): List<Double> = linea.split(' ', '\t').mapNotNull { plata(it) }

    private fun normal(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

    /** Busca el neto y el total remunerativo en los renglones del recibo. Si la cifra no está en el mismo renglón, mira el siguiente. */
    fun leer(lineas: List<String>): LecturaRecibo {
        var neto: Double? = null; var rem: Double? = null
        val ls = lineas.map { normal(it) }
        fun montoCerca(i: Int): Double? = montos(lineas[i]).lastOrNull() ?: lineas.getOrNull(i + 1)?.let { montos(it).lastOrNull() }
        ls.forEachIndexed { i, l ->
            if (neto == null && (l.contains("neto") || l.contains("liquido") || l.contains("a cobrar"))) neto = montoCerca(i)
            if (rem == null && (l.contains("remunerativ") || l.contains("haberes con") || l.contains("total haberes")) &&
                !l.contains("no remun") && !l.contains("no rem")) rem = montoCerca(i)
        }
        return LecturaRecibo(rem, neto)
    }
}
