package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.num
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.nucleo.verdadero
import kotlinx.serialization.json.*

/* Fondo de ahorro, reserva, recomposiciones, tasa de rendimiento, objetivo por día y metas.
   Salió de Almacen.kt sin cambios: las funciones públicas siguen en Almacen (con el mismo nombre) y llaman a estas. */
internal object AccionesFondo {

    fun usarFondo(a: Almacen, monto: Double, nota: String, para: String) = with(a) { cambiarTodo { o ->
        val l = lista(o, "fondoUsos")
        /* la plata sale de la reserva y vuelve a Mercado Pago: también baja lo "ya pasado a la reserva" (se guarda cuánto, para poder deshacerlo) */
        val pasado = o["resPasado"].num()
        val baja = Math.min(monto, Math.max(0.0, pasado))
        l += JsonObject(mapOf("id" to JsonPrimitive(nuevoId(o)), "date" to JsonPrimitive(Fechas.hoy()),
            "amt" to com.miplata.kotlin.nucleo.num(monto), "note" to JsonPrimitive(nota), "para" to JsonPrimitive(if (para == "cubre" || para == "reparte") para else "hoy"),
            "resBaja" to com.miplata.kotlin.nucleo.num(baja)))
        moverEnCuentas(JsonObject(o + mapOf("fondoUsos" to JsonArray(l),
            "resPasado" to com.miplata.kotlin.nucleo.num(com.miplata.kotlin.nucleo.redondear2(pasado - baja)))), -monto)
    } }

    fun quitarUsoFondo(a: Almacen, i: Int) = with(a) { cambiarTodo { o -> val l = lista(o, "fondoUsos")
        if (i !in l.indices) return@cambiarTodo o
        val uso = l.removeAt(i) as? JsonObject
        val monto = uso?.get("amt").num()
        val nuevo = JsonObject(o + mapOf("fondoUsos" to JsonArray(l),                   // se deshace: vuelve a la reserva
            "resPasado" to com.miplata.kotlin.nucleo.num(com.miplata.kotlin.nucleo.redondear2(o["resPasado"].num() + uso?.get("resBaja").num()))))
        /* Si la plata nunca salió de Mercado Pago ("Lo dejo en disponible"), tampoco hay que devolverla a la Reserva */
        if (uso?.get("sinMover").verdadero()) nuevo else moverEnCuentas(nuevo, monto)
    } }

    fun dejarEnDisponible(a: Almacen, monto: Double) = with(a) { cambiarTodo { o ->
        if (monto <= 0) return@cambiarTodo o
        val l = lista(o, "fondoUsos")
        l += JsonObject(mapOf("id" to JsonPrimitive(nuevoId(o)), "date" to JsonPrimitive(Fechas.hoy()),
            "amt" to com.miplata.kotlin.nucleo.num(monto), "note" to JsonPrimitive("Dejado en disponible de Mercado Pago"),
            "para" to JsonPrimitive("reparte"), "resBaja" to com.miplata.kotlin.nucleo.num(0.0), "sinMover" to JsonPrimitive(true)))
        JsonObject(o + ("fondoUsos" to JsonArray(l)))
    } }

    fun sumarPasado(a: Almacen, monto: Double) = a.cambiarTodo { o ->
        moverEnCuentas(JsonObject(o + ("resPasado" to com.miplata.kotlin.nucleo.num(com.miplata.kotlin.nucleo.redondear2(o["resPasado"].num() + monto)))), monto)
    }

    fun agregarRecomposicion(a: Almacen, monto: Double) = with(a) { cambiarTodo { o ->
        val l = lista(o, "ajustes"); val hoy = Fechas.hoy()
        l += JsonObject(mapOf("id" to JsonPrimitive(nuevoId(o)), "date" to JsonPrimitive(hoy), "desde" to JsonPrimitive(Fechas.manana(hoy)),
            "amt" to com.miplata.kotlin.nucleo.num(com.miplata.kotlin.nucleo.redondear2(monto)), "note" to JsonPrimitive("Recomposición")))
        JsonObject(o + ("ajustes" to JsonArray(l)))
    } }

    fun quitarRecomposicion(a: Almacen, i: Int) = with(a) { cambiarTodo { o -> val l = lista(o, "ajustes")
        val quitado = if (i in l.indices) l.removeAt(i) as? JsonObject else null
        val sinEl = JsonObject(o + ("ajustes" to JsonArray(l)))
        /* si era plata que entró a Mercado Pago (repartida), también sale de Mis cuentas */
        if (quitado != null && quitado["mp"].verdadero()) sumarAMercadoPago(sinEl, -quitado["amt"].num()) else sinEl
    } }

    fun entradaRepartida(a: Almacen, monto: Double, nota: String, fecha: String): Long = with(a) {
        var id = 0L
        cambiarTodo { o ->
            val l = lista(o, "ajustes"); val hoy = Fechas.hoy(); id = nuevoId(o)
            l += JsonObject(mapOf("id" to JsonPrimitive(id), "date" to JsonPrimitive(fecha), "desde" to JsonPrimitive(hoy),
                "amt" to com.miplata.kotlin.nucleo.num(com.miplata.kotlin.nucleo.redondear2(monto)), "note" to JsonPrimitive(nota), "mp" to JsonPrimitive(true)))
            sumarAMercadoPago(JsonObject(o + ("ajustes" to JsonArray(l))), monto)
        }
        id
    }

