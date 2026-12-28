package com.miplata.vacaciones

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Paseos
import com.miplata.kotlin.nucleo.PreciosDestino
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones

/* ☰ Más: "¿Qué necesitás?". Todo lo que hace la app, en cuadros dibujados y agrupados por cuándo se usa. */

private class Cuadro(val nombre: String, val sub: String, val ancho: Boolean = false, val tocar: () -> Unit, val dibujo: Dibujo.() -> Unit)

@Composable
fun PantallaTodo(v: Vacaciones, ir: (Parte) -> Unit, alCambio: () -> Unit, alAjustes: () -> Unit, alVolver: () -> Unit) {
    Cabecera("¿Qué necesitás?", null, alVolver, volverA = "Mi viaje")
    val lugar = Ruta.corto(v.destino).substringBefore(',')
    Grupo("En la ruta", listOfNotNull(
        if (v.enAuto) Cuadro("Medir la ruta", "peajes, nafta y frontera", true, { ir(Parte.RUTA) }) { DIBUJO_RUTA() }
        else Cuadro("El viaje", "pasajes y gastos del camino", true, { ir(Parte.RUTA) }) { DIBUJO_RUTA() },
        if (v.enAuto) Cuadro("Nafta", "", false, { ir(Parte.CARGA) }) { DIBUJO_NAFTA() } else null,
        Cuadro("Documentos", "", !v.enAuto, { ir(Parte.DOCUMENTOS) }) { DIBUJO_DOCUMENTOS() }))
    val paseos = Paseos.para(v.destino).isNotEmpty(); val precios = PreciosDestino.sirvePara(v.destino, v.moneda)
    Grupo("Estando en $lugar", listOfNotNull(
        if (paseos) Cuadro("Paseos", "", false, { ir(Parte.PASEOS) }) { DIBUJO_PASEOS() } else null,
        Cuadro("Dónde duermen", "", false, { ir(Parte.ALOJAMIENTO) }) { DIBUJO_ALOJAMIENTO() },
        Cuadro("Cambio", "", false, alCambio) { DIBUJO_CAMBIO() },
        if (precios) Cuadro("Precios de allá", "", false, { ir(Parte.PRECIOS) }) { DIBUJO_PRECIOS() } else null))
    Grupo("La plata y los preparativos", listOf(
        Cuadro("La plata", "", false, { ir(Parte.PLATA) }) { DIBUJO_PLATA() },
        Cuadro("Gastos", "", false, { ir(Parte.GASTOS) }) { DIBUJO_GASTOS() },
        Cuadro("Lista para salir", "", true, { ir(Parte.LISTA) }) { DIBUJO_LISTA() }))
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BotonEscena("📋 Todas las cuentas del viaje", ARENA, TINTA) { ir(Parte.CUENTAS) }
        BotonEscena("⚙️ Ajustes, simulador y mis viajes", ARENA, TINTA, alTocar = alAjustes)
    }
}

