package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.num
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.nucleo.verdadero
import kotlinx.serialization.json.*
import com.miplata.kotlin.datos.Almacen.EntradaSuelta

/* Movimientos: anotar y borrar gastos y entradas, cobrarle a alguien, plata a favor, vuelto y "Me deben".
   Salió de Almacen.kt sin cambios: las funciones públicas siguen en Almacen (con el mismo nombre) y llaman a estas. */
internal object AccionesMovimientos {

    fun anotar(a: Almacen, monto: Double, nota: String, categoria: String?, entrada: Boolean, meLoDevuelven: Boolean, fecha: String, editarId: Long?, moverCuenta: Boolean, efectivo: Boolean): Long { with(a) {
        var idNuevo = editarId ?: 0L
        cambiar(moverCuenta) {
            val lista = spent()
            val datos = buildMap<String, JsonElement> {
                put("date", JsonPrimitive(fecha))
                put("amt", JsonPrimitive(if (entrada) -Math.abs(monto) else Math.abs(monto)))
                put("note", JsonPrimitive(nota))
                if (!entrada && !categoria.isNullOrEmpty()) put("cat", JsonPrimitive(categoria))
                if (!entrada && meLoDevuelven) put("dev", JsonPrimitive(1))
                if (efectivo) put("med", JsonPrimitive(MEDIO_EFECTIVO))
            }
            val i = if (editarId != null) lista.indexOfFirst { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull == editarId } else -1
            if (i >= 0) {
                val viejo = lista[i].jsonObject.toMutableMap()
                val yaCobrado = viejo["dev"]?.jsonPrimitive?.intOrNull == 2
                viejo.remove("cat"); viejo.remove("dev"); viejo.remove("med")
                viejo.putAll(datos)
                if (datos.containsKey("dev") && yaCobrado) viejo["dev"] = JsonPrimitive(2)
                lista[i] = JsonObject(viejo)
            } else {
                idNuevo = nuevoId(crudo)
                lista += JsonObject(mapOf("id" to JsonPrimitive(idNuevo)) + datos)
            }
            this["spent"] = JsonArray(lista)
        }
        return idNuevo
    } }

    fun borrarMovimiento(a: Almacen, id: Long) = with(a) { cambiar {
        this["spent"] = JsonArray(spent().filter { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull != id })
    } }

    fun marcarDevuelto(a: Almacen, id: Long) = with(a) { cambiar {
        this["spent"] = JsonArray(spent().map { e ->
            val o = e as? JsonObject ?: return@map e
            if (o["id"]?.jsonPrimitive?.longOrNull == id) JsonObject(o + mapOf("dev" to JsonPrimitive(2), "cob" to JsonPrimitive(Fechas.hoy()))) else o
        })
    } }

    fun cobrarPersona(a: Almacen, tp: String, nombre: String, dado: Double, efectivo: Boolean, dejarAFavor: Boolean, primero: Long?, medioVuelto: String?) = with(a) { cambiar {
        if (dado <= 0) return@cambiar
        val lista = spent()
        val id = nuevoId(crudo)
        lista += JsonObject(mapOf("id" to JsonPrimitive(id), "date" to JsonPrimitive(Fechas.hoy()),
            "amt" to num(-com.miplata.kotlin.nucleo.redondear2(dado)), "note" to JsonPrimitive("Taller · a favor de $nombre"),
            "dev" to JsonPrimitive(1), "tp" to JsonPrimitive(tp), "taller" to JsonPrimitive(2), "favor" to JsonPrimitive(true)) +
            (if (efectivo) mapOf("med" to JsonPrimitive(MEDIO_EFECTIVO)) else emptyMap()))
        saldarConFavor(lista, tp, primero)
        /* le diste el vuelto: lo que sobró de esta plata vuelve a él (se anula) */
        if (!dejarAFavor) {
            val i = lista.indexOfFirst { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull == id }
            val x = lista.getOrNull(i) as? JsonObject
            if (x != null && x["dev"].num().toInt() == 1) lista[i] = JsonObject(x + mapOf("dev" to JsonPrimitive(2),
                "cob" to JsonPrimitive(Fechas.hoy()), "cobMed" to JsonPrimitive(medioVuelto ?: x["med"].texto() ?: MEDIO_MP), "vuelto" to JsonPrimitive(true)))
        }
        this["spent"] = JsonArray(lista)
    } }

