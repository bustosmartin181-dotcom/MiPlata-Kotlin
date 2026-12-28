package com.miplata.kotlin.nucleo

/* 🎡 Qué visitar en Viña del Mar y Valparaíso. Precios en pesos chilenos y horarios publicados, averiguados el [FECHA].
   Va guardado en la app: se ve sin internet. El camino desde el alojamiento lo calcula Google Maps. */
object Paseos {
    const val FECHA = "2026-12-27"

    /** Cómo conviene ir (el modo del camino en Google Maps). */
    enum class Como(val maps: String) { A_PIE("walking"), TREN("transit"), MICRO("transit"), AUTO("driving") }

    /** Un horario de apertura: qué días (1 = lunes … 7 = domingo) y de qué minuto a qué minuto del día. */
    data class Franja(val dias: IntRange, val abre: Int, val cierra: Int)

    /** Dónde queda, para que la guía con GPS lo reconozca. [radio] en metros: adentro de eso, "están ahí". [minutos] = cuánto se queda uno, más o menos. */
    data class Punto(val lat: Double, val lon: Double, val radio: Int, val minutos: Int, val franjas: List<Franja>)

    /** @param clp lo que sale por persona, en pesos chilenos (0 = gratis; -1 = depende de lo que pidan). @param extra lo que se paga una sola vez (el auto).
     *  @param busqueda lo que se le pide a Google Maps. @param llegar qué micro o tren tomar. @param punto null = la guía con GPS no lo busca. */
    data class Paseo(val icono: String, val nombre: String, val clp: Int, val horario: String, val detalle: String,
                     val busqueda: String, val como: Como, val extra: Int = 0, val llegar: String = "", val punto: Punto? = null,
                     /** Lo que sale antes de las 19 (0 = lo mismo a toda hora). */
                     val antesDeLas19: Int = 0) {
        val gratis: Boolean get() = clp == 0 && extra == 0
        val precio: String get() = if (gratis) "Gratis" else if (clp < 0) "A la carta" else "CLP " + miles(clp)
        val paraDos: Int get() = clp.coerceAtLeast(0) * 2 + extra
    }

    /** Un lugar del día y a qué hora. [salir] = a qué hora conviene arrancar para llegar (ahí avisa el teléfono). */
    data class Turno(val paseo: Paseo, val hora: String, val salir: String = hora) {
        val paraDos: Int get() = if (paseo.antesDeLas19 > 0 && minutos(hora) < 19 * 60) paseo.antesDeLas19 * 2 + paseo.extra else paseo.paraDos
    }

    /** Un día sugerido. [dia] 1 = el que llegan. [aparte] = lo que se paga además de las entradas, para los dos, y [aparteDe] dice qué es. */
    data class Dia(val dia: Int, val titulo: String, val consejo: String, val turnos: List<Turno>, val aparte: Int = 0, val aparteDe: String = "",
                   /** Si ese día también se puede hacer en auto. */
                   val auto: EnAuto? = null) {
        val paseos: List<Paseo> get() = turnos.map { it.paseo }
        val paraDos: Int get() = turnos.sumOf { it.paraDos } + aparte
        /** El mismo día, con los mismos horarios, pero en auto. */
        fun enAuto(v: Vacaciones): Dia = if (auto == null) this else copy(consejo = auto.consejo, aparte = auto.bencina(v) + auto.estacionar, aparteDe = "bencina (${miles(auto.bencina(v))}) y estacionar (${miles(auto.estacionar)})",
            turnos = turnos.map { t -> t.copy(paseo = t.paseo.copy(como = Como.AUTO, llegar = auto.llegar[t.paseo.nombre] ?: t.paseo.llegar)) })
    }

    /** Un día de paseo en auto. [km] ida y vuelta con margen; [estacionar] todo el día, estimado. */
    data class EnAuto(val km: Int, val estacionar: Int, val consejo: String, val llegar: Map<String, String>) {
        /** Con lo que hace el auto y el precio de la bencina del viaje, de a 500 para arriba. */
        fun bencina(v: Vacaciones): Int {
            val vj = v.viaje
            val litros = km / (vj?.kmPorLitro?.takeIf { it > 0 } ?: 12.0)
            return (Math.ceil(litros * (vj?.precioAfuera?.takeIf { it > 0 } ?: 1500.0) / 500 - 1e-9) * 500).toInt()
        }
    }

