package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/* ⛽ ¿Dónde cargo? El mapita del viaje y en qué estación conviene cargar.
   - Con internet (wifi o datos) se bajan UNA vez las estaciones de toda la ruta (OpenStreetMap),
     el pueblo donde queda cada una y su precio: en Argentina la base oficial de la Secretaría de Energía (súper),
     en Chile "Bencina en Línea" de la CNE (93). Todo queda guardado en el teléfono.
   - En la ruta, sin señal, con el GPS del teléfono se sabe en qué km del camino vas, y con los km que hiciste
     desde la última carga y lo que gasta tu auto, cuánto le queda al tanque.
   - El consejo: cargar lo menos posible donde es caro y llenar donde es barato, sin quedarse nunca con menos de
     [MINIMO] litros, y llegando a la estación barata o al final con [RESERVA] litros. Subiendo el auto gasta más y bajando menos (Relieve). */
object DondeCargo {
    /** Con cuántos litros conviene llegar a la estación barata o al final del tramo. */
    const val RESERVA = PlanCarga.RESERVA
    /** Nunca llegar a una estación con menos que esto. */
    const val MINIMO = 4.0
    /** Menos de esto no vale la pena parar (salvo que haga falta para llegar). */
    const val CARGA_CHICA = 3.0
    /** A cuántos km del camino puede estar la estación. */
    const val RADIO_KM = 2.5

    /** Una estación del camino. [km] = en qué km de la ruta queda (desde la salida). [precio] en la moneda de [pais] (0 = sin dato). */
    data class Estacion(val nombre: String, val lat: Double, val lon: Double, val km: Double, val pais: String,
                        val precio: Double = 0.0, val fecha: String = "", val lugar: String = "") {
        /** "Uspallata · YPF" */
        val titulo: String get() = listOf(lugar, nombre).filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { "Estación del km ${km.toLong()}" }
    }

