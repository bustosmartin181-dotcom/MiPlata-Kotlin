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
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEach { c ->
                Text(c, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp))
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

/** 💱 "¿Cuánto me sale?": escribís un precio de allá y ves cuánto es en pesos con tarjeta, pagando en dólares y en dólares. */
@Composable
internal fun ConversorDivisas(cot: Divisas.Cotizaciones?, monedaInicial: String, buscando: Boolean, aviso: String?,
                              alActualizar: () -> Unit, alCargarAMano: (Divisas.Cotizaciones) -> Unit) {
    val k = LocalColores.current
    var monto by remember { mutableStateOf("") }
    var mon by remember(monedaInicial) { mutableStateOf(if (monedaInicial == "ARS") "USD" else monedaInicial) }
    var aMano by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(forma).background(k.tarjeta).border(1.dp, k.verde.copy(alpha = 0.35f), forma).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("💱 ¿Cuánto me sale?", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = k.texto, modifier = Modifier.weight(1f))
            when {
                buscando -> Text("buscando…", fontSize = 11.sp, color = k.suave)
                cot != null -> Text("● " + if (cot.fecha == com.miplata.kotlin.nucleo.Fechas.hoy()) "al día de hoy" else "del ${com.miplata.kotlin.nucleo.Fechas.diaYMes(cot.fecha)}",
                    fontSize = 11.sp, color = if (cot.fecha == com.miplata.kotlin.nucleo.Fechas.hoy()) k.verde else k.naranja, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = alActualizar))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Divisas.MONEDAS.filter { it.codigo != "ARS" }.forEach { m ->
                FilterChip(selected = mon == m.codigo, onClick = { mon = m.codigo }, label = { Text("${m.bandera} ${m.codigo}") })
            }
        }
        val m = Divisas.moneda(mon)
        OutlinedTextField(monto, { t -> monto = t.filter { it.isDigit() || it == ',' || it == '.' } }, Modifier.fillMaxWidth(),
            label = { Text("Precio allá, en ${m.nombre.lowercase()}") }, singleLine = true,
            leadingIcon = { Text(m.bandera, fontSize = 20.sp) }, suffix = { Text(m.codigo, fontWeight = FontWeight.Bold) },
            textStyle = LocalTextStyle.current.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        val n = aNumero(monto)
        val c = cot?.let { Divisas.cuanto(if (n > 0) n else 1.0, mon, it) }
        if (c != null) {
            if (n <= 0) Text("Escribí un precio. Mientras, así está 1 ${m.codigo}:", fontSize = 12.sp, color = k.suave)
            FilaCambio("💳 Tarjeta en pesos", "oficial + ${(Divisas.PERCEPCION * 100).toInt()}% de percepción", montoMoneda(c.tarjetaEnPesos, "ARS"), k.rojo)
            FilaCambio("💵 Tarjeta pagada en dólares", "sin el ${(Divisas.PERCEPCION * 100).toInt()}%", montoMoneda(c.tarjetaEnDolares, "ARS"), k.verde)
            if (mon != "USD") FilaCambio("🇺🇸 En dólares", null, montoMoneda(c.dolares, "USD"), k.texto)
            Text("El 30% se puede descontar de Ganancias o Bienes Personales, o pedir que te lo devuelvan." +
                (if (cot?.aproximado == true) " ⚠️ Sin el dólar del banco: es aproximado." else ""), fontSize = 11.sp, color = k.suave)
        } else if (!buscando) Text(aviso ?: "Sin cotización para ${m.nombre.lowercase()}. Tocá \"Actualizar\" o cargala a mano.", fontSize = 12.sp, color = k.naranja)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = alActualizar, enabled = !buscando) { Text("🔄 Actualizar") }
            TextButton(onClick = { aMano = !aMano }) { Text(if (aMano) "Listo" else "✍️ Cambio a mano") }
        }
        if (aMano) {
            var dolar by remember { mutableStateOf(textoMonto(cot?.oficial ?: 0.0)) }
            var porUnidad by remember(mon) { mutableStateOf(cot?.pesos(mon)?.takeIf { it > 0 }?.let { "%.4f".format(it).trimEnd('0').trimEnd('.', ',').replace('.', ',') } ?: "") }
            CampoMonto(dolar, { dolar = it }, "Dólar oficial (venta) en el banco")
            if (mon != "USD") OutlinedTextField(porUnidad, { porUnidad = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("1 ${m.codigo} en pesos argentinos") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Button(onClick = {
                val d = aNumero(dolar); if (d <= 0) return@Button
                val mapa = (cot?.pesosPor ?: emptyMap()).toMutableMap().apply { put("USD", d); aDecimal(porUnidad).takeIf { it > 0 && mon != "USD" }?.let { put(mon, it) } }
                alCargarAMano(Divisas.Cotizaciones(mapa, com.miplata.kotlin.nucleo.Fechas.hoy())); aMano = false
            }, Modifier.fillMaxWidth()) { Text("Usar este cambio") }
        }
    }
}

@Composable
private fun FilaCambio(titulo: String, nota: String?, valor: String, color: Color) {
    val k = LocalColores.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 15.sp, color = k.texto)
            nota?.let { Text(it, fontSize = 11.sp, color = k.suave) }
        }
        Text(valor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = color)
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
