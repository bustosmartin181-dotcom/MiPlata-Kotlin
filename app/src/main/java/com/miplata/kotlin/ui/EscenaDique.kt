package com.miplata.kotlin.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Dique

/* 🌊 Los dibujos y las piezas de "El dique": el agua que se junta es el ahorro, lo que baja por la acequia es lo del día. */

/** Los colores del dique: montaña de día, o de noche si la app está en oscuro. */
class Aguas(val noche: Boolean) {
    private fun c(dia: Long, oscuro: Long) = Color(if (noche) oscuro else dia)
    val tinta = c(0xFF12303A, 0xFFEAF4F2)
    val papel = c(0xFFFFF8EA, 0xFF12303A)
    val sub = c(0xFF4D646B, 0xFFA9C0C4)
    val raya = c(0xFFDDD0B4, 0xFF2B4650)
    val arena = c(0xFFEFE2C6, 0xFF1D4450)
    val cieloAlto = c(0xFF8FD6DD, 0xFF0A1F27)
    val cieloMedio = c(0xFFD9F0E4, 0xFF123B46)
    val cieloBajo = c(0xFFFBEECB, 0xFF1F5560)
    val agua = Color(0xFF0B6D86)
    val hondo = Color(0xFF08495C)
    val claro = Color(0xFF7FD3DF)
    val sol = Color(0xFFFFD24A)
    val ladrillo = c(0xFFB8442A, 0xFFFF9A7D)
    /** Texto sobre el agua y sobre el sol (no cambian de noche). */
    val sobreAgua = Color.White
    val espuma = Color(0xFFDEF3F5)
    val oscura = Color(0xFF12303A)
}

@Composable
fun aguas(): Aguas { val n = LocalColores.current.oscuro; return remember(n) { Aguas(n) } }

@Composable
fun Letra(t: String, tam: TextUnit, color: Color, modifier: Modifier = Modifier, peso: FontWeight = FontWeight.Normal, renglones: Int = Int.MAX_VALUE, centro: Boolean = false) =
    Text(t, modifier, color = color, fontSize = tam, fontFamily = Outfit, fontWeight = peso, lineHeight = tam * 1.22f, maxLines = renglones,
        overflow = TextOverflow.Ellipsis, textAlign = if (centro) TextAlign.Center else null)

/** Un texto de un renglón que se achica lo justo para entrar entero (un monto nunca se corta). */
@Composable
fun LetraJusta(t: String, tam: TextUnit, color: Color, modifier: Modifier = Modifier, peso: FontWeight = FontWeight.Normal, centro: Boolean = false) = BoxWithConstraints(modifier) {
    val m = rememberTextMeasurer(); val lugar = constraints.maxWidth; val base = androidx.compose.material3.LocalTextStyle.current
    val parte = remember(t, tam, lugar, peso, androidx.compose.ui.platform.LocalDensity.current) {
        val w = m.measure(t, base.merge(TextStyle(fontFamily = Outfit, fontWeight = peso, fontSize = tam, letterSpacing = 0.sp)), softWrap = false, maxLines = 1).size.width
        if (w > lugar && lugar > 0) lugar.toFloat() / w * 0.97f else 1f }
    Text(t, if (centro) Modifier.fillMaxWidth() else Modifier, color = color, fontSize = tam * parte, letterSpacing = 0.sp, fontFamily = Outfit, fontWeight = peso,
        lineHeight = tam * 1.22f, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = if (centro) TextAlign.Center else null)
}

/** Un papel crema de lado a lado, con su título. */
@Composable
fun Papel(titulo: String?, detalle: String? = null, contenido: @Composable ColumnScope.() -> Unit = {}) {
    val a = aguas()
    Column(Modifier.fillMaxWidth().background(a.agua).padding(top = 7.dp).background(a.papel).padding(horizontal = 18.dp, vertical = 22.dp)) {
        if (titulo != null) Letra(titulo, 24.sp, a.tinta, Modifier.padding(bottom = if (detalle == null) 8.dp else 4.dp), FontWeight.ExtraBold)
        if (detalle != null) Letra(detalle, 16.sp, a.sub, Modifier.padding(bottom = 10.dp))
        contenido()
    }
}

