package com.miplata.vacaciones

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.ia.Gemini
import com.miplata.kotlin.ia.Poe
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.LinkAlojamiento
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.CAPTURA
import com.miplata.kotlin.ui.DialogoLinkCompartido
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.jpegDeImagen
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.resumenDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/* 🧭 Mis vacaciones: abajo, 3 botones fijos (Mi viaje · Cambio · Ajustes). En Mi viaje, el panel y sus partes. */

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
    BackHandler(enabled = pestana != Pestana.VIAJE) { pestana = Pestana.VIAJE }
    val enInicio = pestana == Pestana.VIAJE && Pantalla.enElInicio
    val abrirPaseos by GuiaPaseos.abrirPaseos
    LaunchedEffect(abrirPaseos) { if (abrirPaseos) pestana = Pestana.VIAJE }
    fun avisar(t: String) { alcance.launch { aviso.showSnackbar(t) } }
    fun avisarConDeshacer(t: String, deshacer: () -> Unit) { alcance.launch {
        if (aviso.showSnackbar(t, "Deshacer", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) deshacer() } }
    /* 💱 al cambiar de pestaña (por ejemplo, después de tocar una cotización en Cambio): la página de Mariela recibe las nuevas */
    LaunchedEffect(pestana) { runCatching { datos.sincro?.subirCambio() } }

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

    /* 🤝 Lo que pagó Mariela con su tarjeta pasa solo a Mis cosas (al abrir y con cada cambio). Lo manda un solo teléfono: el que arma el plan. */
    LaunchedEffect(listo, datos.crudo["gastado"]) {
        if (!listo || datos.sincro?.let { it.activo && !it.armaElPlan } == true) return@LaunchedEffect
        val p = ctx.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)
        val deudas = datos.deudasPorViaje()
        val firma = JsonObject(deudas.filterValues { it.isNotEmpty() }.mapValues { com.miplata.kotlin.nucleo.LeDebo.aJson(it.value) }).toString()
        val antes = p.getString("deudas_mandadas", "{}")
        if (firma == "{}" && antes == "{}") return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        val r = withContext(Dispatchers.IO) { PuenteMiPlata.mandarDeudas(ctx, deudas) }
        if (r == PuenteMiPlata.Envio.LISTO) p.edit().putString("deudas_mandadas", firma).apply()
        if (firma != antes) when (r) {
            PuenteMiPlata.Envio.LISTO -> avisar(if (firma == "{}") "✓ Ya no figura la deuda con Mariela en Mis cosas" else "🤝 Actualizado en Mis cosas: lo que le debés a Mariela")
            PuenteMiPlata.Envio.VIEJA -> avisar("Actualizá Mis cosas y volvé a abrir Mis vacaciones: así te recuerda lo que le debés a Mariela")
            PuenteMiPlata.Envio.NO_ESTA -> avisar("No encontré Mis cosas en este teléfono: la deuda con Mariela queda anotada solo acá")
        }
    }

    Scaffold(containerColor = if (enInicio) CIELO else k.fondo, snackbarHost = { SnackbarHost(aviso, if (enInicio) Modifier.navigationBarsPadding().padding(bottom = 88.dp) else Modifier) }, contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { if (!enInicio) BarraDeAbajo(pestana) { pestana = it } }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().statusBarsPadding()) {
            when (pestana) {
                Pestana.VIAJE -> if (!listo) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else key(datos.vuelta) { MiViaje(datos, aguinaldo, ::avisar, ::avisarConDeshacer, alConvertir = { pestana = Pestana.CAMBIO }, alAjustes = { pestana = Pestana.AJUSTES }) }
                Pestana.CAMBIO -> Desplazable { PantallaCambio(Vacaciones.desde(datos.crudo).moneda, alAnotar = { n, monto, mon, pesos ->
                    val v = Vacaciones.desde(datos.crudo)
                    if (v.destino.isBlank()) avisar("Primero armá el viaje en Mi viaje")
                    else {
                        datos.guardarAnotados(v.destino, v.fechaIda, datos.anotados(v.destino, v.fechaIda) + Anotado(n, monto, mon, pesos, Fechas.hoy()))
                        avisar("✓ Anotado en Lo que ya gastaron")
                    }
                }) }
                Pestana.AJUSTES -> Desplazable { PantallaAjustes(datos, aguinaldo, ::avisar, alIrAlViaje = { pestana = Pestana.VIAJE }) }
            }
        }
    }

    AvisoActualizacion()

    /* 🏡 Llegó un link o una captura desde Airbnb, Booking… (Compartir → Mis vacaciones) */
    val carga = compartido.value?.let { com.miplata.kotlin.nucleo.CargaViaje.leer(it) }
    if (carga != null) DialogoCarga(carga, Vacaciones.desde(datos.crudo), alCerrar = { compartido.value = null }) {
        compartido.value = null
        pestana = Pestana.VIAJE
        if (carga.porDolar > 0) Vacaciones.desde(datos.crudo).moneda.takeIf { it.isNotEmpty() }?.let { m ->
            ctx.getSharedPreferences("divisas", android.content.Context.MODE_PRIVATE).edit().putString("alla_$m", carga.porDolar.toString()).apply() }
        avisar(datos.cargar(carga))
        runCatching { datos.sincro?.subirCambio() }
    } else compartido.value?.takeIf { !it.startsWith("misvacaciones:") }?.let { t ->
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

/** Mi viaje: el panel y sus 5 partes. Cada parte vuelve al panel con ← o con el botón Atrás del teléfono. */
@Composable
private fun MiViaje(datos: Datos, aguinaldo: Double?, avisar: (String) -> Unit, avisarConDeshacer: (String, () -> Unit) -> Unit, alConvertir: () -> Unit, alAjustes: () -> Unit) {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val e = remember { EstadoViaje(datos.crudo, ctx, alcance) { datos.guardarViaje(it) } }
    LaunchedEffect(Unit) { e.arrancar() }
    val v = e.armar()
    /* 💾 se guarda solo con cada cambio */
    LaunchedEffect(v) { datos.guardarViaje(v) }
    var parte by rememberSaveable { mutableStateOf(Parte.PANEL) }
    /* 🎡 tocaron un aviso de la guía: derecho a Paseos */
    val abrirPaseos by GuiaPaseos.abrirPaseos
    LaunchedEffect(abrirPaseos) { if (abrirPaseos) { GuiaPaseos.abrirPaseos.value = false; if (com.miplata.kotlin.nucleo.Paseos.para(v.destino).isNotEmpty()) parte = Parte.PASEOS } }
    /* si cambia la fecha del viaje, los avisos se corren */
    LaunchedEffect(v.destino, v.fechaIda, v.dias) { kotlinx.coroutines.delay(800); withContext(Dispatchers.IO) { AvisosGuia.programar(ctx) } }
    var zonasVuelve by remember { mutableStateOf(Parte.PRECIOS) }
    var abrirProxima by remember { mutableStateOf(false) }
    var anotados by remember(v.destino, v.fechaIda, datos.crudo) { mutableStateOf(datos.anotados(v.destino, v.fechaIda)) }
    /* 💳 el primer tanque ya anotado manda: si lo pagó Mariela con su tarjeta (o no), el plan queda igual */
    LaunchedEffect(anotados) {
        anotados.firstOrNull { it.parada == com.miplata.kotlin.nucleo.EnElCamino.SALIDA && it.monto > 0 }?.let { e.tanqueMariela = it.mariela }
    }
    fun elegirTanque(mariela: Boolean) {
        e.tanqueMariela = mariela
        if (anotados.any { it.parada == com.miplata.kotlin.nucleo.EnElCamino.SALIDA && it.monto > 0 && it.mariela != mariela }) {
            datos.guardarAnotados(v.destino, v.fechaIda, anotados.map { a ->
                if (a.parada != com.miplata.kotlin.nucleo.EnElCamino.SALIDA || a.monto <= 0) a
                else a.copy(mariela = mariela, vence = if (mariela) com.miplata.kotlin.nucleo.LeDebo.venceDe(a.fecha) else "") })
            anotados = datos.anotados(v.destino, v.fechaIda)
        }
    }
    /* ✅ el alojamiento está pagado si está anotado su pago (Mariela también lo ve en Gastos) */
    LaunchedEffect(anotados) { e.alojPagado = anotados.any { it.esAlojamiento && it.monto > 0 } }
    fun pagarAlojamiento(pagado: Boolean) {
        val sin = anotados.filter { !it.esAlojamiento }
        val mon = e.alojMon
        val precio = com.miplata.kotlin.nucleo.LoQueQueda.precioDeCompra(mon, datos.bolsillo(v.destino, v.fechaIda).cambios, 0.0).takeIf { it > 0 }
            ?: if (mon == "USD") dolarBanco(ctx, v) else v.copy(conTarjeta = false).factorDe(mon)
        datos.guardarAnotados(v.destino, v.fechaIda, if (!pagado) sin else sin + Anotado("Alojamiento", v.alojTotal, mon,
            v.alojTotal * precio, e.hoy, com.miplata.kotlin.nucleo.EnElCamino.Tipo.OTRO.clave, parada = com.miplata.kotlin.nucleo.EnElCamino.ALOJAMIENTO))
        anotados = datos.anotados(v.destino, v.fechaIda)
        avisar(if (pagado) "✓ Alojamiento pagado: ya no lo cuento en la plata para llevar" else "El alojamiento vuelve a contar en la plata para llevar")
    }
    /* 📅 si cambian la fecha de salida, lo anotado y el bolsillo van con el viaje (salvo que otro viaje guardado use la fecha vieja) */
    var fechaDeLoAnotado by remember { mutableStateOf(v.destino to v.fechaIda) }
    LaunchedEffect(v.destino, v.fechaIda) {
        val (destinoAntes, fechaAntes) = fechaDeLoAnotado
        if (destinoAntes == v.destino && fechaAntes != v.fechaIda && e.otrosViajes.none { it.destino == v.destino && it.fechaIda == fechaAntes })
            datos.mudarFecha(v.destino, fechaAntes, v.fechaIda)
        fechaDeLoAnotado = v.destino to v.fechaIda
    }
    /* 👫 Viajar de a dos: solo si el viaje está compartido */
    val compartiendo = datos.sincro?.takeIf { it.activo }
    /* un viaje de prueba no se comparte: sus pantallas no mandan nada */
    val sincro = compartiendo?.takeIf { it.esElAbierto }
    val quienMira = compartiendo?.gente?.firstOrNull { !it.equals(compartiendo.yo, true) } ?: ""
    var cambiarCompartido by remember { mutableStateOf(false) }
    BackHandler(enabled = parte != Parte.PANEL) { parte = when (parte) { Parte.DONDE -> Parte.PLATA; Parte.ZONAS -> zonasVuelve; else -> Parte.PANEL } }
    val elegirCaptura = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> u?.let { e.leerCaptura(it) } }
    fun captura() = elegirCaptura.launch("image/*")
    val volver = { parte = Parte.PANEL }
    val precios = rememberPrecios()
    val guardado = datos.bolsillo(v.destino, v.fechaIda)
    val bolsillo = guardado.conFondo(datos.fondo.total)
    val base = remember(v, precios) { com.miplata.kotlin.nucleo.DiaPorDia.base(v, precios) }
    val sacados = datos.sacados(v.fechaIda)
    val plata = laPlata(ctx, v, bolsillo, anotados, e.hoy, datos.volverListo(v.fechaVuelta), base, sacados)
    /* 🏔️ el inicio nuevo va de borde a borde y con sus propios botones abajo */
    val nuevoInicio = parte == Parte.PANEL && plata.plan != null
    LaunchedEffect(nuevoInicio) { Pantalla.enElInicio = nuevoInicio }
    DisposableEffect(Unit) { onDispose { Pantalla.enElInicio = false } }
    /* 📅 si la app queda abierta de un día para el otro, la fecha se corre sola */
    LaunchedEffect(Unit) { while (true) { e.hoy = com.miplata.kotlin.nucleo.Fechas.hoy(); kotlinx.coroutines.delay(60_000) } }
    PermisoParaAvisar(v, e.hoy)
    fun volverListo(si: Boolean) {
        datos.guardarVolverListo(v.fechaVuelta, si); AvisoVolver.apagar(ctx)
        if (si) avisarConDeshacer("✓ Listo, no te lo recuerdo más") { datos.guardarVolverListo(v.fechaVuelta, false) }
    }
    fun anotar(l: List<Anotado>) { datos.guardarAnotados(v.destino, v.fechaIda, l); anotados = datos.anotados(v.destino, v.fechaIda) }
    fun cambie(c: com.miplata.kotlin.nucleo.EnElCamino.Cambio, yaCompre: Boolean) {
        val faltaba = guardado.falta
        datos.guardarBolsillo(v.destino, v.fechaIda, guardado.conCambio(c, yaCompre))
        avisarConDeshacer("✓ Sumaste ${montoMoneda(c.montoA, c.a)} y salieron ${montoMoneda(c.montoDe, c.de)}") {
            val b = datos.bolsillo(v.destino, v.fechaIda); val i = b.cambios.lastIndexOf(c)
            if (i >= 0) datos.guardarBolsillo(v.destino, v.fechaIda, b.copy(cambios = b.cambios.filterIndexed { j, _ -> j != i }, falta = faltaba))
        }
    }
    /* ✕ una compra que no hicieron: la plata vuelve y eso falta de nuevo */
    fun quitarCambio(c: com.miplata.kotlin.nucleo.EnElCamino.Cambio) {
        val b = datos.bolsillo(v.destino, v.fechaIda); val i = b.cambios.lastIndexOf(c)
        if (i < 0) return
        datos.guardarBolsillo(v.destino, v.fechaIda, b.copy(cambios = b.cambios.filterIndexed { j, _ -> j != i }, falta = com.miplata.kotlin.nucleo.PlataDelViaje.trasQuitar(b.falta, c)))
        avisar("✓ Borrado")
    }
    /* 👛 contaron la plata: la cuenta se acomoda para que les quede justo eso */
    fun tenemos(tienen: Map<String, Double>) {
        val b = guardado.copy(contado = true)
        datos.guardarBolsillo(v.destino, v.fechaIda, b.copy(inicio = com.miplata.kotlin.nucleo.LoQueQueda.inicioPara(tienen, anotados.salioDe(b), b.cambios)))
        avisar("✓ Guardado")
    }

    AnimatedContent(parte, Modifier.fillMaxSize(), label = "parte", transitionSpec = {
        if (targetState == Parte.PANEL) (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
        else (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
    }) { p ->
        CompositionLocalProvider(LocalAPesos provides aPesosDelViaje(v)) { Desplazable(suelto = p == Parte.PANEL && plata.plan != null) {
            when (p) {
                Parte.PANEL, Parte.CUENTAS -> {
                    val cartel: @Composable () -> Unit = {
                    val otro = compartiendo?.takeIf { sincro == null }?.viaje
                    if (otro != null) CartelDePrueba(com.miplata.kotlin.nucleo.Ruta.corto(otro.destino).substringBefore(','),
                        quienMira, alCompartir = if (compartiendo?.armaElPlan == true && v.destino.isNotBlank()) ({ cambiarCompartido = true }) else null) { datos.volverAlCompartido() }
                    if (cambiarCompartido && otro != null) DialogoCompartirEste(v, com.miplata.kotlin.nucleo.Ruta.corto(otro.destino).substringBefore(','),
                        quienMira, alCerrar = { cambiarCompartido = false }) { cambiarCompartido = false; datos.compartirElAbierto(); avisar("👫 Listo: ahora ve este viaje, con el mismo link") }
                    }
                    if (plata.plan == null) cartel()
                    PantallaPanel(e, v, datos.fondo.total, datos.fondo.aportes.size, ir = { parte = it },
                    alCambiarDeViaje = { i -> datos.cambiarDeViaje(v, i) }, alBorrar = { datos.borrarViaje(); avisar("Viaje borrado") },
                    alImportar = { nuevo -> datos.cambiarYRecargar { JsonObject(it + (Vacaciones.CLAVE to nuevo.aJson())) }; avisar("✨ Precios actualizados con Gemini") },
                    anotados = anotados, alAnotarProxima = { abrirProxima = true; parte = Parte.CAMINO },
                    lista = datos.lista(v.fuera, e.enAuto, v.moneda), cantidadDocumentos = datos.documentos.size, sincro = sincro, precios = precios, aportes = datos.fondo.aportes, bolsillo = bolsillo,
                    plata = plata, alAnotar = { anotar(anotados + it) }, alConvertir = alConvertir, alTener = ::tenemos, alVolverListo = ::volverListo,
                    base = base, alVolver = volver.takeIf { p == Parte.CUENTAS }, alAjustes = alAjustes, arriba = cartel, sacados = sacados, alSacar = { datos.guardarSacados(v.fechaIda, it) })
                }
                Parte.DESTINO -> PantallaDestino(e, ::captura, volver)
                Parte.RUTA -> PantallaRuta(e, v, volver)
                Parte.ALOJAMIENTO -> PantallaAlojamiento(e, v, ::captura, volver, alZonas = { zonasVuelve = Parte.ALOJAMIENTO; parte = Parte.ZONAS },
                    pagado = anotados.firstOrNull { it.esAlojamiento && it.monto > 0 }, alPagar = ::pagarAlojamiento)
                Parte.GASTOS -> PantallaGastos(e, v, anotados, alAnotar = { l -> datos.guardarAnotados(e.destino, e.fechaIda, l); anotados = datos.anotados(e.destino, e.fechaIda) }, alVolver = volver, sincro = sincro, alVerPrecios = { parte = Parte.PRECIOS }, fondo = datos.fondo.total, plata = plata, alTener = ::tenemos)
                Parte.CAMINO -> {
                    val prox = abrirProxima
                    LaunchedEffect(Unit) { abrirProxima = false }
                    PantallaCamino(v, e.hoy, anotados, alGuardar = { l -> datos.guardarAnotados(v.destino, v.fechaIda, l); anotados = datos.anotados(v.destino, v.fechaIda) },
                        bolsillo = bolsillo, guardado = guardado, alGuardarBolsillo = { datos.guardarBolsillo(v.destino, v.fechaIda, it) },
                        alVolver = volver, abrirProxima = prox, sincro = sincro)
                }
                Parte.LISTA -> PantallaLista(datos.lista(v.fuera, e.enAuto, v.moneda), v.diasHasta(e.hoy),
                    com.miplata.kotlin.nucleo.Ruta.corto(v.destino).substringBefore(','), alCambiar = { datos.guardarLista(it) }, alVolver = volver, sincro = compartiendo)
                Parte.CARGA -> PantallaNafta(e, v, alAnotar = { a -> datos.guardarAnotados(v.destino, v.fechaIda, anotados.conCarga(a)); anotados = datos.anotados(v.destino, v.fechaIda) },
                    sincro = sincro, alVolver = volver)
                Parte.DOCUMENTOS -> PantallaDocumentos(datos.documentos, alCambiar = { datos.guardarDocumentos(it) }, avisar = avisar, alVolver = volver)
                Parte.PLATA -> PantallaPlata(e, v, datos.fondo, aguinaldo, e.hoy, alCambiar = { datos.guardarFondo(it) }, alVolver = volver,
                    alDondeCargar = { parte = Parte.DONDE }, precios = precios, alTanque = ::elegirTanque, plata = plata, bolsillo = bolsillo, anotados = anotados, alCambie = ::cambie, alTener = ::tenemos, alQuitarCambio = ::quitarCambio,
                    alCambiarAlla = { datos.guardarBolsillo(v.destino, v.fechaIda, guardado.copy(cambianAlla = it)) },
                    alFaltar = { m, n -> datos.guardarBolsillo(v.destino, v.fechaIda, guardado.copy(falta = guardado.falta + (m to n), cambianAlla = if (m == v.moneda) n <= 0 else guardado.cambianAlla)); avisar("✓ Guardado") },
                    alVolverListo = ::volverListo)
                Parte.PRECIOS -> PantallaPrecios(v, precios, e.hoy, volver, e, alZonas = { zonasVuelve = Parte.PRECIOS; parte = Parte.ZONAS })
                Parte.PASEOS -> PantallaPaseos(v, volver, sacados) { datos.guardarSacados(v.fechaIda, it) }
                Parte.ZONAS -> PantallaZonas(v, precios, e.hoy, alVolver = { parte = zonasVuelve })
                Parte.DONDE -> PantallaNafta(e, v, alAnotar = { a -> datos.guardarAnotados(v.destino, v.fechaIda, anotados.conCarga(a)); anotados = datos.anotados(v.destino, v.fechaIda) },
                    sincro = sincro, alVolver = { parte = Parte.PLATA }, enLaRuta = false)
            }
        } }
    }
}

/** Una pantalla que se desliza hacia arriba y abajo, con el margen de siempre. */
@Composable
private fun Desplazable(suelto: Boolean = false, contenido: @Composable ColumnScope.() -> Unit) {
    if (suelto) Column(Modifier.fillMaxSize(), content = contenido)
    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp).padding(bottom = 28.dp), content = contenido)
}

/** Los 3 botones fijos de abajo; el elegido lleva la pastilla con los colores del atardecer. */
@Composable
private fun BarraDeAbajo(actual: Pestana, alElegir: (Pestana) -> Unit) {
    val k = LocalColores.current
    Column(Modifier.background(k.barra)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(k.linea))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceAround) {
            Pestana.entries.forEach { p ->
                val on = p == actual
                Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable { alElegir(p) }.padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.clip(RoundedCornerShape(14.dp))
                        .background(if (on) Brush.linearGradient(listOf(Color(0xFFFF7A45), Color(0xFFE8487E))) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                        .padding(horizontal = 18.dp, vertical = 3.dp)) { Text(p.icono, fontSize = 21.sp) }
                    Text(p.nombre, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) k.texto else k.suave)
                }
            }
        }
    }
}
