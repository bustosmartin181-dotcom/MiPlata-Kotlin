package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate

/* 🛍️ Varias compras en cuotas de un mismo servicio (GOcuotas): cada compra es un gasto en cuotas común, así todo lo demás
   (avanzar la cuota, pagarla, avisar) ya funciona. Lo que las junta es "grupo"; "que" dice qué fue y "vence1" es el
   vencimiento de la cuota 1: las demás caen el mismo día de los meses siguientes, por "montoC" cada una. Si una sola cuota cambió
   (en GOcuotas se puede correr la fecha pagando un poco más), va aparte en "otra": {c, m, v}. */
object Compras {
    const val GOCUOTAS = "GOcuotas"
    const val GRUPO = "grupo"
    const val QUE = "que"
    const val VENCE1 = "vence1"
    private const val MONTO = "montoC"
    private const val OTRA = "otra"

    /** [proxima]: el número de la cuota que sigue sin pagar; [vence]: cuándo vence esa. */
    data class Compra(val grupo: String, val nombre: String, val que: String, val monto: Double, val proxima: Int, val total: Int, val vence: String, val indice: Int = -1,
                      /** Cómo son las demás cuotas, si la próxima es distinta: el monto (0 = igual) y el vencimiento de la 1 ("" = el mismo día). */
                      val montoDemas: Double = 0.0, val vence1: String = "") {
        val terminada: Boolean get() = proxima > total
        val faltan: Int get() = (total - proxima + 1).coerceAtLeast(0)
        val comun: Double get() = if (montoDemas > 0) montoDemas else monto
        val falta: Double get() = if (terminada) 0.0 else redondear2(monto + comun * (faltan - 1))
        fun venceCuota(n: Int): String = if (n != proxima && vence1.isNotEmpty()) LocalDate.parse(vence1).plusMonths((n - 1).toLong()).toString()
            else LocalDate.parse(vence).plusMonths((n - proxima).toLong()).toString()
        /** ¿La próxima es distinta de las demás? */
        val distinta: Boolean get() = !terminada && (comun != monto || (vence1.isNotEmpty() && LocalDate.parse(vence1).plusMonths((proxima - 1).toLong()).toString() != vence))
    }

    fun grupo(i: Item): String? = i.extra[GRUPO].texto()?.takeIf { it.isNotBlank() && (i.q?.total ?: 0) > 1 }
    /** Cuándo vence la cuota [n] de este gasto (null = no tiene fechas cargadas). */
    fun vence(i: Item, n: Int): LocalDate? = vence(i.extra, n)
    fun vence(i: JsonObject, n: Int): LocalDate? = runCatching { otra(i, n)?.get("v").texto()?.let(LocalDate::parse) ?: LocalDate.parse(i[VENCE1].texto()!!).plusMonths((n - 1).toLong()) }.getOrNull()
    private fun otra(i: JsonObject, n: Int) = (i[OTRA] as? JsonObject)?.takeIf { it["c"].num().toInt() == n }
    /** Cuánto es la cuota [n] (0 = no se sabe). */
    fun monto(i: JsonObject, n: Int): Double = otra(i, n)?.get("m").num().takeIf { it > 0 } ?: i[MONTO].num()
    /** "GOcuotas: Farmacia" o el nombre solo. */
    fun nombre(i: Item) = listOfNotNull(grupo(i), i.n.ifBlank { null }).joinToString(": ").ifEmpty { "Un gasto" }

    fun de(S: Estado): List<Compra> = S.items.withIndex().mapNotNull { (k, i) ->
        val g = grupo(i) ?: return@mapNotNull null; val q = i.q!!; val n = if (i.p) q.actual + 1 else q.actual
        Compra(g, i.n, i.extra[QUE].texto() ?: "", i.extra["prox"].num().takeIf { it > 0 && i.p } ?: i.a.takeIf { it > 0 } ?: i.extra["prox"].num(), n, q.total, vence(i, n)?.toString() ?: S.end, k, i.extra[MONTO].num(), i.extra[VENCE1].texto() ?: "")
    }.sortedWith(compareBy({ it.terminada }, { it.vence }, { it.nombre }))

    private fun items(o: JsonObject) = (o["items"] as? JsonArray).orEmpty()

