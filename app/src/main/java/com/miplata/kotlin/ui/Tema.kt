package com.miplata.kotlin.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.miplata.kotlin.R
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/* Colores de Mi plata. "verde" es el color principal (el nombre quedó de la primera versión):
   con otro tema puede ser azul, violeta, etc. */
data class Colores(
    val fondo: Color, val tarjeta: Color, val texto: Color, val suave: Color, val linea: Color,
    val verde: Color, val sobreVerde: Color, val verdeClaro: Color, val naranja: Color, val rojo: Color,
    val argentina: Boolean = false, val oscuro: Boolean = false,
)

/** Un color de tema: [principal claro, principal oscuro, suave claro, suave oscuro]. */
data class Paleta(val nombre: String, val claro: Color, val oscuro: Color, val suaveClaro: Color, val suaveOscuro: Color)

val PALETAS = linkedMapOf(
    "verde" to Paleta("Verde", Color(0xFF1E6B47), Color(0xFF5CC994), Color(0xFFE3F1E9), Color(0xFF1F3A2B)),
    "azul" to Paleta("Azul", Color(0xFF0B5CAD), Color(0xFF6FB2F7), Color(0xFFE1EDFA), Color(0xFF14304F)),
    "violeta" to Paleta("Violeta", Color(0xFF6D3FC0), Color(0xFFB794F6), Color(0xFFEDE5FA), Color(0xFF2E1F4D)),
    "naranja" to Paleta("Naranja", Color(0xFFB4530A), Color(0xFFFB9A4F), Color(0xFFFBEADB), Color(0xFF45260E)),
    "rojo" to Paleta("Rojo", Color(0xFFB42318), Color(0xFFF68A80), Color(0xFFFBE4E2), Color(0xFF4A1A16)),
    "rosa" to Paleta("Rosa", Color(0xFFB0306A), Color(0xFFF58AB8), Color(0xFFFBE4EE), Color(0xFF4A1A30)),
    "grafito" to Paleta("Grafito", Color(0xFF3A3F45), Color(0xFFC5CBD2), Color(0xFFE6E8EB), Color(0xFF2A2E33)),
    "argentina" to Paleta("Argentina", Color(0xFF2C77B8), Color(0xFF7DBDEB), Color(0xFFDCEBF8), Color(0xFF173A5C)),
)

