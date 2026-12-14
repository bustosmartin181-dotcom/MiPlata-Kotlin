package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.num
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.nucleo.verdadero
import kotlinx.serialization.json.*

/* Compras del taller: guardar la lista y anotar una compra con la parte de cada muchacho en "Me deben".
   Salió de Almacen.kt sin cambios: las funciones públicas siguen en Almacen (con el mismo nombre) y llaman a estas. */
internal object AccionesTaller {

    fun guardarTaller(a: Almacen, t: com.miplata.kotlin.nucleo.Taller) = with(a) { cambiar(moverCuenta = false) { this["taller"] = t.aJson() } }

    fun anotarTaller(a: Almacen, fecha: String, miParte: Double, detalle: String, partes: List<Pair<com.miplata.kotlin.nucleo.Muchacho, Double>>, queLlevo: Map<String, String>, suelto: Boolean, efectivo: Boolean) = with(a) { cambiar {
        val lista = spent()
        var id = nuevoId(crudo)
        /* "suelto": algo que le compraste a un compañero fuera del desayuno (no cuenta como la compra del desayuno) */
        val marca = "taller" to JsonPrimitive(if (suelto) 2 else 1)
        /* pagado en efectivo: sale de la cuenta Efectivo y no de Mercado Pago */
        val medio = if (efectivo) mapOf("med" to JsonPrimitive(MEDIO_EFECTIVO)) else emptyMap()
        if (miParte > 0) lista += JsonObject(mapOf("id" to JsonPrimitive(id++), "date" to JsonPrimitive(fecha), "amt" to num(miParte),
            "note" to JsonPrimitive(("Taller · mi parte " + detalle).trim()), "cat" to JsonPrimitive("Comida"), marca) + medio)
        partes.filter { it.second > 0 }.forEach { (m, monto) ->
            lista += JsonObject(mapOf("id" to JsonPrimitive(id++), "date" to JsonPrimitive(fecha), "amt" to num(monto),
                "note" to JsonPrimitive("Taller · ${m.mostrar}" + (queLlevo[m.id]?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")), "cat" to JsonPrimitive("Comida"), "dev" to JsonPrimitive(1),
                "tp" to JsonPrimitive(m.id), marca) + medio)
        }
        /* si alguno tenía plata a favor (te la dio antes o le debías vuelto), se le descuenta sola */
        partes.map { it.first.id }.distinct().forEach { saldarConFavor(lista, it) }
        this["spent"] = JsonArray(lista)
    } }
}
