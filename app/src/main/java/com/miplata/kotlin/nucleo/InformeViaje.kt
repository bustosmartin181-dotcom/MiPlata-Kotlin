package com.miplata.kotlin.nucleo

/* 📤 El informe del viaje para mandar por WhatsApp: todo lo que sale, explicado para alguien que no armó el viaje.
   Usa *negrita* de WhatsApp y emojis. Solo texto, así se lee bien en cualquier lado. */
object InformeViaje {
    private fun miles(n: Double) = "%,d".format(Math.round(n)).replace(',', '.')
    private fun pesos(n: Double) = "$ " + miles(n)
    private fun usd(n: Double) = "US$ " + miles(n)
    private fun moneda(n: Double, c: String) = if (c == "ARS") pesos(n) else Divisas.moneda(c).simbolo + " " +
        (if (c == "CLP" || c == "PYG" || Math.abs(n) >= 1000) miles(n) else "%.2f".format(n).replace('.', ','))
    private fun litros(n: Double) = "%.0f".format(n)
    private fun fecha(iso: String) = runCatching { Fechas.diaYMes(iso) }.getOrDefault(iso)
    private fun corto(t: String): String {
        val p = t.split(",").map { it.trim() }.filter { it.isNotEmpty() && it.none(Char::isDigit) && !it.equals("Argentina", true) }
        return (if (p.size <= 2) p else listOf(p.first(), p.last())).joinToString(", ").ifEmpty { t }
    }

    /** Lo que hay que llevar en dólares para lo que se paga allá (sin el 30%: comprándolos en el banco). null = falta el dólar. */
    fun dolaresParaAfuera(v: Vacaciones): Double? {
        if (v.dolar <= 0) return null
        val partes = v.desglose()
        /* con plan de carga, la bencina y los peajes se pagan en efectivo (pesos y la moneda de allá comprada acá): no van en dólares */
        val enEfectivo = if (v.planCarga != null) setOf("Bencina allá", "Peajes") else emptySet()
        val aca = partes.filter { it.nombre == "Nafta en Argentina" || it.nombre == "Nafta" || it.nombre == "Noches en el camino" || it.nombre in enEfectivo ||
            (v.alojPagado && it.nombre == "Alojamiento") }
            .sumOf { it.sinTarjeta }
        return (v.copy(conTarjeta = false).total - aca).coerceAtLeast(0.0) / v.dolar
    }

    /** 💵 La plata para separar en efectivo antes de salir.
        @param pesosAca cuántos pesos te cobra una casa de cambio de acá por 1 unidad de la moneda de allá (0 = el oficial cruzado + 8%). */
    data class Efectivo(val pesos: Double, val alla: Double, val pesosParaComprarAlla: Double, val porUnidad: Double, val dolares: Double?)

    const val MARGEN_CASA_ACA = 0.16   // Mendoza dic 2026: CLP a $1,85 con el oficial a $1,595 (Gemini)

    fun efectivo(v: Vacaciones, pesosAca: Double = 0.0): Efectivo? {
        val plan = v.planCarga ?: return null
        val vj = v.viaje ?: return null
        val lista = if (v.peajesDeLista) v.peajesDelCamino.orEmpty() else emptyList()
        val pesos = v.naftaAca + PeajesRuta.suma(lista, "ARS", vj.idaYVuelta)
        val alla = Math.ceil(plan.litrosAlla * vj.precioAfuera + PeajesRuta.suma(lista, v.moneda, vj.idaYVuelta))
        val porUnidad = pesosAca.takeIf { it > 0 } ?: (v.cambio * (1 + MARGEN_CASA_ACA))
        return Efectivo(pesos, alla, Math.ceil(alla * porUnidad / 1000.0) * 1000.0, porUnidad, dolaresParaAfuera(v))
    }

