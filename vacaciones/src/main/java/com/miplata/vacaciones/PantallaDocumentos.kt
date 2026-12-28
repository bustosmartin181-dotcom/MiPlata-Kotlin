package com.miplata.vacaciones

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.miplata.kotlin.nucleo.Documento
import com.miplata.kotlin.nucleo.Documentos
import com.miplata.kotlin.ui.LocalColores
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/* 📇 Documentos sin señal (idea sacada de GoTripper): fotos del DNI, la cédula, el seguro, la reserva…
   guardadas ADENTRO de la app (carpeta "documentos", fuera de la copia en la nube). Tocás uno y se abre a pantalla
   completa con el brillo al máximo, para mostrarlo en la frontera aunque no haya señal. */

/** La carpeta de las fotos (dentro de la app: otras apps no la ven). */
fun carpetaDocumentos(ctx: Context): File = File(ctx.filesDir, "documentos").apply { mkdirs() }

/** Achica la foto (lado mayor ≤ 2400 px), la endereza según cómo se sacó y la guarda como JPEG. */
private fun guardarFoto(ctx: Context, origen: Uri, destino: File): Boolean = runCatching {
    val cr = ctx.contentResolver
    val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(origen)?.use { BitmapFactory.decodeStream(it, null, medidas) } ?: return false
    var paso = 1
    while (maxOf(medidas.outWidth, medidas.outHeight) / (paso * 2) >= 2400) paso *= 2
    val bm = cr.openInputStream(origen)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = paso }) } ?: return false
    val giro = cr.openInputStream(origen)?.use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
        }
    } ?: 0f
    val derecha = if (giro != 0f) Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, Matrix().apply { postRotate(giro) }, true) else bm
    val tmp = File(destino.path + ".tmp")
    tmp.outputStream().use { derecha.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    tmp.renameTo(destino)
}.getOrDefault(false)

/** Lee una foto guardada, achicada para que entre en [lado] px. */
private fun leerFoto(f: File, lado: Int): ImageBitmap? = runCatching {
    val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, medidas)
    var paso = 1
    while (maxOf(medidas.outWidth, medidas.outHeight) / (paso * 2) >= lado) paso *= 2
    BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = paso })?.asImageBitmap()
}.getOrNull()

@Composable
private fun rememberFoto(f: File?, lado: Int): ImageBitmap? {
    var img by remember(f?.path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(f?.path) { img = f?.let { withContext(Dispatchers.IO) { leerFoto(it, lado) } } }
    return img
}

@Composable
fun PantallaDocumentos(docs: List<Documento>, alCambiar: (List<Documento>) -> Unit, avisar: (String) -> Unit, alVolver: () -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val carpeta = remember { carpetaDocumentos(ctx) }
    var nuevo by remember { mutableStateOf(false) }
    var abierto by remember { mutableStateOf<String?>(null) }
    /** A qué documento va la próxima foto (uno nuevo recién creado o "agregar el dorso"). */
    /* se guarda como texto ("id|ícono|nombre"): si Android cierra la app mientras está abierta la cámara, al volver sigue sabiendo */
    var fotoParaTxt by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val docsActual by rememberUpdatedState(docs)
    fun fotoPara(): Documento? = fotoParaTxt?.split("|", limit = 3)?.takeIf { it.size == 3 }?.let { (id, ic, n) -> docsActual.firstOrNull { it.id == id } ?: Documento(id, n, ic) }
    fun fotoPara(d: Documento?) { fotoParaTxt = d?.let { "${it.id}|${it.icono}|${it.n}" } }
    var guardando by remember { mutableStateOf(false) }

    fun sumarFoto(d: Documento, origen: Uri, alTerminar: () -> Unit = {}) {
        guardando = true
        alcance.launch {
            val nombre = Documentos.nombreFoto(d, System.currentTimeMillis())
            val ok = withContext(Dispatchers.IO) { guardarFoto(ctx, origen, File(carpeta, nombre)) }
            guardando = false
            if (ok) {
                val lista = docsActual
                alCambiar(if (lista.any { it.id == d.id }) lista.map { if (it.id == d.id) it.copy(fotos = it.fotos + nombre) else it }
                          else lista + d.copy(fotos = d.fotos + nombre))
                avisar("📇 Guardado en el teléfono")
            } else avisar("No pude guardar la foto")
            alTerminar()
        }
    }

    /* 📷 sacar la foto con la cámara del teléfono: va primero a un archivo temporal de la carpeta */
    val temporal = remember { File(carpeta, "nueva.tmp.jpg") }
    val sacar = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val d = fotoPara()
        if (ok && d != null) sumarFoto(d, Uri.fromFile(temporal)) { temporal.delete() } else temporal.delete()
        fotoPara(null)
    }
    fun abrirCamara() {
        runCatching {
            val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".archivos", temporal)
            sacar.launch(u)
        }.onFailure { avisar("No pude abrir la cámara"); fotoPara(null) }
    }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) abrirCamara() else { avisar("Sin permiso de cámara: elegí la foto de la galería"); fotoPara(null) }
    }
    fun camara(d: Documento) {
        fotoPara(d)
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) abrirCamara()
        else permiso.launch(Manifest.permission.CAMERA)
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        val d = fotoPara()
        if (u != null && d != null) sumarFoto(d, u)
        fotoPara(null)
    }
    fun deGaleria(d: Documento) { fotoPara(d); galeria.launch("image/*") }

    Cabecera("Documentos", "Sin señal también se abren.", alVolver)
    if (guardando) { LinearProgressIndicator(Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp)) }
    /* 👛 las tarjetas, una detrás de la otra, metidas en el bolsillo */
    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        docs.forEachIndexed { i, d -> TarjetaDocumento(d, carpeta, TARJETAS[i % TARJETAS.size], Modifier.padding(top = PASO * i)) { abierto = d.id } }
        Bolsillito(if (docs.isEmpty()) "Todavía está vacía. Sumá la foto del DNI, la licencia o la reserva." else "Quedan solo en este teléfono, no en la nube.",
            Modifier.padding(top = if (docs.isEmpty()) 0.dp else PASO * docs.size))
    }
    BotonEscena("📷 Sumar una foto", SOL, TINTA, Modifier.padding(horizontal = 4.dp).fillMaxWidth()) { nuevo = true }
    Suelto("Lleven igual los originales.", Modifier.padding(top = 14.dp))

    if (nuevo) DialogoNuevoDocumento(alCerrar = { nuevo = false }) { n, icono, conCamara ->
        nuevo = false
        val d = Documento("d" + System.currentTimeMillis(), n, icono)
        if (conCamara) camara(d) else deGaleria(d)
    }

    abierto?.let { id ->
        val d = docs.firstOrNull { it.id == id }
        if (d == null) abierto = null
        else VerDocumento(d, carpeta, alCerrar = { abierto = null },
            alSumarCamara = { camara(d) }, alSumarGaleria = { deGaleria(d) },
            alRenombrar = { n -> alCambiar(docs.map { if (it.id == id) it.copy(n = n) else it }) },
            alBorrarFoto = { f -> File(carpeta, f).delete(); alCambiar(docs.map { if (it.id == id) it.copy(fotos = it.fotos - f) else it }) },
            alBorrar = {
                d.fotos.forEach { File(carpeta, it).delete() }
                alCambiar(docs.filter { it.id != id }); abierto = null; avisar("Documento borrado")
            })
    }
}

