package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* El estado de la app. Mismo formato que las copias .json de Mi plata (versión web/Capacitor),
   así una copia vieja se importa tal cual y se puede volver a exportar. */

data class Aumento(val amt: Double, val desde: String?)

/** Cuotas de un gasto importante. compra = lo que costó todo (0 si no se cargó). */
data class Cuotas(val actual: Int, val total: Int, val compra: Double = 0.0)

/** Cuentas de las cuotas (la ventanita "Es en cuotas"). */
object CuentaCuotas {
    /** Valor de cada cuota sin interés: el total dividido en partes iguales, redondeado. */
    fun valor(compra: Double, cuotas: Int): Double =
        if (compra <= 0 || cuotas < 1) 0.0 else Math.round(compra / cuotas).toDouble()
    /** Cuánto falta pagar contando la cuota de este mes si todavía no está pagada. */
    fun falta(valorCuota: Double, actual: Int, total: Int, pagadaEsta: Boolean): Double =
        valorCuota * (maxOf(0, total - actual) + if (pagadaEsta) 0 else 1)
    /** Cuotas pagadas hasta ahora (las anteriores + la de este mes si ya la pagaste). */
    fun pagadas(actual: Int, pagadaEsta: Boolean): Int = (actual - 1).coerceAtLeast(0) + if (pagadaEsta) 1 else 0
}

data class Item(
    val n: String = "",
    val a: Double = 0.0,
    val p: Boolean = false,          // pagado
    val d: String? = null,           // fecha desde la que se descuenta (gasto agregado a mitad de período)
    val x: List<Aumento> = emptyList(), // aumentos con fecha
    val f: Boolean? = null,          // false = no se repite el mes que viene
    val v: Boolean? = null,          // true = el monto cambia cada mes
    val q: Cuotas? = null,
    val extra: JsonObject = JsonObject(emptyMap()), // otros datos (alias de MP, código, IPC...) que se conservan
)

/** "Mis planes": un gasto que tenés en la cabeza (arreglar el radiador, comprar algo).
    Desactivado no toca tus números. Activado funciona como un gasto prioritario: se descuenta
    desde el día que lo activás. Se puede repartir en varios meses (una cuota por período). */
data class Plan(
    val id: Long,
    val n: String,
    val total: Double,
    val meses: Int = 1,
    val activo: Boolean = false,
    val desde: String? = null,       // día desde el que se descuenta en este período (null = desde el cobro)
    val hechas: Int = 0,             // cuotas de períodos anteriores ya descontadas
    val p: Boolean = false,          // pagado este período
    val fin: Boolean = false,        // cumplido: ya se descontaron todas las cuotas
    val pMed: String? = null,        // con qué se pagó (si al marcarlo pagado bajó una cuenta): "ef" o "mp"
    val pMonto: Double = 0.0,        // cuánto bajó esa cuenta (vuelve si se marca pendiente)
    val prox: Boolean = false,       // reservado para el mes que viene: se activa solo al cobrar
    val cta: String? = null,         // 💰 cuenta donde guardás aparte la plata del plan (ej. "Radiador"); null = en Mercado Pago
) {
    private val m get() = meses.coerceAtLeast(1)
    private val cuotaComun get() = Math.round(total / m).toDouble()
    /** Lo que se descuenta en este período (la última cuota redondea para que cierre justo). */
    val cuota: Double get() = if (hechas >= m - 1) total - cuotaComun * (m - 1) else cuotaComun
    val cuotaNumero: Int get() = (hechas + 1).coerceAtMost(m)
}

data class Movimiento(
    val id: Long,
    val date: String,
    val amt: Double,
    val note: String = "",
    val cat: String? = null,
    val meta: Long? = null,          // aporte a una meta
    val dev: Int = 0,                // 1 = me lo devuelven, 2 = ya me lo devolvieron
    val extra: JsonObject = JsonObject(emptyMap()),
) {
    val esMeta get() = meta != null && meta != 0L
    val cuentaEnDia get() = !esMeta && dev == 0
    val cuentaEnSaldo get() = !esMeta && dev != 2
}

