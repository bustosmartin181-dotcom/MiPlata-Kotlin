package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Fechas
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/* 🧱 Las piezas básicas de Mis vacaciones: colores, montos y campos.
   Son las mismas que usa Mi plata (así las pantallas del viaje se ven y funcionan igual), pero más simples:
   un solo estilo, oscuro o claro según el teléfono. */

data class Colores(
    val fondo: Color, val tarjeta: Color, val texto: Color, val suave: Color, val linea: Color,
    val verde: Color, val sobreVerde: Color, val verdeClaro: Color, val naranja: Color, val rojo: Color,
    val oscuro: Boolean = false,
    /** Fondo de la barra de abajo, de los botones chicos y de los campos dentro de una tarjeta. */
    val barra: Color = tarjeta, val campo: Color = fondo,
)

/* 🎨 Los colores de Mis vacaciones (los de las maquetas aprobadas). "verde" es el color principal
   (el nombre viene de Mi plata): acá es el coral del atardecer. El verde de verdad es [bien]. */
fun colores(oscuro: Boolean): Colores = if (oscuro) Colores(
    fondo = Color(0xFF10141D), tarjeta = Color(0xFF171C28), texto = Color(0xFFE8ECF4), suave = Color(0xFF8D97AB), linea = Color(0xFF242B3B),
    verde = Color(0xFFFF7A59), sobreVerde = Color.White, verdeClaro = Color(0xFF3A2230), naranja = Color(0xFFFFC35C), rojo = Color(0xFFFF6F91),
    oscuro = true, barra = Color(0xFF0D1118), campo = Color(0xFF1D2332))
else Colores(
    fondo = Color(0xFFF7F8FB), tarjeta = Color.White, texto = Color(0xFF1B2230), suave = Color(0xFF6B7486), linea = Color(0xFFE3E7EE),
    verde = Color(0xFFE8563A), sobreVerde = Color.White, verdeClaro = Color(0xFFFFE8DF), naranja = Color(0xFFB4670E), rojo = Color(0xFFD6336C),
    barra = Color.White, campo = Color(0xFFEEF1F6))

val LocalColores = staticCompositionLocalOf { colores(true) }

/** Verde de verdad (para "te alcanza" / "sobra"): el color principal acá es coral. */
val Colores.bien: Color get() = if (oscuro) Color(0xFF45DC95) else Color(0xFF139A57)

/** Cómo se ve la app: claro, oscuro o como el teléfono (se elige en Ajustes). */
enum class ModoPantalla(val icono: String, val nombre: String) { CLARO("☀️", "Claro"), OSCURO("🌙", "Oscuro"), AUTO("📱", "Auto") }

@Composable
fun TemaVacaciones(modo: ModoPantalla = ModoPantalla.AUTO, contenido: @Composable () -> Unit) {
    val sistema = isSystemInDarkTheme()
    val c = colores(when (modo) { ModoPantalla.CLARO -> false; ModoPantalla.OSCURO -> true; ModoPantalla.AUTO -> sistema })
    val base = if (c.oscuro) darkColorScheme() else lightColorScheme()
    val esquema = base.copy(primary = c.verde, onPrimary = c.sobreVerde, background = c.fondo, onBackground = c.texto,
        surface = c.tarjeta, onSurface = c.texto, surfaceContainerLow = c.tarjeta, surfaceContainer = c.tarjeta,
        surfaceContainerHigh = c.tarjeta, surfaceContainerHighest = c.campo, secondaryContainer = c.verdeClaro,
        onSecondaryContainer = c.texto, onSurfaceVariant = c.suave, outline = c.suave, outlineVariant = c.linea, error = c.rojo)
    CompositionLocalProvider(LocalColores provides c) { MaterialTheme(colorScheme = esquema, content = contenido) }
}

/* ---------- Montos ---------- */

