package com.miplata.vacaciones

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.ia.Gemini
import com.miplata.kotlin.ia.Poe
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.LinkAlojamiento
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/* 🧭 Las 3 partes fijas de abajo: Mi viaje · Cambio · Ajustes. */

private enum class Pestana(val icono: String, val nombre: String) { VIAJE("🏖️", "Mi viaje"), CAMBIO("💱", "Cambio"), AJUSTES("⚙️", "Ajustes") }

@Composable
fun App(datos: Datos, compartido: MutableState<String?>) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var pestana by rememberSaveable { mutableStateOf(Pestana.VIAJE) }
    /** null = todavía no se leyó Mi plata (o no está); si no, el aguinaldo que dice. */
    var aguinaldo by remember { mutableStateOf<Double?>(null) }
    /** La primera vez espera a traer los viajes de Mis cosas antes de mostrar el panel. */
    var listo by remember { mutableStateOf(datos.migrado) }
    val aviso = remember { SnackbarHostState() }
    fun avisar(t: String) { alcance.launch { aviso.showSnackbar(t) } }

    /* 🔗 Al abrir: lee Mi plata (aguinaldo, claves de la IA y, la primera vez, los viajes) */
    LaunchedEffect(Unit) {
        val d = withContext(Dispatchers.IO) { PuenteMiPlata.leer(ctx) }
        if (d != null) {
            aguinaldo = d.aguinaldo
            if (Gemini.clave(ctx).isBlank() && d.gemini.isNotBlank()) withContext(Dispatchers.IO) { Gemini.guardarClave(ctx, d.gemini) }
            if (Poe.clave(ctx).isBlank() && d.poe.isNotBlank()) withContext(Dispatchers.IO) { Poe.guardarClave(ctx, d.poe) }
            if (!datos.migrado) {
                if (d.hayViajes) { datos.traerViajes(d.viajes!!); avisar("🧳 Traje tus viajes de Mis cosas") } else datos.marcarMigrado()
            }
            val f = datos.fondo
            if (f.aportes.any { it.deMiPlata && it.monto != d.aguinaldo }) datos.guardarFondo(f.conAguinaldo(d.aguinaldo))
        } else if (!datos.migrado) datos.marcarMigrado()
        listo = true
    }

    Scaffold(containerColor = k.fondo, snackbarHost = { SnackbarHost(aviso) },
        bottomBar = {
            NavigationBar(containerColor = k.tarjeta, tonalElevation = 0.dp) {
                Pestana.entries.forEach { p ->
                    NavigationBarItem(selected = pestana == p, onClick = { pestana = p },
                        icon = { Text(p.icono, fontSize = 20.sp) },
                        label = { Text(p.nombre, fontWeight = if (pestana == p) FontWeight.Bold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = k.verdeClaro, selectedTextColor = k.texto, unselectedTextColor = k.suave))
                }
            }
        }) { pad ->
        AnimatedContent(pestana, Modifier.padding(pad).fillMaxSize(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "pestana") { p ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().imePadding()) {
                when (p) {
                    Pestana.VIAJE -> {
                        Encabezado("🏖️ Mi viaje")
                        if (!listo) Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        else key(datos.vuelta) {
                            PantallaViaje(datos.crudo, datos.fondo.total,
                                alGuardar = { datos.guardarViaje(it) },
                                alCambiarDeViaje = { actual, i -> datos.cambiarDeViaje(actual, i) },
                                alBorrarViaje = { datos.borrarViaje(); avisar("Viaje borrado") }) { v ->
                                PlataDelViaje(v, datos.fondo, aguinaldo) { datos.guardarFondo(it) }
                            }
                        }
                    }
                    Pestana.CAMBIO -> { Encabezado("💱 Cambio"); PantallaCambio(Vacaciones.desde(datos.crudo).moneda) }
                    Pestana.AJUSTES -> { Encabezado("⚙️ Ajustes"); PantallaAjustes(datos, aguinaldo != null, ::avisar) }
                }
            }
        }
    }

    AvisoActualizacion()

    /* 🏡 Llegó un link o una captura desde Airbnb, Booking… */
    compartido.value?.let { t ->
        DialogoLinkCompartido(t, datos.crudo, alCerrar = { compartido.value = null }, alElegir = { i ->
            compartido.value = null
            pestana = Pestana.VIAJE
            val c = LinkAlojamiento.extraer(t)
            if (t.startsWith(CAPTURA)) {
                avisar("📷 Leyendo la captura…")
                alcance.launch {
                    val r = withContext(Dispatchers.IO) { runCatching {
                        val jpeg = jpegDeImagen(ctx, android.net.Uri.parse(t.removePrefix(CAPTURA))) ?: throw Exception("No pude abrir la imagen")
                        Gemini.leerCaptura(ctx, jpeg, Fechas.hoy()) } }
                    r.onSuccess { l ->
                        datos.cambiarYRecargar { JsonObject(it + Vacaciones.conLecturaEn(it, i, l)) }
                        avisar("✨ " + resumenDe(l).ifBlank { "Captura leída" })
                    }.onFailure { avisar(it.message ?: "No pude leer la captura") }
                }
            } else if (c != null) {
                datos.cambiarYRecargar { JsonObject(it + Vacaciones.conLink(it, i, c.link, c.nombre)) }
                avisar("🏡 Alojamiento guardado en el viaje")
            }
        })
    }
}

