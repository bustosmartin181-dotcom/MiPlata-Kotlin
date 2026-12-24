package com.miplata.vacaciones

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien

/* 🧱 Las piezas con las que se arman todas las pantallas de Mis vacaciones (las de las maquetas aprobadas):
   la tarjeta, el título de sección, los renglones, los mosaicos del panel, los botones y el atardecer de arriba. */

/** Los colores del atardecer (la tarjeta grande del panel y el ícono). */
val ATARDECER = Brush.linearGradient(
    0f to Color(0xFFFF9A3C), 0.45f to Color(0xFFFF5E62), 0.75f to Color(0xFFC2409A), 1f to Color(0xFF6A3FD1),
    start = Offset(0f, 0f), end = Offset(900f, 1300f))

/** Una caja: esquinas redondeadas, borde finito y (en claro) una sombra muy suave. */
@Composable
fun Caja(modifier: Modifier = Modifier, fondo: Brush? = null, relleno: Dp = 14.dp, alTocar: (() -> Unit)? = null,
         contenido: @Composable ColumnScope.() -> Unit) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(20.dp)
    Column(modifier.fillMaxWidth().clip(forma)
        .then(if (fondo != null) Modifier.background(fondo) else Modifier.background(k.tarjeta))
        .border(1.dp, k.linea, forma)
        .then(if (alTocar != null) Modifier.clickable(onClick = alTocar) else Modifier)
        .padding(relleno), verticalArrangement = Arrangement.spacedBy(8.dp), content = contenido)
}

/** El título chiquito en mayúsculas de cada caja ("EL CAMINO", "QUIÉN PONE"…). */
@Composable
fun Etiqueta(t: String, modifier: Modifier = Modifier, ayuda: String? = null) {
    val k = LocalColores.current
    if (ayuda == null) { Text(t.uppercase(), modifier, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = k.suave); return }
    var abierta by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Row(modifier.clip(RoundedCornerShape(8.dp)).clickable { abierta = true }, verticalAlignment = Alignment.CenterVertically) {
        Text(t.uppercase(), Modifier.weight(1f, fill = false), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = k.suave)
        Spacer(Modifier.width(6.dp))
        Ayudita()
    }
    if (abierta) VentanaAyuda(t, ayuda) { abierta = false }
}

/** ⓘ El circulito que avisa "tocame y te explico". */
@Composable
fun Ayudita() {
    val k = LocalColores.current
    Box(Modifier.size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(k.verde.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center) {
        Text("i", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = k.verde)
    }
}

/** Una explicación corta, con su título. */
class Ayuda(val titulo: String, val texto: String)

/** ⓘ para poner al lado de un título, cómoda para el dedo: abre la explicación. */
@Composable
fun BotonAyuda(a: Ayuda) {
    var abierta by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Box(Modifier.clip(RoundedCornerShape(50)).clickable { abierta = true }.padding(8.dp)) { Ayudita() }
    if (abierta) VentanaAyuda(a.titulo, a.texto) { abierta = false }
}

/** La ventanita aclaratoria: qué es ese dato y de dónde sale la cuenta. */
@Composable
fun VentanaAyuda(titulo: String, texto: String, alCerrar: () -> Unit) {
    val k = LocalColores.current
    androidx.compose.material3.AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        icon = { Text("💡", fontSize = 26.sp) },
        title = { Text(titulo.replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = { Text(texto, fontSize = 15.sp, lineHeight = 21.sp, color = k.texto) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = alCerrar) { Text("Entendido", fontWeight = FontWeight.Bold) } })
}

/** Un renglón: a la izquierda qué es (y abajo, chiquito, de dónde sale), a la derecha cuánto. */
@Composable
fun Fila(titulo: String, monto: String, detalle: String? = null, colorMonto: Color = LocalColores.current.texto,
         grande: Boolean = false, linea: Boolean = true, izquierda: (@Composable () -> Unit)? = null,
         /** Un renglón chiquito debajo del monto (ej. lo mismo en pesos chilenos). */
         montoAbajo: String? = null,
         /** Con esto, el título lleva una ⓘ que abre la explicación. */
         ayuda: Ayuda? = null,
         /** Con esto, el renglón lleva una ✕ al final para sacarlo. */
         alQuitar: (() -> Unit)? = null, alTocar: (() -> Unit)? = null) {
    val k = LocalColores.current
    Column {
        Row(Modifier.fillMaxWidth().then(if (alTocar != null) Modifier.clickable(onClick = alTocar) else Modifier).padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (izquierda != null) { izquierda(); Spacer(Modifier.width(10.dp)) }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(titulo, Modifier.weight(1f, fill = false), fontSize = 15.sp, color = k.texto, fontWeight = if (grande) FontWeight.Bold else FontWeight.Normal)
                    if (ayuda != null) BotonAyuda(ayuda)
                }
                detalle?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp) }
            }
            Spacer(Modifier.width(10.dp))
            if (montoAbajo == null) Text(monto, fontSize = if (grande) 18.sp else 15.5.sp, fontWeight = FontWeight.Bold, color = colorMonto)
            else Column(horizontalAlignment = Alignment.End) {
                Text(monto, fontSize = if (grande) 18.sp else 15.5.sp, fontWeight = FontWeight.Bold, color = colorMonto)
                Text(montoAbajo, fontSize = if (grande) 13.5.sp else 12.5.sp, color = k.suave, fontWeight = FontWeight.SemiBold)
            }
            if (alQuitar != null) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(k.campo).clickable(onClick = alQuitar),
                    contentAlignment = Alignment.Center) { Text("✕", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = k.suave) }
            }
        }
        if (linea) Box(Modifier.fillMaxWidth().height(1.dp).background(k.linea))
    }
}