private val simbolos = DecimalFormatSymbols(Locale("es", "AR")).apply { groupingSeparator = '.'; decimalSeparator = ',' }
private val sinCentavos = DecimalFormat("#,##0", simbolos)
private val conCentavos = DecimalFormat("#,##0.00", simbolos)

/** $20.859 (redondeado). */
fun pesos(n: Double): String = (if (n.roundToLong() < 0) "-" else "") + "$" + sinCentavos.format(abs(n.roundToLong()))
/** $20.859,07 */
fun pesosCentavos(n: Double): String = (if (n < 0) "-" else "") + "$" + conCentavos.format(abs(n))

/** Lee un monto escrito a mano: "3.500,50" -> 3500.5. */
fun aNumero(t: String): Double =
    t.replace(".", "").replace(",", ".").filter { it.isDigit() || it == '.' || it == '-' }.toDoubleOrNull() ?: 0.0

/** Texto de un monto para un campo: 1500 -> "1500", 1500.5 -> "1500,5", 0 -> "". */
fun textoMonto(n: Double): String = if (n == 0.0) "" else if (n % 1.0 == 0.0) n.toLong().toString() else n.toString().replace('.', ',')

/** En Mi plata se pueden ocultar los montos; acá siempre se ven (se deja para que las pantallas copiadas compilen igual). */
object Privacidad { const val oculto = false }

fun dinero(n: Double): String = pesos(n)
fun dineroCentavos(n: Double): String = pesosCentavos(n)

/* ---------- Campos y tarjetas ---------- */

@Composable
fun CampoMonto(valor: String, alCambiar: (String) -> Unit, etiqueta: String, modifier: Modifier = Modifier.fillMaxWidth(), prefijo: String = "$") {
    OutlinedTextField(valor, { alCambiar(it.filter { c -> c.isDigit() || c == ',' || c == '.' }) }, modifier,
        label = { Text(etiqueta) }, prefix = { Text(prefijo) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

@Composable
fun Interruptor(texto: String, valor: Boolean, alCambiar: (Boolean) -> Unit, detalle: String? = null) {
    val k = LocalColores.current
    Row(Modifier.fillMaxWidth().clickable { alCambiar(!valor) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(texto, color = k.texto)
            detalle?.let { Text(it, fontSize = 12.sp, color = k.suave) }
        }
        Switch(valor, alCambiar)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoFecha(etiqueta: String, iso: String, alCambiar: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    var abierto by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { abierto = true }, modifier) {
        Text("$etiqueta: ${if (iso.length >= 10) Fechas.diaYMes(iso) + "/" + iso.take(4) else "elegir"}")
    }
    if (abierto) {
        val inicial = runCatching { LocalDate.parse(iso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        val estado = rememberDatePickerState(initialSelectedDateMillis = inicial)
        DatePickerDialog(onDismissRequest = { abierto = false },
            confirmButton = { TextButton(onClick = {
                estado.selectedDateMillis?.let { alCambiar(Fechas.iso(it / 86_400_000L)) }; abierto = false }) { Text("Listo") } },
            dismissButton = { TextButton(onClick = { abierto = false }) { Text("Cancelar") } }) {
            DatePicker(estado)
        }
    }
}

/** Tarjeta base: esquinas redondeadas y un borde finito. */
@Composable
fun Tarjeta(modifier: Modifier = Modifier, color: Color = LocalColores.current.tarjeta, contenido: @Composable ColumnScope.() -> Unit) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(22.dp)
    Column(modifier.fillMaxWidth().clip(forma).background(color).border(1.dp, k.linea, forma).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = contenido)
}

@Composable
fun Titulo(t: String) = Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = LocalColores.current.texto, lineHeight = 24.sp)

@Composable
fun Renglon(izq: String, der: String, colorDer: Color = LocalColores.current.texto, negrita: Boolean = true) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(izq, color = LocalColores.current.suave, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(der, color = colorDer, fontSize = 15.sp, fontWeight = if (negrita) FontWeight.SemiBold else FontWeight.Normal)
    }
}
