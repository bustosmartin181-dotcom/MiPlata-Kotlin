package com.miplata.vacaciones

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.miplata.kotlin.nucleo.DondeCargo
import com.miplata.kotlin.nucleo.DondeCargo.Estacion
import com.miplata.kotlin.nucleo.NaftaRuta
import com.miplata.kotlin.ui.LocalColores
import kotlinx.coroutines.flow.MutableStateFlow
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineGeometryRegionDefinition
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiPolygon
import org.maplibre.geojson.Point

/* 🗺️ El mapa de verdad (calles, pueblos, rutas) con las estaciones, sus precios y el autito.
   - Los mapas son de OpenStreetMap, servidos gratis por OpenFreeMap (sin clave, sin cuenta).
   - Sin señal: se baja UNA vez el pedazo de mapa alrededor de la ruta (unos km a cada lado) y el destino entero.
     Queda guardado en el teléfono (base de MapLibre) y el mapa lo usa solo cuando no hay internet.
   - Si el mapa no se puede mostrar (no se bajó y no hay señal), queda el dibujo de siempre (Mapita). */

object MapaOffline {
    const val ESTILO = "https://tiles.openfreemap.org/styles/liberty"

    /** Cómo va la bajada del mapa: % hecho, MB, listo o el error. */
    data class Estado(val clave: String, val pct: Int, val listo: Boolean, val mb: Double, val error: String? = null)
    val estado = MutableStateFlow<Estado?>(null)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("mapa_offline", Context.MODE_PRIVATE)
    fun clave(m: DondeCargo.Mapa) = (m.hasta + "|" + m.fecha + "|" + m.puntos.size + "|" + m.puntos.lastOrNull()).hashCode().toString()
    fun listo(ctx: Context, m: DondeCargo.Mapa) = prefs(ctx).getString("listo", null) == clave(m)
    fun mbGuardados(ctx: Context) = prefs(ctx).getFloat("mb", 0f).toDouble()

    /** La zona a guardar: cuadraditos de ~3,5 km a cada lado de la ruta, y uno grande en la salida y en el destino (para pasear). */
    fun zona(m: DondeCargo.Mapa): MultiPolygon {
        fun caja(lat: Double, lon: Double, d: Double): List<List<Point>> {
            val dl = d / Math.cos(Math.toRadians(lat))
            return listOf(listOf(Point.fromLngLat(lon - dl, lat - d), Point.fromLngLat(lon + dl, lat - d),
                Point.fromLngLat(lon + dl, lat + d), Point.fromLngLat(lon - dl, lat + d), Point.fromLngLat(lon - dl, lat - d)))
        }
        val cajas = NaftaRuta.adelgazar(m.puntos, 3.0).map { (la, lo) -> caja(la, lo, 0.032) }.toMutableList()
        m.puntos.firstOrNull()?.let { (la, lo) -> cajas += caja(la, lo, 0.06) }
        m.puntos.lastOrNull()?.let { (la, lo) -> cajas += caja(la, lo, 0.10) }
        return MultiPolygon.fromLngLats(cajas)
    }

