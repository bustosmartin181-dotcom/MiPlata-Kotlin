package com.miplata.vacaciones

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.DondeCargo
import com.miplata.kotlin.nucleo.DondeCargo.Estacion
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.NaftaRuta
import com.miplata.kotlin.nucleo.PeajesRuta
import com.miplata.kotlin.nucleo.PlanCarga
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.Viaje
import com.miplata.kotlin.nucleo.ViajeMarcado
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.textoMonto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/* 🗺️ El mapita y ⛽ ¿Dónde cargo? (maqueta en /vacaciones/mapita-bencina).
   - Con internet (wifi o datos): se bajan una vez las estaciones de la ruta con sus precios (DondeCargo.bajar) y quedan guardadas.
   - En la ruta: el GPS dice dónde estás; el "cuentakilómetros" (Seguimiento) cuenta los km desde la última carga.
   - "Ya cargué" anota la carga, vuelve a medir los km/l de verdad del auto y mueve el punto de carga.
   Lo guardado va en prefs "mapita", por viaje: m = el mapa, c = las cargas, r = cuánto tenía el tanque y en qué km del GPS. */

/** Lo guardado de cada viaje para el mapita. */
object Tanqueo {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("mapita", Context.MODE_PRIVATE)
    private fun clave(v: Vacaciones) = (v.destino.trim() + "|" + v.fechaIda).hashCode().toString()

    fun mapa(ctx: Context, v: Vacaciones): DondeCargo.Mapa? =
        prefs(ctx).getString("m" + clave(v), null)?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }?.let { DondeCargo.Mapa.desde(it) }
    fun guardarMapa(ctx: Context, v: Vacaciones, m: DondeCargo.Mapa, avisos: List<String>) =
        prefs(ctx).edit().putString("m" + clave(v), m.aJson().toString()).putString("a" + clave(v), avisos.joinToString("\n")).apply()
    fun avisos(ctx: Context, v: Vacaciones): List<String> = prefs(ctx).getString("a" + clave(v), null)?.lines()?.filter { it.isNotBlank() }.orEmpty()

    fun cargas(ctx: Context, v: Vacaciones): List<DondeCargo.Carga> = runCatching {
        Json.parseToJsonElement(prefs(ctx).getString("c" + clave(v), null) ?: return emptyList()).jsonArray.map {
            val a = it.jsonArray
            DondeCargo.Carga(a[0].jsonPrimitive.double, a[1].jsonPrimitive.double, a[2].jsonPrimitive.boolean,
                a.getOrNull(3)?.jsonPrimitive?.doubleOrNull, a.getOrNull(4)?.jsonPrimitive?.booleanOrNull ?: true)
        }
    }.getOrDefault(emptyList())
    fun sumarCarga(ctx: Context, v: Vacaciones, c: DondeCargo.Carga) {
        val l = cargas(ctx, v) + c
        prefs(ctx).edit().putString("c" + clave(v), JsonArray(l.map { JsonArray(listOf(JsonPrimitive(it.odo), JsonPrimitive(it.litros), JsonPrimitive(it.lleno), JsonPrimitive(it.km), JsonPrimitive(it.ida))) }).toString()).apply()
    }

    /** (dónde estaba, litros que tenía el tanque ahí). null = todavía no se sabe. Guardado: "km del GPS;litros;km de la ruta;ida". */
    fun ref(ctx: Context, v: Vacaciones): Pair<DondeCargo.Marca, Double>? {
        val p = (prefs(ctx).getString("r" + clave(v), null) ?: return null).split(';')
        return DondeCargo.Marca(p.getOrNull(0)?.toDoubleOrNull() ?: return null, p.getOrNull(2)?.toDoubleOrNull(), p.getOrNull(3) != "vuelta") to
            (p.getOrNull(1)?.toDoubleOrNull() ?: return null)
    }
    fun guardarRef(ctx: Context, v: Vacaciones, m: DondeCargo.Marca, litros: Double) =
        prefs(ctx).edit().putString("r" + clave(v), "${m.odo};$litros;${m.km ?: ""};${if (m.ida) "ida" else "vuelta"}").apply()

    /** El viaje que se está haciendo: el compartido con Mariela si tiene estaciones guardadas; si no, el que está abierto. */
    fun viaje(ctx: Context): Vacaciones {
        val o = Datos(ctx).crudo
        val codigo = ctx.getSharedPreferences("compartir", Context.MODE_PRIVATE).getString("codigo", "") ?: ""
        return ViajeMarcado.viaje(o, codigo)?.takeIf { mapa(ctx, it) != null } ?: Vacaciones.desde(o)
    }

    /** Ida o vuelta elegido a mano (null = según la fecha). */
    fun sentido(ctx: Context, v: Vacaciones): Boolean? = prefs(ctx).getString("s" + clave(v), null)?.let { it == "ida" }
    fun guardarSentido(ctx: Context, v: Vacaciones, ida: Boolean?) =
        prefs(ctx).edit().apply { if (ida == null) remove("s" + clave(v)) else putString("s" + clave(v), if (ida) "ida" else "vuelta") }.apply()

    /** Cuántos km van a andar paseando allá (de fábrica 100). Cuenta para dónde cargar, de ida y de vuelta. */
    fun paseo(ctx: Context, v: Vacaciones): Double = prefs(ctx).getFloat("p" + clave(v), PlanCarga.PASEO.toFloat()).toDouble()
    fun guardarPaseo(ctx: Context, v: Vacaciones, km: Double) = prefs(ctx).edit().putFloat("p" + clave(v), km.toFloat()).apply()
}

