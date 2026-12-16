package com.miplata.vacaciones

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.InformeViaje
import com.miplata.kotlin.nucleo.LeerPrecio
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.cotizacionesGuardadas
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.horaCotizacion
import com.miplata.kotlin.ui.montoMoneda
import java.util.concurrent.Executors

/* 📷 Cámara conversora: apuntás a un precio en la moneda de allá y te dice cuánto te sale en pesos, PAGANDO EN EFECTIVO.
   Todo en el teléfono: el lector de texto viene adentro de la app y usa las cotizaciones guardadas (anda sin señal). */

/** Lo que sale 1 unidad de la moneda de allá, en efectivo. 0 = no se sabe. */
data class CuentasEfectivo(
    val moneda: String,
    val pesosAca: Double,        // comprada en una casa de cambio de acá con pesos
    val acaEstimado: Boolean,
    val porDolarAlla: Double,    // cuánta moneda de allá te dan por 1 dólar en una casa de cambio de allá
    val dolar: Double,           // el dólar oficial (lo que te sale comprar dólares en el banco)
) {
    fun conPesosAca(n: Double) = n * pesosAca
    fun enDolares(n: Double) = if (porDolarAlla > 0) n / porDolarAlla else 0.0
    fun dolaresEnPesos(n: Double) = enDolares(n) * dolar
}

fun cuentasEfectivo(ctx: Context, moneda: String): CuentasEfectivo {
    val p = ctx.getSharedPreferences("divisas", Context.MODE_PRIVATE)
    val cot = cotizacionesGuardadas(ctx)
    val aca = p.getString("aca_$moneda", null)?.toDoubleOrNull()
    val cruce = cot?.pesos(moneda)?.takeIf { it > 0 }
    val alla = p.getString("alla_$moneda", null)?.toDoubleOrNull() ?: cot?.let { runCatching { Divisas.porDolarCasa(moneda, it) }.getOrNull() } ?: 0.0
    return CuentasEfectivo(moneda, aca ?: cruce?.let { it * (1 + InformeViaje.MARGEN_CASA_ACA) } ?: 0.0, aca == null,
        alla, cot?.oficial ?: 0.0)
}

