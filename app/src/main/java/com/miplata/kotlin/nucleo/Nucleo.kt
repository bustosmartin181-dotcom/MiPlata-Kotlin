package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlin.math.max
import kotlin.math.min

/* =====================================================================
   NÚCLEO — las reglas del dinero. Traducción fiel de calcular() y compañía
   de Mi plata v9.9.36 (index.html). Funciones puras: reciben el estado y
   la fecha de hoy, y devuelven números. Las pruebas comparan contra el
   JavaScript original con miles de casos.
   ===================================================================== */

data class Fila(val i: Int, val presupuesto: Double, val gasto: Double, val sobra: Double, val aporte: Double)

data class Fondo(
    val activo: Boolean,
    val regla: String = "siguiente",
    val fondoPrev: Double = 0.0,
    val ahorroPeriodo: Double = 0.0,
    val usos: Double = 0.0,
    val total: Double = 0.0,
    val rend: Double = 0.0,
    val rendPend: Double = 0.0,
    val totalConRend: Double = 0.0,
    val rendEnMP: Boolean = false,
    val acumulado: Double = 0.0,
    val hoySuma: Double = 0.0,
    val disponible: Double = 0.0,
)

class Calculo(
    val total: Double, val porPagar: Double, val disp: Double, val dias: Int, val hoyIdx: Int, val base: Double,
    val recal: Recal?, val extra: (Int) -> Double, val presupuestoDia: (Int) -> Double, val rendDisp: Double,
    val baseHoy: Double, val baseManana: Double?, val manana: Double?, val gastoHoy: Double, val quedaHoy: Double,
    val filas: List<Fila>?, val fondo: Fondo, val faltan: Int, val saldo: Double, val gastadoAntesDeHoy: Double,
    /** Hoy está dentro de "Repartir lo que me sobra": lo que no gastes se suma a los días que quedan */
    val reparteHoy: Boolean = false,
)

private data class Descuento(val amt: Double, val desde: String?)

object Nucleo {

