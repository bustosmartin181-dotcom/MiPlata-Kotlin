package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.time.YearMonth

/* 🌊 "El dique": el ahorro sale PRIMERO. Cada vez que cobrás, antes de repartir el sueldo en los días, se separa una
   suma fija para un objetivo. No hay una cuenta nueva: lo que hay en el dique ES el fondo de ahorro (la Reserva de
   Mercado Pago), así nunca hay dos números distintos para la misma plata.
   Lo propio del dique queda en crudo["dique"]: objetivo, cuánto por mes, lo que liberan las cuotas que terminan,
   cómo cerró cada mes y los topes por rubro. */
data class Dique(
    val on: Boolean = false,
    /** Para qué se ahorra ("El auto"). */
    val nombre: String = "",
    /** Cuánto hace falta (0 = todavía sin monto). */
    val meta: Double = 0.0,
    /** Lo que se separa en cada cobro. */
    val porMes: Double = 0.0,
    /** Lo que se suma por mes por las cuotas que ya terminaste de pagar. */
    val liberado: Double = 0.0,
    /** Con cuánto cerró cada período, por el mes en que empezó ("2027-01" → total). */
    val cierres: Map<String, Double> = emptyMap(),
    /** Tope por rubro para cada período. */
    val topes: Map<String, Double> = emptyMap(),
) {
    /** Lo que entra al dique en cada cobro. */
    val entra: Double get() = porMes + liberado

    fun aJson(): JsonObject = JsonObject(mapOf(
        "on" to JsonPrimitive(on), "n" to JsonPrimitive(nombre), "t" to num(meta), "ah" to num(porMes), "lib" to num(liberado),
        "h" to JsonObject(cierres.mapValues { num(it.value) }), "topes" to JsonObject(topes.mapValues { num(it.value) })))

    /** Un mes del año: lo que hay (o habría) en el dique al terminar el período que empieza ese mes. */
    data class Mes(val mes: String, val total: Double, val entra: Double, val tipo: Tipo, val libera: String? = null)
    enum class Tipo { PASADO, AHORA, FUTURO }

    /** Cómo se reparte un cobro. La suma de las partes es siempre [total]. */
    data class Reparto(val inicio: String, val dias: Int, val dique: Double, val cuotas: List<Pair<String, Double>>,
                       val fijos: List<Pair<String, Double>>, val unaVez: List<Pair<String, Double>>, val planes: Double, val libre: Double) {
        val total: Double get() = dique + cuotas.sumOf { it.second } + fijos.sumOf { it.second } + unaVez.sumOf { it.second } + planes + libre
        val porDia: Double get() = libre / dias.coerceAtLeast(1)
    }

    data class Cuota(val indice: Int, val nombre: String, val monto: Double, val actual: Int, val total: Int, val pagada: Boolean,
                     /** Mes de la última cuota ("2027-06"). */
                     val ultimo: String, val alDique: Boolean, val grupo: String? = null) {
        /** Cuántas faltan pagar, contando la de este período si no está paga. */
        val faltan: Int get() = total - actual + if (pagada) 0 else 1
        val libera: String get() = YearMonth.parse(ultimo).plusMonths(1).toString()
    }

    data class Rubro(val nombre: String, val gastado: Double, val tope: Double) {
        val queda: Double get() = tope - gastado
        val pasado: Boolean get() = tope > 0 && gastado > tope
    }

    companion object {
        const val CLAVE = "dique"
        const val NOMBRE_ITEM = "🌊 Al dique"
        const val AL_DIQUE = "alDique"
        private const val MARCA = "dique"
        private const val SIN_SOBRAS = "diqueSinSobras"

        fun desde(o: JsonObject?): Dique {
            val d = o?.get(CLAVE) as? JsonObject ?: return Dique()
            fun mapa(c: String) = (d[c] as? JsonObject)?.mapValues { it.value.num() }.orEmpty()
            return Dique(d["on"].verdadero(), d["n"].texto() ?: "", d["t"].num(), d["ah"].num(), d["lib"].num(), mapa("h"), mapa("topes"))
        }
        fun poner(o: JsonObject, d: Dique) = JsonObject(o + (CLAVE to d.aJson()))

        /** El renglón que separa la plata del dique (no es un gasto: no se muestra en "Pagar al cobrar"). */
        fun esDelDique(i: Item) = i.extra[MARCA].verdadero()
        private fun esDelDique(e: JsonElement?) = (e as? JsonObject)?.get(MARCA).verdadero()

        /** Lo que hay en el dique: el fondo de ahorro con lo que rindió. */
        fun total(S: Estado, c: Calculo, hoy: String = Fechas.hoy()): Double =
            if (!c.fondo.activo) S.fondoPrev else if (sinDatos(S, hoy)) guardado(S) else c.fondo.totalConRend

        /** Hace días que no se anota nada: las "sobras" que calcula la app son plata que quizás ya se gastó, y no se cuentan como ahorro. */
        fun sinDatos(S: Estado, hoy: String) = Preparar.diasSinAnotar(S, hoy) >= Preparar.SIN_ANOTAR
        /** Lo guardado de verdad: lo que venía del período anterior más lo separado, sin las sobras de este. */
        private fun guardado(S: Estado) = maxOf(0.0, S.fondoPrev - S.fondoUsos.sumOf { it.amt })

        /** Lo que falta pasar a la Reserva (si la diferencia con lo separado son unos pesos, lo separado justo). */
        fun paraPasar(S: Estado, c: Calculo, hoy: String = Fechas.hoy()): Double {
            val s = separado(S); val f = Nucleo.faltaPasar(S, c) - (if (c.fondo.activo && sinDatos(S, hoy)) maxOf(0.0, c.fondo.total - guardado(S)) else 0.0)
            return if (s > 0 && Math.abs(f - s) < 100) s else maxOf(0.0, f)
        }

        private fun items(o: JsonObject) = (o["items"] as? JsonArray)?.toMutableList() ?: mutableListOf()
        private fun mesDe(o: JsonObject) = (o["start"].texto() ?: Fechas.hoy()).take(7)
        private fun cuotasDe(i: JsonObject): Pair<Int, Int>? = (i["q"] as? JsonObject)?.let { it["actual"].num().toInt() to it["total"].num().toInt() }?.takeIf { it.second > 1 }
        private fun montoDe(i: JsonObject): Double = i["a"].num().takeIf { it > 0 } ?: i["prox"].num()

        /* ---------- Prender y cambiar ---------- */

        /** Prende el dique (o cambia el objetivo). [sobras] = lo que no gastás cada día también entra.
            [yaTengo] = lo que ya había juntado, solo si el fondo de ahorro estaba apagado. */
        fun configurar(o: JsonObject, hoy: String, nombre: String, meta: Double, porMes: Double, sobras: Boolean, yaTengo: Double? = null): JsonObject {
            val m = o.toMutableMap()
            if (!o["modoFondo"].verdadero()) {
                m["modoFondo"] = JsonPrimitive(true); m["fondoDesde"] = JsonPrimitive(hoy)
                if (yaTengo != null) { m["fondoPrev"] = num(yaTengo); m["resPasado"] = num(yaTengo) }   // ya está guardado: no hay que pasarlo de nuevo
            }
            val reparte = o["sobraReparteDia"].num().toInt()
            if (sobras && reparte == Estado.REPARTE_TODO) m["sobraReparteDia"] = JsonPrimitive(0)
            if (!sobras && reparte != Estado.REPARTE_TODO) m["sobraReparteDia"] = JsonPrimitive(Estado.REPARTE_TODO)
            val antes = desde(o)
            val con = poner(JsonObject(m), antes.copy(on = true, nombre = nombre, meta = meta))
            return fijarPorMes(con, hoy, porMes)
        }

        /** Cambia cuánto se separa por mes. Si este período ya separó, la diferencia va o vuelve desde hoy. */
        fun fijarPorMes(o: JsonObject, hoy: String, porMes: Double): JsonObject {
            val nuevo = desde(o).copy(porMes = maxOf(0.0, porMes))
            val con = poner(o, nuevo)
            val k = items(con).indexOfFirst { esDelDique(it) }
            if (k < 0) return con
            val dif = nuevo.entra - (items(con)[k] as JsonObject)["a"].num()
            if (dif == 0.0) return con
            return JsonObject(Periodo.cambiarMonto(conExt(con, hoy), k, nuevo.entra, hoy) + ("fondoPrev" to num(redondear2(con["fondoPrev"].num() + dif))))
        }

        /** ¿Este período ya separó lo suyo? */
        fun separado(S: Estado): Double = S.items.filter { esDelDique(it) }.sumOf { it.a }

        /** Separa ya mismo, del período que está corriendo (si se prendió el dique después de cobrar). */
        fun separarAhora(o: JsonObject, hoy: String): JsonObject {
            val d = desde(o)
            if (!d.on || d.entra <= 0 || items(o).any { esDelDique(it) }) return o
            return separar(conExt(o, hoy), d.entra, if (Fechas.dia(hoy) > Fechas.dia(o["start"].texto() ?: hoy))
                Fechas.iso(minOf(Fechas.dia(hoy), Fechas.dia(o["end"].texto() ?: hoy) - 1)) else null)
        }

        /** Si habías recalibrado el día a mano, el límite quedaba fijo: así lo que se separa desde hoy también lo baja. */
        private fun conExt(o: JsonObject, hoy: String): JsonObject {
            val r = o["recal"] as? JsonObject ?: return o
            if (r["obj"].verdadero() || (r["ext"] as? JsonPrimitive)?.doubleOrNull != null) return o
            val c = Nucleo.calcular(Estado.desdeJson(o), hoy)
            return JsonObject(o + ("recal" to JsonObject(r + ("ext" to JsonPrimitive(c.extra(c.hoyIdx))))))
        }

        private fun separar(o: JsonObject, monto: Double, desde: String?): JsonObject {
            val item = JsonObject(buildMap {
                put("n", JsonPrimitive(NOMBRE_ITEM)); put("a", num(monto)); put("p", JsonPrimitive(true))
                put("f", JsonPrimitive(false)); put("v", JsonPrimitive(false)); put(MARCA, JsonPrimitive(true))
                if (desde != null) put("d", JsonPrimitive(desde))
            })
            val m = o.toMutableMap()
            if (!o["modoFondo"].verdadero()) { m["modoFondo"] = JsonPrimitive(true); m["fondoDesde"] = JsonPrimitive(desde ?: "") }
            m["items"] = JsonArray(items(o) + item)
            m["fondoPrev"] = num(redondear2(o["fondoPrev"].num() + monto))
            return JsonObject(m)
        }

        /* ---------- Cada cobro ---------- */

        /** Justo ANTES de pasar de período: anota con cuánto cerró y suma lo que liberan las cuotas que se terminan. */
        fun alCerrar(o: JsonObject, hoy: String): JsonObject {
            val d = desde(o)
            if (!d.on) return o
            val S = Estado.desdeJson(o)
            val c = Nucleo.calcular(S, hoy); val cierre = redondear2(total(S, c, hoy))
            val libera = items(o).mapNotNull { it as? JsonObject }
                .filter { i -> i[AL_DIQUE].verdadero() && cuotasDe(i)?.let { it.first >= it.second } == true }.sumOf { montoDe(it) }
            return poner(o, d.copy(liberado = redondear2(d.liberado + libera), cierres = d.cierres + (mesDe(o) to cierre)))
                .let { if (c.fondo.activo && sinDatos(S, hoy)) JsonObject(it + (SIN_SOBRAS to num(redondear2(guardado(S))))) else it }
        }

        /** Justo DESPUÉS de empezar el período: el ahorro sale primero. */
        fun alEmpezar(viejo: JsonObject): JsonObject {
            val o = Preparar.alEmpezar(Compras.alEmpezar(viejo[SIN_SOBRAS]?.let { JsonObject(viejo - SIN_SOBRAS + mapOf("fondoPrev" to it, "rendPrev" to num(0.0))) } ?: viejo))
            val d = desde(o)
            return if (!d.on || d.entra <= 0) o else separar(o, d.entra, null)
        }

        /* ---------- Cuotas ---------- */

        /** Qué número de cuota toca en el período de [mes] si son [total] y la última es en [ultimo]. null = no cierra. */
        fun cuotaDe(mes: String, total: Int, ultimo: String): Int? = runCatching {
            val faltan = java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.parse(mes), YearMonth.parse(ultimo)).toInt()
            (total - faltan).takeIf { faltan >= 0 && it in 1..total }
        }.getOrNull()

        /** Pone un gasto en cuotas sabiendo solo cuántas son y en qué mes cae la última ([k] = null: uno nuevo, desde el próximo cobro). */
        fun ponerEnCuotas(o: JsonObject, k: Int?, nombre: String, monto: Double, total: Int, ultimo: String, alDique: Boolean): JsonObject {
            val actual = cuotaDe(mesDe(o), total, ultimo) ?: return o
            val l = items(o)
            val viejo = k?.let { l.getOrNull(it) as? JsonObject }
            val m = (viejo ?: JsonObject(mapOf("a" to num(0.0), "p" to JsonPrimitive(true)))).toMutableMap()
            m["n"] = JsonPrimitive(nombre); m["f"] = JsonPrimitive(true); m["v"] = JsonPrimitive(false)
            val compra = (viejo?.get("q") as? JsonObject)?.get("compra")
            m["q"] = JsonObject(buildMap { put("actual", JsonPrimitive(actual)); put("total", JsonPrimitive(total)); if (compra != null) put("compra", compra) })
            /* lo de este período no se toca: el monto corregido vale desde el próximo cobro */
            if (m["a"].num() != monto) m["prox"] = num(monto) else m.remove("prox")
            if (alDique) m[AL_DIQUE] = JsonPrimitive(true) else m.remove(AL_DIQUE)
            if (viejo != null) l[k] = JsonObject(m) else l += JsonObject(m)
            return JsonObject(o + ("items" to JsonArray(l)))
        }

        fun cuotas(S: Estado): List<Cuota> = S.items.withIndex().mapNotNull { (i, it) ->
            val q = it.q?.takeIf { q -> q.total > 1 } ?: return@mapNotNull null
            Cuota(i, it.n.ifBlank { "Gasto en cuotas" }, it.a.takeIf { a -> a > 0 } ?: it.extra["prox"].num(), q.actual, q.total, it.p,
                YearMonth.parse(S.start.take(7)).plusMonths((q.total - q.actual).coerceAtLeast(0).toLong()).toString(), it.extra[AL_DIQUE].verdadero(), Compras.grupo(it))
        }

        /** Gastos que por el nombre parecen la tarjeta Naranja y nunca se cargaron en cuotas. */
        fun naranjaSinCuotas(S: Estado): Int? = S.items.indexOfFirst { it.n.contains("naranja", true) && (it.q == null || it.q.total <= 1) }.takeIf { it >= 0 }

        /* ---------- El próximo cobro y el año ---------- */

        private fun repartir(S: Estado, hoy: String): Reparto {
            val c = Nucleo.calcular(S, hoy)
            val con = S.items.filter { !esDelDique(it) && it.a > 0 }.map { it to (it.n.ifBlank { "Gasto" } to it.a) }
            fun enCuotas(i: Item) = (i.q?.total ?: 0) > 1
            return Reparto(S.start, c.dias, separado(S),
                cuotas = con.filter { enCuotas(it.first) }.groupBy { Compras.grupo(it.first) ?: it.second.first }.map { (n, l) -> n to redondear2(l.sumOf { it.second.second }) },
                fijos = con.filter { !enCuotas(it.first) && it.first.f != false }.map { it.second },
                unaVez = con.filter { !enCuotas(it.first) && it.first.f == false }.map { it.second },
                planes = S.planes.filter { it.activo && !it.fin }.sumOf { it.cuota }, libre = c.disp)
        }

        fun esteMes(o: JsonObject, hoy: String): Reparto = repartir(Estado.desdeJson(o), hoy)

        /** Cómo quedaría el próximo cobro con el mismo sueldo, separando [porMes]. Los gastos que cambian cada mes se estiman con lo último cargado. */
        fun proximo(o: JsonObject, hoy: String, porMes: Double = desde(o).porMes): Reparto {
            val cfg = Cobro.config(o)
            val inicio = o["end"].texto() ?: hoy
            val fin = if (cfg.on) Cobro.siguienteCobro(inicio, cfg.dia) else Fechas.mesSiguiente(inicio)
            val estimado = items(o).map { e ->
                val i = e as? JsonObject ?: return@map e
                if (i["v"].verdadero() && cuotasDe(i) == null && i["a"].num() > 0 && i["prox"].num() == 0.0) JsonObject(i + ("prox" to i["a"]!!)) else i
            }
            val d = desde(o)
            val antes = poner(Preparar.conSueldo(JsonObject(o + ("items" to JsonArray(estimado))), Preparar.sueldoQueViene(o).first), d.copy(on = true, porMes = porMes))
            val nuevo = alEmpezar(LeDebo.acomodar(Periodo.iniciar(alCerrar(antes, hoy), hoy, 0.0, inicio, fin).estado, inicio))
            return repartir(Estado.desdeJson(nuevo), inicio)
        }

        /** Los doce meses del [anio]. Lo que viene se estima solo con lo que se separa (las sobras del día son un extra). */
        fun anio(o: JsonObject, hoy: String, anio: Int): List<Mes> {
            val S = Estado.desdeJson(o); val d = desde(o)
            val ahora = YearMonth.parse(S.start.take(7)); val hay = total(S, Nucleo.calcular(S, hoy), hoy)
            val terminan = cuotas(S).filter { it.alDique }
            val futuros = proyectar(d, hay, ahora, terminan, 24)
            return (1..12).map { n ->
                val ym = YearMonth.of(anio, n); val m = ym.toString()
                val libera = terminan.filter { it.libera == m }.joinToString(", ") { it.nombre }.ifEmpty { null }
                when {
                    ym < ahora -> Mes(m, d.cierres[m] ?: 0.0, 0.0, Tipo.PASADO)
                    ym == ahora -> Mes(m, hay, separado(S), Tipo.AHORA)
                    else -> futuros.firstOrNull { it.mes == m }?.copy(libera = libera) ?: Mes(m, 0.0, 0.0, Tipo.FUTURO)
                }
            }
        }

        private fun proyectar(d: Dique, hay: Double, ahora: YearMonth, terminan: List<Cuota>, meses: Int): List<Mes> {
            var junta = hay
            return (1..meses).map { k ->
                val ym = ahora.plusMonths(k.toLong())
                val entra = d.entra + terminan.filter { YearMonth.parse(it.libera) <= ym }.sumOf { it.monto }
                junta += entra
                Mes(ym.toString(), junta, entra, Tipo.FUTURO)
            }
        }

        /** El mes en que se llega al objetivo ("2027-11"). null = sin monto, ya llegó o falta demasiado (más de 20 años). */
        fun llega(o: JsonObject, hoy: String): String? {
            val d = desde(o); if (d.meta <= 0) return null
            val S = Estado.desdeJson(o); val hay = total(S, Nucleo.calcular(S, hoy), hoy)
            if (hay >= d.meta) return null
            return proyectar(d, hay, YearMonth.parse(S.start.take(7)), cuotas(S).filter { it.alDique }, 240).firstOrNull { it.total >= d.meta }?.mes
        }

        /** Cuántos días de ahorro cuesta sacar [monto]. */
        fun atrasa(d: Dique, monto: Double): Int = if (d.entra <= 0 || monto <= 0) 0 else Math.ceil(monto / d.entra * 30).toInt()

        /* ---------- Rubros ---------- */

        const val SIN_RUBRO = "Sin rubro"

        /** Lo gastado en el período por rubro, del más grande al más chico (los que tienen tope están siempre). */
        fun rubros(S: Estado, topes: Map<String, Double>): List<Rubro> {
            val g = S.spent.filter { it.cuentaEnDia && it.amt > 0 }.groupBy { it.cat?.takeIf { c -> c.isNotBlank() } ?: SIN_RUBRO }.mapValues { (_, l) -> l.sumOf { it.amt } }
            return (g.keys + topes.filterValues { it > 0 }.keys).distinct().map { Rubro(it, g[it] ?: 0.0, topes[it] ?: 0.0) }
                .sortedWith(compareByDescending<Rubro> { it.gastado }.thenBy { it.nombre })
        }

        private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
        /** "2027-06" → "junio" (con el año si no es [anio]). */
        fun nombreMes(m: String, anio: Int? = null): String { val y = YearMonth.parse(m.take(7)); return MESES[y.monthValue - 1] + if (anio != null && y.year != anio) " de ${y.year}" else "" }
    }
}