    fun favorPorMP(a: Almacen, tp: String, nombre: String, monto: Double): Long { with(a) {
        var id = 0L
        cambiar {
            val lista = spent(); id = nuevoId(crudo)
            lista += JsonObject(mapOf("id" to JsonPrimitive(id), "date" to JsonPrimitive(Fechas.hoy()),
                "amt" to num(-com.miplata.kotlin.nucleo.redondear2(monto)), "note" to JsonPrimitive("Taller · a favor de $nombre (MP)"),
                "dev" to JsonPrimitive(1), "tp" to JsonPrimitive(tp), "taller" to JsonPrimitive(2), "favor" to JsonPrimitive(true),
                "auto" to JsonPrimitive("mp")))
            saldarConFavor(lista, tp)
            this["spent"] = JsonArray(lista)
        }
        return id
    } }

    fun favorAEntrada(a: Almacen, id: Long, nombre: String): Boolean { with(a) {
        var ok = false
        cambiar {
            val lista = spent()
            val i = lista.indexOfFirst { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull == id }
            val x = lista.getOrNull(i) as? JsonObject ?: return@cambiar
            if (x["dev"].num().toInt() != 1) return@cambiar
            lista[i] = JsonObject(x.filterKeys { it !in setOf("dev", "tp", "taller", "favor") } +
                ("note" to JsonPrimitive(if (nombre.isNotBlank()) "Entrada MP · $nombre" else "Entrada MP")))
            this["spent"] = JsonArray(lista); ok = true
        }
        return ok
    } }

    fun entradaMPSuelta(a: Almacen, esDe: (String) -> Boolean): EntradaSuelta? { with(a) {
        val S = estado ?: return null
        val desde = Fechas.iso(Fechas.dia(Fechas.hoy()) - 3)
        return S.spent.filter { it.extra["auto"].texto() == "mp" && it.dev == 0 && it.amt < 0 && it.date >= desde && it.note.startsWith("Entrada MP · ") }
            .map { EntradaSuelta(it.id, it.note.removePrefix("Entrada MP · ").removeSuffix(" (lo que sobró)").trim(), -it.amt, it.date) }
            .filter { it.nombre.isNotBlank() && esDe(it.nombre) }
            .maxByOrNull { it.fecha + it.id }
    } }

    fun entradaAFavor(a: Almacen, id: Long, tp: String, nombre: String, primero: Long?) = with(a) { cambiar {
        val lista = spent()
        val i = lista.indexOfFirst { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull == id }
        val x = lista.getOrNull(i) as? JsonObject ?: return@cambiar
        lista[i] = JsonObject(x + mapOf("note" to JsonPrimitive("Taller · a favor de $nombre (MP)"), "dev" to JsonPrimitive(1),
            "tp" to JsonPrimitive(tp), "taller" to JsonPrimitive(2), "favor" to JsonPrimitive(true)))
        saldarConFavor(lista, tp, primero)
        this["spent"] = JsonArray(lista)
    } }

    fun entradaPagaDeuda(a: Almacen, entrada: Long, deuda: Long) { with(a) {
        val S = estado ?: return
        val e = S.spent.firstOrNull { it.id == entrada } ?: return
        val d = S.spent.firstOrNull { it.id == deuda && it.dev == 1 } ?: return
        val plata = -e.amt
        if (plata >= d.amt - 0.005) cobrarPorMP(listOf(deuda)) else cobrarParcialMP(deuda, plata)
        val sobra = com.miplata.kotlin.nucleo.redondear2(plata - Math.min(plata, d.amt))
        cambiar(moverCuenta = false) {
            val lista = spent()
            val i = lista.indexOfFirst { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull == entrada }
            if (i >= 0) { if (sobra >= 0.01) lista[i] = JsonObject((lista[i] as JsonObject) + ("amt" to num(-sobra))) else lista.removeAt(i) }
            this["spent"] = JsonArray(lista)
        }
        /* la cuenta: el cobro ya sumó la deuda a Mercado Pago; la entrada que se fue lo resta para que quede una sola vez */
        cambiarTodo { o -> sumarAMercadoPago(o, -(plata - sobra)) }
    } }

