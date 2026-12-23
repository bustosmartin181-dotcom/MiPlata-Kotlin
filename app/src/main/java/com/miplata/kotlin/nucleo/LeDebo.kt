package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate

/* 🤝 "Le debo a Mariela": lo que ella pagó con su tarjeta en el viaje y hay que devolverle cuando le llega el resumen.
   Lo manda Mis vacaciones (por ProveedorVacaciones) y queda en crudo["leDebo"]. Cuando la fecha cae en el período de ahora,
   entra solo en "Pagar al cobrar" como un gasto más, así esa plata queda separada del día a día.
   Ese gasto lleva los ids de las deudas que junta en "leDebo": al marcarlo pagado, quedan devueltas. */
data class DeudaMia(
    val id: String, val viaje: String, val n: String, val monto: Double, val fecha: String, val vence: String,
    /** El día que se devolvió ("" = todavía se debe). */
    val devuelta: String = "",
    /** Se tocó "Quitar": no se debe más, y no vuelve a aparecer aunque Mis vacaciones la mande de nuevo. */
    val quitada: Boolean = false,
    /** Monto o fecha corregidos a mano acá: Mis vacaciones ya no los pisa. */
    val aMano: Boolean = false,
) {
    val pendiente: Boolean get() = devuelta.isEmpty() && !quitada

    fun aJson(): JsonObject = JsonObject(buildMap {
        put("id", JsonPrimitive(id)); put("vj", JsonPrimitive(viaje)); put("n", JsonPrimitive(n)); put("m", num(monto))
        put("f", JsonPrimitive(fecha)); put("ve", JsonPrimitive(vence))
        if (devuelta.isNotEmpty()) put("dv", JsonPrimitive(devuelta))
        if (quitada) put("x", JsonPrimitive(true))
        if (aMano) put("am", JsonPrimitive(true))
    })

    companion object {
        fun desde(o: JsonObject) = DeudaMia(o["id"].texto() ?: "", o["vj"].texto() ?: "", o["n"].texto() ?: "", o["m"].num(),
            o["f"].texto() ?: "", o["ve"].texto() ?: "", o["dv"].texto() ?: "", o["x"].verdadero(), o["am"].verdadero())
    }
}

object LeDebo {
    const val CLAVE = "leDebo"
    const val NOMBRE = "🤝 Devolverle a Mariela"
    /** Cuántos días antes avisa. */
    const val DIAS_ANTES = 3
    private const val IDS = "leDebo"
    private const val MONTO = "leDeboM"

    /** Cuándo devolver algo pagado con tarjeta el [fecha]: el 30 de ese mes (28 o 29 en febrero). Si ya pasó, el del mes que viene. */
    fun venceDe(fecha: String): String = runCatching {
        val d = LocalDate.parse(fecha)
        fun treinta(x: LocalDate) = x.withDayOfMonth(minOf(30, x.lengthOfMonth()))
        val este = treinta(d)
        (if (d.isAfter(este)) treinta(d.withDayOfMonth(1).plusMonths(1)) else este).toString()
    }.getOrDefault("")

    fun leer(o: JsonObject?): List<DeudaMia> = ((o?.get(CLAVE) as? JsonArray).orEmpty()).mapNotNull { (it as? JsonObject)?.let(DeudaMia::desde) }
        .filter { it.id.isNotEmpty() }
    fun pendientes(o: JsonObject?): List<DeudaMia> = leer(o).filter { it.pendiente }.sortedBy { it.vence }
    fun aJson(l: List<DeudaMia>): JsonArray = JsonArray(l.map { it.aJson() })
    fun deJson(t: String): List<DeudaMia> = runCatching { Json.parseToJsonElement(t) as? JsonArray }.getOrNull().orEmpty()
        .mapNotNull { (it as? JsonObject)?.let(DeudaMia::desde) }.filter { it.id.isNotEmpty() }

    /** Llega de Mis vacaciones la lista completa de lo que Mariela pagó en el viaje [viaje]. Lo nuevo se suma, lo que cambió se
        corrige y lo que ya no está se saca; lo devuelto, lo quitado y lo corregido a mano se respeta. */
    fun recibir(o: JsonObject, viaje: String, llegan: List<DeudaMia>): JsonObject {
        val antes = leer(o)
        val porId = llegan.associateBy { it.id }
        val quedan = antes.mapNotNull { a ->
            val b = porId[a.id]
            when {
                b == null -> a.takeIf { it.viaje != viaje || it.devuelta.isNotEmpty() }
                !a.pendiente -> a
                a.aMano -> a.copy(n = b.n, viaje = b.viaje)
                else -> b
            }
        }
        val nuevas = llegan.filter { l -> antes.none { it.id == l.id } }
        return poner(o, quedan + nuevas)
    }