    fun calcular(S: Estado, hoy: String): Calculo {
        val inicio = Fechas.dia(S.start)
        val total = S.items.sumOf { it.a }
        fun montoBase(i: Item) = i.a - i.x.sumOf { it.amt }
        val totalBase = S.items.filter { it.d == null }.sumOf { montoBase(it) }
        val porPagar = S.items.filter { !it.p }.sumOf { it.a }
        val descuentos = mutableListOf<Descuento>()
        S.ajustes.forEach { descuentos += Descuento(it.amt, it.desde) }
        S.items.filter { it.d != null }.forEach { descuentos += Descuento(-montoBase(it), it.d) }
        S.items.forEach { i -> i.x.forEach { descuentos += Descuento(-it.amt, it.desde) } }
        /* Mis planes activos: como un gasto prioritario (desde el cobro, o desde el día en que se activaron) */
        val planesActivos = S.planes.filter { it.activo && !it.fin }
        val planesBase = planesActivos.filter { it.desde == null || it.desde <= S.start }.sumOf { it.cuota }
        planesActivos.filter { it.desde != null && it.desde > S.start }.forEach { descuentos += Descuento(-it.cuota, it.desde) }
        val aportes = S.spent.filter { it.esMeta }.sumOf { it.amt }
        val dispBase = S.sueldo + S.previo - totalBase - planesBase - aportes
        var disp = dispBase + descuentos.sumOf { it.amt }

        val dias = max(1L, Fechas.dia(S.end) - inicio).toInt()
        val hoyN = Fechas.dia(hoy)
        val hoyIdx = min(max(hoyN - inicio, 0L), (dias - 1).toLong()).toInt()
        val base = dispBase / dias
        val recal = S.recal?.takeIf { it.day != null && it.day <= hoyIdx }
        val desde = recal?.day ?: 0

        val extra: (Int) -> Double = { i ->
            descuentos.sumOf { x ->
                val d0 = if (x.desde != null) max(0L, Fechas.dia(x.desde) - inicio).toInt() else 0
                if (i >= d0) x.amt / max(1, dias - d0) else 0.0
            }
        }
        val presupuestoDia: (Int) -> Double = { i -> if (recal != null && i >= recal.day!!) recal.base + (if (i == recal.day) recal.ya else 0.0) + (recal.ext?.let { extra(i) - it } ?: 0.0) else base + extra(i) }

        fun idxDe(e: Movimiento) = Fechas.dia(e.date) - inicio
        fun gastado(a: Long, b: Long) = S.spent.filter { it.cuentaEnDia && idxDe(it) in a..b }.sumOf { it.amt }
        /* 🗓️ Fin de mes: los gastos elegidos (o todos) desde el día elegido se distribuyen desde su fecha hasta el
           último día del período. Las entradas (amt negativo) y el saldo real siguen usando el movimiento completo. */
        val desdeFinMes = finMesDesde(S)
        fun gastoDiario(i: Int): Double = S.spent.filter { it.cuentaEnDia }.sumOf { e ->
            val k = idxDe(e).toInt()
            if (k in 0 until dias && seReparte(S, e, desdeFinMes)) { if (i in k until dias) e.amt / (dias - k) else 0.0 }
            else if (k == i) e.amt else 0.0
        }
        /** Lo que le toca al día i de gastos repartidos de días anteriores (para "Mañana vas a tener"). */
        fun repartidoDeAntes(i: Int): Double = S.spent.filter { it.cuentaEnDia }.sumOf { e ->
            val k = idxDe(e).toInt()
            if (k in 0 until i && i < dias && seReparte(S, e, desdeFinMes)) e.amt / (dias - k) else 0.0
        }
        val gastoHoy = gastoDiario(hoyIdx)

        /* Rendimiento estimado del dinero disponible (Mercado Pago) */
        val tasaD = min(300.0, max(0.0, S.rendTasa))
        val rendDispActivo = S.rendDispOn && tasaD > 0 && S.rendDispDesde.isNotEmpty()
        /* Tasa del día k: cada cambio de tasa vale desde su fecha (los días anteriores siguen con la de antes) */
        fun tasaDelDia(k: Int): Double {
            if (S.rendTasas.isEmpty()) return min(300.0, max(0.0, S.rendTasa))
            val iso = Fechas.iso(inicio + k)
            val c = S.rendTasas.lastOrNull { it.desde <= iso }
            return min(300.0, max(0.0, c?.tasa ?: S.rendTasas.first().antes))
        }
        val rD = tasaD / 100 / 365
        val kD0 = if (rendDispActivo) max(0L, Fechas.dia(S.rendDispDesde) - inicio).toInt() else 0
        var rendDisp = 0.0
        var pendD = 0.0
        fun sumarRendDisp(k: Int, aportesPrevios: Double, usosHasta: Double) {
            if (!rendDispActivo || k < kD0) return
            val y = max(0.0, disp - gastado(-1_000_000_000L, (k - 1).toLong()) - aportesPrevios + usosHasta) * (if (S.rendTasas.isEmpty()) rD else tasaDelDia(k) / 100 / 365)
            pendD += y
            if (Fechas.esHabil(inicio + k + 1)) {
                descuentos += Descuento(pendD, Fechas.iso(inicio + k + 1))
                disp += pendD; rendDisp += pendD; pendD = 0.0
            }
        }
        if (!S.modoFondo) for (k in 0 until hoyIdx) sumarRendDisp(k, 0.0, 0.0)

        var acumulado = 0.0
        for (i in desde..hoyIdx) acumulado += presupuestoDia(i)
        var gastoAcumulado = 0.0
        for (i in desde..hoyIdx) gastoAcumulado += gastoDiario(i)
        val quedaHoy = acumulado - gastoAcumulado
        val hayManana = hoyIdx < dias - 1

        /* "Repartir lo que me sobra" (función aparte, con o sin fondo): desde el día elegido, lo que sobra de cada día
           cerrado se suma en partes iguales a los días que quedan hasta el cobro (99 = desde el cobro, todo el mes).
           Lo que te pasás se sigue descontando del día siguiente. */
        val iniReparte = when (S.sobraReparteDia) {
            Estado.REPARTE_TODO -> 0
            in 1..31 -> {
                val ini = java.time.LocalDate.ofEpochDay(inicio)
                var objetivo = ini.withDayOfMonth(min(S.sobraReparteDia, ini.lengthOfMonth()))
                if (objetivo.isBefore(ini)) objetivo = objetivo.plusMonths(1).let { it.withDayOfMonth(min(S.sobraReparteDia, it.lengthOfMonth())) }
                val k = objetivo.toEpochDay() - inicio
                if (k < dias) k.toInt() else -1
            }
            else -> -1
        }
        fun reparteDia(i: Int) = iniReparte >= 0 && i >= iniReparte && i < dias - 1
        val reparteHoy = reparteDia(hoyIdx)

        /* MODO FONDO: lo que sobra de cada día va a un fondo aparte en vez de pasar al día siguiente */
        val modoFondo = S.modoFondo
        val regla = if (S.fondoExceso == "aparte") "aparte" else "siguiente"
        var filas: MutableList<Fila>? = null
        var fondo = Fondo(activo = false)
        var quedaHoyF = quedaHoy
        var mananaF: Double? = null
        if (modoFondo) {
            fun idxUso(x: UsoFondo) = min(max(Fechas.dia(x.date) - inicio, 0L), (dias - 1).toLong()).toInt()
            val iniFondo = if (S.fondoDesde.isNotEmpty()) min(max(Fechas.dia(S.fondoDesde) - inicio, 0L), (dias - 1).toLong()).toInt() else 0
            val extraRetiro = HashMap<Int, Double>()
            val extraReparte = HashMap<Int, Double>()
            S.fondoUsos.forEach { x ->
                val k = idxUso(x)
                when (x.para) {
                    "cubre" -> {}
                    /* "reparte": se divide en partes iguales entre ese día y los que quedan del período */
                    "reparte" -> { val parte = x.amt / max(1, dias - k); for (j in k until dias) { extraRetiro[j] = (extraRetiro[j] ?: 0.0) + parte; extraReparte[j] = (extraReparte[j] ?: 0.0) + parte } }
                    else -> extraRetiro[k] = (extraRetiro[k] ?: 0.0) + x.amt
                }
            }
            fun usosHastaDia(i: Int) = S.fondoUsos.filter { it.para != "cubre" && idxUso(it) <= i }.sumOf { it.amt }
            /* Con un objetivo por día más bajo que lo que te toca, esa diferencia también va al fondo (si no, queda suelta) */
            fun diferenciaObjetivo(i: Int) = if (recal != null && recal.obj && i >= recal.day!!) max(0.0, base + extra(i) - recal.base) else 0.0
            val repartoSobra = HashMap<Int, Double>()
            val fs = mutableListOf<Fila>()
            var arrastre = 0.0
            var aportesAcum = 0.0
            for (i in 0 until dias) {
                if (recal != null && i == recal.day) { arrastre = 0.0; if (!recal.obj) repartoSobra.clear() }   // lo que sobró antes ya está adentro de la base nueva
                val sin = presupuestoDia(i) + (extraRetiro[i] ?: 0.0) + (repartoSobra[i] ?: 0.0)
                val presupuesto = if (i <= hoyIdx + 1) sin + arrastre else sin
                val gasto = gastoDiario(i)
                val sobra = presupuesto - gasto
                val previo = i < iniFondo
                val reparte = reparteDia(i)
                val aporte = if (previo) 0.0 else (if (reparte) 0.0 else if (regla == "fondo") sobra else max(0.0, sobra)) + diferenciaObjetivo(i)
                if (reparte && i < hoyIdx && sobra > 0) { val parte = sobra / (dias - i - 1); for (j in i + 1 until dias) repartoSobra[j] = (repartoSobra[j] ?: 0.0) + parte }
                fs += Fila(i, presupuesto, gasto, sobra, aporte)
                arrastre = if (reparte) (if (regla == "siguiente") min(0.0, sobra) else 0.0) else if (previo) sobra else if (regla == "siguiente") min(0.0, sobra) else 0.0
                if (i < hoyIdx) sumarRendDisp(i, aportesAcum, usosHastaDia(i))
                aportesAcum += aporte
            }
            filas = fs
            val saldoPeriodo = disp - S.spent.filter { it.cuentaEnSaldo }.sumOf { it.amt }
            val cerrados = min(dias.toLong(), max(0L, hoyN - inicio)).toInt()
            val ahorroPeriodo = fs.take(cerrados).sumOf { it.aporte }
            val usos = S.fondoUsos.sumOf { it.amt }
            val previo = S.fondoPrev
            val usosParaGastar = S.fondoUsos.filter { it.para != "cubre" }.sumOf { it.amt }
            val tasaRend = min(300.0, max(0.0, S.rendTasa))
            val rendActivo = S.rendOn && tasaRend > 0 && S.rendDesde.isNotEmpty()
            val rendPrev = if (rendActivo) S.rendPrev else 0.0
            var rendPer = 0.0
            var rendPend = 0.0
            if (rendActivo) {
                val r = tasaRend / 100 / 365
                val k0 = max(0L, Fechas.dia(S.rendDesde) - inicio)
                var acum = 0.0
                var pend = 0.0
                for (k in 0 until cerrados) {
                    if (k > 0) acum += fs[k - 1].aporte
                    if (k < k0) continue
                    val usado = S.fondoUsos.filter { idxUso(it) <= k }.sumOf { it.amt }
                    pend += max(0.0, previo + acum - usado + rendPrev + rendPer) * (if (S.rendTasas.isEmpty()) r else tasaDelDia(k) / 100 / 365)
                    if (Fechas.esHabil(inicio + k + 1)) { rendPer += pend; pend = 0.0 }
                }
                rendPend = pend
            }
            quedaHoyF = fs[hoyIdx].presupuesto - fs[hoyIdx].gasto
            mananaF = if (hayManana) presupuestoDia(hoyIdx + 1) + (extraReparte[hoyIdx + 1] ?: 0.0) + (repartoSobra[hoyIdx + 1] ?: 0.0) +
                (if (reparteHoy) max(0.0, quedaHoyF) / (dias - hoyIdx - 1) else 0.0) + (if (regla == "siguiente") min(0.0, quedaHoyF) else 0.0) -
                repartidoDeAntes(hoyIdx + 1) else null
            fondo = Fondo(
                activo = true, regla = regla, fondoPrev = previo, ahorroPeriodo = ahorroPeriodo, usos = usos,
                total = previo + ahorroPeriodo - usos,
                rend = rendPrev + rendPer, rendPend = rendPend, totalConRend = previo + ahorroPeriodo - usos + rendPrev + rendPer,
                rendEnMP = S.rendEnMP,
                acumulado = previo + S.fondoRetirado + ahorroPeriodo,
                hoySuma = (if (reparteHoy) 0.0 else if (regla == "fondo") quedaHoyF else max(0.0, quedaHoyF)) + diferenciaObjetivo(hoyIdx),
                disponible = saldoPeriodo - ahorroPeriodo + usosParaGastar,
            )
        }

        /* Sin fondo pero con "Repartir lo que me sobra": antes del día elegido todo pasa al día siguiente (como siempre);
           desde ese día lo que sobra se reparte en los días que quedan */
        if (!modoFondo && (iniReparte >= 0 || S.reparteGastosDesde29)) {
            val reparto = HashMap<Int, Double>()
            val fs = mutableListOf<Fila>()
            var arrastre = 0.0
            for (i in 0 until dias) {
                if (recal != null && i == recal.day) { arrastre = 0.0; if (!recal.obj) reparto.clear() }   // lo que sobró antes ya está adentro de la base nueva
                val sin = presupuestoDia(i) + (reparto[i] ?: 0.0)
                val presupuesto = if (i <= hoyIdx + 1) sin + arrastre else sin
                val gasto = gastoDiario(i)
                val sobra = presupuesto - gasto
                val reparte = reparteDia(i)
                if (reparte && i < hoyIdx && sobra > 0) { val parte = sobra / (dias - i - 1); for (j in i + 1 until dias) reparto[j] = (reparto[j] ?: 0.0) + parte }
                fs += Fila(i, presupuesto, gasto, sobra, 0.0)
                arrastre = if (reparte) min(0.0, sobra) else sobra
            }
            filas = fs
            quedaHoyF = fs[hoyIdx].presupuesto - fs[hoyIdx].gasto
            mananaF = if (hayManana) presupuestoDia(hoyIdx + 1) + (reparto[hoyIdx + 1] ?: 0.0) +
                (if (reparteHoy) max(0.0, quedaHoyF) / (dias - hoyIdx - 1) + min(0.0, quedaHoyF) else quedaHoyF) -
                repartidoDeAntes(hoyIdx + 1) else null
        }
        val usaFilas = modoFondo || iniReparte >= 0 || S.reparteGastosDesde29

        val saldo = disp - S.spent.filter { it.cuentaEnSaldo }.sumOf { it.amt }
        return Calculo(
            total = total, porPagar = porPagar, disp = disp, dias = dias, hoyIdx = hoyIdx, base = base, recal = recal,
            extra = extra, presupuestoDia = presupuestoDia, rendDisp = rendDisp,
            baseHoy = presupuestoDia(hoyIdx),
            baseManana = if (hayManana) presupuestoDia(hoyIdx + 1) else null,
            manana = if (usaFilas) mananaF else (if (hayManana) presupuestoDia(hoyIdx + 1) + quedaHoy else null),
            gastoHoy = gastoHoy, quedaHoy = if (usaFilas) quedaHoyF else quedaHoy, filas = filas, fondo = fondo,
            faltan = dias - hoyIdx, saldo = saldo,
            gastadoAntesDeHoy = gastado(-1_000_000_000L, (hoyIdx - 1).toLong()),
            reparteHoy = reparteHoy,
        )
    }