    /** Agrega una compra o corrige la del lugar [k]. Si la próxima cuota vence antes del próximo cobro, sale de la plata de ahora;
        si no, del cobro que viene. */
    fun poner(o: JsonObject, k: Int?, c: Compra, hoy: String): JsonObject {
        val fin = o["end"].texto() ?: return o
        if (c.total < 2 || c.proxima !in 1..c.total || c.monto <= 0 || runCatching { LocalDate.parse(c.vence) }.isFailure) return o
        val viejo = k?.let { items(o).getOrNull(it) as? JsonObject }
        /* si en este período ya se pagó una cuota de esta compra, la que sigue sale del próximo cobro (el aviso llega igual, por su fecha) */
        val ahora = c.vence < fin && !(viejo != null && viejo["p"].verdadero() && viejo["a"].num() > 0)
        val l = items(o).toMutableList()
        val m = (viejo ?: JsonObject(mapOf("a" to num(0.0)))).toMutableMap()
        val estabaPaga = viejo == null || viejo["p"].verdadero()
        m["n"] = JsonPrimitive(c.nombre); m[GRUPO] = JsonPrimitive(c.grupo); m["f"] = JsonPrimitive(true); m["v"] = JsonPrimitive(false)
        if (c.que.isNotBlank()) m[QUE] = JsonPrimitive(c.que) else m.remove(QUE)
        if (c.distinta) { m[VENCE1] = JsonPrimitive(c.vence1.ifEmpty { c.venceCuota(1) })
            m[OTRA] = JsonObject(mapOf("c" to JsonPrimitive(c.proxima), "m" to num(c.monto), "v" to JsonPrimitive(c.vence))) }
        else { m[VENCE1] = JsonPrimitive(LocalDate.parse(c.vence).plusMonths((1 - c.proxima).toLong()).toString()); m.remove(OTRA) }
        m[MONTO] = num(c.comun)
        m["q"] = JsonObject(buildMap { (viejo?.get("q") as? JsonObject)?.get("compra")?.let { put("compra", it) }
            put("actual", JsonPrimitive(if (ahora) c.proxima else c.proxima - 1)); put("total", JsonPrimitive(c.total)) })
        m["p"] = JsonPrimitive(!ahora)
        if (!ahora) m["prox"] = num(c.monto) else if (c.proxima < c.total) m["prox"] = num(c.comun) else m.remove("prox")
        val lugar = if (viejo != null) k else l.size
        if (viejo != null) l[lugar] = JsonObject(m) else l += JsonObject(m)
        val con = JsonObject(o + ("items" to JsonArray(l)))
        return when {
            ahora -> Periodo.cambiarMonto(con, lugar, c.monto, hoy)
            estabaPaga -> con                                                     // lo que ya se pagó en este período no se toca
            else -> Periodo.cambiarMonto(con, lugar, 0.0, hoy)                     // estaba pendiente y pasó al cobro que viene
        }
    }

    /** Recién empezado el período: deja puesto cuánto es la cuota que sigue, por si no es igual a esta. */
    fun alEmpezar(o: JsonObject): JsonObject {
        if (items(o).none { (it as? JsonObject)?.containsKey(MONTO) == true }) return o
        return JsonObject(o + ("items" to JsonArray(items(o).map { e ->
            val i = e as? JsonObject ?: return@map e; val q = i["q"] as? JsonObject ?: return@map e; val n = q["actual"].num().toInt() + 1
            if (i[MONTO].num() <= 0 || n > q["total"].num().toInt()) e else JsonObject(i + ("prox" to num(monto(i, n)))) })))
    }

    /** La saca de la lista. Si en este período ya se pagó una cuota, esa plata sigue contada y se va sola con el próximo cobro. */
    fun quitar(o: JsonObject, k: Int): JsonObject {
        val i = items(o).getOrNull(k) as? JsonObject ?: return o
        val q = i["q"] as? JsonObject; val paga = i["p"].verdadero() && i["a"].num() > 0 && q != null
        val l = items(o).toMutableList()
        if (paga) l[k] = JsonObject(i - GRUPO - "prox" + ("q" to JsonObject(q!! + ("total" to (q["actual"] ?: JsonPrimitive(0)))))
            + ("f" to JsonPrimitive(false))) else l.removeAt(k)
        return JsonObject(o + ("items" to JsonArray(l)))
    }
}