private fun tienePermiso(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** La cámara a pantalla completa. [alAnotar] (nombre, monto en la moneda de allá, pesos) = anotarlo en "Lo que ya gastaron". */
@Composable
fun CamaraPrecios(moneda: String, alCerrar: () -> Unit, alAnotar: ((String, Double, String, Double) -> Unit)? = null) {
    val ctx = LocalContext.current
    var permiso by remember { mutableStateOf(tienePermiso(ctx)) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> permiso = ok; if (!ok) alCerrar() }
    LaunchedEffect(Unit) { if (!permiso) pedir.launch(Manifest.permission.CAMERA) }
    val cuentas = remember(moneda) { cuentasEfectivo(ctx, moneda) }
    val hora = remember { horaCotizacion(ctx) }
    var congelado by remember { mutableStateOf<Pair<Bitmap?, Double>?>(null) }

    Dialog(onDismissRequest = alCerrar, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val c = congelado
            when {
                c != null -> Congelado(c.first, c.second, cuentas, hora, otro = { congelado = null }, alCerrar = alCerrar,
                    alAnotar = alAnotar?.let { f -> { nombre: String -> f(nombre, c.second, moneda, cuentas.conPesosAca(c.second)); alCerrar() } })
                permiso -> EnVivo(cuentas, hora, alCerrar) { foto, n -> congelado = foto to n }
                else -> Text("Para leer precios necesito permiso para usar la cámara.", color = Color.White,
                    modifier = Modifier.align(Alignment.Center).padding(30.dp), textAlign = TextAlign.Center)
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun EnVivo(cuentas: CuentasEfectivo, hora: String, alCerrar: () -> Unit, alCongelar: (Bitmap?, Double) -> Unit) {
    val ctx = LocalContext.current
    val ciclo = LocalLifecycleOwner.current
    val vista = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var tam by remember { mutableStateOf(IntSize.Zero) }
    var precio by remember { mutableStateOf<Double?>(null) }
    var marca by remember { mutableStateOf<Pair<Offset, Size>?>(null) }   // dónde está el precio elegido (en la pantalla)
    var camara by remember { mutableStateOf<Camera?>(null) }
    var linterna by remember { mutableStateOf(false) }
    val estable = remember { LeerPrecio.Estable(2) }

    DisposableEffect(Unit) {
        val hilo = Executors.newSingleThreadExecutor()
        val lector = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val futuro = ProcessCameraProvider.getInstance(ctx)
        futuro.addListener({
            val prov = futuro.get()
            val vistaPrevia = Preview.Builder().build().also { it.setSurfaceProvider(vista.surfaceProvider) }
            val analisis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analisis.setAnalyzer(hilo) { img ->
                val media = img.image ?: run { img.close(); return@setAnalyzer }
                val rot = img.imageInfo.rotationDegrees
                val (w, h) = if (rot == 90 || rot == 270) img.height to img.width else img.width to img.height
                lector.process(InputImage.fromMediaImage(media, rot))
                    .addOnSuccessListener { t ->
                        val vw = vista.width.toFloat(); val vh = vista.height.toFloat()
                        if (vw <= 0 || vh <= 0) return@addOnSuccessListener
                        /* la vista muestra la imagen recortada (FILL_CENTER): pasamos cada renglón a coordenadas de pantalla */
                        val esc = maxOf(vw / w, vh / h); val dx = (w * esc - vw) / 2; val dy = (h * esc - vh) / 2
                        val vistos = t.textBlocks.flatMap { it.lines }.mapNotNull { l ->
                            val b = l.boundingBox ?: return@mapNotNull null
                            LeerPrecio.Visto(l.text, (b.exactCenterX() * esc - dx) / vw, (b.exactCenterY() * esc - dy) / vh, b.height() * esc / vh) to b
                        }
                        val n = estable.ver(LeerPrecio.elegir(vistos.map { it.first }))
                        precio = n
                        marca = n?.let { m -> vistos.firstOrNull { v -> LeerPrecio.precios(v.first.texto).any { it.monto == m } }?.second?.let { b ->
                            Offset(b.left * esc - dx, b.top * esc - dy) to Size(b.width() * esc, b.height() * esc) } }
                    }
                    .addOnCompleteListener { img.close() }
            }
            runCatching {
                prov.unbindAll()
                camara = prov.bindToLifecycle(ciclo, CameraSelector.DEFAULT_BACK_CAMERA, vistaPrevia, analisis)
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { runCatching { futuro.get().unbindAll() }; lector.close(); hilo.shutdown() }
    }

    Box(Modifier.fillMaxSize().onSizeChanged { tam = it }) {
        AndroidView({ vista }, Modifier.fillMaxSize())
        /* el recuadro del medio (oscurece alrededor) y el precio encontrado */
        Canvas(Modifier.fillMaxSize()) {
            val bw = size.width * 0.62f; val bh = 120.dp.toPx()
            val tl = Offset((size.width - bw) / 2, size.height * 0.45f - bh / 2)
            val sombra = Color.Black.copy(alpha = 0.35f)
            drawRect(sombra, Offset.Zero, Size(size.width, tl.y))
            drawRect(sombra, Offset(0f, tl.y + bh), Size(size.width, size.height - tl.y - bh))
            drawRect(sombra, Offset(0f, tl.y), Size(tl.x, bh))
            drawRect(sombra, Offset(tl.x + bw, tl.y), Size(size.width - tl.x - bw, bh))
            drawRoundRect(Color.White, tl, Size(bw, bh), CornerRadius(14.dp.toPx()), style = Stroke(3.dp.toPx()))
            marca?.let { (o, s) ->
                val pad = 6.dp.toPx()
                drawRoundRect(Color(0xFF2FD08A), Offset(o.x - pad, o.y - pad), Size(s.width + 2 * pad, s.height + 2 * pad), CornerRadius(10.dp.toPx()), style = Stroke(3.dp.toPx()))
            }
        }
        /* arriba */
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Redondo("✕") { alCerrar() }
            Spacer(Modifier.weight(1f))
            Text("${Divisas.moneda(cuentas.moneda).bandera} ${cuentas.moneda} → 🇦🇷 ARS · 💵 efectivo", color = Color.White, fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 12.dp, vertical = 7.dp))
            Spacer(Modifier.weight(1f))
            Redondo(if (linterna) "💡" else "🔦") { linterna = !linterna; camara?.cameraControl?.enableTorch(linterna) }
        }
        /* la cuenta, abajo del recuadro */
        Column(Modifier.align(Alignment.TopCenter).padding(top = with(androidx.compose.ui.platform.LocalDensity.current) { (tam.height * 0.45f).toDp() } + 76.dp)
            .padding(horizontal = 16.dp).fillMaxWidth()) {
            val n = precio
            if (n == null) Text("Poné el precio adentro del recuadro", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(12.dp))
            else Burbuja(n, cuentas, hora)
        }
        /* abajo: congelar */
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 26.dp)
            .size(76.dp).clip(CircleShape).border(5.dp, Color.White, CircleShape).background(Color.White.copy(alpha = if (precio != null) 0.45f else 0.15f))
            .clickable(enabled = precio != null) { precio?.let { alCongelar(runCatching { vista.bitmap }.getOrNull(), it) } })
    }
}

@Composable
private fun Redondo(t: String, alTocar: () -> Unit) =
    Box(Modifier.size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = alTocar), contentAlignment = Alignment.Center) {
        Text(t, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }

/** La tarjetita blanca de la cámara: grande lo que sale con lo comprado acá, chico con dólares cambiados allá. */
@Composable
private fun Burbuja(n: Double, c: CuentasEfectivo, hora: String) {
    val k = LocalColores.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text("${Divisas.moneda(c.moneda).bandera} Leí ${montoMoneda(n, c.moneda)}" + if (hora.isNotBlank()) " · cotización del $hora" else "",
            fontSize = 13.sp, color = Color(0xFF6B7486), fontWeight = FontWeight.Bold)
        if (c.pesosAca > 0) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("ARS " + dinero(c.conPesosAca(n)), fontSize = 34.sp, fontWeight = FontWeight.Black, color = Color(0xFF1B2230))
                Text("  pesos argentinos", fontSize = 14.sp, color = Color(0xFF6B7486), fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
            }
            Text("🏦 Con los ${c.moneda} comprados en Mendoza" + if (c.acaEstimado) " (estimado)" else "", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF12A366), modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFE6F7EF)).padding(horizontal = 9.dp, vertical = 3.dp))
        }
        if (c.porDolarAlla > 0) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("💵 Con dólares cambiados allá", fontSize = 15.sp, color = Color(0xFF1B2230), modifier = Modifier.weight(1f))
                Text("US$ " + "%.1f".format(c.enDolares(n)).replace('.', ',') + if (c.dolar > 0) " · ARS ${dinero(c.dolaresEnPesos(n))}" else "",
                    fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1B2230))
            }
        }
        if (c.pesosAca <= 0 && c.porDolarAlla <= 0) Text("Falta la cotización: cargala en Cambio.", color = k.naranja, fontSize = 14.sp)
    }
}