    /** Lo guardado del viaje para usar sin internet. [puntos] = el camino (lat, lon) cada ~1 km. */
    data class Mapa(val puntos: List<Pair<Double, Double>>, val kmFrontera: Double, val estaciones: List<Estacion>,
                    val desde: String = "", val hasta: String = "", val fecha: String = "",
                    /** Qué precios se pudieron bajar: "AR", "CL" (vacío = ninguno, van los del plan). */
                    val precios: List<String> = emptyList()) {
        val acum: DoubleArray by lazy { ViajeRuta.acumulado(puntos) }
        val total: Double get() = acum.lastOrNull() ?: 0.0
        /** Los km de cordillera: desde Uspallata hasta Los Andes. */
        val cordillera: ClosedFloatingPointRange<Double>? get() =
            if (kmFrontera > 0) (kmFrontera - PlanCarga.KM_ULTIMA_AR)..(kmFrontera + PlanCarga.KM_CORDILLERA_ALLA) else null

        /** En qué km del camino estás y a cuántos km del camino (si te fuiste lejos, el mapita igual te muestra). */
        fun ubicar(lat: Double, lon: Double): Pair<Double, Double> {
            if (puntos.isEmpty()) return 0.0 to Double.MAX_VALUE
            var mejor = 0; var dist = Double.MAX_VALUE
            for (i in puntos.indices) {
                val d = NaftaRuta.km(lat, lon, puntos[i].first, puntos[i].second)
                if (d < dist) { dist = d; mejor = i }
            }
            return acum[mejor] to dist
        }

        /** ¿Cruza por el Cristo Redentor? Es el paso del que se sabe la altura de cada tramo. */
        val conRelieve: Boolean by lazy {
            kmFrontera > 0 && acum.indexOfFirst { it >= kmFrontera }.takeIf { it >= 0 }?.let { i ->
                NaftaRuta.km(puntos[i].first, puntos[i].second, PeajesRuta.CRISTO_REDENTOR.lat, PeajesRuta.CRISTO_REDENTOR.lon) < 20 } == true
        }

        /** Los km de llano que gastarían lo mismo que ir del km [a] al [b]. El orden importa: [a] > [b] es volver (se sube lo que se bajó). */
        fun planos(a: Double, b: Double): Double {
            if (conRelieve) return Relieve.planos(a - kmFrontera, b - kmFrontera)
            val lo = min(a, b); val hi = max(a, b)
            val c = cordillera
            val enCord = if (c == null) 0.0 else max(0.0, min(hi, c.endInclusive) - max(lo, c.start))
            return (hi - lo - enCord) + enCord * PlanCarga.CORDILLERA
        }

        /** Litros que se gastan yendo del km [a] al [b], con lo que suma la subida y lo que ahorra la bajada. */
        fun litros(a: Double, b: Double, kmPorLitro: Double): Double = if (kmPorLitro <= 0) 0.0 else planos(a, b) / kmPorLitro

        fun aJson(): JsonObject = JsonObject(mapOf(
            "p" to JsonArray(puntos.map { JsonArray(listOf(JsonPrimitive(r5(it.first)), JsonPrimitive(r5(it.second)))) }),
            "kf" to JsonPrimitive(kmFrontera), "d" to JsonPrimitive(desde), "h" to JsonPrimitive(hasta), "f" to JsonPrimitive(fecha),
            "pr" to JsonArray(precios.map { JsonPrimitive(it) }),
            "e" to JsonArray(estaciones.map { e -> JsonObject(mapOf("n" to JsonPrimitive(e.nombre), "la" to JsonPrimitive(r5(e.lat)),
                "lo" to JsonPrimitive(r5(e.lon)), "k" to JsonPrimitive(Math.round(e.km * 10) / 10.0), "pa" to JsonPrimitive(e.pais),
                "$" to JsonPrimitive(e.precio), "fe" to JsonPrimitive(e.fecha), "l" to JsonPrimitive(e.lugar))) })))

        companion object {
            private fun r5(x: Double) = Math.round(x * 100_000) / 100_000.0
            fun desde(o: JsonObject?): Mapa? = runCatching {
                o ?: return null
                fun t(j: JsonObject, c: String) = (j[c] as? JsonPrimitive)?.contentOrNull ?: ""
                val pts = (o["p"] as JsonArray).map { val a = it.jsonArray; a[0].num() to a[1].num() }
                val es = (o["e"] as? JsonArray).orEmpty().map { val j = it.jsonObject
                    Estacion(t(j, "n"), j["la"].num(), j["lo"].num(), j["k"].num(), t(j, "pa"), j["$"].num(), t(j, "fe"), t(j, "l")) }
                Mapa(pts, o["kf"].num(), es, t(o, "d"), t(o, "h"), t(o, "f"), (o["pr"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull })
            }.getOrNull()?.takeIf { it.puntos.size >= 2 }
        }
    }

    /* ======================= el consejo ======================= */

    /** Una estación de adelante: a cuántos km y con cuántos litros llegás sin cargar antes (menos de [MINIMO] = no llegás). */
    data class Adelante(val e: Estacion, val kmHasta: Double, val llegasCon: Double) {
        val llega: Boolean get() = llegasCon >= MINIMO
    }

    /**
     * @param estacion dónde cargar (null = no hace falta cargar por ahora).
     * @param litros cuántos litros cargar ahí. [lleno] = llenar el tanque.
     * @param deVuelta la estación es del camino de vuelta (estás yendo o paseando allá).
     * @param porque la explicación, en criollo.
     * @param apurado no llegás con reserva ni a la primera: cargá en la primera que aparezca.
     * @param llegasAlFinCon con cuántos litros llegás al final de este tramo ([fin]) sin cargar.
     */
    data class Consejo(val estacion: Estacion?, val litros: Double, val lleno: Boolean, val kmHasta: Double, val deVuelta: Boolean,
                       val porque: String, val apurado: Boolean, val otras: List<Adelante>, val llegasAlFinCon: Double, val fin: String)

    /**
     * El viaje entero como una sola línea: la ida (km 0 → total), el paseo allá ([paseo] km) y la vuelta (total → 0).
     * Así, yendo, la app ya sabe que conviene llenar en Argentina para pasear y volver, y volviendo, que en Chile
     * alcanza con cargar lo justo para llegar a Uspallata.
     * @param kmAhora en qué km del camino estás. [ida] = vas hacia el destino o estás allá (false = volviendo a casa).
     * @param litros lo que le queda al tanque. [tanque] = capacidad.
     * @param idaYVuelta false = viaje de solo ida (no se cuenta ni paseo ni vuelta).
     * @param precioEnPesos el litro de cada estación pasado a pesos argentinos (para comparar Argentina con Chile).
     */
    fun aconsejar(m: Mapa, kmAhora: Double, ida: Boolean, litros: Double, kmPorLitro: Double, tanque: Double,
                  precioEnPesos: (Estacion) -> Double, idaYVuelta: Boolean = true, paseo: Double = PlanCarga.PASEO): Consejo {
        val t = m.total
        val p = if (idaYVuelta) paseo else 0.0
        val largo = if (idaYVuelta) 2 * t + p else t
        /* km "de la línea" de cada km del camino, de ida o de vuelta */
        fun virt(km: Double, vuelta: Boolean) = if (vuelta) 2 * t + p - km else km
        val pos = virt(kmAhora.coerceIn(0.0, t), !ida && idaYVuelta)
        val finTramo = if (ida || !idaYVuelta) t else largo
        val finNombre = (if (ida || !idaYVuelta) m.hasta else m.desde).ifBlank { if (ida) "destino" else "casa" }
        val c = gasto(m, p, kmPorLitro)
        data class V(val e: Estacion, val v: Double, val vuelta: Boolean)
        val todas = (m.estaciones.map { V(it, virt(it.km, false), false) } +
            (if (idaYVuelta) m.estaciones.map { V(it, virt(it.km, true), true) } else emptyList()))
        val adelante = todas.filter { it.v > pos + 0.3 && it.v <= largo }.sortedBy { it.v }
        val otras = adelante.filter { it.v <= finTramo }.take(8).map { Adelante(it.e, it.v - pos, litros - c(pos, it.v)) }
        val alFin = litros - c(pos, finTramo)
        fun consejo(x: V?, l: Double, lleno: Boolean, porque: String, apurado: Boolean = false) =
            Consejo(x?.e, l, lleno, x?.let { it.v - pos } ?: (finTramo - pos), x != null && x.vuelta && ida, porque, apurado, otras, alFin, finNombre)

        if (adelante.isEmpty()) return consejo(null, 0.0, false,
            if (alFin >= MINIMO) "No hay más estaciones guardadas en el camino, pero llegás a $finNombre con unos ${l1(alFin)} L."
            else "No hay más estaciones guardadas en el camino. Cargá en la primera que veas.", apurado = alFin < MINIMO)

        var nafta = litros; var antes = pos
        adelante.forEachIndexed { i, s ->
            nafta -= c(antes, s.v); antes = s.v
            val resto = adelante.drop(i + 1)
            val ps = precioEnPesos(s.e)
            val proxima = resto.firstOrNull()
            val hastaProxima = c(s.v, proxima?.v ?: largo)
            /* si con lo que tenés llegás bien a una estación igual o más barata (o al final), no se para acá */
            val igualOMasBarata = resto.firstOrNull { precioEnPesos(it.e) <= ps * 1.01 && nafta - c(s.v, it.v) >= RESERVA }
            val alcanzaAlFin = nafta - c(s.v, largo) >= RESERVA
            if ((igualOMasBarata != null && nafta - hastaProxima >= MINIMO) || alcanzaAlFin) return@forEachIndexed
            /* hay que cargar acá: lo justo para llegar a una más barata, o lleno (o lo que haga falta hasta el final) */
            val masBarata = resto.firstOrNull { precioEnPesos(it.e) < ps * 0.98 && c(s.v, it.v) + RESERVA <= tanque }
            var meta = if (masBarata != null) c(s.v, masBarata.v) + RESERVA else min(tanque, c(s.v, largo) + RESERVA)
            meta = min(tanque, max(meta, hastaProxima + MINIMO))
            val cargar = meta - nafta
            val hace = nafta - hastaProxima < MINIMO
            if (cargar < CARGA_CHICA && !hace) return@forEachIndexed
            val apurado = i == 0 && nafta < MINIMO
            val lleno = meta >= tanque - 0.5
            val l = if (lleno) ceil(tanque - max(0.0, nafta)) else ceil(cargar)
            val gap = (proxima?.v ?: largo) - s.v
            val cord = m.cordillera?.let { cr ->
                val k2 = proxima?.e?.km ?: if (s.vuelta || !idaYVuelta) 0.0 else t
                max(s.e.km, k2) > cr.start && min(s.e.km, k2) < cr.endInclusive && (proxima == null || proxima.vuelta == s.vuelta)
            } == true
            val porque = when {
                apurado -> "Con lo que te queda llegás muy justo (unos ${l1(nafta)} L). Cargá ahí sin falta."
                masBarata != null && !lleno -> "Con ${l.toLong()} L llegás a ${masBarata.e.titulo} con ${RESERVA.toInt()} L de reserva, y allá el litro sale más barato" +
                    (if (masBarata.e.pais != s.e.pais && masBarata.e.pais == "AR") " (en Argentina)." else ".")
                proxima == null -> "Es la última estación antes de llegar a ${m.desde.ifBlank { "casa" }}." +
                    (if (lleno) "" else " Con ${l.toLong()} L llegás con ${RESERVA.toInt()} L de reserva.")
                cord && gap >= 60 -> "Es la última estación antes de la cordillera: ${gap.toLong()} km sin estaciones y con la subida, que gasta más (ya está contada)." +
                    (if (lleno) " Además allá la bencina sale más cara: mejor salir lleno." else "")
                gap >= 80 -> "Es la última estación en ${gap.toLong()} km." + (if (lleno) " Mejor salir lleno." else " Con ${l.toLong()} L llegás bien.")
                lleno -> "Más adelante la bencina sale más cara: conviene llenar acá."
                else -> "Con lo que tenés no llegás con reserva a una estación más barata. Con ${l.toLong()} L seguís tranquilo."
            }
            return consejo(s, l, lleno, porque, apurado)
        }
        return consejo(null, 0.0, false, "No hace falta cargar por ahora: llegás a $finNombre con unos ${l1(alFin)} L.")
    }

    private fun l1(x: Double) = Math.round(max(0.0, x)).toString()

    /** Lo que se gasta entre dos puntos de la línea del viaje: la parte de ida, el paseo (llano) y la parte de vuelta. */
    private fun gasto(m: Mapa, p: Double, kmPorLitro: Double): (Double, Double) -> Double {
        val t = m.total
        return { a, b ->
            val lo = min(a, b); val hi = max(a, b)
            var l = 0.0
            if (lo < t) l += m.litros(lo, min(hi, t), kmPorLitro)
            val pl = max(0.0, min(hi, t + p) - max(lo, t)); if (pl > 0 && kmPorLitro > 0) l += pl / kmPorLitro
            if (hi > t + p) { val a2 = max(lo, t + p); l += m.litros(2 * t + p - a2, 2 * t + p - hi, kmPorLitro) }
            l
        }
    }

    /* ======================= el plan entero, antes de salir ======================= */

    /** Una parada del plan: dónde, cuántos litros ([lleno] = llenar), si es de la [vuelta], con cuánto llegás y por qué ahí. */
    data class Parada(val estacion: Estacion, val litros: Double, val lleno: Boolean, val vuelta: Boolean,
                      val llegasCon: Double, val porque: String)

    /** Todo el plan de cargas, de ida y de vuelta, y con cuánto llegás a destino y a casa. */
    data class Plan(val paradas: List<Parada>, val salisCon: Double, val llegasAlDestinoCon: Double, val llegasACasaCon: Double?) {
        val ida get() = paradas.filter { !it.vuelta }
        val vuelta get() = paradas.filter { it.vuelta }
    }

    /**
     * Arma el plan entero como si ya estuvieras viajando: salís de casa con [salisCon] litros (lleno),
     * y se va preguntando "¿dónde cargo?" en cada parada, igual que en el viaje. Así lo que ves antes de salir
     * es lo mismo que la app te va a decir en el camino (si el consumo real no cambia).
     */
    fun planEntero(m: Mapa, kmPorLitro: Double, tanque: Double, precioEnPesos: (Estacion) -> Double,
                   idaYVuelta: Boolean = true, paseo: Double = PlanCarga.PASEO, salisCon: Double = tanque): Plan {
        val t = m.total
        val p = if (idaYVuelta) paseo else 0.0
        val c = gasto(m, p, kmPorLitro)
        val paradas = ArrayList<Parada>()
        var pos = 0.0; var nafta = salisCon; var ida = true
        var alDestino: Double? = null
        for (vuelta in 0 until 16) {
            val kmAhora = if (ida) min(pos, t) else (2 * t + p - pos).coerceIn(0.0, t)
            val k = aconsejar(m, kmAhora, ida, nafta, kmPorLitro, tanque, precioEnPesos, idaYVuelta, paseo)
            val e = k.estacion
            if (e == null) {
                if (ida && idaYVuelta) {
                    /* llegás al destino, paseás, y arranca la vuelta */
                    if (alDestino == null) alDestino = nafta - c(pos, t)
                    nafta -= c(pos, t + p); pos = t + p; ida = false; continue
                }
                break
            }
            val deVuelta = !ida || k.deVuelta
            val v = if (deVuelta && idaYVuelta) 2 * t + p - e.km else e.km
            if (ida && deVuelta && alDestino == null) alDestino = nafta - c(pos, t)
            nafta -= c(pos, v)
            val llega = nafta
            nafta = min(tanque, max(0.0, nafta) + k.litros)
            paradas += Parada(e, k.litros, k.lleno, deVuelta && idaYVuelta, llega, k.porque)
            pos = v
            if (deVuelta) ida = false
        }
        val largo = if (idaYVuelta) 2 * t + p else t
        val destino = alDestino ?: (nafta - c(min(pos, t), t))
        return Plan(paradas, salisCon, destino, if (idaYVuelta) nafta - c(pos, largo) else null)
    }

    /* ======================= el consumo real y el tanque ======================= */

    /** Un momento del viaje: los km que marcaba el GPS y, si se sabía, en qué km de la ruta estaba y si iba o volvía. */
    data class Marca(val odo: Double, val km: Double? = null, val ida: Boolean = true)

    /** Una carga anotada: [odo] = km del GPS en ese momento; [km] = en qué km de la ruta (null = no se sabía). */
    data class Carga(val odo: Double, val litros: Double, val lleno: Boolean, val km: Double? = null, val ida: Boolean = true) {
        val marca get() = Marca(odo, km, ida)
    }

    /**
     * Los km planos que hizo el auto entre dos momentos (Relieve): lo que hizo por la ruta, con sus subidas y bajadas,
     * más lo que anduvo afuera de ella (vueltas, desvíos), como llano. Si el GPS estuvo apagado un rato no importa:
     * alcanza con saber dónde estaba antes y dónde está ahora. [paseo] = lo que se cuenta para andar allá si no se midió.
     */
    fun kmPlanos(m: Mapa?, a: Marca, b: Marca, paseo: Double = 0.0): Double {
        val odo = max(0.0, b.odo - a.odo)
        val ka = a.km; val kb = b.km
        if (m == null || ka == null || kb == null) return odo
        val t = m.total
        return when {
            /* fue hasta el destino y está volviendo */
            a.ida && !b.ida -> {
                val ruta = (t - ka) + (t - kb)
                m.planos(ka, t) + m.planos(t, kb) + (if (odo >= ruta * 0.9) max(0.0, odo - ruta) else paseo)
            }
            a.ida != b.ida || (if (a.ida) kb < ka else kb > ka) -> odo
            else -> m.planos(ka, kb) + max(0.0, odo - abs(kb - ka))
        }
    }

    /** Cuántos km por litro hizo el auto de verdad EN LLANO (entre cargas con tanque lleno) y en cuántos km se midió. null = falta medir.
        [planos] descuenta la subida: si no, medir de casa a Uspallata daría un auto gastador y la montaña se contaría dos veces. */
    fun kmPorLitroReal(cargas: List<Carga>, planos: (Carga, Carga) -> Double = { a, b -> b.odo - a.odo }): Pair<Double, Double>? {
        var km = 0.0; var l = 0.0
        var desde: Int? = null
        cargas.forEachIndexed { i, x ->
            if (!x.lleno) return@forEachIndexed
            desde?.let { d ->
                val k = planos(cargas[d], x)
                val lt = cargas.subList(d + 1, i + 1).sumOf { it.litros }
                if (k >= 30 && lt > 0) { km += k; l += lt }
            }
            desde = i
        }
        return if (l > 0 && km > 0) (km / l) to km else null
    }

    /** El km/l para las cuentas: el del plan, y a medida que se mide, el real (del todo a partir de 300 km medidos). */
    fun kmPorLitro(plan: Double, cargas: List<Carga>, planos: (Carga, Carga) -> Double = { a, b -> b.odo - a.odo }): Double {
        val r = kmPorLitroReal(cargas, planos) ?: return plan
        if (plan <= 0) return r.first
        val real = r.first.coerceIn(plan * 0.5, plan * 1.6)
        val peso = min(1.0, r.second / 300.0)
        return plan * (1 - peso) + real * peso
    }

    /** Lo que le queda al tanque: lo que tenía menos lo gastado en [kmPlanos] desde ahí. */
    fun litrosAhora(tenia: Double, kmPlanos: Double, kmPorLitro: Double, tanque: Double): Double =
        if (kmPorLitro <= 0) tenia else (tenia - max(0.0, kmPlanos) / kmPorLitro).coerceIn(0.0, max(tanque, tenia))

    /** El km/h promedio para decir "unos 13 minutos". */
    fun minutos(km: Double): Long = Math.round(km / 75.0 * 60)

    /* ======================= bajar todo (con internet) ======================= */

    /** Las estaciones y los pueblos cerca del camino, en una sola consulta a OpenStreetMap. */
    fun consulta(puntos: List<Pair<Double, Double>>): String {
        val linea = puntos.joinToString(",") { "%.4f,%.4f".format(java.util.Locale.US, it.first, it.second) }
        return "[out:json][timeout:90];(nwr(around:2500,$linea)[\"amenity\"=\"fuel\"];" +
            "node(around:15000,$linea)[\"place\"~\"^(city|town|village)$\"];);out center tags;"
    }

    data class Pueblo(val nombre: String, val lat: Double, val lon: Double, val grande: Boolean)
    data class Crudo(val nombre: String, val lat: Double, val lon: Double, val ciudad: String)

    /** Lee la respuesta de Overpass: estaciones (con marca o nombre) y pueblos. */
    fun leerOsm(json: String): Pair<List<Crudo>, List<Pueblo>> = runCatching {
        val est = ArrayList<Crudo>(); val pue = ArrayList<Pueblo>()
        (Json.parseToJsonElement(json).jsonObject["elements"] as? JsonArray).orEmpty().forEach { e ->
            val o = e as? JsonObject ?: return@forEach
            val c = (o["center"] as? JsonObject) ?: o
            val la = c["lat"].num(); val lo = c["lon"].num()
            if (la == 0.0 && lo == 0.0) return@forEach
            val tags = (o["tags"] as? JsonObject).orEmpty()
            fun t(k: String) = (tags[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (t("amenity") == "fuel") est += Crudo(marca(t("brand").ifBlank { t("operator") }.ifBlank { t("name") }), la, lo, t("addr:city"))
            else if (t("place").isNotBlank() && t("name").isNotBlank()) pue += Pueblo(t("name"), la, lo, t("place") != "village")
        }
        est to pue
    }.getOrDefault(emptyList<Crudo>() to emptyList())

    /** "YPF Uspallata", "Estación de Servicio Copec" → "YPF", "Copec". */
    fun marca(t: String): String {
        val conocidas = listOf("YPF", "Shell", "Axion", "Puma", "Gulf", "Copec", "Aramco", "Petrobras", "Enex", "Terpel", "Esmax", "Petrobras", "Dapsa", "Refinor", "Voy")
        return conocidas.firstOrNull { t.contains(it, ignoreCase = true) } ?: t.take(28)
    }

    /** Arma las estaciones del camino: km, país (antes o después de la frontera), pueblo más cercano; saca las repetidas. */
    fun armar(crudas: List<Crudo>, pueblos: List<Pueblo>, puntos: List<Pair<Double, Double>>, kmFrontera: Double, paisSinFrontera: String = "AR"): List<Estacion> {
        val m = Mapa(puntos, kmFrontera, emptyList())
        val out = ArrayList<Estacion>()
        crudas.forEach { e ->
            val (km, dist) = m.ubicar(e.lat, e.lon)
            if (dist > RADIO_KM) return@forEach
            if (out.any { NaftaRuta.km(it.lat, it.lon, e.lat, e.lon) < 0.15 }) return@forEach
            val pais = if (kmFrontera > 0) (if (km < kmFrontera) "AR" else "CL") else paisSinFrontera
            val pueblo = e.ciudad.ifBlank {
                pueblos.map { p -> p to NaftaRuta.km(e.lat, e.lon, p.lat, p.lon) * (if (p.grande) 0.7 else 1.0) }
                    .filter { it.second < 12 }.minByOrNull { it.second }?.first?.nombre.orEmpty()
            }
            out += Estacion(e.nombre, e.lat, e.lon, km, pais, lugar = pueblo)
        }
        return out.sortedBy { it.km }
    }

    /** Le pone a cada estación el precio de la base que corresponda (la más cercana a menos de 400 m). */
    fun conPrecios(estaciones: List<Estacion>, base: List<NaftaRuta.Estacion>, pais: String): List<Estacion> = estaciones.map { e ->
        if (e.pais != pais || base.isEmpty()) return@map e
        val b = base.minByOrNull { NaftaRuta.km(e.lat, e.lon, it.lat, it.lon) }
        if (b != null && NaftaRuta.km(e.lat, e.lon, b.lat, b.lon) <= 0.4) e.copy(precio = b.precio, fecha = b.fecha) else e
    }

    /** Lo que pasó al bajar (para avisar con honestidad). */
    data class Bajada(val mapa: Mapa, val avisos: List<String>)

    /**
     * Baja todo para usar sin internet. Llamar fuera del hilo principal.
     * @param baseAr las estaciones de la base argentina si ya se bajaron (null = se baja acá).
     */
    fun bajar(puntos: List<Pair<Double, Double>>, kmFrontera: Double, desde: String, hasta: String, hoy: String,
              baseAr: List<NaftaRuta.Estacion>? = null, paisSinFrontera: String = "AR"): Bajada {
        val pts = NaftaRuta.adelgazar(puntos, 1.0)
        val avisos = ArrayList<String>()
        val crudas = ArrayList<Crudo>(); val pueblos = ArrayList<Pueblo>()
        /* 1) OpenStreetMap, de a tramos: si un tramo falla, los demás igual quedan */
        val fallas = ArrayList<String>(); var tramosMal = 0
        NaftaRuta.adelgazar(pts, 5.0).chunked(60).forEach { trozo ->
            runCatching { leerOsm(pedirOsm(consulta(trozo))) }
                .onSuccess { (e, p) -> crudas += e; pueblos += p }
                .onFailure { tramosMal++; fallas += it.message ?: it.javaClass.simpleName }
        }
        /* 2) las bases de precios también traen dónde está cada estación: alcanzan si el mapa no respondió */
        val ar = if (baseAr != null) Result.success(baseAr) else runCatching { NaftaRuta.bajar() }
        val cl by lazy { runCatching { BencinaChile.bajar() } }
        val haciaChile = kmFrontera > 0 || paisSinFrontera == "CL"
        if (tramosMal > 0) {
            val osm = crudas.toList()
            (ar.getOrNull().orEmpty() + (if (haciaChile) cl.getOrNull().orEmpty() else emptyList())).forEach { b ->
                if (osm.none { NaftaRuta.km(it.lat, it.lon, b.lat, b.lon) < 0.4 })
                    crudas += Crudo(marca(b.marca).ifBlank { "Estación" }, b.lat, b.lon, b.lugar.substringBefore(',').trim())
            }
            avisos += if (crudas.isNotEmpty()) "El mapa de OpenStreetMap no respondió en $tramosMal tramo(s): usé las estaciones de las bases de precios."
                else "El mapa de OpenStreetMap no respondió."
        }
        var est = armar(crudas, pueblos, pts, kmFrontera, paisSinFrontera)
        if (est.isEmpty() && tramosMal > 0)
            throw Exception("no pude entrar a ningún servidor de estaciones (" + fallas.flatMap { it.split(", ") }.distinct().take(6).joinToString(", ") + ")")
        if (est.isEmpty()) avisos += "No encontré estaciones en el mapa del camino."
        val precios = ArrayList<String>()
        if (est.any { it.pais == "AR" }) ar
            .onSuccess { b -> est = conPrecios(est, b, "AR"); if (est.any { it.pais == "AR" && it.precio > 0 }) precios += "AR" }
            .onFailure { avisos += "No pude bajar los precios de Argentina: va el precio de la súper del plan." }
        if (est.any { it.pais == "CL" }) cl
            .onSuccess { b -> est = conPrecios(est, b, "CL"); if (est.any { it.pais == "CL" && it.precio > 0 }) precios += "CL"
                else avisos += "Bencina en Línea respondió pero no trajo precios de estas estaciones: va el precio de la bencina del plan." }
            .onFailure { avisos += "No pude entrar a Bencina en Línea (CNE): va el precio de la bencina del plan." }
        return Bajada(Mapa(pts, kmFrontera, est, desde, hasta, hoy, precios), avisos)
    }

    /** Los servidores del mapa de OpenStreetMap (Overpass). Con datos móviles muchos teléfonos salen a internet
        con la MISMA dirección (la comparte la compañía), y el servidor principal corta con "demasiados pedidos" (429):
        por eso se prueba en varios, y en cada uno dos veces. */
    val SERVIDORES_OSM = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
    )

    /** [apurado] = hay alguien esperando (la medición de la ruta): un intento por servidor, sin pausas, y arranca por el servidor [desde]. */
    internal fun pedirOsm(consulta: String, apurado: Boolean = false, desde: Int = 0, servidores: List<String> = SERVIDORES_OSM): String {
        val datos = ("data=" + URLEncoder.encode(consulta, "UTF-8")).toByteArray()
        val fallas = ArrayList<String>()
        val orden = servidores.indices.map { servidores[(it + desde) % servidores.size] }
        for (servidor in orden) for (intento in 0..(if (apurado) 0 else 1)) {
            if (Thread.currentThread().isInterrupted) throw Exception("se cortó la búsqueda")
            try {
                val c = (URL(servidor).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; doOutput = true; connectTimeout = if (apurado) 8_000 else 20_000; readTimeout = if (apurado) 25_000 else 100_000
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    setRequestProperty("User-Agent", "MisVacaciones-Android/1.0 (app personal)")
                }
                c.outputStream.use { it.write(datos) }
                val cod = c.responseCode
                if (cod in 200..299) {
                    val t = c.inputStream.bufferedReader().use { it.readText() }
                    if (t.trimStart().startsWith("{")) return t
                    fallas += "${URL(servidor).host}: respuesta rara"
                } else {
                    fallas += "${URL(servidor).host}: $cod"
                    c.disconnect()
                    if (cod == 429 || cod == 503 || cod == 504) { if (intento == 0 && !apurado) Thread.sleep(4_000) } else break
                }
            } catch (e: Exception) {
                fallas += "${URL(servidor).host}: ${e.javaClass.simpleName}"
                /* "no encuentro el servidor" con datos suele ser un corte de un segundo: se espera y se reintenta una vez */
                if (e is java.net.UnknownHostException) { if (intento == 0 && !apurado) Thread.sleep(3_000) else break }
            }
        }
        throw Exception("los servidores del mapa no respondieron (" + fallas.distinct().joinToString(", ") + ")")
    }
}

/* 🇨🇱 Bencina en Línea (Comisión Nacional de Energía de Chile): cada estación informa sus precios.
   No pude ver la respuesta desde la nube, así que la lectura es "a prueba de formatos": busca en el JSON
   cualquier cosa que tenga latitud, longitud y un precio de la bencina 93. Si no encuentra nada, la app usa el precio del plan. */
object BencinaChile {
    private val URLS = listOf(
        "https://api.bencinaenlinea.cl/api/busqueda_estacion_filtro",
        "https://api.bencinaenlinea.cl/api/estaciones",
    )

    fun bajar(): List<NaftaRuta.Estacion> {
        var ultimo: Exception? = null
        for (u in URLS) {
            try {
                val c = (URL(u).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000; readTimeout = 60_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "MisVacaciones-Android/1.0 (app personal)")
                }
                if (c.responseCode !in 200..299) { ultimo = Exception("Bencina en Línea respondió ${c.responseCode}"); continue }
                val l = leer(c.inputStream.bufferedReader().use { it.readText() })
                if (l.isNotEmpty()) return l
                ultimo = Exception("Bencina en Línea vino sin estaciones")
            } catch (e: Exception) { ultimo = e }
        }
        throw ultimo ?: Exception("No pude entrar a Bencina en Línea")
    }

    /** Lee cualquier JSON con estaciones: objetos con latitud/longitud y, adentro, el precio de la 93. */
    fun leer(json: String): List<NaftaRuta.Estacion> {
        val raiz = runCatching { Json.parseToJsonElement(json) }.getOrNull() ?: return emptyList()
        val out = ArrayList<NaftaRuta.Estacion>()
        fun numero(e: JsonElement?): Double? = (e as? JsonPrimitive)?.contentOrNull?.trim()?.replace(',', '.')?.toDoubleOrNull()
        fun clave(o: JsonObject, vararg nombres: String) = o.entries.firstOrNull { (k, _) -> nombres.any { k.equals(it, true) } }?.value
        fun visitar(e: JsonElement) {
            when (e) {
                is JsonArray -> e.forEach { visitar(it) }
                is JsonObject -> {
                    val ubic = (clave(e, "ubicacion", "location", "coordenadas") as? JsonObject) ?: e
                    val la = numero(clave(ubic, "latitud", "lat", "latitude"))
                    val lo = numero(clave(ubic, "longitud", "lng", "lon", "longitude"))
                    if (la != null && lo != null && la in -56.0..-17.0 && lo in -76.0..-66.0) {
                        val p = precio93(e)
                        if (p != null) {
                            val m = clave(e, "marca", "distribuidor", "bandera", "empresa")
                            val nom = (m as? JsonPrimitive)?.contentOrNull ?: (m as? JsonObject)?.let { (clave(it, "nombre", "name") as? JsonPrimitive)?.contentOrNull } ?: ""
                            out += NaftaRuta.Estacion(la, lo, p.first, p.second, "", nom.trim())
                        }
                    } else e.values.forEach { visitar(it) }
                }
                else -> {}
            }
        }
        visitar(raiz)
        return out
    }

    /** El precio de la gasolina 93 y su fecha, esté como esté guardado. */
    fun precio93(o: JsonObject): Pair<Double, String>? {
        fun num(e: JsonElement?) = (e as? JsonPrimitive)?.contentOrNull?.trim()?.replace(',', '.')?.toDoubleOrNull()
        fun fecha(j: JsonObject) = j.entries.firstOrNull { (k, _) -> k.contains("fecha", true) || k.contains("actualiz", true) }
            ?.let { (it.value as? JsonPrimitive)?.contentOrNull }?.take(10).orEmpty()
        fun es93(t: String) = Regex("""(^|\D)93(\D|$)""").containsMatchIn(t)
        /* 1) una clave que nombra la 93: "gasolina_93": 1290, "93": {"precio": 1290}, también dentro de "precios": {…} */
        val planos = listOf(o) + o.values.filterIsInstance<JsonObject>()
        for (j0 in planos) for ((k, v) in j0) {
            if (!es93(k)) continue
            num(v)?.takeIf { it in 300.0..5000.0 }?.let { return it to fecha(j0).ifBlank { fecha(o) } }
            (v as? JsonObject)?.let { j -> j.entries.firstOrNull { it.key.contains("precio", true) }?.let { num(it.value) }
                ?.takeIf { it in 300.0..5000.0 }?.let { return it to fecha(j).ifBlank { fecha(o) } } }
        }
        /* 2) una lista de combustibles: [{"nombre": "93", "precio": 1290}] */
        for (v in o.values) {
            val lista = (v as? JsonArray) ?: (v as? JsonObject)?.values?.let { JsonArray(it.toList()) } ?: continue
            for (x in lista) {
                val j = x as? JsonObject ?: continue
                val nombre = j.entries.filter { (k, _) -> !k.contains("precio", true) }.mapNotNull { (it.value as? JsonPrimitive)?.contentOrNull }.joinToString(" ")
                if (!es93(nombre) || nombre.contains("97") || nombre.contains("95")) continue
                j.entries.firstOrNull { it.key.contains("precio", true) || it.key.equals("valor", true) }?.let { num(it.value) }
                    ?.takeIf { it in 300.0..5000.0 }?.let { return it to fecha(j).ifBlank { fecha(o) } }
            }
        }
        return null
    }
}
