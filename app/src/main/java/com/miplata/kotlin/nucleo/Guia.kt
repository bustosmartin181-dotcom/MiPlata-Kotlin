package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.LocalDateTime

/* 📍 La guía de paseos: con el lugar que da el GPS y la hora decide qué avisar ("están en el Muelle Vergara",
   "ahora podrían ir a…"). Acá solo están las cuentas, sin Android; el GPS y las notificaciones van en GuiaPaseos.kt. */
object Guia {
    /** Minutos adentro de un lugar para saludar que llegaron (pasar por la puerta en micro no cuenta). */
    const val PARA_LLEGAR = 3
    /** Cuánto hay que quedarse para que cuente como visitado: la mitad de lo que lleva, entre 8 y 30 minutos. */
    fun paraContar(p: Paseos.Punto) = (p.minutos / 2).coerceIn(8, 30)
    const val ALOJAMIENTO = "El alojamiento"

    /** El día que llegan, antes del check-in: hasta qué minuto hay que hacer tiempo y dónde queda el alojamiento. */
    data class Espera(val hasta: Int, val lat: Double, val lon: Double, val dir: String) {
        val aloj get() = Paseos.Paseo("🏠", ALOJAMIENTO, 0, "", "", dir, Paseos.Como.AUTO)
    }
    /** Hasta cuántos metros de caminata se sugiere ir a pie. */
    private const val A_PIE_KM = 2.4
    /** Más lejos que esto, todavía no están en la zona. */
    private const val ZONA_KM = 40.0

    data class Aviso(val titulo: String, val texto: String, val destino: Paseos.Paseo? = null, val aPie: Boolean = true, val enAuto: Boolean = false)
    data class Idea(val paseo: Paseos.Paseo, val minutos: Int, val aPie: Boolean, val turno: Paseos.Turno?)

    /** Lo que la guía recuerda. [hechos] vale para todo el viaje; lo demás, para el día [fecha]. [lugar] = dónde están ("" = en ningún paseo), desde el minuto [desde]. */
    data class Estado(val fecha: String = "", val hechos: Set<String> = emptySet(), val lugar: String = "", val desde: Int = 0, val llego: Boolean = false,
                      val sugerido: String = "", val descartados: Set<String> = emptySet(), val cerca: Set<String> = emptySet(), val ultimo: Int = NUNCA) {
        fun en(hoy: String) = if (hoy == fecha) this else Estado(hoy, hechos)
        fun aJson(): JsonObject = buildJsonObject {
            put("f", fecha); put("l", lugar); put("d", desde); put("ll", llego); put("s", sugerido); put("u", ultimo)
            put("h", JsonArray(hechos.map(::JsonPrimitive))); put("x", JsonArray(descartados.map(::JsonPrimitive))); put("c", JsonArray(cerca.map(::JsonPrimitive)))
        }
        companion object {
            fun desde(t: String?): Estado = runCatching {
                val o = Json.parseToJsonElement(t!!).jsonObject
                fun s(k: String) = o[k]?.jsonPrimitive?.content ?: ""
                fun l(k: String) = (o[k] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }.toSet()
                Estado(s("f"), l("h"), s("l"), s("d").toInt(), s("ll") == "true", s("s"), l("x"), l("c"), s("u").toInt())
            }.getOrDefault(Estado())
        }
    }
    private const val NUNCA = -999

    private fun metros(p: Paseos.Punto, lat: Double, lon: Double) = NaftaRuta.km(p.lat, p.lon, lat, lon) * 1000

    /** En qué paseo están. Para salir de [actual] hay que alejarse 60 metros más que para entrar: el GPS tiembla. Si hay uno adentro de otro, gana el más chico. */
    fun donde(lista: List<Paseos.Paseo>, lat: Double, lon: Double, actual: String = ""): Paseos.Paseo? = lista
        .filter { p -> p.punto?.let { metros(it, lat, lon) <= it.radio + (if (p.nombre == actual) 60 else 0) } == true }
        .minByOrNull { it.punto!!.radio }