/** Después de tocar el botón blanco: la foto quieta y las cuentas en efectivo. */
@Composable
private fun Congelado(foto: Bitmap?, n: Double, c: CuentasEfectivo, hora: String, otro: () -> Unit, alCerrar: () -> Unit, alAnotar: ((String) -> Unit)?) {
    val k = LocalColores.current
    var nombre by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(k.fondo).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Redondo("✕", alCerrar)
            Text("  ${montoMoneda(n, c.moneda)}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
        }
        if (foto != null) Image(foto.asImageBitmap(), null, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop)
        Caja {
            Etiqueta("Te sale en pesos argentinos (efectivo)", ayuda = "🏦 Comprados en Mendoza: el precio × lo que te cobra la casa de cambio de acá por cada ${c.moneda}" +
                (if (c.acaEstimado) " (estimado: oficial + ${(InformeViaje.MARGEN_CASA_ACA * 100).toInt()}%; cargá el real en Cambio)" else "") +
                ".\n\n💵 Dólares cambiados allá: el precio ÷ lo que te dan por 1 dólar en una casa de cambio de allá, y esos dólares al oficial del banco." +
                if (hora.isNotBlank()) "\n\nCotización guardada el $hora." else "")
            if (c.pesosAca > 0) Fila("🏦 ${c.moneda} comprados en Mendoza", "ARS " + dinero(c.conPesosAca(n)),
                "pesos argentinos · a ARS $" + "%.2f".format(c.pesosAca).replace('.', ',') + " cada uno" + if (c.acaEstimado) " · estimado" else "", colorMonto = k.bien, grande = true)
            if (c.porDolarAlla > 0) {
                Fila("💵 Dólares cambiados allá", "US$ " + "%.2f".format(c.enDolares(n)).replace('.', ','), "US$ 1 = ${montoMoneda(c.porDolarAlla, c.moneda)} allá")
                if (c.dolar > 0) Fila("     en pesos argentinos", "ARS " + dinero(c.dolaresEnPesos(n)), "dólar oficial ARS ${dinero(c.dolar)}", linea = false)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonSuave("📷 Otro precio", Modifier.weight(1f), alTocar = otro)
        }
        if (alAnotar != null) Caja {
            Etiqueta("＋ Anotar en lo que ya gastaron")
            androidx.compose.material3.OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("¿Qué es? (cafetera, almuerzo…)") })
            BotonFuerte("Anotar ${montoMoneda(n, c.moneda)}") { alAnotar(nombre.trim().ifEmpty { "Compra" }) }
        }
        Text("Usa las cotizaciones guardadas en el teléfono: anda sin internet.", fontSize = 12.sp, color = k.suave)
    }
}

/** El botón grande de arriba de Cambio. */
@Composable
fun BotonCamara(alTocar: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFF7A45), Color(0xFFE8487E), Color(0xFF8A4BE0))))
        .clickable(onClick = alTocar).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Text("📷", fontSize = 26.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text("Apuntá a un precio", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            Text("Lo leo con la cámara y te lo paso a pesos (efectivo)", color = Color.White.copy(alpha = 0.95f), fontSize = 13.5.sp)
        }
    }
}
