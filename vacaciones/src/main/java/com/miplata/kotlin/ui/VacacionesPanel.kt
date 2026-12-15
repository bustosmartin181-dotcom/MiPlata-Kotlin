package com.miplata.kotlin.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import com.miplata.kotlin.nucleo.Divisas

/* 🏖️ Piezas del panel del viaje: la tarjeta grande de arriba (con la cuenta regresiva),
   los mosaicos que llevan a cada parte y el conversor de divisas "¿Cuánto me sale?". */

/** Lo que se comparte con una imagen (captura) empieza así. */
const val CAPTURA = "captura:"

/** El atardecer de las vacaciones: naranja → rosa → violeta (igual en tema claro y oscuro). */
internal val DEGRADE_VACACIONES = Brush.linearGradient(listOf(Color(0xFFFF8A4C), Color(0xFFFF5E7E), Color(0xFF6A5CFF)))

/** Un monto en cualquier moneda: "$ 49.725", "CLP 25.000", "US$ 26,30". */
internal fun montoMoneda(n: Double, codigo: String): String {
    if (codigo == "ARS") return dinero(Math.round(n).toDouble())
    if (com.miplata.kotlin.ui.Privacidad.oculto) return "${Divisas.moneda(codigo).simbolo} ••••"
    val sinCentavos = codigo in setOf("CLP", "PYG") || Math.abs(n) >= 1000
    val t = if (sinCentavos) "%,d".format(Math.round(n)).replace(',', '.')
            else "%,.2f".format(n).replace(',', '#').replace('.', ',').replace('#', '.')
    return "${Divisas.moneda(codigo).simbolo} $t"
}

/* ---------- Las cotizaciones guardadas en el teléfono (para usarlas sin internet) ---------- */

private fun prefsDivisas(ctx: Context) = ctx.getSharedPreferences("divisas", Context.MODE_PRIVATE)

internal fun cotizacionesGuardadas(ctx: Context): Divisas.Cotizaciones? = runCatching {
    prefsDivisas(ctx).getString("ultima", null)?.let { Divisas.Cotizaciones.desde(Json.parseToJsonElement(it).jsonObject) }
}.getOrNull()

internal fun guardarCotizaciones(ctx: Context, c: Divisas.Cotizaciones) {
    prefsDivisas(ctx).edit().putString("ultima", c.aJson().toString()).apply()
}