    /** Lo que te sobró del período (pasa al nuevo como saldo previo): lo que te quedó, sin lo que fue al fondo. Nunca negativo. */
    fun sobranteDelPeriodo(c: Calculo): Double = max(0.0, Math.round(c.saldo - (if (c.fondo.activo) c.fondo.ahorroPeriodo else 0.0)).toDouble())

    /** Desde qué día rige "Fin de mes" en este período (null = apagado). "dias": los últimos N días antes de cobrar;
        "dia": desde ese día del mes (si el mes es más corto, el último día del mes). */
    fun finMesDesde(S: Estado): String? {
        if (!S.reparteGastosDesde29) return null
        val ini = Fechas.dia(S.start); val ult = Fechas.dia(S.end) - 1
        if (ult < ini) return null
        if (S.finMesModo == "dias") return Fechas.iso(max(ini, ult - (S.finMesN - 1)))
        var d = ult
        while (d >= ini) {
            val f = java.time.LocalDate.ofEpochDay(d)
            if (f.dayOfMonth == min(S.finMesDia, f.lengthOfMonth())) return Fechas.iso(d)
            d--
        }
        return null
    }
    /** ¿Este gasto se reparte? Si lo elegiste en la ventanita ("rep"); si no, los viejos (anteriores a la ventanita)
        se reparten como antes, y si "preguntar" está apagado se reparten todos. */
    fun seReparte(S: Estado, e: Movimiento, desde: String?): Boolean {
        if (desde == null || e.amt <= 0 || e.date < desde) return false
        (e.extra["rep"] as? JsonPrimitive)?.booleanOrNull?.let { return it }
        return S.finMesAviso == "nunca" || e.id <= S.finMesCorte
    }
    /** Para Días: las partes de gastos repartidos que le tocan a ese día ("Compra del 29: $1.200 de $6.000"). */
    data class Parte(val mov: Movimiento, val parte: Double)
    fun partesDelDia(S: Estado, iso: String): List<Parte> {
        val desde = finMesDesde(S) ?: return emptyList()
        val inicio = Fechas.dia(S.start); val dias = max(1L, Fechas.dia(S.end) - inicio).toInt()
        val i = (Fechas.dia(iso) - inicio).toInt()
        return S.spent.filter { it.cuentaEnDia && seReparte(S, it, desde) }.mapNotNull { e ->
            val k = (Fechas.dia(e.date) - inicio).toInt()
            if (k in 0 until dias && i in k until dias) Parte(e, e.amt / (dias - k)) else null
        }
    }

