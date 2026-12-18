package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🧳 La lista para salir: lo que hay que preparar antes del viaje, agrupado (frontera, plata, auto, valija, botiquín).
   Se tilda a medida que lo preparan y queda guardada. Es UNA sola lista que se reusa de viaje en viaje:
   "Destildar todo" la deja igual pero sin tildes. La primera vez se arma sola según el viaje (si sale del país, si va en auto). */

data class ItemLista(val t: String, val nota: String = "", val hecho: Boolean = false)

data class GrupoLista(val icono: String, val n: String, val items: List<ItemLista> = emptyList()) {
    val hechos: Int get() = items.count { it.hecho }
    val total: Int get() = items.size
    val completo: Boolean get() = total > 0 && hechos == total
}

data class ListaSalir(val grupos: List<GrupoLista>) {
    val total: Int get() = grupos.sumOf { it.total }
    val hechos: Int get() = grupos.sumOf { it.hechos }
    val faltan: Int get() = total - hechos

    private fun conGrupo(g: Int, f: (GrupoLista) -> GrupoLista) =
        if (g !in grupos.indices) this else copy(grupos = grupos.mapIndexed { i, x -> if (i == g) f(x) else x })

    fun tildar(g: Int, i: Int) = conGrupo(g) { gr ->
        gr.copy(items = gr.items.mapIndexed { j, it -> if (j == i) it.copy(hecho = !it.hecho) else it })
    }
    fun agregar(g: Int, texto: String): ListaSalir {
        val t = texto.trim()
        return if (t.isEmpty()) this else conGrupo(g) { it.copy(items = it.items + ItemLista(t)) }
    }
    fun borrar(g: Int, i: Int) = conGrupo(g) { gr -> gr.copy(items = gr.items.filterIndexed { j, _ -> j != i }) }
    fun agregarGrupo(icono: String, nombre: String): ListaSalir {
        val n = nombre.trim()
        return if (n.isEmpty()) this else copy(grupos = grupos + GrupoLista(icono.ifBlank { "📦" }, n))
    }
    fun borrarGrupo(g: Int) = copy(grupos = grupos.filterIndexed { i, _ -> i != g })
    /** Para el próximo viaje: deja todo igual pero sin tildes. */
    fun destildarTodo() = copy(grupos = grupos.map { g -> g.copy(items = g.items.map { it.copy(hecho = false) }) })

    fun aJson(): JsonObject = JsonObject(mapOf("g" to JsonArray(grupos.map { g ->
        JsonObject(mapOf("i" to JsonPrimitive(g.icono), "n" to JsonPrimitive(g.n), "it" to JsonArray(g.items.map {
            JsonObject(mapOf("t" to JsonPrimitive(it.t)) +
                (if (it.nota.isNotEmpty()) mapOf("no" to JsonPrimitive(it.nota)) else emptyMap()) +
                (if (it.hecho) mapOf("h" to JsonPrimitive(true)) else emptyMap()))
        })))
    })))

    companion object {
        const val CLAVE = "listaSalir"

        /** La lista guardada; si todavía no hay, una armada según el viaje. */
        fun desde(o: JsonObject?, fuera: Boolean, enAuto: Boolean, moneda: String): ListaSalir =
            leer(o?.get(CLAVE) as? JsonObject) ?: deFabrica(fuera, enAuto, moneda)

        fun hayGuardada(o: JsonObject?): Boolean = o?.get(CLAVE) is JsonObject

        fun leer(l: JsonObject?): ListaSalir? {
            val gs = l?.get("g") as? JsonArray ?: return null
            fun t(o: JsonObject, c: String) = (o[c] as? JsonPrimitive)?.contentOrNull ?: ""
            return ListaSalir(gs.mapNotNull { e ->
                val g = e as? JsonObject ?: return@mapNotNull null
                GrupoLista(t(g, "i").ifEmpty { "📦" }, t(g, "n"), (g["it"] as? JsonArray).orEmpty().mapNotNull { x ->
                    val it = x as? JsonObject ?: return@mapNotNull null
                    ItemLista(t(it, "t"), t(it, "no"), (it["h"] as? JsonPrimitive)?.booleanOrNull == true)
                }.filter { it.t.isNotBlank() })
            })
        }

        /** La lista de entrada. Lo de la frontera es orientativo: los requisitos se confirman en Migraciones. */
        fun deFabrica(fuera: Boolean, enAuto: Boolean, moneda: String): ListaSalir {
            val g = mutableListOf<GrupoLista>()
            if (fuera) g += GrupoLista("🛂", "Frontera", listOfNotNull(
                ItemLista("DNI o pasaporte de todos (vigentes)", "Los menores, con la autorización si viajan sin uno de los padres"),
                if (enAuto) ItemLista("Cédula del auto", "Si el auto no es tuyo, la autorización del dueño") else null,
                if (enAuto) ItemLista("Seguro que cubra el otro país", "Para Chile: Carta Verde / SOAPEX. Pedilo al seguro con tiempo") else null,
                ItemLista("Nada de fruta, verdura, carne ni fiambre", "En la frontera revisan (en Chile, el SAG)"),
                if (enAuto) ItemLista("Mirar si el paso está abierto", "El día antes de salir") else null))
            g += GrupoLista("💵", "Plata", listOfNotNull(
                if (fuera && moneda.isNotBlank() && moneda != "ARS") ItemLista("Efectivo en la moneda de allá ($moneda)") else null,
                if (enAuto) ItemLista("Billetes chicos para los peajes") else null,
                ItemLista("Algo de efectivo para la vuelta")))
            if (enAuto) g += GrupoLista("🚗", "El auto", listOf(
                ItemLista("Service, aceite y presión de gomas"),
                ItemLista("Matafuego, balizas y chaleco"),
                ItemLista("Rueda de auxilio inflada y gato"),
                ItemLista("Salir con el tanque lleno")))
            g += GrupoLista("👕", "Valija", listOf(
                ItemLista("Ropa para todos los días"),
                ItemLista("Malla y toallón"),
                ItemLista("Protector solar, gorra y anteojos de sol"),
                ItemLista("Cargadores (y el del auto)")))
            g += GrupoLista("💊", "Botiquín", listOf(
                ItemLista("Los remedios de siempre"),
                ItemLista("Curitas y algo para el dolor y el mareo")))
            return ListaSalir(g)
        }
    }
}
