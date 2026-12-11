package com.miplata.kotlin.nucleo

import java.time.LocalDate

/* 📸 Reajuste con capturas de Mercado Pago: lee (en el teléfono, sin internet) las capturas de
   - Inicio / Pesos  → el saldo ("$ 318.520⁷⁷" + "Los últimos 12 meses rindió…")
   - Inicio / Reservas → cada reserva con su saldo ("Reserva Radiador $ 115.930,78")
   - Actividad → los movimientos: "Nombre  - $ 16.766,36" / "Compra  18:39" / "Dinero disponible", con los días ("4 de diciembre", "Hoy", "Ayer")
   y arma la lista para que vos elijas qué anotar. */

/** Un movimiento de la actividad. monto: negativo = salió plata, positivo = entró. */
data class MovMP(val nombre: String, val tipo: String, val monto: Double, val fecha: String?, val hora: String?, val medio: String = "") {
    val entrada get() = monto > 0
    val esReserva get() = LeerMP.normal(tipo).contains("reservad") || LeerMP.normal(tipo).contains("reserva")
    val clave get() = LeerMP.normal(nombre).take(18) + "|" + Math.round(Math.abs(monto) * 100) + "|" + (hora ?: "")
}

data class LecturaMP(
    val saldo: Double? = null,
    val reservas: List<Pair<String, Double>> = emptyList(),
    val movimientos: List<MovMP> = emptyList(),
    /** Movimientos que se ven pero el monto está tapado o cortado. */
    val sinLeer: Int = 0,
)

object LeerMP {
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val MONTO = Regex("""([+\-−–])?\s*\$\s*(\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d{1,6}(?:,\d{1,2})?)\s*$""")
    private val HORA = Regex("""^(.*?)\s*(\d{1,2}:\d{2})$""")
    private val SALDO = Regex("""^\$\s*(\d{1,3}(?:\.\d{3})+)\s*(\d{2})?$""")
    private val ENTRA = listOf("recibid", "ingres", "reintegro", "devoluc", "cobro", "rendimiento", "rescate", "retiraste de", "dinero retirado")
    private val SALE = listOf("enviad", "compra", "pago", "reservad", "debito", "cargo", "recarga", "extracc")

