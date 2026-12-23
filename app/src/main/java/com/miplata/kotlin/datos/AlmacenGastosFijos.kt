package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.num
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.nucleo.verdadero
import kotlinx.serialization.json.*

/* Gastos importantes del mes (ítems) y Mis planes: marcar pagado, agregar/quitar, cambiar montos, apartar plata.
   Salió de Almacen.kt sin cambios: las funciones públicas siguen en Almacen (con el mismo nombre) y llaman a estas. */
internal object AccionesGastosFijos {

    fun marcarPagado(a: Almacen, indice: Int, pagado: Boolean, medio: String?, monto: Double) = with(a) { cambiar(moverCuenta = false) {
        val items = (this["items"] as? JsonArray)?.toMutableList() ?: return@cambiar
        val o = items.getOrNull(indice) as? JsonObject ?: return@cambiar
        val m = o.toMutableMap()
        val mover = marcaDePago(m, pagado, medio, monto)
        items[indice] = JsonObject(m)
        this["items"] = JsonArray(items)
        moverPago(this, mover)
        com.miplata.kotlin.nucleo.LeDebo.marcar(JsonObject(this), o, pagado)[com.miplata.kotlin.nucleo.LeDebo.CLAVE]?.let { this[com.miplata.kotlin.nucleo.LeDebo.CLAVE] = it }
    } }

    fun cambiarItem(a: Almacen, k: Int, campos: Map<String, JsonElement?>) = with(a) { cambiarTodo { o ->
        val items = (o["items"] as? JsonArray)?.toMutableList() ?: return@cambiarTodo o
        val it = (items.getOrNull(k) as? JsonObject)?.toMutableMap() ?: return@cambiarTodo o
        campos.forEach { (c, v) -> if (v == null) it.remove(c) else it[c] = v }
        items[k] = JsonObject(it)
        JsonObject(o + ("items" to JsonArray(items)))
    } }

    fun cambiarMontoItem(a: Almacen, k: Int, monto: Double) = with(a) { cambiarTodo { sincronizarAparte(com.miplata.kotlin.nucleo.Periodo.cambiarMonto(it, k, monto, Fechas.hoy())) } }

    fun guardarPlan(a: Almacen, id: Long?, nombre: String, total: Double, meses: Int) = with(a) { if (id == null) cambiarPlanes { l ->
        l += JsonObject(mapOf("id" to JsonPrimitive(System.currentTimeMillis()), "n" to JsonPrimitive(nombre), "total" to num(total),
            "meses" to JsonPrimitive(meses.coerceIn(1, 24)), "activo" to JsonPrimitive(false), "hechas" to JsonPrimitive(0), "p" to JsonPrimitive(false)))
    } else cambiarPlan(id) {
        it["n"] = JsonPrimitive(nombre); it["total"] = num(total); it["meses"] = JsonPrimitive(meses.coerceIn(1, 24))
        if (total <= 0) { it["activo"] = JsonPrimitive(false); it.remove("desde"); it.remove("prox") }     // sin monto no se puede descontar
    } }

