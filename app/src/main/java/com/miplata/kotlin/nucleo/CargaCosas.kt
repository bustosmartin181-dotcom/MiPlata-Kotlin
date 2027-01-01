package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 📥 Datos que llegan listos en un link privado, para no tener que escribirlos. Van en el link y no en el programa, porque el
   programa es público. SUMA lo que falta: lo que ya está puesto en la app no se toca. Cada link se carga una sola vez. */
data class CargaCosas(val id: String, val dique: Pair<String, Double>?, val compras: List<Nueva>, val noVan: List<String>,
                      val unaVez: List<Pair<String, Double>>, val recordar: List<Recordatorios.Propio>,
                      /** El cobro para el que son [noVan] y [unaVez] ("2027-01-07"). */
                      val para: String,
                      /** La plata disponible, en $0 hasta ese cobro, y los rendimientos apagados. */
                      val enCero: Boolean = false,
                      /** Ningún compañero del taller queda con plata a favor, y el que está dos veces queda una. */
                      val alDia: Boolean = false) {
    /** [era]: cómo se llamaba el gasto que pasa a ser esta compra (vacío = es nueva). */
    data class Nueva(val compra: Compras.Compra, val era: String)

    fun yaEsta(o: JsonObject) = (o[CLAVE] as? JsonArray).orEmpty().any { it.texto() == id }
    private fun preparaMes(o: JsonObject) = o["end"].texto() == para && (noVan.isNotEmpty() || unaVez.isNotEmpty())

    fun aplicar(viejo: JsonObject, hoy: String): JsonObject {
        if (yaEsta(viejo)) return viejo
        var o = viejo
        if (dique != null && !Dique.desde(o).on) {
            val S = Estado.desdeJson(o)
            o = Dique.configurar(o, hoy, dique.first, 0.0, dique.second, S.sobraReparteDia != Estado.REPARTE_TODO, if (S.modoFondo) null else 0.0)
        }
        compras.forEach { n ->
            val S = Estado.desdeJson(o)
            if (S.items.any { Compras.grupo(it) == n.compra.grupo && it.n.equals(n.compra.nombre, true) }) return@forEach
            o = Compras.poner(o, S.items.indexOfFirst { n.era.isNotEmpty() && Compras.grupo(it) == null && it.n.trim().equals(n.era, true) }.takeIf { it >= 0 }, n.compra, hoy)
        }
        if (preparaMes(o)) {
            val f = Preparar.filas(o).map { x -> if (noVan.any { it.equals(x.nombre.trim(), true) }) x.copy(va = false) else x }
            val faltan = unaVez.filter { u -> f.none { it.nombre.trim().equals(u.first, true) } }.map { Preparar.Fila(Preparar.NUEVO, it.first, it.second, true, false) }
            o = Preparar.guardar(o, f + faltan, Preparar.sueldo(o))
        }
        if (alDia) o = saldarFavores(unirRepetidos(o), hoy)                 // antes de poner en cero: así el saldo cierra justo
        if (enCero && o["end"].texto() == para) o = EnCero.poner(o, hoy, true)
        val c = Recordatorios.config(o)
        val mas = recordar.filter { r -> c.propios.none { it.n.equals(r.n, true) } }
        if (mas.isNotEmpty()) o = Recordatorios.poner(o, c.copy(propios = c.propios + mas))
        return JsonObject(o + (CLAVE to JsonArray((o[CLAVE] as? JsonArray).orEmpty() + JsonPrimitive(id))))
    }

    companion object {
        const val CLAVE = "cargas"
        /** Lo que va en el link justo antes de los datos. */
        const val MARCA = "cosas="

        fun leer(texto: String): CargaCosas? = runCatching {
            val b = Regex(MARCA + "([A-Za-z0-9_-]{8,6000})").find(texto)?.groupValues?.get(1) ?: return null
            val o = Json.parseToJsonElement(String(java.util.Base64.getUrlDecoder().decode(b))).jsonObject
            fun lista(c: String) = (o[c] as? JsonArray).orEmpty().take(20)
            fun JsonObject.t(c: String) = (this[c].texto() ?: "").trim().take(60)
            fun JsonObject.n(c: String) = this[c].num().takeIf { it.isFinite() && it > 0 } ?: 0.0
            fun fecha(x: String) = x.takeIf { runCatching { java.time.LocalDate.parse(it) }.isSuccess } ?: ""
            CargaCosas(o.t("id").ifEmpty { return null }, (o["dique"] as? JsonObject)?.let { it.t("n") to it.n("m") }?.takeIf { it.first.isNotEmpty() && it.second > 0 },
                lista("compras").mapNotNull { e -> val x = e.jsonObject
                    val c = Compras.Compra(x.t("g").ifEmpty { Compras.GOCUOTAS }, x.t("n"), x.t("q"), x.n("m"), x.n("c").toInt(), x.n("de").toInt(), fecha(x.t("v")), -1, x.n("md"), fecha(x.t("v1")))
                    Nueva(c, x.t("era")).takeIf { c.nombre.isNotEmpty() && c.monto > 0 && c.proxima in 1..c.total && c.total in 2..60 && c.vence.isNotEmpty() } },
                lista("noVan").mapNotNull { it.texto() }, lista("unaVez").map { it.jsonObject }.map { it.t("n") to it.n("m") }.filter { it.first.isNotEmpty() && it.second > 0 },
                lista("recordar").mapIndexedNotNull { i, e -> val x = e.jsonObject
                    Recordatorios.Propio(20_000_000_000L + Math.abs((x.t("n") + i).hashCode()), x.t("n"), fecha(x.t("d")), x.t("h").takeIf { Regex("\\d\\d:\\d\\d").matches(it) } ?: "10:00").takeIf { it.n.isNotEmpty() && it.dia.isNotEmpty() } },
                fecha(o.t("para")), o["cero"].verdadero(), o["aldia"].verdadero())
        }.getOrNull()
    }
}
