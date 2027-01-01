package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 📋 "Preparar el mes que viene": los gastos del próximo cobro ya vienen puestos con lo último que se pagó.
   Solo se confirma, se corrige un monto o se destilda lo que ese mes no va. Se puede hacer antes de cobrar:
   las marcas quedan en cada gasto (prox = monto nuevo, noVa = este mes no) y Periodo.iniciar las usa al empezar. */
object Preparar {
    const val CLAVE = "preparado"
    private const val NO_VA = "noVa"
    /** Marca "a confirmar": el monto puede haber cambiado y todavía no se averiguó. */
    const val DUDA = "duda"
    /** Con tantos días sin anotar, lo que dice la app para hoy ya no es real. */
    const val SIN_ANOTAR = 4

    data class Fila(val indice: Int, val nombre: String, val monto: Double, val va: Boolean, val seRepite: Boolean, val detalle: String = "",
                    val duda: Boolean = false, val pagado: Boolean = false)
    /** Un gasto que se agrega desde la lista. */
    const val NUEVO = -1
    /** Los anotados para pagar una sola vez en el próximo cobro: el primero es -10, el segundo -11… */
    private const val UNA_VEZ = -10

    private fun items(o: JsonObject) = (o["items"] as? JsonArray).orEmpty()
    private fun cuota(i: JsonObject): Pair<Int, Int>? = (i["q"] as? JsonObject)?.let { it["actual"].num().toInt() to it["total"].num().toInt() }?.takeIf { it.second > 1 }
    private fun suba(i: JsonObject, mes: String): Double? = ((i["ipc"] as? JsonObject)?.get("pend") as? JsonObject)
        ?.takeIf { mes >= (it["desde"].texto() ?: "9999") }?.get("monto")?.num()?.takeIf { it > 0 }

    /** Lo que se paga al empezar el período que viene, con el monto ya puesto. Lo que era de una sola vez aparece destildado. */
    fun filas(o: JsonObject): List<Fila> {
        val mes = (o["end"].texto() ?: Fechas.hoy()).take(7)
        return items(o).mapIndexedNotNull { k, e ->
            val i = e as? JsonObject ?: return@mapIndexedNotNull null
            if (i["dique"].verdadero() || LeDebo.idsDelItem(i).isNotEmpty() || i["vac"] != null) return@mapIndexedNotNull null
            val q = cuota(i)
            if (q != null && q.first >= q.second) return@mapIndexedNotNull null
            val repite = q != null || (i["f"] as? JsonPrimitive)?.booleanOrNull != false
            val noVa = i[NO_VA].num()
            val sube = suba(i, mes)
            val monto = listOfNotNull(noVa, i["prox"].num(), sube, i["a"].num()).firstOrNull { it > 0 } ?: 0.0
            if (!repite && monto <= 0) return@mapIndexedNotNull null
            Fila(k, i["n"].texto()?.ifBlank { null } ?: "Gasto", monto, repite && i[NO_VA] == null, repite, when {
                q != null -> "cuota ${q.first + 1} de ${q.second}"
                !repite -> "el mes pasado fue una sola vez"
                sube != null -> "con el aumento por inflación"
                i["v"].verdadero() -> "cambia cada mes: revisá el monto"
                else -> ""
            }.let { t -> grupoDe(i, q?.let { it.first + 1 }, t) }, i[DUDA].verdadero())
        } + (o["proximos"] as? JsonArray).orEmpty().mapIndexedNotNull { k, e -> (e as? JsonObject)?.let { Fila(UNA_VEZ - k, it["n"].texto()?.ifBlank { null } ?: "Gasto", it["a"].num(), true, false, "solo este mes") } }
    }
    /** "GOcuotas, cuota 2 de 3, vence el 8/1" */
    private fun grupoDe(i: JsonObject, n: Int?, t: String): String {
        val g = i[Compras.GRUPO].texto() ?: return t
        val v = n?.let { Compras.vence(i, it) }
        return listOfNotNull(g, t, v?.let { "vence el ${it.dayOfMonth}/${it.monthValue}" }).joinToString(", ")
    }