/** Todo lo que hace falta para el mapita y el consejo, calculado de lo guardado + el GPS. */
class Situacion(val mapa: DondeCargo.Mapa?, val pos: Pair<Double, Double>?, val km: Double?, val lejos: Double, val ida: Boolean,
                val litros: Double?, val tanque: Double, val kml: Double, val kmlPlan: Double, val real: Pair<Double, Double>?,
                val desdeCarga: Double?, val consejo: DondeCargo.Consejo?, val precioLocal: (Estacion) -> Double, val moneda: String,
                val pesosPorLocal: Double, val avisos: List<String>, val siguiendo: Boolean, val marca: DondeCargo.Marca)

fun situacion(ctx: Context, v: Vacaciones, pos: Pair<Double, Double>?, hoy: String): Situacion {
    val vj = v.viaje ?: Viaje()
    val m = Tanqueo.mapa(ctx, v)
    val tanque = vj.tanque.takeIf { it > 0 } ?: 45.0
    val kmlPlan = vj.kmPorLitro.takeIf { it > 0 } ?: Viaje.KML_DUNA
    val cargas = Tanqueo.cargas(ctx, v)
    /* ⛰️ km/l siempre es el del llano: lo que se sube y se baja lo cuenta kmPlanos, solo, con el lugar donde está el auto */
    val planos = { a: DondeCargo.Carga, b: DondeCargo.Carga -> DondeCargo.kmPlanos(m, a.marca, b.marca, Tanqueo.paseo(ctx, v)) }
    val kml = DondeCargo.kmPorLitro(kmlPlan, cargas, planos)
    val ida = Tanqueo.sentido(ctx, v) ?: !(v.fechaVuelta.isNotBlank() && hoy >= v.fechaVuelta)
    val pesosPorLocal = aPesosDe(ctx, v).pesosPorLocal
    val precioAr = vj.precioLitro.takeIf { it > 0 } ?: Viaje.SUPER_ESTIMADA
    val precioCl = vj.precioAfuera.takeIf { it > 0 } ?: PeajesRuta.BENCINA_CL
    val precioLocal: (Estacion) -> Double = { e -> e.precio.takeIf { it > 0 } ?: if (e.pais == "AR") precioAr else precioCl }
    val (km, lejos) = if (m != null && pos != null) m.ubicar(pos.first, pos.second) else (null to Double.MAX_VALUE)
    val marca = DondeCargo.Marca(Seguimiento.odo(ctx), km?.takeIf { lejos < 30 }, ida)
    val ref = Tanqueo.ref(ctx, v)
    val litros = ref?.let { (desde, tenia) -> DondeCargo.litrosAhora(tenia, DondeCargo.kmPlanos(m, desde, marca, Tanqueo.paseo(ctx, v)), kml, tanque) }
    /* los km de verdad desde la última carga: los del GPS o, si estuvo apagado, los de la ruta */
    val desdeCarga = ref?.let { (desde, _) -> val a = desde.km; val b = marca.km
        max(max(0.0, marca.odo - desde.odo), if (a != null && b != null && desde.ida == ida && (b > a) == ida) abs(b - a) else 0.0) }
    val consejo = if (m != null && km != null && litros != null) DondeCargo.aconsejar(m, km, ida, litros, kml, tanque,
        precioEnPesos = { e -> if (e.pais == "AR") precioLocal(e) else precioLocal(e) * pesosPorLocal }, idaYVuelta = vj.idaYVuelta,
        paseo = Tanqueo.paseo(ctx, v)) else null
    return Situacion(m, pos, km, lejos, ida, litros, tanque, kml, kmlPlan, DondeCargo.kmPorLitroReal(cargas, planos),
        desdeCarga, consejo, precioLocal, v.moneda.ifBlank { "CLP" }, pesosPorLocal, Tanqueo.avisos(ctx, v),
        Seguimiento.prendido(ctx), marca)
}

/** Dónde está el teléfono, en vivo mientras la pantalla está abierta (GPS y red). Sin permiso: lo último que marcó el seguimiento. */
@SuppressLint("MissingPermission")
@Composable
fun rememberUbicacion(permiso: Boolean): State<Pair<Double, Double>?> {
    val ctx = LocalContext.current
    val estado = remember { mutableStateOf(Seguimiento.ultimo(ctx)?.let { it.first to it.second }) }
    DisposableEffect(permiso) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val oyente = LocationListener { l -> estado.value = l.latitude to l.longitude }
        if (permiso) {
            runCatching {
                listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                    .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
                    ?.let { if (estado.value == null) estado.value = it.latitude to it.longitude }
            }
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { p ->
                runCatching { if (lm.isProviderEnabled(p)) lm.requestLocationUpdates(p, 3_000L, 10f, oyente, Looper.getMainLooper()) }
            }
        }
        onDispose { runCatching { lm.removeUpdates(oyente) } }
    }
    return estado
}

private fun tienePermisoGps(ctx: Context) = Seguimiento.tienePermiso(ctx)

/** "Llevame": abre Google Maps con el camino hasta la estación (sin internet también, si bajaste la zona en Maps). */
fun llevarA(ctx: Context, lat: Double, lon: Double) {
    val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$lat,$lon")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lon")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(nav) }.onFailure { runCatching { ctx.startActivity(web) } }
}

private fun litrosTxt(l: Double) = Math.round(l).toString()
internal fun kmTxt(k: Double) = if (k < 10) "%.1f".format(k).replace('.', ',') else k.toLong().toString()