    fun apartarPlan(a: Almacen, id: Long, cuenta: String?, mover: Boolean) { with(a) {
        val o = crudo ?: return
        val p = Estado.desdeJson(o).planes.firstOrNull { it.id == id } ?: return
        val nueva = cuenta?.trim()?.takeIf { it.isNotEmpty() }
        cambiarTodo { x ->
            val l = (x["planes"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.toMutableList() ?: return@cambiarTodo x
            val i = l.indexOfFirst { it["id"].num().toLong() == id }
            if (i < 0) return@cambiarTodo x
            l[i] = JsonObject(if (nueva != null) l[i] + ("cta" to JsonPrimitive(nueva)) else l[i] - "cta")
            var y = JsonObject(x + ("planes" to JsonArray(l)))
            if (nueva != null) y = asegurarCuenta(y, nueva)
            if (mover && p.activo && !p.fin && !p.p && !p.cta.equals(nueva, ignoreCase = true)) y = moverEntre(y, p.cta, nueva, p.cuota)
            y
        }
    } }

    fun moverPlataPlan(a: Almacen, id: Long, aMercadoPago: Boolean) { with(a) {
        val p = estado?.planes?.firstOrNull { it.id == id } ?: return
        val cta = p.cta ?: return
        cambiarTodo { x -> if (aMercadoPago) moverEntre(x, cta, null, p.cuota) else moverEntre(asegurarCuenta(x, cta), null, cta, p.cuota) }
    } }

    fun borrarPlan(a: Almacen, id: Long) = with(a) { cambiarPlanes { l -> l.removeAll { it["id"].num().toLong() == id } } }

    fun activarPlan(a: Almacen, id: Long, on: Boolean) { with(a) {
        val o = crudo ?: return
        val hoy = Fechas.hoy(); val start = o["start"].texto() ?: hoy; val end = o["end"].texto() ?: hoy
        val desde = if (Fechas.dia(hoy) > Fechas.dia(start)) Fechas.iso(minOf(Fechas.dia(hoy), Fechas.dia(end) - 1)) else null
        cambiarPlan(id) { m ->
            m["activo"] = JsonPrimitive(on); m["p"] = JsonPrimitive(false); m.remove("pMed"); m.remove("pMonto"); m.remove("prox")
            if (on && desde != null) m["desde"] = JsonPrimitive(desde) else m.remove("desde")
        }
    } }

    fun planParaProximo(a: Almacen, id: Long, on: Boolean) = with(a) { cambiarPlan(id) { m ->
        if (on) { m["prox"] = JsonPrimitive(true); m["activo"] = JsonPrimitive(false); m.remove("desde") } else m.remove("prox")
    } }

    fun marcarPlanPagado(a: Almacen, id: Long, pagado: Boolean, medio: String?, monto: Double) = with(a) { cambiar(moverCuenta = false) {
        val l = (this["planes"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.toMutableList() ?: return@cambiar
        val i = l.indexOfFirst { it["id"].num().toLong() == id }
        if (i < 0) return@cambiar
        val m = l[i].toMutableMap()
        /* 💰 Plan con la plata guardada aparte: si lo pagás por transferencia, sale de esa cuenta (no de Mercado Pago) */
        val cta = m["cta"].texto()?.takeIf { it.isNotBlank() }
        val medioReal = if (pagado && cta != null && medio == MEDIO_MP) MEDIO_CUENTA + cta else medio
        val mover = marcaDePago(m, pagado, medioReal, monto)
        l[i] = JsonObject(m)
        this["planes"] = JsonArray(l)
        moverPago(this, mover)
    } }

    fun agregarItem(a: Almacen): Int { with(a) {
        var indice = 0
        cambiarTodo { o ->
            val items = (o["items"] as? JsonArray)?.toMutableList() ?: mutableListOf()
            val hoy = Fechas.hoy(); val start = o["start"]?.jsonPrimitive?.content ?: hoy; val end = o["end"]?.jsonPrimitive?.content ?: hoy
            val empezado = Fechas.dia(hoy) >= Fechas.dia(start)
            items += JsonObject(mapOf("n" to JsonPrimitive(""), "a" to JsonPrimitive(0), "p" to JsonPrimitive(false),
                "f" to JsonPrimitive(false), "v" to JsonPrimitive(false),
                "d" to JsonPrimitive(if (empezado) Fechas.iso(minOf(Fechas.dia(hoy), Fechas.dia(end) - 1)) else "")))
            indice = items.size - 1
            JsonObject(o + ("items" to JsonArray(items)))
        }
        return indice
    } }

    fun quitarItem(a: Almacen, k: Int) = with(a) { cambiarTodo { o ->
        val items = (o["items"] as? JsonArray)?.toMutableList() ?: return@cambiarTodo o
        val vac = (items.getOrNull(k) as? JsonObject)?.get("vac")?.num()?.toLong()
        val deudas = com.miplata.kotlin.nucleo.LeDebo.idsDelItem(items.getOrNull(k))
        if (k in items.indices) items.removeAt(k)
        var o2 = JsonObject(o + ("items" to JsonArray(items)))
        if (vac != null && o[com.miplata.kotlin.nucleo.Aguinaldo.CLAVE] != null) {   // borraste el gasto: la plata vuelve a su parte del aguinaldo
            val a = com.miplata.kotlin.nucleo.Aguinaldo.desde(o)
            o2 = JsonObject(o2 + (com.miplata.kotlin.nucleo.Aguinaldo.CLAVE to a.copy(usos = a.usos.filter { it.vac != vac }).aJson()))
        }
        /* 🤝 borraste "Devolverle a Mariela": esa deuda se quita (si no, volvería a aparecer sola) */
        if (deudas.isNotEmpty()) o2 = com.miplata.kotlin.nucleo.LeDebo.quitar(o2, deudas)
        sincronizarAparte(o2)
    } }

    /* ---------- 🤝 Le debo a Mariela ---------- */

    /** Lo que manda Mis vacaciones. true = algo cambió. */
    fun recibirDeudas(a: Almacen, viaje: String, llegan: List<com.miplata.kotlin.nucleo.DeudaMia>): Boolean = with(a) {
        val o = crudo ?: return false
        if (com.miplata.kotlin.nucleo.LeDebo.recibir(o, viaje, llegan) == o) return false
        cambiarTodo { com.miplata.kotlin.nucleo.LeDebo.recibir(it, viaje, llegan) }
        true
    }

    /** "Ya se lo devolví": queda pagado en "Pagar al cobrar" todo lo pendiente (aunque venciera más adelante). */
    fun devolverDeudas(a: Almacen, medio: String?, monto: Double) { with(a) {
        cambiarTodo { com.miplata.kotlin.nucleo.LeDebo.acomodar(it, todo = true) }
        val i = (crudo?.get("items") as? JsonArray).orEmpty().indexOfFirst {
            com.miplata.kotlin.nucleo.LeDebo.idsDelItem(it).isNotEmpty() && !(it as JsonObject)["p"].verdadero() }
        if (i >= 0) marcarPagado(a, i, true, medio, monto)
    } }
}