    /** Los gastos del período que está corriendo, para corregirlos cuando haga falta. */
    fun filasDeAhora(o: JsonObject): List<Fila> = items(o).mapIndexedNotNull { k, e ->
        val i = e as? JsonObject ?: return@mapIndexedNotNull null
        if (i["dique"].verdadero() || LeDebo.idsDelItem(i).isNotEmpty() || i["vac"] != null) return@mapIndexedNotNull null
        val q = cuota(i); val a = i["a"].num(); val prox = i["prox"].num(); val va = a > 0 || prox <= 0
        Fila(k, i["n"].texto()?.ifBlank { null } ?: "Gasto", if (a > 0) a else prox, va, q != null || (i["f"] as? JsonPrimitive)?.booleanOrNull != false,
            listOfNotNull(q?.let { grupoDe(i, it.first, "cuota ${it.first} de ${it.second}") }, if (!va) "este mes no va" else if (i["p"].verdadero()) "pagado" else "falta pagar").joinToString(", "),
            i[DUDA].verdadero(), va && i["p"].verdadero())
    }

    /** Corrige los gastos del período que está corriendo: la diferencia se reparte sola desde [hoy] en los días que quedan. */
    fun corregir(o: JsonObject, filas: List<Fila>, hoy: String): JsonObject {
        val antes = filasDeAhora(o).associateBy { it.indice }
        var r = o
        fun tocar(k: Int, f: (MutableMap<String, JsonElement>) -> Unit) {
            val l = items(r).toMutableList(); val m = (l[k] as JsonObject).toMutableMap(); f(m); l[k] = JsonObject(m); r = JsonObject(r + ("items" to JsonArray(l))) }
        filas.forEach { f ->
            if (f.indice == NUEVO) {
                if (f.monto <= 0) return@forEach
                r = JsonObject(r + ("items" to JsonArray(items(r) + nuevo(f, 0.0, false))))
                r = Periodo.cambiarMonto(r, items(r).size - 1, f.monto, hoy); return@forEach
            }
            val v = antes[f.indice] ?: return@forEach
            when {
                f.va && (!v.va || f.monto != v.monto) -> { r = Periodo.cambiarMonto(r, f.indice, f.monto, hoy)
                    if (!v.va) tocar(f.indice) { it.remove("prox"); it["p"] = JsonPrimitive(false) } }
                !f.va && v.va -> { r = Periodo.cambiarMonto(r, f.indice, 0.0, hoy)
                    tocar(f.indice) { it["p"] = JsonPrimitive(true); if (f.seRepite) it["prox"] = num(f.monto) } }
                !f.va && f.monto != v.monto -> tocar(f.indice) { it["prox"] = num(f.monto) }
            }
            if (f.duda != v.duda) tocar(f.indice) { if (f.duda) it[DUDA] = JsonPrimitive(true) else it.remove(DUDA) }
        }
        return r
    }
    private fun nuevo(f: Fila, a: Double, pagado: Boolean) = JsonObject(buildMap {
        put("n", JsonPrimitive(f.nombre)); put("a", num(a)); put("p", JsonPrimitive(pagado)); put("f", JsonPrimitive(f.seRepite)); put("v", JsonPrimitive(false))
        if (f.duda) put(DUDA, JsonPrimitive(true)) })

    /** Los gastos marcados "a confirmar" que van este período. */
    fun dudas(S: Estado): List<Item> = S.items.filter { it.extra[DUDA].verdadero() && !Dique.esDelDique(it) }

    /** Guarda lo elegido para el cobro que viene. No cambia nada del período que está corriendo. */
    fun guardar(o: JsonObject, filas: List<Fila>, sueldo: Double = 0.0): JsonObject {
        val mes = (o["end"].texto() ?: Fechas.hoy()).take(7)
        val porIndice = filas.associateBy { it.indice }
        val l = items(o).mapIndexed { k, e ->
            val f = porIndice[k] ?: return@mapIndexed e
            val m = (e as? JsonObject ?: return@mapIndexed e).toMutableMap()
            when {
                f.va -> {
                    m.remove(NO_VA); m["prox"] = num(f.monto)
                    if (!f.seRepite) { m["f"] = JsonPrimitive(true); m["v"] = JsonPrimitive(false) }
                    val ipc = m["ipc"] as? JsonObject; val pend = ipc?.get("pend") as? JsonObject
                    if (ipc != null && pend != null && suba(e, mes) != null && pend["monto"].num() != f.monto)
                        m["ipc"] = JsonObject(ipc + ("pend" to JsonObject(pend + ("monto" to num(f.monto)))))
                }
                f.seRepite -> { m[NO_VA] = num(f.monto); m.remove("prox") }
            }
            if (f.duda) m[DUDA] = JsonPrimitive(true) else m.remove(DUDA)
            JsonObject(m)
        }
        /* lo agregado: si se repite es un gasto más (hoy en cero, desde el cobro con su monto); si no, va a "una sola vez" */
        val agregados = filas.filter { it.indice == NUEVO && it.va && it.monto > 0 }
        val mas = agregados.filter { it.seRepite }.map { f -> JsonObject(nuevo(f, 0.0, true) + ("prox" to num(f.monto))) }
        val unaVez = (o["proximos"] as? JsonArray).orEmpty().mapIndexedNotNull { k, e -> val f = porIndice[UNA_VEZ - k]
            if (f == null) e else if (!f.va || f.monto <= 0) null else JsonObject((e as JsonObject) + ("a" to num(f.monto))) } + agregados.filter { !it.seRepite }.map { JsonObject(mapOf("n" to JsonPrimitive(it.nombre), "a" to num(it.monto))) }
        return JsonObject(o + mapOf("items" to JsonArray(l + mas), "proximos" to JsonArray(unaVez), CLAVE to JsonObject(mapOf("para" to (o["end"] ?: JsonNull), "s" to num(sueldo)))))
    }

