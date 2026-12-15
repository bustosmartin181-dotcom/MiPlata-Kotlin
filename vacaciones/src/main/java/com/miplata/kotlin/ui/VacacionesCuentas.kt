package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.PeajesChile
import com.miplata.kotlin.nucleo.PeajesRuta
import com.miplata.kotlin.nucleo.Vacaciones

/* 🧮 Las cuentas del viaje a la vista: peajes uno por uno, nafta de acá y bencina de allá,
   y el resumen por rubro en pesos con los dólares a comprar al lado (como en Mi sueldo). */

/** "US$ 1.234": dólares enteros, con punto de miles. */
internal fun dolaresTxt(n: Double): String =
    if (Privacidad.oculto) "US$ ••••" else "US$ " + "%,d".format(Math.round(n)).replace(',', '.')

/** " (US$ 210)" para poner al lado de un monto en pesos. [pesosSinTarjeta] = lo mismo sin el 30%. "" si falta el dólar. */
internal fun Vacaciones.entreParentesis(pesosSinTarjeta: Double): String =
    dolares(pesosSinTarjeta)?.takeIf { pesosSinTarjeta > 0 }?.let { " (${dolaresTxt(it)})" } ?: ""

/** 🛣️ Los peajes del camino, uno por uno, en pesos chilenos y en pesos argentinos. Si no tengo la lista, se cargan a mano. */
@Composable
internal fun TarjetaPeajes(v: Vacaciones, peajes: String, alCambiarPeajes: (String) -> Unit, alAuto: (Boolean) -> Unit) {
    val k = LocalColores.current
    val vj = v.viaje ?: return
    val lista = v.peajesDelCamino
    Tarjeta {
        Text("🛣️ Peajes del camino", fontWeight = FontWeight.Bold, color = k.texto)
        if (lista != null && vj.peajesAuto) {
            val (nIda, nVuelta) = PeajesRuta.cantidad(lista)
            Text("$nIda de ida" + (if (vj.idaYVuelta) " · $nVuelta de vuelta" else "") + " · precios de ${PeajesRuta.FECHA_PRECIOS}",
                fontSize = 13.sp, color = k.suave)
            lista.filter { vj.idaYVuelta || it.vaDeIda }.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (p.moneda == "ARS") "🇦🇷 " else "🇨🇱 ") + p.nombre, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = k.texto)
                        Text(p.donde + when (p.sentido) {
                            PeajesRuta.Sentido.IDA -> " · solo de ida"
                            PeajesRuta.Sentido.VUELTA -> " · solo a la vuelta"
                            PeajesRuta.Sentido.AMBOS -> if (vj.idaYVuelta) " · ida y vuelta" else ""
                        }, fontSize = 12.sp, color = k.suave)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (p.sinPrecio) "sin precio" else montoMoneda(p.monto, p.moneda), fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                            color = if (p.sinPrecio) k.naranja else k.texto)
                        if (!p.sinPrecio && p.moneda != "ARS" && v.cambio > 0) Text("≈ " + dinero(PeajesRuta.enPesos(p, v.cambio)), fontSize = 12.sp, color = k.suave)
                    }
                }
            }
            HorizontalDivider(color = k.linea)
            val clp = PeajesRuta.suma(lista, "CLP", vj.idaYVuelta); val ars = PeajesRuta.suma(lista, "ARS", vj.idaYVuelta)
            if (v.cambio > 0) Renglon("Total" + (if (vj.idaYVuelta) " ida y vuelta" else " de ida"), dinero(v.costoPeajes) + v.entreParentesis(v.costoPeajes))
            else Text("⚠️ Falta el cambio del peso chileno: traelo en \"¿Cuánto me sale?\", en el panel del viaje. Hasta entonces los peajes no se suman.",
                fontSize = 12.sp, color = k.naranja)
            Text("💵 Llevá en efectivo ${montoMoneda(clp, "CLP")}" + (if (ars > 0) " y ${dinero(ars)}" else "") +
                ": en Chile se pagan en pesos chilenos, mejor con billetes chicos. Los pasé a pesos al cambio oficial, sin el 30% (no es con tarjeta).",
                fontSize = 12.sp, color = k.texto)
            lista.count { it.sinPrecio }.takeIf { it > 0 }?.let { n ->
                Text("⚠️ $n peaje${if (n > 1) "s" else ""} del camino sin precio en mi lista: no ${if (n > 1) "están sumados" else "está sumado"}. Llevá un poco más de efectivo.",
                    fontSize = 12.sp, color = k.naranja) }
            Text(if (vj.peajesRuta.isNotEmpty()) "📍 Los encontré sobre tu ruta, con la ubicación de cada plaza. " + PeajesChile.FUENTE else PeajesRuta.FUENTE, fontSize = 11.sp, color = k.suave)
            Text(PeajesRuta.NOTA_MENDOZA, fontSize = 11.sp, color = k.suave)
            TextButton(onClick = { alAuto(false) }, contentPadding = PaddingValues(0.dp)) { Text("✏️ Prefiero cargarlos a mano", fontSize = 13.sp) }
        } else {
            CampoMonto(peajes, alCambiarPeajes, "Peajes (todos, " + (if (vj.idaYVuelta) "ida y vuelta)" else "solo ida)"))
            when {
                lista != null -> TextButton(onClick = { alAuto(true) }, contentPadding = PaddingValues(0.dp)) { Text("↩️ Usar la lista de peajes de la app", fontSize = 13.sp) }
                v.fuera -> Text("Para este camino no tengo la lista de peajes: cargalos a mano (o usá \"Completar con precios de internet\" en Los gastos). " +
                    "La tengo para ${PeajesRuta.DONDE_HAY}." + (if (vj.frontera.isNotEmpty() && vj.frontera != PeajesRuta.CRISTO_REDENTOR.nombre) " Tu ruta cruza por ${vj.frontera}." else ""),
                    fontSize = 12.sp, color = k.naranja)
                else -> Text(PeajesRuta.NOTA_MENDOZA, fontSize = 11.sp, color = k.suave)
            }
        }
    }
}