    fun corregirVuelto(a: Almacen, tp: String?, nombre: String, monto: Double, vueltoEnEfectivo: Boolean) = with(a) { cambiar {
        val m = com.miplata.kotlin.nucleo.redondear2(monto)
        if (m < 0.005) return@cambiar
        val lista = spent()
        /* vuelto por MP: el efectivo que te dio queda entero (+) y sale de MP (−); vuelto en efectivo: al revés */
        val campos = mutableMapOf<String, JsonElement>("id" to JsonPrimitive(nuevoId(crudo)), "date" to JsonPrimitive(Fechas.hoy()),
            "amt" to num(-m), "note" to JsonPrimitive((if (tp != null) "Taller · " else "") + "vuelto" +
                (if (nombre.isNotBlank()) " a $nombre" else "") + (if (vueltoEnEfectivo) " en efectivo" else " por MP")),
            "dev" to JsonPrimitive(2), "cob" to JsonPrimitive(Fechas.hoy()),
            "cobMed" to JsonPrimitive(if (vueltoEnEfectivo) MEDIO_EFECTIVO else MEDIO_MP), "vuelto" to JsonPrimitive(true))
        if (!vueltoEnEfectivo) campos["med"] = JsonPrimitive(MEDIO_EFECTIVO)
        if (tp != null) { campos["tp"] = JsonPrimitive(tp); campos["taller"] = JsonPrimitive(2); campos["favor"] = JsonPrimitive(true) }
        lista += JsonObject(campos)
        this["spent"] = JsonArray(lista)
    } }

    fun cambiarCobro(a: Almacen, id: Long, total: Double, enEfectivo: Double): Pair<Double, Double> { with(a) {
        var sobra = 0.0 to 0.0
        cambiar {
            val lista = spent()
            val i = lista.indexOfFirst { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull == id }
            val x = lista.getOrNull(i) as? JsonObject ?: return@cambiar
            if (x["dev"].num().toInt() != 2) return@cambiar
            fun r2(v: Double) = com.miplata.kotlin.nucleo.redondear2(v)
            val amt = x["amt"].num()
            val ef = r2(enEfectivo.coerceIn(0.0, total)); val tr = r2(total - ef)
            val trUsa = Math.min(tr, amt); val efUsa = Math.min(ef, amt - trUsa); val resto = r2(amt - trUsa - efUsa)
            sobra = r2(tr - trUsa) to r2(ef - efUsa)
            val base = x - "cob" - "cobMed"
            val piezas = listOfNotNull(
                trUsa.takeIf { it >= 0.005 }?.let { JsonObject(base + mapOf("amt" to num(r2(it)), "dev" to JsonPrimitive(2), "cob" to (x["cob"] ?: JsonPrimitive(Fechas.hoy())), "cobMed" to JsonPrimitive(MEDIO_MP))) },
                efUsa.takeIf { it >= 0.005 }?.let { JsonObject(base + mapOf("amt" to num(r2(it)), "dev" to JsonPrimitive(2), "cob" to (x["cob"] ?: JsonPrimitive(Fechas.hoy())), "cobMed" to JsonPrimitive(MEDIO_EFECTIVO))) },
                resto.takeIf { it >= 0.005 }?.let { JsonObject(base + mapOf("amt" to num(it), "dev" to JsonPrimitive(1))) })
            if (piezas.isEmpty()) return@cambiar
            var nid = nuevoId(crudo)
            lista[i] = piezas[0]
            piezas.drop(1).forEachIndexed { k, p -> lista.add(i + 1 + k, JsonObject(p + ("id" to JsonPrimitive(nid++)))) }
            this["spent"] = JsonArray(lista)
        }
        return sobra
    } }