/** La cabecera de cada parte: ← para volver al panel, el título y una línea que explica. */
@Composable
fun Cabecera(titulo: String, sub: String? = null, alVolver: (() -> Unit)? = null, derecha: @Composable (() -> Unit)? = null) {
    val k = LocalColores.current
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (alVolver != null) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(k.campo).clickable(onClick = alVolver),
                contentAlignment = Alignment.Center) { Text("←", fontSize = 20.sp, color = k.texto, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
            sub?.let { Text(it, fontSize = 13.sp, color = k.suave) }
        }
        derecha?.invoke()
    }
}

/** Botón ancho y tranquilo (fondo de tarjeta). */
@Composable
fun BotonSuave(texto: String, modifier: Modifier = Modifier.fillMaxWidth(), habilitado: Boolean = true, cargando: Boolean = false, alTocar: () -> Unit) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(14.dp)
    Row(modifier.clip(forma).background(k.tarjeta).border(1.dp, k.linea, forma)
        .clickable(enabled = habilitado && !cargando, onClick = alTocar).padding(vertical = 12.dp, horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (cargando) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
        Text(texto, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, textAlign = TextAlign.Center,
            color = if (habilitado) k.texto else k.suave)
    }
}

/** Botón principal: coral lleno. */
@Composable
fun BotonFuerte(texto: String, modifier: Modifier = Modifier.fillMaxWidth(), habilitado: Boolean = true, cargando: Boolean = false, alTocar: () -> Unit) {
    val k = LocalColores.current
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(if (habilitado) k.verde else k.campo)
        .clickable(enabled = habilitado && !cargando, onClick = alTocar).padding(vertical = 14.dp, horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (cargando) { CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
        Text(texto, fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, color = if (habilitado) k.sobreVerde else k.suave)
    }
}

/** Botón punteado para sumar algo ("＋ Sumar otro aporte", "📋 Pegar otro link"…). */
@Composable
fun BotonPunteado(texto: String, modifier: Modifier = Modifier.fillMaxWidth(), alTocar: () -> Unit) {
    val k = LocalColores.current
    Box(modifier.clip(RoundedCornerShape(14.dp)).drawBehind {
        drawRoundRect(k.suave.copy(alpha = 0.55f), style = Stroke(width = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()))
    }.clickable(onClick = alTocar).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = k.suave)
    }
}

/** El botón verde de WhatsApp. */
@Composable
fun BotonWhatsApp(texto: String = "📤 Mandar por WhatsApp", habilitado: Boolean = true, alTocar: () -> Unit) {
    val k = LocalColores.current
    val verde = k.bien
    val forma = RoundedCornerShape(16.dp)
    Box(Modifier.fillMaxWidth().clip(forma).background(verde.copy(alpha = if (k.oscuro) 0.14f else 0.12f))
        .border(1.dp, verde.copy(alpha = 0.45f), forma).clickable(enabled = habilitado, onClick = alTocar).padding(vertical = 14.dp),
        contentAlignment = Alignment.Center) {
        Text(texto, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = if (habilitado) verde else k.suave)
    }
}

