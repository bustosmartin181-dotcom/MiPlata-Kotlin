package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.num
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.nucleo.verdadero
import kotlinx.serialization.json.*

/* "Mis cuentas": mover plata entre Mercado Pago, la Reserva, Efectivo y las cuentas propias.
   Salió de Almacen.kt sin cambios: las funciones públicas siguen en Almacen y llaman a estas. */

/** Cuánto movieron las cuentas los movimientos: (Mercado Pago, Efectivo).
    Gasto = sale plata, entrada = entra. Un aporte a una meta no mueve nada.
    Un gasto que ya te devolvieron: salió por donde lo pagaste ("med") y volvió por donde te pagaron ("cobMed");
    si es por el mismo lado (o es un dato viejo, sin esas marcas), se anula, como antes. */
internal fun efectoEnCuentas(o: JsonObject): Pair<Double, Double> {
    var mp = 0.0; var ef = 0.0
    (o["spent"] as? JsonArray)?.forEach { e ->
        val x = e as? JsonObject ?: return@forEach
        if (x["meta"].verdadero()) return@forEach
        val amt = x["amt"].num()
        val pagoEf = x["med"].texto() == MEDIO_EFECTIVO
        if (pagoEf) ef -= amt else mp -= amt
        if (x["dev"].num().toInt() == 2) {
            val cobroEf = (x["cobMed"].texto() ?: x["med"].texto()) == MEDIO_EFECTIVO
            if (cobroEf) ef += amt else mp += amt
        }
    }
    return mp to ef
}

/** Mueve plata entre las cuentas cargadas: positivo = de Mercado Pago a la Reserva; negativo = de la Reserva a Mercado Pago.
    La reserva es la cuenta cuyo nombre dice "reserva"; Mercado Pago, la que dice "mercado" (o la primera tildada que no sea la reserva).
    Si no hay las dos cuentas cargadas, no toca nada. */
internal fun moverEnCuentas(o: JsonObject, monto: Double): JsonObject {
    val l = cuentasDe(o) ?: return o
    val (iMp, iRes) = indicesCuentas(l)
    if (iRes < 0 || iMp < 0) return o
    sumarEn(l, iRes, monto); sumarEn(l, iMp, -monto)
    return JsonObject(o + ("cuentas" to JsonArray(l)))
}

/** Suma (o resta) a la cuenta que se llama `nombre`; si no existe, la crea destildada (plata aparte). Sin cuentas cargadas, no toca nada. */
internal fun sumarACuenta(o: JsonObject, nombre: String, monto: Double): JsonObject {
    val o2 = asegurarCuenta(o, nombre)
    val l = cuentasDe(o2) ?: return o
    val i = l.indexOfFirst { (it["n"].texto() ?: "").trim().equals(nombre.trim(), ignoreCase = true) }
    if (i < 0) return o
    sumarEn(l, i, monto)
    return JsonObject(o2 + ("cuentas" to JsonArray(l)))
}
/** Crea la cuenta `nombre` en Mis cuentas (destildada, saldo 0) si todavía no está. Sin cuentas cargadas, no hace nada. */
internal fun asegurarCuenta(o: JsonObject, nombre: String): JsonObject {
    val l = cuentasDe(o) ?: return o
    if (l.any { (it["n"].texto() ?: "").trim().equals(nombre.trim(), ignoreCase = true) }) return o
    l += JsonObject(mapOf("n" to JsonPrimitive(nombre.trim()), "m" to num(0.0), "x" to JsonPrimitive(true)))
    return JsonObject(o + ("cuentas" to JsonArray(l)))
}
/** Pasa `monto` de una cuenta a otra en Mis cuentas (null = Mercado Pago). */
internal fun moverEntre(o: JsonObject, desde: String?, hacia: String?, monto: Double): JsonObject {
    if (monto < 0.005) return o
    val a = if (desde == null) sumarAMercadoPago(o, -monto) else sumarACuenta(o, desde, -monto)
    return if (hacia == null) sumarAMercadoPago(a, monto) else sumarACuenta(a, hacia, monto)
}

/** Suma (o resta, si es negativo) al saldo de Mercado Pago en Mis cuentas. Si no hay cuenta cargada, no toca nada. */
internal fun sumarAMercadoPago(o: JsonObject, monto: Double): JsonObject {
    val l = cuentasDe(o) ?: return o
    val iMp = indicesCuentas(l).first
    if (iMp < 0) return o
    sumarEn(l, iMp, monto)
    return JsonObject(o + ("cuentas" to JsonArray(l)))
}

/** Suma (o resta) a la cuenta "Efectivo" de Mis cuentas. Si tenés cuentas cargadas pero ninguna de efectivo,
    la crea (así la plata en la billetera no se mezcla con Mercado Pago). Sin cuentas cargadas, no toca nada. */
internal fun sumarAEfectivo(o: JsonObject, monto: Double): JsonObject {
    val l = cuentasDe(o) ?: return o
    val i = indiceEfectivo(l)
    if (i >= 0) sumarEn(l, i, monto)
    else l += JsonObject(mapOf("n" to JsonPrimitive("Efectivo"), "m" to num(com.miplata.kotlin.nucleo.redondear2(monto))))
    return JsonObject(o + ("cuentas" to JsonArray(l)))
}

private fun indiceEfectivo(l: List<JsonObject>) = l.indexOfFirst { (it["n"].texto() ?: "").lowercase().contains("efectivo") }