/** La tarjeta grande de arriba: de dónde a dónde, cuánto falta, las fechas y el total (en pesos, en la moneda de allá o en dólares). */
@Composable
internal fun HeroViaje(
    ruta: String, faltan: Int?, chips: List<String>, totalPesos: Double, monedaViaje: String,
    cot: Divisas.Cotizaciones?, alTocar: () -> Unit,
) {
    var ver by remember { mutableStateOf("ARS") }
    val opciones = listOf("ARS") + listOfNotNull(monedaViaje.takeIf { it != "ARS" && it != "USD" }) + "USD"
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(DEGRADE_VACACIONES).clickable(onClick = alTocar).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ruta, color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2)
            Text("✏️", fontSize = 14.sp)
        }
        Text(when (faltan) {
            null -> "¿Cuándo salen? 📅"
            0 -> "¡Hoy salen! 🎉"
            1 -> "¡Mañana salen! 🧳"
            else -> "Faltan $faltan días ✈️"
        }, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        /* de a 3 por renglón: así no se corta ninguno (el botón flotante 💱 puede tapar el borde) */
        chips.chunked(3).forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                fila.forEach { c ->
                    Text(c, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }
        val mostrado = when {
            ver == "ARS" || cot == null -> dinero(totalPesos)
            else -> Divisas.convertir(totalPesos, "ARS", ver, cot)?.let { montoMoneda(it, ver) } ?: dinero(totalPesos)
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
            Text(mostrado, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
            Text("  total para 2", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (cot != null) Row(Modifier.background(Color.Black.copy(alpha = 0.18f), RoundedCornerShape(50)).padding(3.dp)) {
            opciones.forEach { o ->
                val on = o == ver
                Text(Divisas.moneda(o).simbolo.let { if (o == "ARS") "AR$" else it }, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    color = if (on) Color(0xFFC0365F) else Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.Transparent)
                        .clickable { ver = o }.padding(horizontal = 14.dp, vertical = 5.dp))
            }
        }
        if (ver != "ARS" && cot != null) Text("Al cambio oficial de hoy, sin impuestos", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
    }
}

/** Un mosaico del panel: ícono grande, título y dos renglones. */
@Composable
internal fun Mosaico(icono: String, titulo: String, renglones: List<Pair<String, Color?>>, modifier: Modifier = Modifier, alTocar: () -> Unit) {
    val k = LocalColores.current
    Column(modifier.heightIn(min = 112.dp).clip(RoundedCornerShape(22.dp)).background(k.tarjeta)
        .border(1.dp, k.linea, RoundedCornerShape(22.dp)).clickable(onClick = alTocar).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(icono, fontSize = 26.sp)
        Text(titulo, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = k.texto, modifier = Modifier.padding(top = 4.dp))
        renglones.forEach { (t, c) -> Text(t, fontSize = 12.sp, color = c ?: k.suave, maxLines = 2, fontWeight = if (c != null) FontWeight.SemiBold else FontWeight.Normal) }
    }
}

/** 💱 "¿Cuánto me sale?": escribís un precio de allá (o tus pesos, con ⇅) y ves cuánto es ya con impuestos,
    comparando llevar dólares y cambiarlos allá, la tarjeta pagada en dólares y la tarjeta en pesos (+30%).
    Las cotizaciones quedan a la vista y se tocan para cambiarlas. */
@Composable
internal fun ConversorDivisas(cot: Divisas.Cotizaciones?, monedaInicial: String, buscando: Boolean, aviso: String?,
                              alActualizar: () -> Unit, alCargarAMano: (Divisas.Cotizaciones) -> Unit) {
    val k = LocalColores.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val hoy = com.miplata.kotlin.nucleo.Fechas.hoy()
    var monto by remember { mutableStateOf("") }
    var alReves by remember { mutableStateOf(false) }   // true = escribís pesos argentinos y ves cuánto es allá
    var mon by remember(monedaInicial) { mutableStateOf(if (monedaInicial == "ARS") "USD" else monedaInicial) }
    val m = Divisas.moneda(mon)
    val forma = RoundedCornerShape(26.dp)
    /* lo que te dan allá por 1 dólar: lo guardado a mano, o el del mercado menos lo que suele cobrar la casa de cambio */
    var porDolarAlla by remember(mon, cot != null) { mutableStateOf(
        prefsDivisas(ctx).getString("alla_$mon", null)?.toDoubleOrNull() ?: cot?.let { Divisas.porDolarCasa(mon, it) } ?: 0.0) }

    Column(Modifier.fillMaxWidth().clip(forma).background(k.tarjeta).border(1.dp, k.verde.copy(alpha = 0.4f), forma).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("💱 ¿Cuánto me sale?", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = k.texto, modifier = Modifier.weight(1f))
            when {
                buscando -> Text("buscando…", fontSize = 11.sp, color = k.suave)
                cot != null -> Text("● " + if (cot.fecha == hoy) "al día de hoy" else if (cot.fecha.isBlank()) "guardado" else "del ${com.miplata.kotlin.nucleo.Fechas.diaYMes(cot.fecha)}",
                    fontSize = 11.sp, color = if (cot.fecha == hoy) k.verde else k.naranja, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = alActualizar))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Divisas.MONEDAS.filter { it.codigo != "ARS" }.forEach { mo ->
                FilterChip(selected = mon == mo.codigo, onClick = { mon = mo.codigo }, label = { Text("${mo.bandera} ${mo.codigo}") })
            }
        }

        val ops = cot?.let { Divisas.opciones(mon, it, it.oficial, porDolarAlla) }.orEmpty()
        val mejor = ops.minByOrNull { it.pesosPorUnidad }
        val n = aNumero(monto)
        fun resultado(o: Divisas.Opcion): String = if (n <= 0) "—" else if (alReves) montoMoneda(n / o.pesosPorUnidad, mon) else montoMoneda(n * o.pesosPorUnidad, "ARS")

        /* arriba lo que escribís, abajo el resultado más conveniente; ⇅ los da vuelta */
        OutlinedTextField(monto, { t -> monto = t.filter { it.isDigit() || it == ',' || it == '.' } }, Modifier.fillMaxWidth(),
            label = { Text(if (alReves) "Tengo en pesos argentinos" else "Precio allá") }, singleLine = true,
            leadingIcon = { Text(if (alReves) "🇦🇷" else m.bandera, fontSize = 22.sp) },
            suffix = { Text(if (alReves) "ARS" else m.codigo, fontWeight = FontWeight.Bold) },
            textStyle = LocalTextStyle.current.copy(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            FilledIconButton(onClick = { alReves = !alReves; monto = "" }, Modifier.size(40.dp)) { Text("⇅", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(k.fondo).border(1.dp, k.linea, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(if (alReves) "Te alcanza para, en ${m.nombre.lowercase()}" else "En pesos argentinos, con impuestos", fontSize = 12.sp, color = k.suave)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text((if (alReves) m.bandera else "🇦🇷") + "  " + (mejor?.let { resultado(it) } ?: "—"), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
                    color = k.texto, modifier = Modifier.weight(1f))
                if (mejor != null && n > 0) Text("lo más barato", fontSize = 12.sp, color = k.suave, fontWeight = FontWeight.SemiBold)
            }
        }

        if (ops.isNotEmpty()) {
            Text("CÓMO TE CONVIENE PAGARLO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = k.suave, modifier = Modifier.padding(top = 4.dp))
            ops.sortedBy { it.pesosPorUnidad }.forEach { o ->
                val esMejor = o == mejor && ops.size > 1
                val (titulo, nota) = when (o.forma) {
                    Divisas.Forma.EFECTIVO -> if (mon == "USD") "💵 Llevar dólares comprados en el banco" to "sin percepción"
                        else "💵 Llevar dólares y cambiarlos allá" to "dólar del banco ${dinero(cot!!.oficial)} · te dan ${montoMoneda(porDolarAlla, mon)} por dólar"
                    Divisas.Forma.TARJETA_DOLARES -> "💳 Tarjeta, pagando el resumen en dólares" to "sin el 30% · necesitás dólares en el banco"
                    Divisas.Forma.TARJETA_PESOS -> "💳 Tarjeta en pesos" to "ya con el ${(Divisas.PERCEPCION * 100).toInt()}% de percepción"
                }
                val f = RoundedCornerShape(16.dp)
                Row(Modifier.fillMaxWidth().clip(f).background(if (esMejor) k.verde.copy(alpha = 0.12f) else k.fondo)
                    .then(if (esMejor) Modifier.border(1.5.dp, k.verde, f) else Modifier).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(titulo, fontSize = 14.sp, color = k.texto, modifier = Modifier.weight(1f, fill = false))
                            if (esMejor) Text("CONVIENE", fontSize = 10.sp, fontWeight = FontWeight.Black, color = k.sobreVerde,
                                modifier = Modifier.padding(start = 6.dp).background(k.verde, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                        Text(nota, fontSize = 11.sp, color = k.suave)
                    }
                    Text(if (n > 0) resultado(o) else "1 ${m.codigo} = " + pesosCentavos(o.pesosPorUnidad), fontSize = if (n > 0) 18.sp else 13.sp,
                        fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp),
                        color = when { esMejor -> k.verde; o.forma == Divisas.Forma.TARJETA_PESOS -> k.rojo; else -> k.texto })
                }
            }
        } else if (!buscando) Text(aviso ?: "Sin cotización para ${m.nombre.lowercase()}: cargala abajo o tocá \"Actualizar\".", fontSize = 12.sp, color = k.naranja)

        /* las cotizaciones, a la vista: se tocan y se cambian */
        Text("COTIZACIONES (TOCÁ PARA CAMBIARLAS)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = k.suave, modifier = Modifier.padding(top = 4.dp))
        val cargado = cot != null
        var txtDolar by remember(cargado) { mutableStateOf(cot?.oficial?.let { textoMonto(Math.round(it * 100) / 100.0) } ?: "") }
        FilaCotizacion("🇺🇸 1 dólar en el banco", txtDolar, "$", null) { t ->
            txtDolar = t; val d = aDecimalPesos(t)
            if (d > 0) alCargarAMano(cot?.let { Divisas.conOficial(it, d, hoy) } ?: Divisas.Cotizaciones(mapOf("USD" to d), hoy))
        }
        if (mon != "USD") {
            var txtAlla by remember(mon, cargado) { mutableStateOf(if (porDolarAlla > 0) textoMonto(porDolarAlla) else "") }
            FilaCotizacion("${m.bandera} Allá te dan por 1 dólar", txtAlla, null, m.codigo) { t ->
                txtAlla = t; val d = aDecimalPesos(t)
                if (d > 0) { porDolarAlla = d; prefsDivisas(ctx).edit().putString("alla_$mon", d.toString()).apply() }
            }
            var txtUnidad by remember(mon, cargado, cot?.oficial) { mutableStateOf(cot?.pesos(mon)?.takeIf { it > 0 }?.let {
                "%.4f".format(java.util.Locale.US, it).trimEnd('0').trimEnd('.').replace('.', ',') } ?: "") }
            FilaCotizacion("${m.bandera} 1 ${m.codigo} en pesos (oficial)", txtUnidad, "$", null) { t ->
                txtUnidad = t; val d = aDecimal(t)
                if (d > 0) alCargarAMano(Divisas.Cotizaciones((cot?.pesosPor ?: emptyMap()) + (mon to d), hoy, cot?.aproximado == true))
            }
        }
        Text("Si en la casa de cambio te dicen otro número, cambialo y se recalcula todo. El 30% de la tarjeta se puede descontar de Ganancias o Bienes Personales, o pedir que te lo devuelvan." +
            (if (cot?.aproximado == true) " ⚠️ No pude traer el dólar del banco: es aproximado." else ""), fontSize = 11.sp, color = k.suave)
        TextButton(onClick = alActualizar, enabled = !buscando) { Text(if (buscando) "Buscando…" else "🔄 Traer las cotizaciones de hoy") }
    }
}

/** "3.500,50" o "1450" o "1,53": miles con punto solo si hay coma o más de 2 cifras después del punto. */
internal fun aDecimalPesos(t: String): Double = if (t.contains(',') || Regex("""\.\d{3}(\D|$)""").containsMatchIn(t)) aNumero(t) else aDecimal(t)

@Composable
private fun FilaCotizacion(etiqueta: String, valor: String, prefijo: String?, sufijo: String?, alCambiar: (String) -> Unit) {
    val k = LocalColores.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(etiqueta, fontSize = 14.sp, color = k.texto, modifier = Modifier.weight(1f))
        OutlinedTextField(valor, { t -> alCambiar(t.filter { it.isDigit() || it == ',' || it == '.' }) }, Modifier.width(150.dp), singleLine = true,
            prefix = if (prefijo != null) { { Text(prefijo) } } else null, suffix = { Text(sufijo?.let { "$it ✏️" } ?: "✏️", fontSize = 12.sp) },
            textStyle = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    }
}

/** 🧳 Mis viajes: el abierto (marcado) y los otros posibles. Tocás uno para abrirlo, "＋ Otro" arma uno nuevo
    y "Copiar" duplica el abierto para comparar variantes (otras fechas, otro alojamiento…). */
@Composable
internal fun MisViajes(destino: String, total: Double, otros: List<com.miplata.kotlin.nucleo.Vacaciones>, alElegir: (Int?) -> Unit) {
    val k = LocalColores.current
    fun etiqueta(d: String, t: Double) = (if (d.isBlank()) "Viaje nuevo" else com.miplata.kotlin.nucleo.Ruta.corto(d).substringBefore(',')) +
        if (t > 0) " · ${dinero(t)}" else ""
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("🧳 MIS VIAJES" + if (otros.isNotEmpty()) " (${otros.size + 1})" else "", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = k.suave)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = true, onClick = {}, label = { Text(etiqueta(destino, total), fontWeight = FontWeight.SemiBold) })
            otros.forEachIndexed { i, o -> FilterChip(selected = false, onClick = { alElegir(i) }, label = { Text(etiqueta(o.destino, o.total)) }) }
            if (destino.isNotBlank()) AssistChip(onClick = { alElegir(com.miplata.kotlin.nucleo.Vacaciones.COPIAR) }, label = { Text("⧉ Copiar") })
            AssistChip(onClick = { alElegir(null) }, label = { Text("＋ Otro viaje", color = k.verde, fontWeight = FontWeight.SemiBold) })
        }
    }
}

/** 🏡 El alojamiento elegido: se pega el link (o llega compartido desde Airbnb/Booking) y se abre con un toque.
    precio = lo que sale según "Los gastos"; ubicacion = si la ruta va hasta la puerta (y su color). */
@Composable
internal fun TarjetaAlojamiento(link: String, nombre: String, precio: String?, ubicacion: Pair<String, Color?>?, aviso: String?,
                                alPegar: () -> Unit, alQuitar: () -> Unit, alCaptura: (() -> Unit)? = null, leyendo: Boolean = false) {
    val k = LocalColores.current
    val abrir = androidx.compose.ui.platform.LocalUriHandler.current
    val forma = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().clip(forma).background(k.tarjeta).border(1.dp, k.linea, forma).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (link.isBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(50)).background(k.fondo).border(1.dp, k.linea, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center) { Text("🏡", fontSize = 22.sp) }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text("¿Ya elegiste dónde dormir?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = k.texto)
                    Text("Guardá el link de Airbnb o Booking: copialo y tocá Pegar, o en su app tocá Compartir → Mis vacaciones.",
                        fontSize = 12.sp, color = k.suave)
                }
            }
            FilledTonalButton(onClick = alPegar, Modifier.fillMaxWidth()) { Text("📋 Pegar el link", fontWeight = FontWeight.SemiBold) }
        } else {
            val s = com.miplata.kotlin.nucleo.LinkAlojamiento.sitio(link)
            val marca = Color(s.color)
            val (titulo, detalle) = com.miplata.kotlin.nucleo.LinkAlojamiento.partes(nombre)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(50)).background(marca), contentAlignment = Alignment.Center) {
                    Text(s.letra, color = Color.White, fontWeight = FontWeight.Black, fontSize = if (s.letra.length > 1) 15.sp else 22.sp)
                }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text("TU ALOJAMIENTO", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = k.suave, letterSpacing = 0.8.sp)
                    Text(titulo.ifBlank { "Alojamiento en ${s.nombre}" }, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = k.texto, maxLines = 2)
                    Text(detalle.ifBlank { com.miplata.kotlin.nucleo.LinkAlojamiento.dominio(link) }, fontSize = 12.sp, color = k.suave, maxLines = 1)
                }
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Text("⋯", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = k.suave) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("📋 Pegar otro link") }, onClick = { menu = false; alPegar() })
                        DropdownMenuItem(text = { Text("🗑️ Quitar el alojamiento", color = k.rojo) }, onClick = { menu = false; alQuitar() })
                    }
                }
            }
            if (precio != null || ubicacion != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(k.fondo)
                .padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                precio?.let { Text(it, fontSize = 13.sp, color = k.texto, fontWeight = FontWeight.SemiBold) }
                ubicacion?.let { (t, c) -> Text(t, fontSize = 12.sp, color = c ?: k.suave, fontWeight = if (c != null) FontWeight.SemiBold else FontWeight.Normal) }
            }
            Button(onClick = { runCatching { abrir.openUri(link) } }, Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = marca, contentColor = Color.White)) {
                Text("Abrir en ${s.nombre}  ↗", fontWeight = FontWeight.Bold)
            }
            if (alCaptura != null) OutlinedButton(onClick = alCaptura, Modifier.fillMaxWidth(), enabled = !leyendo) {
                Text(if (leyendo) "Leyendo la captura…" else "📷 Leer fechas y precio de una captura") }
        }
        aviso?.let { Text(it, fontSize = 12.sp, color = k.naranja) }
    }
}

