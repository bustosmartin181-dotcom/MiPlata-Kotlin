package com.miplata.vacaciones

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.miplata.kotlin.nucleo.Vacaciones
import kotlinx.serialization.json.*
import java.io.File

/* 💾 Los datos de Mis vacaciones, en un solo archivo del teléfono (viajes.json):
   "vacaciones" = el viaje abierto, "viajes" = los otros viajes posibles (igual que en Mi plata, así se copian tal cual),
   "fondo" = la plata que juntan para el viaje (quién pone cuánto) y "migrado" = ya se trajeron los viajes de Mis cosas. */

/** Una parte del fondo del viaje: "Mi aguinaldo", "Aguinaldo de mi pareja", "Ahorro de la casa"…
    deMiPlata = el monto se lee solo de Mi plata (el aguinaldo cobrado) cada vez que abrís la app. */
data class Aporte(val n: String, val monto: Double, val deMiPlata: Boolean = false)

data class Fondo(val aportes: List<Aporte> = DE_FABRICA) {
    val total: Double get() = aportes.sumOf { it.monto.coerceAtLeast(0.0) }

    fun aJson(): JsonObject = JsonObject(mapOf("aportes" to JsonArray(aportes.map {
        JsonObject(mapOf("n" to JsonPrimitive(it.n), "m" to JsonPrimitive(it.monto), "mp" to JsonPrimitive(it.deMiPlata)))
    })))

    /** Pone el aguinaldo que dice Mi plata en los aportes que lo leen de ahí. */
    fun conAguinaldo(monto: Double): Fondo = copy(aportes = aportes.map { if (it.deMiPlata) it.copy(monto = monto) else it })