    /** "10:30" → minutos desde las 0. */
    fun minutos(h: String): Int = h.substringBefore(':').toInt() * 60 + h.substringAfter(':').toInt()

    /** "1-5 10:00-14:00, 7-7 11:00-23:00" → franjas. */
    internal fun franjas(t: String): List<Franja> = t.split(',').map { f ->
        val (d, h) = f.trim().split(' ')
        Franja(d.substringBefore('-').toInt()..d.substringAfter('-').toInt(), minutos(h.substringBefore('-')), minutos(h.substringAfter('-')))
    }
    private fun en(lat: Double, lon: Double, radio: Int, minutos: Int, abierto: String) = Punto(lat, lon, radio, minutos, franjas(abierto))

    fun miles(n: Int): String = "%,d".format(n).replace(',', '.')

    private val VINA = listOf(
        Paseo("🌸", "Centro de Viña", 0, "Negocios de 10 a 20, más o menos", "La Plaza Vergara, la calle Valparaíso y Arlegui, que es donde están las casas de cambio.", "Plaza José Francisco Vergara, Viña del Mar", Como.A_PIE,
            punto = en(-33.02448, -71.55205, 150, 60, "1-7 09:00-20:00")),
        Paseo("🌳", "Quinta Vergara", 0, "Todos los días de 7 a 18", "El parque grande del centro. Si hay un recital, puede cambiar el horario.", "Parque Quinta Vergara, Viña del Mar", Como.A_PIE,
            punto = en(-33.0297, -71.5528, 300, 50, "1-7 07:00-18:00")),
        Paseo("🖼️", "Museo Palacio Vergara", 0, "Martes a domingo de 10 a 17:30", "Arte, adentro de la Quinta Vergara. Lunes cerrado.", "Museo Palacio Vergara, Errázuriz 596, Viña del Mar", Como.A_PIE,
            punto = en(-33.028218, -71.553929, 60, 45, "2-7 10:00-17:30")),
        Paseo("🗿", "Museo Fonck", 4500, "Lunes de 10 a 14 y de 15 a 18; martes a sábado de 10 a 18, domingo de 10 a 14", "La Isla de Pascua y los pueblos originarios. El moái del jardín se ve desde la vereda.", "Museo Fonck, 4 Norte 784, Viña del Mar", Como.A_PIE,
            punto = en(-33.01982, -71.54987, 80, 60, "1-1 10:00-14:00, 1-1 15:00-18:00, 2-6 10:00-18:00, 7-7 10:00-14:00")),
        Paseo("🏛️", "Palacio Rioja", 0, "Martes a domingo de 10 a 17:30", "Una mansión de época con sus muebles. Lunes cerrado.", "Museo Palacio Rioja, Quillota 214, Viña del Mar", Como.A_PIE,
            punto = en(-33.020645, -71.546516, 100, 45, "2-7 10:00-17:30")),
        Paseo("🌼", "Reloj de Flores", 0, "A cualquier hora", "La foto clásica, camino a la playa.", "Reloj de Flores, Viña del Mar", Como.A_PIE,
            punto = en(-33.023288, -71.567178, 80, 15, "1-7 08:00-21:00")),
        Paseo("🏖️", "Playa Caleta Abarca", 0, "Todo el día", "Está en la lista de playas aptas para bañarse. Bandera verde, se puede; roja, no.", "Playa Caleta Abarca, Viña del Mar", Como.A_PIE,
            punto = en(-33.02313, -71.56974, 170, 120, "1-7 08:00-21:00")),
        Paseo("🏰", "Castillo Wulff", 0, "A cualquier hora", "Sobre las rocas, frente al mar: se mira gratis de afuera. No pudimos confirmar que hoy se pueda entrar.", "Castillo Wulff, Avenida Marina 37, Viña del Mar", Como.A_PIE,
            punto = en(-33.019235, -71.564862, 100, 20, "1-7 08:00-21:00")),
        Paseo("🎡", "La Gran Rueda", 7000, "Lunes de 15 a 23, martes a jueves de 12 a 23, viernes de 12 a 24, sábado de 11 a 24, domingo de 11 a 23", "Antes de las 19 sale CLP 6.000. En Avenida Perú, frente al casino. Las entradas se sacan por tur.com o en los tótems de ahí: pregunten si toman efectivo.", "Avenida Perú 100, Viña del Mar", Como.A_PIE, antesDeLas19 = 6000,
            punto = en(-33.0180, -71.5615, 200, 40, "1-1 15:00-23:00, 2-4 12:00-23:00, 5-5 12:00-24:00, 6-6 11:00-24:00, 7-7 11:00-23:00")),
        Paseo("🌊", "Muelle Vergara", 0, "Mejor antes de las 18", "Lindo de día. Quienes trabajan ahí cuentan que de noche se pone inseguro.", "Muelle Vergara, Viña del Mar", Como.A_PIE,
            punto = en(-33.011293, -71.554629, 160, 30, "1-7 08:00-18:30")),
        Paseo("🎨", "Cerros de Valparaíso", 0, "De día", "Murales y miradores en los cerros Alegre y Concepción. Subir en ascensor sale unos CLP 1.000 cada uno.", "Paseo Gervasoni, Cerro Concepción, Valparaíso", Como.TREN,
            llegar = "Tren hasta la estación Puerto y subir en el ascensor El Peral o el Concepción.",
            punto = en(-33.0418, -71.6272, 330, 75, "1-7 09:00-19:00")),
        Paseo("📖", "La Sebastiana, casa de Neruda", 11000, "Martes a domingo de 10 a 19 en enero", "Se entra por orden de llegada. Lunes cerrado.", "La Sebastiana, Ricardo de Ferrari 692, Valparaíso", Como.TREN,
            llegar = "Tren desde Miramar hasta Bellavista. De ahí es subida: conviene un colectivo (allá es un taxi compartido) o un auto de aplicación.",
            punto = en(-33.05375, -71.62276, 100, 75, "2-7 10:00-19:00")),
        Paseo("🖌️", "Museo a Cielo Abierto", 0, "De día", "Murales en las paredes del cerro Bellavista, bajando de La Sebastiana a pie.", "Museo a Cielo Abierto, Valparaíso", Como.TREN,
            llegar = "Queda bajando de La Sebastiana hacia el centro.",
            punto = en(-33.04869, -71.6207, 130, 20, "1-7 09:00-19:00")),
        Paseo("🚤", "Lancha en el Muelle Prat", 5000, "De día", "Una vuelta por la bahía de Valparaíso. El precio es aproximado. Al lado está la Plaza Sotomayor.", "Muelle Prat, Valparaíso", Como.TREN,
            llegar = "Está enfrente de la estación Puerto.",
            punto = en(-33.0380, -71.6282, 160, 50, "1-7 10:00-18:30")),
        Paseo("🦐", "Mariscos en Caleta Portales", -1, "La cocina del Restaurant Caleta Portales: lunes a viernes de 12 a 17:30, sábado y domingo hasta las 18", "La caleta de los pescadores, con lobos marinos en las rocas. El pescado sale de 11.400 a 15.700 y las guarniciones, desde 3.450 aparte. Lleven efectivo: no todos los puestos aceptan tarjeta.", "Restaurant Caleta Portales, Valparaíso", Como.TREN,
            llegar = "Tren hasta la estación Portales, entre Valparaíso y Viña. Se camina unos minutos.",
            punto = en(-33.031789, -71.591691, 230, 90, "1-5 12:00-17:30, 6-7 12:00-18:00")),
        Paseo("🐟", "Mercado El Cardonal", -1, "De mañana hasta las 17:30, más o menos", "Mercado de frutas y verduras con cocinerías en el segundo piso: pescado y mariscos más baratos. Confirmen el horario.", "Mercado El Cardonal, Uruguay 125, Valparaíso", Como.TREN,
            llegar = "Tren hasta la estación Francia o Barón y unas cuadras a pie.",
            punto = en(-33.04523, -71.60751, 110, 60, "1-7 12:00-17:00")),
        Paseo("🏜️", "Dunas de Concón", 0, "Mejor antes de las 11", "Arena alta con vista al mar. Lleven agua y gorra.", "Dunas de Concón, Concón", Como.MICRO,
            llegar = "Micro 602 o 605, para el lado de Reñaca y Concón. Pregúntenle si pasa y pídanle al chofer que los deje ahí.",
            punto = en(-32.94154, -71.54927, 420, 75, "1-7 08:00-19:30")),
        Paseo("🦀", "Playa Amarilla y mariscos en Concón", -1, "La playa, todo el día; para almorzar, desde las 12:30", "Está en la lista de playas aptas para bañarse. Cerca hay varios restaurantes de pescado y mariscos.", "Playa Amarilla, Concón", Como.MICRO,
            llegar = "Desde las dunas, la misma micro que sigue a Concón. Confirmen con el chofer que baje a la costa.",
            punto = en(-32.92330, -71.52500, 300, 120, "1-7 09:00-20:00")),
        Paseo("🌅", "Playa Reñaca", 0, "Todo el día", "Para caminar y ver el mar. No figura entre las aptas para bañarse. En auto, estacionar en la costa sale CLP 22 por minuto, de 11 a 21.", "Playa Reñaca, Viña del Mar", Como.MICRO,
            llegar = "Micro 601: va y vuelve por la costa entre Concón, Reñaca y Viña.",
            punto = en(-32.96849, -71.5463, 450, 75, "1-7 08:00-21:00")),
        Paseo("🏊", "Playa Las Salinas", 0, "Todo el día", "Está en la lista de playas aptas para bañarse.", "Playa Las Salinas, Viña del Mar", Como.MICRO,
            llegar = "La micro 601 pasa por la costa, volviendo de Reñaca a Viña.",
            punto = en(-32.99971, -71.54980, 220, 75, "1-7 08:00-21:00")),
        Paseo("🌿", "Jardín Botánico Nacional", 3500, "Todos los días de 9 a 17:30, sábado y domingo hasta las 18", "Más CLP 3.500 por el auto, en efectivo en la entrada. Dejan entrar mascotas.", "Jardín Botánico Nacional, Camino El Olivar, Viña del Mar", Como.AUTO, extra = 3500),
    )

