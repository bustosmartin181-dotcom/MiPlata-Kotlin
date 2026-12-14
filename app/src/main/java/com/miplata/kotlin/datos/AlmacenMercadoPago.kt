package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.num
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.nucleo.verdadero
import kotlinx.serialization.json.*
import com.miplata.kotlin.datos.Almacen.CuentaEditable

/* Mercado Pago: reajuste con capturas y la plata que entra sola desde la notificación (entradas, cobros, deshacer).
   Salió de Almacen.kt sin cambios: las funciones públicas siguen en Almacen (con el mismo nombre) y llaman a estas. */
internal object AccionesMercadoPago {

    fun reajustarConMP(a: Almacen, movs: List<com.miplata.kotlin.nucleo.MovMP>, saldoMP: Double?, efectivo: Double?, reservas: List<Pair<String, Double>>, repartirA: List<String>, anotarDiferencia: Boolean, aguinaldo: Set<String>, diferenciaAlAguinaldo: Boolean): Int { with(a) {
        var hechos = 0
        val deudasNuevas = mutableListOf<com.miplata.kotlin.nucleo.DeudaMes>()
        var idDeuda = System.currentTimeMillis()
        fun alAguinaldo(id: Long, nota: String, monto: Double, fecha: String) {
            marcarReparto(id, true)
            deudasNuevas += com.miplata.kotlin.nucleo.DeudaMes(idDeuda++, nota, com.miplata.kotlin.nucleo.redondear2(monto), fecha)
        }
        movs.forEach { m ->
            val fecha = m.fecha ?: Fechas.hoy()
            if (m.entrada && com.miplata.kotlin.nucleo.LeerMP.esDeAlguno(m.nombre, repartirA)) {
                entradaRepartida(m.monto, "Entrada MP · " + m.nombre, fecha)
            } else {
                val id = anotar(Math.abs(m.monto), m.nombre, null, m.entrada, false, fecha)
                if (!m.entrada && m.clave in aguinaldo) alAguinaldo(id, m.nombre, Math.abs(m.monto), fecha)
            }
            hechos++
        }
        val s = estado ?: return hechos
        val n = com.miplata.kotlin.nucleo.LeerMP::normal
        /* lo que no cierra: lo que pusiste menos lo que quedó en las cuentas después de anotar */
        if (anotarDiferencia) {
            val hoy = Fechas.hoy()
            val mpAhora = s.cuentas.firstOrNull { n(it.n).contains("mercado") }?.m
            if (saldoMP != null && mpAhora != null) {
                val dif = com.miplata.kotlin.nucleo.redondear2(saldoMP - mpAhora)
                if (Math.abs(dif) >= 1) {
                    val nota = "Sin anotar · diferencia con Mercado Pago"
                    val id = anotar(Math.abs(dif), nota, null, dif > 0, false, hoy, moverCuenta = false)
                    if (dif < 0 && diferenciaAlAguinaldo) alAguinaldo(id, nota, -dif, hoy)
                    hechos++
                }
            }
            val efAhora = s.cuentas.firstOrNull { n(it.n).contains("efectivo") }?.m ?: 0.0
            if (efectivo != null) {
                val dif = com.miplata.kotlin.nucleo.redondear2(efectivo - efAhora)
                if (Math.abs(dif) >= 1) {
                    anotar(Math.abs(dif), "Sin anotar · diferencia en efectivo", null, dif > 0, false, hoy, moverCuenta = false, efectivo = true)
                    hechos++
                }
            }
        }
        if (deudasNuevas.isNotEmpty()) {
            val ms = com.miplata.kotlin.nucleo.MiSueldo.desde(crudo)
            guardarMiSueldo(ms.copy(deudas = ms.deudas + deudasNuevas))
        }
        val s2 = estado ?: return hechos
        val l = s2.cuentas.map { CuentaEditable(it.n, it.m, !it.excluida) }.toMutableList()
        if (saldoMP != null) {
            val i = l.indexOfFirst { n(it.n).contains("mercado") }
            if (i >= 0) l[i] = l[i].copy(m = saldoMP) else l.add(0, CuentaEditable("Mercado Pago", saldoMP, true))
        }
        if (efectivo != null) {
            val i = l.indexOfFirst { n(it.n).contains("efectivo") }
            if (i >= 0) l[i] = l[i].copy(m = efectivo) else if (efectivo > 0) l.add(CuentaEditable("Efectivo", efectivo, true))
        }
        reservas.forEach { (nombre, monto) ->
            val i = l.indexOfFirst { n(it.n) == n(nombre) }
            if (i >= 0) l[i] = l[i].copy(m = monto)
        }
        if (saldoMP != null || efectivo != null || reservas.isNotEmpty()) guardarCuentas(l)
        return hechos
    } }

