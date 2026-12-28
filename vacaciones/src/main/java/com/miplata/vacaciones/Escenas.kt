package com.miplata.vacaciones

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.colores

/* 🎨 Cada pantalla es una escena dibujada, con el mismo estilo que el inicio: un color de fondo propio, un dibujo
   y hojas de papel encima con los datos. Acá están los colores, las piezas para dibujar y los botones fijos de abajo. */

internal val TINTA = Color(0xFF13283A)
internal val MAR = Color(0xFF0A4A5A)
internal val HONDO = Color(0xFF073643)
internal val SOL = Color(0xFFFFCF5C)
internal val CORAL = Color(0xFFD8432F)
internal val PAPEL = Color(0xFFFFFAF0)
internal val ARENA = Color(0xFFF0E4CA)
internal val GRIS = Color(0xFF51636E)
internal val VERDE = Color(0xFF0A7550)
internal val ESPUMA = Color(0xFFCFE9EE)
internal val RAYA = Color(0xFFDCCFB4)

/** El fondo de una pantalla. [arriba] = el color detrás de la hora y la batería; [tinta] = el de las letras sobre el fondo. */
class Escena(val fondo: Color, val tinta: Color, val arriba: Color = fondo, val iconosOscuros: Boolean = tinta == TINTA,
             /** Si tiene, el cielo de arriba se va aclarando hasta este color y termina donde empieza el dibujo. */
             val horizonte: Color? = null)

/** Cuánto lugar dejan libre los botones fijos de abajo. */
val ALTO_MUELLE = 104.dp
/** El margen de los costados de cada pantalla. */
val MARGEN = 12.dp

val ESCENA_INICIO = Escena(MAR, TINTA, CIELO)
val ESCENA_CAMBIO = Escena(Color(0xFF0C5B50), Color.White)
val ESCENA_AJUSTES = Escena(HONDO, Color.White)

fun escenaDe(p: Parte): Escena = when (p) {
    Parte.PANEL, Parte.TODO -> Escena(MAR, Color.White)
    Parte.RUTA, Parte.CAMINO -> Escena(Color(0xFFF3C98A), TINTA)
    Parte.CARGA, Parte.DONDE -> Escena(Color(0xFF1A1C2C), Color.White, Color(0xFF3B2A57), horizonte = Color(0xFFA84A58))
    Parte.PASEOS -> Escena(Color(0xFF17697B), Color.White)
    Parte.PLATA -> Escena(Color(0xFFEC8263), TINTA)
    Parte.GASTOS -> Escena(Color(0xFFF5B63F), TINTA)
    Parte.DOCUMENTOS -> Escena(Color(0xFF7A2436), Color.White)
    Parte.LISTA -> Escena(Color(0xFFF2997A), TINTA)
    Parte.ALOJAMIENTO -> Escena(Color(0xFF152848), Color.White)
    Parte.PRECIOS, Parte.ZONAS, Parte.CUENTAS -> Escena(Color(0xFF8FC7B4), TINTA)
    Parte.DESTINO -> Escena(HONDO, Color.White)
}

/** El color de las letras que van directo sobre la escena (no sobre una hoja). */
val LocalSobre = compositionLocalOf { TINTA }
/** El deslizamiento de la pantalla: la ruta lo usa para seguir al autito mientras mide. */
val LocalDesliza = compositionLocalOf<ScrollState?> { null }

/** Hasta dónde llega el cielo de la escena (px desde arriba de todo): lo dice el dibujo que lo corta. */
val LocalHorizonte = compositionLocalOf<androidx.compose.runtime.MutableFloatState?> { null }

/** Un texto suelto sobre el fondo de la escena. */
@Composable
fun Suelto(texto: String, modifier: Modifier = Modifier, grande: Boolean = false) =
    Text(texto, modifier.padding(horizontal = 6.dp), color = LocalSobre.current, fontSize = if (grande) 18.sp else 14.5.sp,
        lineHeight = if (grande) 23.sp else 19.sp, fontWeight = if (grande) FontWeight.SemiBold else FontWeight.Normal)

/** Lo de adentro va sobre el amarillo del sol (lo que hay que hacer ahora), igual de día y en modo oscuro. */
@Composable
fun SobreSol(contenido: @Composable () -> Unit) {
    val c = colores(false).copy(tarjeta = SOL, campo = PAPEL, suave = Color(0xFF4A4630), linea = Color(0xFFD9A93A), rojo = Color(0xFF9E1F14), naranja = Color(0xFF7A3B00))
    CompositionLocalProvider(LocalColores provides c, content = contenido)
}

