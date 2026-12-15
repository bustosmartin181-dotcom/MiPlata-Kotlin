package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.miplata.kotlin.nucleo.Aguinaldo
import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.NaftaRuta
import com.miplata.kotlin.nucleo.Rubro
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.Viaje
import com.miplata.kotlin.nucleo.ViajeRuta

/* Piezas de la hoja de Vacaciones (pasos, botones, campos de lugar y números) */
@Composable
internal fun Pasos(actual: Int, nombres: List<String>, alTocar: (Int) -> Unit) {
    val k = LocalColores.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            nombres.indices.forEach { i ->
                Box(Modifier.weight(1f).height(5.dp).background(if (i < actual) k.verde else k.linea, RoundedCornerShape(3.dp)).clickable { alTocar(i + 1) })
            }
        }
        Text("Paso $actual de ${nombres.size} · ${nombres[actual - 1]}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = k.suave)
    }
}

/** Atrás / Siguiente. */
@Composable
internal fun Botonera(alVolver: (() -> Unit)?, texto: String, habilitado: Boolean, alSeguir: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (alVolver != null) OutlinedButton(onClick = alVolver, Modifier.height(52.dp)) { Text("Atrás") }
        Button(onClick = alSeguir, Modifier.weight(1f).height(52.dp), enabled = habilitado) { Text(texto, fontWeight = FontWeight.SemiBold) }
    }
}

/** Un numerito con su etiqueta (km, días). */
@Composable
internal fun DatoViaje(etiqueta: String, valor: String, modifier: Modifier = Modifier, resaltado: Boolean = false) {
    val k = LocalColores.current
    Column(modifier.background(if (resaltado) k.verdeClaro else k.fondo, RoundedCornerShape(12.dp)).padding(10.dp)) {
        Text(etiqueta, fontSize = 11.sp, color = k.suave, maxLines = 1)
        Text(valor, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = k.texto, maxLines = 1)
    }
}

/** Un renglón para tildar (no se guarda: es un recordatorio). */
@Composable
internal fun Revisar(texto: String) {
    var listo by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { listo = !listo }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(listo, { listo = it })
        Text(texto, fontSize = 14.sp, color = LocalColores.current.texto)
    }
}

/** "Salís desde": escribir, elegir de la lista o usar la ubicación del teléfono. */
@Composable
internal fun SalidaDesde(desde: String, lugarDesde: Ruta.Lugar?, alCambiar: (String, Ruta.Lugar?) -> Unit) {
    val k = LocalColores.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val alcance = rememberCoroutineScope()
    var ubicando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    fun usarUbicacion() {
        ubicando = true; aviso = null
        alcance.launch {
            val pos = ubicacionDelTelefono(ctx)
            if (pos == null) { ubicando = false; aviso = "No pude saber dónde estás. Prendé la ubicación del teléfono y probá de nuevo, o escribí el lugar."; return@launch }
            val l = withContext(Dispatchers.IO) { Ruta.dondeEstoy(pos.first, pos.second) }
            ubicando = false; alCambiar(l.nombre, l)
        }
    }
    val pedirPermiso = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) usarUbicacion() else aviso = "Sin permiso de ubicación no puedo saber de dónde salís. Podés escribirlo."
    }
    CampoLugar(desde, lugarDesde, "Salen desde", null, cerca = null,
        alEscribir = { alCambiar(it, null) }, alElegir = { alCambiar(it.nombre, it) })
    OutlinedButton(onClick = {
        val tiene = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (tiene) usarUbicacion() else pedirPermiso.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION))
    }, Modifier.fillMaxWidth(), enabled = !ubicando) { Text(if (ubicando) "Buscando dónde estás…" else "📍 Salgo desde donde estoy ahora") }
    aviso?.let { Text(it, fontSize = 12.sp, color = k.rojo) }
}