    /** La plata que tienen de verdad: los mismos tres bloques que "La plata" en la app (ver [ParaGastar] y [PlataDelViaje]).
        [faltan] null = ya salieron. */
    private fun StringBuilder.loQueTienen(p: ParaGastar.Resultado, faltan: List<PlataDelViaje.Compra>?, aca: PlataDelViaje.Pesos?, donde: String, plan: DiaPorDia.Plan?) {
        val bandera = Divisas.moneda(p.moneda).bandera
        val en = if (donde.isBlank()) "" else " en $donde"
        fun m(n: Double) = moneda(p.redondo(n), p.moneda)
        /* igual que el banco: cada moneda con lo que hay */
        appendLine("🏦 *LO QUE TIENEN$en*")
        appendLine("🇺🇸 ${usd(p.dolares)}")
        if (aca != null) appendLine("🇦🇷 ${pesos(aca.total)}")
        if (p.local >= 0) appendLine("$bandera ${m(p.local)}") else appendLine("💳 Ya pagado allá: ${m(-p.local)}")
        appendLine()
        if (plan != null) {
            appendLine(if (plan.alcanza) "🏔️ *ALCANZA PARA TODO: les sobran ${usd(plan.enDolares(plan.sobra).toDouble())}*" else "⚠️ *FALTAN ${usd(-plan.enDolares(plan.sobra).toDouble())}*")
            appendLine("Lo que queda cada noche:")
            plan.dias.forEach { appendLine("${Fechas.diaYMes(it.fecha)} ${it.titulo}: ${usd(plan.enDolares(it.queda).toDouble())}") }
        } else {
        appendLine("📅 *PARA GASTAR POR DÍA: ${usd(p.porDia / p.porDolar)}* (${m(p.porDia)})")
        appendLine("para los dos, ${p.dias} día${if (p.dias > 1) "s" else ""}" + (if (p.ruta > 0) ". Ya separé ${usd(p.ruta / p.porDolar)} para la ruta en ${RutaPorTramo.pais(p.moneda)}" else ""))
        if (p.alojamiento > 0) appendLine("🏡 También separé el alojamiento sin pagar: ${m(p.alojamiento)}")
        }
        appendLine()
        if (faltan != null) {
            if (faltan.isEmpty()) appendLine("🛒 *Falta comprar:* nada, ya compraron todo")
            else {
                appendLine("🛒 *Falta comprar* (todavía no está contado)")
                faltan.forEach { appendLine("${Divisas.moneda(it.moneda).bandera} ${if (it.moneda == "USD") usd(it.monto) else moneda(it.monto, it.moneda)}" + (if (it.pesos > 0) ": unos ${pesos(it.pesos)}" else "")) }
            }
            appendLine()
        }
        if (aca != null && aca.total > 0) {
            appendLine("🇦🇷 *Para qué son los pesos argentinos*")
            if (aca.comprar > 0) appendLine("🛒 Para comprar lo que falta: ${pesos(aca.comprar)}")
            if (aca.ruta > 0) appendLine("⛽ Nafta y peaje de acá: ${pesos(aca.ruta)}")
            appendLine(if (aca.sinTocar >= 0) "🔒 Sin tocar, de respaldo: ${pesos(aca.sinTocar)}" else "⚠️ Faltan ${pesos(-aca.sinTocar)}")
            appendLine()
        }
    }

