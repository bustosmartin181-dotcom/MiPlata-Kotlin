package com.miplata.vacaciones

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.miplata.kotlin.nucleo.DiaPorDia
import com.miplata.kotlin.nucleo.EnElCamino
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda

/* 🏔️ El inicio: la plata del viaje como una cordillera que baja hasta el mar. Cada cumbre es un día, con los dólares
   que quedan esa noche; se toca un día o un gasto y se abre su ventanita. La cuenta es nucleo/DiaPorDia, y la página
   de Mariela dibuja lo mismo (herramientas/web-viaje/inicio.js). */

val CIELO = Color(0xFFFFB469)
private val TINTA = Color(0xFF13283A)
private val MAR = Color(0xFF0A4A5A)
private val SOL = Color(0xFFFFCF5C)
private val CORAL = Color(0xFFD8432F)
private val PAPEL = Color(0xFFFFFAF0)
private val ARENA = Color(0xFFF0E4CA)
private val GRIS = Color(0xFF51636E)
private val VERDE = Color(0xFF0A7550)
private val ESPUMA = Color(0xFFCFE9EE)
private val RAYA = Color(0xFFDCCFB4)

private sealed interface Ventana {
    data class DeCosa(val fecha: String, val tipo: String) : Ventana
    data class DeReal(val dia: DiaPorDia.Dia) : Ventana
    data class DeSello(val sello: DiaPorDia.Sello) : Ventana
    data object Sobra : Ventana
    data object Mas : Ventana
}

private fun usd(n: Long) = "US$\u00A0$n"