/** Renglón con raya de puntos arriba: a la izquierda qué es, a la derecha cuánto. */
@Composable
fun Linea(titulo: String, detalle: String? = null, derecha: String = "", colorDerecha: Color? = null, alTocar: (() -> Unit)? = null) {
    val a = aguas()
    Column(Modifier.fillMaxWidth().then(if (alTocar != null) Modifier.clickable(role = Role.Button, onClick = alTocar) else Modifier)) {
        Raya()
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Letra(titulo, 16.sp, a.tinta, peso = FontWeight.SemiBold)
                if (!detalle.isNullOrEmpty()) Letra(detalle, 14.sp, a.sub)
            }
            if (derecha.isNotEmpty()) Letra(derecha, 17.sp, colorDerecha ?: a.tinta, peso = FontWeight.ExtraBold, renglones = 1)
        }
    }
}

@Composable
fun Raya() {
    val c = aguas().raya
    Canvas(Modifier.fillMaxWidth().height(1.5.dp)) {
        drawLine(c, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
    }
}

enum class Tono { TINTA, SOL, ARENA }

@Composable
fun BotonDique(texto: String, tono: Tono = Tono.TINTA, modifier: Modifier = Modifier.fillMaxWidth(), prendido: Boolean = true, alTocar: () -> Unit) {
    val a = aguas()
    val fondo = when (tono) { Tono.TINTA -> if (a.noche) a.claro else a.oscura; Tono.SOL -> a.sol; Tono.ARENA -> a.arena }
    val letra = when (tono) { Tono.TINTA -> if (a.noche) a.oscura else Color.White; Tono.SOL -> a.oscura; Tono.ARENA -> a.tinta }
    Box(modifier.heightIn(min = 54.dp).clip(RoundedCornerShape(16.dp)).background(fondo.copy(alpha = if (prendido) 1f else 0.45f))
        .clickable(enabled = prendido, role = Role.Button, onClick = alTocar).padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Letra(texto, 16.sp, letra, peso = FontWeight.ExtraBold, centro = true)
    }
}

/** Dos o tres opciones una al lado de la otra. */
@Composable
fun Opciones(textos: List<String>, elegida: Int, modifier: Modifier = Modifier, alElegir: (Int) -> Unit) {
    val a = aguas()
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        textos.forEachIndexed { i, t ->
            val si = i == elegida
            Box(Modifier.weight(1f).heightIn(min = 50.dp).clip(RoundedCornerShape(14.dp)).background(if (si) (if (a.noche) a.claro else a.oscura) else a.arena)
                .clickable(role = Role.RadioButton) { alElegir(i) }.padding(6.dp), contentAlignment = Alignment.Center) {
                Letra(t, 15.sp, if (si) (if (a.noche) a.oscura else Color.White) else a.tinta, peso = FontWeight.ExtraBold, centro = true)
            }
        }
    }
}

/** La barra de la acequia o de un rubro: [parte] de 0 a 1. */
@Composable
fun BarraAgua(parte: Float, fondo: Color, color: Color, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(parte.coerceIn(0f, 1f), tween(700), label = "barra")
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(fondo, cornerRadius = r)
        if (p > 0f) drawRoundRect(color, size = Size(maxOf(size.height, size.width * p), size.height), cornerRadius = r)
    }
}

private val trazos = HashMap<String, Path>()
private fun DrawScope.t(d: String, c: Color, alpha: Float = 1f) = drawPath(trazos.getOrPut(d) { PathParser().parsePathString(d).toPath() }, c, alpha)
private fun DrawScope.texto(m: TextMeasurer, t: String, x: Float, y: Float, tam: Float, c: Color, peso: FontWeight = FontWeight.SemiBold, derecha: Boolean = false, centro: Boolean = false) {
    /* adentro del dibujo 1 unidad = 1 px ya agrandado: la letra no depende del tamaño de letra del teléfono */
    val r = m.measure(t, TextStyle(fontFamily = Outfit, fontWeight = peso, fontSize = (tam / (density * fontScale)).sp, color = c), softWrap = false, maxLines = 1)
    drawText(r, topLeft = Offset(if (derecha) x - r.size.width else if (centro) x - r.size.width / 2f else x, y - r.firstBaseline))
}