    /** @param pg lo que tienen de verdad. Con eso, el informe no nombra los dólares del plan: serían otro número que el de la app. */
    fun texto(v: Vacaciones, hoy: String, app: String = "Mis cosas", pesosAca: Double = 0.0,
              pg: ParaGastar.Resultado? = null, faltan: List<PlataDelViaje.Compra> = emptyList(),
              pesosDeAca: PlataDelViaje.Pesos? = null, donde: String = "", plan: DiaPorDia.Plan? = null): String = buildString {
        val vj = v.viaje
        val sin = v.copy(conTarjeta = false)
        val bandera = Divisas.MONEDAS.firstOrNull { it.codigo == v.moneda && v.moneda != "ARS" && v.moneda != "USD" }?.bandera ?: ""
        fun dol(pesosSin: Double) = if (pg != null) "" else v.dolares(pesosSin)?.takeIf { pesosSin > 0 }?.let { " (${usd(it)})" } ?: ""

        appendLine("🏖️ *Viaje a ${corto(v.destino)}* $bandera".trimEnd())
        if (v.fechaIda.isNotBlank()) appendLine("📅 Del ${fecha(v.fechaIda)} al ${fecha(v.fechaVuelta)} · ${v.dias} noche${if (v.dias > 1) "s" else ""}" +
            (if (v.nochesPaso > 0) " (+${v.nochesPaso} en el camino)" else ""))
        else appendLine("📅 ${v.dias} noche${if (v.dias > 1) "s" else ""} allá")
        if (vj != null && v.enAuto) appendLine("🚗 En auto desde ${corto(v.desde)}" + (if (vj.kmIda > 0) " · ${miles(vj.kmIda)} km de ida" else "") +
            (if (v.diasManejoIda > 1) " · ${v.diasManejoIda} días de manejo" else ""))
        else appendLine("✈️ En avión desde ${corto(v.desde)}")
        v.diasHasta(hoy)?.let { if (it > 0) appendLine("⏳ Faltan $it día${if (it > 1) "s" else ""}") }
        appendLine()

        if (pg != null) {
            loQueTienen(pg, faltan.takeIf { v.fechaIda.isEmpty() || hoy < v.fechaIda }, pesosDeAca, donde, plan)
            appendLine("🧾 *Todo el viaje sale unos ${pesos(v.total)}*")
            appendLine("_Es el cálculo de punta a punta, en pesos argentinos${if (v.alojPagado) ", con lo que ya está pagado" else ""}._")
        } else appendLine("💰 *TOTAL DEL VIAJE: ${pesos(v.total)}*${dol(sin.total)}")
        if (pg == null) appendLine("Promedio por día: ${pesos(v.total / v.diasViaje.coerceAtLeast(1))}${dol(sin.total / v.diasViaje.coerceAtLeast(1))} · para 2")
        appendLine()

        appendLine("📊 *En qué se va la plata*" + (if (pg != null) " (lo planeado)" else ""))
        v.desglose().forEach { p ->
            appendLine("${p.icono} ${p.nombre}: ${pesos(p.pesos)}${dol(p.sinTarjeta)}")
            if (p.detalle.isNotBlank()) appendLine("   _${p.detalle}_")
        }
        appendLine()

        /* 🏡 alojamiento */
        v.alojamiento?.takeIf { it.monto > 0 }?.let { a ->
            val mon = a.moneda.ifEmpty { if (a.extranjera) v.moneda else "ARS" }
            val nom = LinkAlojamiento.limpiarNombre(v.nombreAloj)
            appendLine("🏡 *Alojamiento*" + (if (nom.isNotBlank()) ": $nom" else ""))
            appendLine("${moneda(a.monto, mon)} la noche × ${v.dias} = ${pesos(v.totalRubro(a))}${dol(sin.totalRubro(a))}")
            if (v.alojPagado) appendLine("✅ Ya está pagado: no hay que llevar esa plata")
            if (v.alojDir.isNotBlank()) appendLine("📍 ${v.alojDir}")
            if (v.linkAloj.isNotBlank()) appendLine(v.linkAloj)
            appendLine()
        }

        if ((v.alojamiento?.monto ?: 0.0) <= 0) { appendLine("🏡 *Alojamiento*: todavía sin precio (no está sumado en el total)"); appendLine() }

        /* ⛽ combustible */
        if (vj != null && v.enAuto && vj.listoAuto) {
            val iv = if (vj.idaYVuelta) "ida y vuelta" else "solo ida"
            appendLine("⛽ *Combustible* ($iv, el auto hace ${"%.1f".format(vj.kmPorLitro).replace('.', ',')} km por litro)")
            val plan = v.planCarga
            if (plan != null) {
                appendLine("🇦🇷 Salís con el tanque lleno (${litros(plan.tanque)} L) y llenás en ${plan.ultimaEstacion} a la ida y a la vuelta: " +
                    "${litros(v.litrosAca)} L × ${pesos(vj.precioLitro)}" + (if (v.pagaMariela) " − ${pesos(v.primerTanque)} del primer tanque (tarjeta de Mariela)" else "") + " = ${pesos(v.naftaAca)}")
                appendLine("$bandera Desde ${plan.ultimaEstacion}, ir, pasear (~${miles(plan.kmPaseo)} km) y volver gasta unos ${litros(plan.desdeUltima)} L.")
                if (plan.alcanza) appendLine("✅ Con el tanque lleno en ${plan.ultimaEstacion} alcanza: no hace falta cargar allá.")
                else appendLine("⛽ Cargá ${litros(plan.litrosAlla)} L allá antes de volver (en Los Andes): " +
                    "${moneda(Math.ceil(plan.litrosAlla * vj.precioAfuera), v.moneda)} = ${pesos(v.naftaAfuera)}")
                appendLine("_${PlanCarga.NOTA}_")
            } else if (v.naftaPartida) {
                appendLine("🇦🇷 Argentina hasta el ${vj.frontera}: ${miles(v.kmAca)} km · ${litros(v.litrosAca)} L × ${pesos(vj.precioLitro)} = ${pesos(v.naftaAca)}")
                val lp = v.litroAfueraEnPesos
                appendLine("$bandera Del otro lado: ${miles(v.kmAfuera)} km · ${litros(v.litrosAfuera)} L × ${moneda(vj.precioAfuera, v.moneda)}" +
                    (if (lp > 0) " (≈ ${pesos(lp)} el litro)" else "") + " = ${pesos(v.naftaAfuera)}")
                if (vj.frontera == PeajesRuta.CRISTO_REDENTOR.nombre && vj.precioLitro in 1.0..lp) appendLine("💡 Conviene llenar el tanque en Uspallata.")
            } else appendLine("${miles(vj.km)} km · ${litros(vj.litros)} L × ${pesos(vj.precioLitro)} = ${pesos(v.naftaAca)}")
            appendLine()

            /* 🛣️ peajes */
            val lista = v.peajesDelCamino
            if (v.peajesDeLista && lista != null) {
                val (nI, nV) = PeajesRuta.cantidad(lista)
                appendLine("🛣️ *Peajes*: $nI de ida" + (if (vj.idaYVuelta) " y $nV de vuelta" else "") + " = ${pesos(v.costoPeajes)}${dol(v.costoPeajes)}")
                lista.filter { vj.idaYVuelta || it.vaDeIda }.forEach { p ->
                    val cuando = when (p.sentido) { PeajesRuta.Sentido.IDA -> " (solo ida)"; PeajesRuta.Sentido.VUELTA -> " (solo vuelta)"
                        PeajesRuta.Sentido.AMBOS -> if (vj.idaYVuelta) " (ida y vuelta)" else "" }
                    appendLine("• ${p.nombre}: ${if (p.sinPrecio) "sin precio" else moneda(p.monto, p.moneda)}$cuando")
                }
                val clp = PeajesRuta.suma(lista, "CLP", vj.idaYVuelta); val ars = PeajesRuta.suma(lista, "ARS", vj.idaYVuelta)
                appendLine((if (pg != null) "Suman: " else "Llevar en efectivo: ") + "${moneda(clp, "CLP")}" + (if (ars > 0) " + ${pesos(ars)}" else "") + " (precios de ${PeajesRuta.FECHA_PRECIOS})")
            } else if (v.costoPeajes > 0) appendLine("🛣️ *Peajes*: ${pesos(v.costoPeajes)}${dol(v.costoPeajes)}")
            v.balsas.forEach { b -> appendLine("⛴️ *Balsa* ${b.nombre}: ${if (b.sinPrecio) "sin precio" else moneda(b.monto, b.moneda) + " cada cruce"}") }
            v.paisesDePaso.forEach { p -> appendLine("🛂 Se cruza por ${PaisesRuta.nombre(p)}: ${miles(PaisesRuta.kmEn(p, v.paises))} km de ida") }
            appendLine()
        }

        /* 💵 la plata para allá */
        if (pg == null && v.usaOtraMoneda) {
            appendLine("💵 *Plata para allá*")
            listOf("Comida" to "por día", "Salidas" to "por día").forEach { (n, _) ->
                v.rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith(n, true) && it.monto > 0 }?.let { r ->
                    val mon = r.moneda.ifEmpty { if (r.extranjera) v.moneda else "ARS" }
                    appendLine("${if (n == "Comida") "🍽️ Comida" else "🎡 Salidas y paseos"}: ${moneda(r.monto, mon)} por día = ${pesos(v.totalRubro(r))}${dol(sin.totalRubro(r))}")
                }
            }
            dolaresParaAfuera(v)?.let { appendLine("👉 *Dólares a comprar: ${usd(it)}* (para " +
                (if (v.planCarga != null) "lo demás" else "todo lo que se paga allá") + ")") }
            appendLine()
        }