data class Ajuste(val amt: Double, val desde: String?, val date: String? = null, val note: String = "", val id: Long = 0)

/** ext: lo que sumaban los ajustes al día cuando se recalibró. Si está, la plata que entra después
    (aguinaldo a tus días, recomposiciones) también sube el día; si no (datos viejos), el día queda fijo como antes. */
data class Recal(val day: Int?, val base: Double, val obj: Boolean = false, val ext: Double? = null,
                 /** Lo que ya se había gastado ese día al recalibrar (se suma a ese día nada más). */
                 val ya: Double = 0.0)

data class UsoFondo(val id: Long, val date: String, val amt: Double, val note: String = "", val para: String = "hoy")

data class CambioTasa(val desde: String, val tasa: Double, val antes: Double)

data class Cuenta(val n: String, val m: Double, val excluida: Boolean = false)

data class Ingreso(val cat: String, val a: Double)

data class Proximo(val n: String, val a: Double)

data class Debe(val id: Long, val date: String, val amt: Double, val note: String)

data class Meta(val id: Long, val n: String, val t: Double, val g0: Double, val f: String)

data class Estado(
    val sueldo: Double = 0.0,
    val previo: Double = 0.0,
    val start: String,
    val end: String,
    val items: List<Item> = emptyList(),
    val spent: List<Movimiento> = emptyList(),
    val recal: Recal? = null,
    val ajustes: List<Ajuste> = emptyList(),
    val cuentas: List<Cuenta> = emptyList(),
    val metas: List<Meta> = emptyList(),
    val planes: List<Plan> = emptyList(),
    val ingresos: List<Ingreso> = emptyList(),
    val proximos: List<Proximo> = emptyList(),
    val objetivo: Double = 0.0,
    val objetivoDesde: String = "",
    val aviso: Double? = null,
    val modoFondo: Boolean = false,
    val fondoDesde: String = "",
    val fondoExceso: String = "",
    /** Desde qué día del mes lo que sobra se reparte en los días que quedan, en vez de ir al fondo (0 = nunca). */
    val sobraReparteDia: Int = 0,
    /** Distribuir los gastos anotados desde el día 29 entre los días restantes del período. */
    val reparteGastosDesde29: Boolean = false,
    /** Fin de mes: "dia" = desde el día [finMesDia] del mes; "dias" = los últimos [finMesN] días antes de cobrar. */
    val finMesModo: String = "dia",
    val finMesDia: Int = 29,
    val finMesN: Int = 5,
    /** Ventanita "¿Lo repartís?": "todos" = en cada gasto; "grandes" = solo si pasa lo que te queda del día;
        "nunca" = se reparten todos sin preguntar. */
    val finMesAviso: String = "grandes",
    /** Los gastos anotados antes de prender la ventanita (id ≤ corte) se siguen repartiendo como antes. */
    val finMesCorte: Long = Long.MAX_VALUE,
    val fondoUsos: List<UsoFondo> = emptyList(),
    val fondoPrev: Double = 0.0,
    val fondoRetirado: Double = 0.0,
    val rendOn: Boolean = false,
    val rendDesde: String = "",
    val rendPrev: Double = 0.0,
    val rendTasa: Double = 0.0,
    /** La tasa se baja sola de internet (Mercado Fondo). Si la cambiás a mano, se apaga. */
    val rendTasaAuto: Boolean = true,
    /** Cambios de tasa: (desde qué día, tasa nueva, tasa de antes). Cada tasa vale desde su día, sin tocar los días que ya pasaron. */
    val rendTasas: List<CambioTasa> = emptyList(),
    val rendEnMP: Boolean = false,
    val rendDispOn: Boolean = false,
    val rendDispDesde: String = "",
    val resPasado: Double = 0.0,
    val resAviso: Boolean = true,
    val resHora: String = "22:00",
    val nombre: String = "",
    val meDeben: List<Debe> = emptyList(),
    val pin: String = "",
    val salt: String = "",
    val pinApp: Boolean = true,
    val tema: String = "auto",
    val color: String = "verde",
    val ocultar: Boolean = false,
    val recOn: Boolean = false,
    val recHora: String = "21:00",
    val demo: Boolean = false,
    /** Todo el JSON original: lo que esta versión todavía no usa se conserva al guardar. */
    val crudo: JsonObject = JsonObject(emptyMap()),
) {
    companion object {
        /** sobraReparteDia = 99: repartir lo que sobra desde el cobro (todo el mes) */
        const val REPARTE_TODO = 99
        private val CLAVES_ITEM = setOf("n", "a", "p", "d", "x", "f", "v", "q")
        private val CLAVES_MOV = setOf("id", "date", "amt", "note", "cat", "meta", "dev")

        fun desdeJson(o: JsonObject): Estado = Estado(
            sueldo = o["sueldo"].num(),
            previo = o["previo"].num(),
            start = o["start"].texto() ?: "",
            end = o["end"].texto() ?: "",
            items = o.lista("items").map { i ->
                Item(
                    n = i["n"].texto() ?: "",
                    a = i["a"].num(),
                    p = i["p"].verdadero(),
                    d = i["d"].texto()?.takeIf { it.isNotEmpty() },
                    x = i.lista("x").map { Aumento(it["amt"].num(), it["desde"].texto()?.takeIf { s -> s.isNotEmpty() }) },
                    f = (i["f"] as? JsonPrimitive)?.booleanOrNull,
                    v = (i["v"] as? JsonPrimitive)?.booleanOrNull,
                    q = (i["q"] as? JsonObject)?.let { Cuotas(it["actual"].num().toInt(), it["total"].num().toInt(), it["compra"].num()) },
                    extra = JsonObject(i.filterKeys { it !in CLAVES_ITEM }),
                )
            },
            spent = o.lista("spent").map { e ->
                Movimiento(
                    id = e["id"].num().toLong(),
                    date = e["date"].texto() ?: "",
                    amt = e["amt"].num(),
                    note = e["note"].texto() ?: "",
                    cat = e["cat"].texto(),
                    meta = if (e["meta"].verdadero()) e["meta"].num().toLong().let { if (it == 0L) 1L else it } else null,
                    dev = e["dev"].num().toInt(),
                    extra = JsonObject(e.filterKeys { it !in CLAVES_MOV }),
                )
            },
            recal = (o["recal"] as? JsonObject)?.let {
                Recal(day = (it["day"] as? JsonPrimitive)?.doubleOrNull?.toInt(), base = it["base"].num(), obj = it["obj"].verdadero(), ya = it["ya"].num(),
                    ext = (it["ext"] as? JsonPrimitive)?.doubleOrNull)
            },
            ajustes = o.lista("ajustes").map {
                Ajuste(it["amt"].num(), it["desde"].texto()?.takeIf { s -> s.isNotEmpty() }, it["date"].texto(), it["note"].texto() ?: "", it["id"].num().toLong())
            },
            cuentas = o.lista("cuentas").map { Cuenta(it["n"].texto() ?: "", it["m"].num(), it["x"].verdadero()) },
            metas = o.lista("metas").map { Meta(it["id"].num().toLong(), it["n"].texto() ?: "", it["t"].num(), it["g0"].num(), it["f"].texto() ?: "") },
            planes = o.lista("planes").map {
                Plan(it["id"].num().toLong(), it["n"].texto() ?: "", it["total"].num(), it["meses"].num().toInt().coerceAtLeast(1),
                    it["activo"].verdadero(), it["desde"].texto()?.takeIf { s -> s.isNotEmpty() }, it["hechas"].num().toInt(),
                    it["p"].verdadero(), it["fin"].verdadero(), it["pMed"].texto(), it["pMonto"].num(), it["prox"].verdadero(),
                    it["cta"].texto()?.takeIf { s -> s.isNotBlank() })
            },
            ingresos = o.lista("ingresos").map { Ingreso(it["cat"].texto() ?: "Sueldo", it["a"].num()) },
            proximos = o.lista("proximos").map { Proximo(it["n"].texto() ?: "", it["a"].num()) },
            objetivo = o["objetivo"].num(),
            objetivoDesde = o["objetivoDesde"].texto() ?: "",
            aviso = (o["aviso"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { (it as JsonElement).num() },
            modoFondo = o["modoFondo"].verdadero(),
            fondoDesde = o["fondoDesde"].texto() ?: "",
            fondoExceso = o["fondoExceso"].texto() ?: "",
            sobraReparteDia = o["sobraReparteDia"].num().toInt(),
            reparteGastosDesde29 = (o["reparteGastosDesde29"] as? JsonPrimitive)?.booleanOrNull == true,
            finMesModo = o["finMesModo"].texto()?.takeIf { it == "dia" || it == "dias" } ?: "dia",
            finMesDia = (o["finMesDia"] as? JsonPrimitive)?.doubleOrNull?.toInt()?.coerceIn(1, 31) ?: 29,
            finMesN = (o["finMesN"] as? JsonPrimitive)?.doubleOrNull?.toInt()?.coerceIn(1, 31) ?: 5,
            finMesAviso = o["finMesAviso"].texto()?.takeIf { it in setOf("todos", "grandes", "nunca") }
                ?: (if ((o["finMesPreg"] as? JsonPrimitive)?.booleanOrNull == false) "nunca" else "grandes"),
            finMesCorte = (o["finMesCorte"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: Long.MAX_VALUE,
            fondoUsos = o.lista("fondoUsos").map {
                UsoFondo(it["id"].num().toLong(), it["date"].texto() ?: "", it["amt"].num(), it["note"].texto() ?: "", it["para"].texto() ?: "hoy")
            },
            fondoPrev = o["fondoPrev"].num(),
            fondoRetirado = o["fondoRetirado"].num(),
            rendOn = o["rendOn"].verdadero(),
            rendDesde = o["rendDesde"].texto() ?: "",
            rendPrev = o["rendPrev"].num(),
            rendTasa = o["rendTasa"].num(),
            rendTasaAuto = (o["rendTasaAuto"] as? JsonPrimitive)?.booleanOrNull != false,
            rendTasas = o.lista("rendTasas").map { CambioTasa(it["d"].texto() ?: "", it["t"].num(), it["a"].num()) }.filter { it.desde.isNotEmpty() }.sortedBy { it.desde },
            rendEnMP = o["rendEnMP"].verdadero(),
            rendDispOn = o["rendDispOn"].verdadero(),
            rendDispDesde = o["rendDispDesde"].texto() ?: "",
            resPasado = o["resPasado"].num(),
            resAviso = (o["resAviso"] as? JsonPrimitive)?.booleanOrNull != false,
            resHora = o["resHora"].texto()?.takeIf { Regex("""\d{1,2}:\d{2}""").matches(it) } ?: "22:00",
            nombre = o["nombre"].texto() ?: "",
            meDeben = o.lista("meDeben").map { Debe(it["id"].num().toLong(), it["date"].texto() ?: "", it["amt"].num(), it["note"].texto() ?: "") },
            pin = o["pin"].texto() ?: "",
            salt = o["salt"].texto() ?: "",
            pinApp = (o["pinApp"] as? JsonPrimitive)?.booleanOrNull != false,
            tema = o["tema"].texto()?.takeIf { it in setOf("auto", "claro", "oscuro") } ?: "auto",
            color = o["color"].texto()?.takeIf { it.isNotEmpty() } ?: "verde",
            ocultar = (o["ocultar"] as? JsonPrimitive)?.booleanOrNull == true,
            recOn = (o["recOn"] as? JsonPrimitive)?.booleanOrNull == true,
            recHora = o["recHora"].texto()?.takeIf { Regex("""\d{1,2}:\d{2}""").matches(it) } ?: "21:00",
            demo = o["demo"].verdadero(),
            crudo = o,
        )
    }
}