/** ⛽ La nafta partida: la de acá hasta la frontera y la bencina de allá el resto. */
@Composable
internal fun NaftaPartida(v: Vacaciones, precioAfuera: String, alCambiar: (String) -> Unit) {
    val k = LocalColores.current
    val vj = v.viaje ?: return
    val mon = Divisas.moneda(v.moneda)
    val iv = if (vj.idaYVuelta) " (ida y vuelta)" else ""
    Text("🇦🇷 En Argentina, hasta el ${vj.frontera}: ${kmTxt(Math.round(v.kmAca).toDouble())} km$iv", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = k.texto)
    Text("${litrosTxt(v.litrosAca)} L × ${dinero(vj.precioLitro)} = ${dinero(v.naftaAca)}" + v.entreParentesis(v.naftaAca), fontSize = 13.sp, color = k.suave)
    Text("${mon.bandera} Del otro lado: ${kmTxt(Math.round(v.kmAfuera).toDouble())} km$iv", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = k.texto)
    CampoMonto(precioAfuera, alCambiar, if (v.moneda == "CLP") "Litro de bencina 93 en Chile" else "Litro de nafta allá", prefijo = mon.simbolo)
    val litroPesos = v.litroAfueraEnPesos
    if (litroPesos > 0) {
        val sin = v.copy(conTarjeta = false)
        Text("${litrosTxt(v.litrosAfuera)} L × ${montoMoneda(vj.precioAfuera, v.moneda)} (≈ ${dinero(litroPesos)} el litro" +
            (if (v.conTarjeta) " con el 30% de la tarjeta" else " pagando con dólares") + ") = ${dinero(v.naftaAfuera)}" + v.entreParentesis(sin.naftaAfuera),
            fontSize = 13.sp, color = k.suave)
        if (vj.frontera == PeajesRuta.CRISTO_REDENTOR.nombre && vj.precioLitro in 1.0..litroPesos)
            Text("💡 Llená el tanque en Uspallata, la última estación antes de la frontera: el litro acá sale menos que allá.",
                fontSize = 13.sp, color = k.verde, fontWeight = FontWeight.SemiBold)
    } else Text("⚠️ Falta el precio del litro allá o el cambio: por ahora lo calculo con el precio de acá.", fontSize = 12.sp, color = k.naranja)
    if (v.moneda == "CLP") Text(PeajesRuta.FUENTE_BENCINA, fontSize = 11.sp, color = k.suave)
}

