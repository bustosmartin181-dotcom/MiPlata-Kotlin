package com.miplata.kotlin.nucleo

import java.net.URLEncoder

/* 🧪 El simulador de vacaciones es una página web aparte (docs/simulador, se abre desde Ajustes de Mis vacaciones).
   La app le pasa de dónde salen, cuánto rinde el auto y las cotizaciones, para no cargarlas de nuevo.
   Va después del "#": esa parte queda en el teléfono, el navegador no se la manda al servidor. */
object SimuladorWeb {
    const val PAGINA = "https://bustosmartin181-dotcom.github.io/MiPlata-Kotlin/simulador/"

    /** [tema] = "claro", "oscuro" o "" (el del teléfono). Lo que falta no se manda y la página usa lo suyo. */
    fun link(v: Vacaciones, c: Divisas.Cotizaciones?, tema: String = ""): String {
        val p = mutableListOf("app" to "1")
        v.lugarDesde?.let { p += "n" to Ruta.corto(it.nombre); p += "la" to it.lat.toString(); p += "lo" to it.lon.toString() }
        v.viaje?.let {
            if (it.kmPorLitro > 0) p += "kml" to it.kmPorLitro.toString()
            if (it.precioLitro > 0) p += "litro" to it.precioLitro.toString()
        }
        if (c != null && c.oficial > 0) {
            p += "usd" to c.oficial.toString()
            c.pesosPor.forEach { (m, n) -> if (m != "USD" && n > 0) p += m to n.toString() }
            p += "f" to c.fecha
        }
        if (tema.isNotEmpty()) p += "tema" to tema
        return PAGINA + "#" + p.joinToString("&") { (k, x) -> k + "=" + URLEncoder.encode(x, "UTF-8").replace("+", "%20") }
    }
}