/** Una pastillita ("✓", "✓ Lo más barato: efectivo"). */
@Composable
fun Pastilla(texto: String, color: Color = LocalColores.current.bien) {
    Text(texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp))
}

/** La barra de progreso verde (el fondo contra el total). Se llena con una animación. */
@Composable
fun Barra(fraccion: Float, color: Color = LocalColores.current.bien) {
    val k = LocalColores.current
    val f by animateFloatAsState(fraccion.coerceIn(0f, 1f), tween(700), label = "barra")
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp)).background(k.linea)) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(6.dp))
            .background(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.7f)))))
    }
}

/** Un mosaico del panel: ícono en su cuadradito de color, nombre, el monto grande y una línea. */
@Composable
fun Mosaico(icono: String, colorIcono: Color, titulo: String, monto: String, detalle: String, modifier: Modifier = Modifier,
            colorMonto: Color = LocalColores.current.texto, listo: Boolean = false, alTocar: () -> Unit) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(20.dp)
    Box(modifier.clip(forma).background(k.tarjeta).border(1.dp, k.linea, forma).clickable(onClick = alTocar).padding(13.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(colorIcono.copy(alpha = if (k.oscuro) 0.22f else 0.16f)),
                contentAlignment = Alignment.Center) { Text(icono, fontSize = 20.sp) }
            Spacer(Modifier.height(6.dp))
            Text(titulo, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = k.texto)
            Text(monto, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = colorMonto, maxLines = 1)
            Text(detalle, fontSize = 12.5.sp, color = k.suave, maxLines = 2, lineHeight = 16.sp)
        }
        if (listo) Box(Modifier.align(Alignment.TopEnd)) { Pastilla("✓") }
    }
}

/** Una opción para elegir entre varias (la guía de gastos, Claro/Oscuro/Auto…). */
@Composable
fun Opcion(icono: String, nombre: String, detalle: String?, elegida: Boolean, modifier: Modifier = Modifier, renglones: Int = 1, alTocar: () -> Unit) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(16.dp)
    Column(modifier.clip(forma)
        .background(if (elegida) Brush.verticalGradient(listOf(k.verde.copy(alpha = 0.18f), k.campo)) else Brush.verticalGradient(listOf(k.campo, k.campo)))
        .border(2.dp, if (elegida) k.verde else Color.Transparent, forma)
        .clickable(onClick = alTocar).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (icono.isNotBlank()) Text(icono, fontSize = 22.sp)
        Text(nombre, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp, color = k.texto, maxLines = renglones, textAlign = TextAlign.Center)
        detalle?.let { Text(it, fontSize = 11.5.sp, color = k.suave, textAlign = TextAlign.Center, lineHeight = 14.sp) }
    }
}

/** Los tramos del camino, como en la maqueta: un puntito coral por lugar unidos por una línea de puntos. */
@Composable
fun Tramos(puntos: List<Pair<String, String>>) {
    val k = LocalColores.current
    Column {
        puntos.forEachIndexed { i, (lugar, detalle) ->
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(22.dp).fillMaxHeight()) {
                    Canvas(Modifier.fillMaxSize()) {
                        val cx = 7.dp.toPx(); val cy = 10.dp.toPx()
                        if (i < puntos.lastIndex) drawLine(k.suave.copy(alpha = 0.5f), Offset(cx, cy + 8.dp.toPx()), Offset(cx, size.height),
                            strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                        drawCircle(k.verde.copy(alpha = 0.22f), radius = 10.dp.toPx(), center = Offset(cx, cy))
                        drawCircle(k.verde, radius = 6.dp.toPx(), center = Offset(cx, cy))
                    }
                }
                Column(Modifier.padding(start = 6.dp, bottom = if (i < puntos.lastIndex) 14.dp else 0.dp)) {
                    Text(lugar, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = k.texto)
                    if (detalle.isNotBlank()) Text(detalle, fontSize = 12.5.sp, color = k.suave)
                }
            }
        }
    }
}