    fun cobrado(a: Almacen, id: Long, previo: Boolean, efectivo: Boolean, monto: Double?) { with(a) {
        val hoy = Fechas.hoy()
        val medio = if (efectivo) MEDIO_EFECTIVO else MEDIO_MP
        if (!previo) cambiar {
            val lista = spent()
            val i = lista.indexOfFirst { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull == id }
            val x = lista.getOrNull(i) as? JsonObject ?: return@cambiar
            val deuda = x["amt"].num()
            val pago = monto?.takeIf { it > 0 }?.let { com.miplata.kotlin.nucleo.redondear2(it) } ?: deuda
            val marcas = mapOf("dev" to JsonPrimitive(2), "cob" to JsonPrimitive(hoy), "cobMed" to JsonPrimitive(medio))
            if (pago >= deuda - 0.005) lista[i] = JsonObject(x + marcas)
            else {
                /* pagó una parte: la deuda baja y lo pagado queda como un renglón aparte, ya cobrado */
                lista[i] = JsonObject(x + ("amt" to num(com.miplata.kotlin.nucleo.redondear2(deuda - pago))))
                lista.add(i + 1, JsonObject(x + mapOf("id" to JsonPrimitive(nuevoId(crudo)), "amt" to num(pago)) + marcas))
            }
            this["spent"] = JsonArray(lista)
        } else cambiar {
            val deben = lista(JsonObject(this), "meDeben")
            val j = deben.indexOfFirst { (it as? JsonObject)?.get("id").num().toLong() == id }
            val x = deben.getOrNull(j) as? JsonObject ?: return@cambiar
            val deuda = Math.abs(x["amt"].num())
            val pago = monto?.takeIf { it > 0 && it < deuda - 0.005 }?.let { com.miplata.kotlin.nucleo.redondear2(it) } ?: deuda
            val sp = spent()
            sp += JsonObject(mapOf("id" to JsonPrimitive(nuevoId(crudo)), "date" to JsonPrimitive(hoy),
                "amt" to num(-pago), "note" to JsonPrimitive("Me devolvieron: " + (x["note"].texto() ?: ""))) +
                (if (efectivo) mapOf("med" to JsonPrimitive(MEDIO_EFECTIVO)) else emptyMap()))
            if (pago >= deuda - 0.005) deben.removeAt(j)
            else deben[j] = JsonObject(x + ("amt" to num(com.miplata.kotlin.nucleo.redondear2(deuda - pago))))
            this["spent"] = JsonArray(sp)
            this["meDeben"] = JsonArray(deben)
        }
    } }

    fun meLoDejo(a: Almacen, ids: Collection<Long>) = with(a) { cambiar {
        val hoy = Fechas.hoy()
        val lista = spent()
        for (i in lista.indices) {
            val x = lista[i] as? JsonObject ?: continue
            if (x["id"].num().toLong() !in ids || x["dev"].num().toInt() != 1 || x["amt"].num() >= 0) continue
            val nombre = x["note"].texto().orEmpty().substringAfter("a favor de ", "").trim()
            lista[i] = JsonObject(x - "dev" - "tp" - "taller" - "favor" - "cob" - "cobMed" + mapOf(
                "date" to JsonPrimitive(hoy),
                "note" to JsonPrimitive("Me quedé con lo de a favor" + (if (nombre.isNotEmpty()) " de $nombre" else ""))))
        }
        this["spent"] = JsonArray(lista)
    } }

    fun noPagaron(a: Almacen, id: Long, previo: Boolean) = with(a) { cambiarTodo { o ->
        if (previo) JsonObject(o + ("meDeben" to JsonArray(lista(o, "meDeben").filter { (it as? JsonObject)?.get("id").num().toLong() != id })))
        else JsonObject(o + ("spent" to JsonArray(lista(o, "spent").map { e ->
            val x = e as? JsonObject ?: return@map e
            if (x["id"].num().toLong() == id) JsonObject(x - "dev" - "cob" - "cobMed") else x
        })))
    } }
}