/** 🏡 Llegó un link compartido desde Airbnb, Booking… (Compartir → Mis vacaciones): ¿en qué viaje lo guardo?
    alElegir(null) = el viaje abierto; un índice = ese de los otros viajes. */
@Composable
internal fun DialogoLinkCompartido(texto: String, crudo: kotlinx.serialization.json.JsonObject?, alElegir: (Int?) -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    if (texto.startsWith(CAPTURA)) {
        val abierto = remember(crudo) { com.miplata.kotlin.nucleo.Vacaciones.desde(crudo) }
        val otros = remember(crudo) { com.miplata.kotlin.nucleo.Vacaciones.otros(crudo) }
        fun nombreViaje(v: com.miplata.kotlin.nucleo.Vacaciones) =
            if (v.destino.isBlank()) "Viaje nuevo" else "Viaje a " + com.miplata.kotlin.nucleo.Ruta.corto(v.destino).substringBefore(',')
        AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
            title = { Text("📷 Leer la captura", fontWeight = FontWeight.Bold) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("La IA lee las fechas, las noches y el precio, y los paso al viaje. Si ya pegaste el link, el lugar exacto queda el del link.", fontSize = 13.sp, color = k.suave)
                Text("¿En qué viaje?", fontSize = 13.sp, color = k.suave)
                Button(onClick = { alElegir(null) }, Modifier.fillMaxWidth()) { Text(nombreViaje(abierto), fontWeight = FontWeight.SemiBold) }
                otros.forEachIndexed { i, o -> OutlinedButton(onClick = { alElegir(i) }, Modifier.fillMaxWidth()) { Text(nombreViaje(o)) } }
            } },
            confirmButton = {}, dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
        return
    }
    val c = remember(texto) { com.miplata.kotlin.nucleo.LinkAlojamiento.extraer(texto) }
    if (c == null) {
        AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
            title = { Text("🏡 No vino ningún link", fontWeight = FontWeight.Bold) },
            text = { Text("Mis vacaciones guarda links de alojamientos (Airbnb, Booking…). Lo que compartiste no trae ninguno.") },
            confirmButton = { TextButton(onClick = alCerrar) { Text("Entendido") } })
        return
    }
    val abierto = remember(crudo) { com.miplata.kotlin.nucleo.Vacaciones.desde(crudo) }
    val otros = remember(crudo) { com.miplata.kotlin.nucleo.Vacaciones.otros(crudo) }
    val s = com.miplata.kotlin.nucleo.LinkAlojamiento.sitio(c.link)
    val (titulo, detalle) = com.miplata.kotlin.nucleo.LinkAlojamiento.partes(c.nombre)
    fun nombreViaje(v: com.miplata.kotlin.nucleo.Vacaciones) =
        if (v.destino.isBlank()) "Viaje nuevo" else "Viaje a " + com.miplata.kotlin.nucleo.Ruta.corto(v.destino).substringBefore(',')
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("🏡 Guardar el alojamiento", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(k.fondo).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(Color(s.color)), contentAlignment = Alignment.Center) {
                        Text(s.letra, color = Color.White, fontWeight = FontWeight.Black, fontSize = if (s.letra.length > 1) 13.sp else 19.sp)
                    }
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(titulo.ifBlank { "Alojamiento en ${s.nombre}" }, fontWeight = FontWeight.SemiBold, color = k.texto, maxLines = 2)
                        Text(detalle.ifBlank { com.miplata.kotlin.nucleo.LinkAlojamiento.dominio(c.link) }, fontSize = 12.sp, color = k.suave, maxLines = 1)
                    }
                }
                Text("¿En qué viaje lo guardo?", fontSize = 13.sp, color = k.suave)
                Button(onClick = { alElegir(null) }, Modifier.fillMaxWidth()) { Text(nombreViaje(abierto), fontWeight = FontWeight.SemiBold) }
                otros.forEachIndexed { i, o -> OutlinedButton(onClick = { alElegir(i) }, Modifier.fillMaxWidth()) { Text(nombreViaje(o)) } }
                Text("Si la página dice dónde queda, la ruta del viaje va a llegar hasta la puerta.", fontSize = 11.sp, color = k.suave)
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}