    data class Dia(val i: Int, val iso: String, val dia: String, val presupuesto: Double, val gasto: Double, val sobra: Double)

    /** Tabla día por día: presupuesto (con lo que arrastra), gasto y sobrante. */
    fun diasDelPeriodo(S: Estado, hoy: String, c: Calculo = calcular(S, hoy)): List<Dia> {
        val inicio = Fechas.dia(S.start)
        c.filas?.let { filas ->
            return filas.map { f -> val n = inicio + f.i; Dia(f.i, Fechas.iso(n), Fechas.nombreDia(n), f.presupuesto, f.gasto, f.sobra) }
        }
        val salida = mutableListOf<Dia>()
        var arrastre = 0.0
        for (i in 0 until c.dias) {
            if (c.recal != null && i == c.recal.day) arrastre = 0.0
            val sinArrastre = c.presupuestoDia(i)
            val presupuesto = if (i <= c.hoyIdx + 1) sinArrastre + arrastre else sinArrastre
            val n = inicio + i
            val iso = Fechas.iso(n)
            val gasto = if (S.reparteGastosDesde29) {
                val desde = finMesDesde(S)
                S.spent.filter { it.cuentaEnDia && it.date == iso && !seReparte(S, it, desde) }.sumOf { it.amt } + partesDelDia(S, iso).sumOf { it.parte }
            } else S.spent.filter { it.date == iso && it.cuentaEnDia }.sumOf { it.amt }
            val sobra = presupuesto - gasto
            arrastre = sobra
            salida += Dia(i, iso, Fechas.nombreDia(n), presupuesto, gasto, sobra)
        }
        return salida
    }