/** El precio de una estación para mostrar: "súper $ 2.150" o "93 a CLP 1.492". */
internal fun precioTxt(s: Situacion, e: Estacion): String {
    val p = s.precioLocal(e)
    val conDato = e.precio > 0
    return if (e.pais == "AR") "súper ${dinero(p)}" + (if (conDato) "" else " (plan)")
    else "93 a ${montoMoneda(p, s.moneda)}" + (if (conDato) "" else " (plan)")
}

/* ============================ 🗺️ el dibujo ============================ */

/**
 * La ruta dibujada (sin calles: anda sin internet). Gris = lo que falta; rosa = lo que ya hiciste;
 * puntitos = estaciones; verde = la que te conviene; 🚗 = dónde estás.
 */
@Composable
fun Mapita(m: DondeCargo.Mapa, km: Double?, pos: Pair<Double, Double>?, ida: Boolean, recomendada: Estacion?, alto: Dp = 230.dp) {
    val k = LocalColores.current
    val medidor = rememberTextMeasurer()
    val rosa = Color(0xFFE8487E); val violeta = Color(0xFF8A4BE0); val verde = k.bien
    val etiqueta = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = k.texto)
    Canvas(Modifier.fillMaxWidth().height(alto).clip(RoundedCornerShape(16.dp))
        .background(Brush.verticalGradient(if (k.oscuro) listOf(Color(0xFF182033), Color(0xFF1E1A30)) else listOf(Color(0xFFEAF3FF), Color(0xFFF4F0FF))))) {
        val pts = m.puntos
        if (pts.size < 2) return@Canvas
        val latMed = pts.sumOf { it.first } / pts.size
        val c = cos(Math.toRadians(latMed))
        val extra = pos?.takeIf { m.ubicar(it.first, it.second).second < 60 }
        val todos = pts + listOfNotNull(extra)
        val minX = todos.minOf { it.second * c }; val maxX = todos.maxOf { it.second * c }
        val minY = todos.minOf { -it.first }; val maxY = todos.maxOf { -it.first }
        val borde = 26.dp.toPx()
        val esc = min((size.width - 2 * borde) / max(maxX - minX, 1e-6), (size.height - 2 * borde) / max(maxY - minY, 1e-6))
        val ox = (size.width - (maxX - minX) * esc) / 2; val oy = (size.height - (maxY - minY) * esc) / 2
        fun aPunto(lat: Double, lon: Double) = Offset((ox + (lon * c - minX) * esc).toFloat(), (oy + (-lat - minY) * esc).toFloat())
        fun camino(desde: Int, hasta: Int) = Path().apply {
            for (i in desde..hasta) { val p = aPunto(pts[i].first, pts[i].second); if (i == desde) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        }
        drawPath(camino(0, pts.lastIndex), k.suave.copy(alpha = 0.35f), style = Stroke(9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        /* lo que ya hiciste: de ida, desde casa hasta donde estás; de vuelta, desde el destino hasta donde estás */
        if (km != null) {
            val i = m.acum.indexOfFirst { it >= km }.let { if (it < 0) pts.lastIndex else it }
            if (ida && i > 0) drawPath(camino(0, i), rosa, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (!ida && i < pts.lastIndex) drawPath(camino(i, pts.lastIndex), rosa, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        /* las estaciones */
        m.estaciones.forEach { e ->
            val p = aPunto(e.lat, e.lon)
            drawCircle(k.tarjeta, 3.6.dp.toPx(), p); drawCircle(k.texto.copy(alpha = 0.6f), 3.6.dp.toPx(), p, style = Stroke(1.6.dp.toPx()))
        }
        fun cartel(t: String, p: Offset, color: Color = k.tarjeta, texto: Color = k.texto, arriba: Boolean = true) {
            val r = medidor.measure(t, etiqueta.copy(color = texto))
            val w = r.size.width + 10.dp.toPx(); val h = r.size.height + 4.dp.toPx()
            val x = (p.x - w / 2).coerceIn(2f, size.width - w - 2f)
            val y = (if (arriba) p.y - h - 8.dp.toPx() else p.y + 8.dp.toPx()).coerceIn(2f, size.height - h - 2f)
            drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(7.dp.toPx()))
            drawText(r, topLeft = Offset(x + 5.dp.toPx(), y + 2.dp.toPx()))
        }
        /* la frontera */
        if (m.kmFrontera > 0) {
            val i = m.acum.indexOfFirst { it >= m.kmFrontera }.takeIf { it >= 0 }
            i?.let { val p = aPunto(pts[it].first, pts[it].second)
                drawLine(violeta, p.copy(y = p.y - 14.dp.toPx()), p.copy(y = p.y + 14.dp.toPx()), 3.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f)))
                cartel("🇦🇷|🇨🇱", p, violeta, Color.White) }
        }
        val ini = aPunto(pts.first().first, pts.first().second); val fin = aPunto(pts.last().first, pts.last().second)
        drawCircle(k.texto, 6.dp.toPx(), ini); drawCircle(rosa, 6.dp.toPx(), fin)
        cartel("🏠 " + m.desde.substringBefore(',').take(18), ini, arriba = false)
        cartel("🏖️ " + m.hasta.substringBefore(',').take(18), fin)
        recomendada?.let { e -> val p = aPunto(e.lat, e.lon)
            drawCircle(k.tarjeta, 7.dp.toPx(), p); drawCircle(verde, 7.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            cartel("⛽ " + e.lugar.ifBlank { e.nombre }.take(18), p, verde, Color.White) }
        /* el autito */
        pos?.let { (la, lo) ->
            val p = aPunto(la, lo)
            if (p.x in 0f..size.width && p.y in 0f..size.height) {
                drawCircle(rosa.copy(alpha = 0.18f), 22.dp.toPx(), p); drawCircle(rosa.copy(alpha = 0.45f), 22.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
                val r = medidor.measure("🚗", TextStyle(fontSize = 22.sp))
                drawText(r, topLeft = Offset(p.x - r.size.width / 2, p.y - r.size.height / 2))
            }
        }
    }
}

/** La barrita del tanque: "⛽ Tanque ▬▬▬── ≈ 19 L". */
@Composable
private fun BarraTanque(s: Situacion) {
    val k = LocalColores.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("⛽ Tanque", fontSize = 13.5.sp, color = k.texto)
        Spacer(Modifier.width(8.dp))
        val f = ((s.litros ?: 0.0) / s.tanque).toFloat().coerceIn(0f, 1f)
        Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(k.campo)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(RoundedCornerShape(6.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFFF5A524), if (f < 0.2f) k.rojo else k.bien))))
        }
        Spacer(Modifier.width(8.dp))
        Text(s.litros?.let { "≈ ${litrosTxt(it)} L" } ?: "¿?", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = k.texto)
    }
}

