package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.contentOrNull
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
        /* "¡Hola! Mira lo que he encontrado en cozycozy." (y parecidos): saludo y frase de la app, no el nombre */
        Regex("""(?i)^[¡!]?\s*(hola|hi|hello)\s*[!.,]*\s*"""),
        Regex("""(?i)^(mir[aá]|look|check|[eéEÉ]ch[aá]le un vistazo)\b.{0,60}?\b(encontr\S*|found|vi)\b.{0,15}?\b(en|on)\s+\S+\s*[.!:]?\s*$"""),
    )

    /** El nombre guardado sin el saludo ni la frase que agrega la app al compartir ("" si no queda nada). */
    fun limpiarNombre(nombre: String): String = nombre.split(" · ").map { l ->
        var t = l.trim(); RELLENO.forEach { t = t.replace(it, "").trim() }
        t.trim(' ', ':', '-', '–', '—', '"', '“', '”', '.', '!')
    }.filter { it.length >= 3 }.joinToString(" · ")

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
            "cozycozy" in d -> Sitio("Cozycozy", 0xFF8E2A8B, "c")
            "hometogo" in d || d == "home.tg" -> Sitio("HomeToGo", 0xFFF95A2C, "h")
            "kayak" in d -> Sitio("Kayak", 0xFFFF690F, "K")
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

    /* ---------- Todo lo que trae el link y su página: fechas, huéspedes, nombre y precio ---------- */

    /** Lo que se pudo leer. Lo que falta queda en null (o ""). Fechas "AAAA-MM-DD". */
    data class Lectura(
        val lugar: Ruta.Lugar? = null,
        val titulo: String = "",
        val entrada: String? = null, val salida: String? = null,
        val huespedes: Int? = null, val mascotas: Boolean? = null,
        val total: Double? = null, val porNoche: Double? = null, val moneda: String? = null,
    ) {
        /** Noches entre la entrada y la salida (null si falta alguna). */
        val noches: Int? get() = runCatching {
            java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(entrada), java.time.LocalDate.parse(salida)).toInt()
        }.getOrNull()?.takeIf { it in 1..60 }
        /** El precio por noche: el que dice la página, o el total dividido las noches. */
        val precioNoche: Double? get() = porNoche ?: total?.let { t -> noches?.let { Vacaciones.porNoche(t, it) } }
    }

    private val CLAVES_ENTRADA = listOf("check_in", "checkin", "checkIn", "check-in", "chkin", "startDate", "start_date", "fechaEntrada", "arrival", "from")
    private val CLAVES_SALIDA = listOf("check_out", "checkout", "checkOut", "check-out", "chkout", "endDate", "end_date", "fechaSalida", "departure", "to")
    private val CLAVES_ADULTOS = listOf("adults", "group_adults", "adultos", "numberOfAdults", "guests", "huespedes")

    /** Los datos que vienen escritos en el mismo link (?check_in=2027-01-10&check_out=2027-01-17&adults=2…). */
    fun leerUrl(link: String): Lectura {
        val q = runCatching { URL(link).query }.getOrNull().orEmpty()
        val p = q.split('&').mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 }?.let {
            java.net.URLDecoder.decode(it[0], "UTF-8") to java.net.URLDecoder.decode(it[1], "UTF-8") } }.toMap()
        fun primero(claves: List<String>) = claves.firstNotNullOfOrNull { c -> p[c]?.takeIf { it.isNotBlank() } }
        val ninos = (p["children"] ?: p["group_children"])?.toIntOrNull() ?: 0
        /* comparadores (Cozycozy, Kayak, Trivago…): si no hay claves conocidas, las dos primeras fechas del link
           son la llegada y la salida ("/2027-01-03/2027-01-09/2adults") y los huéspedes salen de "2adults", "adults=2"… */
        var todo = link
        repeat(3) { todo = runCatching { java.net.URLDecoder.decode(todo.replace("+", "%2B"), "UTF-8") }.getOrDefault(todo) }   // Cozycozy lo codifica dos veces
        /* Cozycozy: …/search/La Serena, Chile/2027-01-03/2027-01-09/1-2-0/… (habitaciones-adultos-niños) */
        Regex("""/search/([^/]{3,80})/(\d{4}-\d{2}-\d{2})/(\d{4}-\d{2}-\d{2})/(\d{1,2})-(\d{1,2})-(\d{1,2})""").find(todo)?.let { m ->
            val g = m.groupValues
            return Lectura(entrada = fecha(g[2]), salida = fecha(g[3]), huespedes = (g[5].toInt() + g[6].toInt()).takeIf { it in 1..30 },
                lugar = Ruta.Lugar(0.0, 0.0, g[1].trim()))
        }
        val fechas = Regex("""(20\d\d)-(\d{2})-(\d{2})""").findAll(todo).mapNotNull { fecha(it.value) }.distinct().toList()
        val (fe, fs) = if (fechas.size >= 2 && fechas[0] < fechas[1]) fechas[0] to fechas[1] else null to null
        val adultos = primero(CLAVES_ADULTOS)?.toIntOrNull()
            ?: p.entries.firstOrNull { (k, v) -> listOf("adult", "guest", "person", "pax", "huesped").any { k.contains(it, true) } && v.toIntOrNull() != null }?.value?.toIntOrNull()
            ?: Regex("""(\d{1,2})\s*-?(?:adults?|adultos?|guests?|personas?|people)""", RegexOption.IGNORE_CASE).find(todo)?.groupValues?.get(1)?.toIntOrNull()
        val lugar = listOf("destination", "destino", "q", "query", "ss", "city", "ciudad", "location", "where", "place", "dest")
            .firstNotNullOfOrNull { c -> p[c]?.trim()?.takeIf { it.length in 3..80 && !it.contains("://") && it.any(Char::isLetter) &&
                !Regex("""^[0-9a-f]{8,}$""").matches(it) } }   // HomeToGo manda location=5c17cae4d5ea6 (un código, no un nombre)
        /* HomeToGo: arrival=2027-01-03&duration=5 → la salida es 5 noches después */
        val entrada = primero(CLAVES_ENTRADA)?.let { fecha(it) } ?: fe
        val noches = listOf("duration", "nights", "noches").firstNotNullOfOrNull { p[it]?.toIntOrNull() }?.takeIf { it in 1..60 }
        val salida = primero(CLAVES_SALIDA)?.let { fecha(it) } ?: fs
            ?: if (entrada != null && noches != null) java.time.LocalDate.parse(entrada).plusDays(noches.toLong()).toString() else null
        return Lectura(entrada = entrada, salida = salida,
            huespedes = adultos?.let { it + ninos }?.takeIf { it in 1..30 },
            mascotas = (p["pets"] ?: p["mascotas"])?.toIntOrNull()?.let { it > 0 },
            lugar = lugar?.let { Ruta.Lugar(0.0, 0.0, it) })
    }

    /** ¿Es un buscador/comparador (muchos alojamientos) y no la página de uno solo? */
    fun esComparador(link: String): Boolean = dominio(link).lowercase().let { d ->
        listOf("cozycozy", "kayak", "trivago", "hotelscombined", "momondo", "skyscanner", "hometogo", "home.tg").any { it in d } || ("google." in d && "/travel" in link) }

    /** "La Serena, 03/01 - 09/01 · cozycozy" → "La Serena" (el lugar que buscaste en un comparador). */
    fun lugarDeTitulo(titulo: String): String? = titulo.split(',', '|', '·', '-', '–').firstOrNull()?.trim()
        ?.takeIf { it.length in 3..60 && it.any(Char::isLetter) && !Regex("""(?i)cozycozy|kayak|trivago|hometogo|google|hotel(es)?\b""").containsMatchIn(it) }

    /** "2027-01-10", "10/01/2027" o "2027/01/10" → "2027-01-10". null = no es una fecha. */
    fun fecha(t: String): String? {
        Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})""").find(t.trim())?.let { m ->
            return runCatching { java.time.LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()).toString() }.getOrNull() }
        Regex("""^(\d{1,2})[-/.](\d{1,2})[-/.](\d{4})""").find(t.trim())?.let { m ->
            return runCatching { java.time.LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()).toString() }.getOrNull() }
        return null
    }

    /** El nombre que la página se pone a sí misma (og:title o <title>), sin el " - Airbnb" del final. */
    fun leerTitulo(html: String): String {
        val t = Regex("""<meta[^>]+property="og:title"[^>]+content="([^"]{3,200})"""").find(html)?.groupValues?.get(1)
            ?: Regex("""<meta[^>]+content="([^"]{3,200})"[^>]+property="og:title"""").find(html)?.groupValues?.get(1)
            ?: Regex("""<title[^>]*>([^<]{3,200})</title>""").find(html)?.groupValues?.get(1) ?: return ""
        return desescapar(t).replace(Regex("""\s*[-|–]\s*(Airbnb|Booking\.com|Despegar|Vrbo|Expedia|Hoteles\.com|Trivago)[^·]*$""", RegexOption.IGNORE_CASE), "").trim()
    }

    private fun desescapar(t: String) = t.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("\u00a0", " ").replace("\u0026", "&")

    /* precio: "$ 350.000 CLP en total", "US$ 80 por noche", "ARS 120.000 total"… */
    private val SIMB = """(US\$|USD|R\$|BRL|CLP\$?|ARS\$?|AR\$|UYU\$?|\$""" + "U" + """|EUR|€|\$)"""
    private val NUM = """(\d{1,3}(?:[.,\u00a0 ]\d{3})+(?:,\d{1,2})?|\d+(?:[.,]\d{1,2})?)"""
    private val PRECIO = Regex(SIMB + """\s?""" + NUM + """\s*(?:((?-i:[A-Z]{3}))\s*)?(?:\\u00a0|\s)*(en total|total|por noche|la noche|/\s?noche|noche|night|per night|a night)""", RegexOption.IGNORE_CASE)

    /* "$ 209 USD Por 5 noches" (Airbnb con fechas): el total de N noches. Si hay un precio tachado antes, queda el último. */
    private val PRECIO_NOCHES = Regex(SIMB + """\s?""" + NUM + """\s*(?:((?-i:[A-Z]{3})))?[^\d$€]{0,40}?\b(?:por|for)\s+(\d{1,2})\s+(?:noches?|nights?)""", RegexOption.IGNORE_CASE)

    private fun codigoMoneda(simb: String, sufijo: String, dominio: String): String? {
        val s = (sufijo.ifBlank { simb }).uppercase()
        return when {
            s.startsWith("US") -> "USD"
            s.startsWith("R$") || s == "BRL" -> "BRL"
            s.startsWith("CLP") -> "CLP"
            s.startsWith("ARS") || s.startsWith("AR$") -> "ARS"
            s.startsWith("UYU") || s == "\$U" -> "UYU"
            s == "EUR" || s == "€" -> "EUR"
            s.length == 3 && s.all { it.isLetter() } -> s
            dominio.endsWith(".ar") -> "ARS"   // "$" solo en la página argentina: pesos
            dominio.endsWith(".cl") -> "CLP"
            else -> null
        }
    }

    private fun aNumero(n: String): Double? {
        val t = n.replace('\u00a0', ' ').replace(" ", "")
        val limpio = when {
            Regex(""",\d{1,2}$""").containsMatchIn(t) -> t.replace(".", "").replace(',', '.')
            Regex("""\.\d{1,2}$""").containsMatchIn(t) && t.count { it == '.' } == 1 && !t.contains(',') -> t
            else -> t.replace(".", "").replace(",", "")
        }
        return limpio.toDoubleOrNull()?.takeIf { it > 0 }
    }

    /** Busca en la página el precio total y el de la noche (si los muestra). */
    fun leerPrecio(html: String, dominio: String): Triple<Double?, Double?, String?> {
        var total: Double? = null; var noche: Double? = null; var moneda: String? = null
        PRECIO_NOCHES.find(html.replace("\\u00a0", " ").replace("&nbsp;", " "))?.let { m ->
            aNumero(m.groupValues[2])?.let { v -> total = v; moneda = codigoMoneda(m.groupValues[1], m.groupValues[3], dominio) }
        }
        PRECIO.findAll(html.replace("\\u00a0", " ").replace("&nbsp;", " ")).forEach { m ->
            val v = aNumero(m.groupValues[2]) ?: return@forEach
            val mon = codigoMoneda(m.groupValues[1], m.groupValues[3], dominio)
            val esTotal = m.groupValues[4].contains("total", true)
            if (esTotal && total == null) { total = v; moneda = moneda ?: mon }
            if (!esTotal && noche == null) { noche = v; moneda = moneda ?: mon }
        }
        return Triple(total, noche, moneda)
    }

    /* ---------- 📷 Una captura de la app del alojamiento, leída por la IA ---------- */

    /** Lo que se le pide a la IA que lea de la captura. hoy = "AAAA-MM-DD" (para saber el año de "2 – 7 de ene"). */
    fun preguntaCaptura(hoy: String) = """Esta es una captura de pantalla de una app o página de alojamientos (Airbnb, Booking u otra).