/** Días que quedan del período, contando hoy (para mostrar cuánto bajaría el día). */
internal fun diasQueQuedan(S: Estado): Int {
    val hoy = Fechas.hoy()
    val fin = Fechas.dia(S.end)
    val desde = maxOf(Fechas.dia(hoy), Fechas.dia(S.start))
    return (fin - desde).toInt().coerceAtLeast(1)
}

/** "31 h" o "5 h 30 min". */
internal fun horasTxt(h: Double): String {
    val min = Math.round(h * 60)
    val hh = min / 60; val mm = min % 60
    return if (hh >= 10 || mm == 0L) "$hh h" else "$hh h $mm min"
}

@Composable
internal fun CampoNumero(valor: String, alCambiar: (String) -> Unit, etiqueta: String, sufijo: String) =
    OutlinedTextField(valor, { alCambiar(it.filter { c -> c.isDigit() || c == ',' || c == '.' }) }, Modifier.fillMaxWidth(),
        label = { Text(etiqueta) }, suffix = { Text(sufijo) }, singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))

internal fun kmTxt(n: Double) = if (n % 1.0 == 0.0) "%,d".format(n.toLong()).replace(',', '.') else "%.1f".format(n)
internal fun litrosTxt(n: Double) = "%.1f".format(n).replace('.', ',')

/** Para "km por litro": acepta 12,5 o 12.5 como decimal (no como miles). */
fun aDecimal(t: String): Double {
    val c = t.replace(',', '.').filter { it.isDigit() || it == '.' }
    val i = c.lastIndexOf('.')
    val limpio = if (i < 0) c else c.substring(0, i).replace(".", "") + "." + c.substring(i + 1)
    return limpio.toDoubleOrNull() ?: 0.0
}