    /** Guarda la lista y acomoda "Pagar al cobrar". Si no cambió nada, devuelve el mismo objeto. */
    private fun poner(o: JsonObject, l: List<DeudaMia>): JsonObject {
        val con = if (l == leer(o)) o else JsonObject(o + (CLAVE to aJson(l)))
        return acomodar(con)
    }

    fun corregir(o: JsonObject, id: String, monto: Double, vence: String): JsonObject =
        poner(o, leer(o).map { if (it.id == id) it.copy(monto = monto, vence = vence, aMano = true) else it })

    fun quitar(o: JsonObject, ids: Collection<String>): JsonObject =
        poner(o, leer(o).map { if (it.id in ids && it.pendiente) it.copy(quitada = true) else it })

    private fun idsDe(item: JsonObject): List<String> = (item[IDS] as? JsonArray).orEmpty().mapNotNull { it.texto() }
    /** Los ids de las deudas que junta este gasto (vacío = es un gasto común). */
    fun idsDelItem(item: JsonElement?): List<String> = (item as? JsonObject)?.let { idsDe(it) }.orEmpty()

    /** Deja en "Pagar al cobrar" UN gasto con lo que vence antes del próximo cobro (o con todo lo pendiente si [todo]). */
    fun acomodar(o: JsonObject, hoy: String = Fechas.hoy(), todo: Boolean = false): JsonObject {
        val items = (o["items"] as? JsonArray)?.toMutableList() ?: return o
        val inicio = o["start"].texto().orEmpty(); val fin = o["end"].texto().orEmpty()
        val tocan = pendientes(o).filter { it.monto > 0 && (todo || fin.isEmpty() || it.vence.isEmpty() || it.vence < fin) }
        val i = items.indexOfFirst { idsDelItem(it).isNotEmpty() && !(it as JsonObject)["p"].verdadero() }
        if (tocan.isEmpty()) {
            if (i < 0) return o
            items.removeAt(i)
            return JsonObject(o + ("items" to JsonArray(items)))
        }
        val total = redondear2(tocan.sumOf { it.monto })
        val ids = JsonArray(tocan.map { JsonPrimitive(it.id) })
        if (i >= 0) {
            val it = items[i] as JsonObject
            if (it[IDS] == ids && it[MONTO].num() == total) return o      // nada nuevo: si cambiaste el monto en la lista, queda el tuyo
            items[i] = JsonObject(it + mapOf(IDS to ids, MONTO to num(total), "a" to num(total)))
        } else items += JsonObject(buildMap {
            put("n", JsonPrimitive(NOMBRE)); put("a", num(total)); put("p", JsonPrimitive(false)); put("f", JsonPrimitive(false)); put("v", JsonPrimitive(false))
            /* a mitad del período se descuenta desde hoy: los días que ya pasaron no cambian */
            if (inicio.isNotEmpty() && fin.isNotEmpty() && Fechas.dia(hoy) > Fechas.dia(inicio))
                put("d", JsonPrimitive(Fechas.iso(minOf(Fechas.dia(hoy), Fechas.dia(fin) - 1))))
            put(IDS, ids); put(MONTO, num(total))
        })
        return JsonObject(o + ("items" to JsonArray(items)))
    }

    /** El gasto que las junta se marcó pagado (o pendiente de nuevo): sus deudas quedan devueltas (o se deben otra vez). */
    fun marcar(o: JsonObject, item: JsonElement?, pagado: Boolean, hoy: String = Fechas.hoy()): JsonObject {
        val ids = idsDelItem(item)
        if (ids.isEmpty()) return o
        return JsonObject(o + (CLAVE to aJson(leer(o).map { if (it.id in ids && !it.quitada) it.copy(devuelta = if (pagado) hoy else "") else it })))
    }

    /** Los días en que hay que avisar por [d]: unos días antes y el mismo día. */
    fun diasDeAviso(d: DeudaMia): List<String> = runCatching {
        listOf(Fechas.iso(Fechas.dia(d.vence) - DIAS_ANTES), d.vence) }.getOrDefault(emptyList())

    /** El próximo día de aviso desde [hoy]. [hoyPaso] = la hora de hoy ya pasó. null = nada que avisar. */
    fun proximoAviso(o: JsonObject?, hoy: String, hoyPaso: Boolean): String? = pendientes(o).flatMap { diasDeAviso(it) }
        .filter { if (hoyPaso) it > hoy else it >= hoy }.minOrNull()

    /** Lo que toca avisar [hoy]. */
    fun paraAvisar(o: JsonObject?, hoy: String): List<DeudaMia> = pendientes(o).filter { hoy in diasDeAviso(it) }
}