/** "2 → 7 ene · 5 noches · 2 huéspedes · US$ 209 en total (US$ 41,80 la noche)": lo que se leyó, para mostrarlo. */
internal fun resumenDe(l: com.miplata.kotlin.nucleo.LinkAlojamiento.Lectura): String {
    val mon = l.moneda ?: "ARS"
    return listOfNotNull(
        if (l.entrada != null && l.salida != null) "${com.miplata.kotlin.nucleo.Fechas.diaYMes(l.entrada)} → ${com.miplata.kotlin.nucleo.Fechas.diaYMes(l.salida)}"
            else l.entrada?.let { "llegan el ${com.miplata.kotlin.nucleo.Fechas.diaYMes(it)}" },
        l.noches?.let { "$it noche${if (it > 1) "s" else ""}" },
        l.huespedes?.let { "$it huésped${if (it > 1) "es" else ""}" },
        l.total?.let { "${montoMoneda(it, mon)} en total" + (l.precioNoche?.let { p -> " (${montoMoneda(p, mon)} la noche)" } ?: "") }
            ?: l.precioNoche?.let { "${montoMoneda(it, mon)} la noche" },
    ).joinToString(" · ")
}

/** Achica una imagen (captura) a JPEG de hasta 1600 px para mandarla a la IA. null = no se pudo abrir. */
internal fun jpegDeImagen(ctx: Context, uri: android.net.Uri): ByteArray? = runCatching {
    val cr = ctx.contentResolver
    val tam = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, tam) }
    var muestra = 1
    while (maxOf(tam.outWidth, tam.outHeight) / (muestra * 2) >= 1600) muestra *= 2
    val bmp = cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = muestra }) }
        ?: return@runCatching null
    java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}.getOrNull()