    /** Baja (o sigue bajando) el mapa de la ruta. Se puede llamar varias veces: si ya está a medias, sigue desde ahí. */
    fun bajar(ctx: Context, m: DondeCargo.Mapa) {
        val app = ctx.applicationContext
        val cl = clave(m)
        if (estado.value?.let { it.clave == cl && !it.listo && it.error == null } == true) return   // ya está bajando
        estado.value = Estado(cl, 0, false, 0.0)
        runCatching {
            MapLibre.getInstance(app)
            val om = OfflineManager.getInstance(app)
            om.setOfflineMapboxTileCountLimit(100_000)
            om.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val todas = offlineRegions.orEmpty().toList()
                    val esta = todas.firstOrNull { String(it.metadata) == "ruta:$cl" }
                    todas.filter { it !== esta }.forEach { it.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                        override fun onDelete() {}
                        override fun onError(error: String) {}
                    }) }
                    if (esta != null) seguir(app, esta, cl) else crear(app, om, m, cl)
                }
                override fun onError(error: String) { crear(app, om, m, cl) }
            })
        }.onFailure { estado.value = Estado(cl, 0, false, 0.0, it.message ?: "no pude preparar el mapa") }
    }

    private fun crear(app: Context, om: OfflineManager, m: DondeCargo.Mapa, cl: String) {
        val def = OfflineGeometryRegionDefinition(ESTILO, zona(m), 0.0, 14.0, app.resources.displayMetrics.density)
        om.createOfflineRegion(def, "ruta:$cl".toByteArray(), object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) { seguir(app, offlineRegion, cl) }
            override fun onError(error: String) { estado.value = Estado(cl, 0, false, 0.0, error) }
        })
    }

    private fun seguir(app: Context, r: OfflineRegion, cl: String) {
        r.setObserver(object : OfflineRegion.OfflineRegionObserver {
            override fun onStatusChanged(status: OfflineRegionStatus) {
                val req = status.requiredResourceCount
                val pct = if (req > 0) (100 * status.completedResourceCount / req).toInt().coerceIn(0, 100) else 0
                val mb = status.completedResourceSize / 1_000_000.0
                if (status.isComplete) {
                    r.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    prefs(app).edit().putString("listo", cl).putFloat("mb", mb.toFloat()).apply()
                    estado.value = Estado(cl, 100, true, mb)
                } else estado.value = Estado(cl, pct, false, mb)
            }
            /* MapLibre reintenta solo cuando vuelve la señal: se avisa pero no se corta */
            override fun onError(error: OfflineRegionError) {
                estado.value = (estado.value ?: Estado(cl, 0, false, 0.0)).copy(error = if (error.reason == OfflineRegionError.REASON_CONNECTION)
                    "se cortó internet, sigue solo cuando vuelva" else error.message)
            }
            override fun mapboxTileCountLimitExceeded(limit: Long) {
                estado.value = (estado.value ?: Estado(cl, 0, false, 0.0)).copy(error = "la zona es demasiado grande ($limit pedazos)")
            }
        })
        r.setDownloadState(OfflineRegion.STATE_ACTIVE)
    }
}

/** Un ícono redondo con un emoji adentro, para los pines del mapa. */
private fun icono(texto: String, fondo: Int, lado: Int): Bitmap {
    val b = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0x55000000; c.drawCircle(lado / 2f, lado / 2f + lado * 0.04f, lado / 2f - 2f, p)   // sombrita
    p.color = fondo; c.drawCircle(lado / 2f, lado / 2f, lado / 2f - 3f, p)
    p.color = android.graphics.Color.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = lado * 0.08f
    c.drawCircle(lado / 2f, lado / 2f, lado / 2f - 3f - lado * 0.04f, p)
    val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = lado * 0.52f; textAlign = Paint.Align.CENTER }
    c.drawText(texto, lado / 2f, lado / 2f - (t.descent() + t.ascent()) / 2f, t)
    return b
}

private fun linea(pts: List<Pair<Double, Double>>) = LineString.fromLngLats(pts.map { Point.fromLngLat(it.second, it.first) })

