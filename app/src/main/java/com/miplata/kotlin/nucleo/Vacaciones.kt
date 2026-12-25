package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* "Vacaciones": un simulador de gastos que vive dentro de Mi plata.
   Se arma con calma (días, viaje, alojamiento, comida...) y no toca tus números
   hasta que tocás "Cargar". Ahí entra como UN solo gasto importante del período.
   Si lo pagás con plata aparte (aguinaldo, ahorro), entra también esa plata y tu día no cambia. */

/** Un rubro de las vacaciones. porDia = el monto se multiplica por la cantidad de días.
    viaje = este rubro es el viaje (auto o avión); si es en auto, el monto sale de la calculadora de nafta. */
data class Rubro(val n: String, val monto: Double, val porDia: Boolean, val viaje: Viaje? = null,
    /** true = el monto está en la moneda de allá (ej. pesos chilenos) y se pasa a pesos con el cambio guardado. */
    val extranjera: Boolean = false,
    /** La moneda propia de este rubro ("ARS", "USD", "CLP"...). "" = la de siempre (pesos, o la de allá si es [extranjera]). */
    val moneda: String = "")

/** Cómo viajás. Avión: ponés el monto de los pasajes. Auto: km, cuánto rinde y el precio del litro. */
data class Viaje(
    val medio: String = AUTO,
    val kmIda: Double = 0.0,
    val kmPorLitro: Double = 0.0,
    val precioLitro: Double = 0.0,
    val idaYVuelta: Boolean = true,
    /** Peajes cargados a mano (en pesos). Si la app tiene la lista de peajes del camino y [peajesAuto], se usa la lista. */
    val peajes: Double = 0.0,
    /** Km de ida dentro de Argentina, hasta el paso de frontera (0 = no cruza o no se midió). */
    val kmAr: Double = 0.0,
    /** Por dónde cruza ("Cristo Redentor"…). "" = no cruza o no se midió. */
    val frontera: String = "",
    /** El litro allá (bencina en Chile), en la moneda de allá. 0 = se usa el precio de acá para todo el viaje. */
    val precioAfuera: Double = 0.0,
    /** true = los peajes salen de la lista de la app (si la hay para este camino). false = los cargás vos. */
    val peajesAuto: Boolean = true,
    /** Las plazas de peaje de Chile que cruza la ruta calculada (nombres de PeajesChile). Vacío = no se calculó o no cruza ninguna. */
    val peajesRuta: List<String> = emptyList(),
    /** Litros del tanque (0 = no se cargó: no se arma el plan de carga). */
    val tanque: Double = 0.0,
) {
    val km: Double get() = kmIda * if (idaYVuelta) 2 else 1
    val litros: Double get() = if (kmPorLitro > 0) km / kmPorLitro else 0.0
    /** Lo que sale el viaje en auto: nafta + peajes, redondeado al peso. */
    val costoAuto: Double get() = Math.round(litros * precioLitro + peajes).toDouble()
    val listoAuto: Boolean get() = kmIda > 0 && kmPorLitro > 0 && precioLitro > 0

    fun aJson(): JsonObject = JsonObject(mapOf("medio" to JsonPrimitive(medio), "km" to num(kmIda), "kml" to num(kmPorLitro),
        "pl" to num(precioLitro), "iv" to JsonPrimitive(idaYVuelta), "peajes" to num(peajes),
        "kmAr" to num(kmAr), "fr" to JsonPrimitive(frontera), "pa" to num(precioAfuera), "pAuto" to JsonPrimitive(peajesAuto),
        "pr" to JsonArray(peajesRuta.map { JsonPrimitive(it) }), "tq" to num(tanque)))

    companion object {
        const val AUTO = "auto"; const val AVION = "avion"
        /** El Fiat Duna de Martín: 18,1 km por litro (≈ 5,5 litros cada 100 km). Se puede cambiar en la calculadora. */
        const val KML_DUNA = 18.1
        /** Si no se encuentra el precio oficial de la súper en el camino: súper YPF en Mendoza ($ 2.125 el 28/9/2026,
            Diario Mendoza) redondeado para arriba. Es estimado: se avisa y se puede cambiar. */
        const val SUPER_ESTIMADA = 2_176.0   // YPF Mendoza, dic 2026 (Gemini)
        const val FUENTE_SUPER = "Puse \$ 2.150 el litro de súper: es lo que costaba la YPF en Mendoza a fines de septiembre 2026 (\$ 2.125), un poco redondeado. Es estimado: cambialo si ves otro precio."

        fun desde(o: JsonObject) = Viaje(if (o["medio"].texto() == AVION) AVION else AUTO, o["km"].num(), o["kml"].num(), o["pl"].num(),
            (o["iv"] as? JsonPrimitive)?.booleanOrNull != false, o["peajes"].num(), o["kmAr"].num(), o["fr"].texto() ?: "", o["pa"].num(),
            (o["pAuto"] as? JsonPrimitive)?.booleanOrNull != false,
            (o["pr"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }, o["tq"].num())
    }
}

data class Vacaciones(
    val dias: Int = 7,
    val rubros: List<Rubro> = DE_FABRICA,
    val imprevistos: Int = 10,         // % que se suma por las dudas
    val aparte: Boolean = true,        // true = se paga con plata aparte (aguinaldo/ahorro); false = sale del sueldo del mes
    val destino: String = "",          // a dónde vas (para calcular los km y buscar alojamiento)
    val desde: String = DESDE_FABRICA, // de dónde salís
    val presupuesto: Double = 0.0,     // cuánto querés gastar en total (0 = sin presupuesto)
    val destLat: Double = 0.0, val destLon: Double = 0.0,     // el destino elegido de la lista (0 = escrito a mano)
    val desdeLat: Double = 0.0, val desdeLon: Double = 0.0,   // de dónde salís, por la ubicación del teléfono o la lista
    val fechaIda: String = "",         // "2027-01-10" (vacío = sin fecha): para que los sitios muestren precios
    val conMascota: Boolean = true,    // buscar alojamiento que acepte mascotas
    /* 🗺️ La ruta en auto (pantalla "La ruta") */
    val horasMax: Int = 8,             // máximo de horas al volante por día
    val horasIda: Double = 0.0,        // horas de manejo de ida según el mapa (sin paradas)
    val etapas: List<String> = emptyList(),            // dónde dormís al terminar cada día de manejo (ida)
    val huecos: List<ViajeRuta.Hueco> = emptyList(),   // tramos largos sin estaciones de servicio (ida)
    val nochePaso: Double = 0.0,       // cuánto sale una noche de paso en el camino
    val fuera: Boolean = false,        // el destino queda fuera de Argentina (frontera, otra moneda)
    val cadaHoras: Double = ViajeRuta.DESCANSO_HORAS,       // cada cuántas horas parar a descansar
    val paradas: List<ViajeRuta.Parada> = emptyList(),      // dónde parar a descansar (ida)
    /* 💱 La plata de allá */
    val moneda: String = "ARS",        // la moneda del destino ("CLP", "BRL"...). ARS = viaje por Argentina
    val cambio: Double = 0.0,          // cuántos pesos argentinos (oficial, sin impuestos) vale 1 unidad de esa moneda
    val dolar: Double = 0.0,           // el dólar oficial del día en que se guardó el cambio
    val conTarjeta: Boolean = true,    // true = lo de allá se paga con tarjeta en pesos (suma el 30%); false = con dólares propios
    /* 🏡 El alojamiento elegido: su link (Airbnb, Booking…) y dónde queda, si la página lo dice */
    val linkAloj: String = "",
    val nombreAloj: String = "",
    val alojLat: Double = 0.0, val alojLon: Double = 0.0,
    val alojBuscado: Boolean = false,  // ya se buscó dónde queda (para no abrir la página cada vez)
    /** Tarifas de peajes corregidas a mano o por Gemini (nombre de la plaza → monto en su moneda). Pisan las de la lista. */
    val tarifas: Map<String, Double> = emptyMap(),
    /** La guía Cuidando / Normal / Dándose gustos corregida para este viaje (en [guiaMoneda]). Vacía = la de la app. */
    val guia: List<GuiaGastos.Nivel> = emptyList(), val guiaMoneda: String = "",
    /** true = el primer tanque (cerca de casa) lo paga Mariela con su tarjeta: no sale de la plata del viaje. */
    val tanqueMariela: Boolean = false,
    /** El % de imprevistos que se sacó con la ✕ (para poder volver a ponerlo). Solo cuenta con [imprevistos] en 0. */
    val impQuitados: Int = 0,
    /** ✅ El alojamiento ya se pagó, con plata del viaje: sigue contando en lo que sale todo, pero no hay que llevarlo. */
    val alojPagado: Boolean = false,
    /** La dirección del alojamiento, escrita a mano ("" = no se cargó). */
    val alojDir: String = "",
    /** 🌎 Los países por los que pasa la ruta, en orden y con los km de cada uno (ida). Vacío = no se midió con esta versión. */
    val paises: List<PaisesRuta.Tramo> = emptyList(),
    /** Los pasos de frontera que cruza, en orden (ida). */
    val pasos: List<String> = emptyList(),
    /** ⛴️ Las balsas del camino (ida). */
    val balsas: List<Balsas.Balsa> = emptyList(),
    /** 👫 El código con el que se comparte ESTE viaje ("" = es solo de este teléfono). Los demás viajes no tocan al compartido. */
    val compartido: String = "",
) {
    /** La guía de gastos de este viaje: la corregida, o la de la app para esa moneda. */
    val guiaGastos: List<GuiaGastos.Nivel> get() = guia.takeIf { it.isNotEmpty() && guiaMoneda == moneda } ?: guiaDeFabrica
    /** La guía de la app para esa moneda (en la Patagonia, con la comida más cara). */
    val guiaDeFabrica: List<GuiaGastos.Nivel> get() = GuiaGastos.para(moneda, destLat, destLon)

    /** ¿Hay gastos en otra moneda y un cambio para pasarlos a pesos? */
    val usaOtraMoneda: Boolean get() = moneda != "ARS"
    /** Por cuánto se multiplica 1 unidad de la moneda de allá para tenerla en pesos, con impuestos si va con tarjeta. */
    val factorMoneda: Double get() = if (!usaOtraMoneda || cambio <= 0) 1.0 else cambio * (if (conTarjeta) 1 + Divisas.PERCEPCION else 1.0)
    /** Por cuánto se multiplica 1 unidad de [codigo] para tenerla en pesos (con el 30% si va con tarjeta). 0 = falta la cotización. */
    fun factorDe(codigo: String): Double = when {
        codigo == "ARS" -> 1.0
        codigo == "USD" && dolar > 0 -> dolar * (if (conTarjeta) 1 + Divisas.PERCEPCION else 1.0)
        codigo == moneda && cambio > 0 -> factorMoneda
        else -> 0.0
    }
    private fun factor(r: Rubro): Double = when {
        r.viaje != null -> 1.0
        /* lo que ya se pagó con plata del viaje no lleva el 30% de la tarjeta */
        alojPagado && conTarjeta && r.n.trim().startsWith("Alojamiento", true) -> copy(conTarjeta = false).factor(r)
        r.moneda.isNotEmpty() -> factorDe(r.moneda)
        r.extranjera -> factorMoneda
        else -> 1.0
    }
    /** El viaje (auto o avión), si está cargado. */
    val viaje: Viaje? get() = rubros.firstOrNull { it.viaje != null }?.viaje
    val enAuto: Boolean get() = viaje?.medio != Viaje.AVION
    /** Días de manejo para llegar (0 = todavía no se calculó la ruta, o vas en avión). */
    val diasManejoIda: Int get() = if (enAuto) ViajeRuta.diasManejo(horasIda, horasMax) else 0
    /** Noches que dormís en el camino (ida, y vuelta si contás ida y vuelta). */
    val nochesPaso: Int get() = (diasManejoIda - 1).coerceAtLeast(0) * (if (viaje?.idaYVuelta != false) 2 else 1)
    /** Todos los días del viaje: los que estás allá más las noches en el camino. */
    val diasViaje: Int get() = dias.coerceAtLeast(1) + nochesPaso
    val totalNochesPaso: Double get() = nochePaso * nochesPaso

    /** Meses que faltan para salir (al menos 1). null = sin fecha o ya pasó. */
    fun mesesHasta(hoy: String): Int? = runCatching {
        val h = java.time.LocalDate.parse(hoy); val ida = java.time.LocalDate.parse(fechaIda)
        if (!ida.isAfter(h)) null else java.time.temporal.ChronoUnit.MONTHS.between(h.withDayOfMonth(1), ida.withDayOfMonth(1)).toInt().coerceAtLeast(1)
    }.getOrNull()

    /** Cuánto juntar para llegar a [falta]: por mes si faltan 2 meses o más; si no, por semana. ("por semana", 3, 365.000). null = sin fecha. */
    fun cuantoJuntar(hoy: String, falta: Double): Triple<String, Int, Double>? {
        val d = diasHasta(hoy) ?: return null
        if (falta <= 0) return null
        val meses = mesesHasta(hoy)
        return if (d >= 60 && meses != null && meses >= 2) Triple("por mes", meses, Math.ceil(falta / meses))
        else { val sem = Math.ceil(d.coerceAtLeast(1) / 7.0).toInt().coerceAtLeast(1); Triple("por semana", sem, Math.ceil(falta / sem)) }
    }

    /** Días que faltan para salir (0 = hoy). null = sin fecha o ya salieron. */
    fun diasHasta(hoy: String): Int? = runCatching {
        val d = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(hoy), java.time.LocalDate.parse(fechaIda)).toInt()
        d.takeIf { it >= 0 }
    }.getOrNull()

    /** El día que volvés (la noche de la última noche + 1): ida + días. "" si no hay fecha. */
    val fechaVuelta: String get() = sumarDias(dias + nochesDeIda)
    /** El día que llegan (si la ida lleva más de un día de manejo, no es el mismo que salen). */
    val fechaLlegada: String get() = sumarDias(nochesDeIda)
    /* con una reserva hecha, la fecha cargada es la de entrada al alojamiento: no se corre */
    val conReserva: Boolean get() = alojPagado || linkAloj.isNotBlank()
    private val nochesDeIda: Int get() = if (conReserva) 0 else (diasManejoIda - 1).coerceAtLeast(0)
    private fun sumarDias(n: Int) = runCatching { java.time.LocalDate.parse(fechaIda).plusDays(n.toLong()).toString() }.getOrDefault("")

    val lugarDestino: Ruta.Lugar? get() = if (destLat != 0.0 || destLon != 0.0) Ruta.Lugar(destLat, destLon, destino) else null
    val lugarDesde: Ruta.Lugar? get() = if (desdeLat != 0.0 || desdeLon != 0.0) Ruta.Lugar(desdeLat, desdeLon, desde) else null

    /* ---------- ⛽🛣️ El viaje en auto: nafta de acá, bencina de allá y peajes ---------- */
    private val ida: Double get() = if (viaje?.idaYVuelta != false) 2.0 else 1.0
    /** ¿Se separa la nafta: la de acá hasta la frontera y la de allá el resto? */
    val naftaPartida: Boolean get() = viaje?.let { fuera && it.kmAr > 0 && it.kmAr < it.kmIda } == true
    /** Km (ida, o ida y vuelta) de cada lado. */
    val kmAca: Double get() = viaje?.let { if (naftaPartida) it.kmAr * ida else it.km } ?: 0.0
    val kmAfuera: Double get() = viaje?.let { if (naftaPartida) (it.kmIda - it.kmAr) * ida else 0.0 } ?: 0.0
    /** El plan de carga (llenar en Uspallata y cuánto cargar allá), si se cargó el tanque y el viaje cruza la frontera. */
    val planCarga: PlanCarga.Plan? get() = viaje?.takeIf { naftaPartida && it.tanque > 0 && (it.frontera.isEmpty() || it.frontera == PeajesRuta.CRISTO_REDENTOR.nombre) }?.let {
        PlanCarga.calcular(it.kmIda, it.kmAr, it.kmPorLitro, it.tanque, it.idaYVuelta) }
    val litrosAca: Double get() = planCarga?.litrosAca ?: viaje?.kmPorLitro?.takeIf { it > 0 }?.let { kmAca / it } ?: 0.0
    val litrosAfuera: Double get() = planCarga?.litrosAlla ?: viaje?.kmPorLitro?.takeIf { it > 0 }?.let { kmAfuera / it } ?: 0.0
    /** El litro de allá en pesos (con el 30% si va con tarjeta). 0 = falta el precio o el cambio.
        Con plan de carga se paga con la moneda de allá comprada en efectivo: sin el 30%. */
    val litroAfueraEnPesos: Double get() = (viaje?.precioAfuera ?: 0.0) * (if (planCarga != null) cambio else factorDe(moneda))
    /** Lo que sale el primer tanque, cerca de casa (0 = no se sabe: hace falta el plan de carga). */
    val primerTanque: Double get() = if (planCarga == null) 0.0 else EnElCamino.paradas(this).firstOrNull { it.id == EnElCamino.SALIDA }?.monto ?: 0.0
    val pagaMariela: Boolean get() = tanqueMariela && primerTanque > 0
    /** La nafta de acá que sale de la plata del viaje (sin el primer tanque, si va con la tarjeta de Mariela). */
    val naftaAca: Double get() = (Math.round(litrosAca * (viaje?.precioLitro ?: 0.0)).toDouble() - (if (pagaMariela) primerTanque else 0.0)).coerceAtLeast(0.0)
    /** La bencina de allá en pesos. Si falta su precio o el cambio, se calcula con el litro de acá (para no dejarla en cero). */
    val naftaAfuera: Double get() = Math.round(litrosAfuera * (litroAfueraEnPesos.takeIf { it > 0 } ?: viaje?.precioLitro ?: 0.0)).toDouble()
    /** La lista de peajes del camino, si la app la tiene (si no, null y se usan los cargados a mano). */
    val peajesDelCamino: List<PeajesRuta.Peaje>? get() = peajesDeFabrica?.map { p ->
        tarifas[p.nombre]?.takeIf { it >= 0 }?.let { p.copy(monto = it, sinPrecio = false) } ?: p }
    /** Los peajes del camino con las tarifas de la app (sin las corregidas). */
    val peajesDeFabrica: List<PeajesRuta.Peaje>? get() = viaje?.takeIf { it.medio == Viaje.AUTO }?.let {
        if (fuera) PeajesRuta.para(it.frontera, destLat, destLon, it.peajesRuta)
        else PeajesRuta.deRuta(it.peajesRuta.filter { n -> PeajesArgentina.buscar(n) != null }).ifEmpty { null } }
    /** ¿Los peajes salen de la lista? */
    val peajesDeLista: Boolean get() = viaje?.peajesAuto != false && peajesDelCamino?.let { l -> cambio > 0 || l.all { it.moneda == "ARS" } } == true
    /** Los peajes en pesos: los de la lista (pesos chilenos en efectivo, al oficial) o los cargados a mano. */
    val costoPeajes: Double get() = if (peajesDeLista) PeajesRuta.totalPesos(peajesDelCamino!!, viaje?.idaYVuelta != false, cambio) ?: 0.0 else viaje?.peajes ?: 0.0
    /** ⛴️ Las balsas en pesos: ida, o ida y vuelta (las que no tienen precio no suman). */
    val costoBalsas: Double get() = if (enAuto) balsas.sumOf { it.pesos } * ida else 0.0
    /** 🌎 Los países que solo se atraviesan para llegar (para Tierra del Fuego: Chile). */
    val paisesDePaso: List<String> get() = if (enAuto) PaisesRuta.dePaso(paises) else emptyList()
    /** Todo el viaje en auto: nafta + bencina + peajes + balsas. */
    val costoAuto: Double get() = naftaAca + naftaAfuera + Math.round(costoPeajes) + costoBalsas

    fun totalRubro(r: Rubro): Double {
        val enAuto = r.viaje?.takeIf { it.medio == Viaje.AUTO && it.listoAuto }
        val f = factor(r)
        return f * when {
        enAuto != null -> costoAuto
        /* la comida también cuenta los días en la ruta */
        r.porDia && r.n.trim().startsWith("Comida", ignoreCase = true) -> r.monto * diasViaje
        r.porDia -> r.monto * dias.coerceAtLeast(1)
        else -> r.monto
        }
    }
    val subtotal: Double get() = rubros.sumOf { totalRubro(it) } + totalNochesPaso
    val montoImprevistos: Double get() = Math.round(subtotal * imprevistos.coerceIn(0, 100) / 100.0).toDouble()
    val total: Double get() = Math.round(subtotal).toDouble() + montoImprevistos

    /** Un renglón del resumen: cuánto sale en pesos (como lo van a pagar) y [sinTarjeta] = lo mismo sin el 30% de la tarjeta
        (lo que sale si compran dólares en el banco y pagan con ellos). */
    data class Parte(val icono: String, val nombre: String, val pesos: Double, val sinTarjeta: Double, val detalle: String = "")

    /** Lo que se necesita en dólares para [pesosSinTarjeta], al oficial del banco. null = falta el dólar. */
    fun dolares(pesosSinTarjeta: Double): Double? = if (dolar > 0) pesosSinTarjeta / dolar else null

    /** El resumen del viaje por rubro, como en Mi sueldo: alojamiento, nafta, peajes, comida… e imprevistos. Sin los vacíos. */
    fun desglose(): List<Parte> {
        val sin = copy(conTarjeta = false)
        fun de(r: Rubro) = totalRubro(r) to sin.totalRubro(r)
        val partes = mutableListOf<Parte>()
        fun sumar(icono: String, nombre: String, par: Pair<Double, Double>, detalle: String = "") {
            if (par.first > 0.5 || par.second > 0.5) partes += Parte(icono, nombre, Math.round(par.first).toDouble(), Math.round(par.second).toDouble(), detalle)
        }
        fun miles(n: Double) = "%,d".format(Math.round(n)).replace(',', '.')
        fun plata(n: Double, c: String) = if (c == "ARS") "$ " + miles(n) else Divisas.moneda(c).simbolo + " " +
            (if (c == "CLP" || Math.abs(n) >= 1000 || n % 1.0 == 0.0) miles(n) else "%.2f".format(n).replace('.', ','))
        fun monedaDe(r: Rubro) = r.moneda.ifEmpty { if (r.extranjera) moneda else "ARS" }
        val kml = "%.1f".format(viaje?.kmPorLitro ?: 0.0).replace('.', ',')
        val tarj = if (conTarjeta) " + 30% tarjeta" else ""
        rubros.forEach { r ->
            val vj = r.viaje
            when {
                vj != null && vj.medio == Viaje.AUTO -> if (vj.listoAuto) {
                    val plan = planCarga
                    if (plan != null) {
                        sumar("⛽", "Nafta en Argentina", naftaAca to naftaAca,
                            "${miles(litrosAca)} L × ${plata(vj.precioLitro, "ARS")}: salís lleno, llenás en ${plan.ultimaEstacion} a la ida y a la vuelta" +
                                (if (pagaMariela) ". Menos ${plata(primerTanque, "ARS")} del primer tanque: tarjeta de Mariela" else ""))
                        if (plan.litrosAlla > 0) sumar("⛽", "Bencina allá", naftaAfuera to sin.naftaAfuera,
                            "${miles(litrosAfuera)} L que cargás allá × ${plata(vj.precioAfuera, moneda)}, en efectivo")
                    } else {
                        sumar("⛽", if (naftaPartida) "Nafta en Argentina" else "Nafta", naftaAca to naftaAca,
                            "${miles(kmAca)} km ÷ $kml km/l = ${miles(litrosAca)} L × ${plata(vj.precioLitro, "ARS")}")
                        if (naftaPartida) sumar("⛽", "Bencina allá", naftaAfuera to sin.naftaAfuera,
                            "${miles(kmAfuera)} km ÷ $kml km/l = ${miles(litrosAfuera)} L × ${plata(vj.precioAfuera, moneda)}$tarj")
                    }
                    val lista = peajesDelCamino
                    sumar("🛣️", "Peajes", costoPeajes to costoPeajes, if (peajesDeLista && lista != null) PeajesRuta.cantidad(lista).let { (i, vu) ->
                        "$i de ida" + (if (vj.idaYVuelta) " y $vu de vuelta" else "") + ", tarifas de ${PeajesRuta.FECHA_PRECIOS}, en efectivo" } else "cargados a mano")
                    sumar("⛴️", if (balsas.size > 1) "Balsas" else "Balsa", costoBalsas to costoBalsas,
                        balsas.filter { !it.sinPrecio }.joinToString(" · ") { "${it.nombre}: ${plata(it.monto, it.moneda)}" } + (if (vj.idaYVuelta) " cada cruce, ida y vuelta" else ""))
                }
                vj != null -> sumar("✈️", "Pasajes", de(r), "cargados a mano")
                r.n.trim().startsWith("Alojamiento", true) -> sumar("🏡", "Alojamiento", de(r),
                    "${plata(r.monto, monedaDe(r))} la noche × ${dias.coerceAtLeast(1)} noches" + (when {
                        alojPagado -> " · ✓ ya pagado"
                        monedaDe(r) != "ARS" -> tarj
                        else -> " (en pesos, sin impuestos agregados)" }))
                r.n.trim().startsWith("Comida", true) -> sumar("🍽️", "Comida", de(r),
                    "${plata(r.monto, monedaDe(r))} por día para 2 × $diasViaje días" + (if (nochesPaso > 0) " (con los de ruta)" else "") + (if (monedaDe(r) != "ARS") tarj else ""))
                r.n.trim().startsWith("Salidas", true) -> sumar("🎡", "Salidas y paseos", de(r),
                    "${plata(r.monto, monedaDe(r))} por día × ${dias.coerceAtLeast(1)} días allá" + (if (monedaDe(r) != "ARS") tarj else ""))
                else -> sumar("🧾", r.n.ifBlank { "Otro gasto" }, de(r), if (r.porDia) "${plata(r.monto, monedaDe(r))} por día" else "una vez")
            }
        }
        sumar("🛏️", "Noches en el camino", totalNochesPaso to totalNochesPaso, "$nochesPaso noche${if (nochesPaso > 1) "s" else ""} × ${plata(nochePaso, "ARS")}")
        sumar("🧯", "Imprevistos ($imprevistos%)", montoImprevistos to sin.montoImprevistos, "$imprevistos% de todo lo anterior, por las dudas")
        return partes
    }

    /** El rubro del alojamiento (el primero que se llama "Alojamiento..."), si hay. */
    val alojamiento: Rubro? get() = rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith("Alojamiento", ignoreCase = true) }
    /** Lo que sale todo el alojamiento, en la moneda en que está cargado (con centavos). */
    val alojTotal: Double get() = alojamiento?.let { Math.round(it.monto * (if (it.porDia) dias.coerceAtLeast(1) else 1) * 100) / 100.0 } ?: 0.0
    /** Cuánto te queda (positivo) o te falta (negativo) contra tu presupuesto. null = sin presupuesto. */
    val sobraDelPresupuesto: Double? get() = if (presupuesto > 0) presupuesto - total else null
    /** Lo que podés gastar en alojamiento en total sin pasarte del presupuesto (contando los imprevistos). */
    private val plataParaAlojamiento: Double? get() {
        val a = alojamiento ?: return null
        if (presupuesto <= 0) return null
        val tope = presupuesto / (1 + imprevistos.coerceIn(0, 100) / 100.0)
        return (tope - (subtotal - totalRubro(a))).coerceAtLeast(0.0)
    }
    /** Hasta cuánto podés pagar por noche de alojamiento sin pasarte del presupuesto. */
    val maximoPorNoche: Double? get() = plataParaAlojamiento?.let { Math.floor(it / dias.coerceAtLeast(1)) }
    /** Con el precio por noche que cargaste, cuántas noches te alcanzan (con el resto de los gastos igual). */
    val nochesQueAlcanzan: Int? get() {
        val a = alojamiento ?: return null; val plata = plataParaAlojamiento ?: return null
        val noche = a.monto * factor(a)
        if (noche <= 0) return null
        return Math.floor(plata / noche).toInt()
    }

    fun aJson(): JsonObject = JsonObject(mapOf(
        "dias" to JsonPrimitive(dias),
        "imp" to JsonPrimitive(imprevistos),
        "aparte" to JsonPrimitive(aparte),
        "destino" to JsonPrimitive(destino),
        "desde" to JsonPrimitive(desde),
        "presu" to num(presupuesto),
        "ida" to JsonPrimitive(fechaIda), "masc" to JsonPrimitive(conMascota),
        "dLat" to num(destLat), "dLon" to num(destLon), "oLat" to num(desdeLat), "oLon" to num(desdeLon),
        "hMax" to JsonPrimitive(horasMax), "hIda" to num(horasIda), "nPaso" to num(nochePaso), "fuera" to JsonPrimitive(fuera),
        "etapas" to JsonArray(etapas.map { JsonPrimitive(it) }),
        "huecos" to JsonArray(huecos.map { JsonObject(mapOf("a" to num(it.desdeKm), "b" to num(it.hastaKm), "l" to JsonPrimitive(it.lugar))) }),
        "cada" to num(cadaHoras),
        "mon" to JsonPrimitive(moneda), "cambio" to num(cambio), "dolar" to num(dolar), "tarj" to JsonPrimitive(conTarjeta),
        "aLink" to JsonPrimitive(linkAloj), "aNom" to JsonPrimitive(nombreAloj), "aLat" to num(alojLat), "aLon" to num(alojLon),
        "aBus" to JsonPrimitive(alojBuscado),
        "tqMa" to JsonPrimitive(tanqueMariela), "impQ" to JsonPrimitive(impQuitados),
        "aPag" to JsonPrimitive(alojPagado), "aDir" to JsonPrimitive(alojDir),
        "comp" to JsonPrimitive(compartido), "pasos" to JsonArray(pasos.map { JsonPrimitive(it) }),
        "paises" to JsonArray(paises.map { JsonObject(mapOf("p" to JsonPrimitive(it.pais), "k" to num(it.km))) }),
        "balsas" to JsonArray(balsas.map { it.aJson() }),
        "tp" to JsonObject(tarifas.mapValues { num(it.value) }),
        "gu" to JsonObject(mapOf("m" to JsonPrimitive(guiaMoneda), "n" to JsonArray(guia.map { n -> JsonObject(mapOf(
            "i" to JsonPrimitive(n.icono), "n" to JsonPrimitive(n.nombre), "c" to num(n.comida), "s" to num(n.salidas), "d" to JsonPrimitive(n.detalle))) }))),
        "paradas" to JsonArray(paradas.map { JsonObject(mapOf("d" to JsonPrimitive(it.dia), "k" to num(it.km), "l" to JsonPrimitive(it.lugar), "c" to num(it.cargar))) }),
        "rubros" to JsonArray(rubros.map { r -> JsonObject(buildMap {
            put("n", JsonPrimitive(r.n)); put("m", num(r.monto)); put("d", JsonPrimitive(r.porDia))
            if (r.extranjera) put("x", JsonPrimitive(true))
            if (r.moneda.isNotEmpty()) put("mo", JsonPrimitive(r.moneda))
            r.viaje?.let { put("viaje", it.aJson()) }
        }) }),
    ))

    companion object {
        const val CLAVE = "vacaciones"
        /** Los otros viajes posibles guardados (el que está abierto va en CLAVE). */
        const val CLAVE_OTROS = "viajes"
        const val COPIAR = -1

        /** Una oferta con el precio TOTAL ("250 por 5 noches") → cuánto es por noche, con 2 decimales. 0 = faltan datos. */
        fun porNoche(total: Double, noches: Int): Double = if (total <= 0 || noches <= 0) 0.0 else Math.round(total / noches * 100) / 100.0

        /** Los otros viajes guardados (no el abierto). */
        fun otros(o: JsonObject?): List<Vacaciones> =
            (o?.get(CLAVE_OTROS) as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { j -> desde(JsonObject(mapOf(CLAVE to j))) } }

        private fun vacio(v: Vacaciones) = v.destino.isBlank() && v.total <= 0

        /** Cambiar de viaje: el abierto [actual] se guarda en la lista y se abre el [elegido] (índice de otros()).
            elegido = null → viaje nuevo en blanco; COPIAR → una copia del actual (para comparar variantes).
            Un viaje vacío no se guarda. Devuelve los dos campos a cambiar en la copia. */
        fun cambiar(o: JsonObject?, actual: Vacaciones, elegido: Int?): Map<String, JsonElement> {
            val lista = otros(o).toMutableList()
            val abrir = when {
                elegido == null -> Vacaciones()
                elegido == COPIAR -> actual.copy(compartido = "")   // la copia es para probar: no se comparte
                elegido in lista.indices -> lista.removeAt(elegido)
                else -> return mapOf(CLAVE to actual.aJson())
            }
            if (!vacio(actual)) lista.add(if (elegido != null && elegido >= 0) elegido.coerceAtMost(lista.size) else lista.size, actual)
            return mapOf(CLAVE to abrir.aJson(), CLAVE_OTROS to JsonArray(lista.map { it.aJson() }))
        }

        /** Guarda el link de un alojamiento en un viaje: null = el abierto; un índice de otros() = ese viaje, que además
            pasa a ser el abierto (para verlo enseguida). Devuelve los campos a cambiar en la copia. */
        fun conLink(o: JsonObject?, elegido: Int?, link: String, nombre: String): Map<String, JsonElement> {
            fun poner(v: Vacaciones) = v.copy(linkAloj = link, nombreAloj = nombre, alojLat = 0.0, alojLon = 0.0, alojBuscado = false)
            val lista = otros(o)
            if (elegido == null || elegido !in lista.indices) return mapOf(CLAVE to poner(desde(o)).aJson())
            val nueva = lista.mapIndexed { i, v -> if (i == elegido) poner(v) else v }
            val o2 = JsonObject((o ?: JsonObject(emptyMap())) + (CLAVE_OTROS to JsonArray(nueva.map { it.aJson() })))
            return cambiar(o2, desde(o), elegido)
        }

        /** Pone en el viaje lo que se leyó del link o de la captura: fecha de salida, noches, nombre y el precio por noche
            del alojamiento (en su moneda). Lo que no vino queda como estaba. */
        fun conLectura(v: Vacaciones, l: LinkAlojamiento.Lectura): Vacaciones {
            val noches = l.noches
            val precio = l.precioNoche
            val rubros = if (precio == null) v.rubros else {
                val i = v.rubros.indexOfFirst { it.viaje == null && it.n.trim().startsWith("Alojamiento", true) }
                val r = Rubro("Alojamiento (por noche)", precio, true, moneda = l.moneda ?: "")
                if (i < 0) v.rubros + r else v.rubros.mapIndexed { j, x -> if (j == i) r else x }
            }
            return v.copy(
                fechaIda = l.entrada ?: v.fechaIda,
                dias = noches ?: v.dias,
                nombreAloj = v.nombreAloj.ifBlank { l.titulo },
                destino = v.destino.ifBlank { l.lugar?.nombre?.takeIf { l.lugar.lat == 0.0 && l.lugar.lon == 0.0 } ?: "" },
                /* un precio en pesos chilenos (o reales…): el viaje pasa a esa moneda para poder pasarlo a pesos */
                moneda = l.moneda?.takeIf { precio != null && it != "ARS" && it != "USD" } ?: v.moneda,
                rubros = rubros)
        }

        /** Lo mismo que [conLectura] pero en un viaje guardado: null = el abierto; un índice de otros() = ese, que pasa a ser el abierto. */
        fun conLecturaEn(o: JsonObject?, elegido: Int?, l: LinkAlojamiento.Lectura): Map<String, JsonElement> {
            val lista = otros(o)
            if (elegido == null || elegido !in lista.indices) return mapOf(CLAVE to conLectura(desde(o), l).aJson())
            val nueva = lista.mapIndexed { i, v -> if (i == elegido) conLectura(v, l) else v }
            val o2 = JsonObject((o ?: JsonObject(emptyMap())) + (CLAVE_OTROS to JsonArray(nueva.map { it.aJson() })))
            return cambiar(o2, desde(o), elegido)
        }

        /** Borra el viaje abierto: se abre el primero de los otros (o uno en blanco si no hay). */
        fun borrar(o: JsonObject?): Map<String, JsonElement> {
            val lista = otros(o).toMutableList()
            val abrir = if (lista.isEmpty()) Vacaciones() else lista.removeAt(0)
            return mapOf(CLAVE to abrir.aJson(), CLAVE_OTROS to JsonArray(lista.map { it.aJson() }))
        }
        const val NOMBRE_GASTO = "🏖️ Vacaciones"
        const val DESDE_FABRICA = "Ciudad de Mendoza"
        val DE_FABRICA = listOf(
            Rubro("Viaje", 0.0, false, Viaje()),
            Rubro("Alojamiento (por noche)", 0.0, true),
            Rubro("Comida (por día)", 0.0, true),
            Rubro("Salidas y paseos (por día)", 0.0, true),
        )

        fun desde(o: JsonObject?): Vacaciones {
            val v = o?.get(CLAVE) as? JsonObject ?: return Vacaciones()
            val rubros = v.lista("rubros").map { Rubro(it["n"].texto() ?: "", it["m"].num(), it["d"].verdadero(), (it["viaje"] as? JsonObject)?.let { j -> Viaje.desde(j) }, it["x"].verdadero(), it["mo"].texto()?.takeIf { m -> m.length == 3 } ?: "") }
            /* simulaciones guardadas antes de la calculadora: el rubro que dice "viaje" pasa a ser el viaje */
            val conViaje = if (rubros.any { it.viaje != null }) rubros else {
                val i = rubros.indexOfFirst { it.n == "Viaje (ida y vuelta)" }   // el nombre de fábrica de antes
                if (i < 0) rubros else rubros.mapIndexed { j, r -> if (j == i) r.copy(viaje = Viaje(Viaje.AVION)) else r }
            }
            return Vacaciones(
                dias = v["dias"].num().toInt().coerceIn(1, 60),
                rubros = conViaje,
                imprevistos = v["imp"].num().toInt().coerceIn(0, 100),
                aparte = (v["aparte"] as? JsonPrimitive)?.booleanOrNull != false,
                destino = v["destino"].texto() ?: "",
                desde = v["desde"].texto()?.takeIf { it.isNotBlank() } ?: DESDE_FABRICA,
                presupuesto = v["presu"].num(),
                fechaIda = v["ida"].texto() ?: "", conMascota = (v["masc"] as? JsonPrimitive)?.booleanOrNull != false,
                destLat = v["dLat"].num(), destLon = v["dLon"].num(), desdeLat = v["oLat"].num(), desdeLon = v["oLon"].num(),
                horasMax = v["hMax"].num().toInt().takeIf { it in 2..16 } ?: 8, horasIda = v["hIda"].num(), nochePaso = v["nPaso"].num(),
                fuera = v["fuera"].verdadero(),
                etapas = (v["etapas"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                huecos = v.lista("huecos").map { ViajeRuta.Hueco(it["a"].num(), it["b"].num(), it["l"].texto() ?: "") },
                cadaHoras = v["cada"].num().takeIf { it in 1.0..4.0 } ?: ViajeRuta.DESCANSO_HORAS,
                paradas = v.lista("paradas").map { ViajeRuta.Parada(it["d"].num().toInt(), it["k"].num(), it["l"].texto() ?: "", it["c"].num()) },
                moneda = v["mon"].texto()?.takeIf { it.length == 3 } ?: "ARS", cambio = v["cambio"].num(), dolar = v["dolar"].num(),
                conTarjeta = (v["tarj"] as? JsonPrimitive)?.booleanOrNull != false,
                linkAloj = v["aLink"].texto() ?: "", nombreAloj = v["aNom"].texto() ?: "",
                alojLat = v["aLat"].num(), alojLon = v["aLon"].num(), alojBuscado = v["aBus"].verdadero(),
                tarifas = (v["tp"] as? JsonObject)?.mapNotNull { (k, x) -> (x as? JsonPrimitive)?.doubleOrNull?.takeIf { it >= 0 }?.let { k to it } }?.toMap().orEmpty(),
                guia = (v["gu"] as? JsonObject)?.lista("n")?.map { GuiaGastos.Nivel(it["i"].texto() ?: "", it["n"].texto() ?: "", it["c"].num(), it["s"].num(), it["d"].texto() ?: "") }.orEmpty(),
                guiaMoneda = ((v["gu"] as? JsonObject)?.get("m")).texto() ?: "",
                tanqueMariela = v["tqMa"].verdadero(), impQuitados = v["impQ"].num().toInt().coerceIn(0, 100),
                alojPagado = v["aPag"].verdadero(), alojDir = v["aDir"].texto() ?: "",
                compartido = v["comp"].texto() ?: "", pasos = (v["pasos"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                paises = v.lista("paises").map { PaisesRuta.Tramo(it["p"].texto() ?: "", it["k"].num()) },
                balsas = v.lista("balsas").map { Balsas.Balsa.desde(it) },
            )
        }
    }
}