@Composable
private fun Encabezado(t: String) {
    Text(t, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = LocalColores.current.texto,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp))
}

/* ---------------- 💱 Cambio: el conversor "¿Cuánto me sale?" ---------------- */

@Composable
private fun PantallaCambio(monedaViaje: String) {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val hoy = Fechas.hoy()
    var cot by remember { mutableStateOf(cotizacionesGuardadas(ctx)) }
    var buscando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    fun actualizar() {
        buscando = true; aviso = null
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Divisas.bajar(hoy) } }
            buscando = false
            r.onSuccess { cot = it; guardarCotizaciones(ctx, it) }.onFailure { aviso = it.message }
        }
    }
    LaunchedEffect(Unit) { if (cot?.fecha != hoy) actualizar() }
    Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
        ConversorDivisas(cot, monedaViaje, buscando, aviso, alActualizar = { actualizar() }, alCargarAMano = { cot = it; guardarCotizaciones(ctx, it) })
    }
}

/* ---------------- ⚙️ Ajustes ---------------- */

@Composable
private fun PantallaAjustes(datos: Datos, hayMiPlata: Boolean, avisar: (String) -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var gemini by remember { mutableStateOf(Gemini.clave(ctx)) }
    var poe by remember { mutableStateOf(Poe.clave(ctx)) }
    var traer by remember { mutableStateOf(false) }

    Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Tarjeta {
            Titulo("🔗 Mi plata")
            Text(if (hayMiPlata) "Conectada: leo tu aguinaldo y tus claves de la IA. Lo de Mi plata no se toca."
                else "No encontré Mi plata (o es una versión vieja). Actualizala y abrí Mis vacaciones de nuevo.",
                fontSize = 13.sp, color = if (hayMiPlata) k.bien else k.naranja)
            OutlinedButton(onClick = { traer = true }, Modifier.fillMaxWidth(), enabled = hayMiPlata) { Text("🧳 Traer de nuevo mis viajes de Mis cosas") }
            if (PuenteMiPlata.instalada(ctx)) TextButton(onClick = { PuenteMiPlata.abrir(ctx) }) { Text("Abrir Mis cosas ↗") }
        }
        Tarjeta {
            Titulo("✨ Inteligencia artificial")
            Text("Lee las capturas de Airbnb o Booking y busca precios. Si ya la tenías en Mis cosas, la traje sola.", fontSize = 13.sp, color = k.suave)
            OutlinedTextField(gemini, { gemini = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Clave de Gemini") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation())
            OutlinedTextField(poe, { poe = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Clave de Poe (de respaldo)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation())
            Button(onClick = { Gemini.guardarClave(ctx, gemini); Poe.guardarClave(ctx, poe); avisar("Claves guardadas") }, Modifier.fillMaxWidth()) { Text("Guardar las claves") }
        }
        Tarjeta {
            Titulo("📲 Versión")
            Text("Mis vacaciones ${runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""}", color = k.texto)
            Text("Se actualiza sola: al abrir, si hay una versión nueva te ofrece \"Actualizar\".", fontSize = 13.sp, color = k.suave)
            OutlinedButton(onClick = { PedidoActualizacion.pedido++ }, Modifier.fillMaxWidth()) { Text("🔄 Buscar actualización") }
        }
    }

    if (traer) AlertDialog(onDismissRequest = { traer = false }, containerColor = k.tarjeta,
        title = { Text("¿Traer de nuevo los viajes?", fontWeight = FontWeight.Bold) },
        text = { Text("Los viajes de Mis vacaciones se reemplazan por los que hay en Mis cosas. El fondo del viaje (quién pone cuánto) queda igual.") },
        confirmButton = { TextButton(onClick = {
            traer = false
            alcance.launch {
                val d = withContext(Dispatchers.IO) { PuenteMiPlata.leer(ctx) }
                if (d?.hayViajes == true) { datos.traerViajes(d.viajes!!); avisar("🧳 Viajes traídos de Mis cosas") }
                else avisar("En Mis cosas no hay viajes guardados")
            }
        }) { Text("Traer") } },
        dismissButton = { TextButton(onClick = { traer = false }) { Text("Cancelar") } })
}