    fun enLaZona(lista: List<Paseos.Paseo>, lat: Double, lon: Double) = lista.any { p -> p.punto?.let { metros(it, lat, lon) < ZONA_KM * 1000 } == true }

    /** Si a esa hora está abierto y quedan al menos 20 minutos. */
    fun abierto(p: Paseos.Paseo, dia: Int, minuto: Int) = p.punto?.franjas.orEmpty().any { dia in it.dias && minuto >= it.abre && minuto <= it.cierra - 20 }
    private fun cierra(p: Paseos.Paseo, dia: Int, minuto: Int) = p.punto?.franjas.orEmpty().firstOrNull { dia in it.dias && minuto in it.abre..it.cierra }?.cierra

    /** Cuánto se tarda, a ojo: a pie si es cerca; si no, en micro o tren contando la espera. */
    fun viaje(p: Paseos.Punto, lat: Double, lon: Double): Pair<Int, Boolean> {
        val km = metros(p, lat, lon) / 1000 * 1.3
        return if (km <= A_PIE_KM) Math.ceil(km / 4.5 * 60).toInt().coerceAtLeast(1) to true else (Math.ceil((12 + km / 18 * 60) / 5) * 5).toInt() to false
    }

    /** A dónde podrían ir ahora: primero lo que falta del plan de hoy, en orden; después lo más cercano. Solo lugares abiertos y sin visitar. */
    fun ideas(e: Estado, lista: List<Paseos.Paseo>, hoy: List<Paseos.Turno>, lat: Double, lon: Double, dia: Int, minuto: Int, espera: Espera? = null): List<Idea> {
        val l = lista.filter { it.punto != null && it.nombre !in e.hechos && it.nombre != e.lugar && it.nombre !in e.descartados && metros(it.punto, lat, lon) < ZONA_KM * 1000 }
            .map { p -> val (m, pie) = viaje(p.punto!!, lat, lon); Idea(p, m, pie, hoy.firstOrNull { it.paseo.nombre == p.nombre }) }
        /* antes del check-in: vueltas cortas y a pie, que alcancen para volver a tiempo; primero cambiar los dólares */
        if (espera != null) return l.filter { i -> i.aPie && abierto(i.paseo, dia, minuto + i.minutos) &&
                minuto + i.minutos + paraContar(i.paseo.punto!!) + viaje(i.paseo.punto, espera.lat, espera.lon).first <= espera.hasta }
            .sortedWith(compareBy({ Paseos.HASTA_EL_CHECK_IN.indexOf(it.paseo.nombre).let { n -> if (n < 0) 99 else n } }, { it.minutos }))
        val (plan, otros) = l.partition { it.turno != null }
        /* algo del plan que abre más tarde (los mariscos, por ejemplo) sirve igual si falta menos de una hora */
        fun sirve(i: Idea) = abierto(i.paseo, dia, minuto + i.minutos) || i.turno != null && abierto(i.paseo, dia, minuto + i.minutos + 60)
        /* lo del plan que ya quedó muy atrás (un museo de la mañana, a la tarde) va después de lo que viene */
        return plan.filter(::sirve).sortedBy { val h = Paseos.minutos(it.turno!!.hora); if (h < minuto - 120) h + 24 * 60 else h } + otros.filter(::sirve).sortedBy { it.minutos }
    }

    /** Si se sugiere es porque está abierto: "Lunes cerrado" confunde. */
    private fun sinLunes(p: Paseos.Paseo) = p.detalle.replace(" Lunes cerrado.", "")

    fun hora(m: Int) = "%d:%02d".format(m / 60, m % 60)
    private fun horaCorta(m: Int) = if (m % 60 == 0) "${m / 60}" else hora(m)

