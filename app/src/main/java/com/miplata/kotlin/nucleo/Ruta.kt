package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/* 📍 Los km por ruta hasta el destino, con mapas gratis (sin cuenta ni clave):
   - OpenStreetMap (Nominatim) para encontrar el lugar ("Las Grutas" → coordenadas)
   - OSRM para medir el camino por ruta entre los dos lugares.
   Necesita internet. Si algo falla, se cargan los km a mano como siempre. */
object Ruta {
    data class Lugar(val lat: Double, val lon: Double, val nombre: String)
    /** puntos = el camino (lat, lon), para buscar las estaciones de servicio que quedan en la ruta */
    /** horasIda = horas al volante que calcula el mapa (sin paradas); 0 = no vino */
    data class Resultado(val kmIda: Double, val desde: Lugar, val hasta: Lugar, val puntos: List<Pair<Double, Double>> = emptyList(),
                         val horasIda: Double = 0.0)

    /** Lee la respuesta de Nominatim: el primer lugar encontrado. */
    fun leerLugar(json: String): Lugar? = runCatching {
        val o = Json.parseToJsonElement(json).jsonArray.firstOrNull() as? JsonObject ?: return null
        Lugar(o["lat"].num(), o["lon"].num(), o["display_name"].texto() ?: "")
            .takeIf { it.lat != 0.0 || it.lon != 0.0 }
    }.getOrNull()