private fun capas(ctx: Context, st: Style) {
    val d = ctx.resources.displayMetrics.density
    st.addImage("surt", icono("⛽", 0xFF5B5F73.toInt(), (30 * d).toInt()))
    st.addImage("surt-v", icono("⛽", 0xFF1FA463.toInt(), (40 * d).toInt()))
    st.addImage("auto", icono("🚗", 0xFFE8487E.toInt(), (42 * d).toInt()))
    st.addImage("casa", icono("🏠", 0xFF8A4BE0.toInt(), (32 * d).toInt()))
    st.addImage("playa", icono("🏖️", 0xFFFF7A45.toInt(), (36 * d).toInt()))
    listOf("ruta", "hecho", "est", "rec", "fin", "auto").forEach { st.addSource(GeoJsonSource(it, FeatureCollection.fromFeatures(emptyList<Feature>()))) }
    val redondo = arrayOf(PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND))
    st.addLayer(LineLayer("ruta-borde", "ruta").withProperties(*redondo, PropertyFactory.lineColor("#ffffff"), PropertyFactory.lineWidth(9f)))
    st.addLayer(LineLayer("ruta-l", "ruta").withProperties(*redondo, PropertyFactory.lineColor("#8A4BE0"), PropertyFactory.lineWidth(5f)))
    st.addLayer(LineLayer("hecho-l", "hecho").withProperties(*redondo, PropertyFactory.lineColor("#E8487E"), PropertyFactory.lineWidth(5f)))
    fun texto(color: String) = arrayOf(PropertyFactory.textField(Expression.get("t")), PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
        PropertyFactory.textSize(12f), PropertyFactory.textColor(color), PropertyFactory.textHaloColor("#ffffff"), PropertyFactory.textHaloWidth(2f),
        PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP), PropertyFactory.textOffset(arrayOf(0f, 1.3f)), PropertyFactory.textOptional(true))
    st.addLayer(SymbolLayer("fin-i", "fin").withProperties(PropertyFactory.iconImage(Expression.get("i")), PropertyFactory.iconAllowOverlap(true), *texto("#2b2b3a")))
    st.addLayer(SymbolLayer("est-i", "est").withProperties(PropertyFactory.iconImage("surt"), PropertyFactory.iconAllowOverlap(true), *texto("#2b2b3a")))
    st.addLayer(SymbolLayer("rec-i", "rec").withProperties(PropertyFactory.iconImage("surt-v"), PropertyFactory.iconAllowOverlap(true),
        PropertyFactory.iconIgnorePlacement(true), *texto("#137a46"), PropertyFactory.textAllowOverlap(true)))
    st.addLayer(SymbolLayer("auto-i", "auto").withProperties(PropertyFactory.iconImage("auto"), PropertyFactory.iconAllowOverlap(true),
        PropertyFactory.iconIgnorePlacement(true)))
}

private fun encuadrar(mm: MapLibreMap, m: DondeCargo.Mapa, pos: Pair<Double, Double>?, conAnimacion: Boolean, enMi: Boolean) {
    val u = if (enMi && pos != null) CameraUpdateFactory.newLatLngZoom(LatLng(pos.first, pos.second), 12.5)
    else {
        val b = LatLngBounds.Builder()
        (NaftaRuta.adelgazar(m.puntos, 5.0) + listOfNotNull(pos?.takeIf { m.ubicar(it.first, it.second).second < 60 }))
            .forEach { b.include(LatLng(it.first, it.second)) }
        runCatching { CameraUpdateFactory.newLatLngBounds(b.build(), 60) }.getOrNull() ?: return
    }
    if (conAnimacion) mm.easeCamera(u, 700) else mm.moveCamera(u)
}

/**
 * El mapa con calles. Toca una estación = [alTocar] (null = el toque abre [alTocarMapa]).
 * Si no se puede mostrar, muestra el dibujo de siempre.
 */