    fun normal(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").trim()

    /** "$ 16.766,36" → 16766.36 */
    fun plata(t: String): Double? {
        val m = MONTO.find(t.trim()) ?: return null
        return m.groupValues[2].replace(".", "").replace(',', '.').toDoubleOrNull()
    }

    /** "4 de diciembre" / "Hoy" / "Ayer" → fecha ISO (si queda en el futuro, es del año pasado). */
    fun fecha(t: String, hoy: String): String? {
        val n = normal(t)
        if (n == "hoy") return hoy
        if (n == "ayer") return Fechas.iso(Fechas.dia(hoy) - 1)
        val m = Regex("""^(\d{1,2}) de ([a-z]+)(?: de (\d{4}))?$""").find(n) ?: return null
        val mes = MESES.indexOf(m.groupValues[2]) + 1
        if (mes == 0) return null
        val h = LocalDate.parse(hoy)
        var anio = m.groupValues[3].toIntOrNull() ?: h.year
        val d = runCatching { LocalDate.of(anio, mes, m.groupValues[1].toInt()) }.getOrNull() ?: return null
        if (m.groupValues[3].isEmpty() && d.isAfter(h)) anio -= 1
        return runCatching { LocalDate.of(anio, mes, m.groupValues[1].toInt()).toString() }.getOrNull()
    }

    /** Lee una captura (sus renglones de texto, de arriba hacia abajo). */
    fun leer(renglones: List<String>, hoy: String): LecturaMP {
        val ls = renglones.map { it.trim() }.filter { it.isNotEmpty() }
        val todo = normal(ls.joinToString(" "))
        return when {
            todo.contains("actividad") || ls.count { HORA.matches(it) } >= 2 -> leerActividad(ls, hoy)
            todo.contains("rindio") || (todo.contains("ingresar") && todo.contains("transferir") && !todo.contains("rinde ")) ->
                LecturaMP(saldo = saldoGrande(ls))
            todo.contains("reserva") || todo.contains("rinde") -> leerReservas(ls)
            else -> LecturaMP(saldo = saldoGrande(ls))
        }
    }

    /** El número grande de arriba: "$ 318.520" con los centavos chiquitos "77" al lado (o pegados: "318.52077"). */
    private fun saldoGrande(ls: List<String>): Double? {
        for (l in ls) {
            val t = l.replace(" ", " ").replace("$ ", "$").trim()
            SALDO.find(t)?.let { m ->
                val entero = m.groupValues[1].replace(".", "").toDouble()
                return entero + (m.groupValues[2].toIntOrNull() ?: 0) / 100.0
            }
            /* centavos pegados: "$318.52077" */
            Regex("""^\$(\d{1,3}(?:\.\d{3})*\.\d{3})(\d{2})$""").find(t)?.let { m ->
                return m.groupValues[1].replace(".", "").toDouble() + m.groupValues[2].toInt() / 100.0
            }
        }
        return null
    }

    private fun leerReservas(ls: List<String>): LecturaMP {
        val res = mutableListOf<Pair<String, Double>>()
        for (l in ls) {
            val m = MONTO.find(l) ?: continue
            if (!m.groupValues[1].isEmpty()) continue
            val nombre = l.substring(0, m.range.first).trim()
            if (nombre.isEmpty() || nombre.length < 3) continue
            res += nombre to (m.groupValues[2].replace(".", "").replace(',', '.').toDoubleOrNull() ?: continue)
        }
        return LecturaMP(saldo = null, reservas = res)
    }

    private fun leerActividad(ls: List<String>, hoy: String): LecturaMP {
        val movs = mutableListOf<MovMP>()
        var sinLeer = 0
        var fechaActual: String? = null
        var i = 0
        while (i < ls.size) {
            val l = ls[i]
            val f = fecha(l, hoy)
            if (f != null) { fechaActual = f; i++; continue }
            val h = HORA.find(l)
            if (h != null && i > 0) {
                val tipo = h.groupValues[1].trim()
                val hora = h.groupValues[2]
                val previo = ls[i - 1]
                val medio = ls.getOrNull(i + 1)?.takeIf { n -> normal(n).let { it.contains("disponible") || it.contains("mastercard") || it.contains("tarjeta") || it.contains("visa") } } ?: ""
                val m = MONTO.find(previo)
                val esEncabezado = normal(previo).let { it.contains("filtros") || it.contains("buscar") || it.contains("actividad") }
                if (m == null || tipo.isEmpty()) { if (!esEncabezado && tipo.isNotEmpty()) sinLeer++ }
                else {
                    val nombre = previo.substring(0, m.range.first).trim().trimEnd('.', '…').trim()
                    val valor = m.groupValues[2].replace(".", "").replace(',', '.').toDouble()
                    val nt = normal(tipo)
                    val sale = when {
                        SALE.any { nt.contains(it) } -> true
                        ENTRA.any { nt.contains(it) } -> false
                        else -> m.groupValues[1].isNotEmpty()      // sin pista: si tiene "-", salió
                    }
                    if (nombre.isNotEmpty()) movs += MovMP(nombre, tipo, if (sale) -valor else valor, fechaActual, hora, medio)
                }
            }
            i++
        }
        return LecturaMP(movimientos = movs, sinLeer = sinLeer)
    }

    /** Junta varias capturas: el saldo de la última que lo tenga, las reservas sin repetir y los movimientos sin repetir
        (las capturas se pisan entre sí). Si un movimiento quedó sin día en una captura y con día en otra, se queda el día. */
    fun juntar(ls: List<LecturaMP>): LecturaMP {
        val porClave = LinkedHashMap<String, MovMP>()
        ls.flatMap { it.movimientos }.forEach { m ->
            val ya = porClave[m.clave]
            if (ya == null || (ya.fecha == null && m.fecha != null)) porClave[m.clave] = m
        }
        val reservas = LinkedHashMap<String, Double>()
        ls.flatMap { it.reservas }.forEach { (n, v) -> reservas[n] = v }
        val sinLeer = ls.sumOf { it.sinLeer }
        return LecturaMP(ls.mapNotNull { it.saldo }.lastOrNull(), reservas.toList(), porClave.values.toList(), sinLeer)
    }

    /** ¿Ya está anotado en Mi plata? Mismo monto (±$1) y día cercano (±2; si la captura no mostró el día, cualquiera). Cada gasto de la app se usa una sola vez. */
    fun nuevos(movs: List<MovMP>, anotados: List<Movimiento>, hoy: String): Pair<List<MovMP>, List<MovMP>> {
        val libres = anotados.toMutableList()
        val nuevos = mutableListOf<MovMP>(); val ya = mutableListOf<MovMP>()
        for (m in movs) {
            val dia = Fechas.dia(m.fecha ?: hoy)
            val j = libres.indexOfFirst { a ->
                Math.abs(Math.abs(a.amt) - Math.abs(m.monto)) < 1.0 && (a.amt < 0) == m.entrada &&
                    (m.fecha == null || Math.abs(runCatching { Fechas.dia(a.date) }.getOrDefault(dia) - dia) <= 2)
            }
            if (j >= 0) { libres.removeAt(j); ya += m } else nuevos += m
        }
        return nuevos to ya
    }

    /** Lo ya anotado en Mi plata para comparar con la captura: los gastos y entradas, y también
        las entradas repartidas (ej.: lo que te pasó Mariela), que se guardan como ajustes. */
    fun anotados(S: Estado): List<Movimiento> = S.spent + S.ajustes.filter { it.amt > 0 }.map {
        Movimiento(it.id, it.date ?: it.desde ?: S.start, -it.amt, it.note)
    }

    /** Un gasto importante o un plan activo de este período, para reconocerlo en la captura.
        cuotas: si es una compra en cuotas ("Es en cuotas"), en qué cuota va. */
    data class Fijo(val nombre: String, val monto: Double, val pagado: Boolean, val variable: Boolean,
                    val indice: Int = -1, val planId: Long? = null, val cuotas: Cuotas? = null)

    /** Coincidencia de un movimiento de la captura con un gasto importante / plan. */
    data class Reconocido(val mov: MovMP, val fijo: Fijo) {
        /** "Cuota 2 de 4" según el nombre en Mercado Pago, si lo dice. */
        val cuota get() = cuotaDe(mov.nombre)
    }

    /** Gastos importantes (con su índice) y planes activos sin terminar. */
    fun fijos(S: Estado): List<Fijo> =
        S.items.mapIndexed { i, it -> Fijo(it.n, it.a, it.p, it.v == true || it.a < 1, indice = i, cuotas = it.q?.takeIf { q -> q.total > 1 }) }
            .filter { it.nombre.isNotBlank() } +
            S.planes.filter { it.activo && !it.fin }.map { Fijo(it.n, it.cuota, it.p, false, planId = it.id) }

    /* ---------- Cuotas (GOcuotas y parecidas) ---------- */

    /** Lo que dice el nombre de Mercado Pago de una cuota: "Go Santaanai 2 4" → ("Go Santaanai", 2, 4). */
    data class CuotaMP(val limpio: String, val actual: Int, val total: Int)

    private val CUOTA_FIN = Regex("""^(.*?)[\s\-·]*(?:\bcuota\s*|\bc\s*)?(\d{1,2})\s*(?:/|de|\s)\s*(\d{1,2})\s*$""", RegexOption.IGNORE_CASE)

    /** Si el nombre termina en "2 4", "2/4", "2 de 4" o "cuota 2 de 4", es una cuota: devuelve el nombre sin eso y los números. */
    fun cuotaDe(nombre: String): CuotaMP? {
        val m = CUOTA_FIN.find(nombre.trim()) ?: return null
        val limpio = m.groupValues[1].trim().trimEnd('-', '·', '.').trim()
        val actual = m.groupValues[2].toInt(); val total = m.groupValues[3].toInt()
        if (limpio.length < 2 || !limpio.any { it.isLetter() } || total < 2 || total > 48 || actual < 1 || actual > total) return null
        return CuotaMP(limpio, actual, total)
    }

    /** Nombre para cargar una cuota en Mi plata: sin el número de cuota y sin el "Go " de GOcuotas ("Go Santaanai 2 4" → "Santaanai"). */
    fun nombreSugerido(nombre: String): String {
        val limpio = cuotaDe(nombre)?.limpio ?: nombre.trim()
        val sinGo = if (esGoCuotas(limpio)) limpio.replace(Regex("^(?i)go\\s+"), "").replace(Regex("(?i)go ?cuotas"), "").trim() else limpio
        return sinGo.ifBlank { limpio }
    }

    /** "Go Santaanai 2 4", "GOcuotas …": compras hechas con GOcuotas. */
    fun esGoCuotas(nombre: String): Boolean {
        val n = normal(nombre)
        return n.startsWith("go ") || n.contains("gocuotas") || n.contains("go cuotas")
    }

    /** ¿Este pago puede ser esta cuota? Una cuota cambia un poco de un mes a otro: un descuento o el redondeo (hasta 12% menos o más)
        o el recargo por mover la fecha (hasta $1.500 más, ej.: $1.392). Alcanza para eso, pero no para confundir
        dos compras distintas del mismo comercio (ej.: $8.743,70 y $6.187,49). */
    fun esLaCuota(valorCuota: Double, pagado: Double): Boolean {
        if (valorCuota < 1) return false
        val d = Math.abs(pagado) - valorCuota
        return Math.abs(d) <= valorCuota * 0.12 || (d >= 0 && d <= 1500.0)
    }

    /** Pagos rechazados, cancelados o anulados: no salió plata, no se anotan. */
    fun esRechazado(m: MovMP): Boolean {
        val t = normal(m.nombre + " " + m.tipo)
        return listOf("rechaz", "cancelad", "anulad", "fallid", "no se pudo", "no aprobad").any { t.contains(it) }
    }

    /** Movimientos de antes de que empezara este período (antes de que cobraras): ya están en el saldo anterior, no se anotan. */
    fun antesDelCobro(m: MovMP, S: Estado): Boolean = m.fecha != null && S.start.isNotBlank() && m.fecha < S.start

    private val GENERICAS = setOf("pago", "pagos", "servicio", "servicios", "cuota", "reserva", "transferencia", "mercado", "de", "del", "la", "el", "los")
    private fun palabras(t: String) = normal(t).split(Regex("[^a-z0-9]+")).filter { it.length >= 3 && it !in GENERICAS }

    /** ¿El movimiento de la captura es este gasto importante?
        Mismo monto (±$1) y alguna palabra en común; o todas las palabras del gasto en el nombre
        (ej. "Alejandro Bustos" → "Alejandro Agustin Bustos"); o, si el monto cambia cada mes, alguna palabra en común. */
    fun esElFijo(m: MovMP, f: Fijo, recordados: Map<String, String> = emptyMap()): Boolean {
        if (m.entrada || m.esReserva) return false
        val pf = palabras(f.nombre); if (pf.isEmpty()) return false
        val pm = palabras(m.nombre + " " + m.tipo)
        /* "radiador" ↔ "radiadores": vale si una empieza con la otra (palabras de 4 letras o más) */
        fun esta(p: String) = pm.any { it == p || (p.length >= 4 && it.length >= 4 && (it.startsWith(p) || p.startsWith(it))) }
        /* "Santa Ana" ↔ "Santaanai": las palabras del gasto juntas dentro del nombre */
        val pegado = pf.joinToString("").let { it.length >= 6 && normal(m.nombre).replace(Regex("[^a-z0-9]"), "").contains(it) }
        val recordado = alias(m.nombre, recordados)?.let { normal(it) == normal(f.nombre) } == true
        val alguna = pf.any { esta(it) } || pegado || recordado
        val todas = pf.all { esta(it) } || pegado || recordado
        val cuota = cuotaDe(m.nombre)
        if (cuota != null || f.cuotas != null) {
            /* Compras en cuotas: el monto decide (dos compras en el mismo comercio se separan por el valor de la cuota).
               Si los dos dicen en cuántas cuotas es y no coincide, no es. */
            if (cuota != null && f.cuotas != null && cuota.total != f.cuotas.total) return false
            return alguna && esLaCuota(f.monto, m.monto)
        }
        val mismoMonto = f.monto >= 1 && Math.abs(f.monto - Math.abs(m.monto)) < 1.0
        return (mismoMonto && alguna) || todas || (f.variable && alguna)
    }

    /** Lo que se separó de los movimientos sin anotar. adelantadas: cuotas que pagaste antes de tiempo
        (el gasto en cuotas ya estaba pagado este mes y MP dice que pagaste la siguiente). */
    data class Separados(val quedan: List<MovMP>, val pagados: List<Reconocido>, val pendientes: List<Reconocido>,
                         val adelantadas: List<Reconocido> = emptyList())

    /** De los movimientos que no estaban anotados, separa los que son gastos importantes o planes.
        Devuelve (siguen nuevos, ya pagados en Mi plata, pendientes de marcar como pagados). Cada gasto se usa una sola vez. */
    fun separarFijos(nuevos: List<MovMP>, fijos: List<Fijo>, tuNombre: String = "", recordados: Map<String, String> = emptyMap()): Separados {
        val libres = fijos.toMutableList()
        val quedan = mutableListOf<MovMP>(); val pagados = mutableListOf<Reconocido>(); val pendientes = mutableListOf<Reconocido>()
        val adelantadas = mutableListOf<Reconocido>()
        val yo = normal(tuNombre).split(' ').filter { it.length > 2 }
        for (m in nuevos) {
            /* lo que te mandás a vos mismo nunca es el pago de un gasto importante (ej.: mismo apellido que tu hermano) */
            if (yo.isNotEmpty() && yo.all { normal(m.nombre).contains(it) }) { quedan += m; continue }
            /* primero los que coinciden en monto (el más parecido), después los que solo coinciden en nombre */
            val posibles = libres.withIndex().filter { esElFijo(m, it.value, recordados) }
            val j = (posibles.filter { it.value.monto >= 1 && Math.abs(it.value.monto - Math.abs(m.monto)) < 1.0 }.firstOrNull()
                ?: posibles.minByOrNull { Math.abs(it.value.monto - Math.abs(m.monto)) })?.index ?: -1
            if (j < 0) { quedan += m; continue }
            val f = libres.removeAt(j)
            val q = cuotaDe(m.nombre)
            when {
                !f.pagado -> pendientes += Reconocido(m, f)
                f.cuotas != null && q != null && q.actual > f.cuotas.actual -> adelantadas += Reconocido(m, f)
                else -> pagados += Reconocido(m, f)
            }
        }
        return Separados(quedan, pagados, pendientes, adelantadas)
    }

    /** Algo ya cargado en Mi plata que puede ser este movimiento con otro nombre
        (ej.: "Brian Martin Uloa" en MP = "Peluquería" en Mi plata). */
    data class Candidato(val texto: String, val monto: Double, val fecha: String?, val gastoId: Long? = null,
                         val fijo: Fijo? = null) {
        /** Gasto importante o plan pendiente: elegirlo lo marca como pagado. */
        val marcaPagado get() = fijo != null && !fijo.pagado
        val id get() = gastoId?.toString() ?: fijo?.let { fijoId(it) } ?: ""
    }

    fun fijoId(f: Fijo) = "f" + (f.planId?.let { "p$it" } ?: f.indice.toString())

    /** Lo que se puede vincular a un movimiento: gastos anotados de ±5 días que no se usaron, y gastos importantes / planes
        que no se reconocieron solos. Primero los de monto más parecido. */
    fun candidatos(m: MovMP, S: Estado, hoy: String, gastosUsados: Set<Long> = emptySet(), fijosUsados: Set<String> = emptySet()): List<Candidato> {
        val dia = Fechas.dia(m.fecha ?: hoy)
        val monto = Math.abs(m.monto)
        val gastos = S.spent.filter { it.amt > 0 && it.cuentaEnSaldo && it.id !in gastosUsados &&
            Math.abs(runCatching { Fechas.dia(it.date) }.getOrDefault(dia) - dia) <= 5 }
            .map { Candidato(it.note.ifBlank { "Gasto sin nombre" }, it.amt, it.date, gastoId = it.id) }
        val fijos = fijos(S).map { f -> Candidato(f.nombre + if (f.pagado) " (ya pagado)" else "", f.monto, null, fijo = f) }
            .filter { it.id !in fijosUsados }
        return (gastos + fijos).sortedBy { Math.abs(it.monto - monto) / Math.max(monto, 1.0) }.take(8)
    }

    /** "Brian Martin Uloa" → "Peluquería" si lo recordaste (los nombres se comparan sin tildes ni mayúsculas). */
    fun alias(nombre: String, recordados: Map<String, String>): String? =
        recordados[claveAlias(nombre)] ?: recordados[normal(nombre)]

    /** Con qué se recuerda un nombre: sin el número de cuota, así "Go Santaanai 2 4" sirve también para "Go Santaanai 3 4". */
    fun claveAlias(nombre: String): String = normal(cuotaDe(nombre)?.limpio ?: nombre)

    /** ¿El nombre de la captura es de alguna de estas personas? ("Mariela Villegas" → "Mariela Carina Villegas") */
    fun esDeAlguno(nombre: String, personas: List<String>): Boolean {
        val quien = normal(nombre).split(Regex("\\s+"))
        return personas.any { p ->
            val partes = normal(p).split(Regex("\\s+")).filter { it.length > 2 }
            partes.isNotEmpty() && partes.all { it in quien }
        }
    }

    /** Si conviene tildarlo de entrada: los pasos a reserva y lo que te mandás a vos mismo no son gastos. */
    fun tildarDeEntrada(m: MovMP, tuNombre: String): Boolean {
        if (m.esReserva) return false
        val yo = normal(tuNombre).split(' ').filter { it.length > 2 }
        if (yo.isNotEmpty() && yo.all { normal(m.nombre).contains(it) } && normal(m.tipo).contains("transferencia")) return false
        return true
    }
}