    private fun alAlojamiento(e: Estado, x: Espera, minuto: Int) = e.copy(sugerido = ALOJAMIENTO, ultimo = minuto) to
        Aviso("🏠 Vayan yendo al alojamiento", "Se puede entrar desde las ${hora(x.hasta)}.", x.aloj.takeIf { x.dir.isNotBlank() }, enAuto = true)

    /** "Ahora podrían ir a…". */
    fun siguiente(e: Estado, lista: List<Paseos.Paseo>, hoy: List<Paseos.Turno>, lat: Double, lon: Double, dia: Int, minuto: Int, falta: Espera? = null): Pair<Estado, Aviso> {
        val i = ideas(e, lista, hoy, lat, lon, dia, minuto, falta).firstOrNull()
        if (falta != null && i == null) return if (falta.hasta - minuto <= 40) alAlojamiento(e, falta, minuto)
            else e.copy(sugerido = NADA, ultimo = minuto) to Aviso("Falta para el check-in", "Se puede entrar desde las ${hora(falta.hasta)}. No hay otro paseo corto y a pie que entre antes: buen momento para comer algo. Les aviso cuando sea hora de ir.")
        if (i == null) return e.copy(sugerido = NADA, ultimo = minuto) to Aviso("Por ahora no hay otro paseo abierto cerca", "Buen momento para descansar o comer algo. Más tarde o mañana les sigo avisando.")
        val p = i.paseo
        val espera = i.turno?.let { Paseos.minutos(it.hora) - minuto - i.minutos } ?: 0
        val texto = listOfNotNull(
            if (espera >= 45 && minuto in 12 * 60 until 15 * 60 + 30 && p.clp >= 0) "Es buena hora para almorzar primero." else null,
            if (i.aPie) "Queda a unos ${i.minutos} min a pie." else "Queda a unos ${i.minutos} min en ${if (p.como == Paseos.Como.AUTO) "auto" else "micro o tren"}.",
            if (espera >= 45) "En el plan está a las ${i.turno!!.hora}." else null,
            cierra(p, dia, minuto + i.minutos)?.takeIf { p.punto!!.franjas.first().let { f -> f.abre >= 10 * 60 } }?.let { "Abierto hasta las ${horaCorta(it)}." },
            if (p.gratis) "Es gratis." else if (p.clp > 0) "Sale ${p.precio} por persona." else null,
            if (falta != null) "Tienen tiempo: el check-in es a las ${hora(falta.hasta)}." else null,
            p.llegar.takeIf { it.isNotEmpty() && !i.aPie }, sinLunes(p)).joinToString(" ")
        return e.copy(sugerido = p.nombre, ultimo = minuto) to Aviso("Ahora podrían ir a… ${p.icono} ${p.nombre}", texto, p, i.aPie)
    }
    private const val NADA = "-"
    private const val LLEGADA = "llegada"

    /** Tocaron "Otra idea": la que se mostró no va más por hoy. Cuando se terminan, empieza de nuevo. */
    fun otra(e: Estado, lista: List<Paseos.Paseo>, hoy: List<Paseos.Turno>, lat: Double, lon: Double, dia: Int, minuto: Int, espera: Espera? = null): Pair<Estado, Aviso> {
        val sin = if (e.sugerido.isEmpty() || e.sugerido == NADA || e.sugerido == ALOJAMIENTO) e else e.copy(descartados = e.descartados + e.sugerido)
        return siguiente(if (ideas(sin, lista, hoy, lat, lon, dia, minuto, espera).isEmpty()) sin.copy(descartados = emptySet()) else sin, lista, hoy, lat, lon, dia, minuto, espera)
    }

