package com.miplata.vacaciones

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.ViajeMarcado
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
                   val parada: String = "",
                   /** Para compartir el viaje: [id] se pone solo al guardar; [quien] = quién lo anotó. */
                   val id: String = "", val quien: String = "",
                   /** 💳 Lo pagó Mariela con su tarjeta: no sale de la plata del viaje, se le devuelve el día [vence]. */
                   val mariela: Boolean = false, val vence: String = "") {
    /** El pago del alojamiento (se anota desde la pantalla Alojamiento). */
    val esAlojamiento: Boolean get() = parada == com.miplata.kotlin.nucleo.EnElCamino.ALOJAMIENTO
    val tipoReal: String get() = if (esAlojamiento) parada else tipo.ifEmpty { com.miplata.kotlin.nucleo.EnElCamino.adivinar(n) }

    fun aJson(): JsonObject = JsonObject(mapOf("n" to JsonPrimitive(n), "m" to JsonPrimitive(monto),
        "mo" to JsonPrimitive(moneda), "p" to JsonPrimitive(pesos), "f" to JsonPrimitive(fecha)) +
        (if (tipo.isNotEmpty()) mapOf("t" to JsonPrimitive(tipo)) else emptyMap()) +
        (if (litros > 0) mapOf("l" to JsonPrimitive(litros)) else emptyMap()) +
        (if (parada.isNotEmpty()) mapOf("pa" to JsonPrimitive(parada)) else emptyMap()) +
        (if (id.isNotEmpty()) mapOf("id" to JsonPrimitive(id)) else emptyMap()) +
        (if (quien.isNotEmpty()) mapOf("q" to JsonPrimitive(quien)) else emptyMap()) +
        (if (mariela) mapOf("tm" to JsonPrimitive(true)) else emptyMap()) +
        (if (mariela && vence.isNotEmpty()) mapOf("ve" to JsonPrimitive(vence)) else emptyMap()))

    companion object {
        fun desde(a: JsonObject): Anotado {
            fun t(c: String) = (a[c] as? JsonPrimitive)?.contentOrNull ?: ""
            fun n(c: String) = (a[c] as? JsonPrimitive)?.doubleOrNull ?: 0.0
            return Anotado(t("n"), n("m"), t("mo").ifEmpty { "ARS" }, n("p"), t("f"), t("t"), n("l"), t("pa"), t("id"), t("q"),
                (a["tm"] as? JsonPrimitive)?.booleanOrNull == true, t("ve"))
        }
    }
}

/** Los que salieron de la plata del viaje (sin los de la tarjeta de Mariela). */
fun List<Anotado>.delBolsillo(): List<Anotado> = filter { !it.mariela }

/** Lo que salió de la plata que llevan, por moneda, para saber cuánto les queda. */
fun List<Anotado>.salioDe(b: Bolsillo): List<Pair<String, Double>> = delBolsillo().filter { it.monto > 0 &&
    (!it.esAlojamiento || b.contado || com.miplata.kotlin.nucleo.LoQueQueda.descuentaAlojamiento(b.inicio, it.moneda)) }.map { it.moneda to it.monto }

/** Los gastos con id (los que no tienen reciben uno, en orden) y con el nombre de quien anotó los nuevos. */
fun conIdsYQuien(viejos: List<Anotado>, nuevos: List<Anotado>, yo: String): List<Anotado> {
    val ids = com.miplata.kotlin.nucleo.ViajeCompartido.idsEnOrden(nuevos.count { it.id.isEmpty() && it.parada.isEmpty() })
    var i = 0
    val antes = viejos.map { it.id }.toSet()
    return nuevos.map { a ->
        val conId = when {
            a.id.isNotEmpty() -> a
            a.parada.isNotEmpty() -> a.copy(id = com.miplata.kotlin.nucleo.ViajeCompartido.idDeParada(a.parada)) // 📍 mismo id en los dos teléfonos
            else -> a.copy(id = ids[i++])
        }
        if (conId.quien.isEmpty() && conId.id !in antes) conId.copy(quien = yo) else conId
    }
}

