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
        val aca = partes.filter { it.nombre == "Nafta en Argentina" || it.nombre == "Nafta" || it.nombre == "Noches en el camino" }.sumOf { it.sinTarjeta }
        return (v.copy(conTarjeta = false).total - aca).coerceAtLeast(0.0) / v.dolar
    }

    fun texto(v: Vacaciones, hoy: String): String = buildString {
        val vj = v.viaje
        val sin = v.copy(conTarjeta = false)
        val bandera = Divisas.MONEDAS.firstOrNull { it.codigo == v.moneda && v.moneda != "ARS" && v.moneda != "USD" }?.bandera ?: ""
        fun dol(pesosSin: Double) = v.dolares(pesosSin)?.takeIf { pesosSin > 0 }?.let { " (${usd(it)})" } ?: ""

        appendLine("🏖️ *Viaje a ${corto(v.destino)}* $bandera".trimEnd())
        if (v.fechaIda.isNotBlank()) appendLine("📅 Del ${fecha(v.fechaIda)} al ${fecha(v.fechaVuelta)} · ${v.dias} noche${if (v.dias > 1) "s" else ""}" +
            (if (v.nochesPaso > 0) " (+${v.nochesPaso} en el camino)" else ""))
        else appendLine("📅 ${v.dias} noche${if (v.dias > 1) "s" else ""} allá")
        if (vj != null && v.enAuto) appendLine("🚗 En auto desde ${corto(v.desde)}" + (if (vj.kmIda > 0) " · ${miles(vj.kmIda)} km de ida" else "") +
            (if (v.diasManejoIda > 1) " · ${v.diasManejoIda} días de manejo" else ""))
        else appendLine("✈️ En avión desde ${corto(v.desde)}")
        v.diasHasta(hoy)?.let { if (it > 0) appendLine("⏳ Faltan $it día${if (it > 1) "s" else ""}") }
        appendLine()

        appendLine("💰 *TOTAL DEL VIAJE: ${pesos(v.total)}*${dol(sin.total)}")
        appendLine("Promedio por día: ${pesos(v.total / v.diasViaje.coerceAtLeast(1))}${dol(sin.total / v.diasViaje.coerceAtLeast(1))} · para 2")
        appendLine()

        appendLine("📊 *En qué se va la plata*")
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
            if (v.linkAloj.isNotBlank()) appendLine(v.linkAloj)
            appendLine()
        }

        if ((v.alojamiento?.monto ?: 0.0) <= 0) { appendLine("🏡 *Alojamiento*: todavía sin precio (no está sumado en el total)"); appendLine() }

        /* ⛽ combustible */
        if (vj != null && v.enAuto && vj.listoAuto) {
            val iv = if (vj.idaYVuelta) "ida y vuelta" else "solo ida"
            appendLine("⛽ *Combustible* ($iv, el auto hace ${"%.1f".format(vj.kmPorLitro).replace('.', ',')} km por litro)")
            if (v.naftaPartida) {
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
                appendLine("Llevar en efectivo: ${moneda(clp, "CLP")}" + (if (ars > 0) " + ${pesos(ars)}" else "") + " (precios de ${PeajesRuta.FECHA_PRECIOS})")
            } else if (v.costoPeajes > 0) appendLine("🛣️ *Peajes*: ${pesos(v.costoPeajes)}${dol(v.costoPeajes)}")
            appendLine()
        }

        /* 💵 la plata para allá */
        if (v.usaOtraMoneda) {
            appendLine("💵 *Plata para allá*")
            listOf("Comida" to "por día", "Salidas" to "por día").forEach { (n, _) ->
                v.rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith(n, true) && it.monto > 0 }?.let { r ->
                    val mon = r.moneda.ifEmpty { if (r.extranjera) v.moneda else "ARS" }
                    appendLine("${if (n == "Comida") "🍽️ Comida" else "🎡 Salidas y paseos"}: ${moneda(r.monto, mon)} por día = ${pesos(v.totalRubro(r))}${dol(sin.totalRubro(r))}")
                }
            }
            dolaresParaAfuera(v)?.let { appendLine("👉 *Dólares a comprar: ${usd(it)}* (para todo lo que se paga allá)") }
            appendLine()
        }

        appendLine("📝 *A tener en cuenta*")
        if (v.dolar > 0) appendLine("• Dólares al oficial del banco (${pesos(v.dolar)}), sin el 30%.")
        if (v.usaOtraMoneda) appendLine(if (v.conTarjeta) "• Los pesos incluyen el 30% de la tarjeta en lo que se paga allá. Pagando con dólares, sale lo de los paréntesis."
            else "• Calculado pagando allá con dólares propios (sin el 30%).")
        v.alojamiento?.takeIf { it.monto > 0 && it.moneda.ifEmpty { "ARS" } == "ARS" && !it.extranjera }?.let {
            appendLine("• El alojamiento está en pesos como lo mostró la página: sin impuestos agregados.") }
        if (v.peajesDeLista) appendLine("• Peajes: tarifas de ${PeajesRuta.FECHA_PRECIOS}, pueden subir un poco.")
        if (v.naftaPartida && v.moneda == "CLP") appendLine("• Bencina: precio estimado.")
        if (v.imprevistos > 0) appendLine("• Incluye ${v.imprevistos}% de imprevistos: ${pesos(v.montoImprevistos)}.")
        appendLine()
        append("Armado con la app Mis cosas 📱")
    }
}
