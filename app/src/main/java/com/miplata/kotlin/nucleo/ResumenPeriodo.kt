package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* Resumen del período que se cierra: cuánto gastaste, cuánto te quedó, en qué se fue
   y tus días mejores y peores. Se arma justo antes de empezar el período nuevo. */
data class ResumenPeriodo(
    val inicio: String, val fin: String,
    val gastado: Double,                          // gastos del día a día (sin metas ni "me deben")
    val quedo: Double,                            // saldo al cerrar
    val ahorro: Double?,                          // lo que juntó el fondo de ahorro (si está activo)
    val diasSinGastos: Int, val dias: Int,
    val peorDia: Pair<String, Double>?,           // el día que más gastaste
    val categorias: List<Pair<String, Double>>,   // de mayor a menor
    val gastadoAnterior: Double?,                 // lo gastado el período anterior, para comparar
    val visto: Boolean = false,
) {
    /** Diferencia con el período anterior en % (positivo = gastaste más). */
    val cambio: Double? get() = gastadoAnterior?.takeIf { it > 0 }?.let { (gastado - it) / it * 100 }

    fun aJson(): JsonObject = JsonObject(buildMap {
        put("inicio", JsonPrimitive(inicio)); put("fin", JsonPrimitive(fin))
        put("gastado", num(redondear2(gastado))); put("quedo", num(redondear2(quedo)))
        ahorro?.let { put("ahorro", num(redondear2(it))) }
        put("sinGastos", JsonPrimitive(diasSinGastos)); put("dias", JsonPrimitive(dias))
        peorDia?.let { put("peorDia", JsonPrimitive(it.first)); put("peorMonto", num(redondear2(it.second))) }
        put("cats", JsonArray(categorias.map { (c, m) -> JsonObject(mapOf("c" to JsonPrimitive(c), "m" to num(redondear2(m)))) }))
        gastadoAnterior?.let { put("anterior", num(redondear2(it))) }
        put("visto", JsonPrimitive(visto))
    })

    companion object {
        const val CLAVE = "ultimoResumen"

        fun de(S: Estado, c: Calculo, hoy: String, anterior: JsonObject?): ResumenPeriodo {
            val gastos = S.spent.filter { it.cuentaEnDia && it.amt > 0 }
            val porDia = gastos.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.amt } }
            val desde = Fechas.dia(S.start)
            val hasta = minOf(Fechas.dia(S.end), Fechas.dia(hoy))
            val dias = if (hasta >= desde) (hasta - desde + 1).toInt() else 0
            val sinGastos = (0 until dias).count { (porDia[Fechas.iso(desde + it)] ?: 0.0) < 0.005 }
            val cats = gastos.groupBy { it.cat?.takeIf { c -> c.isNotBlank() } ?: "Sin categoría" }
                .map { (k, l) -> k to l.sumOf { it.amt } }.sortedByDescending { it.second }
            return ResumenPeriodo(S.start, S.end, gastos.sumOf { it.amt }, c.saldo,
                if (c.fondo.activo && !Dique.sinDatos(S, hoy)) c.fondo.ahorroPeriodo else null, sinGastos, dias,
                porDia.maxByOrNull { it.value }?.toPair(), cats,
                (anterior?.get("gastado") as? JsonPrimitive)?.doubleOrNull)
        }

        fun desdeJson(o: JsonElement?): ResumenPeriodo? {
            val x = o as? JsonObject ?: return null
            fun d(k: String) = (x[k] as? JsonPrimitive)?.doubleOrNull
            fun t(k: String) = (x[k] as? JsonPrimitive)?.contentOrNull
            return runCatching {
                ResumenPeriodo(t("inicio") ?: "", t("fin") ?: "", d("gastado") ?: 0.0, d("quedo") ?: 0.0, d("ahorro"),
                    d("sinGastos")?.toInt() ?: 0, d("dias")?.toInt() ?: 0,
                    t("peorDia")?.let { it to (d("peorMonto") ?: 0.0) },
                    (x["cats"] as? JsonArray).orEmpty().mapNotNull { e -> (e as? JsonObject)?.let {
                        ((it["c"] as? JsonPrimitive)?.contentOrNull ?: "") to ((it["m"] as? JsonPrimitive)?.doubleOrNull ?: 0.0) } },
                    d("anterior"), (x["visto"] as? JsonPrimitive)?.booleanOrNull ?: false)
            }.getOrNull()
        }
    }
}