/** ⛽ Suma una carga hecha en Nafta. Si esa parada ya estaba marcada hoy (la marcó el otro con el precio del plan), la corrige en vez de repetirla. */
fun List<Anotado>.conCarga(a: Anotado): List<Anotado> {
    val antes = firstOrNull { a.parada.isNotEmpty() && it.parada == a.parada } ?: return this + a
    if (antes.fecha != a.fecha) return this + a.copy(parada = "")
    return map { if (it === antes) a.copy(id = antes.id, quien = antes.quien) else it }
}

/** La plata en efectivo con la que salen (por moneda) y lo que cambiaron en el camino. */
data class Bolsillo(val inicio: Map<String, Double> = emptyMap(), val cambios: List<com.miplata.kotlin.nucleo.EnElCamino.Cambio> = emptyList(),
                    /** Corrigieron contando la plata: [inicio] ya está ajustado a los cambios y a todo lo anotado, alojamiento incluido. */
                    val contado: Boolean = false,
                    /** 🛒 Lo que decidieron comprar antes de salir, por moneda (0 = ya lo compraron). Lo que no está, lo sugiere la app. */
                    val falta: Map<String, Double> = emptyMap(),
                    /** 🏦 En qué banco están los pesos y los dólares. */
                    val donde: String = "",
                    /** 📱 Cuántos dólares piensan llevar en Prex (null = no lo dijeron; 0 = nada). */
                    val prex: Double? = null,
                    /** Ya cargaron el link con el arranque: volver a tocarlo no reinicia la cuenta. */
                    val arranco: Boolean = false,
                    /** No compran acá la moneda de allá: cambian dólares al cruzar. */
                    val cambianAlla: Boolean = false) {
    /** Anotar que cambiaron plata. [listo] = tocaron "Ya compré": eso deja de faltar. */
    fun conCambio(c: com.miplata.kotlin.nucleo.EnElCamino.Cambio, listo: Boolean = false) =
        copy(cambios = cambios + c, falta = com.miplata.kotlin.nucleo.PlataDelViaje.trasComprar(falta, c, listo))
}
/** 👛 Si todavía no cargaron "Con cuánto salimos", arrancan con la plata del fondo, en pesos (los dólares se compran con esa plata). */
fun Bolsillo.conFondo(fondo: Double): Bolsillo = if (inicio.isEmpty() && !contado && fondo > 0) copy(inicio = mapOf("ARS" to fondo)) else this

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

    fun guardarViaje(v: Vacaciones) {
        val j = conSuMarca(v).aJson()
        cambiar { JsonObject(it + (Vacaciones.CLAVE to j)) }
        sincro?.takeIf { it.esElAbierto }?.subirViaje(j)
    }
    /** La marca de "compartido" la manda lo guardado (la pantalla puede tener una copia de antes de compartir). */
    private fun conSuMarca(v: Vacaciones) = v.copy(compartido = ViajeMarcado.delAbierto(crudo))
    /** La conexión, si lo anotado de ese viaje es del compartido (los viajes de prueba no se mandan). */
    private fun sincroDe(destino: String, fechaIda: String): Sincro? = sincro?.takeIf { s ->
        s.esElAbierto || s.viaje?.let { claveViaje(it.destino, it.fechaIda) == claveViaje(destino, fechaIda) } == true }
    /** Volver al viaje compartido (cuando se está mirando uno de prueba). */
    fun volverAlCompartido() {
        val i = ViajeMarcado.indice(crudo, sincro?.codigo ?: "") ?: return
        cambiarDeViaje(Vacaciones.desde(crudo), i)
    }

    /** 👫 Que el otro vea el viaje abierto en lugar del que venía viendo (mismo código, mismo link).
        Si el compartido se había marcado mal, sus gastos son los de este viaje copiados: se juntan acá y se sacan de allá,
        y lo que el otro anotó mientras tanto viene también. Si son dos viajes distintos, cada uno se queda con lo suyo. */
    fun compartirElAbierto() {
        val s = sincro?.takeIf { it.activo && it.armaElPlan && !it.esElAbierto } ?: return
        val v = Vacaciones.desde(crudo).takeIf { it.destino.isNotBlank() } ?: return
        val antes = s.viaje
        val delOtro = antes?.let { anotados(it.destino, it.fechaIda) }.orEmpty()
        val mios = anotados(v.destino, v.fechaIda)
        val mismaClave = antes != null && claveViaje(antes.destino, antes.fechaIda) == claveViaje(v.destino, v.fechaIda)
        val copiados = if (mismaClave) emptySet() else delOtro.filter { a -> a.id.isNotEmpty() && mios.any { it.id == a.id && it.monto == a.monto && it.fecha == a.fecha } }.map { it.id }.toSet()
        val nuevosDelOtro = if (copiados.isEmpty()) emptyList()
            else delOtro.filter { a -> a.quien.isNotEmpty() && !a.quien.equals(s.yo, true) && mios.none { it.id == a.id } }
        val juntos = conIdsYQuien(mios, mios + nuevosDelOtro, s.yo)
        val plata = bolsillo(v.destino, v.fechaIda)
        cambiar { ViajeMarcado.pasarAlAbierto(it, s.codigo) }
        ponerAnotados(v.destino, v.fechaIda, juntos)
        if (antes != null && copiados.isNotEmpty()) {
            val seVan = copiados + nuevosDelOtro.map { it.id }
            ponerAnotados(antes.destino, antes.fechaIda, delOtro.filter { it.id !in seVan })
            if (bolsillo(antes.destino, antes.fechaIda) == plata) ponerBolsillo(antes.destino, antes.fechaIda, Bolsillo())
        }
        (crudo[Vacaciones.CLAVE] as? JsonObject)?.let { s.compartirOtro(it, delOtro, juntos, bolsilloAJson(plata)) }
        vuelta++
    }

    /** 👫 Viajar de a dos: la conexión con el otro teléfono (null = la app todavía no la armó). */
    var sincro: Sincro? = null
    fun cambiarDeViaje(actual: Vacaciones, elegido: Int?) { cambiar { JsonObject(it + Vacaciones.cambiar(it, conSuMarca(actual), elegido)) }; vuelta++ }
    /** ✕ Saca uno de los otros viajes de la lista (lo que se haya anotado en él queda guardado aparte). */
    fun quitarViaje(indice: Int) = cambiarYRecargar { ViajeMarcado.quitar(it, indice, sincro?.codigo ?: "") }
    fun borrarViaje() { cambiar { JsonObject(it + Vacaciones.borrar(it)) }; vuelta++ }
    fun guardarFondo(f: Fondo) = cambiar { JsonObject(it + (Fondo.CLAVE to f.aJson())) }
    /** Cambios que vienen de afuera (un link compartido, una captura): la pantalla del viaje los vuelve a leer. */
    fun cambiarYRecargar(f: (JsonObject) -> JsonObject) { cambiar(f); vuelta++ }

    /* ✍️ Lo que ya gastaron en el viaje: se guarda por viaje (destino + fecha de salida), aparte de lo estimado */
    private fun claveViaje(destino: String, fechaIda: String) = destino.trim().lowercase() + "|" + fechaIda
    fun anotados(destino: String, fechaIda: String): List<Anotado> =
        ((crudo["gastado"] as? JsonObject)?.get(claveViaje(destino, fechaIda)) as? JsonArray).orEmpty().mapNotNull { e ->
            (e as? JsonObject)?.let { Anotado.desde(it) }
        }
    /** Guarda lo anotado. Si el viaje está compartido, le pone id y nombre a lo nuevo y se lo manda al otro teléfono. */
    fun guardarAnotados(destino: String, fechaIda: String, lista: List<Anotado>) {
        val viejos = anotados(destino, fechaIda)
        val s = sincroDe(destino, fechaIda)
        val nuevos = if (s != null) conIdsYQuien(viejos, lista, s.yo) else {
            /* 💳 lo de la tarjeta de Mariela siempre lleva id: así Mis cosas sabe cuál es cuál */
            val ids = com.miplata.kotlin.nucleo.ViajeCompartido.idsEnOrden(lista.size)
            lista.mapIndexed { i, a -> if (a.mariela && a.id.isEmpty()) a.copy(id = ids[i]) else a }
        }
        ponerAnotados(destino, fechaIda, nuevos)
        s?.subirGastos(viejos, nuevos)
    }
    /** 🤝 Lo que hay que devolverle a Mariela, por viaje, para pasárselo a Mis cosas. */
    fun deudasPorViaje(): Map<String, List<com.miplata.kotlin.nucleo.DeudaMia>> =
        (crudo["gastado"] as? JsonObject).orEmpty().mapValues { (viaje, l) ->
            (l as? JsonArray).orEmpty().mapNotNull { e -> (e as? JsonObject)?.let { Anotado.desde(it) } }
                .filter { it.mariela && it.monto > 0 && it.id.isNotEmpty() }
                .map { a -> com.miplata.kotlin.nucleo.DeudaMia(a.id, viaje, a.n, Math.round(a.pesos).toDouble(), a.fecha,
                    a.vence.ifEmpty { com.miplata.kotlin.nucleo.LeDebo.venceDe(a.fecha) }) }
        }
    /** Solo guarda en el teléfono (lo que llega del otro teléfono, o al preparar para compartir). */
    fun ponerAnotados(destino: String, fechaIda: String, lista: List<Anotado>) = cambiar { o ->
        val todos = (o["gastado"] as? JsonObject) ?: JsonObject(emptyMap())
        JsonObject(o + ("gastado" to JsonObject(todos + (claveViaje(destino, fechaIda) to JsonArray(lista.map { it.aJson() })))))
    }

    /** 📅 Cambió la fecha de salida: lo anotado y la plata en el bolsillo pasan a la fecha nueva (si ahí no había nada). */
    fun mudarFecha(destino: String, antes: String, ahora: String) {
        val de = claveViaje(destino, antes); val a = claveViaje(destino, ahora)
        if (de == a) return
        val gastado = (crudo["gastado"] as? JsonObject).orEmpty()
        val bolsillos = (crudo["bolsillo"] as? JsonObject).orEmpty()
        val mudaGastos = (gastado[de] as? JsonArray).orEmpty().isNotEmpty() && (gastado[a] as? JsonArray).orEmpty().isEmpty()
        val mudaBolsillo = bolsillos[de] != null && bolsillos[a] == null
        if (!mudaGastos && !mudaBolsillo) return
        cambiar { o -> JsonObject(o +
            /* la fecha vieja queda vacía (no se borra): así Mis cosas se entera de que esas deudas ahora van con la nueva */
            (if (mudaGastos) mapOf("gastado" to JsonObject(gastado + (a to gastado[de]!!) + (de to JsonArray(emptyList())))) else emptyMap()) +
            (if (mudaBolsillo) mapOf("bolsillo" to JsonObject(bolsillos - de + (a to bolsillos[de]!!))) else emptyMap())) }
    }

    /** 📥 Carga en el viaje abierto los datos que llegaron en un link. No duplica nada. Devuelve qué hizo, para avisar. */
    fun cargar(c: com.miplata.kotlin.nucleo.CargaViaje): String {
        val antes = Vacaciones.desde(crudo)
        val v = c.enElViaje(antes)
        if (Vacaciones.otros(crudo).none { it.destino == antes.destino && it.fechaIda == antes.fechaIda }) mudarFecha(v.destino, antes.fechaIda, v.fechaIda)
        guardarViaje(v)
        val b = bolsillo(v.destino, v.fechaIda)
        /* 💰 con el arranque, la cuenta empieza de nuevo desde esos pesos. Una sola vez, y nunca si ya contaron la plata a mano:
           después manda lo que anoten en la app. Un link sin arranque solo acomoda lo que trae */
        val yaArranco = c.arranque > 0 && (b.arranco || b.donde.isNotEmpty())
        val reinicia = c.arranque > 0 && !yaArranco && !b.contado
        val nuevo = (if (yaArranco) b else b.copy(donde = c.donde.ifEmpty { b.donde }, arranco = b.arranco || c.arranque > 0))
            .let { if (reinicia) it.copy(inicio = if (Math.abs(fondo.total - c.arranque) < 1) emptyMap() else mapOf("ARS" to c.arranque)) else it }
            .let { if (c.prex > 0) it.copy(prex = c.prex) else it }
            .let { if (c.cambianAlla) it.copy(cambianAlla = true) else it }
        val (cambios0, compra) = if (yaArranco) b.cambios to com.miplata.kotlin.nucleo.CargaViaje.Compra.YA_ESTABA
            else if (nuevo.contado) nuevo.cambios to com.miplata.kotlin.nucleo.CargaViaje.Compra.NO_TOCADA else c.compra(nuevo.inicio, nuevo.cambios)
        fun quedan(l: List<com.miplata.kotlin.nucleo.EnElCamino.Cambio>) = quedaPorMoneda(nuevo.copy(cambios = l).conFondo(fondo.total), anotados(v.destino, v.fechaIda))
        val cambios = cambios0 + listOfNotNull(c.compraPerdida(quedan(cambios0), cambios0, v.dolar))
        /* las compras que ya anotaron quedan, y se descuentan de lo que falta */
        val listo = nuevo.copy(cambios = cambios, falta = if (yaArranco || c.falta.isEmpty()) nuevo.falta else nuevo.falta + c.faltaTras(cambios, quedan(cambios)))
        if (listo != b) guardarBolsillo(v.destino, v.fechaIda, listo)
        if (c.alojPagado && c.alojTotal > 0) {
            val lista = anotados(v.destino, v.fechaIda)
            val precio = com.miplata.kotlin.nucleo.LoQueQueda.precioDeCompra("USD", cambios, v.dolar).takeIf { it > 0 } ?: v.dolar
            val viejo = lista.firstOrNull { it.esAlojamiento }
            val pago = (viejo ?: Anotado("Alojamiento", 0.0, "USD", 0.0, c.fecha.ifEmpty { com.miplata.kotlin.nucleo.Fechas.hoy() },
                com.miplata.kotlin.nucleo.EnElCamino.Tipo.OTRO.clave, parada = com.miplata.kotlin.nucleo.EnElCamino.ALOJAMIENTO))
                .copy(monto = c.alojTotal, moneda = "USD", pesos = c.alojTotal * precio)
            val nueva = lista.filter { !it.esAlojamiento } + pago
            if (nueva != lista) guardarAnotados(v.destino, v.fechaIda, nueva)
        }
        if (c.hechos.isNotEmpty()) c.enLaLista(lista(v.fuera, v.enAuto, v.moneda)).let { if (it != lista(v.fuera, v.enAuto, v.moneda)) guardarLista(it) }
        /* 👛 lo contado va al final, con los pagos ya puestos, y una sola vez por link */
        val yaContados = (crudo["cargas"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        if (c.contaron.isNotEmpty() && c.id.isNotEmpty() && c.id !in yaContados) {
            val b2 = bolsillo(v.destino, v.fechaIda).copy(contado = true, prex = 0.0, falta = mapOf("USD" to 0.0, v.moneda to 0.0), cambianAlla = c.cambianAlla)
            guardarBolsillo(v.destino, v.fechaIda, b2.copy(inicio = com.miplata.kotlin.nucleo.LoQueQueda.inicioPara(c.contaron, anotados(v.destino, v.fechaIda).salioDe(b2), b2.cambios)))
            cambiar { JsonObject(it + ("cargas" to JsonArray((yaContados + c.id).map { x -> JsonPrimitive(x) }))) }
        }
        vuelta++
        return if (c.dolares > 0 && compra == com.miplata.kotlin.nucleo.CargaViaje.Compra.NO_TOCADA)
            "✓ Cargado. Ya tenías otros dólares cargados: esos no los toqué" else "✓ Listo, ya está todo cargado"
    }

    /* 👛 La plata en el bolsillo de cada viaje: con cuánto salen y los cambios de moneda que hicieron */
    fun bolsillo(destino: String, fechaIda: String): Bolsillo =
        bolsilloDe((crudo["bolsillo"] as? JsonObject)?.get(claveViaje(destino, fechaIda)) as? JsonObject)
    fun bolsilloDe(b: JsonObject?): Bolsillo {
        if (b == null) return Bolsillo()
        fun n(o: JsonObject, c: String) = (o[c] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        fun t(o: JsonObject, c: String) = (o[c] as? JsonPrimitive)?.contentOrNull ?: ""
        val inicio = (b["i"] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.doubleOrNull ?: 0.0 }
        val cambios = (b["c"] as? JsonArray).orEmpty().mapNotNull { e -> (e as? JsonObject)?.let {
            com.miplata.kotlin.nucleo.EnElCamino.Cambio(t(it, "de"), n(it, "md"), t(it, "a"), n(it, "ma"), t(it, "f")) } }
        return Bolsillo(inicio, cambios, (b["n"] as? JsonPrimitive)?.booleanOrNull == true,
            (b["f"] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.doubleOrNull ?: 0.0 }, t(b, "d"), (b["x"] as? JsonPrimitive)?.doubleOrNull, (b["a"] as? JsonPrimitive)?.booleanOrNull == true, (b["z"] as? JsonPrimitive)?.booleanOrNull == true)
    }
    fun bolsilloAJson(b: Bolsillo): JsonObject = JsonObject(mapOf("i" to JsonObject(b.inicio.mapValues { JsonPrimitive(it.value) }),
        "c" to JsonArray(b.cambios.map { JsonObject(mapOf("de" to JsonPrimitive(it.de), "md" to JsonPrimitive(it.montoDe),
            "a" to JsonPrimitive(it.a), "ma" to JsonPrimitive(it.montoA), "f" to JsonPrimitive(it.fecha))) })) + (if (b.contado) mapOf("n" to JsonPrimitive(true)) else emptyMap()) +
        (if (b.falta.isNotEmpty()) mapOf("f" to JsonObject(b.falta.mapValues { JsonPrimitive(it.value) })) else emptyMap()) +
        (if (b.donde.isNotEmpty()) mapOf("d" to JsonPrimitive(b.donde)) else emptyMap()) +
        (b.prex?.let { mapOf("x" to JsonPrimitive(it)) } ?: emptyMap()) + (if (b.arranco) mapOf("a" to JsonPrimitive(true)) else emptyMap()) +
        (if (b.cambianAlla) mapOf("z" to JsonPrimitive(true)) else emptyMap()))
    fun guardarBolsillo(destino: String, fechaIda: String, b: Bolsillo) {
        ponerBolsillo(destino, fechaIda, b)
        sincroDe(destino, fechaIda)?.subirBolsillo(bolsilloAJson(b))
    }
    fun ponerBolsillo(destino: String, fechaIda: String, b: Bolsillo) = cambiar { o ->
        val todos = (o["bolsillo"] as? JsonObject) ?: JsonObject(emptyMap())
        JsonObject(o + ("bolsillo" to JsonObject(todos + (claveViaje(destino, fechaIda) to bolsilloAJson(b)))))
    }

    /* 🛣️ "Ya los tengo": la plata para volver. Vale para el viaje que vuelve ese día, y se comparte (lo puede tocar cualquiera de los dos) */
    fun volverListo(fechaVuelta: String): Boolean = (crudo["volver"] as? JsonObject)?.let {
        fechaVuelta.isNotEmpty() && (it["f"] as? JsonPrimitive)?.contentOrNull == fechaVuelta && (it["ok"] as? JsonPrimitive)?.booleanOrNull == true } == true
    fun guardarVolverListo(fechaVuelta: String, si: Boolean) {
        val j = JsonObject(mapOf("f" to JsonPrimitive(fechaVuelta), "ok" to JsonPrimitive(si)))
        ponerVolver(j); sincro?.takeIf { it.esElAbierto || it.viaje?.fechaVuelta == fechaVuelta }?.subirVolver(j)
    }
    fun ponerVolver(j: JsonObject) = cambiar { JsonObject(it + ("volver" to j)) }

    /* ✕ Lo que sacaron del plan porque no lo gastan (las claves son de nucleo/DiaPorDia). Vale para el viaje que sale ese día, y se comparte */
    fun sacados(fechaIda: String): Set<String> = (crudo["sacados"] as? JsonObject)?.takeIf { fechaIda.isNotEmpty() && (it["f"] as? JsonPrimitive)?.contentOrNull == fechaIda }
        ?.let { (it["l"] as? JsonArray).orEmpty().mapNotNull { x -> (x as? JsonPrimitive)?.contentOrNull }.toSet() }.orEmpty()
    fun guardarSacados(fechaIda: String, l: Set<String>) {
        val j = JsonObject(mapOf("f" to JsonPrimitive(fechaIda), "l" to JsonArray(l.sorted().map { JsonPrimitive(it) })))
        ponerSacados(j); sincro?.takeIf { it.esElAbierto }?.subirSacados(j)
    }
    fun ponerSacados(j: JsonObject) = cambiar { JsonObject(it + ("sacados" to j)) }

    /* 🧳 La lista para salir (una sola, se reusa de viaje en viaje) y 📇 los documentos (sus fotos van en la carpeta "documentos") */
    fun lista(fuera: Boolean, enAuto: Boolean, moneda: String) = com.miplata.kotlin.nucleo.ListaSalir.desde(crudo, fuera, enAuto, moneda)
    /** Guarda la lista. Si el viaje está compartido, le pone id a lo nuevo, anota quién tildó y se lo manda al otro teléfono. */
    fun guardarLista(l: com.miplata.kotlin.nucleo.ListaSalir) {
        val s = sincro?.takeIf { it.activo }
        if (s == null) { ponerLista(l); return }
        val vieja = com.miplata.kotlin.nucleo.ListaSalir.leer(crudo[com.miplata.kotlin.nucleo.ListaSalir.CLAVE] as? JsonObject)
            ?: com.miplata.kotlin.nucleo.ListaSalir(emptyList())
        val nueva = com.miplata.kotlin.nucleo.ViajeCompartido.conQuien(vieja, com.miplata.kotlin.nucleo.ViajeCompartido.conIds(l), s.yo)
        ponerLista(nueva)
        s.subirLista(vieja, nueva)
    }
    /** Solo guarda en el teléfono. */
    fun ponerLista(l: com.miplata.kotlin.nucleo.ListaSalir) = cambiar { JsonObject(it + (com.miplata.kotlin.nucleo.ListaSalir.CLAVE to l.aJson())) }
    val documentos: List<com.miplata.kotlin.nucleo.Documento> get() = com.miplata.kotlin.nucleo.Documentos.leer(crudo)
    fun guardarDocumentos(l: List<com.miplata.kotlin.nucleo.Documento>) = cambiar { JsonObject(it + (com.miplata.kotlin.nucleo.Documentos.CLAVE to com.miplata.kotlin.nucleo.Documentos.aJson(l))) }

    /** Trae los viajes de Mis cosas (el abierto y los otros) y los pone acá. Lo de Mis cosas no se toca. */
    fun traerViajes(deMiPlata: JsonObject) {
        val codigo = sincro?.codigo ?: ""; val compartido = sincro?.viaje
        cambiarYRecargar { o -> ViajeMarcado.conservar(JsonObject(o + deMiPlata.filterKeys { it == Vacaciones.CLAVE || it == Vacaciones.CLAVE_OTROS } + ("migrado" to JsonPrimitive(true))), codigo, compartido) }
    }
    fun marcarMigrado() = cambiar { JsonObject(it + ("migrado" to JsonPrimitive(true))) }
}