private fun lineaConsumo(s: Situacion): String {
    val partes = ArrayList<String>()
    s.desdeCarga?.let { partes += "Hiciste ${it.toLong()} km desde la última carga" + (if (s.siguiendo) " (contados por GPS)." else ".") }
    val kmlTxt = "%.1f".format(s.kml).replace('.', ',')
    partes += if (s.real != null) "🚗 Tu auto está haciendo $kmlTxt km/l en llano (medido con tus cargas; el plan decía ${"%.1f".format(s.kmlPlan).replace('.', ',')})."
        else "🚗 Se cuenta con $kmlTxt km/l en llano (el del plan) hasta que cargues lleno dos veces."
    /* ⛰️ lo que gasta en el pedazo de ruta donde está ahora */
    val m = s.mapa; val km = s.km
    if (m != null && m.conRelieve) {
        val b = km?.takeIf { s.lejos < 30 }?.let { if (s.ida) min(m.total, it + 2) else max(0.0, it - 2) }
        val f = if (km != null && b != null && abs(b - km) > 0.5) m.planos(km, b) / abs(b - km) else 1.0
        val ahora = "≈ ${"%.1f".format(s.kml / f).replace('.', ',')} km/l"
        partes += if (f > 1.05) "⛰️ Acá van en subida: se cuenta $ahora." else if (f < 0.97) "⬇️ Acá van en bajada: se cuenta $ahora."
            else "⛰️ En las subidas cuenta más gasto y en las bajadas menos. Lo hace sola."
    }
    return partes.joinToString("\n")
}

/* ============================ el bloque del panel ============================ */

/** 🗺️ Dónde vas · sin internet: el mapita, el tanque y el botón grande. */
@Composable
fun TarjetaMapita(v: Vacaciones, hoy: String, sincro: Sincro?, alAbrir: () -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val pos by rememberUbicacion(tienePermisoGps(ctx))
    var reloj by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); reloj++ } }   // el cuentakilómetros avanza solo
    val s = remember(v, pos, reloj) { situacion(ctx, v, pos, hoy) }
    LaunchedEffect(s.litros?.let { Math.round(it) }, s.km?.let { Math.round(it / 5) }, s.mapa?.fecha) { subirParaMariela(sincro, s) }
    Caja(alTocar = alAbrir) {
        Etiqueta("🗺️ Dónde vas · sin internet")
        val m = s.mapa
        if (m == null) {
            Text("Bajá una vez (con wifi o datos) las estaciones de tu ruta y el precio de cada una. Después el mapita y \"¿Dónde cargo?\" andan sin señal.",
                fontSize = 13.5.sp, color = k.suave)
        } else {
            MapaReal(m, s.km, s.pos, s.ida, s.consejo?.estacion, { e -> precioCorto(s, e) }, alto = 210.dp,
                interactivo = false, alTocarMapa = alAbrir)
            BarraTanque(s)
            Text(if (s.litros == null) "Tocá \"¿Dónde cargo?\" y marcá cuánto dice la aguja del tablero." else lineaConsumo(s),
                fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFF7A45), Color(0xFFE8487E), Color(0xFF8A4BE0))))
            .clickable(onClick = alAbrir).padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            Text(if (m == null) "📥 Bajar estaciones y precios" else "⛽ ¿Dónde cargo?", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
    }
}

/** 👫 La página de Mariela: el mapa (una vez) y cómo está el tanque (cuando cambia). Sin señal queda en cola. */
fun subirParaMariela(sincro: Sincro?, s: Situacion) {
    val sc = sincro ?: return
    val m = s.mapa ?: return
    runCatching { sc.subirEstado("mapa", m.aJson()) }
    val l = s.litros ?: return
    runCatching {
        sc.subirEstado("tanque", JsonObject(mapOf("l" to JsonPrimitive(Math.round(l * 10) / 10.0), "km" to JsonPrimitive(s.km ?: -1.0),
            "ida" to JsonPrimitive(s.ida), "t" to JsonPrimitive(System.currentTimeMillis()), "kml" to JsonPrimitive(Math.round(s.kml * 100) / 100.0),
            "tq" to JsonPrimitive(s.tanque), "mon" to JsonPrimitive(s.moneda), "ppl" to JsonPrimitive(s.pesosPorLocal),
            "pAR" to JsonPrimitive(s.precioLocal(Estacion("", 0.0, 0.0, 0.0, "AR"))),
            "pCL" to JsonPrimitive(s.precioLocal(Estacion("", 0.0, 0.0, 0.0, "CL"))))))
    }
}