fun colores(color: String, oscuro: Boolean): Colores {
    /* El dique va siempre con sus colores de montaña, sin importar el color elegido */
    if (Estilo.actual == "dique") return if (!oscuro) Colores(
        fondo = Color(0xFFE4F1EA), tarjeta = Color(0xFFFFF8EA), texto = Color(0xFF12303A), suave = Color(0xFF4D646B), linea = Color(0xFFDDD0B4),
        verde = Color(0xFF0B6D86), sobreVerde = Color.White, verdeClaro = Color(0xFFD5ECEF), naranja = Color(0xFF9A5A08), rojo = Color(0xFFB8442A))
    else Colores(
        fondo = Color(0xFF0A1F27), tarjeta = Color(0xFF12303A), texto = Color(0xFFEAF4F2), suave = Color(0xFFA9C0C4), linea = Color(0xFF2B4650),
        verde = Color(0xFF7FD3DF), sobreVerde = Color(0xFF08303C), verdeClaro = Color(0xFF1D4653), naranja = Color(0xFFF0A54A), rojo = Color(0xFFFF9A7D), oscuro = true)
    val p = PALETAS[color] ?: PALETAS["verde"]!!
    val arg = color == "argentina"
    /* Los grises de fondo, tarjeta, texto y líneas cambian con el estilo visual; el color principal es el elegido */
    data class Neutros(val fondo: Color, val fondoArg: Color, val tarjeta: Color, val tarjetaArg: Color, val texto: Color, val suave: Color, val linea: Color)
    val n = when (Estilo.actual) {
        "original" -> if (!oscuro) Neutros(Color(0xFFF3EFE8), Color(0xFFF4F8FC), Color.White, Color.White, Color(0xFF1F1D1A), Color(0xFF5E5850), Color(0xFFE6E0D6))
            else Neutros(Color(0xFF131512), Color(0xFF0E1A26), Color(0xFF1E211D), Color(0xFF172636), Color(0xFFF0EEE9), Color(0xFFB3ADA3), Color(0xFF2E322C))
        /* One UI: fondo cálido y tarjetas marfil (de la beta "One UI"); de noche, negro como Samsung */
        "oneui" -> if (!oscuro) Neutros(Color(0xFFF4F2EC), Color(0xFFF3F7FB), Color(0xFFFFFEFA), Color.White, Color(0xFF19251F), Color(0xFF536359), Color(0xFFE1E3DA))
            else Neutros(Color(0xFF050605), Color(0xFF0A1520), Color(0xFF1A1C1A), Color(0xFF162638), Color(0xFFF2F3F1), Color(0xFFA6ACA6), Color(0xFF2A2D2A))
        /* Neobanco (Google Stitch): claro gris azulado y tarjetas blancas; oscuro casi negro con tarjetas grafito */
        "neobanco" -> if (!oscuro) Neutros(Color(0xFFF8FAFC), Color(0xFFF3F7FB), Color.White, Color.White, Color(0xFF0F172A), Color(0xFF64748B), Color(0xFFE2E8F0))
            else Neutros(Color(0xFF0A0C10), Color(0xFF0A1520), Color(0xFF141820), Color(0xFF162638), Color(0xFFF1F3F7), Color(0xFF9CA3AF), Color(0xFF242B36))
        else -> if (!oscuro) Neutros(Color(0xFFF4F7F4), Color(0xFFF3F7FB), Color.White, Color.White, Color(0xFF18251D), Color(0xFF68766D), Color(0xFFE3EAE4))
            else Neutros(Color(0xFF101713), Color(0xFF0D1924), Color(0xFF19231D), Color(0xFF172635), Color(0xFFEDF5EF), Color(0xFFA7B5AA), Color(0xFF2B3930))
    }
    /* Neobanco va siempre en verde menta (es su identidad), sin importar el color elegido */
    val menta = Estilo.actual == "neobanco"
    if (menta) return if (!oscuro) Colores(
        fondo = n.fondo, tarjeta = n.tarjeta, texto = n.texto, suave = n.suave, linea = n.linea,
        verde = Color(0xFF00A368), sobreVerde = Color.White, verdeClaro = Color(0xFFE8FAF2), naranja = Color(0xFFB4670E), rojo = Color(0xFFBA1A1A))
    else Colores(
        fondo = n.fondo, tarjeta = n.tarjeta, texto = n.texto, suave = n.suave, linea = n.linea,
        verde = Color(0xFF00E599), sobreVerde = Color(0xFF003822), verdeClaro = Color(0xFF0F2E24), naranja = Color(0xFFF0A54A), rojo = Color(0xFFFF6B6B),
        oscuro = true)
    return if (!oscuro) Colores(
        fondo = if (arg) n.fondoArg else n.fondo, tarjeta = if (arg) n.tarjetaArg else n.tarjeta, texto = n.texto,
        suave = n.suave, linea = n.linea,
        verde = p.claro, sobreVerde = Color.White, verdeClaro = p.suaveClaro, naranja = Color(0xFFB4670E), rojo = Color(0xFFC0392B), argentina = arg)
    else Colores(
        fondo = if (arg) n.fondoArg else n.fondo, tarjeta = if (arg) n.tarjetaArg else n.tarjeta,
        texto = n.texto, suave = n.suave, linea = n.linea,
        verde = p.oscuro, sobreVerde = Color(0xFF101418), verdeClaro = p.suaveOscuro, naranja = Color(0xFFF0A54A), rojo = Color(0xFFFF7A6B),
        argentina = arg, oscuro = true)
}

val LocalColores = staticCompositionLocalOf { colores("verde", false) }

/** Plus Jakarta Sans, la letra del estilo Neobanco. Viene adentro del APK (anda sin internet). */
val Jakarta = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
    Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
)

/** Outfit, la letra de "El dique" (la misma de Mis vacaciones: son de la misma familia). */
val Outfit = FontFamily(Font(R.font.outfit_400, FontWeight.Normal), Font(R.font.outfit_600, FontWeight.SemiBold), Font(R.font.outfit_800, FontWeight.ExtraBold))

/** La letra de los montos grandes: con serifa en los estilos de siempre, Plus Jakarta Sans en Neobanco, Outfit en El dique. */
val Serif: FontFamily get() = when (Estilo.actual) { "neobanco" -> Jakarta; "dique" -> Outfit; else -> FontFamily.Serif }