    /** Semáforo del día: "neg" (te pasaste), "warn" (cerca del límite) o "" (bien). */
    fun semaforo(c: Calculo, S: Estado): Pair<String, String> {
        val presupuesto = c.quedaHoy + c.gastoHoy
        val umbral = (S.aviso ?: 20.0) / 100
        if (c.quedaHoy < 0) return "neg" to "Te pasaste del límite de hoy."
        if (presupuesto > 0 && c.quedaHoy <= presupuesto * umbral) return "warn" to "Ya vas llegando al límite de hoy."
        return "" to ""
    }

    data class Conciliacion(val hayCuentas: Boolean, val total: Double, val diferencia: Double)

    /** Compara lo que hay en las cuentas con lo que dice la app. */
    fun conciliar(S: Estado, c: Calculo): Conciliacion {
        val cuentas = S.cuentas.filter { !it.excluida }
        val total = cuentas.sumOf { it.m }
        val apartadoEnMetas = S.spent.filter { it.esMeta }.sumOf { it.amt }
        val f = c.fondo
        return Conciliacion(
            hayCuentas = cuentas.any { it.m > 0 }, total = total,
            diferencia = total - deberiaTener(S, c),
        )
    }

    /** Toda la plata que deberías tener sumando tus cuentas: lo disponible para gastar + el fondo de ahorro (+ lo apartado en metas).
        Sacar del fondo "para gastar" no cambia el total: la plata pasa de la reserva a Mercado Pago, y el gasto ya baja el saldo. */
    fun deberiaTener(S: Estado, c: Calculo): Double {
        val apartadoEnMetas = S.spent.filter { it.esMeta }.sumOf { it.amt }
        val f = c.fondo
        return (if (!f.activo) c.saldo + apartadoEnMetas
        else f.disponible + f.total + apartadoEnMetas + (if (f.rendEnMP) f.rend else 0.0)) + planesSinPagar(S)
    }