/* ============================ la pantalla ============================ */

@Composable
fun PantallaCarga(e: EstadoViaje, v: Vacaciones, alAnotar: (Anotado) -> Unit, sincro: Sincro?, alVolver: () -> Unit, cabecera: Boolean = true) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var permiso by remember { mutableStateOf(tienePermisoGps(ctx)) }
    val pedirGps = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        permiso = r[Manifest.permission.ACCESS_FINE_LOCATION] == true || tienePermisoGps(ctx)
    }
    var seguirAlDarPermiso by remember { mutableStateOf(false) }
    val pedirAvisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> Seguimiento.arrancar(ctx) }
    LaunchedEffect(Unit) { if (!permiso) pedirGps.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    fun prenderSeguimiento() {
        if (!tienePermisoGps(ctx)) { seguirAlDarPermiso = true; pedirGps.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)); return }
        if (Build.VERSION.SDK_INT >= 33) pedirAvisos.launch(Manifest.permission.POST_NOTIFICATIONS) else Seguimiento.arrancar(ctx)
    }
    LaunchedEffect(permiso) { if (permiso && seguirAlDarPermiso) { seguirAlDarPermiso = false; prenderSeguimiento() } }

    val pos by rememberUbicacion(permiso)
    var reloj by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(4_000); reloj++ } }
    val s = remember(v, pos, reloj) { situacion(ctx, v, pos, e.hoy) }
    LaunchedEffect(s.litros?.let { Math.round(it) }, s.km?.let { Math.round(it / 5) }, s.mapa?.fecha) { subirParaMariela(sincro, s) }
    var bajando by remember { mutableStateOf(false) }
    /* mientras baja, la pantalla no se apaga: con la pantalla apagada Android le corta los datos móviles a la app */
    val vista = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(bajando) { vista.keepScreenOn = bajando; onDispose { vista.keepScreenOn = false } }
    var aviso by remember { mutableStateOf<String?>(null) }
    var cargue by remember { mutableStateOf<Estacion?>(null) }
    var cargueAbierto by remember { mutableStateOf(false) }
    var elegida by remember { mutableStateOf<Estacion?>(null) }
    var grande by remember { mutableStateOf(false) }
    /* si las estaciones ya están y el mapa con calles no, se empieza a guardar solo (con internet) */
    LaunchedEffect(s.mapa?.fecha, s.mapa?.puntos?.size) { s.mapa?.let { mm -> if (!MapaOffline.listo(ctx, mm)) MapaOffline.bajar(ctx, mm) } }

    fun bajar() {
        if (bajando) return
        bajando = true; aviso = "Midiendo la ruta y buscando las estaciones… (puede tardar un minuto)"
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                val ruta = Ruta.calcular(e.desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, e.destino.trim(), e.lugarDesde, e.lugarDestino)
                val pts = NaftaRuta.adelgazar(ruta.puntos, 1.0)
                val kf = runCatching { PeajesRuta.frontera(pts, ruta.kmIda) }.getOrNull()?.second ?: 0.0
                /* kmAr sale en km de la ruta medida; se pasa a la escala de los puntos guardados */
                val total = com.miplata.kotlin.nucleo.ViajeRuta.acumulado(pts).lastOrNull() ?: 0.0
                val kmF = if (kf > 0 && ruta.kmIda > 0 && total > 0) kf * total / ruta.kmIda else 0.0
                DondeCargo.bajar(pts, kmF, Ruta.corto(e.desde.ifBlank { Vacaciones.DESDE_FABRICA }), Ruta.corto(e.destino), Fechas.hoy(),
                    paisSinFrontera = if (v.fuera && v.moneda == "CLP") "CL" else "AR")
            } }
            bajando = false
            r.onSuccess { b ->
                Tanqueo.guardarMapa(ctx, v, b.mapa, b.avisos)
                MapaOffline.bajar(ctx, b.mapa)   // 🗺️ y el mapa con calles para sin señal
                aviso = "✅ Guardadas ${b.mapa.estaciones.size} estaciones de la ruta." + (if (b.avisos.isEmpty()) " Ya anda sin internet." else "")
                reloj++
            }.onFailure { aviso = "No pude bajar el mapa: ${it.message ?: "sin internet"}. Probá de nuevo en un rato." }
        }
    }

    if (cabecera) Cabecera("⛽ ¿Dónde cargo?", s.mapa?.let { "${it.desde.substringBefore(',')} → ${it.hasta.substringBefore(',')} · sin internet" }
        ?: "el mapita de tu ruta", alVolver)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val m = s.mapa
        if (m == null) {
            Caja {
                Etiqueta("📥 Primero, con internet (wifi o datos)")
                Text("La app mide tu ruta (hasta la puerta del alojamiento si pegaste el link de Google Maps en \"¿A dónde van?\"), " +
                    "busca todas las estaciones del camino y el precio de cada una, y lo guarda en el teléfono. Después anda sin señal.",
                    fontSize = 13.5.sp, color = k.suave, lineHeight = 18.sp)
                BotonFuerte("📥 Bajar estaciones y precios", cargando = bajando) { bajar() }
                aviso?.let { Text(it, fontSize = 13.sp, color = k.texto) }
            }
            return@Column
        }

        /* ---- 🗺️ el mapita ---- */
        Caja {
            MapaReal(m, s.km, s.pos, s.ida, s.consejo?.estacion, { e -> precioCorto(s, e) }, alto = 330.dp,
                interactivo = true, alTocar = { elegida = it })
            elegida?.let { est -> FichaEstacion(s, est, alLlevar = { llevarA(ctx, est.lat, est.lon) }, alCerrar = { elegida = null }) }
            BotonSuave("⤢ Ver el mapa grande") { grande = true }
            EstadoMapaOffline(m)
            BarraTanque(s)
            Text(lineaConsumo(s), fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true to "🚗 Ida", false to "🏠 Vuelta").forEach { (ida, t) ->
                    Opcion("", t, null, s.ida == ida, Modifier.weight(1f)) { Tanqueo.guardarSentido(ctx, v, ida); reloj++ }
                }
            }
            if (s.pos == null) Text(if (permiso) "📡 Buscando el GPS…" else "Para ver dónde estás, dale permiso de ubicación a Mis vacaciones.",
                fontSize = 12.5.sp, color = k.naranja)
            else if (s.lejos > 30 && s.lejos < Double.MAX_VALUE) Text("Estás a ${s.lejos.toLong()} km de la ruta guardada: el consejo cuenta desde el punto más cercano.",
                fontSize = 12.5.sp, color = k.naranja)
        }

        /* ---- ✅ el consejo ---- */
        val c = s.consejo
        when {
            s.litros == null -> Caja {
                Etiqueta("Primero: ¿cuánto marca la aguja?")
                Text("Tocá lo que ves en el tablero del auto. Desde ahí la app va descontando los km que hacés.", fontSize = 13.sp, color = k.suave)
                Aguja(s) { f -> Tanqueo.guardarRef(ctx, v, s.marca, f * s.tanque); reloj++ }
            }
            c == null -> Caja { Text(if (s.pos == null) "Esperando el GPS para decirte dónde cargar…" else "No pude ubicarte en la ruta.", color = k.suave) }
            else -> TarjetaConsejo(s, c, alLlevar = { est -> llevarA(ctx, est.lat, est.lon) },
                alCargue = { est -> cargue = est; cargueAbierto = true })
        }

        /* ---- ⛽ las que vienen ---- */
        if (c != null && c.otras.isNotEmpty()) Caja {
            Etiqueta("Otras estaciones adelante")
            c.otras.take(6).forEachIndexed { i, o ->
                Row(Modifier.fillMaxWidth().clickable { llevarA(ctx, o.e.lat, o.e.lon) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("⛽ ${o.e.titulo}", fontSize = 14.5.sp, color = k.texto)
                        Text("a ${kmTxt(o.kmHasta)} km · ${precioTxt(s, o.e)} · " + (if (o.llega) "llegás con ≈ ${litrosTxt(o.llegasCon)} L" else "no llegás"),
                            fontSize = 12.sp, color = k.suave)
                    }
                    Text(if (o.e == c.estacion) "✓" else if (o.llega) "›" else "✕", fontWeight = FontWeight.ExtraBold,
                        color = if (o.e == c.estacion) k.bien else if (o.llega) k.suave else k.rojo)
                }
                if (i < min(5, c.otras.lastIndex)) HorizontalDivider(color = k.linea)
            }
        }

        /* ---- la aguja ---- */
        if (s.litros != null) Caja {
            Etiqueta("¿Cuánto marca la aguja?")
            Text("Si no coincide con lo que calcula la app, tocá lo que ves en el tablero y se corrige solo. " +
                "Cada vez que tocás \"Ya cargué\", la app vuelve a medir cuántos km/l hace tu auto y mueve el punto de carga.",
                fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
            Aguja(s) { f -> Tanqueo.guardarRef(ctx, v, s.marca, f * s.tanque); reloj++ }
            BotonSuave("✓ Ya cargué (en otra estación)") { cargue = null; cargueAbierto = true }
        }

        /* ---- 📍 seguir el viaje ---- */
        Caja {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("📍 Seguir el viaje con GPS", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = k.texto)
                    Text(if (s.siguiendo) "Va solo, aunque apagues la pantalla: en la notificación ves cuánta nafta queda, y suena 12 km antes de donde conviene cargar. Al llegar se apaga solo."
                        else "El día que salen y el día que vuelven se prende solo al abrir la app. Manejando no hay que tocar nada.", fontSize = 12.5.sp, color = k.suave)
                }
                Switch(s.siguiendo, { on -> if (on) prenderSeguimiento() else Seguimiento.parar(ctx, aMano = true); alcance.launch { delay(600); reloj++ } })
            }
        }

        /* ---- de dónde salen los datos ---- */
        Caja {
            Etiqueta("Lo guardado")
            val ar = "AR" in m.precios; val cl = "CL" in m.precios
            Text("${m.estaciones.size} estaciones de la ruta, guardadas" + (if (m.fecha.length >= 10) " el ${Fechas.diaYMes(m.fecha)}" else "") + ".\n" +
                "Precios: Argentina ${if (ar) "✓ de cada estación (Secretaría de Energía)" else "del plan"} · " +
                "Chile ${if (cl) "✓ de cada estación (Bencina en Línea)" else "del plan"}.",
                fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
            s.avisos.forEach { Text("• $it", fontSize = 12.sp, color = k.naranja) }
            BotonSuave("🔄 Volver a bajar", cargando = bajando) { bajar() }
            aviso?.let { Text(it, fontSize = 12.5.sp, color = k.texto) }
        }
    }

    if (grande) s.mapa?.let { mg -> MapaGrande(mg, s.km, s.pos, s.ida, s.consejo?.estacion, { e -> precioCorto(s, e) },
        alTocar = { elegida = it; grande = false }, alCerrar = { grande = false }) }

    if (cargueAbierto) DialogoCargue(s, cargue ?: s.consejo?.estacion, v, alCerrar = { cargueAbierto = false }) { est, litros, lleno, monto, moneda, mariela, vence ->
        Tanqueo.sumarCarga(ctx, v, DondeCargo.Carga(s.marca.odo, litros, lleno, s.marca.km, s.marca.ida))
        Tanqueo.guardarRef(ctx, v, s.marca, if (lleno) s.tanque else min(s.tanque, (s.litros ?: 0.0) + litros))
        val parada = com.miplata.kotlin.nucleo.EnElCamino.paradaDeCarga(com.miplata.kotlin.nucleo.EnElCamino.paradas(v), moneda, s.ida, est?.titulo ?: "")
        if (monto > 0) alAnotar(Anotado("Nafta" + (est?.let { " · ${it.titulo}" } ?: ""), monto, moneda,
            if (mariela) pesosConTarjeta(v, monto, moneda) else aPesosDe(ctx, v).de(monto, moneda), e.hoy, tipo = "nafta", litros = litros, parada = parada,
            mariela = mariela, vence = if (mariela) vence else ""))
        cargueAbierto = false; reloj++
    }
}