    /** Llegó un punto del GPS: qué cambia y qué avisar (casi siempre, nada). [kmh] = a qué velocidad van. */
    fun paso(e: Estado, lista: List<Paseos.Paseo>, hoy: List<Paseos.Turno>, lat: Double, lon: Double, dia: Int, minuto: Int, kmh: Double, espera: Espera? = null): Pair<Estado, Aviso?> {
        /* recién llegan a la ciudad el primer día y todavía no pueden entrar al alojamiento */
        if (espera != null && LLEGADA !in e.cerca && NaftaRuta.km(espera.lat, espera.lon, lat, lon) < 4) {
            val n = e.copy(cerca = e.cerca + LLEGADA)
            val libres = espera.hasta - minuto
            if (libres <= 40) return alAlojamiento(n, espera, minuto)
            val centro = lista.firstOrNull { it.nombre == Paseos.HASTA_EL_CHECK_IN.first() && it.nombre !in e.hechos }
            return n.copy(sugerido = centro?.nombre ?: "", ultimo = minuto) to Aviso("🎉 ¡Llegaron! El check-in es a las ${hora(espera.hasta)}",
                "Tienen ${if (libres >= 60) "unas ${libres / 60} h" + (if (libres % 60 >= 15) " y ${libres % 60} min" else "") else "$libres min"} para dar una vuelta. Dejen el auto en un estacionamiento pago, sin nada a la vista (en el centro está el subterráneo de Plaza Sucre), y cambien los dólares en Arlegui: cierra entre las 17 y las 18.", centro, enAuto = true)
        }
        val aca = donde(lista, lat, lon, e.lugar)
        if (aca == null || aca.nombre != e.lugar) {
            /* se fueron del lugar antes de que les dijera cómo seguir */
            val seFueron = e.lugar.isNotEmpty() && e.lugar !in e.hechos
            val faltaDecir = e.lugar.isNotEmpty() && e.llego && e.sugerido.isEmpty()
            if (aca != null) return e.copy(lugar = aca.nombre, desde = minuto, llego = false, sugerido = "") to null
            val libre = e.copy(lugar = "", llego = false)
            /* si estuvieron poco no cuenta como visitado, pero no se lo vuelve a sugerir en el momento */
            if (faltaDecir) return siguiente(if (seFueron) libre.copy(descartados = e.descartados + e.lugar) else libre, lista, hoy, lat, lon, dia, minuto, espera)
            /* caminando cerca de algo que no vieron */
            if (kmh > 7 || minuto - e.ultimo < 20) return libre to null
            val i = ideas(libre, lista, hoy, lat, lon, dia, minuto, espera).filter { it.paseo.nombre !in e.cerca && it.paseo.nombre != e.sugerido && metros(it.paseo.punto!!, lat, lon) - it.paseo.punto.radio < 250 }
                .minByOrNull { it.minutos } ?: return libre to null
            val p = i.paseo
            return libre.copy(cerca = e.cerca + p.nombre, ultimo = minuto) to
                Aviso("Están cerca de… ${p.icono} ${p.nombre}", "A unos ${i.minutos} min a pie. ${if (p.gratis) "Es gratis. " else if (p.clp > 0) "Sale ${p.precio} por persona. " else ""}${sinLunes(p)}", p)
        }
        val van = minuto - e.desde
        if (!e.llego) {
            if (van < PARA_LLEGAR) return e to null
            val listo = e.copy(llego = true)
            return if (aca.nombre in e.hechos) listo to null
            else listo.copy(ultimo = minuto) to Aviso("Llegaron: ${aca.icono} ${aca.nombre}", "${sinLunes(aca)} En un rato les digo a dónde podrían ir después.")
        }
        val f = if (van >= paraContar(aca.punto!!)) e.copy(hechos = e.hechos + aca.nombre) else e
        /* antes del check-in, si ya hay que ir saliendo no se espera a que terminen */
        val hayQueIr = espera != null && minuto >= espera.hasta - 10 - viaje(aca.punto, espera.lat, espera.lon).first
        if (hayQueIr && e.sugerido != ALOJAMIENTO) return alAlojamiento(f, espera!!, minuto)
        if (f.sugerido.isEmpty() && van >= aca.punto.minutos) return siguiente(f, lista, hoy, lat, lon, dia, minuto, espera)
        return f to null
    }

    /* ---------------- 🕐 los avisos por hora (andan sin GPS) ---------------- */