        /* 💵 plata para separar en efectivo */
        if (pg == null) efectivo(v, pesosAca)?.let { e ->
            appendLine("💵 *Plata para separar en efectivo*")
            appendLine("🇦🇷 Pesos: ${pesos(e.pesos)} (nafta" + (if (e.pesos > v.naftaAca) " + peajes de Argentina" else "") + ")")
            if (e.alla > 0) {
                appendLine("$bandera ${moneda(e.alla, v.moneda)} (peajes" + (if (v.litrosAfuera > 0) " + bencina" else "") + ")")
                appendLine("   _comprándolos acá en una casa de cambio: unos ${pesos(e.pesosParaComprarAlla)} (a ${"%.2f".format(e.porUnidad).replace('.', ',')} cada uno)_")
            }
            e.dolares?.let { appendLine("🇺🇸 ${usd(it)} para lo demás") }
            appendLine()
        }

        appendLine("📝 *A tener en cuenta*")
        if (v.dolar > 0) appendLine("• Dólares al oficial del banco (${pesos(v.dolar)}).")
        if (pg != null) appendLine("• El cambio puede variar si los dólares se cambian allá o si se paga con tarjeta.")
        else if (v.usaOtraMoneda) appendLine(if (v.conTarjeta) "• Los pesos incluyen el 30% de la tarjeta en lo que se paga allá. Pagando con dólares, sale lo de los paréntesis."
            else "• Calculado pagando allá en efectivo (dólares comprados acá).")
        v.alojamiento?.takeIf { it.monto > 0 && it.moneda.ifEmpty { "ARS" } == "ARS" && !it.extranjera }?.let {
            appendLine("• El alojamiento está en pesos como lo mostró la página: sin impuestos agregados.") }
        if (v.peajesDeLista) appendLine("• Peajes: tarifas de ${PeajesRuta.FECHA_PRECIOS}, pueden subir un poco.")
        if (v.naftaPartida && v.moneda == "CLP") appendLine("• Bencina: precio estimado.")
        if (v.imprevistos > 0) appendLine("• Incluye ${v.imprevistos}% de imprevistos: ${pesos(v.montoImprevistos)}.")
        appendLine()
        append("Armado con la app $app 📱")
    }
}