/** 📊 El resumen como en Mi sueldo: cada rubro en pesos con los dólares al lado, el total, los dólares a comprar y el promedio por día. */
@Composable
internal fun ResumenPorRubro(v: Vacaciones) {
    val k = LocalColores.current
    val partes = v.desglose()
    val total = v.total
    val totalSin = v.copy(conTarjeta = false).total
    val usd = v.dolares(totalSin)
    val diasV = v.diasViaje.coerceAtLeast(1)

    Tarjeta {
        Text("EN QUÉ SE VA LA PLATA", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = k.suave)
        if (partes.isEmpty()) Text("Todavía no hay gastos cargados.", fontSize = 13.sp, color = k.suave)
        partes.forEach { p ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${p.icono} ${p.nombre}", Modifier.weight(1f), fontSize = 15.sp, color = k.texto)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(dinero(p.pesos), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = k.texto)
                        v.dolares(p.sinTarjeta)?.let { Text("(${dolaresTxt(it)})", fontSize = 12.sp, color = k.suave) }
                    }
                }
                val f = if (total > 0) (p.pesos / total).toFloat().coerceIn(0f, 1f) else 0f
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(k.suave.copy(alpha = 0.15f))) {
                    Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(k.verde))
                }
                val nivel = if (p.nombre == "Comida" || p.nombre.startsWith("Salidas")) nivelDe(v) else null
                if (p.detalle.isNotBlank()) Text("¿De dónde sale? ${p.detalle}" + (nivel?.let { " · nivel ${it.icono} ${it.nombre}" } ?: ""), fontSize = 12.sp, color = k.suave)
            }
        }
        HorizontalDivider(color = k.linea)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Total", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = k.texto)
            Column(horizontalAlignment = Alignment.End) {
                Text(dinero(total), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = k.texto)
                usd?.let { Text("(${dolaresTxt(it)})", fontSize = 13.sp, color = k.suave) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Promedio por día ($diasV días)", Modifier.weight(1f), fontSize = 14.sp, color = k.texto)
            Text(dinero(total / diasV) + (usd?.let { " (${dolaresTxt(it / diasV)})" } ?: ""), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = k.texto)
        }
    }

    /* 💵 cuántos dólares comprar */
    if (usd != null && v.usaOtraMoneda) {
        val acaSin = partes.filter { it.nombre == "Nafta en Argentina" || it.nombre == "Nafta" || it.nombre == "Noches en el camino" }.sumOf { it.sinTarjeta }
        val afuera = (com.miplata.kotlin.nucleo.InformeViaje.dolaresParaAfuera(v) ?: 0.0) * v.dolar
        Column(Modifier.fillMaxWidth().background(k.verde.copy(alpha = 0.12f), RoundedCornerShape(18.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("💵 Dólares para comprar", fontWeight = FontWeight.Bold, color = k.texto)
            Text(dolaresTxt(afuera / v.dolar), fontWeight = FontWeight.Bold, fontSize = 26.sp, color = k.verde)
            Text("Para lo que se paga allá (alojamiento, bencina, peajes, comida, salidas e imprevistos). " +
                "La nafta argentina" + (if (v.nochesPaso > 0) " y las noches en el camino" else "") + " las pagás en pesos: ${dinero(acaSin)}.",
                fontSize = 12.sp, color = k.texto)
        }
    }

    /* lo que supuse, para que no haya sorpresas */
    Tarjeta {
        Text("CÓMO LO CALCULÉ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = k.suave)
        val notas = buildList {
            if (v.dolar > 0) add("Los dólares entre paréntesis son al oficial del banco (${dinero(v.dolar)}), sin el 30%: lo que necesitás comprar si pagás con dólares.")
            else add("Falta el dólar de hoy: traelo en \"¿Cuánto me sale?\", en el panel, para ver los dólares.")
            if (v.usaOtraMoneda) add(if (v.conTarjeta) "Los pesos incluyen el 30% de la tarjeta en lo que se paga allá (pagando con la tarjeta en pesos). Si pagan con dólares, ese 30% no va y sale lo de los paréntesis."
                else "Los pesos son pagando con dólares propios: sin el 30%.")
            val a = v.alojamiento
            if (a != null && a.monto > 0 && (a.moneda.ifEmpty { "ARS" }) == "ARS" && !a.extranjera)
                add("El alojamiento está en pesos tal como lo mostró la página: no le sumé impuestos (los precios en pesos ya suelen traerlos).")
            if (v.peajesDeLista) add("Peajes: lista de ${PeajesRuta.FECHA_PRECIOS}, en efectivo y al cambio oficial. Pueden subir un poco en 2027.")
            if (v.naftaPartida && v.moneda == "CLP") add("Bencina: precio estimado de la Región de Coquimbo; cambialo en La ruta si ves otro.")
            if (v.imprevistos > 0) add("Sumé ${v.imprevistos}% de imprevistos por las dudas.")
        }
        notas.forEach { Text("• $it", fontSize = 12.sp, color = k.texto) }
    }
}

/** 📤 Compartir ESTE viaje: el informe completo por WhatsApp (o por donde quieras).
    Si falta el precio del alojamiento, antes de mandar avisa y ofrece leerlo de una captura o cargarlo a mano. */
@Composable
internal fun CompartirViaje(v: Vacaciones, hoy: String, alCaptura: () -> Unit = {}, alCargarAMano: () -> Unit = {}) {
    val k = LocalColores.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var preguntar by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }   // true = por WhatsApp
    val faltaAloj = (v.alojamiento?.monto ?: 0.0) <= 0
    fun mandar(porWhatsApp: Boolean) {
        val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, com.miplata.kotlin.nucleo.InformeViaje.texto(v, hoy))
        if (porWhatsApp) i.setPackage("com.whatsapp")
        runCatching { ctx.startActivity(if (porWhatsApp) i else android.content.Intent.createChooser(i, "Compartir el viaje")) }
            .onFailure { if (porWhatsApp) mandar(false) }
    }
    fun tocar(porWhatsApp: Boolean) { if (faltaAloj) preguntar = porWhatsApp else mandar(porWhatsApp) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { tocar(true) }, Modifier.weight(1.4f).height(50.dp), enabled = v.destino.isNotBlank()) {
            Text("📤 Mandar por WhatsApp", fontWeight = FontWeight.SemiBold) }
        OutlinedButton(onClick = { tocar(false) }, Modifier.weight(1f).height(50.dp), enabled = v.destino.isNotBlank()) { Text("Compartir…") }
    }
    preguntar?.let { porWhatsApp ->
        AlertDialog(onDismissRequest = { preguntar = null }, containerColor = k.tarjeta,
            title = { Text("🏡 Falta el precio del alojamiento", fontWeight = FontWeight.Bold) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Si lo mandás así, el total no incluye el alojamiento. Cargalo antes y el informe sale completo.", color = k.texto)
                Button(onClick = { preguntar = null; alCaptura() }, Modifier.fillMaxWidth()) { Text("📷 Leer de una captura") }
                OutlinedButton(onClick = { preguntar = null; alCargarAMano() }, Modifier.fillMaxWidth()) { Text("✏️ Cargar a mano") }
            } },
            confirmButton = { TextButton(onClick = { preguntar = null; mandar(porWhatsApp) }) { Text("Mandar igual") } },
            dismissButton = { TextButton(onClick = { preguntar = null }) { Text("Cancelar") } })
    }
}

/** El nivel de la guía (Cuidando, Normal, Dándose gustos) que coincide con la comida y las salidas cargadas. null = ninguno. */
internal fun nivelDe(v: Vacaciones): com.miplata.kotlin.nucleo.GuiaGastos.Nivel? {
    val guia = com.miplata.kotlin.nucleo.GuiaGastos.para(v.moneda)
    if (guia.isEmpty()) return null
    val c = v.rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith("Comida", true) } ?: return null
    val s = v.rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith("Salidas", true) } ?: return null
    fun igual(r: com.miplata.kotlin.nucleo.Rubro, x: Double) =
        if (r.extranjera) Math.abs(r.monto - x) < 1 else v.factorMoneda > 1.0 && Math.abs(r.monto - Math.round(x * v.factorMoneda)) < 2
    return guia.firstOrNull { n -> igual(c, n.comida) && igual(s, n.salidas) }
}
