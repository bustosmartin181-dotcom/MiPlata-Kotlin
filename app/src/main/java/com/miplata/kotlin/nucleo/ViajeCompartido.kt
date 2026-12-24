package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 👫 Viajar de a dos: las cuentas (sin internet ni Firebase) para compartir la Lista para salir y los gastos con otro teléfono.
   Cada cosa (un renglón de la lista, un grupo, un gasto) es un "registro" con su id: así, si los dos cambian cosas distintas
   al mismo tiempo, no se pisan. Lo que se manda por internet lo hace Mis vacaciones (Sincro.kt). */
object ViajeCompartido {
    /** 📍 El id del gasto de una parada del plan (un peaje, una carga): siempre el mismo, así si la marcan
        los dos teléfonos (aunque sea sin señal) queda UN solo gasto y no se descuenta dos veces. */
    fun idDeParada(parada: String): String = "pa~" + parada.replace('/', '_')


    /** Letras para el código del viaje: sin 0/O ni 1/I/L, que se confunden al dictarlo. */
    private const val LETRAS_CODIGO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private const val LETRAS_ID = "abcdefghijklmnopqrstuvwxyz0123456789"

    /** Un código nuevo de 6 letras, como "K7Q4M2". */
    fun nuevoCodigo(azar: kotlin.random.Random = kotlin.random.Random.Default): String =
        (1..6).map { LETRAS_CODIGO[azar.nextInt(LETRAS_CODIGO.length)] }.joinToString("")

    /** Lo que escribió la persona ("k7q-4m2 ", "K7Q 4M2") → "K7Q4M2". Vacío si no tiene 6 letras válidas. */
    fun normalizarCodigo(s: String): String = s.uppercase().replace('0', 'O').filter { it in LETRAS_CODIGO }.takeIf { it.length == 6 } ?: ""

    /** "K7Q4M2" → "K7Q-4M2", para leerlo y dictarlo más fácil. */
    fun mostrarCodigo(c: String): String = if (c.length == 6) c.take(3) + "-" + c.drop(3) else c

    /** Un id nuevo: empieza con la hora (así los gastos quedan en el orden en que se anotaron) y sigue con letras al azar. */
    fun nuevoId(ahora: Long = System.currentTimeMillis(), azar: kotlin.random.Random = kotlin.random.Random.Default): String =
        ahora.toString(36).padStart(9, '0') + (1..5).map { LETRAS_ID[azar.nextInt(LETRAS_ID.length)] }.joinToString("")

    /** Ids nuevos y en orden para una lista de cosas que todavía no tienen (los gastos viejos, anotados antes de compartir). */
    fun idsEnOrden(cuantos: Int, ahora: Long = System.currentTimeMillis()): List<String> = (0 until cuantos).map { nuevoId(ahora - cuantos + it) }

    /* ---------------- 🧳 la Lista para salir ---------------- */

    /** Le pone id a cada renglón que no tiene. */
    fun conIds(l: ListaSalir, ahora: Long = System.currentTimeMillis()): ListaSalir {
        var n = 0
        return ListaSalir(l.grupos.map { g -> g.copy(items = g.items.map { if (it.id.isEmpty()) it.copy(id = nuevoId(ahora + n++)) else it }) })
    }

    /** Anota quién tildó cada cosa: lo que se acaba de tildar queda con [yo]; lo que se destildó, sin nadie. */
    fun conQuien(viejo: ListaSalir, nuevo: ListaSalir, yo: String): ListaSalir {
        val antes = viejo.grupos.flatMap { it.items }.filter { it.id.isNotEmpty() }.associateBy { it.id }
        return ListaSalir(nuevo.grupos.map { g -> g.copy(items = g.items.map {
            val a = antes[it.id]
            when {
                !it.hecho -> it.copy(quien = "")
                a == null || !a.hecho -> it.copy(quien = yo)
                else -> it
            }
        }) })
    }

    /** El id del registro de un grupo (Firestore no deja "/" en los ids). */
    fun idGrupo(nombre: String): String = "g~" + nombre.replace('/', '∕').ifBlank { "?" }