    /** Lee la respuesta de OSRM: los km del camino, redondeados. */
    fun leerKm(json: String): Double? = runCatching {
        val o = Json.parseToJsonElement(json).jsonObject
        if (o["code"].texto() != "Ok") return null
        val metros = (o["routes"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("distance").num()
        if (metros <= 0) null else Math.round(metros / 1000.0).toDouble()
    }.getOrNull()

    /** Lee de OSRM cuántas horas de manejo son (sin paradas). 0 = no vino. */
    fun leerHoras(json: String): Double = runCatching {
        val o = Json.parseToJsonElement(json).jsonObject
        if (o["code"].texto() != "Ok") return 0.0
        val seg = (o["routes"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("duration").num()
        if (seg <= 0) 0.0 else seg / 3600.0
    }.getOrDefault(0.0)

    /** Lee los puntos del camino que manda OSRM (geojson: [lon, lat]) y los da como (lat, lon). */
    fun leerPuntos(json: String): List<Pair<Double, Double>> = runCatching {
        val r = (Json.parseToJsonElement(json).jsonObject["routes"] as? JsonArray)?.firstOrNull()?.jsonObject ?: return emptyList()
        val coords = r["geometry"]?.jsonObject?.get("coordinates") as? JsonArray ?: return emptyList()
        coords.mapNotNull { p -> (p as? JsonArray)?.takeIf { it.size >= 2 }?.let { it[1].num() to it[0].num() } }
    }.getOrDefault(emptyList())

    /* ---------- Sugerencias mientras escribís (Photon, de OpenStreetMap: hecho para buscar letra por letra) ---------- */
    private val TIPOS = setOf("city", "town", "village", "hamlet", "suburb", "locality", "neighbourhood", "quarter", "municipality", "borough")

    /** Lee las sugerencias de Photon. Primero las de Argentina; si no hay ninguna, las de otros países. */
    fun leerSugerencias(json: String): List<Lugar> = runCatching {
        val fs = Json.parseToJsonElement(json).jsonObject["features"] as? JsonArray ?: return emptyList()
        val todos = fs.mapNotNull { f ->
            val o = f as? JsonObject ?: return@mapNotNull null
            val p = o["properties"] as? JsonObject ?: return@mapNotNull null
            val c = (o["geometry"] as? JsonObject)?.get("coordinates") as? JsonArray ?: return@mapNotNull null
            if (c.size < 2) return@mapNotNull null
            val tipo = p["osm_value"].texto() ?: ""
            if (tipo.isNotEmpty() && tipo !in TIPOS) return@mapNotNull null
            val nombre = p["name"].texto() ?: return@mapNotNull null
            val pais = p["countrycode"].texto() ?: ""
            val detalle = listOfNotNull(p["state"].texto(), if (pais.equals("AR", true)) null else p["country"].texto()).distinct()
            Triple(pais.equals("AR", true), Lugar(c[1].num(), c[0].num(), (listOf(nombre) + detalle.filter { it != nombre }).joinToString(", ")), tipo)
        }
        /* primero las de Argentina, después las de otros países (antes las de afuera no salían si había una argentina) */
        (todos.filter { it.first } + todos.filter { !it.first }).map { it.second }.distinctBy { it.nombre }.take(6)
    }.getOrDefault(emptyList())

    /** Lugares posibles para lo que vas escribiendo. Llamar fuera del hilo principal. */
    fun sugerencias(texto: String, cerca: Pair<Double, Double>? = null): List<Lugar> {
        if (texto.trim().length < 3) return emptyList()
        val sesgo = cerca?.let { "&lat=${it.first}&lon=${it.second}" } ?: "&lat=-34.6&lon=-64.0"   // centro de Argentina
        return leerSugerencias(bajar("https://photon.komoot.io/api/?q=${URLEncoder.encode(texto.trim(), "UTF-8")}&limit=15$sesgo"))
    }

    /** El nombre de la localidad donde estás (por la ubicación del teléfono). */
    fun dondeEstoy(lat: Double, lon: Double): Lugar {
        val js = runCatching { bajar("https://photon.komoot.io/reverse?lat=$lat&lon=$lon&limit=1") }.getOrNull()
        val p = js?.let { runCatching { (Json.parseToJsonElement(it).jsonObject["features"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("properties") as? JsonObject }.getOrNull() }
        val nombre = listOfNotNull(p?.get("city").texto() ?: p?.get("district").texto() ?: p?.get("county").texto() ?: p?.get("name").texto(), p?.get("state").texto())
            .distinct().joinToString(", ")
        return Lugar(lat, lon, nombre.ifEmpty { "Mi ubicación" })
    }

    /** Código del país de ese punto ("AR", "BR"...). null = no se pudo saber. */
    fun pais(lat: Double, lon: Double): String? = runCatching {
        val js = bajar("https://photon.komoot.io/reverse?lat=$lat&lon=$lon&limit=1")
        leerPais(js)
    }.getOrNull()

    fun leerPais(json: String): String? = runCatching {
        val p = (Json.parseToJsonElement(json).jsonObject["features"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("properties") as? JsonObject
        p?.get("countrycode").texto()?.uppercase()
    }.getOrNull()

    /** Nombre corto para mostrar: "Las Grutas, Río Negro" en vez de toda la dirección. */
    fun corto(nombre: String): String {
        val partes = nombre.split(",").map { it.trim() }.filter { it.isNotEmpty() && it.none(Char::isDigit) }
        val sinPais = partes.filter { !it.equals("Argentina", true) }
        return (if (sinPais.size <= 2) sinPais else listOf(sinPais.first(), sinPais.last())).joinToString(", ").ifEmpty { nombre }
    }

    private fun bajar(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Language", "es")
            setRequestProperty("User-Agent", "MiPlata-Android/1.0 (app personal de finanzas)")   // OpenStreetMap pide identificarse
        }
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    /* ---------- Un lugar exacto que no está en el mapa gratis (un complejo, una cabaña): link de Google Maps o coordenadas ---------- */

    /** ¿Lo que escribiste es un link de Google Maps o unas coordenadas pegadas? */
    fun esLinkOCoordenadas(t: String): Boolean = linkEn(t) != null || leerCoordenadas(t) != null

    /** El link de Google Maps que hay dentro del texto compartido (Maps comparte "Nombre del lugar https://maps.app.goo.gl/…"). */
    fun linkEn(t: String): String? = Regex("""https?://\S+""").findAll(t).map { it.value.trimEnd('.', ',', ')') }
        .firstOrNull { "goo.gl" in it || "google." in it && "/maps" in it || "maps.google." in it }

    /** Coordenadas pegadas a mano, como las copia Google Maps al mantener apretado el mapa: "-36.5412, -56.6898". */
    fun leerCoordenadas(t: String): Pair<Double, Double>? {
        val m = Regex("""^\s*(-?\d{1,2}\.\d+)\s*[,;]\s*(-?\d{1,3}\.\d+)\s*$""").find(t) ?: return null
        val la = m.groupValues[1].toDouble(); val lo = m.groupValues[2].toDouble()
        return if (la in -90.0..90.0 && lo in -180.0..180.0) la to lo else null
    }

    /** Lee la ubicación y el nombre de un link largo de Google Maps. null = el link no trae la ubicación. */
    fun leerLinkMaps(url: String): Lugar? {
        val u = decodificar(url)
        val coords = Regex("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)""").find(u)                          // el punto exacto del lugar
            ?: Regex("""[?&](?:q|ll|query|destination|center|daddr|sll)=(-?\d+\.\d+),\s*\+?(-?\d+\.\d+)""").find(u)  // un pin
            ?: Regex("""/(?:search|place|dir)/(?:[^/]*/)*?(-?\d{1,2}\.\d+),\s*\+?(-?\d{1,3}\.\d+)""").find(u)       // /search/-33.02,-71.55
            ?: Regex("""@(-?\d+\.\d+),(-?\d+\.\d+)""").find(u)                                    // el centro del mapa
            ?: return null
        val la = coords.groupValues[1].toDouble(); val lo = coords.groupValues[2].toDouble()
        if (la !in -90.0..90.0 || lo !in -180.0..180.0 || (la == 0.0 && lo == 0.0)) return null
        val nombre = Regex("""/place/([^/@?]+)""").find(u)?.groupValues?.get(1)?.trim()?.takeUnless { leerCoordenadas(it) != null } ?: ""
        return Lugar(la, lo, nombre)
    }

    /** Los links compartidos vienen codificados una o dos veces (la página de "aceptá las cookies" los vuelve a codificar). */
    private fun decodificar(url: String): String {
        var u = url
        repeat(3) { val d = runCatching { java.net.URLDecoder.decode(u.replace("+", "%20"), "UTF-8") }.getOrDefault(u); if (d == u) return u; u = d }
        return u
    }

    /** Cuando el link compartido trae la DIRECCIÓN en texto y no los números (pasa al compartir una dirección:
        "maps.google.com/?q=Av.+Libertad+1348,+Viña+del+Mar&ftid=…"), la dirección para buscarla en el mapa. */
    fun direccionDeLink(url: String): String? {
        val u = decodificar(url)
        val q = Regex("""[?&](?:q|query|destination|daddr)=([^&#]+)""").find(u)?.groupValues?.get(1)
            ?: Regex("""/(?:place|search)/([^/@?]+)""").find(u)?.groupValues?.get(1)
        return q?.trim()?.takeIf { it.length >= 4 && leerCoordenadas(it) == null && !it.startsWith("http") }
    }

    /** Sigue el link corto (maps.app.goo.gl) hasta el largo, sin abrir la página. Llamar fuera del hilo principal. */
    private fun desenrollar(url: String): List<String> {
        val pasos = arrayListOf(url)
        var actual = url
        repeat(8) {
            val c = (URL(actual).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false; connectTimeout = 10_000; readTimeout = 15_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) MiPlata")
            }
            val sig = c.getHeaderField("Location"); c.disconnect()
            if (sig.isNullOrBlank()) return pasos
            actual = URL(URL(actual), sig).toString(); pasos += actual
        }
        return pasos
    }

    /** Último recurso: la página de Google Maps trae el punto adentro (en el mapa chiquito o en sus datos). */
    private fun coordenadasDePagina(url: String): Lugar? = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131 Mobile Safari/537.36")
            setRequestProperty("Accept-Language", "es-AR,es;q=0.9")
        }
        val html = c.inputStream.bufferedReader().use { r -> val b = CharArray(600_000); val n = r.read(b); if (n > 0) String(b, 0, n) else "" }
        leerPagina(html)
    }.getOrNull()

    /** Busca el punto en el HTML de Google Maps: "center=-33.02%2C-71.55", "@-33.02,-71.55," o "[null,null,-33.02,-71.55]". */
    fun leerPagina(html: String): Lugar? {
        val m = Regex("""center=(-?\d{1,2}\.\d+)(?:%2C|,)(-?\d{1,3}\.\d+)""").find(html)
            ?: Regex("""\[null,null,(-?\d{1,2}\.\d{3,}),(-?\d{1,3}\.\d{3,})\]""").find(html)
            ?: Regex("""/@(-?\d{1,2}\.\d{3,}),(-?\d{1,3}\.\d{3,})""").find(html)
            ?: return null
        val la = m.groupValues[1].toDouble(); val lo = m.groupValues[2].toDouble()
        return if (la in -90.0..90.0 && lo in -180.0..180.0 && !(la == 0.0 && lo == 0.0)) Lugar(la, lo, "") else null
    }

    /** El lugar de un link de Google Maps o de coordenadas pegadas. Llamar fuera del hilo principal.
        Tira error con un mensaje claro si el link no trae la ubicación. */
    fun lugarDeLink(texto: String): Lugar {
        leerCoordenadas(texto)?.let { (la, lo) -> return Lugar(la, lo, nombreCerca(la, lo, "")) }
        val link = linkEn(texto) ?: throw Exception("No encontré un link de Google Maps")
        val antes = texto.substringBefore(link).trim().lines().firstOrNull { it.isNotBlank() }?.trim() ?: ""   // "Complejo Sueños Dorados"
        val pasos = runCatching { desenrollar(link) }.getOrElse { throw Exception("No hay conexión a internet") }
        /* 1) los números en el link; 2) la dirección escrita en el link, buscada en el mapa; 3) los números dentro de la página */
        val l = pasos.firstNotNullOfOrNull { leerLinkMaps(it) }
            ?: pasos.firstNotNullOfOrNull { direccionDeLink(it) }?.let { dir ->
                runCatching { buscarDireccion(dir) }.getOrNull()?.let { it.copy(nombre = dir.substringBefore(',').trim()) } }
            ?: coordenadasDePagina(pasos.last())
            ?: throw Exception("Ese link no trae la ubicación. En Google Maps mantené apretado el lugar, copiá los números que aparecen arriba (ej. -36.54, -56.68) y pegalos acá")
        return l.copy(nombre = nombreCerca(l.lat, l.lon, antes.ifEmpty { l.nombre }))
    }

    /** "Complejo Sueños Dorados, Santa Teresita": el nombre del lugar más la localidad donde queda. */
    private fun nombreCerca(lat: Double, lon: Double, propio: String): String {
        val loc = runCatching { dondeEstoy(lat, lon).nombre }.getOrNull()?.takeIf { it != "Mi ubicación" }?.let { corto(it) } ?: ""
        return listOf(propio, loc).filter { it.isNotBlank() }.distinct().joinToString(", ").ifEmpty { "%.4f, %.4f".format(java.util.Locale.US, lat, lon) }
    }

    /** Busca el lugar: primero en Argentina; si no aparece, en cualquier país. */
    /* 🇨🇱 Destinos chilenos conocidos: OpenStreetMap busca primero en Argentina y "La Serena" escrito solo
       caía en un lugar argentino con el mismo nombre (sin frontera, sin peajes de Chile). Estos van directo. */
    private val CHILE = mapOf(
        "la serena" to (-29.9045 to -71.2489), "coquimbo" to (-29.9533 to -71.3436), "ovalle" to (-30.6015 to -71.1990),
        "vicuna" to (-30.0319 to -70.7081), "pisco elqui" to (-30.1256 to -70.4952), "tongoy" to (-30.2560 to -71.4980),
        "guanaqueros" to (-30.1960 to -71.4240), "la herradura" to (-29.9800 to -71.3600), "los vilos" to (-31.9110 to -71.5100),
        "pichidangui" to (-32.1378 to -71.5297), "papudo" to (-32.5069 to -71.4465), "zapallar" to (-32.5540 to -71.4580),
        "maitencillo" to (-32.6500 to -71.4300), "quintero" to (-32.7790 to -71.5320), "concon" to (-32.9229 to -71.5197),
        "renaca" to (-32.9700 to -71.5400), "vina del mar" to (-33.0245 to -71.5518), "valparaiso" to (-33.0472 to -71.6127),
        "algarrobo" to (-33.3626 to -71.6727), "el quisco" to (-33.3980 to -71.6960), "san antonio" to (-33.5930 to -71.6060),
        "santiago de chile" to (-33.4489 to -70.6693), "los andes" to (-32.8337 to -70.5983), "antofagasta" to (-23.6509 to -70.3975),
        "iquique" to (-20.2133 to -70.1503), "arica" to (-18.4783 to -70.3126), "copiapo" to (-27.3668 to -70.3323),
        "bahia inglesa" to (-27.1080 to -70.8570), "caldera" to (-27.0670 to -70.8180),
    )
    private val REGIONES_CL = setOf("chile", "coquimbo", "region de coquimbo", "valparaiso", "region de valparaiso", "atacama",
        "antofagasta", "tarapaca", "arica y parinacota", "metropolitana", "region metropolitana", "elqui", "iv region", "v region")

    private fun sinTildes(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase().trim()

    /** Un destino chileno conocido ("La Serena", "La Serena, Chile", "Viña del Mar, Valparaíso"). null = no es uno de esos. */
    fun destinoChileno(texto: String): Lugar? {
        val partes = sinTildes(texto).split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val primera = partes.firstOrNull()?.removeSuffix(" chile")?.trim() ?: return null
        if (partes.drop(1).any { it !in REGIONES_CL && CHILE[it] == null }) return null   // "La Serena, Mendoza" = otro lugar
        val (lat, lon) = CHILE[primera] ?: return null
        return Lugar(lat, lon, texto.trim())
    }

    /** Una dirección completa ("Av. Libertad 1348, Viña del Mar, Chile"): en cualquier país, y si no aparece, como lugar. */
    fun buscarDireccion(texto: String): Lugar? =
        leerLugar(bajar("https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" + URLEncoder.encode(texto.trim(), "UTF-8")))
            ?: run { Thread.sleep(1100); buscarLugar(texto) }

    fun buscarLugar(texto: String): Lugar? {
        destinoChileno(texto)?.let { return it }
        val q = URLEncoder.encode(texto.trim(), "UTF-8")
        val base = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q=$q"
        return leerLugar(bajar("$base&countrycodes=ar")) ?: run { Thread.sleep(1100); leerLugar(bajar(base)) }
    }

    /** Los km de ida por ruta. Llamar fuera del hilo principal. Tira error con un mensaje claro si algo falla. */
    fun calcular(desde: String, hasta: String, lugarDesde: Lugar? = null, lugarHasta: Lugar? = null): Resultado {
        val a = lugarDesde ?: runCatching { buscarLugar(desde) }.getOrElse { throw Exception("No hay conexión a internet") }
            ?: throw Exception("No encontré \"$desde\"")
        if (lugarDesde == null && lugarHasta == null) Thread.sleep(1100)   // OpenStreetMap pide no más de una búsqueda por segundo
        /* si el destino es una ciudad chilena conocida y el lugar guardado quedó lejos (era otro con el mismo nombre), va el chileno */
        val chileno = destinoChileno(hasta)
        val guardado = lugarHasta?.takeIf { l -> chileno == null || NaftaRuta.km(l.lat, l.lon, chileno.lat, chileno.lon) < 100 }
        val b = guardado ?: chileno ?: (if (esLinkOCoordenadas(hasta)) lugarDeLink(hasta) else null) ?: runCatching { buscarLugar(hasta) }.getOrElse { throw Exception("No hay conexión a internet") }
            ?: throw Exception("No encontré \"$hasta\". Probá agregando la provincia (ej. Las Grutas, Río Negro)")
        val url = "https://router.project-osrm.org/route/v1/driving/${a.lon},${a.lat};${b.lon},${b.lat}?overview=full&geometries=geojson"
        val json = runCatching { bajar(url) }.getOrElse { throw Exception("No pude medir la ruta (sin conexión)") }
        val km = leerKm(json)
            ?: throw Exception("No encontré un camino por ruta hasta ahí")
        return Resultado(km, a, b, leerPuntos(json), leerHoras(json))
    }

    /* 🔎 Links para buscar alojamiento (se abren en el navegador): siempre en pesos argentinos (ARS),
       cabañas y departamentos, para 2, con mascota si se pide, del más barato al más caro donde el sitio lo permite. */
    data class Sitio(val nombre: String, val link: String, val nota: String)
    private fun cod(t: String) = URLEncoder.encode(t.trim(), "UTF-8")
    private fun google(q: String) = "https://www.google.com/search?q=" + cod(q)

    fun linkTurismo(destino: String, mascota: Boolean = true) =
        google("alojamientos habilitados dirección de turismo $destino cabañas departamentos" + if (mascota) " pet friendly mascotas" else "")
    fun linkBooking(destino: String, ida: String = "", vuelta: String = "", mascota: Boolean = true): String {
        val f = if (ida.length == 10 && vuelta.length == 10) "&checkin=$ida&checkout=$vuelta" else ""
        /* hotelfacility=4: admite mascotas · ht_id 201 departamentos, 220 casas/cabañas de vacaciones */
        val filtros = (listOf("ht_id=201", "ht_id=220") + if (mascota) listOf("hotelfacility=4") else emptyList()).joinToString(";")
        return "https://www.booking.com/searchresults.es-ar.html?ss=" + cod(destino) + "&selected_currency=ARS&lang=es-ar&group_adults=2&no_rooms=1&group_children=0" +
            f + "&order=price&nflt=" + cod(filtros)
    }
    fun linkAirbnb(destino: String, ida: String = "", vuelta: String = "", mascota: Boolean = true): String {
        val f = if (ida.length == 10 && vuelta.length == 10) "&checkin=$ida&checkout=$vuelta" else ""
        return "https://www.airbnb.com.ar/s/" + cod(destino).replace("+", "%20") + "/homes?currency=ARS&locale=es-419&adults=2" +
            (if (mascota) "&pets=1" else "") + "&room_types%5B%5D=Entire%20home%2Fapt" + f
    }
    fun linkTrivago(destino: String, mascota: Boolean = true) = google("trivago $destino departamentos cabañas" + if (mascota) " admite mascotas" else "")
    fun linkDespegar(destino: String, mascota: Boolean = true) = google("despegar alojamientos $destino departamentos cabañas" + if (mascota) " acepta mascotas" else "")
    fun linkAlquilerArgentina(destino: String, mascota: Boolean = true) = google("alquilerargentina $destino cabañas departamentos" + if (mascota) " acepta mascotas" else "")

    /** Todos los sitios para buscar el más barato, ya con los filtros puestos. */
    fun sitios(destino: String, ida: String, vuelta: String, mascota: Boolean) = listOf(
        Sitio("Booking", linkBooking(destino, ida, vuelta, mascota), "Ordenado del más barato, deptos y cabañas" + if (mascota) ", con mascotas" else ""),
        Sitio("Airbnb", linkAirbnb(destino, ida, vuelta, mascota), "Lugar entero para 2" + if (mascota) ", con mascota" else ""),
        Sitio("Trivago", linkTrivago(destino, mascota), "Compara precios de varios sitios a la vez"),
        Sitio("Despegar", linkDespegar(destino, mascota), "Muy usado en Argentina, a veces con cuotas"),
        Sitio("AlquilerArgentina", linkAlquilerArgentina(destino, mascota), "Cabañas y deptos de dueños directos"),
        Sitio("Turismo oficial", linkTurismo(destino, mascota), "Alojamientos registrados en la dirección de turismo"),
    )
}