Leé lo que se ve y contestá SOLO un JSON, sin texto alrededor, con estas claves (null si no se ve):
{"titulo": nombre del alojamiento, "lugar": ciudad y país, "entrada": fecha de llegada "AAAA-MM-DD", "salida": fecha de salida "AAAA-MM-DD",
 "noches": número, "huespedes": número, "total": precio total a pagar (número, el precio actual, NO el tachado), "porNoche": precio por noche si se ve,
 "moneda": código de 3 letras (USD, ARS, CLP, BRL, EUR...), "limpieza": tarifa de limpieza si se ve, "cargos": cargos de servicio e impuestos si se ven}
Si una fecha no dice el año, usá el próximo a partir de hoy ($hoy). "$ 209 USD" es moneda USD. Números sin puntos de miles (ej. 1250000.5)."""

    /** Lee la respuesta de la IA a [preguntaCaptura]. null = no vino nada útil. */
    fun desdeIA(respuesta: String): Lectura? = runCatching {
        val j = kotlinx.serialization.json.Json.parseToJsonElement(respuesta.substringAfter('{', "").substringBeforeLast('}', "").let { "{$it}" })
            as kotlinx.serialization.json.JsonObject
        fun t(k: String) = (j[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
        fun n(k: String) = t(k)?.replace(",", ".")?.toDoubleOrNull()?.takeIf { it > 0 }
        val entrada = t("entrada")?.let { fecha(it) }
        val noches = n("noches")?.toInt()
        val salida = t("salida")?.let { fecha(it) } ?: entrada?.let { e -> noches?.let { java.time.LocalDate.parse(e).plusDays(it.toLong()).toString() } }
        val extras = (n("limpieza") ?: 0.0) + (n("cargos") ?: 0.0)
        val total = n("total")
        val l = Lectura(lugar = t("lugar")?.let { Ruta.Lugar(0.0, 0.0, it) },
            titulo = listOfNotNull(t("titulo"), t("lugar")).joinToString(" · "),
            entrada = entrada, salida = salida, huespedes = n("huespedes")?.toInt(),
            total = total, porNoche = if (total == null) n("porNoche")?.let { it + if (noches != null && noches > 0) extras / noches else 0.0 } else null,
            moneda = t("moneda")?.uppercase()?.takeIf { it.length == 3 })
        l.takeIf { it.total != null || it.porNoche != null || it.entrada != null || it.titulo.isNotEmpty() }
    }.getOrNull()

    /** Lee todo lo que se pueda del link y de su página. Llamar fuera del hilo principal. Sin internet, solo lo del link. */
    fun leer(link: String): Lectura {
        val url = leerUrl(link)
        if (sitio(link).nombre == "Google Maps" && "/travel" !in link) return url.copy(lugar = runCatching { Ruta.lugarDeLink(link) }.getOrNull())
        val pagina = runCatching { bajarPagina(link) }.getOrNull() ?: return url
        /* un link corto (abnb.me) recién trae las fechas después de abrirlo */
        val deFinal = ultimaUrl?.let { leerUrl(it) } ?: Lectura()
        val comparador = esComparador(ultimaUrl ?: link)
        /* en un comparador hay muchos precios y mapas: solo sirven las fechas, los huéspedes y el lugar buscado */
        val (total, noche, mon) = if (comparador) Triple(null, null, null) else leerPrecio(pagina, dominio(ultimaUrl ?: link))
        val titulo = leerTitulo(pagina)
        val nombreLugar = url.lugar ?: deFinal.lugar ?: if (comparador) lugarDeTitulo(titulo)?.let { Ruta.Lugar(0.0, 0.0, it) } else null
        return Lectura(
            lugar = (if (comparador) null else leerUbicacion(pagina)?.let { (la, lo) -> Ruta.Lugar(la, lo, "") }) ?: nombreLugar,
            titulo = if (comparador) "" else titulo,
            entrada = url.entrada ?: deFinal.entrada, salida = url.salida ?: deFinal.salida,
            huespedes = url.huespedes ?: deFinal.huespedes, mascotas = url.mascotas ?: deFinal.mascotas,
            total = total, porNoche = noche, moneda = mon)
    }

    /** Abre la página (siguiendo los links cortos) y busca dónde queda. Llamar fuera del hilo principal.
        Los links de Google Maps se leen con Ruta. null = la página no lo dice (o no hay internet). */
    fun ubicar(link: String): Ruta.Lugar? {
        if (sitio(link).nombre == "Google Maps") return runCatching { Ruta.lugarDeLink(link) }.getOrNull()
        val html = runCatching { bajarPagina(link) }.getOrNull() ?: return null
        val (la, lo) = leerUbicacion(html) ?: return null
        return Ruta.Lugar(la, lo, "")
    }

    /** La dirección a la que llevó el último link abierto (después de seguir los cortos). */
    @Volatile private var ultimaUrl: String? = null

    private fun bajarPagina(url: String): String {
        var actual = url; ultimaUrl = null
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
                ultimaUrl = actual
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