private val PASO = 84.dp
private val TARJETAS = listOf(Color(0xFFCFE9EE), Color(0xFF8FC7B4), Color(0xFFF2B39A), Color(0xFFC8D98F), SOL, PAPEL)

@Composable
private fun TarjetaDocumento(d: Documento, carpeta: File, color: Color, modifier: Modifier, alTocar: () -> Unit) {
    val img = rememberFoto(d.fotos.firstOrNull()?.let { File(carpeta, it) }, 400)
    Row(modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp)).background(color).clickable(onClick = alTocar).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(d.n, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 24.sp, color = TINTA, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(Documentos.detalle(d), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = TINTA, maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        if (img != null) Image(img, null, Modifier.size(72.dp, 54.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
        else Text(d.icono, fontSize = 30.sp)
    }
}

@Composable
private fun Bolsillito(texto: String, modifier: Modifier) = Box(modifier.fillMaxWidth().height(112.dp)
    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 28.dp, bottomEnd = 28.dp)).background(Color(0xFF521522)), contentAlignment = Alignment.Center) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(8.dp)) {
        drawRoundRect(Color(0xFFB8596B), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx()))),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()))
    }
    Text(texto, Modifier.padding(horizontal = 26.dp), color = Color.White, fontSize = 15.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoNuevoDocumento(alCerrar: () -> Unit, alListo: (String, String, Boolean) -> Unit) {
    val k = LocalColores.current
    var n by remember { mutableStateOf("") }
    var icono by remember { mutableStateOf(Documentos.ICONOS.first()) }
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("Guardar un documento", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(n, { n = it }, Modifier.fillMaxWidth(), label = { Text("¿Qué es? (ej: DNI Martin)") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Documentos.ICONOS.forEach { ic ->
                        Text(ic, fontSize = 22.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .background(if (ic == icono) k.verde.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { icono = ic }.padding(5.dp))
                    }
                }
                Text("Después le podés sumar más fotos (el dorso, otra página).", fontSize = 12.5.sp, color = k.suave)
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { alListo(n.trim(), icono, false) }, enabled = n.isNotBlank()) { Text("🖼️ Galería") }
                TextButton(onClick = { alListo(n.trim(), icono, true) }, enabled = n.isNotBlank()) { Text("📷 Sacar foto") }
            }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}

/** El documento a pantalla completa, fondo negro y brillo al máximo. Se desliza entre las fotos; dos dedos = zoom. */
@Composable
private fun VerDocumento(d: Documento, carpeta: File, alCerrar: () -> Unit, alSumarCamara: () -> Unit, alSumarGaleria: () -> Unit,
                         alRenombrar: (String) -> Unit, alBorrarFoto: (String) -> Unit, alBorrar: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var renombrar by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf(false) }
    val blanco = Color.White
    val gris = Color(0xFF2A2F3A)
    Dialog(onDismissRequest = alCerrar, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        /* ☀️ brillo al máximo mientras está abierto (al cerrar vuelve solo al de siempre) */
        val ventana = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(ventana) {
            ventana?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL } }
            onDispose { }
        }
        Column(Modifier.fillMaxSize().background(Color(0xFF111111)).systemBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✕", color = blanco, fontSize = 22.sp, modifier = Modifier.clip(CircleShape).clickable(onClick = alCerrar).padding(8.dp))
                Text(d.icono + " " + d.n, color = blanco, fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Box {
                    Text("⋮", color = blanco, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).clickable { menu = true }.padding(horizontal = 12.dp, vertical = 4.dp))
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text("✏️ Cambiar el nombre") }, onClick = { menu = false; renombrar = true })
                        DropdownMenuItem({ Text("🗑️ Borrar el documento", color = Color(0xFFE5484D)) }, onClick = { menu = false; borrar = true })
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            val cantidad by rememberUpdatedState(d.fotos.size)
            val paginas = rememberPagerState { cantidad }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (d.fotos.isEmpty()) Text("Todavía no tiene foto.\nSumale una abajo.", color = Color(0xFFAAAAAA), textAlign = TextAlign.Center)
                else {
                    var zoom by remember { mutableFloatStateOf(1f) }
                    var corrido by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                    LaunchedEffect(paginas.currentPage) { zoom = 1f; corrido = androidx.compose.ui.geometry.Offset.Zero }
                    HorizontalPager(paginas, Modifier.fillMaxSize(), userScrollEnabled = zoom <= 1.01f) { p ->
                        val img = rememberFoto(File(carpeta, d.fotos[p]), 2400)
                        val gesto = rememberTransformableState { cambio, mov, _ ->
                            zoom = (zoom * cambio).coerceIn(1f, 5f)
                            corrido = if (zoom <= 1.01f) androidx.compose.ui.geometry.Offset.Zero else corrido + mov * zoom
                        }
                        Box(Modifier.fillMaxSize().transformable(gesto, canPan = { zoom > 1.01f })
                            .pointerInput(Unit) { detectTapGestures(onDoubleTap = {
                                if (zoom > 1.01f) { zoom = 1f; corrido = androidx.compose.ui.geometry.Offset.Zero } else { zoom = 2.5f }
                            }) },
                            contentAlignment = Alignment.Center) {
                            if (img == null) CircularProgressIndicator(color = blanco)
                            else Image(img, d.n, Modifier.fillMaxSize().graphicsLayer {
                                val actual = if (p == paginas.currentPage) zoom else 1f
                                scaleX = actual; scaleY = actual
                                if (p == paginas.currentPage) { translationX = corrido.x; translationY = corrido.y }
                            }, contentScale = ContentScale.Fit)
                        }
                    }
                }
            }
            if (d.fotos.size > 1) Text(d.fotos.indices.joinToString(" ") { if (it == paginas.currentPage) "●" else "○" } + "   deslizá para ver la otra",
                color = Color(0xFFAAAAAA), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Text("🔍 Dos dedos o doble toque para el zoom", color = Color(0xFFAAAAAA), fontSize = 12.5.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonOscuro("📷 Otra foto", gris, Modifier.weight(1f), alSumarCamara)
                BotonOscuro("🖼️ De la galería", gris, Modifier.weight(1f), alSumarGaleria)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonOscuro("↗️ Compartir", gris, Modifier.weight(1f)) {
                    val f = d.fotos.getOrNull(paginas.currentPage)?.let { File(carpeta, it) } ?: return@BotonOscuro
                    runCatching {
                        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".archivos", f)
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/jpeg")
                            .putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), d.n))
                    }
                }
                if (d.fotos.isNotEmpty()) BotonOscuro("🗑️ Sacar esta foto", gris, Modifier.weight(1f)) {
                    d.fotos.getOrNull(paginas.currentPage)?.let(alBorrarFoto)
                }
            }
        }
        if (renombrar) DialogoTexto("Cambiar el nombre", "Nombre", inicial = d.n, alCerrar = { renombrar = false }) { alRenombrar(it); renombrar = false }
        if (borrar) AlertDialog(onDismissRequest = { borrar = false },
            title = { Text("¿Borrar ${d.n}?", fontWeight = FontWeight.Bold) },
            text = { Text("Se borran sus fotos de la app (las de tu galería no se tocan).") },
            confirmButton = { TextButton(onClick = { borrar = false; alBorrar() }) { Text("Borrar", color = Color(0xFFE5484D)) } },
            dismissButton = { TextButton(onClick = { borrar = false }) { Text("No") } })
    }
}

@Composable
private fun BotonOscuro(texto: String, fondo: Color, modifier: Modifier, alTocar: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(fondo).clickable(onClick = alTocar).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(texto, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}