/** Campo de lugar con sugerencias: vas escribiendo y aparecen los lugares posibles; tocás uno y queda elegido (✓). */
@Composable
internal fun CampoLugar(texto: String, elegido: Ruta.Lugar?, etiqueta: String, ayuda: String?, cerca: Pair<Double, Double>?,
                       alEscribir: (String) -> Unit, alElegir: (Ruta.Lugar) -> Unit,
                       alPegarAlojamiento: ((com.miplata.kotlin.nucleo.LinkAlojamiento.Compartido, com.miplata.kotlin.nucleo.LinkAlojamiento.Lectura, Ruta.Lugar?) -> Unit)? = null) {
    val k = LocalColores.current
    var lista by remember { mutableStateOf<List<Ruta.Lugar>>(emptyList()) }
    var escribiendo by remember { mutableStateOf(false) }
    /* 🏡 ¿Pegaste el link de un alojamiento (Airbnb, Booking…)? Con eso solo, la app sabe a dónde van y dónde duermen */
    val aloj = if (alPegarAlojamiento == null || elegido != null || Ruta.esLinkOCoordenadas(texto)) null
        else com.miplata.kotlin.nucleo.LinkAlojamiento.extraer(texto)
    var buscandoAloj by remember { mutableStateOf(false) }
    var errorAloj by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(aloj?.link) {
        if (aloj == null || alPegarAlojamiento == null) return@LaunchedEffect
        buscandoAloj = true; errorAloj = null
        val lec = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.miplata.kotlin.nucleo.LinkAlojamiento.leer(aloj.link) }
        val l = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            lec.lugar?.takeIf { it.lat != 0.0 || it.lon != 0.0 }?.let { p ->
                val loc = runCatching { Ruta.dondeEstoy(p.lat, p.lon).nombre }.getOrNull()?.takeIf { it != "Mi ubicación" }?.let { Ruta.corto(it) }
                p.copy(nombre = loc ?: com.miplata.kotlin.nucleo.LinkAlojamiento.partes(aloj.nombre).first.ifBlank { lec.titulo.ifBlank { "Tu alojamiento" } })
            }
        }
        buscandoAloj = false
        alPegarAlojamiento(aloj, lec, l)
        if (l != null) alElegir(l)
        else {
            /* sin el punto exacto: si el link dice la ciudad (un comparador como Cozycozy), queda escrita para elegirla de la lista */
            val ciudad = lec.lugar?.nombre?.takeIf { it.isNotBlank() }
            errorAloj = if (ciudad != null) "🏡 Guardado. Elegí \"$ciudad\" de la lista para que quede el destino."
                else "🏡 El alojamiento quedó guardado, pero la página no dice dónde queda: escribí el lugar (ej. Las Grutas) y elegilo de la lista."
            escribiendo = true; alEscribir(ciudad ?: "")
        }
    }
    LaunchedEffect(texto, escribiendo) {
        if (!escribiendo || elegido != null || texto.trim().length < 3 || Ruta.esLinkOCoordenadas(texto) || texto.contains("://")) { lista = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(450)   // espera a que dejes de escribir
        lista = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Ruta.sugerencias(texto, cerca) }.getOrDefault(emptyList()) }
    }
    Column {
        OutlinedTextField(texto, { escribiendo = true; alEscribir(it) }, Modifier.fillMaxWidth(), label = { Text(etiqueta) },
            placeholder = if (ayuda != null) ({ Text(ayuda) }) else null, singleLine = true,
            trailingIcon = if (elegido != null) ({ Text("✓", color = k.verde, fontWeight = FontWeight.Bold, fontSize = 18.sp) }) else null)
        if (buscandoAloj) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text("  Buscando dónde queda el alojamiento…", fontSize = 13.sp, color = k.suave)
        }
        errorAloj?.let { if (elegido == null) Text(it, fontSize = 12.sp, color = k.naranja) }
        val esLink = elegido == null && Ruta.esLinkOCoordenadas(texto)
        if (esLink) {
            var buscando by remember(texto) { mutableStateOf(false) }
            var error by remember(texto) { mutableStateOf<String?>(null) }
            val alcance = rememberCoroutineScope()
            Button(onClick = {
                buscando = true; error = null
                alcance.launch {
                    val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Ruta.lugarDeLink(texto) } }
                    buscando = false
                    r.onSuccess { escribiendo = false; lista = emptyList(); alElegir(it) }.onFailure { error = it.message }
                }
            }, Modifier.fillMaxWidth(), enabled = !buscando) { Text(if (buscando) "Buscando el lugar…" else "📍 Usar este lugar de Google Maps") }
            error?.let { Text(it, fontSize = 12.sp, color = k.rojo) }
        }
        if (lista.isNotEmpty() && !esLink && aloj == null) Surface(color = k.tarjeta, tonalElevation = 3.dp, shadowElevation = 3.dp, shape = MaterialTheme.shapes.medium) {
            Column {
                lista.forEach { l ->
                    Text("📍 " + l.nombre, Modifier.fillMaxWidth().clickable { escribiendo = false; lista = emptyList(); alElegir(l) }
                        .padding(horizontal = 14.dp, vertical = 12.dp), color = k.texto)
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Dónde está el teléfono (lat, lon), sin Google Play Services. null = no se pudo. */
@android.annotation.SuppressLint("MissingPermission")
internal suspend fun ubicacionDelTelefono(ctx: android.content.Context): Pair<Double, Double>? = runCatching {
    val lm = ctx.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
    val proveedores = listOf(android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.GPS_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    if (android.os.Build.VERSION.SDK_INT >= 30) for (p in proveedores) {
        val l = kotlinx.coroutines.withTimeoutOrNull(15_000) {
            kotlinx.coroutines.suspendCancellableCoroutine<android.location.Location?> { c ->
                lm.getCurrentLocation(p, null, ctx.mainExecutor) { c.resumeWith(Result.success(it)) }
            }
        }
        if (l != null) return@runCatching l.latitude to l.longitude
    }
    (proveedores + android.location.LocationManager.PASSIVE_PROVIDER).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }?.let { it.latitude to it.longitude }
}.getOrNull()