/** 🏡 En "¿A dónde van?": el alojamiento guardado, lo que se pasó solo al viaje y lo que falta (con la captura o a mano). */
@Composable
internal fun DatosAlojamiento(titulo: String, hastaLaPuerta: Boolean, resumen: String?, faltaFecha: Boolean, faltaPrecio: Boolean, dias: Int,
                              monedas: List<String>, leyendo: Boolean, aviso: String?, alCaptura: () -> Unit, alPrecio: (Double, String) -> Unit) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(forma).background(k.verde.copy(alpha = 0.08f)).border(1.dp, k.verde.copy(alpha = 0.35f), forma).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("🏡 " + titulo.ifBlank { "Tu alojamiento" } + if (hastaLaPuerta) " · la ruta llega hasta la puerta" else "",
            fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = k.texto)
        resumen?.let { Text("✨ Pasé al viaje: $it", fontSize = 13.sp, color = k.verde, fontWeight = FontWeight.SemiBold) }
        if (faltaFecha || faltaPrecio) {
            Text("Falta " + listOfNotNull(if (faltaFecha) "la fecha" else null, if (faltaPrecio) "el precio" else null).joinToString(" y ") +
                ". Airbnb no los pone en el link: sacale captura a la pantalla donde se ven y la leo.", fontSize = 12.sp, color = k.suave)
            Button(onClick = alCaptura, Modifier.fillMaxWidth(), enabled = !leyendo) {
                Text(if (leyendo) "Leyendo la captura…" else "📷 Leer de una captura", fontWeight = FontWeight.SemiBold) }
            if (leyendo) LinearProgressIndicator(Modifier.fillMaxWidth())
            aviso?.let { Text(it, fontSize = 12.sp, color = k.rojo) }
            if (faltaPrecio) {
                var abierto by remember { mutableStateOf(false) }
                TextButton(onClick = { abierto = !abierto }, contentPadding = PaddingValues(0.dp)) {
                    Text(if (abierto) "Cerrar" else "✍️ O escribí el total vos", fontSize = 13.sp) }
                if (abierto) {
                    var total by remember { mutableStateOf("") }
                    var mon by remember { mutableStateOf(if ("USD" in monedas) "USD" else monedas.first()) }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        monedas.forEach { c -> FilterChip(selected = mon == c, onClick = { mon = c }, label = { Text("${Divisas.moneda(c).bandera} $c") }) }
                    }
                    CampoMonto(total, { total = it }, "Total de las $dias noches", prefijo = Divisas.moneda(mon).simbolo)
                    Button(onClick = { aNumero(total).takeIf { it > 0 }?.let { alPrecio(it, mon); abierto = false } }, Modifier.fillMaxWidth(),
                        enabled = aNumero(total) > 0) { Text("Usar este precio") }
                }
            }
        }
    }
}