/** Reserva · ¼ · ½ · ¾ · Lleno (marcada la más parecida a lo que calcula la app). */
@Composable
private fun Aguja(s: Situacion, alElegir: (Double) -> Unit) {
    val ops = listOf(0.1 to "Reserva", 0.25 to "¼", 0.5 to "½", 0.75 to "¾", 1.0 to "Lleno")
    val cerca = s.litros?.let { l -> ops.minByOrNull { abs(it.first * s.tanque - l) }?.first }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ops.forEach { (f, t) -> Opcion("", t, null, f == cerca, Modifier.weight(1f)) { alElegir(f) } }
    }
}

@Composable
private fun TarjetaConsejo(s: Situacion, c: DondeCargo.Consejo, alLlevar: (Estacion) -> Unit, alCargue: (Estacion) -> Unit) {
    val k = LocalColores.current
    val e = c.estacion
    val forma = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(forma).background(k.tarjeta).border(2.dp, if (c.apurado) k.rojo else k.bien, forma).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (e == null) {
            Text("✅ POR AHORA NO HACE FALTA", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = k.bien)
            Text(c.porque, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = k.texto)
            return@Column
        }
        Text(if (c.apurado) "⚠️ CARGÁ YA EN" else "✅ TE CONVIENE CARGAR EN", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
            color = if (c.apurado) k.rojo else k.bien)
        Text(e.titulo, fontSize = 22.sp, fontWeight = FontWeight.Black, color = k.texto)
        Text((if (c.deVuelta) "a la vuelta" else "a ${kmTxt(c.kmHasta)} km · unos ${DondeCargo.minutos(c.kmHasta)} minutos") + " · ${precioTxt(s, e)}",
            fontSize = 14.sp, color = k.suave)
        if (e.precio > 0 && Regex("""\d{4}-\d{2}-\d{2}""").matches(e.fecha.take(10)))
            Text("precio de esa estación, del ${Fechas.diaYMes(e.fecha.take(10))}", fontSize = 12.sp, color = k.suave)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cuadro("Cargá", if (c.lleno) "lleno" else "${litrosTxt(c.litros)} L", if (c.lleno) "unos ${litrosTxt(c.litros)} L" else "no más", Modifier.weight(1f))
            val plata = c.litros * s.precioLocal(e)
            Cuadro("Sale más o menos", if (e.pais == "AR") dinero(plata) else montoMoneda(plata, s.moneda), (if (e.pais == "AR") null else enAr(plata, s.moneda)) ?: "en efectivo", Modifier.weight(1f))
        }
        Text("💡 " + c.porque, fontSize = 13.5.sp, lineHeight = 18.sp, color = if (k.oscuro) Color(0xFFFFE2A8) else Color(0xFF5A4214),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (k.oscuro) Color(0xFF3A2E14) else Color(0xFFFFF8EC)).padding(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (k.oscuro) Color(0xFFE8ECF4) else Color(0xFF1B2230))
                .clickable { alLlevar(e) }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Text("🧭 Llevame", fontWeight = FontWeight.ExtraBold, color = if (k.oscuro) Color(0xFF1B2230) else Color.White)
            }
            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(k.campo).clickable { alCargue(e) }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center) { Text("✓ Ya cargué", fontWeight = FontWeight.ExtraBold, color = k.texto) }
        }
    }
}