@Composable
fun PantallaInicio(v: Vacaciones, plan: DiaPorDia.Plan, plata: LaPlata, sellos: List<DiaPorDia.Sello>, hechas: Set<String>, hoy: String,
                   ir: (Parte) -> Unit, alAnotar: () -> Unit, alCambio: () -> Unit, alAjustes: () -> Unit, alVolverAlojamiento: () -> Unit,
                   alVolverListo: (Boolean) -> Unit, sacados: Set<String> = emptySet(), alSacar: (Set<String>) -> Unit = {}, arriba: @Composable () -> Unit = {}) {
    val deHoy = plan.dias.indexOfFirst { it.cuando == DiaPorDia.Cuando.HOY }
    val termino = plan.dias.all { it.cuando == DiaPorDia.Cuando.PASO }
    var elegido by rememberSaveable(hoy, v.fechaIda) { mutableIntStateOf(if (termino) plan.dias.lastIndex else deHoy.coerceAtLeast(0)) }
    var ventana by remember { mutableStateOf<Ventana?>(null) }
    val i = elegido.coerceIn(plan.dias.indices)
    val d = plan.dias[i]
    val saldos = listOf(plan.enDolares(plan.arranca)) + plan.dias.map { plan.enDolares(it.queda) }
    fun m(n: Double) = "CLP " + montoMoneda(n, plan.moneda).filter { it.isDigit() || it == '.' }

    CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = OUTFIT, color = TINTA, fontSize = 16.sp)) {
        Box(Modifier.fillMaxSize().background(MAR)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 104.dp)) {
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(CIELO, Color(0xFFFFD99B), Color(0xFFFFECCB))))) {
                    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp)) {
                        arriba()
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { ir(Parte.DESTINO) }.padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Mi viaje a ${Ruta.corto(v.destino).substringBefore(',')}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            val faltan = v.diasHasta(hoy)
                            Text(when { deHoy >= 0 -> "Hoy, ${Fechas.nombreDia(Fechas.dia(hoy)).lowercase()}"; termino -> "Ya volvieron"; faltan == 1 -> "¡Mañana salen!"; else -> "Faltan $faltan días" }, fontWeight = FontWeight.SemiBold)
                        }
                        Text(titular(plan, deHoy >= 0, termino), Modifier.padding(top = 6.dp, bottom = 6.dp).widthIn(max = 350.dp), fontSize = 43.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp)
                        if (plan.alcanza) Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { ventana = Ventana.Sobra }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (termino) "Volvieron con" else "🛟 Para imprevistos", fontSize = 18.sp)
                            Text(usd(plan.enDolares(plan.sobra)), Modifier.padding(horizontal = 8.dp).clip(CircleShape).background(TINTA).padding(horizontal = 13.dp, vertical = 5.dp), color = SOL, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            if (!termino) Text("ver", maxLines = 1, softWrap = false, fontSize = 15.sp, textDecoration = TextDecoration.Underline)
                        }
                    }
                    Cordillera(saldos, i) { elegido = it }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                    plan.dias.forEachIndexed { j, x ->
                        val on = j == i
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) SOL else Color.Transparent).clickable { elegido = j }.heightIn(min = 56.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            val f = Fechas.dia(x.fecha)
                            Text(Fechas.nombreDia(f).take(3).replaceFirstChar { it.uppercase() }, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) TINTA else ESPUMA)
                            Text("${x.fecha.takeLast(2).toInt()}", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = if (on) TINTA else ESPUMA)
                            Text(if (x.playas.isNotEmpty()) "🏖️" else "", fontSize = 13.sp, lineHeight = 16.sp)
                        }
                    }
                }
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(PAPEL).padding(18.dp)) {
                    Text(d.titulo, Modifier.padding(bottom = 8.dp), fontSize = 25.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold)
                    if (d.cuando != DiaPorDia.Cuando.FALTA && (d.real > 0 || d.cuando == DiaPorDia.Cuando.PASO))
                        Renglon("🧾", if (d.cuando == DiaPorDia.Cuando.HOY) "Ya anotaron hoy" else "Lo que anotaron ese día", if (d.real > 0) m(d.real) else "Nada") { ventana = Ventana.DeReal(d) }
                    if (d.playas.isNotEmpty()) Playa(d.playas) { ventana = Ventana.DeCosa(d.fecha, "pas") }
                    d.moverse?.takeIf { d.cuando != DiaPorDia.Cuando.PASO }?.let { mv ->
                        val clave = com.miplata.kotlin.nucleo.Paseos.enAuto(d.fecha)
                        Text("¿Cómo van?", Modifier.padding(top = 4.dp, bottom = 6.dp), fontWeight = FontWeight.SemiBold)
                        Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Opcion("🚌 En micro\n${m(mv.micro)}", !mv.enAuto) { alSacar(sacados - clave) }
                            Opcion("🚗 En auto\n${m(mv.auto)}", mv.enAuto) { alSacar(sacados + clave) }
                        }
                    }
                    if (d.cuando != DiaPorDia.Cuando.PASO) d.cosas.forEach { c -> 
                        val saca = c.lineas.any { DiaPorDia.sePuedeSacar(c, it) }
                        Renglon(c.icono, c.nombre, if (c.monto > 0) m(c.monto) else if (c.sacadas.isEmpty()) "Gratis" else "Nada",
                            when { c.sacadas.size == 1 -> "sacaron: ${c.sacadas[0].nombre.lowercase()}"; c.sacadas.isNotEmpty() -> "sacaron ${c.sacadas.size} cosas"; c.tipo == "com" && saca -> "tocá para sacar algo"; else -> "" }) { ventana = Ventana.DeCosa(d.fecha, c.tipo) }
                    }
                    Row(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TINTA).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (i == plan.dias.lastIndex) (if (d.queda >= 0) "Llegan a casa con" else "Les faltan") else if (d.queda >= 0) "Esa noche les quedan" else "Ese día ya les faltan",
                            Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(usd(Math.abs(saldos[i + 1])), color = SOL, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) { CajaParaVolver(plata, hoy, corta = true, alListo = alVolverListo) }
                Text("Esto no sale de los dólares", Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp), color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                Text("Tocá un sello para ver el detalle.", Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp), color = ESPUMA)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    sellos.forEachIndexed { j, s ->
                        val color = if (s.falta) SOL else Color(0xFF8DF0C6)
                        Column(Modifier.size(118.dp).rotate(if (j % 2 == 0) -7f else 5f).clip(CircleShape).border(2.dp, color, CircleShape).padding(5.dp).border(1.dp, color, CircleShape)
                            .clickable { ventana = Ventana.DeSello(s) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(s.icono, fontSize = 25.sp, lineHeight = 29.sp)
                            Text(s.nombre, color = color, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                            Text(s.estado, color = color, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            Muelle(Modifier.align(Alignment.BottomCenter), alCambio, alVolverAlojamiento, alAnotar, if (v.enAuto) ({ ir(Parte.CARGA) }) else null) { ventana = Ventana.Mas }
        }
        when (val w = ventana) {
            null -> {}
            is Ventana.DeCosa -> plan.dias.firstOrNull { it.fecha == w.fecha }?.cosas?.firstOrNull { it.tipo == w.tipo }?.let { c ->
                VentanaCosa(c, w.fecha, plan, sacados, alSacar, ::m) { ventana = null } }
            is Ventana.DeReal -> Ventanita("Lo que anotaron ese día", null, { ventana = null }, "Ver los gastos" to { ventana = null; ir(Parte.GASTOS) }) {
                Linea("Gastaron", m(w.dia.real)); Linea("El plan era", m(w.dia.plan))
                val de = w.dia.plan - w.dia.real
                Linea(if (de >= 0) "Gastaron menos" else "Se pasaron", m(Math.abs(de)), grande = true, color = if (de >= 0) VERDE else CORAL)
            }
            Ventana.Sobra -> VentanaSobra(plan, sacados, alSacar, ::m) { ventana = null }
            is Ventana.DeSello -> VentanaSello(w.sello, v, plata, hechas, { ventana = null }) { ventana = null; ir(it) }
            Ventana.Mas -> Ventanita("Todo lo demás", null, { ventana = null }) {
                val paseos = com.miplata.kotlin.nucleo.Paseos.para(v.destino).isNotEmpty()
                listOfNotNull(Triple("📇", "Documentos", { ir(Parte.DOCUMENTOS) }), Triple("🛣️", if (v.enAuto) "Peajes y paradas" else "Plan y gastos", { ir(Parte.CAMINO) }),
                    if (paseos) Triple("🎡", "Paseos y guía", { ir(Parte.PASEOS) }) else null, Triple("🧳", "Lista para salir", { ir(Parte.LISTA) }),
                    Triple("💰", "La plata", { ir(Parte.PLATA) }), Triple("🧾", "Gastos anotados", { ir(Parte.GASTOS) }),
                    if (v.enAuto) Triple("🗺️", "Medir la ruta", { ir(Parte.RUTA) }) else null,
                    Triple("📋", "Cuentas y precios", { ir(Parte.CUENTAS) }), Triple("⚙️", "Ajustes", alAjustes)).chunked(2).forEach { fila ->
                    Row(Modifier.padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fila.forEach { (ic, n, tocar) ->
                            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(ARENA).clickable { ventana = null; tocar() }.padding(12.dp)) {
                                Text(ic, fontSize = 24.sp); Text(n, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
                            }
                        }
                        if (fila.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun titular(p: DiaPorDia.Plan, enViaje: Boolean, termino: Boolean) = when {
    !p.alcanza -> "Faltan ${usd(-p.enDolares(p.sobra))}"
    termino -> "La plata alcanzó para todo"
    enViaje -> "Van bien, la plata alcanza"
    else -> "Con ${usd(p.enDolares(p.arranca))} alcanza para todo"
}

/** La cordillera: una cumbre por noche (la primera, con lo que salen), que baja hasta el mar. */
@Composable
private fun Cordillera(saldos: List<Long>, elegido: Int, alElegir: (Int) -> Unit) {
    val mide = rememberTextMeasurer()
    val n = saldos.size
    Canvas(Modifier.fillMaxWidth().height(262.dp).semantics { contentDescription = "Dólares que quedan cada noche: " + saldos.joinToString(", ") }
        .pointerInput(n) { detectTapGestures { p -> alElegir((Math.round((p.x - 24.dp.toPx()) / ((size.width - 48.dp.toPx()) / (n - 1))) - 1).coerceIn(0, n - 2)) } }) {
        val u = size.width / 400f
        val base = size.height - 18.dp.toPx(); val alto = base - 74.dp.toPx()
        val techo = saldos.max().coerceAtLeast(1).toFloat()
        val paso = (size.width - 48.dp.toPx()) / (n - 1)
        fun x(i: Int) = 24.dp.toPx() + i * paso
        fun y(i: Int) = base - alto * (saldos[i].coerceAtLeast(0) / techo)
        val dp = 1.dp.toPx()
        drawCircle(Color(0xFFFFF3C9), 31 * dp, Offset(322 * u, 66 * dp))
        drawPath(Path().apply {
            moveTo(0f, 130 * dp)
            listOf(40 to 84, 78 to 118, 120 to 74, 170 to 132, 214 to 108, 262 to 158, 316 to 146, 372 to 196, 400 to 206).forEach { (a, b) -> lineTo(a * u, b * dp) }
            lineTo(size.width, size.height); lineTo(0f, size.height); close()
        }, Color(0xFFE9A878))
        drawPath(Path().apply {
            moveTo(0f, y(0) + 6 * dp)
            for (i in 0 until n) {
                lineTo(x(i), y(i))
                if (i < n - 1) { val s = y(i + 1); lineTo(x(i) + paso * .38f, maxOf(s, y(i)) + 9 * dp); lineTo(x(i) + paso * .58f, maxOf(s, y(i)) + 3 * dp); lineTo(x(i) + paso * .72f, maxOf(s, y(i)) + 10 * dp) }
            }
            lineTo(size.width, minOf(base, y(n - 1) + 12 * dp)); lineTo(size.width, size.height); lineTo(0f, size.height); close()
        }, Color(0xFF24566B))
        for (i in 0 until minOf(3, n)) if (saldos[i] > techo * .5f) drawPath(Path().apply {
            moveTo(x(i), y(i)); listOf((if (i == 0) -20 else -7) to 9, 6 to -1, 4 to 7, 5 to -6, 5 to 8, 3 to -7, 6 to 3).forEach { (a, b) -> relativeLineTo(a * dp, b * dp) }; close()
        }, Color.White)
        drawPath(Path().apply {
            moveTo(0f, base + 6 * dp); val o = size.width / 10
            for (i in 0 until 10) relativeQuadraticBezierTo(o / 2, (if (i % 2 == 0) -9 else 9) * dp, o, 0f)
            lineTo(size.width, size.height); lineTo(0f, size.height); close()
        }, MAR)
        for (i in 0 until n) {
            val on = i == elegido + 1; val c = Offset(x(i), y(i))
            if (on) drawLine(SOL, c, Offset(c.x, base + 6 * dp), 2 * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * dp, 4 * dp)))
            drawCircle(if (on) SOL else PAPEL, (if (on) 7f else 4.5f) * dp, c)
            drawCircle(TINTA, (if (on) 7f else 4.5f) * dp, c, style = Stroke(2 * dp))
            val t = mide.measure(if (i == 0 || on) "$" + saldos[i] else "${saldos[i]}", TextStyle(fontFamily = OUTFIT, fontWeight = FontWeight.ExtraBold, color = TINTA, fontSize = if (on) 19.sp else 14.sp))
            drawText(t, topLeft = Offset((c.x - t.size.width / 2f).coerceIn(2 * dp, size.width - t.size.width - 2 * dp), c.y - 11 * dp - t.size.height))
        }
    }
}

@Composable
private fun Renglon(icono: String, nombre: String, monto: String, sub: String = "", alTocar: () -> Unit) {
    Rayita()
    Row(Modifier.fillMaxWidth().clickable(onClick = alTocar).heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(icono, fontSize = 25.sp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(nombre, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
            if (sub.isNotEmpty()) Text(sub, color = GRIS, fontSize = 14.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(8.dp))
        Text(monto, fontWeight = FontWeight.ExtraBold, color = if (monto == "Gratis") VERDE else TINTA, maxLines = 1)
    }
}

/** 🏖️ A qué hora y a qué playa van ese día. */
@Composable
private fun Playa(l: List<DiaPorDia.Linea>, alTocar: () -> Unit) =
    Column(Modifier.padding(bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFFBFE6EA)).clickable(onClick = alTocar).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text("🏖️ Este día hay playa", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        l.forEach { Row(Modifier.padding(top = 5.dp)) { Text(it.hora, Modifier.widthIn(min = 56.dp).padding(end = 8.dp), fontWeight = FontWeight.ExtraBold); Text(it.nombre, Modifier.weight(1f), lineHeight = 19.sp) } }
    }

@Composable
private fun Rayita() = Canvas(Modifier.fillMaxWidth().height(1.5.dp)) {
    drawLine(RAYA, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
}

/** Los botones fijos de abajo. */
@Composable
private fun Muelle(modifier: Modifier, alCambio: () -> Unit, alVolver: () -> Unit, alAnotar: () -> Unit, alNafta: (() -> Unit)?, alMas: () -> Unit) {
    @Composable fun RowScope.Boton(icono: String, nombre: String, tocar: () -> Unit) =
        Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(onClick = tocar).heightIn(min = 56.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(icono, fontSize = 22.sp, lineHeight = 26.sp); Text(nombre, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    Row(modifier.navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(PAPEL)
        .border(1.dp, RAYA, RoundedCornerShape(26.dp)).padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Boton("💱", "Cambio", alCambio)
        Boton("🏠", "Volver", alVolver)
        Box(Modifier.weight(1.5f).clip(RoundedCornerShape(20.dp)).background(CORAL).clickable(onClick = alAnotar).heightIn(min = 60.dp), contentAlignment = Alignment.Center) {
            Text("＋ Gasto", color = Color.White, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        if (alNafta != null) Boton("⛽", "Nafta", alNafta)
        Boton("☰", "Más", alMas)
    }
}

/* ---------- Las ventanitas ---------- */

@Composable
private fun Ventanita(titulo: String, texto: String?, alCerrar: () -> Unit, boton: Pair<String, () -> Unit>? = null, contenido: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = alCerrar) {
        val escala = remember { Animatable(0.8f) }
        LaunchedEffect(Unit) { escala.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 600f)) }
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = OUTFIT, color = TINTA, fontSize = 16.sp)) {
            Column(Modifier.scale(escala.value).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(PAPEL).verticalScroll(rememberScrollState()).padding(20.dp)) {
                Text(titulo, fontSize = 24.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                if (texto != null) Text(texto, Modifier.padding(bottom = 8.dp), color = GRIS, lineHeight = 21.sp)
                contenido()
                if (boton != null) Text(boton.first, Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ARENA).clickable(onClick = boton.second).padding(15.dp),
                    fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Text("Listo", Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(TINTA).clickable(onClick = alCerrar).padding(15.dp),
                    color = Color.White, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Linea(nombre: String, monto: String, sub: String = "", grande: Boolean = false, color: Color = if (grande) VERDE else TINTA) {
    Rayita()
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(nombre, fontSize = if (grande) 20.sp else 16.sp, fontWeight = if (grande) FontWeight.ExtraBold else FontWeight.SemiBold, lineHeight = if (grande) 23.sp else 20.sp)
            if (sub.isNotEmpty()) Text(sub, color = GRIS, fontSize = 14.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Text(monto, fontSize = if (grande) 20.sp else 16.sp, fontWeight = FontWeight.ExtraBold, color = color)
    }
}

/** 🛟 A dónde va lo que sacan con la ✕: a imprevistos (de fábrica) o repartido en los días. */
@Composable
private fun AdondeVa(sacados: Set<String>, alSacar: (Set<String>) -> Unit) {
    if (!DiaPorDia.hayAlgoSacado(sacados)) return
    val reparte = DiaPorDia.REPARTIR in sacados
    Text("Lo que sacan con la ✕ va:", Modifier.padding(top = 12.dp, bottom = 6.dp), color = GRIS)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Opcion("🛟 A imprevistos", !reparte) { alSacar(sacados - DiaPorDia.REPARTIR) }
        Opcion("✨ A cada día", reparte) { alSacar(sacados + DiaPorDia.REPARTIR) }
    }
}

@Composable
private fun RowScope.Opcion(texto: String, on: Boolean, tocar: () -> Unit) =
    Text(texto, Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) TINTA else ARENA).clickable(onClick = tocar).heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 6.dp, vertical = 8.dp),
        color = if (on) SOL else TINTA, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)

/** Lo de ese día, con una ✕ en cada producto o paseo para sacar lo que no van a gastar. */
@Composable
private fun VentanaCosa(c: DiaPorDia.Cosa, fecha: String, plan: DiaPorDia.Plan, sacados: Set<String>, alSacar: (Set<String>) -> Unit, m: (Double) -> String, alCerrar: () -> Unit) {
    val suma = c.lineas.sumOf { it.monto.coerceAtLeast(0.0) }
    var abierta by remember { mutableStateOf<String?>(null) }
    val dia = "${Fechas.nombreDia(Fechas.dia(fecha)).lowercase()} ${fecha.takeLast(2).toInt()}"
    Ventanita(c.nombre, when (c.tipo) { "com" -> "El $dia, para los dos. Tocá la ✕ en lo que llevan de casa o no van a gastar."; "ida" -> "En efectivo. Van con margen, por si toca el horario más caro."; "vue" -> "No se toca hasta ese día."
        "pas" -> if (c.lineas.any { DiaPorDia.sePuedeSacar(c, it) }) "Para los dos. Tocá la ✕ en lo que no van a hacer." else "Para los dos."; "ext" -> "De lo que sacaron con la ✕."; else -> null }, alCerrar) {
        var grupo = ""
        c.lineas.forEach { l ->
            if (l.grupo != grupo) { grupo = l.grupo; Text(grupo, Modifier.padding(top = 12.dp, bottom = 4.dp), color = CORAL, fontWeight = FontWeight.ExtraBold) }
            if (!DiaPorDia.sePuedeSacar(c, l)) Linea("${l.icono} ${l.nombre}", if (l.monto > 0) m(l.monto) else if (l.monto < 0) "Comida" else "Gratis", l.sub)
            else {
                Rayita()
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text("${l.icono} ${l.nombre}", fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
                        if (l.sub.isNotEmpty()) Text(l.sub, color = GRIS, fontSize = 14.sp, lineHeight = 17.sp)
                    }
                    Text(m(l.monto), Modifier.padding(start = 8.dp), fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable { if (c.tipo == "com") abierta = if (abierta == l.nombre) null else l.nombre else alSacar(sacados + DiaPorDia.clave(fecha, c, l)) }
                        .semantics { contentDescription = "Sacar ${l.nombre}" }, contentAlignment = Alignment.Center) { Text("✕", color = CORAL, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold) }
                }
                if (abierta == l.nombre) Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Opcion("Solo el $dia", false) { abierta = null; alSacar(sacados + DiaPorDia.clave(fecha, c, l)) }
                    Opcion("Todos los días", true) { abierta = null; alSacar(sacados + DiaPorDia.clave(DiaPorDia.TODOS, c, l)) }
                }
            }
        }
        if (c.monto > 0) Linea(if (c.tipo == "pas" || Math.abs(suma - c.monto) < 1) "Total" else "Separamos", m(c.monto), if (Math.abs(suma - c.monto) < 1) "" else "redondeado para arriba", grande = true)
        if (c.sacadas.isNotEmpty()) {
            Text("Lo que sacaron", Modifier.padding(top = 12.dp, bottom = 4.dp), color = VERDE, fontWeight = FontWeight.ExtraBold)
            c.sacadas.forEach { l ->
                val todos = DiaPorDia.clave(DiaPorDia.TODOS, c, l)
                Rayita()
                Row(Modifier.fillMaxWidth().clickable { alSacar(sacados - todos - DiaPorDia.clave(fecha, c, l)) }.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text("${l.icono} ${l.nombre}", color = GRIS, textDecoration = TextDecoration.LineThrough, lineHeight = 19.sp)
                        Text(m(l.monto) + if (todos in sacados) ", todos los días" else ", solo este día", color = GRIS, fontSize = 14.sp, lineHeight = 17.sp)
                    }
                    Text("↩ Volver a poner", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            AdondeVa(sacados, alSacar)
            if (DiaPorDia.REPARTIR !in sacados && plan.alcanza) Linea("🛟 Para imprevistos", usd(plan.enDolares(plan.sobra)), grande = true)
        }
    }
}

/** ¿Y si por el dólar les dan menos? Se toca un precio y se ve cuánto sobra. */
@Composable
private fun VentanaSobra(p: DiaPorDia.Plan, sacados: Set<String>, alSacar: (Set<String>) -> Unit, m: (Double) -> String, alCerrar: () -> Unit) {
    val otros = DiaPorDia.cambiosParaProbar(p.porDolar)
    var r by remember { mutableDoubleStateOf(p.porDolar) }
    Ventanita("Para imprevistos", "Es lo que sobra después de pagar todo. Si no pasa nada, vuelven con esta plata.", alCerrar) {
        if (p.ahorro > 0) { Linea("Sobra del viaje", m(p.sobra - p.ahorro)); Linea("Lo que sacaron", "+ " + m(p.ahorro)) }
        Linea("Tienen", usd(p.enDolares(p.sobra)), m(p.sobra), grande = true)
        AdondeVa(sacados, alSacar)
        Text("¿Y si pagan menos por el dólar?", Modifier.padding(top = 14.dp, bottom = 8.dp), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            otros.forEachIndexed { i, x ->
                val on = x == r
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) TINTA else ARENA).clickable { r = x }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(m(x).removePrefix("CLP "), fontWeight = FontWeight.ExtraBold, color = if (on) SOL else TINTA)
                    Text(listOf("ahora", "si baja", "si baja más")[i], fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) SOL else TINTA)
                }
            }
        }
        val sobra = p.sobraA(r)
        Linea("Tienen", m(p.gastan + sobra)); Linea("Gastan en todo el viaje", m(p.gastan))
        Linea(if (sobra >= 0) "Les sobran" else "Les faltan", m(Math.abs(sobra)), "unos " + usd(Math.floor(Math.abs(sobra) / r + 1e-6).toLong()), grande = true, color = if (sobra >= 0) VERDE else CORAL)
        if (p.cambioMinimo > 0) Text("Alcanza mientras paguen ${m(p.cambioMinimo)} o más.", color = GRIS, lineHeight = 21.sp)
    }
}

@Composable
private fun VentanaSello(s: DiaPorDia.Sello, v: Vacaciones, plata: LaPlata, hechas: Set<String>, alCerrar: () -> Unit, ir: (Parte) -> Unit) = when (s.clave) {
    "aloj" -> Ventanita("Alojamiento", "${v.dias} noches, del ${Fechas.diaYMes(v.fechaIda)} al ${Fechas.diaYMes(v.fechaVuelta)}.", alCerrar, "Ver el alojamiento" to { ir(Parte.ALOJAMIENTO) }) {
        val mon = v.alojamiento?.let { a -> a.moneda.ifEmpty { if (a.extranjera) v.moneda else "ARS" } } ?: "ARS"
        Linea(if (v.alojPagado) "Ya pagado" else "Falta pagar", montoMoneda(v.alojTotal, mon), grande = true, color = if (v.alojPagado) VERDE else CORAL)
    }
    "tanque" -> Ventanita("Primer tanque", if (v.tanqueMariela) "Va con la tarjeta de Mariela. No toca los dólares ni los pesos: después se le devuelve." else "Sale de los pesos argentinos.", alCerrar, "Marcar que ya se cargó" to { ir(Parte.CAMINO) }) {
        val p = EnElCamino.paradas(v).firstOrNull { it.id == EnElCamino.SALIDA }
        if (p != null) Linea(if (s.falta) "Falta cargarlo" else "Ya cargado", dinero(p.monto), if (s.falta) "antes de salir, calculado" else "calculado", grande = true)
    }
    "pesos" -> Ventanita(s.nombre, "Nafta y peaje de acá. Sale de los pesos de la cuenta.", alCerrar, "Ver peajes y paradas" to { ir(Parte.CAMINO) }) {
        val faltan = EnElCamino.paradas(v).filter { it.moneda == "ARS" && it.id !in hechas && it.monto > 0 && !(v.tanqueMariela && it.id == EnElCamino.SALIDA) }
        Linea("Tienen", dinero(plata.pesos.total))
        faltan.forEach { Linea(it.titulo, dinero(it.monto), if ("vuelta" in it.titulo) "" else if (it.vuelta) "a la vuelta" else "a la ida") }
        val margen = plata.pesos.ruta - faltan.sumOf { it.monto }
        if (margen > 0.5) Linea("Margen, por si sube", dinero(margen))
        if (plata.pesos.comprar > 0) Linea("Para comprar lo que falta", dinero(plata.pesos.comprar))
        val q = plata.pesos.sinTocar
        Linea(if (q >= 0) "Quedan" else "Faltan", dinero(Math.abs(q)), grande = true, color = if (q >= 0) VERDE else CORAL)
    }
    else -> Ventanita(s.nombre, if (s.clave == "soapex") "El seguro para entrar a Chile con el auto." else "Para salir con el auto en condiciones.", alCerrar, "Abrir la lista" to { ir(Parte.LISTA) }) {
        Linea(if (s.falta) "Todavía falta" else if (s.clave == "soapex") "Ya pagado" else "Listo", if (s.falta) "" else "✓", grande = true, color = if (s.falta) CORAL else VERDE)
    }
}

/** 🏔️ Lo mismo en un renglón, para La plata y Gastos: así dicen el mismo número que el inicio. */
@Composable
fun CajaAlcanza(p: DiaPorDia.Plan) {
    val k = com.miplata.kotlin.ui.LocalColores.current
    Caja(relleno = 16.dp) {
        Text(if (p.alcanza) "🏔️ Alcanza para todo" else "🏔️ Faltan ${usd(-p.enDolares(p.sobra))}", fontSize = 22.sp, fontWeight = FontWeight.Black, color = if (p.alcanza) k.texto else k.rojo)
        Fila("Gastan en todo el viaje", montoMoneda(p.gastan, p.moneda), "peajes, comida, micro, paseos y la vuelta", linea = p.alcanza)
        if (p.alcanza) Fila("🛟 Para imprevistos", usd(p.enDolares(p.sobra)), "si no pasa nada, vuelven con esto", grande = true, linea = false)
    }
}
