package com.miplata.kotlin.nucleo

/* 🎡 Qué visitar en Viña del Mar y Valparaíso. Precios en pesos chilenos y horarios publicados, averiguados el [FECHA].
   Va guardado en la app: se ve sin internet. El camino desde el alojamiento lo calcula Google Maps. */
object Paseos {
    const val FECHA = "2026-12-23"

    /** Cómo conviene ir (el modo del camino en Google Maps). */
    enum class Como(val maps: String) { A_PIE("walking"), TREN("transit"), AUTO("driving") }

    /** @param clp lo que sale por persona, en pesos chilenos (0 = gratis). @param extra lo que se paga una sola vez (el auto). @param busqueda lo que se le pide a Google Maps. */
    data class Paseo(val icono: String, val nombre: String, val clp: Int, val horario: String, val detalle: String,
                     val busqueda: String, val como: Como, val extra: Int = 0) {
        val gratis: Boolean get() = clp == 0 && extra == 0
        val precio: String get() = if (gratis) "Gratis" else "CLP " + miles(clp)
        val paraDos: Int get() = clp * 2 + extra
    }

    /** Un día sugerido. [dia] 1 = el que llegan. [aparte] = lo que se paga además de las entradas, para los dos, y [aparteDe] dice qué es. */
    data class Dia(val dia: Int, val titulo: String, val consejo: String, val paseos: List<Paseo>, val aparte: Int = 0, val aparteDe: String = "") {
        val paraDos: Int get() = paseos.sumOf { it.paraDos } + aparte
    }
    fun miles(n: Int): String = "%,d".format(n).replace(',', '.')

    private val VINA = listOf(
        Paseo("🌳", "Quinta Vergara", 0, "Todos los días de 7 a 18", "El parque grande del centro. Si hay un recital, puede cambiar el horario.", "Parque Quinta Vergara, Viña del Mar", Como.A_PIE),
        Paseo("🖼️", "Museo Palacio Vergara", 0, "Martes a domingo de 10 a 17:30", "Arte, adentro de la Quinta Vergara. Lunes cerrado.", "Museo Palacio Vergara, Errázuriz 596, Viña del Mar", Como.A_PIE),
        Paseo("🗿", "Museo Fonck", 4500, "Lunes de 10 a 14 y de 15 a 18; martes a sábado de 10 a 18, domingo de 10 a 14", "La Isla de Pascua y los pueblos originarios. El moái del jardín se ve desde la vereda.", "Museo Fonck, 4 Norte 784, Viña del Mar", Como.A_PIE),
        Paseo("🏛️", "Palacio Rioja", 0, "Martes a domingo de 10 a 17:30", "Una mansión de época con sus muebles. Lunes cerrado.", "Museo Palacio Rioja, Quillota 214, Viña del Mar", Como.A_PIE),
        Paseo("🌼", "Reloj de Flores", 0, "A cualquier hora", "La foto clásica, camino a la playa.", "Reloj de Flores, Viña del Mar", Como.A_PIE),
        Paseo("🏖️", "Playa Caleta Abarca", 0, "Todo el día", "Está en la lista de playas aptas para bañarse. Bandera verde, se puede; roja, no.", "Playa Caleta Abarca, Viña del Mar", Como.A_PIE),
        Paseo("🏰", "Castillo Wulff", 0, "A cualquier hora", "Sobre las rocas, frente al mar: se mira gratis de afuera. No pudimos confirmar que hoy se pueda entrar.", "Castillo Wulff, Avenida Marina 37, Viña del Mar", Como.A_PIE),
        Paseo("🎡", "La Gran Rueda", 7000, "Lunes de 15 a 23, martes a jueves de 12 a 23, viernes de 12 a 24, sábado de 11 a 24, domingo de 11 a 23", "Antes de las 19 sale CLP 6.000. En Avenida Perú, frente al casino. Pregunten si toman efectivo.", "Avenida Perú 100, Viña del Mar", Como.A_PIE),
        Paseo("🌊", "Muelle Vergara", 0, "Mejor antes de las 18", "Lindo de día. Quienes trabajan ahí cuentan que de noche se pone inseguro.", "Muelle Vergara, Viña del Mar", Como.A_PIE),
        Paseo("🎨", "Cerros de Valparaíso", 0, "De día", "Murales y miradores en los cerros Alegre y Concepción. Subir en ascensor sale unos CLP 1.000 cada uno.", "Cerro Concepción, Valparaíso", Como.TREN),
        Paseo("📖", "La Sebastiana, casa de Neruda", 11000, "Martes a domingo de 10 a 19 en enero", "Se entra por orden de llegada. Lunes cerrado.", "La Sebastiana, Ricardo de Ferrari 692, Valparaíso", Como.TREN),
        Paseo("🚤", "Lancha en el Muelle Prat", 5000, "De día", "Una vuelta por la bahía de Valparaíso. El precio es aproximado.", "Muelle Prat, Valparaíso", Como.TREN),
        Paseo("🏜️", "Dunas de Concón", 0, "Mejor antes de las 11", "Arena alta con vista al mar. Lleven agua y gorra.", "Dunas de Concón, Concón", Como.AUTO),
        Paseo("🌅", "Playa Reñaca", 0, "Todo el día", "Para caminar y ver el mar. No figura entre las aptas para bañarse. Estacionar en la costa sale CLP 22 por minuto, de 11 a 21.", "Playa Reñaca, Viña del Mar", Como.AUTO),
        Paseo("🏊", "Playa Las Salinas", 0, "Todo el día", "Está en la lista de playas aptas para bañarse.", "Playa Las Salinas, Viña del Mar", Como.AUTO),
        Paseo("🌿", "Jardín Botánico Nacional", 3500, "Todos los días de 9 a 17:30, sábado y domingo hasta las 18", "Más CLP 3.500 por el auto, en efectivo en la entrada. Dejan entrar mascotas.", "Jardín Botánico Nacional, Camino El Olivar, Viña del Mar", Como.AUTO, extra = 3500),
    )