    companion object {
        const val CLAVE = "fondo"
        val DE_FABRICA = listOf(Aporte("Mi aguinaldo", 0.0, deMiPlata = true), Aporte("Aguinaldo de mi pareja", 0.0))

        fun desde(o: JsonObject?): Fondo {
            val f = o?.get(CLAVE) as? JsonObject ?: return Fondo()
            val lista = (f["aportes"] as? JsonArray).orEmpty().mapNotNull { e ->
                val a = e as? JsonObject ?: return@mapNotNull null
                Aporte((a["n"] as? JsonPrimitive)?.contentOrNull ?: "", (a["m"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
                    (a["mp"] as? JsonPrimitive)?.booleanOrNull == true)
            }
            return Fondo(lista)
        }
    }
}

/** Un gasto que ya hicieron allá ("Día 1 · Jumbo, CLP 38.500"). [pesos] = lo que salió en pesos al anotarlo. */
data class Anotado(val n: String, val monto: Double, val moneda: String, val pesos: Double, val fecha: String,
                   /** nafta, peaje, comida, super, salida, otro ("" = se adivina por el nombre). */
                   val tipo: String = "",
                   /** Litros cargados (solo nafta). */
                   val litros: Double = 0.0,
                   /** La parada del plan que cumple ("usp-ida"…), si es una. Monto 0 = "no hizo falta". */
                   val parada: String = "") {
    val tipoReal: String get() = tipo.ifEmpty { com.miplata.kotlin.nucleo.EnElCamino.adivinar(n) }
}

/** La plata en efectivo con la que salen (por moneda) y lo que cambiaron en el camino. */
data class Bolsillo(val inicio: Map<String, Double> = emptyMap(), val cambios: List<com.miplata.kotlin.nucleo.EnElCamino.Cambio> = emptyList())

class Datos(ctx: Context) {
    private val archivo = File(ctx.filesDir, "viajes.json")

    /** Todo lo guardado. Es estado de Compose: al cambiar, las pantallas se redibujan. */
    var crudo by mutableStateOf(leer())
        private set
    /** Sube cuando se abre otro viaje (o llegan datos de afuera): la pantalla del viaje arranca de nuevo con lo guardado. */
    var vuelta by mutableIntStateOf(0)
        private set

    val fondo: Fondo get() = Fondo.desde(crudo)
    val migrado: Boolean get() = (crudo["migrado"] as? JsonPrimitive)?.booleanOrNull == true

    private fun leer(): JsonObject = runCatching { Json.parseToJsonElement(archivo.readText()).jsonObject }.getOrDefault(JsonObject(emptyMap()))

    @Synchronized
    fun cambiar(f: (JsonObject) -> JsonObject) {
        val nuevo = f(crudo)
        runCatching {
            val tmp = File(archivo.path + ".tmp")
            tmp.writeText(nuevo.toString())
            if (!tmp.renameTo(archivo)) { archivo.writeText(nuevo.toString()); tmp.delete() }
        }
        crudo = nuevo
    }

    fun guardarViaje(v: Vacaciones) = cambiar { JsonObject(it + (Vacaciones.CLAVE to v.aJson())) }
    fun cambiarDeViaje(actual: Vacaciones, elegido: Int?) { cambiar { JsonObject(it + Vacaciones.cambiar(it, actual, elegido)) }; vuelta++ }
    fun borrarViaje() { cambiar { JsonObject(it + Vacaciones.borrar(it)) }; vuelta++ }
    fun guardarFondo(f: Fondo) = cambiar { JsonObject(it + (Fondo.CLAVE to f.aJson())) }
    /** Cambios que vienen de afuera (un link compartido, una captura): la pantalla del viaje los vuelve a leer. */
    fun cambiarYRecargar(f: (JsonObject) -> JsonObject) { cambiar(f); vuelta++ }

    /* ✍️ Lo que ya gastaron en el viaje: se guarda por viaje (destino + fecha de salida), aparte de lo estimado */
    private fun claveViaje(destino: String, fechaIda: String) = destino.trim().lowercase() + "|" + fechaIda
    fun anotados(destino: String, fechaIda: String): List<Anotado> =
        ((crudo["gastado"] as? JsonObject)?.get(claveViaje(destino, fechaIda)) as? JsonArray).orEmpty().mapNotNull { e ->
            val a = e as? JsonObject ?: return@mapNotNull null
            fun t(c: String) = (a[c] as? JsonPrimitive)?.contentOrNull ?: ""
            fun n(c: String) = (a[c] as? JsonPrimitive)?.doubleOrNull ?: 0.0
            Anotado(t("n"), n("m"), t("mo").ifEmpty { "ARS" }, n("p"), t("f"), t("t"), n("l"), t("pa"))
        }
    fun guardarAnotados(destino: String, fechaIda: String, lista: List<Anotado>) = cambiar { o ->
        val todos = (o["gastado"] as? JsonObject) ?: JsonObject(emptyMap())
        val nuevo = JsonArray(lista.map { JsonObject(mapOf("n" to JsonPrimitive(it.n), "m" to JsonPrimitive(it.monto),
            "mo" to JsonPrimitive(it.moneda), "p" to JsonPrimitive(it.pesos), "f" to JsonPrimitive(it.fecha)) +
            (if (it.tipo.isNotEmpty()) mapOf("t" to JsonPrimitive(it.tipo)) else emptyMap()) +
            (if (it.litros > 0) mapOf("l" to JsonPrimitive(it.litros)) else emptyMap()) +
            (if (it.parada.isNotEmpty()) mapOf("pa" to JsonPrimitive(it.parada)) else emptyMap())) })
        JsonObject(o + ("gastado" to JsonObject(todos + (claveViaje(destino, fechaIda) to nuevo))))
    }

    /* 👛 La plata en el bolsillo de cada viaje: con cuánto salen y los cambios de moneda que hicieron */
    fun bolsillo(destino: String, fechaIda: String): Bolsillo {
        val b = (crudo["bolsillo"] as? JsonObject)?.get(claveViaje(destino, fechaIda)) as? JsonObject ?: return Bolsillo()
        fun n(o: JsonObject, c: String) = (o[c] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        fun t(o: JsonObject, c: String) = (o[c] as? JsonPrimitive)?.contentOrNull ?: ""
        val inicio = (b["i"] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.doubleOrNull ?: 0.0 }
        val cambios = (b["c"] as? JsonArray).orEmpty().mapNotNull { e -> (e as? JsonObject)?.let {
            com.miplata.kotlin.nucleo.EnElCamino.Cambio(t(it, "de"), n(it, "md"), t(it, "a"), n(it, "ma"), t(it, "f")) } }
        return Bolsillo(inicio, cambios)
    }
    fun guardarBolsillo(destino: String, fechaIda: String, b: Bolsillo) = cambiar { o ->
        val todos = (o["bolsillo"] as? JsonObject) ?: JsonObject(emptyMap())
        val nuevo = JsonObject(mapOf("i" to JsonObject(b.inicio.mapValues { JsonPrimitive(it.value) }),
            "c" to JsonArray(b.cambios.map { JsonObject(mapOf("de" to JsonPrimitive(it.de), "md" to JsonPrimitive(it.montoDe),
                "a" to JsonPrimitive(it.a), "ma" to JsonPrimitive(it.montoA), "f" to JsonPrimitive(it.fecha))) })))
        JsonObject(o + ("bolsillo" to JsonObject(todos + (claveViaje(destino, fechaIda) to nuevo))))
    }

    /* 🧳 La lista para salir (una sola, se reusa de viaje en viaje) y 📇 los documentos (sus fotos van en la carpeta "documentos") */
    fun lista(fuera: Boolean, enAuto: Boolean, moneda: String) = com.miplata.kotlin.nucleo.ListaSalir.desde(crudo, fuera, enAuto, moneda)
    fun guardarLista(l: com.miplata.kotlin.nucleo.ListaSalir) = cambiar { JsonObject(it + (com.miplata.kotlin.nucleo.ListaSalir.CLAVE to l.aJson())) }
    val documentos: List<com.miplata.kotlin.nucleo.Documento> get() = com.miplata.kotlin.nucleo.Documentos.leer(crudo)
    fun guardarDocumentos(l: List<com.miplata.kotlin.nucleo.Documento>) = cambiar { JsonObject(it + (com.miplata.kotlin.nucleo.Documentos.CLAVE to com.miplata.kotlin.nucleo.Documentos.aJson(l))) }

    /** Trae los viajes de Mis cosas (el abierto y los otros) y los pone acá. Lo de Mis cosas no se toca. */
    fun traerViajes(deMiPlata: JsonObject) {
        cambiarYRecargar { o -> JsonObject(o + deMiPlata.filterKeys { it == Vacaciones.CLAVE || it == Vacaciones.CLAVE_OTROS } + ("migrado" to JsonPrimitive(true))) }
    }
    fun marcarMigrado() = cambiar { JsonObject(it + ("migrado" to JsonPrimitive(true))) }
}