    fun cambiarTasa(a: Almacen, nueva: Double, auto: Boolean?) = with(a) { cambiarTodo { o ->
        val vieja = o["rendTasa"].num(); val hoy = Fechas.hoy()
        val l = lista(o, "rendTasas").mapNotNull { it as? JsonObject }.toMutableList()
        val iHoy = l.indexOfFirst { it["d"].texto() == hoy }
        if (iHoy >= 0) l[iHoy] = JsonObject(l[iHoy] + ("t" to num(nueva)))
        else if (Math.abs(nueva - vieja) >= 0.001) l += JsonObject(mapOf("d" to JsonPrimitive(hoy), "t" to num(nueva), "a" to num(vieja)))
        JsonObject(o + mapOf("rendTasa" to num(nueva), "rendTasas" to JsonArray(l.takeLast(90))) +
            (if (auto != null) mapOf("rendTasaAuto" to JsonPrimitive(auto)) else emptyMap()))
    } }

    fun activarFondo(a: Almacen, on: Boolean) = a.cambiarTodo { o ->
        JsonObject(o + mapOf("modoFondo" to JsonPrimitive(on)) + (if (on) mapOf("fondoDesde" to JsonPrimitive(Fechas.hoy())) else emptyMap()))
    }
    fun sobraSeReparte(a: Almacen, dia: Int) = a.cambiarTodo { o -> JsonObject(o + ("sobraReparteDia" to JsonPrimitive(if (dia == Estado.REPARTE_TODO) dia else dia.coerceIn(0, 31)))) }
    fun activarRendFondo(a: Almacen, on: Boolean) = a.cambiarTodo { o ->
        var m = o + ("rendOn" to JsonPrimitive(on))
        if (on) { m = m + mapOf("rendDesde" to JsonPrimitive(Fechas.hoy()), "rendPrev" to JsonPrimitive(0)); if (o["rendTasa"].num() == 0.0) m = m + ("rendTasa" to JsonPrimitive(19)) }
        JsonObject(m)
    }
    fun activarRendDisp(a: Almacen, on: Boolean) = a.cambiarTodo { o ->
        var m = o + ("rendDispOn" to JsonPrimitive(on))
        if (on) { m = m + ("rendDispDesde" to JsonPrimitive(Fechas.hoy())); if (o["rendTasa"].num() == 0.0) m = m + ("rendTasa" to JsonPrimitive(19)) }
        JsonObject(m)
    }

    /* ---- Objetivo por día y recalibrar (igual que aplicarObjetivo / recalibrar) ---- */
    fun aplicarObjetivo(a: Almacen, valor: Double) = a.cambiarTodo { o ->
        val n = Math.max(0.0, Math.round(valor).toDouble()); val hoy = Fechas.hoy()
        val e = Estado.desdeJson(o); val c = com.miplata.kotlin.nucleo.Nucleo.calcular(e, hoy)
        if (n > 0 && n == e.objetivo && e.recal?.obj == true) return@cambiarTodo o
        val m = o.toMutableMap(); m["objetivo"] = num(n)
        if (n > 0) { m["objetivoDesde"] = JsonPrimitive(hoy)
            m["recal"] = JsonObject(mapOf("day" to JsonPrimitive(c.hoyIdx), "base" to num(n), "obj" to JsonPrimitive(true))) }
        else { m["objetivoDesde"] = JsonPrimitive(""); if (e.recal?.obj == true) m["recal"] = JsonNull }
        JsonObject(m)
    }
    fun recalibrar(a: Almacen) = a.cambiarTodo { o ->
        val c = com.miplata.kotlin.nucleo.Nucleo.calcular(Estado.desdeJson(o), Fechas.hoy())
        JsonObject(o + mapOf("objetivo" to JsonPrimitive(0), "objetivoDesde" to JsonPrimitive(""),
            "recal" to JsonObject(mapOf("day" to JsonPrimitive(c.hoyIdx), "base" to num((c.disp - c.gastadoAntesDeHoy) / c.faltan)))))
    }
    fun quitarRecalibracion(a: Almacen) = a.cambiarTodo { o -> JsonObject(o + mapOf("recal" to JsonNull, "objetivo" to JsonPrimitive(0), "objetivoDesde" to JsonPrimitive(""))) }

    /* ---- Metas ---- */
    fun guardarMeta(a: Almacen, id: Long?, n: String, t: Double, g0: Double, f: String) = with(a) { cambiarTodo { o ->
        val l = lista(o, "metas")
        val nueva = JsonObject(mapOf("id" to JsonPrimitive(id ?: nuevoId(o)), "n" to JsonPrimitive(n), "t" to num(t), "g0" to num(g0), "f" to JsonPrimitive(f)))
        val i = l.indexOfFirst { (it as? JsonObject)?.get("id").num().toLong() == id }
        if (id != null && i >= 0) l[i] = JsonObject((l[i] as JsonObject) + nueva) else l += nueva
        JsonObject(o + ("metas" to JsonArray(l)))
    } }
    fun quitarMeta(a: Almacen, id: Long) = with(a) { cambiarTodo { o ->
        JsonObject(o + ("metas" to JsonArray(lista(o, "metas").filter { (it as? JsonObject)?.get("id").num().toLong() != id })))
    } }
    fun aportar(a: Almacen, id: Long, nombre: String, monto: Double) = with(a) { cambiarTodo { o ->
        val l = lista(o, "spent")
        l += JsonObject(mapOf("id" to JsonPrimitive(nuevoId(o)), "date" to JsonPrimitive(Fechas.hoy()), "amt" to num(monto),
            "note" to JsonPrimitive("🎯 $nombre"), "meta" to JsonPrimitive(id)))
        JsonObject(o + ("spent" to JsonArray(l)))
    } }
}