/** El dique lleno hasta [lleno] (0 a 1), con [marcas] (altura → letra) y el agua que baja por la acequia ([acequia], 0 a 1). */
@Composable
fun EscenaDique(lleno: Float, marcas: List<Pair<Float, String>>, acequia: Float, descripcion: String, modifier: Modifier = Modifier) {
    val a = aguas(); val m = rememberTextMeasurer()
    var listo by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { listo = true }
    val f by animateFloatAsState(if (listo) lleno.coerceIn(0f, 1f) else 0f, tween(1300), label = "dique")
    Canvas(modifier.fillMaxWidth().aspectRatio(400f / 350f).semantics { contentDescription = descripcion }) {
        val e = size.width / 400f
        withTransform({ scale(e, e, Offset.Zero); translate(0f, -50f) }) {
            val n = a.noche
            fun c(dia: Long, noche: Long) = Color(if (n) noche else dia)
            drawCircle(c(0xFFFFE07A, 0xFFF3F0DC), if (n) 18f else 27f, Offset(330f, 92f))
            if (n) listOf(40f to 70f, 96f to 58f, 190f to 74f, 246f to 62f, 290f to 128f, 372f to 66f, 380f to 130f).forEach { (x, y) -> drawCircle(Color(0xFFF3F0DC), 1.6f, Offset(x, y)) }
            t("M-5 190L48 104 78 136 128 62 176 128 206 104 262 168 312 128 405 206V400H-5z", c(0xFFB9C9CF, 0xFF3B5A66))
            t("M128 62l-26 39 12 -4 8 11 9 -12 10 12 7 -9 9 5zM48 104l-17 28 10 -3 7 7 8 -8 9 5z", c(0xFFFFFFFF, 0xFFC9DADD))
            t("M128 62L176 128 206 104 262 168 262 400H150L160 200z", c(0xFF93A9B2, 0xFF2B4752), 0.55f)
            t("M-5 232C40 214 62 236 104 226S190 214 260 236L405 224V400H-5z", c(0xFFA8674C, 0xFF5B3A2E))
            t("M-5 270C50 250 90 268 130 262S220 262 262 272V400H-5z", c(0xFF8D5039, 0xFF4A2C22))
            /* el agua */
            val y0 = 392f; fun alto(v: Float) = y0 - 210f * v
            val y = alto(f)
            clipPath(Path().apply { addRect(androidx.compose.ui.geometry.Rect(-5f, 150f, 262f, 400f)) }) {
                if (f > 0.004f) {
                    val ola = Path().apply { moveTo(-5f, y); for (i in 0 until 8) relativeQuadraticBezierTo(17f, if (i % 2 == 0) -5f else 5f, 34f, 0f); lineTo(267f, 402f); lineTo(-5f, 402f); close() }
                    drawPath(ola, a.agua)
                    val h = minOf(398f, y + 46f)
                    drawPath(Path().apply { moveTo(-5f, h); cubicTo(70f, h - 6f, 150f, minOf(399f, h + 20f), 262f, minOf(398f, h + 4f)); lineTo(262f, 402f); lineTo(-5f, 402f); close() }, a.hondo, 0.7f)
                }
            }
            /* el muro */
            t("M244 168H276L284 250 318 400H244z", c(0xFFF1E6D0, 0xFFB9AE96)); t("M264 168H276L284 250 318 400H290L268 250z", c(0xFFC9B898, 0xFF8C826D))
            drawRoundRect(c(0xFFFFF8EA, 0xFFD8CDB3), Offset(238f, 160f), Size(44f, 11f), CornerRadius(2f))
            marcas.forEach { (v, l) ->
                drawLine(a.oscura, Offset(244f, alto(v)), Offset(253f, alto(v)), 2f)
                texto(m, l, 238f, alto(v) + 5f, 14f, if (v <= f + 0.01f) Color.White else c(0xFF12303A, 0xFFEAF4F2), derecha = true)
            }
            /* la acequia y los álamos */
            t("M306 352C340 346 372 350 405 344V402H316z", c(0xFF6F8F3C, 0xFF3F5A2A))
            listOf(338f to 74f, 360f to 92f, 384f to 80f).forEach { (x, h) -> alamo(x, h, n) }
            val g = 5f + 17f * acequia.coerceIn(0f, 1f)
            drawPath(Path().apply { moveTo(300f, 388f - g); cubicTo(330f, 384f - g, 360f, 390f - g, 405f, 386f - g); lineTo(405f, 402f); lineTo(300f, 402f); close() }, a.agua)
            drawRect(a.oscura, Offset(290f, 383f - g), Size(17f, g + 19f))
            drawPath(Path().apply { moveTo(303f, 386f - g); relativeCubicTo(12f, 2f, 15f, 8f, 17f, 16f); relativeLineTo(-17f, 0f); close() }, a.claro)
        }
    }
}