@Composable
private fun Cuadro(arriba: String, grande: String, abajo: String, modifier: Modifier) {
    val k = LocalColores.current
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(k.campo).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(arriba, fontSize = 12.sp, color = k.suave, fontWeight = FontWeight.Bold)
        Text(grande, fontSize = 20.sp, fontWeight = FontWeight.Black, color = k.texto, textAlign = TextAlign.Center)
        Text(abajo, fontSize = 12.sp, color = k.suave, fontWeight = FontWeight.Bold)
    }
}

/** ✓ Ya cargué: cuántos litros, si llenaste, y cuánto pagaste (se anota también en los gastos del viaje). */
@Composable
private fun DialogoCargue(s: Situacion, est: Estacion?, v: Vacaciones, alCerrar: () -> Unit,
                          alGuardar: (Estacion?, Double, Boolean, Double, String, Boolean, String) -> Unit) {
    val k = LocalColores.current
    val sugeridos = s.consejo?.takeIf { it.estacion == est }?.litros ?: 0.0
    var litros by remember { mutableStateOf(if (sugeridos > 0) textoMonto(sugeridos) else "") }
    var lleno by remember { mutableStateOf(s.consejo?.takeIf { it.estacion == est }?.lleno ?: true) }
    val monedaEst = if (est?.pais == "CL") s.moneda else if (est?.pais == "AR") "ARS" else if (s.km != null && s.mapa != null && s.mapa.kmFrontera > 0 && s.km > s.mapa.kmFrontera) s.moneda else "ARS"
    var moneda by remember { mutableStateOf(monedaEst) }
    var monto by remember { mutableStateOf("") }
    /* 💳 si en La plata elegiste que el primer tanque va con la tarjeta de Mariela, cerca de casa ya viene marcado */
    var mariela by remember { mutableStateOf(v.pagaMariela && s.ida && (s.km ?: 0.0) < 40) }
    var vence by remember { mutableStateOf(com.miplata.kotlin.nucleo.LeDebo.venceDe(com.miplata.kotlin.nucleo.Fechas.hoy())) }
    val l = aNumero(litros)
    val precio = est?.let { s.precioLocal(it) } ?: 0.0
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("⛽ Ya cargué" + (est?.let { " en ${it.lugar.ifBlank { it.nombre }}" } ?: ""), fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            com.miplata.kotlin.ui.CampoMonto(litros, { litros = it }, "Litros que cargaste", prefijo = "L")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("¿Llenaste el tanque?", Modifier.weight(1f), color = k.texto)
                Switch(lleno, { lleno = it })
            }
            Text(if (lleno) "Con tanque lleno la app mide tu consumo de verdad." else "Se suma lo que cargaste a lo que tenías.", fontSize = 12.sp, color = k.suave)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ARS", v.moneda.ifBlank { "CLP" }).distinct().forEach { mo -> Opcion("", mo, null, mo == moneda, Modifier.weight(1f)) { moneda = mo } }
            }
            com.miplata.kotlin.ui.CampoMonto(monto, { monto = it }, "Pagaste (para anotarlo en los gastos)", prefijo = if (moneda == "ARS") "$" else moneda)
            if (aNumero(monto) <= 0 && l > 0 && precio > 0) Text("Según el precio guardado serían unos " +
                (if (moneda == "ARS") dinero(l * precio) else montoMoneda(l * precio, moneda)) + ".", fontSize = 12.sp, color = k.suave)
            QuienPago(mariela, { mariela = it }, vence, { vence = it }, if (moneda == "ARS") aNumero(monto) else pesosConTarjeta(v, aNumero(monto), moneda), moneda)
        } },
        confirmButton = { TextButton(enabled = l > 0, onClick = { alGuardar(est, l, lleno, aNumero(monto), moneda, mariela, vence) }) { Text("Guardar", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}


/** "$1.950" o "CLP 1.320" para el cartelito del pin. */
internal fun precioCorto(s: Situacion, e: Estacion): String {
    val p = s.precioLocal(e)
    return (if (e.pais == "AR") dinero(p) else montoMoneda(p, s.moneda)) + (if (e.precio > 0) "" else " ~")
}

/** La estación que tocaste en el mapa: nombre, precio, a cuántos km, y el botón para ir. */
@Composable
internal fun FichaEstacion(s: Situacion, e: Estacion, alLlevar: () -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val dist = s.km?.let { kk -> if (s.ida) e.km - kk else kk - e.km }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(k.fondo).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("⛽ ${e.titulo}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = k.texto)
            Text(precioTxt(s, e) + (dist?.let { d -> if (d >= 0) " · a ${kmTxt(d)} km" else " · ya la pasaste" } ?: ""),
                fontSize = 12.5.sp, color = k.suave)
        }
        Text("Llevame", Modifier.clip(RoundedCornerShape(12.dp)).background(k.bien).clickable(onClick = alLlevar)
            .padding(horizontal = 12.dp, vertical = 8.dp), color = Color.White, fontWeight = FontWeight.Bold)
        Text("✕", Modifier.clickable(onClick = alCerrar).padding(start = 10.dp, end = 4.dp), color = k.suave, fontSize = 18.sp)
    }
}

/** 🗺️ Si el mapa con calles ya está guardado para usar sin señal (y si no, el botón para bajarlo). */
@Composable
private fun EstadoMapaOffline(m: DondeCargo.Mapa) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val est by MapaOffline.estado.collectAsState()
    val e = est?.takeIf { it.clave == MapaOffline.clave(m) }
    val listo = e?.listo == true || (e == null && MapaOffline.listo(ctx, m))
    when {
        listo -> Text("🗺️ Mapa con calles guardado para usar sin señal" +
            ((e?.mb ?: MapaOffline.mbGuardados(ctx)).takeIf { it > 0.5 }?.let { " (${Math.round(it)} MB)" } ?: "") + ".",
            fontSize = 12.5.sp, color = k.bien)
        e != null && e.error == null -> Text("🗺️ Guardando el mapa para sin señal… ${e.pct}%" + (if (e.mb > 0.5) " (${Math.round(e.mb)} MB)" else "") +
            ". Dejá la app abierta.", fontSize = 12.5.sp, color = k.naranja)
        else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (e?.error != null) "🗺️ El mapa para sin señal quedó a medias (${e.pct}%): ${e.error}."
                else "🗺️ El mapa con calles todavía no está guardado: sin señal vas a ver el dibujo de la ruta.",
                fontSize = 12.5.sp, color = k.naranja)
            BotonSuave(if (e?.error != null) "🔄 Seguir bajando el mapa" else "🗺️ Guardar el mapa para sin señal") { MapaOffline.bajar(ctx, m) }
        }
    }
}