@Composable
fun MapaReal(m: DondeCargo.Mapa, km: Double?, pos: Pair<Double, Double>?, ida: Boolean, recomendada: Estacion?,
             precio: (Estacion) -> String, alto: Dp, interactivo: Boolean,
             alTocar: ((Estacion) -> Unit)? = null, alTocarMapa: (() -> Unit)? = null, conBotones: Boolean = interactivo,
             /** Las paradas del plan, en verde con su cartel ("1 · Ida · lleno"). Si hay, reemplazan a la recomendada. */
             marcadas: List<Pair<Estacion, String>> = emptyList()) {
    val ctx = LocalContext.current
    val k = LocalColores.current
    val vista = remember { runCatching { MapLibre.getInstance(ctx.applicationContext); MapView(ctx).apply { onCreate(null) } }.getOrNull() }
    var fallo by remember { mutableStateOf(vista == null) }
    if (vista == null || fallo) {
        Box(Modifier.clickable(enabled = alTocarMapa != null) { alTocarMapa?.invoke() }) { Mapita(m, km, pos, ida, recomendada, alto) }
        return
    }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo, vista) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_START -> vista.onStart()
                Lifecycle.Event.ON_RESUME -> vista.onResume()
                Lifecycle.Event.ON_PAUSE -> vista.onPause()
                Lifecycle.Event.ON_STOP -> vista.onStop()
                else -> {}
            }
        }
        ciclo.addObserver(obs)
        onDispose {
            ciclo.removeObserver(obs)
            if (ciclo.currentState.isAtLeast(Lifecycle.State.RESUMED)) vista.onPause()
            if (ciclo.currentState.isAtLeast(Lifecycle.State.STARTED)) vista.onStop()
            vista.onDestroy()
        }
    }
    var mapa by remember { mutableStateOf<MapLibreMap?>(null) }
    var estilo by remember { mutableStateOf<Style?>(null) }
    val datos by rememberUpdatedState(m)
    val tocar by rememberUpdatedState(alTocar)
    val tocarMapa by rememberUpdatedState(alTocarMapa)
    val posActual by rememberUpdatedState(pos)
    LaunchedEffect(vista) {
        vista.addOnDidFailLoadingMapListener { fallo = true }
        /* dentro de la pantalla que se desliza: al arrastrar el mapa, se mueve el mapa y no la pantalla */
        if (interactivo) vista.setOnTouchListener { v, ev ->
            v.parent?.requestDisallowInterceptTouchEvent(ev.actionMasked != android.view.MotionEvent.ACTION_UP &&
                ev.actionMasked != android.view.MotionEvent.ACTION_CANCEL)
            false
        }
        vista.getMapAsync { mm ->
            mm.uiSettings.apply {
                setRotateGesturesEnabled(false); setTiltGesturesEnabled(false); setCompassEnabled(false); setLogoEnabled(false)
                if (!interactivo) setAllGesturesEnabled(false)
            }
            mm.addOnMapClickListener { ll ->
                val p = mm.projection.toScreenLocation(ll)
                val f = mm.queryRenderedFeatures(android.graphics.RectF(p.x - 30, p.y - 30, p.x + 30, p.y + 30), "rec-i", "est-i").firstOrNull()
                val e = f?.getNumberProperty("n")?.toInt()?.let { datos.estaciones.getOrNull(it) }
                when {
                    e != null && tocar != null -> { tocar?.invoke(e); true }
                    tocarMapa != null -> { tocarMapa?.invoke(); true }
                    else -> false
                }
            }
            mm.setStyle(Style.Builder().fromUri(MapaOffline.ESTILO)) { st ->
                runCatching { capas(ctx, st) }.onFailure { fallo = true }
                mapa = mm; estilo = st
                encuadrar(mm, datos, posActual, conAnimacion = false, enMi = false)
            }
        }
    }
    /* los datos del mapa: la ruta, lo hecho, las estaciones (la verde = la que conviene), el autito */
    LaunchedEffect(estilo, m, km, pos, ida, recomendada, marcadas) {
        val st = estilo ?: return@LaunchedEffect
        runCatching {
            fun fuente(n: String) = st.getSourceAs<GeoJsonSource>(n)
            fuente("ruta")?.setGeoJson(FeatureCollection.fromFeatures(listOf(Feature.fromGeometry(linea(m.puntos)))))
            val hecho = km?.let { kk ->
                val i = m.acum.indexOfFirst { it >= kk }.let { if (it < 0) m.puntos.lastIndex else it }
                if (ida) m.puntos.take(i + 1) else m.puntos.drop(i)
            }?.takeIf { it.size >= 2 }
            fuente("hecho")?.setGeoJson(FeatureCollection.fromFeatures(hecho?.let { listOf(Feature.fromGeometry(linea(it))) } ?: emptyList()))
            fun pin(e: Estacion, i: Int) = Feature.fromGeometry(Point.fromLngLat(e.lon, e.lat)).apply {
                addNumberProperty("n", i); addStringProperty("t", e.nombre.take(14) + "\n" + precio(e))
            }
            fun indice(r: Estacion) = m.estaciones.indexOfFirst { it.lat == r.lat && it.lon == r.lon }
            val verdes: List<Pair<Int, String>> = if (marcadas.isNotEmpty()) marcadas.map { (e, t) -> indice(e) to t }
                else listOfNotNull(recomendada?.let { indice(it) to "Cargá acá" })
            val usadas = verdes.map { it.first }.toSet()
            fuente("est")?.setGeoJson(FeatureCollection.fromFeatures(m.estaciones.mapIndexedNotNull { i, e -> if (i in usadas) null else pin(e, i) }))
            /* si la misma estación va de ida y de vuelta, un solo pin con los dos carteles */
            fuente("rec")?.setGeoJson(FeatureCollection.fromFeatures(verdes.filter { it.first >= 0 }.groupBy { it.first }.map { (i, ts) ->
                pin(m.estaciones[i], i).apply { addStringProperty("t", ts.joinToString("\n") { it.second } + "\n" + precio(m.estaciones[i])) } }))
            val fin = listOfNotNull(
                m.puntos.firstOrNull()?.let { (la, lo) -> Feature.fromGeometry(Point.fromLngLat(lo, la)).apply {
                    addStringProperty("i", "casa"); addStringProperty("t", m.desde.substringBefore(',')) } },
                m.puntos.lastOrNull()?.let { (la, lo) -> Feature.fromGeometry(Point.fromLngLat(lo, la)).apply {
                    addStringProperty("i", "playa"); addStringProperty("t", m.hasta.substringBefore(',')) } })
            fuente("fin")?.setGeoJson(FeatureCollection.fromFeatures(fin))
            fuente("auto")?.setGeoJson(FeatureCollection.fromFeatures(pos?.let { listOf(Feature.fromGeometry(Point.fromLngLat(it.second, it.first))) } ?: emptyList()))
        }
    }
    Box(Modifier.fillMaxWidth().height(alto).clip(RoundedCornerShape(16.dp))) {
        AndroidView({ vista }, Modifier.fillMaxSize())
        if (conBotones) Column(Modifier.align(Alignment.TopEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOfNotNull("🚗" to true, "🗺️" to false).forEach { (t, enMi) ->
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                    .clickable { mapa?.let { encuadrar(it, m, pos, conAnimacion = true, enMi = enMi && pos != null) } },
                    contentAlignment = Alignment.Center) { Text(t, fontSize = 18.sp) }
            }
        }
        if (estilo == null) Text("Cargando el mapa…", Modifier.align(Alignment.Center), color = k.suave, fontSize = 13.sp)
    }
}

/** El mapa en toda la pantalla, para mirar con calma (zoom con dos dedos). */
@Composable
fun MapaGrande(m: DondeCargo.Mapa, km: Double?, pos: Pair<Double, Double>?, ida: Boolean, recomendada: Estacion?,
               precio: (Estacion) -> String, alTocar: (Estacion) -> Unit, alCerrar: () -> Unit,
               marcadas: List<Pair<Estacion, String>> = emptyList()) {
    Dialog(onDismissRequest = alCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                MapaReal(m, km, pos, ida, recomendada, precio, maxHeight, interactivo = true, alTocar = alTocar, marcadas = marcadas)
            }
            Box(Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                .clickable(onClick = alCerrar).padding(horizontal = 14.dp, vertical = 9.dp)) {
                Text("✕ Cerrar", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF2B2B3A))
            }
        }
    }
}