private fun DrawScope.alamo(x: Float, h: Float, noche: Boolean) {
    drawLine(Color(0xFF5C4630), Offset(x, 372f), Offset(x, 372f - h), 3f)
    fun hoja(media: Boolean) = Path().apply {
        moveTo(x, 366f - h)
        if (!media) { relativeCubicTo(-13f, 22f, -11f, h * .55f, -6f, h * .78f); relativeLineTo(12f, 0f); relativeCubicTo(5f, -h * .22f, 7f, -h * .5f, -6f, -h * .78f) }
        else { relativeCubicTo(8f, 24f, 9f, h * .5f, 6f, h * .78f); relativeLineTo(-6f, 0f) }
        close()
    }
    drawPath(hoja(false), Color(if (noche) 0xFF8A6A22 else 0xFFE0A92A)); drawPath(hoja(true), Color(if (noche) 0xFF6B4E18 else 0xFFB97F1C))
}

/** Una salida del río: nombre, monto y detalle. */
data class Salida(val nombre: String, val monto: Double, val detalle: String = "", val alTocar: (() -> Unit)? = null)

/** El cobro como un río: entra el sueldo y cada compuerta se lleva su parte, primero la del dique. */
@Composable
fun RioCobro(total: Double, salidas: List<Salida>, entrada: String) {
    val a = aguas()
    val crece = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 2f); val alto = 78.dp * crece; val cabeza = 54.dp * crece
    Box(Modifier.fillMaxWidth().semantics { contentDescription = "El sueldo se reparte: primero el dique, después lo demás" }) {
        Canvas(Modifier.matchParentSize()) {
            val x0 = 18.dp.toPx(); val ancho = size.width * 0.36f; val hf = alto.toPx(); val borde = x0 + size.width * 0.47f
            val porPeso = if (total > 0) ancho / total.toFloat() else 0f
            val cola = 26.dp.toPx(); val dp = 1.dp.toPx()
            var w = ancho; var y = cabeza.toPx()
            drawRect(a.agua, Offset(x0, 0f), Size(w, y + 1))
            salidas.forEachIndexed { i, s ->
                val e = maxOf(3 * dp, (s.monto * porPeso).toFloat()).coerceAtMost(hf - 30 * dp); val w2 = maxOf(3 * dp, w - (s.monto * porPeso).toFloat())
                val p = x0 + w; val q = x0 + w2
                drawRect(a.agua, Offset(x0, y - 1), Size(w2, hf + 2))
                drawPath(Path().apply { moveTo(p, y); cubicTo(p, y + 14 * dp, p + 6 * dp, y + 18 * dp, borde, y + 18 * dp); lineTo(borde, y + 18 * dp + e)
                    cubicTo(q + 6 * dp, y + 18 * dp + e, q, y + 14 * dp + e, q, y); close() }, if (i == 0) a.hondo else a.agua)
                drawRoundRect(if (i == 0) a.sol else Color(0xFFB8442A), Offset(borde - 4 * dp, y + 9 * dp), Size(8 * dp, e + 18 * dp), CornerRadius(2 * dp))
                y += hf; w = w2
            }
            drawPath(Path().apply { moveTo(x0, y - 1); lineTo(x0 + w, y - 1); cubicTo(x0 + w, y + cola * .6f, x0 + w + 36 * dp, y + cola * .7f, size.width, y + cola * .8f)
                lineTo(size.width, y + cola + 1); lineTo(0f, y + cola + 1); lineTo(0f, y + cola * .8f); cubicTo(x0 * .8f, y + cola * .7f, x0, y + cola * .5f, x0, y - 1); close() }, a.agua)
        }
        BoxWithConstraints { val w = maxWidth
            Column(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(start = 18.dp).width(w * 0.36f).height(cabeza), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    LetraJusta(entrada, 13.sp, Color.White); LetraJusta(dinero(total), 18.sp, Color.White, peso = FontWeight.ExtraBold)
                }
                salidas.forEach { s ->
                    Column(Modifier.fillMaxWidth().height(alto).then(if (s.alTocar != null) Modifier.clickable(onClick = s.alTocar) else Modifier)
                        .padding(start = w * 0.47f + 32.dp, end = 10.dp, top = 6.dp)) {
                        LetraJusta(s.nombre, 15.sp, a.tinta, peso = FontWeight.SemiBold)
                        LetraJusta(dinero(s.monto), 20.sp, a.tinta, peso = FontWeight.ExtraBold)
                        if (s.detalle.isNotEmpty()) LetraJusta(s.detalle, 13.sp, a.sub)
                    }
                }
                Spacer(Modifier.height(26.dp))
            }
        }
    }
}