/** Que un dibujo llegue hasta los bordes del teléfono, aunque la pantalla tenga margen. */
fun Modifier.aSangre(): Modifier = layout { medible, limites ->
    val m = MARGEN.roundToPx()
    val p = medible.measure(limites.offset(horizontal = 2 * m).copy(minWidth = limites.maxWidth + 2 * m))
    layout(limites.maxWidth, p.height) { p.place(-m, 0) }
}

/* ---------- Dibujar ---------- */

private val trazos = HashMap<String, Path>()
private fun trazo(d: String) = trazos.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** Un dibujo hecho con trazos, en las medidas de la maqueta. */
class Dibujo(val s: DrawScope) {
    fun f(d: String, color: Color, alpha: Float = 1f) = s.drawPath(trazo(d), color, alpha)
    fun l(d: String, color: Color, ancho: Float, redondo: Boolean = false, guion: FloatArray? = null, alpha: Float = 1f) =
        s.drawPath(trazo(d), color, alpha, Stroke(ancho, cap = if (redondo) StrokeCap.Round else StrokeCap.Butt, pathEffect = guion?.let { PathEffect.dashPathEffect(it) }))
    fun c(x: Float, y: Float, r: Float, color: Color, alpha: Float = 1f) = s.drawCircle(color, r, Offset(x, y), alpha)
    fun aro(x: Float, y: Float, r: Float, color: Color, ancho: Float) = s.drawCircle(color, r, Offset(x, y), style = Stroke(ancho))
    fun caja(x: Float, y: Float, w: Float, h: Float, color: Color) = s.drawRect(color, Offset(x, y), Size(w, h))
    fun en(x: Float, y: Float, k: Float = 1f, giro: Float = 0f, dibujo: Dibujo.() -> Unit) = s.withTransform({
        translate(x, y); if (giro != 0f) rotate(giro, Offset.Zero); if (k != 1f) scale(k, k, Offset.Zero) }) { Dibujo(this).dibujo() }

    fun palmera(x: Float, y: Float, k: Float = 1f) = en(x, y, k) {
        l("M0 0Q5 -34 -1 -64", Color(0xFF7B4A2D), 6f)
        listOf("M-1 -64Q-30 -80 -42 -56Q-22 -68 -1 -64", "M-1 -64Q28 -82 42 -58Q22 -68 -1 -64", "M-1 -64Q-24 -96 -40 -84Q-18 -82 -1 -64", "M-1 -64Q20 -98 36 -88Q16 -84 -1 -64").forEach { f(it, Color(0xFF0F6B52)) }
    }
    fun auto(x: Float, y: Float, k: Float = 1f) = en(x, y, k) {
        s.drawOval(TINTA, Offset(-25f, 9f), Size(50f, 8f), alpha = 0.25f)
        f("M-24 8q-2 -12 7 -13l6 -10q2 -3 6 -3h10q5 0 7 4l5 9q9 1 8 13z", CORAL)
        f("M-9 -6l4 -7q1 -2 3 -2h2v9zM3 -6v-9h2q3 0 4 2l4 7z", ESPUMA)
        listOf(-13f, 13f).forEach { c(it, 9f, 6f, TINTA); c(it, 9f, 2.4f, PAPEL) }
    }
    fun cerro(x: Float, y: Float, w: Float, h: Float, color: Color, sombra: Color) = en(x, y) {
        fun t(vararg p: Pair<Float, Float>) = Path().apply { p.forEachIndexed { i, (a, b) -> if (i == 0) moveTo(a * w, -b * h) else lineTo(a * w, -b * h) }; close() }
        s.drawPath(t(-1f to 0f, -.4f to .62f, 0f to 1f, .45f to .55f, 1f to 0f), color)
        s.drawPath(t(0f to 1f, .45f to .55f, 1f to 0f, .1f to 0f, -.05f to .5f), sombra)
        s.drawPath(t(-.29f to .73f, 0f to 1f, .3f to .7f, .17f to .73f, .07f to .62f, -.05f to .72f, -.14f to .66f), Color.White)
    }
    fun alamo(x: Float, y: Float, h: Float = 70f) = en(x, y) {
        s.drawLine(Color(0xFF7B4A2D), Offset(0f, 0f), Offset(0f, -20f), 4f)
        fun copa(medio: Boolean) = Path().apply { moveTo(0f, -h); quadraticBezierTo(13f, -h * .65f, 9f, -h * .28f)
            if (medio) { quadraticBezierTo(5f, -h * .28f + 5f, 0f, -h * .28f + 5f) } else { quadraticBezierTo(0f, -h * .28f + 9f, -9f, -h * .28f); quadraticBezierTo(-13f, -h * .65f, 0f, -h) }; close() }
        s.drawPath(copa(false), Color(0xFF4D8A4C)); s.drawPath(copa(true), Color(0xFF397341))
    }
}