internal fun cuentasDe(o: JsonObject) =
    (o["cuentas"] as? JsonArray)?.map { it as? JsonObject ?: JsonObject(emptyMap()) }?.toMutableList()?.takeIf { it.isNotEmpty() }

/** (Mercado Pago, Reserva): la reserva es la que dice "reserva"; Mercado Pago, la que dice "mercado" (o la primera tildada que no sea la reserva). -1 si no está. */
internal fun indicesCuentas(l: List<JsonObject>): Pair<Int, Int> {
    fun nombre(c: JsonObject) = (c["n"].texto() ?: "").lowercase()
    val iRes = l.indexOfFirst { nombre(it).contains("reserva") }
    val iMp = l.indices.firstOrNull { it != iRes && nombre(l[it]).contains("mercado") }
        ?: l.indices.firstOrNull { it != iRes && !l[it]["x"].verdadero() && !(l[it]["n"].texto() ?: "").lowercase().contains("efectivo") } ?: -1
    return iMp to iRes
}

internal fun sumarEn(l: MutableList<JsonObject>, i: Int, v: Double) {
    l[i] = JsonObject(l[i] + ("m" to num(com.miplata.kotlin.nucleo.redondear2(l[i]["m"].num() + v))))
}

/** Rendimientos que calcula la app hoy: (de la plata disponible → Mercado Pago, del fondo → Reserva). */
private fun rendimientosDe(o: JsonObject, hoy: String): Pair<Double, Double> = runCatching {
    val c = com.miplata.kotlin.nucleo.Nucleo.calcular(Estado.desdeJson(o), hoy)
    c.rendDisp to (if (c.fondo.activo && c.fondo.rendEnMP) c.fondo.rend else 0.0)
}.getOrDefault(0.0 to 0.0)

/* Se guarda también el inicio del período ("s"), para saber de verdad cuándo empieza uno nuevo */
private fun marcaRend(r: Pair<Double, Double>, inicio: String?) =
    JsonObject(buildMap { put("d", num(r.first)); put("f", num(r.second)); if (!inicio.isNullOrEmpty()) put("s", JsonPrimitive(inicio)) })

/** Lo que hace Almacen con Mis cuentas (Almacen tiene las funciones públicas con el mismo nombre). */
internal object AccionesCuentas {
    fun fijarPasado(a: Almacen, total: Double) = a.cambiarTodo { o ->
        val nuevo = Math.max(0.0, com.miplata.kotlin.nucleo.redondear2(total))
        moverEnCuentas(JsonObject(o + ("resPasado" to num(nuevo))), nuevo - o["resPasado"].num())
    }

    fun guardarCuentas(a: Almacen, l: List<Almacen.CuentaEditable>) = a.cambiarTodo { o ->
        val cuentas = JsonArray(l.map { c ->
            JsonObject(buildMap { put("n", JsonPrimitive(c.n)); put("m", com.miplata.kotlin.nucleo.num(c.m)); if (!c.cuenta) put("x", JsonPrimitive(true)) })
        })
        /* Los saldos que cargás ya traen los rendimientos reales: desde acá se cuentan los nuevos */
        val r = rendimientosDe(o, Fechas.hoy())
        JsonObject(o + mapOf("cuentas" to cuentas, "rendCta" to marcaRend(r, o["start"].texto())))
    }

    fun aplicarRendimientos(a: Almacen, hoy: String): Boolean {
        val o = a.crudo ?: return false
        val l = cuentasDe(o) ?: return false
        val r = rendimientosDe(o, hoy)
        val previo = o["rendCta"] as? JsonObject
        /* La primera vez se toma lo de ayer como punto de partida (los saldos son de ayer o de antes) */
        val base = if (previo != null) previo["d"].num() to previo["f"].num() else rendimientosDe(o, Fechas.iso(Fechas.dia(hoy) - 1))
        /* Período nuevo: los rendimientos de la app vuelven a empezar de cero.
           Antes se adivinaba "período nuevo" si el estimado bajaba, pero el estimado también baja cuando sacás del fondo
           o pagás algo: entonces se sumaba de nuevo TODO el rendimiento a Mis cuentas. Ahora se compara el inicio del período. */
        val inicio = o["start"].texto() ?: ""
        val inicioPrevio = previo?.get("s").texto()
        val periodoNuevo = if (inicioPrevio != null) inicioPrevio != inicio
            else (r.first + 0.01 < base.first && r.first < base.first * 0.5) || (r.second + 0.01 < base.second && r.second < base.second * 0.5)
        val dd = r.first - (if (periodoNuevo) 0.0 else base.first)
        val df = r.second - (if (periodoNuevo) 0.0 else base.second)
        if (Math.abs(dd) < 0.01 && Math.abs(df) < 0.01) {
            if (previo == null || previo["s"] == null) a.cambiarTodo { JsonObject(it + ("rendCta" to marcaRend(r, o["start"].texto()))) }
            return false
        }
        val (iMp, iRes) = indicesCuentas(l)
        if (iMp >= 0) sumarEn(l, iMp, dd)
        if (iRes >= 0) sumarEn(l, iRes, df) else if (iMp >= 0) sumarEn(l, iMp, df)
        a.cambiarTodo { JsonObject(it + mapOf("cuentas" to JsonArray(l), "rendCta" to marcaRend(r, o["start"].texto()))) }
        return true
    }
}