    /** Los paseos para ese destino. Vacío = no hay lista para ese lugar. */
    fun para(destino: String): List<Paseo> {
        val d = java.text.Normalizer.normalize(destino.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return if ("vina del mar" in d.substringBefore(',')) VINA else emptyList()
    }

    /** Un itinerario para seguir o no, del día que llegan al que se van. Los paseos que no entran quedan en "si les sobra tiempo". */
    fun itinerario(destino: String, noches: Int): List<Dia> {
        val l = para(destino).associateBy { it.nombre }
        if (l.isEmpty()) return emptyList()
        fun p(vararg n: String) = n.map { l.getValue(it) }
        return listOf(
            Dia(1, "Llegar y estirar las piernas", "Solo si llegan con luz y ganas.", p("Reloj de Flores")),
            Dia(2, "El centro y la playa", "Primero cambien los dólares en la calle Arlegui. Después el parque, y a la tarde la playa.", p("Quinta Vergara", "Museo Palacio Vergara", "Playa Caleta Abarca")),
            /* tren: 4 viajes en hora pico (4 × 610) + una tarjeta cada uno (3.000 con 500 cargados) = unos 7.500; ascensor: 1.000 cada uno */
            Dia(3, "Valparaíso en tren", "Desde la estación Miramar hasta Puerto. Cuiden el celular en la zona del puerto. Vayan de día y vuelvan antes de que oscurezca.", p("Cerros de Valparaíso", "La Sebastiana, casa de Neruda", "Lancha en el Muelle Prat"), 9500, "tren con tarjeta (7.500) y ascensor (2.000)"),
            Dia(4, "Las playas del norte, en auto", "Las dunas temprano, antes del calor, y después las playas de vuelta.", p("Dunas de Concón", "Playa Reñaca", "Playa Las Salinas"), 4000, "unas 3 horas de estacionamiento"),
            Dia(5, "Museos y la rueda", "Los dos museos quedan cerca uno del otro. La rueda es más barata antes de las 19.", p("Palacio Rioja", "Museo Fonck", "La Gran Rueda")),
            Dia(6, "La vuelta", "Solo si salen con tiempo.", p("Jardín Botánico Nacional")),
        ).filter { it.dia <= noches + 1 }
    }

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
