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
import com.miplata.kotlin.nucleo.Fechas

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
    prefsDivisas(ctx).edit().putString("ultima", c.aJson().toString()).putLong("ultima_ms", System.currentTimeMillis()).apply()
}

/** Cuándo se guardaron las cotizaciones: "16/12 22:05" (vacío = no se sabe). */
internal fun horaCotizacion(ctx: Context): String {
    val ms = prefsDivisas(ctx).getLong("ultima_ms", 0L)
    if (ms <= 0) return cotizacionesGuardadas(ctx)?.fecha?.takeIf { it.length >= 10 }?.let { Fechas.diaYMes(it) } ?: ""
    return java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.US).format(java.util.Date(ms))
}

/** ¿Hay que traerlas de nuevo? Si no son de hoy o tienen más de 3 horas. */
internal fun cotizacionVieja(ctx: Context, hoy: String): Boolean {
    val c = cotizacionesGuardadas(ctx) ?: return true
    val ms = prefsDivisas(ctx).getLong("ultima_ms", 0L)
    return c.fecha != hoy || (ms > 0 && System.currentTimeMillis() - ms > 3 * 3600_000L)
}

/** 💵 Solo efectivo: esconde las formas de pagar con tarjeta (viene prendido). */
private val efectivoEstado = mutableStateOf<Boolean?>(null)
/** Se lee como estado de Compose: si se cambia en Cambio, las demás pantallas se redibujan solas. */
internal fun soloEfectivo(ctx: Context): Boolean =
    efectivoEstado.value ?: prefsDivisas(ctx).getBoolean("solo_efectivo", true).also { efectivoEstado.value = it }
internal fun ponerSoloEfectivo(ctx: Context, si: Boolean) {
    efectivoEstado.value = si
    prefsDivisas(ctx).edit().putBoolean("solo_efectivo", si).apply()
}

/** Cuánto te dan por 1 dólar en una casa de cambio de allá: lo que cargaste en Cambio o el mercado −2%. 0 = no se sabe. */
internal fun porDolarAlla(ctx: Context, codigo: String, cot: Divisas.Cotizaciones?): Double =
    prefsDivisas(ctx).getString("alla_$codigo", null)?.toDoubleOrNull()?.takeIf { it > 0 }
        ?: cot?.takeIf { it.tiene(codigo) && it.oficial > 0 }?.let { Divisas.porDolarCasa(codigo, it) } ?: 0.0

/** 💵 Pagando en efectivo: pesos por 1 unidad de la moneda de allá (dólares comprados acá al oficial y cambiados allá). 0 = falta un dato. */
internal fun pesosEfectivo(ctx: Context, codigo: String, cot: Divisas.Cotizaciones?): Double {
    val oficial = cot?.oficial ?: 0.0
    if (oficial <= 0) return 0.0
    if (codigo == "USD") return oficial
    val alla = porDolarAlla(ctx, codigo, cot)
    return if (alla > 0) oficial / alla else 0.0
}

/** "3.500,50" o "1450" o "1,53": miles con punto solo si hay coma o más de 2 cifras después del punto. */
internal fun aDecimalPesos(t: String): Double = if (t.contains(',') || Regex("""\.\d{3}(\D|$)""").containsMatchIn(t)) aNumero(t) else aDecimal(t)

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

