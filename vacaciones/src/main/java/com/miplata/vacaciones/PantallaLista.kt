package com.miplata.vacaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.ListaSalir
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien

/* 🧳 Lista para salir: lo que hay que preparar, agrupado y para tildar (idea sacada de GoTripper, adaptada al viaje en auto).
   Arriba, cuánto falta (y si falta algo de la frontera). Cada grupo se pliega tocando su título. */

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PantallaLista(lista: ListaSalir, faltanDias: Int?, destino: String, alCambiar: (ListaSalir) -> Unit, alVolver: () -> Unit,
                  sincro: Sincro? = null) {
    val k = LocalColores.current
    /* los grupos completos arrancan plegados, para no marearse */
    val abiertos = remember { mutableStateMapOf<Int, Boolean>() }
    var agregandoEn by remember { mutableStateOf<Int?>(null) }
    var grupoNuevo by remember { mutableStateOf(false) }
    var borrarItem by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var borrarGrupo by remember { mutableStateOf<Int?>(null) }
    var destildar by remember { mutableStateOf(false) }

    Cabecera("Lista para salir", "Ya viene todo cargado: solo tildá lo que vas preparando", alVolver)
    /* 👫 si la comparten: cómo está la conexión con el otro teléfono */
    sincro?.let { CartelCompartido(it) }

    /* 🎯 cuánto falta */
    val frontera = lista.grupos.firstOrNull { it.n == "Frontera" }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).atardecer().padding(16.dp)) {
        Text(listOfNotNull(destino.takeIf { it.isNotBlank() }?.uppercase(),
            when { faltanDias == null -> null; faltanDias > 1 -> "SALEN EN $faltanDias DÍAS"; faltanDias == 1 -> "SALEN MAÑANA"; faltanDias == 0 -> "SALEN HOY"; else -> null })
            .joinToString(" · ").ifEmpty { "TU VIAJE" }, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        Text(if (lista.total > 0 && lista.faltan == 0) "¡Todo listo! 🎉" else "${lista.hechos} de ${lista.total} listos",
            color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(vertical = 6.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.28f))) {
            Box(Modifier.fillMaxWidth(if (lista.total > 0) lista.hechos / lista.total.toFloat() else 0f).fillMaxHeight()
                .clip(RoundedCornerShape(6.dp)).background(Color.White))
        }
        if (frontera != null && frontera.total > frontera.hechos)
            Text("Faltan ${frontera.total - frontera.hechos} de la frontera ⚠️", color = Color.White, fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    }
    Spacer(Modifier.height(12.dp))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lista.grupos.forEachIndexed { g, grupo ->
            val abierto = abiertos[g] ?: !grupo.completo
            Caja {
                Row(Modifier.fillMaxWidth().combinedClickable(onClick = { abiertos[g] = !abierto }, onLongClick = { borrarGrupo = g }),
                    verticalAlignment = Alignment.CenterVertically) {
                    Etiqueta("${grupo.icono} ${grupo.n}", Modifier.weight(1f))
                    Text(if (grupo.completo) "✓ listo" else "${grupo.hechos} de ${grupo.total}", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold,
                        color = if (grupo.completo) k.bien else k.suave)
                    Text(if (abierto) "  ▴" else "  ▾", fontSize = 12.5.sp, color = k.suave)
                }
                if (abierto) {
                    grupo.items.forEachIndexed { i, it ->
                        RenglonTilde(it.t, it.nota, it.hecho, it.quien.takeIf { sincro != null } ?: "", sincro?.gente.orEmpty(), alTocar = { alCambiar(lista.tildar(g, i)) }, alMantener = { borrarItem = g to i })
                    }
                    /* opcional y discreto: la lista ya viene completa */
                    Text("＋ algo tuyo", fontSize = 12.sp, color = k.suave,
                        modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(8.dp)).clickable { agregandoEn = g }.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
        if (frontera != null) Text("Lo de la frontera sale de lo que piden ARCA (Aduana), Migraciones, el SAG y Carabineros de Chile (dic 2026). Confirmalo igual unos días antes de salir.",
            fontSize = 12.sp, color = k.suave, lineHeight = 16.sp)
        Caja(alTocar = { destildar = true }) {
            Text("↺ Destildar todo", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = k.texto)
            Text("Para el próximo viaje: deja la lista igual pero sin tildes.", fontSize = 12.5.sp, color = k.suave)
        }
        Text("Tocá sin soltar un renglón o un grupo para sacarlo · ＋ grupo propio", fontSize = 12.sp, color = k.suave,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { grupoNuevo = true }.padding(vertical = 4.dp))
    }

    agregandoEn?.let { g ->
        DialogoTexto("Agregar a ${lista.grupos.getOrNull(g)?.n ?: ""}", "¿Qué hay que llevar o hacer?", alCerrar = { agregandoEn = null }) {
            alCambiar(lista.agregar(g, it)); agregandoEn = null
        }
    }
    if (grupoNuevo) DialogoTexto("Nuevo grupo", "Nombre (ej: Playa, Mascota)", conIcono = true, alCerrar = { grupoNuevo = false }) { t ->
        val icono = t.takeWhile { !it.isLetterOrDigit() && !it.isWhitespace() }
        alCambiar(lista.agregarGrupo(icono, t.removePrefix(icono))); grupoNuevo = false
    }
    borrarItem?.let { (g, i) ->
        val nombre = lista.grupos.getOrNull(g)?.items?.getOrNull(i)?.t ?: ""
        AlertDialog(onDismissRequest = { borrarItem = null }, containerColor = k.tarjeta,
            title = { Text("¿Sacar \"$nombre\" de la lista?", fontWeight = FontWeight.Bold) },
            confirmButton = { TextButton(onClick = { alCambiar(lista.borrar(g, i)); borrarItem = null }) { Text("Sacar", color = k.rojo) } },
            dismissButton = { TextButton(onClick = { borrarItem = null }) { Text("No") } })
    }
    borrarGrupo?.let { g ->
        AlertDialog(onDismissRequest = { borrarGrupo = null }, containerColor = k.tarjeta,
            title = { Text("¿Sacar el grupo ${lista.grupos.getOrNull(g)?.n ?: ""}?", fontWeight = FontWeight.Bold) },
            text = { Text("Se saca con todo lo que tiene adentro. Si después lo querés de vuelta, sumalo como grupo propio.") },
            confirmButton = { TextButton(onClick = { alCambiar(lista.borrarGrupo(g)); borrarGrupo = null }) { Text("Borrar", color = k.rojo) } },
            dismissButton = { TextButton(onClick = { borrarGrupo = null }) { Text("No") } })
    }
    if (destildar) AlertDialog(onDismissRequest = { destildar = false }, containerColor = k.tarjeta,
        title = { Text("¿Destildar todo?", fontWeight = FontWeight.Bold) },
        text = { Text("La lista queda igual, pero sin ninguna tilde. Sirve para arrancar el próximo viaje.") },
        confirmButton = { TextButton(onClick = { alCambiar(lista.destildarTodo()); destildar = false }) { Text("Destildar") } },
        dismissButton = { TextButton(onClick = { destildar = false }) { Text("No") } })
}

/** Un renglón con su cuadradito: verde y tachado cuando está hecho. Tocar = tildar; mantener = borrar. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RenglonTilde(texto: String, nota: String, hecho: Boolean, quien: String, gente: List<String>, alTocar: () -> Unit, alMantener: () -> Unit) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(7.dp)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).combinedClickable(onClick = alTocar, onLongClick = alMantener)
        .padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(forma).background(if (hecho) k.bien else Color.Transparent)
            .border(2.dp, if (hecho) k.bien else k.linea, forma), contentAlignment = Alignment.Center) {
            if (hecho) Text("✓", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(texto, fontSize = 15.sp, color = if (hecho) k.suave else k.texto,
                textDecoration = if (hecho) TextDecoration.LineThrough else null)
            if (nota.isNotBlank() && !hecho) Text(nota, fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
        }
        /* 👫 quién lo tildó */
        if (hecho && quien.isNotBlank()) { Spacer(Modifier.width(8.dp)); Carita(quien, gente) }
    }
}

/** Una ventanita para escribir un texto corto. */
@Composable
fun DialogoTexto(titulo: String, etiqueta: String, inicial: String = "", conIcono: Boolean = false, alCerrar: () -> Unit, alListo: (String) -> Unit) {
    val k = LocalColores.current
    var t by remember { mutableStateOf(inicial) }
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text(titulo, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (conIcono) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("🏖️", "🐶", "🎒", "👶", "⛺", "🎣").forEach { ic ->
                        Text(ic, fontSize = 22.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .clickable { t = ic + " " + t.trimStart { c -> !c.isLetterOrDigit() } }.padding(4.dp))
                    }
                }
                OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), label = { Text(etiqueta) }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { if (t.isNotBlank()) alListo(t.trim()) }, enabled = t.isNotBlank()) { Text("Listo") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}