/** Dónde se apoya el dibujo si la caja no tiene la misma forma. */
enum class Encaje { ENTERO, LLENAR, ESTIRAR }

/** Un dibujo de [w] × [h] que se acomoda al tamaño de la caja. LLENAR lo recorta y lo apoya abajo. */
@Composable
fun Lienzo(w: Float, h: Float, modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(w / h), encaje: Encaje = Encaje.ENTERO, dibujo: Dibujo.() -> Unit) = Canvas(modifier) {
    val ex = size.width / w; val ey = size.height / h
    if (encaje == Encaje.ESTIRAR) withTransform({ scale(ex, ey, Offset.Zero) }) { Dibujo(this).dibujo() }
    else {
        val e = if (encaje == Encaje.LLENAR) maxOf(ex, ey) else minOf(ex, ey)
        clipRect { withTransform({ translate((size.width - w * e) / 2, size.height - h * e); scale(e, e, Offset.Zero) }) { Dibujo(this).dibujo() } }
    }
}

/* ---------- Piezas ---------- */

/** Un número grande con su aclaración abajo. */
@Composable
fun NumeroGrande(numero: String, abajo: String, modifier: Modifier = Modifier, color: Color = LocalSobre.current, derecha: Boolean = false) =
    Column(modifier, horizontalAlignment = if (derecha) Alignment.End else Alignment.Start) {
        Text(numero, fontSize = 32.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1, softWrap = false)
        Text(abajo, fontSize = 15.sp, lineHeight = 18.sp, color = color)
    }

/** Un renglón que se toca y lleva a otra cosa. */
@Composable
fun Toque(icono: String, titulo: String, detalle: String = "", derecha: String = "›", linea: Boolean = true, alTocar: () -> Unit) {
    val k = LocalColores.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = alTocar).heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icono, Modifier.width(32.dp), fontSize = 23.sp, textAlign = TextAlign.Center); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(titulo, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = k.texto)
                if (detalle.isNotEmpty()) Text(detalle, fontSize = 14.sp, lineHeight = 17.sp, color = k.suave)
            }
            Spacer(Modifier.width(8.dp)); Text(derecha, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
        }
        if (linea) Rayita()
    }
}

/** La línea cortada entre renglones, como la de un ticket. */
@Composable
fun Rayita(color: Color = LocalColores.current.linea) {
    Canvas(Modifier.fillMaxWidth().height(1.5.dp)) {
        drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
    }
}

/** Un botón de color entero, para usar sobre la escena. */
@Composable
fun BotonEscena(texto: String, fondo: Color, letra: Color, modifier: Modifier = Modifier.fillMaxWidth(), habilitado: Boolean = true, alTocar: () -> Unit) =
    Box(modifier.clip(RoundedCornerShape(19.dp)).background(fondo).clickable(enabled = habilitado, onClick = alTocar).heightIn(min = 54.dp).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(texto, color = letra, fontSize = 16.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }

/** Donde el lugar es fijo (botones de abajo, días, carteles de la ruta), la letra grande del teléfono crece solo hasta acá, para que no se corte. */
@Composable
fun LetraTope(tope: Float = 1.1f, contenido: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, minOf(d.fontScale, tope)), content = contenido)
}

/** Los botones fijos de abajo, iguales en todas las pantallas. */
@Composable
fun Muelle(modifier: Modifier, actual: Parte?, enCambio: Boolean, alCambio: () -> Unit, alVolver: () -> Unit, alAnotar: () -> Unit, alNafta: (() -> Unit)?, alMas: () -> Unit) = LetraTope(1.05f) {
    @Composable fun RowScope.Boton(icono: String, nombre: String, on: Boolean, tocar: () -> Unit) =
        Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) SOL else Color.Transparent).clickable(onClick = tocar).heightIn(min = 56.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(icono, fontSize = 22.sp, lineHeight = 26.sp); Text(nombre, color = TINTA, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    Row(modifier.navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(PAPEL)
        .border(1.dp, RAYA, RoundedCornerShape(26.dp)).padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Boton("💱", "Cambio", enCambio, alCambio)
        Boton("🏠", "Volver", false, alVolver)
        Box(Modifier.weight(1.5f).clip(RoundedCornerShape(20.dp)).background(CORAL).clickable(onClick = alAnotar).heightIn(min = 60.dp), contentAlignment = Alignment.Center) {
            Text("＋ Gasto", color = Color.White, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        if (alNafta != null) Boton("⛽", "Nafta", actual == Parte.CARGA || actual == Parte.DONDE, alNafta)
        Boton("☰", "Más", actual == Parte.TODO, alMas)
    }
}

