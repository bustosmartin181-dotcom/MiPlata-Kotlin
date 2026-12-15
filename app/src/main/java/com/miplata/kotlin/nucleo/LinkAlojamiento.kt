package com.miplata.kotlin.nucleo

import java.net.HttpURLConnection
import java.net.URL

/* 🏡 El link del alojamiento elegido (Airbnb, Booking…): se pega o se comparte desde la app del sitio,
   queda guardado en el viaje y se abre con un toque. Si la página dice dónde queda, la ruta va hasta la puerta. */
object LinkAlojamiento {

    /** Lo que llegó al compartir o pegar: el link y, si vino, el nombre del lugar ("Cabaña en Las Grutas"). */
    data class Compartido(val link: String, val nombre: String)

    /** Cómo se muestra cada sitio: nombre, color de la marca (ARGB) y la letra del círculo. */
    data class Sitio(val nombre: String, val color: Long, val letra: String)

    private val URL_RE = Regex("""https?://[^\s"'<>]+""")

    /** Frases con que las apps acompañan el link y que no son el nombre del lugar. */
    private val RELLENO = listOf(
        Regex("""(?i)^(mir[aá]|ech[aá] un vistazo a|fijate|check out|take a look at)\s.*?(airbnb|booking(\.com)?|alojamiento|propiedad|lugar|place|listing)\s*[:!.]?\s*"""),
        Regex("""(?i)^(en|on)\s+(airbnb|booking(\.com)?)\s*[:!.]?\s*"""),
    )

    /** Saca el link (y el nombre, si vino) de un texto compartido o pegado. null = no hay ningún link. */
    fun extraer(texto: String): Compartido? {
        val m = URL_RE.find(texto) ?: return null
        val link = m.value.trimEnd('.', ',', ')', ';', '!', '?')
        var nombre = texto.replace(URL_RE, "\n").lines().map { l ->
            var t = l.trim()
            RELLENO.forEach { t = t.replace(it, "").trim() }
            t.trim(' ', ':', '-', '–', '—', '"', '“', '”').replace(Regex("""\s+"""), " ")
        }.filter { it.length >= 3 }.distinct().joinToString(" · ")
        if (nombre.length > 140) nombre = nombre.take(140).substringBeforeLast(' ') + "…"
        return Compartido(link, nombre)
    }

    /** El dominio sin "www." ("airbnb.com.ar"). */
    fun dominio(link: String): String = runCatching { URL(link).host.removePrefix("www.").removePrefix("m.") }.getOrDefault("")

    /** De qué sitio es el link, para el círculo de color y el botón "Abrir en …". */
    fun sitio(link: String): Sitio {
        val d = dominio(link).lowercase()
        return when {
            "airbnb" in d || "abnb.me" in d -> Sitio("Airbnb", 0xFFFF385C, "a")
            "booking" in d -> Sitio("Booking", 0xFF003B95, "B")
            "despegar" in d -> Sitio("Despegar", 0xFF4300D2, "d")
            "mercadolibre" in d -> Sitio("Mercado Libre", 0xFFFFC107, "ML")
            "alquilerargentina" in d -> Sitio("Alquiler Argentina", 0xFF0E8A5F, "AA")
            "argenprop" in d || "zonaprop" in d -> Sitio(if ("argenprop" in d) "Argenprop" else "Zonaprop", 0xFF2E7D32, "Z")
            "goo.gl" in d || "google." in d -> Sitio("Google Maps", 0xFF1A73E8, "G")
            "expedia" in d -> Sitio("Expedia", 0xFF1F2B6C, "E")
            "hoteles.com" in d || "hotels.com" in d -> Sitio("Hoteles.com", 0xFFD32F2F, "H")
            "vrbo" in d -> Sitio("Vrbo", 0xFF1E3A8A, "V")
            "trivago" in d -> Sitio("Trivago", 0xFF007FAD, "t")
            "agoda" in d -> Sitio("Agoda", 0xFF5542F6, "a")
            "almundo" in d -> Sitio("Almundo", 0xFFE4002B, "A")
            "tripadvisor" in d -> Sitio("Tripadvisor", 0xFF34E0A1, "T")
            "facebook" in d || "fb." in d -> Sitio("Facebook", 0xFF1877F2, "f")
            "instagram" in d -> Sitio("Instagram", 0xFFE1306C, "ig")
            d.isEmpty() -> Sitio("el sitio", 0xFF6A5CFF, "🏡")
            else -> Sitio(d.substringBeforeLast('.').substringBefore('.').replaceFirstChar { it.uppercase() }, 0xFF6A5CFF,
                d.first().uppercase())
        }
    }

