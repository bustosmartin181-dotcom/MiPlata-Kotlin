package com.miplata.kotlin

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.aviso.AvisoReserva
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Nucleo
import com.miplata.kotlin.nucleo.num
import kotlinx.serialization.json.JsonPrimitive
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.hayCompraTaller
import com.miplata.kotlin.nucleo.esCompraDesayuno
import com.miplata.kotlin.nucleo.favoresTaller
import com.miplata.kotlin.nucleo.Taller
import com.miplata.kotlin.nucleo.Movimiento
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.ui.*
import kotlinx.coroutines.launch

/* Las pestañas de abajo: Dique, Cobro, Gastos y El año, con Anotar en el medio (DockDique).
   Hoy, Plan, Días y Ajustes siguen estando: se abren desde "Todo lo demás" (y son las de la demo automática, con BarraAbajo). */
enum class Pestana(val titulo: String, val icono: ImageVector) {
    HOY("Hoy", Icons.Outlined.Home), PLAN("Plan", Icons.Outlined.ListAlt),
    DIAS("Días", Icons.Outlined.CalendarMonth), AJUSTES("Ajustes", Icons.Outlined.Settings),
    DIQUE("Dique", Icons.Outlined.WaterDrop), COBRO("Cobro", Icons.Outlined.CallSplit), GASTOS("Gastos", Icons.Outlined.ReceiptLong),
    ANIO("El año", Icons.Outlined.BarChart), TODO("Todo lo demás", Icons.Outlined.Apps);
    /** Las pantallas de siempre: se entra desde las nuevas y se vuelve con la flecha. */
    val deSiempre get() = this == HOY || this == PLAN || this == DIAS || this == AJUSTES
}

/** El muelle flotante del dique. */
@Composable
fun DockDique(actual: Pestana, alElegir: (Pestana) -> Unit, alSumar: () -> Unit) {
    val a = aguas()
    val fondo = if (a.noche) androidx.compose.ui.graphics.Color(0xFF1D4450) else a.papel
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 10.dp).widthIn(max = 460.dp)
        .shadow(12.dp, RoundedCornerShape(24.dp)).background(fondo, RoundedCornerShape(24.dp)).padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun Boton(p: Pestana) {
            val si = p == actual
            Column(Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(17.dp)).background(if (si) a.agua else androidx.compose.ui.graphics.Color.Transparent).clickable { alElegir(p) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val c = if (si) androidx.compose.ui.graphics.Color.White else a.tinta
                Icon(p.icono, null, Modifier.size(24.dp), tint = c); com.miplata.kotlin.ui.LetraJusta(p.titulo, 13.sp, c, Modifier.fillMaxWidth().padding(horizontal = 2.dp), FontWeight.SemiBold, centro = true)
            }
        }
        Boton(Pestana.DIQUE); Boton(Pestana.COBRO)
        Box(Modifier.weight(1.35f).heightIn(min = 56.dp).clip(RoundedCornerShape(17.dp)).background(androidx.compose.ui.graphics.Color(0xFFB8442A)).clickable(onClick = alSumar), contentAlignment = Alignment.Center) {
            com.miplata.kotlin.ui.LetraJusta("Anotar", 16.sp, androidx.compose.ui.graphics.Color.White, Modifier.fillMaxWidth().padding(horizontal = 4.dp), FontWeight.ExtraBold, centro = true) }
        Boton(Pestana.GASTOS); Boton(Pestana.ANIO)
    }
}

@Composable
fun BarraAbajo(actual: Pestana, alElegir: (Pestana) -> Unit, alSumar: () -> Unit) {
    val k = LocalColores.current
    val estilo = com.miplata.kotlin.ui.Estilo.actual
    /* original: plana de lado a lado · moderno: puntas de arriba redondeadas · oneui: píldora flotante con sombra */
    val forma = when (estilo) {
        "original" -> androidx.compose.ui.graphics.RectangleShape
        "oneui" -> RoundedCornerShape(30.dp)
        else -> RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    }
    val fondo = when (estilo) {
        "original" -> Modifier.fillMaxWidth().background(k.tarjeta).navigationBarsPadding()
        "oneui" -> Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
            .shadow(10.dp, forma, clip = false, ambientColor = androidx.compose.ui.graphics.Color(0x40192819), spotColor = androidx.compose.ui.graphics.Color(0x33192819))
            .background(k.tarjeta, forma)
        else -> Modifier.fillMaxWidth().background(k.tarjeta, forma).border(1.dp, k.linea, forma).navigationBarsPadding()
    }
    Row(
        fondo.padding(horizontal = 8.dp, vertical = if (estilo == "oneui") 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        @Composable fun Boton(p: Pestana) {
            val elegido = p == actual
            if (estilo == "original") Column(Modifier.weight(1f).demo("nav.${p.name}", accion = { alElegir(p) }).clickable { alElegir(p) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.background(if (elegido) k.verdeClaro else k.tarjeta, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Icon(p.icono, contentDescription = p.titulo, tint = if (elegido) k.verde else k.suave)
                }
                Text(p.titulo, fontSize = 12.sp, color = if (elegido) k.verde else k.suave, fontWeight = if (elegido) FontWeight.SemiBold else FontWeight.Normal)
            }
            else Column(
                Modifier.weight(1f)
                    .demo("nav.${p.name}", accion = { alElegir(p) })
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { alElegir(p) }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    Modifier.width(52.dp).height(30.dp)
                        .background(if (elegido) k.verdeClaro else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(p.icono, contentDescription = p.titulo, tint = if (elegido) k.verde else k.suave)
                }
                Text(
                    p.titulo, fontSize = 11.sp,
                    color = if (elegido) k.verde else k.suave,
                    fontWeight = if (elegido) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
        Boton(Pestana.HOY)
        Boton(Pestana.PLAN)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            when (estilo) {
                "original", "neobanco" -> FloatingActionButton(onClick = alSumar, modifier = Modifier.then(if (estilo == "neobanco") Modifier.size(56.dp) else Modifier).demo("fab", alSumar), shape = CircleShape, containerColor = k.verde, contentColor = k.sobreVerde,
                    elevation = FloatingActionButtonDefaults.elevation(2.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "Anotar gasto")
                }
                else -> FloatingActionButton(
                    onClick = alSumar,
                    modifier = Modifier.size(if (estilo == "oneui") 58.dp else 54.dp).demo("fab", alSumar),
                    shape = RoundedCornerShape(if (estilo == "oneui") 22.dp else 19.dp),
                    containerColor = k.verde,
                    contentColor = k.sobreVerde,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 5.dp, pressedElevation = 2.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Anotar gasto", modifier = Modifier.size(27.dp))
                }
            }
        }
        Boton(Pestana.DIAS)
        Boton(Pestana.AJUSTES)
    }
}
