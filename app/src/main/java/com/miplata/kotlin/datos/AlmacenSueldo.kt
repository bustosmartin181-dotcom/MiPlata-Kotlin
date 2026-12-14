package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.num
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.nucleo.verdadero
import kotlinx.serialization.json.*

/* Sueldo, período nuevo, aguinaldo, vacaciones y súper.
   Salió de Almacen.kt sin cambios: las funciones públicas siguen en Almacen (con el mismo nombre) y llaman a estas. */
internal object AccionesSueldo {

    fun guardarSuper(a: Almacen, s: com.miplata.kotlin.nucleo.Super) = with(a) { cambiar(moverCuenta = false) { this[com.miplata.kotlin.nucleo.Super.CLAVE] = s.aJson() } }

    fun cargarVacaciones(a: Almacen, v: com.miplata.kotlin.nucleo.Vacaciones): Int { with(a) {
        guardarVacaciones(v)
        val agui = com.miplata.kotlin.nucleo.Aguinaldo.desde(crudo)
        val parte = agui.parteVacaciones?.takeIf { v.aparte && agui.cobrado > 0 }
        return gastoAparte(com.miplata.kotlin.nucleo.Vacaciones.NOMBRE_GASTO, v.total, v.aparte, parte,
            mapOf("vacDias" to JsonPrimitive(v.dias)))
    } }

    fun guardarAguinaldo(a: Almacen, cobrado: Double, partes: List<com.miplata.kotlin.nucleo.ParteAgui>) = with(a) { cambiarTodo { o ->
        val a = com.miplata.kotlin.nucleo.Aguinaldo.desde(o)
        val t = com.miplata.kotlin.nucleo.Cobro.temporadaAgui(Fechas.hoy())
            ?: Fechas.hoy().take(7).let { if (it.endsWith("-01")) "${it.take(4).toInt() - 1}-12" else it }
        /* Cargarlo marca la temporada: ya no se pregunta "¿Te depositaron el aguinaldo?" */
        JsonObject(o + (com.miplata.kotlin.nucleo.Aguinaldo.CLAVE to a.copy(cobrado = cobrado, partes = partes).aJson()) +
            (if (cobrado > 0) mapOf("aguiTemp" to JsonPrimitive(t)) else emptyMap()))
    } }

    fun usarAguinaldo(a: Almacen, parte: String, nombre: String, monto: Double, como: String) { with(a) {
        if (monto <= 0) return
        val n = nombre.ifBlank { parte }
        if (como == "gasto") { gastoAparte("💰 $n", monto, true, parte); return }
        cambiarTodo { o ->
            val id = nuevoId(o); val hoy = Fechas.hoy()
            val l = lista(o, "ajustes")
            l += JsonObject(mapOf("id" to JsonPrimitive(id), "date" to JsonPrimitive(hoy), "desde" to JsonPrimitive(hoy),
                "amt" to com.miplata.kotlin.nucleo.num(com.miplata.kotlin.nucleo.redondear2(monto)),
                "note" to JsonPrimitive("$APARTE (aguinaldo): $n"), "agu" to JsonPrimitive(id)))
            conUsoAgui(JsonObject(o + ("ajustes" to JsonArray(l))), com.miplata.kotlin.nucleo.UsoAgui(id, parte, n, monto, hoy, "dias"))
        }
    } }

    fun deshacerUsoAguinaldo(a: Almacen, id: Long) = with(a) { cambiarTodo { o ->
        val a = com.miplata.kotlin.nucleo.Aguinaldo.desde(o)
        val u = a.usos.firstOrNull { it.id == id } ?: return@cambiarTodo o
        val items = (o["items"] as? JsonArray).orEmpty().filter { e -> u.vac == null || (e as? JsonObject)?.get("vac")?.num()?.toLong() != u.vac }
        val aj = lista(o, "ajustes").filter { e -> (e as? JsonObject)?.get("agu")?.num()?.toLong() != id }
        sincronizarAparte(JsonObject(o + mapOf("items" to JsonArray(items), "ajustes" to JsonArray(aj),
            com.miplata.kotlin.nucleo.Aguinaldo.CLAVE to a.copy(usos = a.usos.filter { it.id != id }).aJson())))
    } }

    fun guardarIngresos(a: Almacen, lista: List<Pair<String, Double>>) = with(a) { cambiarTodo { o ->
        val arr = JsonArray(lista.map { (c, a) -> JsonObject(mapOf("cat" to JsonPrimitive(c), "a" to com.miplata.kotlin.nucleo.num(a))) })
        JsonObject(o + mapOf("ingresos" to arr, "sueldo" to com.miplata.kotlin.nucleo.num(lista.sumOf { it.second })))
    } }