    fun anotarEntradaMP(a: Almacen, monto: Double, nota: String): Long { with(a) {
        var id = 0L
        cambiar {
            val lista = spent(); id = nuevoId(crudo)
            lista += JsonObject(mapOf("id" to JsonPrimitive(id), "date" to JsonPrimitive(Fechas.hoy()),
                "amt" to JsonPrimitive(-Math.abs(monto)), "note" to JsonPrimitive(nota), "auto" to JsonPrimitive("mp")))
            this["spent"] = JsonArray(lista)
        }
        return id
    } }

    fun cobrarPorMP(a: Almacen, ids: List<Long>) = with(a) { cambiar {
        this["spent"] = JsonArray(spent().map { e ->
            val o = e as? JsonObject ?: return@map e
            if (o["id"]?.jsonPrimitive?.longOrNull in ids) JsonObject(o + mapOf("dev" to JsonPrimitive(2), "cob" to JsonPrimitive(Fechas.hoy()),
                "cobMed" to JsonPrimitive("mp"))) else o
        })
    } }

    fun cobrarParcialMP(a: Almacen, id: Long, monto: Double): Long { with(a) {
        var nuevo = 0L
        cambiar {
            val lista = spent().toMutableList()
            val i = lista.indexOfFirst { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull == id }
            if (i < 0) return@cambiar
            val o = lista[i] as JsonObject
            val pago = com.miplata.kotlin.nucleo.redondear2(Math.min(monto, o["amt"].num()))
            nuevo = nuevoId(crudo)
            lista[i] = JsonObject(o + ("amt" to num(com.miplata.kotlin.nucleo.redondear2(o["amt"].num() - pago))))
            lista += JsonObject(o + mapOf("id" to JsonPrimitive(nuevo), "amt" to num(pago), "dev" to JsonPrimitive(2),
                "cob" to JsonPrimitive(Fechas.hoy()), "cobMed" to JsonPrimitive("mp"), "parteDe" to JsonPrimitive(id)))
            this["spent"] = JsonArray(lista)
        }
        return nuevo
    } }

    fun deshacerEntradaMP(a: Almacen, entrada: Long, repartida: Long, cobradas: List<Long>, parcialNuevo: Long, parcialDe: Long, parcialMonto: Double) { with(a) {
        /* pago parcial: se junta otra vez la deuda entera */
        if (parcialNuevo != 0L) cambiar {
            this["spent"] = JsonArray(spent().mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull e
                when (o["id"]?.jsonPrimitive?.longOrNull) {
                    parcialNuevo -> null
                    parcialDe -> JsonObject(o + ("amt" to num(com.miplata.kotlin.nucleo.redondear2(o["amt"].num() + parcialMonto))))
                    else -> o
                }
            })
        }
        if (entrada != 0L) borrarMovimiento(entrada)
        if (repartida != 0L) cambiarTodo { o -> val l = lista(o, "ajustes")
            val i = l.indexOfFirst { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull == repartida }
            if (i < 0) o else {
                val q = l.removeAt(i) as JsonObject
                sumarAMercadoPago(JsonObject(o + ("ajustes" to JsonArray(l))), -q["amt"].num())
            }
        }
        if (cobradas.isNotEmpty()) cambiar {
            this["spent"] = JsonArray(spent().map { e ->
                val o = e as? JsonObject ?: return@map e
                if (o["id"]?.jsonPrimitive?.longOrNull in cobradas) JsonObject(o.filterKeys { it != "cob" && it != "cobMed" } + ("dev" to JsonPrimitive(1))) else o
            })
        }
    } }
}