    /** La lista partida en registros: uno por grupo (para que no se pierdan los vacíos ni su orden) y uno por renglón. */
    fun registrosLista(l: ListaSalir): Map<String, JsonObject> {
        val r = linkedMapOf<String, JsonObject>()
        l.grupos.forEachIndexed { gi, g ->
            r[idGrupo(g.n)] = JsonObject(mapOf("k" to JsonPrimitive("g"), "n" to JsonPrimitive(g.n), "i" to JsonPrimitive(g.icono), "o" to JsonPrimitive(gi)))
            g.items.forEachIndexed { ii, it ->
                if (it.id.isEmpty()) return@forEachIndexed
                r[it.id] = JsonObject(mapOf("k" to JsonPrimitive("i"), "g" to JsonPrimitive(g.n), "gi" to JsonPrimitive(g.icono),
                    "o" to JsonPrimitive(ii), "t" to JsonPrimitive(it.t)) +
                    (if (it.nota.isNotEmpty()) mapOf("no" to JsonPrimitive(it.nota)) else emptyMap()) +
                    (if (it.hecho) mapOf("h" to JsonPrimitive(true)) else emptyMap()) +
                    (if (it.quien.isNotEmpty()) mapOf("q" to JsonPrimitive(it.quien)) else emptyMap()))
            }
        }
        return r
    }

    /** Arma la lista de nuevo con los registros que llegaron (de los dos teléfonos). */
    fun listaDe(registros: Map<String, JsonObject>): ListaSalir {
        fun t(o: JsonObject, c: String) = (o[c] as? JsonPrimitive)?.contentOrNull ?: ""
        fun n(o: JsonObject) = (o["o"] as? JsonPrimitive)?.intOrNull ?: 0
        val grupos = registros.values.filter { t(it, "k") == "g" }.sortedBy { n(it) }
            .map { GrupoLista(t(it, "i").ifEmpty { "📦" }, t(it, "n")) }.toMutableList()
        registros.entries.filter { t(it.value, "k") == "i" && t(it.value, "t").isNotBlank() }
            .sortedWith(compareBy({ n(it.value) }, { it.key }))
            .forEach { (id, o) ->
                val item = ItemLista(t(o, "t"), t(o, "no"), (o["h"] as? JsonPrimitive)?.booleanOrNull == true, id, t(o, "q"))
                val g = t(o, "g")
                val i = grupos.indexOfFirst { it.n == g }
                if (i >= 0) grupos[i] = grupos[i].copy(items = grupos[i].items + item)
                else grupos += GrupoLista(t(o, "gi").ifEmpty { "📦" }, g, listOf(item))
            }
        return ListaSalir(grupos)
    }

    /* ---------------- lo que cambió ---------------- */

    /** Qué registros hay que mandar (nuevos o cambiados) y cuáles borrar, entre cómo estaba y cómo quedó. */
    data class Cambios(val poner: Map<String, JsonObject>, val sacar: Set<String>) {
        val vacio: Boolean get() = poner.isEmpty() && sacar.isEmpty()
    }

    fun cambios(antes: Map<String, JsonObject>, despues: Map<String, JsonObject>): Cambios =
        Cambios(despues.filter { (id, o) -> antes[id] != o }, antes.keys - despues.keys)

    /* ---------------- 🙂 las caritas ---------------- */

    /** Lo que va en el circulito: la inicial, o dos letras si otro del viaje empieza con la misma ("M" y "Ma"). */
    fun iniciales(nombre: String, todos: Collection<String>): String {
        val n = nombre.trim()
        if (n.isEmpty()) return "?"
        val choca = todos.map { it.trim() }.any { it.isNotEmpty() && !it.equals(n, true) && it.first().equals(n.first(), true) }
        val largo = todos.map { it.trim() }.filter { it.isNotEmpty() && it.first().equals(n.first(), true) }.maxOfOrNull { it.length } ?: 0
        /* el nombre más largo de los que chocan lleva dos letras; el otro, una (como en la maqueta: Martin "M", Mariela "Ma") */
        return if (choca && n.length >= largo && n.length > 1) n.take(2).replaceFirstChar { it.uppercase() } else n.take(1).uppercase()
    }

    /** "con Mariela", "con Mariela y Juan": los otros del viaje, para el cartelito de arriba. */
    fun conQuienes(gente: List<String>, yo: String): String {
        val otros = gente.map { it.trim() }.filter { it.isNotEmpty() && !it.equals(yo.trim(), true) }.distinct()
        return when (otros.size) {
            0 -> ""
            1 -> "con ${otros[0]}"
            else -> "con " + otros.dropLast(1).joinToString(", ") + " y " + otros.last()
        }
    }
}
