package com.miplata.vacaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.colores

/* 📄 Los objetos dibujados de cada pantalla: el sobre (La plata), el ticket (Gastos), la etiqueta de precio (Precios),
   la valija (Lista) y el edificio de noche (Alojamiento). Son iguales de día y en modo oscuro, como el papel de verdad. */

class ColorSobre(val papel: Color, val solapa: Color, val billete: Color)
internal val SOBRE_DOLARES = ColorSobre(Color(0xFFD8EFD9), Color(0xFFC2E2C5), Color(0xFF6FAE80))
internal val SOBRE_CHILENOS = ColorSobre(Color(0xFFD3E8F2), Color(0xFFB9D9E8), Color(0xFFE59A8B))
internal val SOBRE_VUELTA = ColorSobre(Color(0xFFFFF1C9), Color(0xFFFBE19A), Color(0xFF7D9BE0))
internal val SOBRE_CUENTA = ColorSobre(Color(0xFFFBE0CD), Color(0xFFF4C8AB), Color(0xFFF0A45D))

/** ✉️ Un sobre con el billete asomado: para qué es esa plata y cuánta hay. */
@Composable
fun Sobre(c: ColorSobre, paraQue: String, monto: String, abajo: String? = null, alTocar: () -> Unit) =
    Box(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(12.dp)).clickable(onClick = alTocar)) {
        Lienzo(400f, 176f, Modifier.matchParentSize(), Encaje.ESTIRAR) {
            f("M44 14h270v90H44z", c.billete); l("M56 24h246v80H56z", PAPEL, 3f); c(178f, 42f, 15f, PAPEL)
            f("M0 56q0-10 10-10h380q10 0 10 10v110q0 10-10 10H10q-10 0-10-10z", c.papel)
            f("M0 52q0-6 10-6h380q10 0 10 6L212 118q-12 6-24 0z", c.solapa)
        }
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 104.dp, bottom = 15.dp), verticalAlignment = Alignment.Bottom) {
            Text(paraQue, Modifier.weight(1f), color = TINTA, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold); Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(monto, color = TINTA, fontSize = 26.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                if (abajo != null) Text(abajo, color = GRIS, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

private val CORTADO = GenericShape { t, _ ->
    val n = 14; val paso = t.width / n; val alto = paso * 0.45f
    lineTo(t.width, 0f); lineTo(t.width, t.height - alto)
    for (i in 0 until n) { lineTo(t.width - paso * (i + 0.5f), t.height); lineTo(t.width - paso * (i + 1), t.height - alto) }
    close()
}

/** 🧾 Un ticket blanco, cortado abajo con dientes. */
@Composable
fun Ticket(contenido: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalColores provides remember { colores(false).copy(tarjeta = Color.White) }) {
    Column(Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(CORTADO).background(Color.White).padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 30.dp), content = contenido)
}

/** 🏷️ Una etiqueta de precio con su agujerito. */
@Composable
fun EtiquetaPrecio(nombre: String, detalle: String, monto: String, abajo: String?, fuerte: Boolean = false) {
    val forma = remember { GenericShape { t, _ -> val q = (t.height * .34f).coerceAtMost(t.width * .07f); moveTo(q, 0f); lineTo(t.width, 0f); lineTo(t.width, t.height); lineTo(q, t.height); lineTo(0f, t.height / 2); close() } }
    val letra = if (fuerte) SOL else TINTA; val clara = if (fuerte) ESPUMA else GRIS
    Row(Modifier.fillMaxWidth().clip(forma).background(if (fuerte) TINTA else PAPEL).heightIn(min = 72.dp).padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(AGUJERO)); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(nombre, color = letra, fontSize = if (fuerte) 21.sp else 17.sp, lineHeight = if (fuerte) 24.sp else 20.sp, fontWeight = FontWeight.ExtraBold)
            if (detalle.isNotBlank()) Text(detalle, color = clara, fontSize = 14.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(monto, color = letra, fontSize = if (fuerte) 21.sp else 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
            if (abajo != null) Text(abajo, color = clara, fontSize = 13.5.sp)
        }
    }
}
/** El agujerito deja ver el color de la pantalla de Precios. */
private val AGUJERO = Color(0xFF8FC7B4)

/** 🧳 La valija abierta. Medidas: 400 × 190. */
fun Dibujo.valija() {
    s.drawOval(TINTA, Offset(30f, 171f), androidx.compose.ui.geometry.Size(340f, 18f), alpha = .18f)
    f("M52 96L78 14q3-8 11-8h222q8 0 11 8l26 82z", Color(0xFFA82E20)); f("M70 92L92 24h216l22 68z", Color(0xFFF7C7B2))
    f("M82 100V62q0-9 9-9h62v47z", Color(0xFF1B8EA3)); f("M82 72h71v8H82z", ESPUMA); f("M160 100V66h70v34z", SOL); f("M160 74h70v6h-70z", CORAL)
    f("M238 100V56h30v44z", PAPEL); f("M244 44h18v12h-18z", VERDE); f("M276 100q0-32 22-32t22 32z", Color(0xFF8FC7B4))
    f("M60 94h280q14 0 14 14v56q0 14-14 14H60q-14 0-14-14v-56q0-14 14-14z", CORAL); f("M46 140h308v24q0 14-14 14H60q-14 0-14-14z", Color(0xFFB93625))
    f("M96 94h20v84H96zM284 94h20v84h-20z", Color(0xFF8E2517)); l("M168 118v-9h64v9", TINTA, 8f); f("M160 118h80v10h-80z", TINTA)
}

/** 🌃 El edificio de noche, con la ventana de ustedes prendida. Medidas: 400 × 236. */
fun Dibujo.edificio() = en(0f, -32f) {
    c(326f, 58f, 24f, Color(0xFFFFF3C9)); c(336f, 51f, 21f, Color(0xFF152848))
    listOf(30f to 96f, 70f to 52f, 262f to 44f, 374f to 112f, 290f to 104f, 98f to 120f).forEach { (x, y) -> c(x, y, 2f, Color.White) }
    f("M0 190q60-44 120-20t130-14 150 20v92H0z", Color(0xFF1F3A63))
    listOf(18f to 176f, 46f to 190f, 80f to 184f, 318f to 180f, 352f to 192f, 382f to 184f).forEach { (x, y) -> caja(x, y, 6f, 6f, SOL) }
    caja(130f, 74f, 142f, 194f, Color(0xFF35588F)); caja(226f, 74f, 46f, 194f, Color(0xFF284672)); caja(122f, 66f, 158f, 12f, Color(0xFF4A71AD))
    for (r in 0..4) for (x in 0..3) caja(142f + x * 32, 92f + r * 28, 20f, 17f, if (r == 2 && x == 1) SOL else if ((r * 3 + x) % 5 == 0) Color(0xFFE9B56A) else Color(0xFF17305A))
    caja(182f, 236f, 36f, 32f, SOL); caja(199f, 236f, 2f, 32f, Color(0xFF284672))
    palmera(76f, 268f, 1.35f); palmera(330f, 268f, 1.5f); caja(0f, 262f, 400f, 6f, Color(0xFF0E1C33))
}