    /** Recién empezado el período: lo que este mes no va queda en cero, pero vuelve solo al mes siguiente con su monto. */
    fun alEmpezar(o: JsonObject): JsonObject {
        if (o[CLAVE] == null && items(o).none { (it as? JsonObject)?.containsKey(NO_VA) == true }) return o
        val l = items(o).map { e ->
            val i = e as? JsonObject ?: return@map e
            val monto = i[NO_VA] ?: return@map e
            JsonObject(i - NO_VA + mapOf("a" to num(0.0), "p" to JsonPrimitive(true), "prox" to monto))
        }
        return JsonObject(o - CLAVE + ("items" to JsonArray(l)))
    }

    /** ¿Ya está preparado el cobro que viene? */
    fun listo(o: JsonObject): Boolean = (o[CLAVE] as? JsonObject)?.get("para").texto().let { it != null && it == o["end"].texto() }
    /** El sueldo que se puso al prepararlo (0 = no se puso). */
    fun sueldo(o: JsonObject): Double = if (listo(o)) (o[CLAVE] as JsonObject)["s"].num() else 0.0

    /** Lo que se calcula que va a entrar según "Mi sueldo" (con las vacaciones y los días marcados), en el peor caso. 0 = no hay con qué calcularlo. */
    fun estimado(o: JsonObject): Double = runCatching {
        val s = MiSueldo.desde(o); val mes = java.time.YearMonth.parse(o["end"].texto()!!.take(7)).minusMonths(1).toString()
        if (o["miSueldo"] !is JsonObject || s.dias.keys.none { it.startsWith(mes) }) 0.0 else s.estimar(mes).netoParaPlanear
    }.getOrDefault(0.0)
    /** El sueldo del cobro que viene: el que se puso, el estimado o el mismo de ahora. El segundo valor dice si es una estimación. */
    fun sueldoQueViene(o: JsonObject): Pair<Double, Boolean> {
        sueldo(o).let { if (it > 0) return it to false }
        estimado(o).let { if (it > 0) return it to true }
        val ing = (o["ingresos"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        return (ing.firstOrNull { it["cat"].texto().equals("Sueldo", true) }?.get("a")?.num() ?: o["sueldo"].num()) to true
    }

    /** Cambia solo el sueldo entre los ingresos (los demás quedan). */
    fun conSueldo(o: JsonObject, sueldo: Double): JsonObject {
        if (sueldo <= 0) return o
        val ing = (o["ingresos"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.toMutableList()
        val nuevo = JsonObject(mapOf("cat" to JsonPrimitive("Sueldo"), "a" to num(sueldo)))
        val i = ing.indexOfFirst { it["cat"].texto().equals("Sueldo", true) }
        if (i >= 0) ing[i] = nuevo else ing.add(0, nuevo)
        return JsonObject(o + mapOf("ingresos" to JsonArray(ing), "sueldo" to num(ing.sumOf { it["a"].num() })))
    }

    /** Hace cuántos días que no se anota nada (ni se puso al día con "Empezar de hoy"). */
    fun diasSinAnotar(S: Estado, hoy: String): Int {
        val arranques = (S.crudo["ajustes"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.filter { it["arr"].verdadero() }.mapNotNull { it["date"].texto() }
        val ultimo = (S.spent.filter { !it.esMeta && it.date.isNotEmpty() && it.date <= hoy }.map { it.date } + arranques + S.start).filter { it.isNotEmpty() && it <= hoy }.maxOrNull() ?: return 0
        return (Fechas.dia(hoy) - Fechas.dia(ultimo)).toInt()
    }
}