    /** A qué hora se puede entrar al alojamiento el día que llegan. */
    const val CHECK_IN = "17:00"
    /** Para hacer tiempo si llegan antes del check-in, en orden: todo en el centro o de camino. Las casas de cambio de Arlegui cierran entre las 17 y las 18. */
    val HASTA_EL_CHECK_IN = listOf("Centro de Viña", "Playa Caleta Abarca", "Reloj de Flores")

    /** Los paseos para ese destino. Vacío = no hay lista para ese lugar. */
    fun para(destino: String): List<Paseo> {
        val d = java.text.Normalizer.normalize(destino.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return if ("vina del mar" in d.substringBefore(',')) VINA else emptyList()
    }

    /** Un itinerario para seguir o no, del día que llegan al que se van. Los paseos que no entran quedan en "si les sobra tiempo". */
    fun itinerario(destino: String, noches: Int): List<Dia> {
        val l = para(destino).associateBy { it.nombre }
        if (l.isEmpty()) return emptyList()
        fun t(n: String, hora: String, salir: String = hora) = Turno(l.getValue(n), hora, salir)
        return listOf(
            Dia(1, "Llegar y estirar las piernas", "El check-in es a las 17. Si llegan antes, dejen el auto en un estacionamiento pago, sin nada a la vista, y cambien los dólares en Arlegui, que cierra entre las 17 y las 18. Con la guía prendida, les va diciendo qué hacer hasta esa hora.", listOf(t("Reloj de Flores", "19:30"))),
            Dia(2, "El centro y la playa", "Si no los cambiaron el lunes, primero cambien los dólares en la calle Arlegui. Al mediodía almuercen por el centro y a la tarde, la playa. Todo a pie.",
                listOf(t("Centro de Viña", "10:00", "9:45"), t("Quinta Vergara", "11:15"), t("Museo Palacio Vergara", "12:10"), t("Playa Caleta Abarca", "15:30", "15:05"), t("Castillo Wulff", "18:00", "17:50"))),
            /* tren: 3 viajes por persona a precio de hora pico (6 × 610) + una tarjeta cada uno (3.000 con 500 cargados) = unos 8.700; ascensor: 1.000 cada uno;
               para subir a La Sebastiana no hay precio confirmado: se avisa en el consejo */
            Dia(3, "Valparaíso y mariscos, en tren", "Se arranca por arriba y se va bajando. Después de las 9:30 el tren sale menos. Cuiden el celular en la zona del puerto y vuelvan antes de que oscurezca. Subir hasta La Sebastiana en colectivo o auto se paga aparte.",
                listOf(t("La Sebastiana, casa de Neruda", "10:15", "9:30"), t("Museo a Cielo Abierto", "11:35"), t("Cerros de Valparaíso", "12:10"), t("Lancha en el Muelle Prat", "13:30"), t("Mariscos en Caleta Portales", "14:45", "14:25")),
                10_700, "tren con tarjeta (8.700) y ascensor (2.000)"),
            /* en auto: unos 35 km ida y vuelta por la costa (Reñaca a Concón son 7), 40 con margen. Estacionar sale CLP 22 por minuto entre el Muelle Vergara y
               Cochoa (temporada 2026-2027): 1.700 en Reñaca y 1.700 en Las Salinas. En Concón no hay precio confirmado: 3 horas a lo mismo, 4.000. Total 7.400, para arriba 8.000
               micro: hasta 4 viajes por persona a la tarifa más cara de las líneas 601 a 611 (610 desde el 28/2/2026) = 4.880 */
            Dia(4, "Playas de Concón y Reñaca", "Las dunas temprano, antes del calor. Después se almuerza en Concón y se vuelve por la costa. La micro se paga en efectivo al chofer: lleven monedas y billetes chicos.",
                listOf(t("Dunas de Concón", "10:00", "9:15"), t("Playa Amarilla y mariscos en Concón", "12:00", "11:20"), t("Playa Reñaca", "15:15", "14:40"), t("Playa Las Salinas", "17:00", "16:40")), 5000, "unos 4 viajes en micro cada uno",
                EnAuto(40, 8000, "Las dunas temprano, antes del calor. Después se almuerza en Concón y se vuelve por la costa. Lleven monedas para estacionar y no dejen nada a la vista en el auto. El que maneja, sin alcohol.", mapOf(
                    "Dunas de Concón" to "En auto por la costa. Dejen el auto en una calle con movimiento, no arriba de la arena.",
                    "Playa Amarilla y mariscos en Concón" to "Siguiendo la costa, unos minutos más. Pregunten el precio antes de estacionar.",
                    "Playa Reñaca" to "Volviendo por la costa. Estacionar sale CLP 22 por minuto, de 11 a 21.",
                    "Playa Las Salinas" to "Volviendo por la costa, antes de llegar a Viña. Estacionar sale CLP 22 por minuto."))),
            Dia(5, "Museos, muelle y la rueda", "Los dos museos quedan cerca uno del otro. La rueda es más barata antes de las 19.",
                listOf(t("Palacio Rioja", "10:30", "10:05"), t("Museo Fonck", "11:30", "11:20"), t("Muelle Vergara", "16:00", "15:35"), t("La Gran Rueda", "17:30", "17:10"))),
            Dia(6, "La vuelta", "Solo si salen con tiempo. Está a unos 8 km del centro: en auto, de camino.", listOf(t("Jardín Botánico Nacional", "9:30"))),
        ).filter { it.dia <= noches + 1 }
    }

    /** 🚗 La marca de "ese día vamos en auto" (va junto con lo que sacaron con la ✕, y se comparte igual). */
    fun enAuto(fecha: String) = "auto|$fecha"

    /** El itinerario de este viaje, con los días que eligieron hacer en auto. */
    fun itinerario(v: Vacaciones, marcas: Set<String>): List<Dia> = itinerario(v.destino, v.dias).map { d ->
        if (d.auto != null && v.enAuto && v.fechaIda.isNotEmpty() && enAuto(Fechas.iso(Fechas.dia(v.fechaIda) + d.dia - 1)) in marcas) d.enAuto(v) else d }

    /** Los que no están en el itinerario. */
    fun siSobraTiempo(destino: String, noches: Int): List<Paseo> {
        val usados = itinerario(destino, noches).flatMap { it.paseos }.toSet()
        return para(destino).filter { it !in usados }
    }

    /** El camino en Google Maps: desde el alojamiento si está la dirección; si no, desde donde estén. */
    fun camino(p: Paseo, alojDir: String, destino: String): String {
        fun q(t: String) = java.net.URLEncoder.encode(t, "UTF-8")
        val ciudad = destino.substringBefore(',').trim()
        val desde = alojDir.trim().let { if (it.isEmpty() || it.contains(ciudad, true)) it else "$it, $ciudad" }
        return "https://www.google.com/maps/dir/?api=1&destination=" + q(p.busqueda) + (if (desde.isEmpty()) "" else "&origin=" + q(desde)) + "&travelmode=" + p.como.maps
    }
}
