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
    /* abre en el primer grupo al que le falta algo */
    var elegido by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(lista.grupos.indexOfFirst { !it.completo }.coerceAtLeast(0)) }
    var agregandoEn by remember { mutableStateOf<Int?>(null) }
    var grupoNuevo by remember { mutableStateOf(false) }
    var borrarItem by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var borrarGrupo by remember { mutableStateOf<Int?>(null) }
    var destildar by remember { mutableStateOf(false) }

    val g = elegido.coerceIn(0, (lista.grupos.size - 1).coerceAtLeast(0))
    Cabecera(if (lista.total > 0 && lista.faltan == 0) "¡Todo listo!" else if (lista.faltan == 1) "Falta 1 cosa" else "Faltan ${lista.faltan} cosas",
        when { faltanDias == null -> null; faltanDias > 1 -> "Salen en $faltanDias días."; faltanDias == 1 -> "Salen mañana."; faltanDias == 0 -> "Salen hoy."; else -> null }, alVolver)
    /* 👫 si la comparten: cómo está la conexión con el otro teléfono */
    sincro?.let { CartelCompartido(it) }
    val lleno by androidx.compose.animation.core.animateFloatAsState(if (lista.total > 0) lista.hechos / lista.total.toFloat() else 0f, androidx.compose.animation.core.tween(500), label = "lista")
    Box(Modifier.padding(horizontal = 6.dp).fillMaxWidth().height(16.dp).clip(RoundedCornerShape(9.dp)).background(TINTA.copy(alpha = .17f))) {
        Box(Modifier.fillMaxWidth(lleno).fillMaxHeight().background(TINTA))
    }
    Lienzo(400f, 190f, Modifier.padding(top = 8.dp).fillMaxWidth().aspectRatio(400f / 190f)) { valija() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caja {
            lista.grupos.withIndex().chunked(3).forEach { fila ->
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    fila.forEach { (i, grupo) ->
                        val on = i == g; val letra = if (!on) k.texto else if (k.oscuro) TINTA else SOL
                        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(if (!on) k.campo else if (k.oscuro) SOL else TINTA)
                            .combinedClickable(onClick = { elegido = i }, onLongClick = { borrarGrupo = i }).heightIn(min = 54.dp).padding(horizontal = 4.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(grupo.n, color = letra, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Text(if (grupo.completo) "✓ listo" else "${grupo.hechos} de ${grupo.total}", color = if (on) letra else if (grupo.completo) k.bien else k.suave, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    repeat(3 - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Column {
                lista.grupos.getOrNull(g)?.items?.forEachIndexed { i, it ->
                    RenglonTilde(it.t, it.nota, it.hecho, it.quien.takeIf { sincro != null } ?: "", sincro?.gente.orEmpty(), alTocar = { alCambiar(lista.tildar(g, i)) }, alMantener = { borrarItem = g to i })
                }
            }
            if (lista.grupos.isNotEmpty()) BotonSuave("＋ Algo más") { agregandoEn = g }
            Text("Para sacar algo, mantenelo apretado.", fontSize = 14.sp, color = k.suave)
            if (lista.grupos.getOrNull(g)?.n == "Frontera") Text("Sale de lo que piden ARCA (Aduana), Migraciones, el SAG y Carabineros de Chile (diciembre de 2026). Confirmalo unos días antes de salir.",
                fontSize = 14.sp, color = k.suave, lineHeight = 18.sp)
        }
        Caja {
            Toque("＋", "Agregar un grupo", "playa, mascota, lo que quieran") { grupoNuevo = true }
            Toque("↺", "Destildar todo", "para el próximo viaje", linea = false) { destildar = true }
        }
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

/** Un renglón con su redondel: verde y tachado cuando está hecho. Tocar = tildar; mantener = borrar. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RenglonTilde(texto: String, nota: String, hecho: Boolean, quien: String, gente: List<String>, alTocar: () -> Unit, alMantener: () -> Unit) {
    val k = LocalColores.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).combinedClickable(onClick = alTocar, onLongClick = alMantener)
        .heightIn(min = 58.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(texto, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = if (hecho) k.suave else k.texto,
                textDecoration = if (hecho) TextDecoration.LineThrough else null)
            if (nota.isNotBlank() && !hecho) Text(nota, fontSize = 14.sp, color = k.suave, lineHeight = 18.sp)
        }
        /* 👫 quién lo tildó */
        if (hecho && quien.isNotBlank()) { Spacer(Modifier.width(8.dp)); Carita(quien, gente) }
        Spacer(Modifier.width(10.dp))
        val redondo = androidx.compose.foundation.shape.CircleShape
        Box(Modifier.size(40.dp).clip(redondo).background(if (hecho) k.bien else Color.Transparent).border(2.5.dp, if (hecho) k.bien else k.linea, redondo), contentAlignment = Alignment.Center) {
            if (hecho) Text("✓", color = if (k.oscuro) TINTA else Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        }
    }
    Rayita()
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