    /** 💰 Plata de Mis planes activos que todavía no pagaste: ya no es del día a día, pero sigue en tus cuentas
        (en Mercado Pago, o en la cuenta donde la guardaste aparte). Si esa cuenta está destildada, no se cuenta de ningún lado. */
    fun planesSinPagar(S: Estado): Double = S.planes.filter { it.activo && !it.fin && !it.p }.filter { p ->
        val cta = p.cta ?: return@filter true
        S.cuentas.firstOrNull { it.n.trim().equals(cta.trim(), ignoreCase = true) }?.excluida != true
    }.sumOf { it.cuota }

    /** Saldo cargado en la cuenta "Reserva" de Mis cuentas (null si no hay). */
    fun saldoReserva(S: Estado): Double? = S.cuentas.firstOrNull { it.n.lowercase().contains("reserva") && !it.excluida }?.m

    /** Fondo de ahorro de días ya cerrados que todavía no pasaste a la reserva (sigue en Mercado Pago).
        Si cargaste la Reserva en Mis cuentas se compara con ese saldo real; si no, con lo que marcaste como "Ya lo pasé". */
    fun faltaPasar(S: Estado, c: Calculo): Double {
        val res = saldoReserva(S) ?: return c.fondo.total - S.resPasado
        /* Si en la reserva hay un poco más, son los rendimientos que paga Mercado Pago: no hay que sacarlos. */
        return max(0.0, c.fondo.total + (if (c.fondo.rendEnMP) c.fondo.rend else 0.0) - res)
    }

    data class Racha(val racha: Int, val ultimos: List<Boolean>)