    fun guardarProximos(a: Almacen, lista: List<Pair<String, Double>>) = with(a) { cambiarCampo("proximos",
        JsonArray(lista.map { (n, a) -> JsonObject(mapOf("n" to JsonPrimitive(n), "a" to com.miplata.kotlin.nucleo.num(a))) })) }

    fun periodoNuevo(a: Almacen, previo: Double, inicio: String, fin: String): List<String> { with(a) {
        var terminadas = emptyList<String>()
        cambiarTodo { o ->
            /* Resumen del período que se cierra (se muestra una vez al empezar el nuevo y queda en Plan) */
            val hoy = Fechas.hoy()
            val resumen = runCatching {
                val est = com.miplata.kotlin.nucleo.Estado.desdeJson(o)
                com.miplata.kotlin.nucleo.ResumenPeriodo.de(est, com.miplata.kotlin.nucleo.Nucleo.calcular(est, hoy), hoy,
                    o[com.miplata.kotlin.nucleo.ResumenPeriodo.CLAVE] as? JsonObject)
            }.getOrNull()
            val r = com.miplata.kotlin.nucleo.Periodo.iniciar(o, hoy, previo, inicio, fin); terminadas = r.terminadas
            if (resumen != null) JsonObject(r.estado + (com.miplata.kotlin.nucleo.ResumenPeriodo.CLAVE to resumen.aJson())) else r.estado
        }
        return terminadas
    } }

    fun periodoNuevoConSueldo(a: Almacen, sueldo: Double, previo: Double, inicio: String, fin: String): List<String> { with(a) {
        val t = periodoNuevo(previo, inicio, fin)
        cambiarTodo { o ->
            val ing = (o["ingresos"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                .map { (it["cat"].texto() ?: "Sueldo") to it["a"].num() }.toMutableList()
            val i = ing.indexOfFirst { it.first.equals("Sueldo", true) }
            if (i >= 0) ing[i] = ing[i].first to sueldo else ing.add(0, "Sueldo" to sueldo)
            val arr = JsonArray(ing.map { (c, a) -> JsonObject(mapOf("cat" to JsonPrimitive(c), "a" to com.miplata.kotlin.nucleo.num(a))) })
            JsonObject(o + mapOf("ingresos" to arr, "sueldo" to com.miplata.kotlin.nucleo.num(ing.sumOf { it.second })) - "cobroNo")
        }
        return t
    } }

    fun cargarAguinaldoNuevo(a: Almacen, cobrado: Double) = with(a) { cambiarTodo { o ->
        val a = com.miplata.kotlin.nucleo.Aguinaldo.desde(o)
        val t = com.miplata.kotlin.nucleo.Cobro.temporadaAgui(Fechas.hoy()) ?: Fechas.hoy().take(7)
        val nuevo = com.miplata.kotlin.nucleo.Aguinaldo(cobrado, a.partes.map { it.copy(m = 0.0) }.ifEmpty { com.miplata.kotlin.nucleo.Aguinaldo.DE_FABRICA })
        JsonObject(o + mapOf(com.miplata.kotlin.nucleo.Aguinaldo.CLAVE to nuevo.aJson(), "aguiTemp" to JsonPrimitive(t)))
    } }

    fun devolverDeudasConAguinaldo(a: Almacen): Double { with(a) {
        val o = crudo ?: return 0.0
        val s = com.miplata.kotlin.nucleo.MiSueldo.desde(o)
        val total = s.pendiente
        val a = com.miplata.kotlin.nucleo.Aguinaldo.desde(o)
        if (total < 1 || a.cobrado <= 0 || a.sinRepartir < total - 0.5) return 0.0
        val parte = PARTE_DEVUELTO
        val partes = if (a.partes.any { it.n == parte }) a.partes.map { if (it.n == parte) it.copy(m = it.m + total) else it }
            else a.partes + com.miplata.kotlin.nucleo.ParteAgui(parte, total)
        cambiarTodo { x -> JsonObject(x + (com.miplata.kotlin.nucleo.Aguinaldo.CLAVE to com.miplata.kotlin.nucleo.Aguinaldo.desde(x).copy(partes = partes).aJson())) }
        usarAguinaldo(parte, "Devuelvo al mes: " + s.deudas.filter { !it.devuelto }.joinToString(", ") { it.n }, total, "dias")
        cambiarTodo { x ->
            val t = com.miplata.kotlin.nucleo.MiSueldo.desde(x)
            JsonObject(x + (com.miplata.kotlin.nucleo.MiSueldo.CLAVE to t.copy(deudas = t.deudas.map { it.copy(devuelto = true) }).aJson()))
        }
        return total
    } }
}