    /** "Cabaña en Las Grutas · ★4,93 · 1 dormitorio" → título "Cabaña en Las Grutas" y detalle "★4,93 · 1 dormitorio". */
    fun partes(nombre: String): Pair<String, String> {
        val p = nombre.split(" · ", " | ").map { it.trim() }.filter { it.isNotEmpty() }
        return (p.firstOrNull() ?: "") to p.drop(1).joinToString(" · ")
    }

    /* ---------- ¿Dónde queda? Las páginas de los sitios traen el punto en el mapa escondido en el código ---------- */

    private val PATRONES = listOf(
        Regex(""""lat"\s*:\s*(-?\d{1,2}\.\d{3,})\s*,\s*"(?:lng|lon)"\s*:\s*(-?\d{1,3}\.\d{3,})"""),            // Airbnb
        Regex(""""latitude"\s*:\s*"?(-?\d{1,2}\.\d{3,})"?\s*,\s*"longitude"\s*:\s*"?(-?\d{1,3}\.\d{3,})"""),   // schema.org (Booking, otros)
        Regex("""data-atlas-latlng="(-?\d{1,2}\.\d{3,}),(-?\d{1,3}\.\d{3,})""""),                              // Booking
        Regex("""b_map_center_latitude\s*=\s*(-?\d{1,2}\.\d{3,});\s*b_map_center_longitude\s*=\s*(-?\d{1,3}\.\d{3,})"""),
        Regex("""(?:place:location:latitude|og:latitude)"\s+content="(-?\d{1,2}\.\d{3,})"[^>]*>\s*<meta[^>]+(?:place:location:longitude|og:longitude)"\s+content="(-?\d{1,3}\.\d{3,})""""),
        Regex("""(?:geo\.position|ICBM)"\s+content="(-?\d{1,2}\.\d{3,})\s*[;,]\s*(-?\d{1,3}\.\d{3,})""""),      // <meta name="geo.position">
        Regex(""""(?:latitude|lat)"\s*:\s*"?(-?\d{1,2}\.\d{3,})"?\s*,\s*"(?:longitude|lng|lon)"\s*:\s*"?(-?\d{1,3}\.\d{3,})"""), // Expedia, Vrbo, otros
        Regex("""[?&;](?:q|ll|center|query|destination|markers)=(?:[^&"'\s]*?)(-?\d{1,2}\.\d{3,})(?:,|%2C)\s*(-?\d{1,3}\.\d{3,})"""),  // un mapa de Google metido en la página
        Regex("""@(-?\d{1,2}\.\d{4,}),(-?\d{1,3}\.\d{4,}),\d+z"""),
    )

    /** Busca latitud y longitud en el código de la página. null = no las trae. */
    fun leerUbicacion(html: String): Pair<Double, Double>? {
        PATRONES.forEach { p ->
            p.findAll(html).forEach { m ->
                val la = m.groupValues[1].toDoubleOrNull(); val lo = m.groupValues[2].toDoubleOrNull()
                if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0 && !(la == 0.0 && lo == 0.0)) return la to lo
            }
        }
        return null
    }

    /** Abre la página (siguiendo los links cortos) y busca dónde queda. Llamar fuera del hilo principal.
        Los links de Google Maps se leen con Ruta. null = la página no lo dice (o no hay internet). */
    fun ubicar(link: String): Ruta.Lugar? {
        if (sitio(link).nombre == "Google Maps") return runCatching { Ruta.lugarDeLink(link) }.getOrNull()
        val html = runCatching { bajarPagina(link) }.getOrNull() ?: return null
        val (la, lo) = leerUbicacion(html) ?: return null
        return Ruta.Lugar(la, lo, "")
    }

    private fun bajarPagina(url: String): String {
        var actual = url
        repeat(6) {
            val c = (URL(actual).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false; connectTimeout = 10_000; readTimeout = 20_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36")
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("Accept-Language", "es-AR,es;q=0.9")
            }
            val codigo = c.responseCode
            if (codigo in 300..399) {
                val sig = c.getHeaderField("Location"); c.disconnect()
                if (sig.isNullOrBlank()) return ""
                actual = URL(URL(actual), sig).toString()
            } else {
                /* con 2 MB alcanza: el punto del mapa viene en el código de arriba */
                return c.inputStream.bufferedReader().use { r ->
                    val b = CharArray(2_000_000); var n = 0
                    while (n < b.size) { val l = r.read(b, n, b.size - n); if (l < 0) break; n += l }
                    String(b, 0, n)
                }
            }
        }
        return ""
    }
}