    /** Días seguidos (hasta ayer) sin pasarse; y los últimos 7 días cerrados. */
    fun rachaEnVerde(S: Estado, hoy: String): Racha {
        val c = calcular(S, hoy)
        val dias = diasDelPeriodo(S, hoy, c)
        var racha = 0
        var i = c.hoyIdx - 1
        while (i >= 0 && dias[i].sobra >= 0) { racha++; i-- }
        val ultimos = (max(0, c.hoyIdx - 7) until c.hoyIdx).map { dias[it].sobra >= 0 }
        return Racha(racha, ultimos)
    }

    data class Escenario(val o: Double, val sobra: Double, val actual: Boolean)
    data class Objetivo(
        val obj: Double, val faltan: Int, val gastoHoy: Double, val disponibleHoy: Double, val promedio: Double,
        val proyectado: Double, val ahorroHoy: Double, val ahorradoAntes: Double, val diasPrevios: Int, val escenarios: List<Escenario>,
        /** Lo que te toca por día sin objetivo (la base del período). */
        val tocaPorDia: Double = 0.0,
        val conFondo: Boolean = false,
    )

    /** ¿Cuánto ahorrarías si gastaras `o` por día desde hoy?
        Sin fondo: lo que te sobraría al final del período. Con fondo: lo que tendrías en el fondo al final
        (lo que ya tiene + la diferencia segura de cada día que falta), si no te pasás. */
    fun probarObjetivo(S: Estado, hoy: String, o: Double): Double {
        val c = calcular(S, hoy)
        if (!S.modoFondo) return c.saldo + c.gastoHoy - o * c.faltan
        var futuro = 0.0
        for (i in c.hoyIdx until c.dias) futuro += max(0.0, c.base + c.extra(i) - o)
        return c.fondo.total + futuro
    }

    /** Lo que te toca por día (sin objetivo), para la calculadora. */
    fun tocaPorDia(S: Estado, hoy: String): Double {
        val c = calcular(S, hoy)
        return if (S.modoFondo) c.base + c.extra(c.hoyIdx) else (c.saldo + c.gastoHoy) / c.faltan
    }

    /** Objetivo diario: cuánto querés gastar por día y cuánto te sobra si lo cumplís. */
    fun objetivoDiario(S: Estado, hoy: String): Objetivo? {
        val obj = S.objetivo
        if (!(obj > 0)) return null
        val c = calcular(S, hoy)
        val dias = diasDelPeriodo(S, hoy, c)
        val disponibleHoy = c.saldo + c.gastoHoy
        fun proyectadoCon(o: Double) = disponibleHoy - o * c.faltan
        val desdeIdx = if (S.objetivoDesde.isNotEmpty())
            min(c.hoyIdx.toLong(), max(0L, Fechas.dia(S.objetivoDesde) - Fechas.dia(S.start))).toInt() else c.hoyIdx
        var ahorradoAntes = 0.0
        for (i in desdeIdx until c.hoyIdx) ahorradoAntes += obj - dias[i].gasto
        val paso = max(500.0, Math.round(obj * 0.1 / 500).toDouble() * 500)
        val escenarios = listOf(-2, -1, 0, 1).map { obj + it * paso }.filter { it > 0 }
            .map { Escenario(it, if (S.modoFondo) probarObjetivo(S, hoy, it) else proyectadoCon(it), it == obj) }
        return Objetivo(obj, c.faltan, c.gastoHoy, disponibleHoy, disponibleHoy / c.faltan,
            if (S.modoFondo) probarObjetivo(S, hoy, obj) else proyectadoCon(obj),
            obj - c.gastoHoy, ahorradoAntes, c.hoyIdx - desdeIdx, escenarios, tocaPorDia(S, hoy), S.modoFondo)
    }

    /* Metas */
    fun juntadoEnMeta(S: Estado, m: Meta) = m.g0 + S.spent.filter { it.meta == m.id }.sumOf { it.amt }
    fun aporteMensualSugerido(S: Estado, m: Meta, hoy: String): Double {
        val falta = max(0.0, m.t - juntadoEnMeta(S, m))
        if (!(m.t > 0 && falta > 0 && m.f.isNotEmpty())) return 0.0
        return Math.round(falta / max(1.0, (Fechas.dia(m.f) - Fechas.dia(hoy)) / 30.4)).toDouble()
    }
}