@Composable
private fun Grupo(titulo: String, cuadros: List<Cuadro>) {
    Text(titulo, Modifier.padding(start = 6.dp, top = 20.dp, bottom = 8.dp), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
    val filas = ArrayList<List<Cuadro>>()
    cuadros.forEach { c -> if (!c.ancho && filas.lastOrNull()?.let { it.size == 1 && !it[0].ancho } == true) filas[filas.lastIndex] = filas.last() + c else filas += listOf(c) }
    LetraTope { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        filas.forEach { fila -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            fila.forEach { c ->
                val solo = fila.size == 1
                Box(Modifier.weight(1f).height(if (c.sub.isNotEmpty()) 166.dp else 138.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = c.tocar)) {
                    Lienzo(if (solo) 400f else 200f, if (solo) 166f else 138f, Modifier.fillMaxSize(), Encaje.LLENAR) {
                        /* los dibujos chicos van a la derecha del cuadro ancho; el fondo se repite atrás */
                        if (solo && c.sub.isEmpty()) { en(0f, 0f, 2.1f) { c.dibujo(this) }; en(200f, 28f) { c.dibujo(this) } } else c.dibujo(this)
                    }
                    Column(Modifier.padding(14.dp)) {
                        Text(c.nombre, Modifier.widthIn(max = if (c.sub.isNotEmpty()) 220.dp else 150.dp), color = TINTA, fontSize = if (c.sub.isNotEmpty()) 25.sp else 18.sp, lineHeight = if (c.sub.isNotEmpty()) 27.sp else 20.sp, fontWeight = FontWeight.ExtraBold)
                        if (c.sub.isNotEmpty()) Text(c.sub, color = TINTA, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } }
    } }
}

private fun Dibujo.fondo(c: Long) = caja(0f, 0f, 200f, 138f, Color(c))

private val DIBUJO_RUTA: Dibujo.() -> Unit = {
    caja(0f, 0f, 400f, 166f, Color(0xFFFFC27A)); c(330f, 42f, 24f, Color(0xFFFFF3C9))
    cerro(250f, 132f, 130f, 98f, Color(0xFF54829A), Color(0xFF3B677F)); cerro(355f, 140f, 90f, 72f, Color(0xFF7BA3B4), Color(0xFF5F8A9D))
    f("M0 126q120 -32 220 -6t180 -6v60H0z", Color(0xFFD9A05F))
    l("M60 170Q120 128 220 138T400 116", Color(0xFF43505B), 19f); l("M60 170Q120 128 220 138T400 116", Color.White, 2f, guion = floatArrayOf(11f, 9f))
    auto(232f, 124f)
}
private val DIBUJO_NAFTA: Dibujo.() -> Unit = {
    fondo(0xFFF08A6A); c(142f, 122f, 56f, Color(0xFF1A1C2C)); l("M98 122a44 44 0 0 1 88 0", SOL, 9f)
    l("M142 122l22 -30", Color.White, 5f, true); c(142f, 122f, 8f, CORAL)
}
private val DIBUJO_PASEOS: Dibujo.() -> Unit = {
    fondo(0xFF8FD6DE); caja(0f, 86f, 200f, 52f, Color(0xFF1B8EA3)); f("M0 118q90 -26 200 -8v30H0z", Color(0xFFF6DCA6)); palmera(152f, 122f)
}
private val DIBUJO_ALOJAMIENTO: Dibujo.() -> Unit = {
    fondo(0xFF9DB7E6); caja(118f, 40f, 58f, 98f, Color(0xFF24406F)); caja(160f, 40f, 16f, 98f, Color(0xFF1A3159))
    for (r in 0..3) for (i in 0..1) caja(126f + i * 17, 50f + r * 21, 10f, 12f, if (r == 1 && i == 1) SOL else Color(0xFF5D7FB8))
}
private val DIBUJO_GASTOS: Dibujo.() -> Unit = {
    fondo(0xFFF5B63F); en(140f, 40f, giro = 7f) { caja(-20f, 12f, 62f, 110f, Color.White); l("M-11 28h44M-11 42h30M-11 56h38M-11 70h26", TINTA, 4f) }
}
private val DIBUJO_PLATA: Dibujo.() -> Unit = {
    fondo(0xFFF0906F); caja(112f, 62f, 66f, 24f, Color(0xFF8CC49A)); caja(98f, 78f, 92f, 70f, PAPEL); l("M98 78l46 36l46 -36", RAYA, 4f)
}
private val DIBUJO_DOCUMENTOS: Dibujo.() -> Unit = {
    fondo(0xFFEAA3AE); caja(112f, 58f, 70f, 50f, ESPUMA); caja(118f, 72f, 70f, 50f, SOL); caja(102f, 94f, 94f, 54f, Color(0xFF7A2436))
}
private val DIBUJO_LISTA: Dibujo.() -> Unit = {
    fondo(0xFFF7C7B2); l("M126 66v-12h36v12", TINTA, 6f); f("M111 66h68q9 0 9 9v71h-86v-71q0 -9 9 -9z", CORAL); caja(120f, 66f, 9f, 80f, Color(0xFFA82E20)); caja(161f, 66f, 9f, 80f, Color(0xFFA82E20))
}
private val DIBUJO_PRECIOS: Dibujo.() -> Unit = {
    fondo(0xFF8FC7B4); en(140f, 100f, giro = -14f) { f("M-44 0l22 -26h78v52h-78z", PAPEL); c(-22f, 0f, 6f, Color(0xFF8FC7B4)) }
}
private val DIBUJO_CAMBIO: Dibujo.() -> Unit = {
    fondo(0xFF7FC9B4); en(140f, 100f, giro = -10f) { caja(-42f, -34f, 96f, 46f, Color(0xFFA5D3AE)); caja(-48f, -12f, 96f, 46f, Color(0xFF9CB8EA)); c(0f, 11f, 14f, PAPEL) }
}