/** Toda la letra de la app en una sola familia, con números del mismo ancho (los montos no "bailan"). */
private fun tipografiaDe(familia: FontFamily): Typography {
    val t = Typography()
    fun TextStyle.j() = copy(fontFamily = familia, fontFeatureSettings = "tnum")
    return Typography(
        displayLarge = t.displayLarge.j(), displayMedium = t.displayMedium.j(), displaySmall = t.displaySmall.j(),
        headlineLarge = t.headlineLarge.j(), headlineMedium = t.headlineMedium.j(), headlineSmall = t.headlineSmall.j(),
        titleLarge = t.titleLarge.j(), titleMedium = t.titleMedium.j(), titleSmall = t.titleSmall.j(),
        bodyLarge = t.bodyLarge.j(), bodyMedium = t.bodyMedium.j(), bodySmall = t.bodySmall.j(),
        labelLarge = t.labelLarge.j(), labelMedium = t.labelMedium.j(), labelSmall = t.labelSmall.j(),
    )
}

/** tema: "auto", "claro" u "oscuro". color: una clave de PALETAS. */
@Composable
fun TemaMiPlata(color: String = "verde", tema: String = "auto", contenido: @Composable () -> Unit) {
    val oscuro = when (tema) { "oscuro" -> true; "claro" -> false; else -> isSystemInDarkTheme() }
    val c = colores(color, oscuro)
    val esquema = if (oscuro)
        darkColorScheme(primary = c.verde, onPrimary = c.sobreVerde, background = c.fondo, surface = c.tarjeta, onSurface = c.texto,
            surfaceContainerLow = c.tarjeta, surfaceContainerHigh = c.tarjeta, surfaceContainerHighest = c.linea, secondaryContainer = c.verdeClaro,
            onSurfaceVariant = c.suave, outline = c.suave)
    else lightColorScheme(primary = c.verde, onPrimary = c.sobreVerde, background = c.fondo, surface = c.tarjeta, onSurface = c.texto,
            surfaceContainerLow = c.tarjeta, surfaceContainerHigh = c.tarjeta, surfaceContainerHighest = c.linea, secondaryContainer = c.verdeClaro,
            onSurfaceVariant = c.suave, outline = c.suave)
    val tipografia = when (Estilo.actual) { "neobanco" -> tipografiaDe(Jakarta); "dique" -> tipografiaDe(Outfit); else -> Typography() }
    CompositionLocalProvider(LocalColores provides c) { MaterialTheme(colorScheme = esquema, typography = tipografia, content = contenido) }
}

/** Fondo del tema Argentina: franjas celeste, blanca y celeste, con el Sol de Mayo, bien suaves. */
@Composable
fun FondoArgentina() {
    val k = LocalColores.current
    if (!k.argentina) return
    val celeste = if (k.oscuro) Color(0xFF1C3E5E) else Color(0xFFCFE4F6)
    val sol = Color(0xFFF6B40E).copy(alpha = if (k.oscuro) 0.22f else 0.30f)
    Canvas(Modifier.fillMaxSize()) {
        val franja = size.height / 3
        drawRect(celeste, Offset.Zero, Size(size.width, franja))
        drawRect(celeste, Offset(0f, franja * 2), Size(size.width, franja))
        val centro = Offset(size.width / 2, size.height / 2)
        val r = minOf(size.width, franja) * 0.16f
        for (i in 0 until 32) rotate(i * 360f / 32, centro) {
            val largo = if (i % 2 == 0) r * 1.9f else r * 1.55f
            drawLine(sol, Offset(centro.x, centro.y - r * 1.05f), Offset(centro.x, centro.y - largo), strokeWidth = if (i % 2 == 0) r * 0.16f else r * 0.09f)
        }
        drawCircle(sol, r, centro)
    }
}

private val simbolos = DecimalFormatSymbols(Locale("es", "AR")).apply { groupingSeparator = '.'; decimalSeparator = ',' }
private val sinCentavos = DecimalFormat("#,##0", simbolos)
private val conCentavos = DecimalFormat("#,##0.00", simbolos)

/** $20.859 (redondeado, como la app original). */
fun pesos(n: Double): String = (if (n.roundToLong() < 0) "-" else "") + "$" + sinCentavos.format(abs(n.roundToLong()))
/** $20.859,07 */
fun pesosCentavos(n: Double): String = (if (n < 0) "-" else "") + "$" + conCentavos.format(abs(n))

/** Lee un monto escrito a mano: "3.500,50" -> 3500.5 (igual que la app original). */
fun aNumero(t: String): Double =
    t.replace(".", "").replace(",", ".").filter { it.isDigit() || it == '.' || it == '-' }.toDoubleOrNull() ?: 0.0