/** El año: una columna de agua por mes. Se toca para ver cada uno. */
@Composable
fun EscenaAnio(meses: List<Dique.Mes>, meta: Double, elegido: Int, alElegir: (Int) -> Unit) {
    val a = aguas(); val m = rememberTextMeasurer()
    val tope = maxOf(meses.maxOf { it.total }, meta, 1.0) * 1.14
    val sube by animateFloatAsState(1f, tween(900), label = "anio")
    Canvas(Modifier.fillMaxWidth().aspectRatio(400f / 336f).clearAndSetSemantics { contentDescription = "El dique mes por mes" }
        .pointerInput(Unit) { detectTapGestures { o -> alElegir(((o.x / size.width * 400f - 8f) / 32f).toInt().coerceIn(0, 11)) } }) {
        val e = size.width / 400f
        withTransform({ scale(e, e, Offset.Zero) }) {
            fun y(v: Double) = (306.0 - 250.0 * (v / tope).coerceIn(0.0, 1.0) * sube).toFloat()
            meses.forEachIndexed { i, x ->
                val px = 8f + i * 32f; val py = y(x.total)
                val color = when (x.tipo) { Dique.Tipo.PASADO -> a.hondo; Dique.Tipo.AHORA -> a.hondo; else -> a.agua }
                drawPath(Path().apply { moveTo(px, py); relativeQuadraticBezierTo(7.5f, -4f, 15f, 0f); relativeQuadraticBezierTo(7.5f, 4f, 15f, 0f); lineTo(px + 30f, 336f); lineTo(px, 336f); close() }, color)
                if (i == elegido) drawRect(a.sol, Offset(px, 312f), Size(30f, 24f))
                texto(m, MES_CORTO[i], px + 15f, 329f, 13.5f, if (i == elegido) a.oscura else Color.White, centro = true)
            }
            if (meta > 0) {
                drawLine(Color(0xFFB8442A), Offset(0f, y(meta)), Offset(400f, y(meta)), 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f)))
                texto(m, dinero(meta), 12f, y(meta) - 9f, 15f, if (a.noche) a.ladrillo else Color(0xFF8F2F19), FontWeight.ExtraBold)
            }
            meses.indexOfFirst { it.libera != null }.takeIf { it >= 0 }?.let { i ->
                val px = 8f + i * 32f + 15f; val py = y(meses[i].total) - 30f; val izq = i >= 5
                texto(m, "Termina " + meses[i].libera!!.let { if (it.length > 20) it.take(19) + "…" else it }, if (izq) px - 14f else px + 14f, py + 5f, 14f, a.tinta, derecha = izq)
                drawPath(Path().apply { moveTo(if (izq) px - 10f else px + 10f, py); quadraticBezierTo(px, py + 2f, px, py + 22f) }, a.tinta, style = Stroke(2f))
            }
        }
    }
}
val MES_CORTO = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
