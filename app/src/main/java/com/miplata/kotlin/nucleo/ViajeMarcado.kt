package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 👫 Cuál de los viajes guardados es el que se comparte con el otro teléfono. Los demás son solo de este:
   se puede armar, copiar o probar otro destino sin cambiarle nada a quien viaja con vos.
   La marca es [Vacaciones.compartido] = el código. "Abierto" es el viaje que se ve; los "otros" están guardados aparte. */
object ViajeMarcado {
    private fun obj(o: JsonObject?, clave: String) = o?.get(clave) as? JsonObject
    private fun marca(j: JsonObject?) = (j?.get("comp") as? JsonPrimitive)?.contentOrNull ?: ""
    private fun lista(o: JsonObject?) = (o?.get(Vacaciones.CLAVE_OTROS) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    private fun con(j: JsonObject, codigo: String) = JsonObject(j + ("comp" to JsonPrimitive(codigo)))
    private fun quePasa(j: JsonObject?): Pair<String, String> = Vacaciones.desde(JsonObject(mapOf(Vacaciones.CLAVE to (j ?: JsonObject(emptyMap())))))
        .let { it.destino.trim().lowercase() to it.fechaIda }

    /** La marca del viaje abierto ("" = es solo de este teléfono). */
    fun delAbierto(o: JsonObject?): String = marca(obj(o, Vacaciones.CLAVE))
    fun abierto(o: JsonObject?, codigo: String): Boolean = codigo.isNotEmpty() && delAbierto(o) == codigo
    /** En qué lugar de los otros viajes está el compartido (null = es el abierto, o no está). */
    fun indice(o: JsonObject?, codigo: String): Int? =
        if (codigo.isEmpty() || abierto(o, codigo)) null else Vacaciones.otros(o).indexOfFirst { it.compartido == codigo }.takeIf { it >= 0 }
    /** El viaje compartido, esté abierto o guardado. */
    fun viaje(o: JsonObject?, codigo: String): Vacaciones? = when {
        codigo.isEmpty() -> null
        abierto(o, codigo) -> Vacaciones.desde(o)
        else -> indice(o, codigo)?.let { Vacaciones.otros(o)[it] }
    }

    fun marcarAbierto(o: JsonObject, codigo: String): JsonObject =
        JsonObject(o + (Vacaciones.CLAVE to con(obj(o, Vacaciones.CLAVE) ?: JsonObject(emptyMap()), codigo)))

    /** ✕ Saca uno de los otros viajes. El compartido no se puede sacar así: el otro se quedaría sin su viaje. */
    fun quitar(o: JsonObject, indice: Int, codigo: String): JsonObject {
        val otros = lista(o); val j = otros.getOrNull(indice) ?: return o
        if (codigo.isNotEmpty() && marca(j) == codigo) return o
        return JsonObject(o + (Vacaciones.CLAVE_OTROS to JsonArray(otros.filterIndexed { k, _ -> k != indice })))
    }

    /** Pasa la marca al viaje abierto: desde ahora se comparte ese, y el que la tenía queda solo en este teléfono. */
    fun pasarAlAbierto(o: JsonObject, codigo: String): JsonObject =
        if (codigo.isEmpty()) o else JsonObject(marcarAbierto(o, codigo) +
            (Vacaciones.CLAVE_OTROS to JsonArray(lista(o).map { if (marca(it) == codigo) con(it, "") else it })))

    /** Una sola vez, para lo que ya se compartía antes de que existiera la marca: el que coincide con el último plan [mandado]
        (mismo destino y fecha) o, si ninguno coincide, el abierto. */
    fun marcarElDeAntes(o: JsonObject, codigo: String, mandado: JsonObject?): JsonObject {
        if (codigo.isEmpty() || viaje(o, codigo) != null) return o
        val q = quePasa(mandado)
        if (q.first.isNotEmpty() && quePasa(obj(o, Vacaciones.CLAVE)) != q) {
            val otros = lista(o); val i = otros.indexOfFirst { quePasa(it) == q }
            if (i >= 0) return JsonObject(o + (Vacaciones.CLAVE_OTROS to JsonArray(otros.mapIndexed { j, x -> if (j == i) con(x, codigo) else x })))
        }
        return if (quePasa(obj(o, Vacaciones.CLAVE)).first.isEmpty()) o else marcarAbierto(o, codigo)
    }

    /** Llegó el plan del otro teléfono: va al viaje compartido, nunca a uno de prueba. [primera] = recién se suma: reemplaza al abierto. */
    fun conPlan(o: JsonObject, codigo: String, plan: JsonObject, primera: Boolean): JsonObject {
        val p = con(plan, codigo); val i = indice(o, codigo); val otros = lista(o)
        return JsonObject(o + when {
            abierto(o, codigo) || (primera && i == null) -> Vacaciones.CLAVE to p
            i != null -> Vacaciones.CLAVE_OTROS to JsonArray(otros.mapIndexed { j, x -> if (j == i) p else x })
            else -> Vacaciones.CLAVE_OTROS to JsonArray(otros + p)
        })
    }

    /** Se reemplazaron todos los viajes (se trajeron de Mis cosas): el compartido [antes] no se pierde ni cambia por otro. */
    fun conservar(o: JsonObject, codigo: String, antes: Vacaciones?): JsonObject {
        if (antes == null || codigo.isEmpty() || viaje(o, codigo) != null) return o
        val j = con(antes.aJson(), codigo); val q = quePasa(j); val otros = lista(o)
        if (quePasa(obj(o, Vacaciones.CLAVE)) == q) return JsonObject(o + (Vacaciones.CLAVE to j))
        val i = otros.indexOfFirst { quePasa(it) == q }
        return JsonObject(o + (Vacaciones.CLAVE_OTROS to JsonArray(if (i >= 0) otros.mapIndexed { k, x -> if (k == i) j else x } else otros + j)))
    }
}