    /** [turno] null = el aviso de la mañana, con el plan del día. */
    data class Evento(val cuando: LocalDateTime, val dia: Paseos.Dia, val turno: Paseos.Turno?, val checkIn: Boolean = false)

    /** El día que llegan hay dos: a la mañana, para prender la guía, y antes del check-in. El que se van, ninguno: depende de la ruta. */
    fun eventos(dias: List<Paseos.Dia>, fechaIda: String, noches: Int): List<Evento> {
        val ida = runCatching { LocalDate.parse(fechaIda) }.getOrNull() ?: return emptyList()
        val llegada = dias.firstOrNull { it.dia == 1 }?.let { d -> listOf(Evento(ida.atTime(9, 0), d, null), Evento(ida.atStartOfDay().plusMinutes(Paseos.minutos(Paseos.CHECK_IN) - 20L), d, null, checkIn = true)) }.orEmpty()
        return llegada + dias.filter { d -> d.dia in 2..noches && d.turnos.isNotEmpty() }.flatMap { d ->
            val f = ida.plusDays(d.dia - 1L).atStartOfDay()
            listOf(Evento(f.plusMinutes(Paseos.minutos(d.turnos.first().salir) - 45L), d, null)) + d.turnos.map { Evento(f.plusMinutes(Paseos.minutos(it.salir).toLong()), d, it) }
        }.sortedBy { it.cuando }
    }

    fun avisoDe(ev: Evento, hechos: Set<String> = emptySet(), dirAloj: String = ""): Aviso {
        if (ev.checkIn) return Aviso("🏠 A las ${Paseos.CHECK_IN} pueden entrar al alojamiento", "Si ya están en Viña, vayan yendo.", Espera(0, 0.0, 0.0, dirAloj).aloj.takeIf { dirAloj.isNotBlank() }, enAuto = true)
        if (ev.turno == null && ev.dia.dia == 1) return Aviso("🚗 ¡Buen viaje a Viña!", "Toquen acá para prender la guía con GPS: si llegan antes de las ${Paseos.CHECK_IN}, les va diciendo qué hacer hasta el check-in.")
        val quedan = ev.dia.turnos.filter { it.paseo.nombre !in hechos }
        val t = ev.turno ?: return Aviso("☀️ Hoy: ${ev.dia.titulo}", if (quedan.isEmpty()) "Ya hicieron todo lo de hoy. Toquen acá para prender la guía con GPS y ver otras ideas." else quedan.joinToString(" · ") { "${it.hora} ${it.paseo.nombre}" } + ". Toquen acá para prender la guía con GPS.")
        val p = t.paseo
        return Aviso((if (t.salir != t.hora) "Hora de salir para… " else "Ahora toca… ") + "${p.icono} ${p.nombre}",
            listOfNotNull("En el plan está a las ${t.hora}.", p.llegar.ifEmpty { null }, sinLunes(p)).joinToString(" "), p, p.como == Paseos.Como.A_PIE)
    }

    /** El GPS ya se ocupa si están en ese lugar, si ya fueron, si se lo acaba de sugerir o si todavía están disfrutando otro. */
    fun avisarPorHora(ev: Evento, e: Estado, conGps: Boolean): Boolean {
        if (ev.checkIn) return !(conGps && e.sugerido == ALOJAMIENTO)
        val n = ev.turno?.paseo?.nombre ?: return true
        return n !in e.hechos && !(conGps && (e.lugar == n || e.sugerido == n || e.llego && e.sugerido.isEmpty()))
    }

    /** El camino desde donde están ahora. */
    fun camino(p: Paseos.Paseo, aPie: Boolean, enAuto: Boolean = false) = "https://www.google.com/maps/dir/?api=1&destination=" + java.net.URLEncoder.encode(p.busqueda, "UTF-8") + "&travelmode=" + (if (enAuto || !aPie && p.como == Paseos.Como.AUTO) "driving" else if (aPie) "walking" else "transit")
}
