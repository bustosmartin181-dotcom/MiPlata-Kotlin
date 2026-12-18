package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🧳 La lista para salir: lo que hay que preparar antes del viaje, agrupado (frontera, plata, auto, valija, botiquín).
   Se tilda a medida que lo preparan y queda guardada. Es UNA sola lista que se reusa de viaje en viaje:
   "Destildar todo" la deja igual pero sin tildes. La primera vez se arma sola según el viaje (si sale del país, si va en auto). */

/** [id] = para compartir la lista con otro teléfono (se pone solo al guardar). [quien] = quién lo tildó (solo si la comparten). */
data class ItemLista(val t: String, val nota: String = "", val hecho: Boolean = false, val id: String = "", val quien: String = "")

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

    fun aJson(): JsonObject = JsonObject(mapOf("v" to JsonPrimitive(VERSION), "g" to JsonArray(grupos.map { g ->
        JsonObject(mapOf("i" to JsonPrimitive(g.icono), "n" to JsonPrimitive(g.n), "it" to JsonArray(g.items.map {
            JsonObject(mapOf("t" to JsonPrimitive(it.t)) +
                (if (it.nota.isNotEmpty()) mapOf("no" to JsonPrimitive(it.nota)) else emptyMap()) +
                (if (it.hecho) mapOf("h" to JsonPrimitive(true)) else emptyMap()) +
                (if (it.id.isNotEmpty()) mapOf("id" to JsonPrimitive(it.id)) else emptyMap()) +
                (if (it.quien.isNotEmpty()) mapOf("q" to JsonPrimitive(it.quien)) else emptyMap()))
        })))
    })))

    companion object {
        const val CLAVE = "listaSalir"
        /** Sube cuando cambia la lista de fábrica: la guardada se completa sola con lo nuevo (sin perder las tildes ni lo propio). */
        const val VERSION = 2

        /** La lista guardada; si todavía no hay, una armada según el viaje. */
        fun desde(o: JsonObject?, fuera: Boolean, enAuto: Boolean, moneda: String): ListaSalir {
            val l = o?.get(CLAVE) as? JsonObject
            val guardada = leer(l) ?: return deFabrica(fuera, enAuto, moneda)
            val version = (l?.get("v") as? JsonPrimitive)?.intOrNull ?: 1
            return if (version < VERSION) completar(guardada, deFabrica(fuera, enAuto, moneda)) else guardada
        }

        /** Los textos de la primera lista de fábrica (v1): al completar, se reemplazan por los nuevos. */
        private val DE_LA_V1 = setOf("DNI o pasaporte de todos (vigentes)", "Cédula del auto", "Seguro que cubra el otro país",
            "Nada de fruta, verdura, carne ni fiambre", "Mirar si el paso está abierto", "Billetes chicos para los peajes",
            "Algo de efectivo para la vuelta", "Service, aceite y presión de gomas", "Matafuego, balizas y chaleco",
            "Rueda de auxilio inflada y gato", "Salir con el tanque lleno", "Ropa para todos los días", "Malla y toallón",
            "Protector solar, gorra y anteojos de sol", "Cargadores (y el del auto)", "Los remedios de siempre",
            "Curitas y algo para el dolor y el mareo")
        /** De la v1 a la nueva: cuál ítem nuevo hereda la tilde del viejo. */
        private val PASA_A = mapOf("DNI o pasaporte de todos (vigentes)" to "DNI tarjeta o pasaporte de cada uno (vigente)",
            "Cédula del auto" to "Cédula verde original", "Nada de fruta, verdura, carne ni fiambre" to "Nada de fruta, verdura, carne, fiambre, queso, miel ni semillas",
            "Algo de efectivo para la vuelta" to "Pesos argentinos para la vuelta", "Malla y toallón" to "Mallas y toallones",
            "Cargadores (y el del auto)" to "Cargador de celular para el auto", "Los remedios de siempre" to "Los remedios de siempre, para todos los días del viaje",
            "Rueda de auxilio inflada y gato" to "Rueda de auxilio, gato y llave de rueda")

        /** La lista nueva de fábrica, con las tildes de la guardada y lo que la persona agregó por su cuenta. */
        fun completar(guardada: ListaSalir, nueva: ListaSalir): ListaSalir {
            val viejos = guardada.grupos.flatMap { it.items }
            val tildados = viejos.filter { it.hecho }.flatMap { listOfNotNull(it.t, PASA_A[it.t]) }.toSet() +
                viejos.filter { it.hecho && it.t.startsWith("Efectivo en la moneda de allá") }.map { "*efectivo" }
            var r = ListaSalir(nueva.grupos.map { g -> g.copy(items = g.items.map {
                it.copy(hecho = it.t in tildados || (it.t.startsWith("Efectivo en") && "*efectivo" in tildados) ||
                    (it.t.startsWith("Seguro del auto") && "Seguro que cubra el otro país" in tildados)) }) })
            /* lo propio (que no venía de fábrica) se queda, en su grupo */
            guardada.grupos.forEach { g ->
                val propios = g.items.filter { it.t !in DE_LA_V1 && !it.t.startsWith("Efectivo en la moneda de allá") &&
                    r.grupos.none { n -> n.items.any { x -> x.t == it.t } } }
                if (propios.isEmpty() && (g.items.isNotEmpty() || r.grupos.any { it.n == g.n })) return@forEach
                val i = r.grupos.indexOfFirst { it.n == g.n }
                r = if (i >= 0) ListaSalir(r.grupos.mapIndexed { j, x -> if (j == i) x.copy(items = x.items + propios) else x })
                    else ListaSalir(r.grupos + g.copy(items = propios))
            }
            return r
        }

        fun hayGuardada(o: JsonObject?): Boolean = o?.get(CLAVE) is JsonObject

        fun leer(l: JsonObject?): ListaSalir? {
            val gs = l?.get("g") as? JsonArray ?: return null
            fun t(o: JsonObject, c: String) = (o[c] as? JsonPrimitive)?.contentOrNull ?: ""
            return ListaSalir(gs.mapNotNull { e ->
                val g = e as? JsonObject ?: return@mapNotNull null
                GrupoLista(t(g, "i").ifEmpty { "📦" }, t(g, "n"), (g["it"] as? JsonArray).orEmpty().mapNotNull { x ->
                    val it = x as? JsonObject ?: return@mapNotNull null
                    ItemLista(t(it, "t"), t(it, "no"), (it["h"] as? JsonPrimitive)?.booleanOrNull == true, t(it, "id"), t(it, "q"))
                }.filter { it.t.isNotBlank() })
            })
        }

        /** La lista de entrada, armada con lo que piden ARCA (Aduana), Migraciones, el SAG y Carabineros de Chile (dic 2026)
            y lo que conviene para un viaje en auto a la playa. Lo de la frontera se confirma igual antes de salir. */
        fun deFabrica(fuera: Boolean, enAuto: Boolean, moneda: String): ListaSalir {
            val g = mutableListOf<GrupoLista>()
            fun si(c: Boolean, i: ItemLista) = if (c) i else null
            val chile = fuera && moneda == "CLP"
            if (fuera) g += GrupoLista("🛂", "Frontera", listOfNotNull(
                ItemLista("DNI tarjeta o pasaporte de cada uno (vigente)", "El DNI de papel (libreta verde o bordó) y la constancia en trámite no sirven"),
                ItemLista("Si viaja un menor sin los dos padres: autorización", "Ante escribano o en el Registro Civil, más la partida de nacimiento"),
                si(enAuto, ItemLista("Licencia de conducir vigente, en plástico", "La de Mi Argentina sola no alcanza en la frontera")),
                si(enAuto, ItemLista("Cédula verde original", "Si maneja otro y el dueño no viaja: cédula azul o autorización ante escribano")),
                si(enAuto, ItemLista("Seguro del auto con cobertura en " + (if (chile) "Chile" else "el otro país"),
                    "Pedile a tu aseguradora el certificado de cobertura internacional (la Carta Verde) e imprimilo")),
                si(enAuto && chile, ItemLista("SOAPEX (seguro obligatorio de Chile)", "Se saca online por los días del viaje, antes de salir. Llevalo impreso")),
                si(enAuto, ItemLista("VTV / RTO al día")),
                si(enAuto, ItemLista("Patente grabada en los vidrios", "Parabrisas, luneta y laterales. Si falta, se graba antes de salir")),
                si(chile, ItemLista("Declaración Jurada del SAG", "Se completa en ingresoachile.cl hasta un día antes; si no, en papel en la frontera")),
                ItemLista("Nada de fruta, verdura, carne, fiambre, queso, miel ni semillas",
                    if (chile) "Lo envasado y rotulado (yerba, galletitas) se puede, pero declaralo" else "En la frontera revisan los alimentos"),
                ItemLista("Guardar el papel del auto que te dan en la Aduana", "El formulario de salida y admisión temporal: lo piden a la vuelta"),
                si(enAuto, ItemLista("Mirar si el paso está abierto", "El día antes y a la mañana: argentina.gob.ar/seguridad/pasosinternacionales"))))
            g += GrupoLista("💵", "Plata", listOfNotNull(
                si(fuera && moneda.isNotBlank() && moneda != "ARS", ItemLista("Efectivo en $moneda para todo el viaje", "Lo que dice La plata, más los imprevistos")),
                si(enAuto, ItemLista("Billetes chicos para los peajes", "De los dos países")),
                ItemLista("Pesos argentinos para la vuelta", "Nafta, peajes y comida del regreso"),
                si(fuera, ItemLista("Algunos dólares de reserva, por si hace falta cambiar")),
                ItemLista("Repartir el efectivo en dos lugares", "Una parte en la billetera y otra guardada"),
                si(fuera, ItemLista("Menos de USD 10.000 por persona en efectivo", "Si se pasa, hay que declararlo en la Aduana"))))
            if (enAuto) g += GrupoLista("🚗", "El auto", listOfNotNull(
                ItemLista("Service: aceite, agua, frenos y luces", "La bajada de la cordillera exige mucho a los frenos"),
                ItemLista("Presión de gomas (y la de auxilio)"),
                ItemLista("Matafuego cargado y al alcance de la mano", "Lo piden en los dos países"),
                ItemLista("Dos balizas triangulares"),
                ItemLista("Chaleco reflectivo (uno por persona, a mano)"),
                si(chile, ItemLista("Botiquín en el auto", "En Chile es parte del kit obligatorio")),
                ItemLista("Rueda de auxilio, gato y llave de rueda"),
                ItemLista("Salir con el tanque lleno"),
                ItemLista("Cargador de celular para el auto")))
            g += GrupoLista("🧥", "Para el camino", listOfNotNull(
                si(enAuto && fuera, ItemLista("Abrigo a mano para la cordillera", "En el paso hace frío aunque sea enero, y la espera puede ser larga")),
                ItemLista("Agua y algo para comer en el viaje", if (chile) "Comé antes de la frontera lo que sea fresco" else ""),
                ItemLista("Mapas descargados sin internet", "En Google Maps: bajar la zona del camino y del destino"),
                ItemLista("Anteojos de sol"),
                ItemLista("Bolsa para la basura y papel higiénico"),
                ItemLista("Documentos con foto en Mis vacaciones", "Por si te piden un dato donde no hay señal")))
            g += GrupoLista("👕", "Valija", listOf(
                ItemLista("Ropa para todos los días (y algo de abrigo para la noche)"),
                ItemLista("Pijama, ropa interior y medias"),
                ItemLista("Zapatillas y ojotas"),
                ItemLista("Neceser: cepillo, pasta, desodorante, shampoo"),
                ItemLista("Cargadores y alargue")))
            g += GrupoLista("🏖️", "Playa", listOf(
                ItemLista("Mallas y toallones"),
                ItemLista("Protector solar de factor alto"),
                ItemLista("Gorra o sombrero"),
                ItemLista("Bolso de playa (y sombrilla o reposeras si tenés)"),
                ItemLista("Repelente de mosquitos")))
            g += GrupoLista("💊", "Salud", listOfNotNull(
                ItemLista("Los remedios de siempre, para todos los días del viaje", "Si alguno es con receta, llevá la receta"),
                ItemLista("Algo para el dolor, la fiebre, el mareo y la panza"),
                ItemLista("Curitas y alcohol en gel"),
                si(fuera, ItemLista("Cobertura médica en el otro país", "Preguntá si tu obra social o prepaga cubre allá; si no, asistencia al viajero")),
                ItemLista("Credencial de la obra social o prepaga")))
            g += GrupoLista("🏠", "Antes de irte de casa", listOf(
                ItemLista("Llaves del depto: dirección, horario de entrada y teléfono del dueño", "Guardalo también en Alojamiento"),
                ItemLista("Desenchufar lo que no se usa y cerrar el gas"),
                ItemLista("Sacar la basura y vaciar la heladera de lo que se pudre"),
                ItemLista("Avisar a alguien de confianza (y que riegue las plantas)"),
                ItemLista("Cerrar ventanas y llevar las llaves de casa")))
            return ListaSalir(g)
        }
    }
}