/** El atardecer de la tarjeta grande: sol arriba a la derecha y dos olas abajo. Va detrás del contenido. */
fun Modifier.atardecer(): Modifier = this.background(ATARDECER).drawBehind {
    val r = size.minDimension * 0.2f
    val c = Offset(size.width - r * 1.45f, r * 1.45f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE7A3), Color(0xFFFFC15C), Color(0x00FFC15C)), center = c, radius = r * 1.25f), r * 1.25f, c)
    drawOval(Color.White.copy(alpha = 0.16f), Offset(-size.width * 0.2f, size.height - 34.dp.toPx()), Size(size.width * 0.85f, 70.dp.toPx()))
    drawOval(Color.White.copy(alpha = 0.11f), Offset(size.width * 0.35f, size.height - 26.dp.toPx()), Size(size.width * 0.9f, 70.dp.toPx()))
}

/** El círculo con la inicial de quien pone plata. */
@Composable
fun Inicial(nombre: String, color: Color) {
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(color), contentAlignment = Alignment.Center) {
        Text(nombre.trim().take(1).uppercase().ifBlank { "?" }, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
    }
}

/* ---------------- 👫 Viajar de a dos ---------------- */

/** El color de cada persona del viaje: siempre el mismo para el mismo nombre (azul, violeta, verde, rosa…). */
fun colorDe(nombre: String): Color {
    val colores = listOf(Color(0xFF3B7BE0), Color(0xFFA24BE0), Color(0xFF12A366), Color(0xFFE8487E), Color(0xFFFF7A45), Color(0xFF0E9AA7))
    return colores[Math.floorMod(nombre.trim().lowercase().hashCode(), colores.size)]
}

/** La carita de quien tildó o anotó algo: un circulito de color con su inicial ("M", "Ma"). */
@Composable
fun Carita(nombre: String, todos: Collection<String>, tamano: Dp = 24.dp) {
    Box(Modifier.size(tamano).clip(RoundedCornerShape(50)).background(colorDe(nombre)), contentAlignment = Alignment.Center) {
        Text(com.miplata.kotlin.nucleo.ViajeCompartido.iniciales(nombre, todos + nombre), color = Color.White,
            fontWeight = FontWeight.ExtraBold, fontSize = (tamano.value * 0.42f).sp, maxLines = 1)
    }
}

/** La carita para poner a la izquierda de un renglón (null si no viajan de a dos o no se sabe quién fue). */
fun caritaDe(quien: String, s: Sincro?): (@Composable () -> Unit)? =
    if (s == null || quien.isBlank()) null else { { Carita(quien, s.gente) } }

/** El cartelito de arriba cuando el viaje está compartido: verde "Al día con Mariela" o naranja "Sin señal, 2 esperando". */
@Composable
fun CartelCompartido(s: Sincro) {
    val k = LocalColores.current
    val esperando = s.pendientes.size
    val ahora = System.currentTimeMillis()
    val hace = ((ahora - s.ultimoCambio) / 60_000).toInt()
    val cuando = when {
        s.ultimoCambio <= 0L -> ""
        hace < 1 -> " · último cambio recién"
        hace < 60 -> " · último cambio hace $hace min"
        hace < 60 * 24 -> " · último cambio hace ${hace / 60} h"
        else -> ""
    }
    val (fondo, borde, color) = if (s.sinSenal || esperando > 0) Triple(Color(0xFFFFF4E0), Color(0xFFFFD79A), Color(0xFF8A5A00))
        else Triple(Color(0xFFE6F7EF), Color(0xFFA6E3C6), Color(0xFF0D7A4C))
    val forma = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(forma).background(fondo).border(1.dp, borde, forma).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(if (s.sinSenal) "📴" else if (esperando > 0) "⏳" else "🟢", fontSize = 15.sp)
        Spacer(Modifier.width(8.dp))
        val quien = s.conQuienes.ifBlank { "" }
        Text(when {
            s.sinSenal && esperando > 0 -> "Sin señal. ${if (esperando == 1) "1 cambio esperando" else "$esperando cambios esperando"}: se mandan solos cuando vuelva."
            s.sinSenal -> "Sin señal. Lo que anotes se manda solo cuando vuelva."
            esperando > 0 -> "Mandando ${if (esperando == 1) "1 cambio" else "$esperando cambios"}…"
            quien.isBlank() -> "Compartido · todavía no se sumó nadie"
            else -> "Al día $quien$cuando"
        }, fontSize = 13.5.sp, color = color, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
    }
}
