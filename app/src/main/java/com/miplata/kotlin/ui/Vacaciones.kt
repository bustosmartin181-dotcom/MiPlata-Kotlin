package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.miplata.kotlin.nucleo.Aguinaldo
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.GuiaGastos
import com.miplata.kotlin.nucleo.LinkAlojamiento
import com.miplata.kotlin.nucleo.NaftaRuta
import com.miplata.kotlin.nucleo.PeajesChile
import com.miplata.kotlin.nucleo.PeajesRuta
import com.miplata.kotlin.nucleo.Rubro
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.Viaje
import com.miplata.kotlin.nucleo.ViajeRuta

/* 🏖️ Vacaciones (nueva): un viaje por pasos.
   1) ¿A dónde y cuándo?  2) La ruta (km, días de manejo, dónde dormir y dónde cargar nafta)
   3) Los gastos (con precios de internet)  4) El resumen (total, aguinaldo y cuánto juntar por mes).
   No toca tus números hasta que tocás "Cargar": entra como un solo gasto importante del período. */

/** ¿Ya hay unas vacaciones cargadas en este período? */
fun vacacionesCargadas(S: Estado) = S.items.any { it.n == Vacaciones.NOMBRE_GASTO }

/** La tarjeta de la pantalla Plan que abre la ventanita. Con un viaje armado se pinta de atardecer y cuenta los días que faltan. */
@Composable
fun TarjetaVacaciones(S: Estado, alAbrirAca: () -> Unit) {
    val k = LocalColores.current
    /* 🏖️ Si está instalada la app Mis vacaciones, el viaje se abre allá (acá los datos quedan guardados, sin tocar) */
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val appNueva = remember { ctx.packageManager.getLaunchIntentForPackage("com.miplata.vacaciones") }
    val alAbrir: () -> Unit = if (appNueva != null) ({ runCatching { ctx.startActivity(appNueva) }.onFailure { alAbrirAca() } }) else alAbrirAca
    if (appNueva != null) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(DEGRADE_VACACIONES).clickable(onClick = alAbrir).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("🏖️ Vacaciones", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Abrir Mis vacaciones ↗", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text("Tus viajes ahora están en su propia app", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
        }
        return
    }
    val v = Vacaciones.desde(S.crudo)
    val cargadas = vacacionesCargadas(S)
    if (v.destino.isNotBlank() && !cargadas) {
        val faltan = v.diasHasta(Fechas.hoy())
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(DEGRADE_VACACIONES).clickable(onClick = alAbrir).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🏖️ ${Ruta.corto(v.destino)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text("Abrir ›", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Text(when (faltan) { null -> "${v.diasViaje} días de viaje"; 0 -> "¡Hoy salen! 🎉"; 1 -> "¡Mañana salen! 🧳"; else -> "Faltan $faltan días ✈️" },
                color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            val otros = Vacaciones.otros(S.crudo).size
            Text(listOfNotNull(if (v.total > 0) "${dinero(v.total)} · ${v.diasViaje} días para 2" else null,
                if (otros > 0) "+$otros viaje${if (otros > 1) "s" else ""} más" else null).joinToString(" · "),
                color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        return
    }
    Tarjeta(Modifier.clickable(onClick = alAbrir)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Titulo("🏖️ Vacaciones"); Spacer(Modifier.weight(1f))
            Text("Abrir", color = k.verde, fontWeight = FontWeight.SemiBold)
        }
        Text(when {
            cargadas -> "Cargadas en este período como gasto importante"
            v.total > 0 -> "Simulación: ${v.diasViaje} días · ${dinero(v.total)}"
            Vacaciones.otros(S.crudo).isNotEmpty() -> "Tenés ${Vacaciones.otros(S.crudo).size} viaje(s) guardado(s): tocá para verlos"
            else -> "Armá el viaje y mirá cuánto sale, con cambio de divisas"
        }, fontSize = 14.sp, color = if (cargadas) k.verde else k.suave, fontWeight = FontWeight.SemiBold)
    }
}

private const val ALOJ = "Alojamiento (por noche)"
private const val COMIDA = "Comida (por día)"
private const val SALIDAS = "Salidas y paseos (por día)"

/** Un gasto extra que agregás vos. */
private class Otro(n: String, m: String, d: Boolean) { var n by mutableStateOf(n); var m by mutableStateOf(m); var d by mutableStateOf(d) }

/** La ventanita emergente: el viaje por pasos. */
@Composable
fun HojaVacaciones(S: Estado, alCerrar: () -> Unit, alGuardar: (Vacaciones) -> Unit, alCargar: (Vacaciones) -> Unit,
                   alCambiarDeViaje: (Vacaciones, Int?) -> Unit = { _, _ -> }, alBorrarViaje: () -> Unit = {},
                   alGuardarSinCerrar: (Vacaciones) -> Unit = {}) {
    val k = LocalColores.current
    val g = remember { Vacaciones.desde(S.crudo) }
    fun montoDe(empieza: String) = g.rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith(empieza, true) }?.monto ?: 0.0
    val vjG = g.viaje ?: Viaje()

    /* 0 = el panel del viaje; 1 a 4 = los pasos. Un viaje nuevo arranca por el paso 1. */
    var paso by remember { mutableIntStateOf(if (g.destino.isBlank()) 1 else 0) }
    /* 1) destino y fechas */
    var destino by remember { mutableStateOf(g.destino) }
    var desde by remember { mutableStateOf(g.desde) }
    var lugarDestino by remember { mutableStateOf(g.lugarDestino) }
    var lugarDesde by remember { mutableStateOf(g.lugarDesde) }
    var fechaIda by remember { mutableStateOf(g.fechaIda) }
    var dias by remember { mutableIntStateOf(g.dias) }
    var conMascota by remember { mutableStateOf(g.conMascota) }
    var enAuto by remember { mutableStateOf(vjG.medio != Viaje.AVION) }
    /* 2) la ruta */
    var kmIda by remember { mutableStateOf(vjG.kmIda) }
    var horasIda by remember { mutableStateOf(g.horasIda) }
    var horasMax by remember { mutableIntStateOf(g.horasMax) }
    var etapas by remember { mutableStateOf(g.etapas) }
    var huecos by remember { mutableStateOf(g.huecos) }
    var cadaHoras by remember { mutableStateOf(g.cadaHoras) }
    var descansos by remember { mutableStateOf(g.paradas) }
    var kmEst by remember { mutableStateOf<List<Double>>(emptyList()) }
    var fuera by remember { mutableStateOf(g.fuera) }
    var kml by remember { mutableStateOf(textoMonto(if (vjG.kmPorLitro > 0) vjG.kmPorLitro else Viaje.KML_DUNA).replace('.', ',')) }
    var precioLitro by remember { mutableStateOf(textoMonto(vjG.precioLitro.takeIf { it > 0 } ?: if (vjG.kmIda > 0) Viaje.SUPER_ESTIMADA else 0.0)) }
    var idaYVuelta by remember { mutableStateOf(vjG.idaYVuelta) }
    var pasajes by remember { mutableStateOf(textoMonto(g.rubros.firstOrNull { it.viaje?.medio == Viaje.AVION }?.monto ?: 0.0)) }
    var ruta by remember { mutableStateOf<Ruta.Resultado?>(null) }
    var calculando by remember { mutableStateOf(false) }
    var avisoRuta by remember { mutableStateOf<String?>(null) }
    var buscoEstaciones by remember { mutableStateOf(g.huecos.isNotEmpty()) }
    var avisoNafta by remember { mutableStateOf(if (vjG.precioLitro <= 0 && vjG.kmIda > 0) Viaje.FUENTE_SUPER else null) }
    /* 3) los gastos */
    var peajes by remember { mutableStateOf(textoMonto(vjG.peajes)) }
    var peajesAuto by remember { mutableStateOf(vjG.peajesAuto) }
    /* ⛽ km en Argentina (hasta la frontera) y el litro allá */
    var kmAr by remember { mutableStateOf(vjG.kmAr) }
    var frontera by remember { mutableStateOf(vjG.frontera) }
    var precioAfuera by remember { mutableStateOf(textoMonto(vjG.precioAfuera.takeIf { it > 0 }
        ?: if (g.fuera && g.moneda == "CLP") PeajesRuta.BENCINA_CL else 0.0)) }
    var midioFrontera by remember { mutableStateOf(false) }
    var peajesRuta by remember { mutableStateOf(vjG.peajesRuta) }
    var nochePaso by remember { mutableStateOf(textoMonto(g.nochePaso)) }
    var aloj by remember { mutableStateOf(textoMonto(montoDe("Alojamiento"))) }
    var comida by remember { mutableStateOf(textoMonto(montoDe("Comida"))) }
    var salidas by remember { mutableStateOf(textoMonto(montoDe("Salidas"))) }
    var imp by remember { mutableIntStateOf(g.imprevistos) }
    val otros = remember { mutableStateListOf(*g.rubros.filter { r -> r.viaje == null && listOf("Alojamiento", "Comida", "Salidas").none { r.n.trim().startsWith(it, true) } }
        .map { Otro(it.n, textoMonto(it.monto), it.porDia) }.toTypedArray()) }
    var estimando by remember { mutableStateOf(false) }
    var avisoIA by remember { mutableStateOf<String?>(null) }
    var notaIA by remember { mutableStateOf<String?>(null) }
    var verSitios by remember { mutableStateOf(false) }
    var buscandoAloj by remember { mutableStateOf(false) }
    var opciones by remember { mutableStateOf<List<com.miplata.kotlin.nucleo.OpcionAlojamiento>>(emptyList()) }
    var avisoAloj by remember { mutableStateOf<String?>(null) }
    /* 4) el resumen */
    var aparte by remember { mutableStateOf(g.aparte) }
    /* 💱 la plata de allá */
    var moneda by remember { mutableStateOf(g.moneda) }
    var gastosAlla by remember { mutableStateOf(g.rubros.any { it.extranjera }) }
    /* el alojamiento tiene su propia moneda: Airbnb y Booking muchas veces muestran dólares */
    var alojElegida by remember { mutableStateOf(g.alojamiento?.let { a -> a.moneda.ifEmpty { if (a.extranjera) g.moneda else "ARS" } } ?: "ARS") }
    var calculoOferta by remember { mutableStateOf(false) }
    var ofertaTotal by remember { mutableStateOf("") }
    var ofertaNoches by remember { mutableStateOf("") }
    var conTarjeta by remember { mutableStateOf(g.conTarjeta) }
    var cot by remember { mutableStateOf<Divisas.Cotizaciones?>(null) }
    var buscandoCot by remember { mutableStateOf(false) }
    var avisoCot by remember { mutableStateOf<String?>(null) }
    /* 🧳 los otros viajes posibles */
    val otrosViajes = remember { Vacaciones.otros(S.crudo) }
    /* 🏡 el alojamiento elegido (link de Airbnb, Booking…) y dónde queda */
    var linkAloj by remember { mutableStateOf(g.linkAloj) }
    var nombreAloj by remember { mutableStateOf(g.nombreAloj) }
    var alojLat by remember { mutableStateOf(g.alojLat) }
    var alojLon by remember { mutableStateOf(g.alojLon) }
    var alojBuscado by remember { mutableStateOf(g.alojBuscado) }
    var ubicando by remember { mutableStateOf(false) }
    var avisoLink by remember { mutableStateOf<String?>(null) }
    var resumenLectura by remember { mutableStateOf<String?>(null) }   // "✨ 2 → 7 ene · 5 noches · US$ 209 en total"
    var leyendoCaptura by remember { mutableStateOf(false) }
    var avisoCaptura by remember { mutableStateOf<String?>(null) }
    val portapapeles = androidx.compose.ui.platform.LocalClipboardManager.current
    var borrando by remember { mutableStateOf(false) }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val alcance = rememberCoroutineScope()
    val abrir = androidx.compose.ui.platform.LocalUriHandler.current
    val yaCargada = vacacionesCargadas(S)
    val hoy = Fechas.hoy()

    val alla = gastosAlla && moneda != "ARS"
    val monedasAloj = listOf("ARS", "USD", moneda).distinct()
    val alojMon = alojElegida.takeIf { it in monedasAloj } ?: "ARS"
    fun armar(): Vacaciones {
        val viaje = if (enAuto) Viaje(Viaje.AUTO, kmIda, aDecimal(kml), aNumero(precioLitro), idaYVuelta, aNumero(peajes),
            kmAr.takeIf { fuera } ?: 0.0, frontera.takeIf { fuera } ?: "", aNumero(precioAfuera), peajesAuto, peajesRuta) else Viaje(Viaje.AVION)
        val rubros = listOf(Rubro("Viaje", if (enAuto) 0.0 else aNumero(pasajes), false, viaje),
            Rubro(ALOJ, aNumero(aloj), true, moneda = alojMon), Rubro(COMIDA, aNumero(comida), true, extranjera = alla),
            Rubro(SALIDAS, aNumero(salidas), true, extranjera = alla)) +
            otros.filter { it.n.isNotBlank() || aNumero(it.m) > 0 }.map { Rubro(it.n.trim(), aNumero(it.m), it.d, extranjera = alla) }
        return Vacaciones(dias, rubros, imp, aparte, destino.trim(), desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, g.presupuesto,
            lugarDestino?.lat ?: 0.0, lugarDestino?.lon ?: 0.0, lugarDesde?.lat ?: 0.0, lugarDesde?.lon ?: 0.0, fechaIda, conMascota,
            horasMax, if (enAuto) horasIda else 0.0, etapas, huecos, aNumero(nochePaso), fuera,
            cadaHoras = cadaHoras, paradas = if (enAuto) descansos else emptyList(),
            moneda = moneda, cambio = cot?.pesos(moneda)?.takeIf { it > 0 } ?: g.cambio.takeIf { moneda == g.moneda } ?: 0.0,
            dolar = cot?.oficial ?: g.dolar, conTarjeta = conTarjeta,
            linkAloj = linkAloj, nombreAloj = nombreAloj, alojLat = alojLat, alojLon = alojLon, alojBuscado = alojBuscado, tarifas = g.tarifas, guia = g.guia, guiaMoneda = g.guiaMoneda)
    }
    val v = armar()
    /** Un monto de los gastos de allá pasado a pesos (con el 30% si va con tarjeta). */
    fun enPesos(x: Double) = if (alla) x * v.factorMoneda else x
    /** Lo mismo sin el 30% de la tarjeta (para los dólares a comprar). */
    fun sinPesos(x: Double) = if (alla) x * v.copy(conTarjeta = false).factorMoneda else x
    val simbolo = if (alla) Divisas.moneda(moneda).simbolo else "$"

    /** Trae las cotizaciones de hoy (y las guarda en el teléfono para usarlas sin internet). */
    fun actualizarCotizaciones() {
        buscandoCot = true; avisoCot = null
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Divisas.bajar(hoy) } }
            buscandoCot = false
            r.onSuccess { cot = it; guardarCotizaciones(ctx, it) }.onFailure { avisoCot = it.message }
        }
    }
    LaunchedEffect(Unit) {
        cot = cotizacionesGuardadas(ctx) ?: g.takeIf { it.dolar > 0 }?.let { gg ->
            Divisas.Cotizaciones(buildMap { put("USD", gg.dolar); if (gg.cambio > 0 && gg.moneda != "ARS") put(gg.moneda, gg.cambio) }, "") }
        if (cot?.fecha != hoy) actualizarCotizaciones()
    }
    /** Con el destino elegido de la lista, la moneda de allá sale sola (Chile → pesos chilenos). */
    fun monedaDelDestino(l: Ruta.Lugar) {
        alcance.launch {
            val pais = withContext(Dispatchers.IO) { Ruta.pais(l.lat, l.lon) } ?: return@launch
            moneda = Divisas.dePais(pais); fuera = pais != "AR"
        }
    }

    /** Mide la ruta, arma los días de manejo y busca estaciones y el precio de la súper. */
    fun calcularRuta(): kotlinx.coroutines.Job? {
        if (destino.isBlank()) return null
        calculando = true; avisoRuta = null; avisoNafta = null
        return alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Ruta.calcular(desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, destino.trim(), lugarDesde, lugarDestino) } }
            r.onFailure { calculando = false; avisoRuta = (it.message ?: "No se pudo calcular la ruta") + ". Podés poner los km a mano."; return@launch }
            val res = r.getOrThrow()
            ruta = res; kmIda = res.kmIda; horasIda = res.horasIda
            /* por dónde cruza y cuántos km se hacen en Argentina (para separar la nafta de acá de la de allá) */
            midioFrontera = true
            val fr = withContext(Dispatchers.Default) { runCatching { PeajesRuta.frontera(NaftaRuta.adelgazar(res.puntos, 1.0), res.kmIda) }.getOrNull() }
            kmAr = fr?.second ?: 0.0; frontera = fr?.first?.nombre ?: ""
            /* 🇨🇱 qué peajes de Chile cruza la ruta (todas las plazas troncales del MOP) */
            peajesRuta = withContext(Dispatchers.Default) { runCatching { PeajesChile.enRuta(res.puntos).map { it.nombre } }.getOrDefault(emptyList()) }
            val plan = withContext(Dispatchers.IO) { runCatching { ViajeRuta.planificar(res, horasMax, cadaHoras) }.getOrNull() }
            etapas = plan?.etapas.orEmpty(); huecos = plan?.huecos.orEmpty(); buscoEstaciones = plan?.buscoEstaciones == true
            descansos = plan?.paradas.orEmpty(); kmEst = plan?.kmEstaciones.orEmpty()
            val pais = withContext(Dispatchers.IO) { Ruta.pais(res.hasta.lat, res.hasta.lon) }
            fuera = pais != null && pais != "AR"
            if (pais != null) moneda = Divisas.dePais(pais)
            if (fuera && moneda == "CLP" && aNumero(precioAfuera) <= 0) precioAfuera = textoMonto(PeajesRuta.BENCINA_CL)
            calculando = false
            if (aNumero(precioLitro) <= 0 && res.puntos.isNotEmpty()) {
                avisoNafta = "Buscando el precio de la súper en el camino…"
                val p = withContext(Dispatchers.IO) { runCatching { NaftaRuta.buscar(res.puntos) } }
                avisoNafta = p.fold({ x ->
                    if (!x.viejo) { precioLitro = textoMonto(x.promedio); "Súper en tu ruta (Argentina): ${dinero(x.promedio)} el litro, promedio de ${x.estaciones} estaciones." }
                    else { precioLitro = textoMonto(Viaje.SUPER_ESTIMADA); "El precio oficial de la súper está atrasado. " + Viaje.FUENTE_SUPER }
                }, { precioLitro = textoMonto(Viaje.SUPER_ESTIMADA); "No encontré el precio de la súper en el camino. " + Viaje.FUENTE_SUPER })
            }
        }
    }
    /** Con otras horas al volante cambian los días y dónde dormís (los km son los mismos). */
    fun cambiarHoras(h: Int) {
        horasMax = h
        val res = ruta ?: return
        alcance.launch {
            val e = withContext(Dispatchers.IO) { ViajeRuta.cortes(res.kmIda, ViajeRuta.diasManejo(res.horasIda, h)).map { km ->
                val pts = NaftaRuta.adelgazar(res.puntos, 1.0); val acum = ViajeRuta.acumulado(pts)
                ViajeRuta.lugar(ViajeRuta.puntoEnKm(pts, acum, km * (acum.lastOrNull() ?: 0.0) / res.kmIda)).ifEmpty { "km ${km.toLong()}" } } }
            etapas = e
            descansos = withContext(Dispatchers.IO) { runCatching { ViajeRuta.paradas(res, h, cadaHoras, kmEst, huecos) }.getOrDefault(emptyList()) }
        }
    }
    /** Con otro rato entre descansos cambian solo las paradas. */
    fun cambiarDescanso(c: Double) {
        cadaHoras = c
        val res = ruta ?: return
        alcance.launch { descansos = withContext(Dispatchers.IO) { runCatching { ViajeRuta.paradas(res, horasMax, c, kmEst, huecos) }.getOrDefault(emptyList()) } }
    }
    LaunchedEffect(paso) { if (paso == 2 && enAuto && destino.isNotBlank() && !calculando &&
        (kmIda <= 0 || (fuera && (kmAr <= 0 || peajesRuta.isEmpty()) && !midioFrontera))) calcularRuta() }

    /** 🏡 Busca en la página del alojamiento dónde queda. Si lo dice, la ruta (km, nafta, días de manejo) va hasta la puerta.
        Al terminar guarda el viaje, así no se vuelve a buscar cada vez que abrís el panel. */
    /** ✨ Pasa al viaje lo que se leyó del link o de una captura: fechas, noches, nombre y precio del alojamiento.
        Lo que ya estaba y no vino, queda igual. El lugar exacto (si vino) lo pone quien llama. */
    fun aplicarLectura(l: LinkAlojamiento.Lectura) {
        l.entrada?.let { fechaIda = it }
        l.noches?.let { dias = it }
        if (LinkAlojamiento.partes(nombreAloj).first.isBlank() && l.titulo.isNotBlank()) nombreAloj = l.titulo
        val nombreLugar = l.lugar?.takeIf { it.lat == 0.0 && it.lon == 0.0 }?.nombre
        if (destino.isBlank() && !nombreLugar.isNullOrBlank()) { destino = nombreLugar; lugarDestino = null }
        l.precioNoche?.let { p ->
            val mon = l.moneda ?: "ARS"
            if (mon != "ARS" && mon != "USD" && moneda != mon) moneda = mon   // ej. pesos chilenos: el viaje pasa a esa moneda
            aloj = textoMonto(Math.round(p * 100) / 100.0); alojElegida = mon
        }
        resumenLectura = resumenDe(l).ifBlank { null }
    }
    /** 📷 Lee una captura de la app del alojamiento con la IA y la pasa al viaje (el link, si estaba, sigue dando el lugar exacto). */
    fun leerCaptura(uri: android.net.Uri) {
        leyendoCaptura = true; avisoCaptura = null
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                val jpeg = jpegDeImagen(ctx, uri) ?: throw Exception("No pude abrir la imagen")
                com.miplata.kotlin.ia.Gemini.leerCaptura(ctx, jpeg, hoy) } }
            leyendoCaptura = false
            r.onSuccess { aplicarLectura(it); if (paso == 0) alGuardarSinCerrar(armar()) }
                .onFailure { avisoCaptura = it.message ?: "No pude leer la captura" }
        }
    }
    val elegirCaptura = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u ->
        u?.let { leerCaptura(it) } }

    fun ubicarAlojamiento() {
        if (linkAloj.isBlank() || ubicando) return
        ubicando = true
        alcance.launch {
            val lec = withContext(Dispatchers.IO) { LinkAlojamiento.leer(linkAloj) }
            aplicarLectura(lec)
            val l = lec.lugar?.takeIf { it.lat != 0.0 || it.lon != 0.0 }
            alojBuscado = true
            if (l != null) {
                alojLat = l.lat; alojLon = l.lon
                val nombre = destino.trim().ifBlank { LinkAlojamiento.partes(nombreAloj).first.ifBlank { "Tu alojamiento" } }
                destino = nombre
                lugarDestino = Ruta.Lugar(l.lat, l.lon, nombre)
                kmIda = 0.0; horasIda = 0.0; etapas = emptyList(); huecos = emptyList(); descansos = emptyList(); ruta = null
                if (enAuto) calcularRuta()?.join() else monedaDelDestino(lugarDestino!!)
            }
            ubicando = false
            alGuardarSinCerrar(armar())
        }
    }
    /* llegó un link compartido (o se pegó) que todavía no se ubicó */
    LaunchedEffect(Unit) { if (linkAloj.isNotBlank() && !alojBuscado) ubicarAlojamiento() }
    /** 📋 Pega el link copiado (Airbnb, Booking…). Se guarda enseguida y después se busca dónde queda. */
    fun pegarLink() {
        val c = LinkAlojamiento.extraer(portapapeles.getText()?.text ?: "")
        if (c == null) { avisoLink = "No hay ningún link copiado. En Airbnb o Booking tocá Compartir → Copiar link y volvé a tocar Pegar."; return }
        avisoLink = null
        linkAloj = c.link; nombreAloj = c.nombre; alojLat = 0.0; alojLon = 0.0; alojBuscado = false
        alGuardarSinCerrar(armar())
    }

    /** Pone los precios que buscó la IA (todo se puede cambiar a mano). */
    fun completarConIA() {
        estimando = true; avisoIA = null; notaIA = null
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                com.miplata.kotlin.ia.Gemini.estimarViaje(ctx, desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, destino.trim(), dias, kmIda) } }
            estimando = false
            r.onSuccess { e ->
                /* la IA da pesos argentinos: si cargás los gastos en la moneda de allá, se pasan al cambio de hoy */
                val porUnidad = if (alla) v.factorMoneda else 1.0
                fun aAlla(x: Double) = textoMonto(Math.round(x / porUnidad).toDouble())
                if (e.alojamientoNoche > 0) { aloj = textoMonto(e.alojamientoNoche); alojElegida = "ARS"; if (aNumero(nochePaso) <= 0) nochePaso = textoMonto(e.alojamientoNoche) }
                if (e.comidaDia > 0) comida = aAlla(e.comidaDia)
                if (e.salidasDia > 0) salidas = aAlla(e.salidasDia)
                if (enAuto && e.peajesIda > 0 && !v.peajesDeLista) peajes = textoMonto(e.peajesIda * if (idaYVuelta) 2 else 1)
                if (enAuto && aNumero(precioLitro) <= 0 && e.naftaSuper > 0) precioLitro = textoMonto(e.naftaSuper)
                notaIA = (if (com.miplata.kotlin.ia.Gemini.SIN_BUSQUEDA in e.fuentes) "⚠️ Hoy se agotaron las búsquedas gratis: la IA estimó sin buscar en internet. Tomalo como referencia. "
                    else if (com.miplata.kotlin.ia.Gemini.SIN_BUSQUEDA_GRATIS in e.fuentes) "⚠️ Google hoy no deja buscar en internet gratis: la IA estimó con lo que sabe. Revisá los precios. "
                    else if (e.fuentes.isNotEmpty()) "Fuentes: ${e.fuentes.joinToString(", ")}. " else "") + e.explicacion.trim() + " Es un estimado: revisalo."
            }.onFailure { avisoIA = it.message ?: "No se pudo estimar" }
        }
    }

    if (verSitios) AlertDialog(onDismissRequest = { verSitios = false }, containerColor = k.tarjeta,
        title = { Text("🔎 Buscar en todos los sitios", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cabañas y departamentos para 2" + (if (conMascota) " que aceptan mascotas" else "") + ", en pesos argentinos" +
                    (if (v.fechaVuelta.isNotEmpty()) ", del ${Fechas.diaYMes(fechaIda)} al ${Fechas.diaYMes(v.fechaVuelta)}" else "") +
                    ". Abrí cada uno, mirá el más barato y volvé a Mi plata.", fontSize = 13.sp, color = k.suave)
                Ruta.sitios(destino.trim(), fechaIda, v.fechaVuelta, conMascota).forEach { st ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(st.nombre, fontWeight = FontWeight.SemiBold, color = k.texto)
                            Text(st.nota, fontSize = 12.sp, color = k.suave)
                        }
                        Button(onClick = { runCatching { abrir.openUri(st.link) } }) { Text("Abrir") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { verSitios = false }) { Text("Listo") } })

    Hoja(alCerrar, "🏖️ Vacaciones") {
        if (paso > 0) {
            if (destino.isNotBlank()) TextButton(onClick = { paso = 0 }, contentPadding = PaddingValues(0.dp)) { Text("← Panel del viaje", fontWeight = FontWeight.SemiBold) }
            Pasos(paso, listOf("¿A dónde?", "La ruta", "Los gastos", "El resumen")) { if (it < paso || destino.isNotBlank()) paso = it }
        }

        when (paso) {
            /* ---------------- 0) El panel del viaje ---------------- */
            0 -> {
                MisViajes(destino, v.total, otrosViajes) { alCambiarDeViaje(v, it) }
                val faltan = v.diasHasta(hoy)
                val bandera = Divisas.MONEDAS.firstOrNull { it.codigo == moneda && moneda != "USD" && moneda != "ARS" }?.bandera ?: ""
                HeroViaje(
                    ruta = "${Ruta.corto(desde.ifBlank { Vacaciones.DESDE_FABRICA })} → ${Ruta.corto(destino)} $bandera".trim(),
                    faltan = faltan,
                    chips = listOfNotNull(
                        if (v.fechaVuelta.isNotEmpty()) "${Fechas.diaYMes(fechaIda)} → ${Fechas.diaYMes(v.fechaVuelta)}" else null,
                        "$dias noche${if (dias > 1) "s" else ""}",
                        if (v.nochesPaso > 0) "+${v.nochesPaso} en ruta" else null,
                        if (enAuto) "🚗 en auto" else "✈️ en avión",
                        if (conMascota) "🐶" else null),
                    totalPesos = v.total, monedaViaje = moneda, cot = cot, alTocar = { paso = 1 })

                val viajeT = v.rubros.filter { it.viaje != null }.sumOf { v.totalRubro(it) }
                val alojT = v.rubros.filter { it.n == ALOJ }.sumOf { v.totalRubro(it) } + v.totalNochesPaso
                val comT = v.rubros.filter { it.n == COMIDA || it.n == SALIDAS }.sumOf { v.totalRubro(it) }
                fun pct(x: Double) = if (v.total > 0) "${Math.round(x * 100 / v.total)}%" else "—"
                val agui = Aguinaldo.desde(S.crudo); val parteV = agui.parteVacaciones
                val cubre = if (aparte && agui.cobrado > 0 && parteV != null) minOf(agui.quedaDe(parteV), v.total).coerceAtLeast(0.0) else 0.0
                val falta = v.total - cubre
                val meses = v.mesesHasta(hoy)

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Mosaico("🗺️", if (enAuto) "La ruta" else "El viaje", when {
                        !enAuto -> listOf("Pasajes: ${dinero(aNumero(pasajes))}" to null)
                        kmIda <= 0 -> listOf("Tocá para calcularla" to k.naranja)
                        else -> listOf("${kmTxt(kmIda)} km · ${v.diasManejoIda.coerceAtLeast(1)} día${if (v.diasManejoIda > 1) "s" else ""} de ida" to null,
                            if (viajeT <= 0) "⛽ Falta el precio de la nafta" to k.naranja
                            else "⛽ ${dinero(viajeT)} nafta y peajes" to null)
                    }, Modifier.weight(1f)) { paso = 2 }
                    Mosaico("🧾", "Los gastos", if (v.total <= 0) listOf("Cargalos o buscá precios" to k.naranja)
                        else listOf((if (aNumero(aloj) <= 0) "🏡 Falta el alojamiento" else "🏡 ${dinero(alojT)}") to (if (aNumero(aloj) <= 0) k.naranja else null),
                            "🍽️ ${dinero(comT)} comida y salidas" to null), Modifier.weight(1f)) { paso = 3 }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (fuera) Mosaico("🛂", "Frontera", listOf("Papeles para cruzar" to null, "Carta Verde y documentos" to null), Modifier.weight(1f)) { paso = 2 }
                    else Mosaico("📍", "¿A dónde?", listOf(Ruta.corto(destino) to null, (if (fechaIda.isBlank()) "Falta la fecha" else "Sale el ${Fechas.diaYMes(fechaIda)}") to
                        (if (fechaIda.isBlank()) k.naranja else null)), Modifier.weight(1f)) { paso = 1 }
                    Mosaico("💰", "Cómo pagarlo", when {
                        v.total <= 0 -> listOf("Primero, los gastos" to null)
                        falta <= 0.5 -> listOf("✓ El aguinaldo cubre todo" to k.verde)
                        else -> listOfNotNull((if (cubre > 0) "Aguinaldo cubre ${Math.round(cubre * 100 / v.total)}%" else "Faltan ${dinero(falta)}") to null,
                            v.cuantoJuntar(hoy, falta)?.let { (cada, _, monto) -> "Juntá ${dinero(monto)} $cada" to k.naranja })
                    }, Modifier.weight(1f)) { paso = 4 }
                }

                if (v.total > 0) CompartirViaje(v, hoy, alCaptura = { elegirCaptura.launch("image/*") }, alCargarAMano = { paso = 3 })

                TarjetaAlojamiento(linkAloj, LinkAlojamiento.limpiarNombre(nombreAloj).ifBlank { "Alojamiento en ${Ruta.corto(destino)}" },
                    precio = if (aNumero(aloj) > 0) "${montoMoneda(aNumero(aloj), alojMon)} la noche · ${dinero(v.rubros.filter { it.n == ALOJ }.sumOf { v.totalRubro(it) })} las $dias noches"
                        else "Falta el precio por noche: cargalo en Los gastos",
                    ubicacion = when {
                        linkAloj.isBlank() -> null
                        ubicando || calculando -> "🔎 Buscando dónde queda…" to null
                        alojLat != 0.0 && kmIda > 0 -> "📍 La ruta llega hasta la puerta: ${kmTxt(kmIda)} km de ida" to k.verde
                        alojLat != 0.0 -> "📍 Ubicado en el mapa" to k.verde
                        alojBuscado -> "La página no dice dónde queda: la ruta va hasta ${Ruta.corto(destino)}" to null
                        else -> null
                    },
                    aviso = avisoCaptura ?: avisoLink, alPegar = { pegarLink() },
                    alCaptura = if (aNumero(aloj) <= 0 || fechaIda.isBlank()) ({ elegirCaptura.launch("image/*") }) else null, leyendo = leyendoCaptura,
                    alQuitar = { linkAloj = ""; nombreAloj = ""; alojLat = 0.0; alojLon = 0.0; alojBuscado = false; alGuardarSinCerrar(armar()) })

                ConversorDivisas(cot, moneda, buscandoCot, avisoCot, alActualizar = { actualizarCotizaciones() },
                    alCargarAMano = { cot = it; guardarCotizaciones(ctx, it) })
                Tarjeta { InterruptorBurbuja() }

                Button(onClick = { alGuardar(v) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Guardar el viaje", fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = { borrando = true }, Modifier.fillMaxWidth()) { Text("🗑️ Borrar este viaje", color = k.rojo) }
                if (borrando) AlertDialog(onDismissRequest = { borrando = false }, containerColor = k.tarjeta,
                    title = { Text("¿Borrar el viaje a ${Ruta.corto(destino)}?", fontWeight = FontWeight.Bold) },
                    text = { Text(if (otrosViajes.isEmpty()) "Queda la hoja en blanco para armar otro." else "Se abre el siguiente viaje que tenés guardado.") },
                    confirmButton = { TextButton(onClick = { borrando = false; alBorrarViaje() }) { Text("Borrar", color = k.rojo) } },
                    dismissButton = { TextButton(onClick = { borrando = false }) { Text("No") } })
            }

            /* ---------------- 1) ¿A dónde y cuándo? ---------------- */
            1 -> {
                /* siempre a la vista: así se ve "＋ Otro viaje" y se puede volver a los otros */
                MisViajes(destino, v.total, otrosViajes) { alCambiarDeViaje(v, it) }
                Tarjeta {
                    CampoLugar(destino, lugarDestino, "📍 ¿A dónde van?", "Escribí y elegí de la lista", cerca = lugarDesde?.let { it.lat to it.lon },
                        alEscribir = { destino = it; lugarDestino = null; kmIda = 0.0; horasIda = 0.0; etapas = emptyList(); huecos = emptyList(); descansos = emptyList(); ruta = null },
                        alElegir = { monedaDelDestino(it); destino = it.nombre; lugarDestino = it; kmIda = 0.0; horasIda = 0.0; etapas = emptyList(); huecos = emptyList(); descansos = emptyList(); ruta = null },
                        alPegarAlojamiento = { c, lec, l -> linkAloj = c.link; nombreAloj = c.nombre; alojBuscado = true
                            alojLat = l?.lat ?: 0.0; alojLon = l?.lon ?: 0.0; aplicarLectura(lec) })
                    if (lugarDestino == null && !destino.contains("://")) {
                        /* 🏡 un botón a la vista para pegar el link del alojamiento (o de Google Maps) en el campo de arriba */
                        OutlinedButton(onClick = {
                            val t = portapapeles.getText()?.text.orEmpty()
                            val c = LinkAlojamiento.extraer(t)
                            if (c == null && !Ruta.esLinkOCoordenadas(t)) avisoLink = "No hay ningún link copiado. En Airbnb abrí la propiedad, tocá Compartir → Copiar link y volvé a tocar acá."
                            else { avisoLink = null; destino = t.trim(); lugarDestino = null; kmIda = 0.0; horasIda = 0.0; etapas = emptyList(); huecos = emptyList(); descansos = emptyList(); ruta = null }
                        }, Modifier.fillMaxWidth()) { Text("📋 Pegar el link del alojamiento", fontWeight = FontWeight.SemiBold) }
                        avisoLink?.let { Text(it, fontSize = 12.sp, color = k.naranja) }
                        Text("Sirve el de Airbnb, Booking, Despegar, Vrbo o cualquier sitio: con el link solo, la app sabe a dónde van y guarda el alojamiento. También sirve el de Google Maps.",
                            fontSize = 12.sp, color = k.suave)
                    }
                    if (linkAloj.isNotBlank() || resumenLectura != null) DatosAlojamiento(
                        titulo = LinkAlojamiento.partes(nombreAloj).first.ifBlank { if (linkAloj.isNotBlank()) "en ${LinkAlojamiento.sitio(linkAloj).nombre}" else "" },
                        hastaLaPuerta = alojLat != 0.0, resumen = resumenLectura,
                        faltaFecha = fechaIda.isBlank(), faltaPrecio = aNumero(aloj) <= 0, dias = dias,
                        monedas = monedasAloj, leyendo = leyendoCaptura, aviso = avisoCaptura,
                        alCaptura = { elegirCaptura.launch("image/*") },
                        alPrecio = { total, mon -> aloj = textoMonto(Vacaciones.porNoche(total, dias)); alojElegida = mon })
                    else {
                        OutlinedButton(onClick = { elegirCaptura.launch("image/*") }, Modifier.fillMaxWidth(), enabled = !leyendoCaptura) {
                            Text(if (leyendoCaptura) "Leyendo la captura…" else "📷 Leer de una captura (fechas y precio)") }
                        avisoCaptura?.let { Text(it, fontSize = 12.sp, color = k.rojo) }
                    }
                    SalidaDesde(desde, lugarDesde) { texto, lugar -> desde = texto; lugarDesde = lugar; kmIda = 0.0; ruta = null }
                }
                Tarjeta {
                    CampoFecha("¿Qué día salen?", fechaIda, { fechaIda = it })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("¿Cuántas noches allá?", fontSize = 13.sp, color = k.suave)
                            Text("$dias noche${if (dias > 1) "s" else ""}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = k.texto)
                        }
                        OutlinedButton(onClick = { if (dias > 1) dias-- }, Modifier.size(52.dp), contentPadding = PaddingValues(0.dp)) { Text("−", fontSize = 22.sp) }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { if (dias < 60) dias++ }, Modifier.size(52.dp), contentPadding = PaddingValues(0.dp)) { Text("+", fontSize = 22.sp) }
                    }
                    Text("Sin contar los días de ruta: esos los calcula la app.", fontSize = 12.sp, color = k.suave)
                    Interruptor("🐶 Viajamos con mascota", conMascota, { conMascota = it }, "Para buscar alojamiento que la acepte")
                    Text("¿Cómo van?", fontSize = 13.sp, color = k.suave)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = enAuto, onClick = { enAuto = true }, label = { Text("🚗 En auto") })
                        FilterChip(selected = !enAuto, onClick = { enAuto = false }, label = { Text("✈️ En avión") })
                    }
                }
                Botonera(null, if (enAuto) "Siguiente: la ruta" else "Siguiente: el viaje", destino.isNotBlank()) { paso = 2 }
                if (destino.isBlank()) Text("Escribí a dónde van para seguir.", fontSize = 12.sp, color = k.suave)
            }

            /* ---------------- 2) La ruta ---------------- */
            2 -> {
                if (!enAuto) Tarjeta {
                    Text("✈️ El viaje en avión", fontWeight = FontWeight.Bold, color = k.texto)
                    CampoMonto(pasajes, { pasajes = it }, "Pasajes (todos, ida y vuelta)")
                    Text("Sumá también el traslado al aeropuerto si lo vas a pagar.", fontSize = 12.sp, color = k.suave)
                } else {
                    Tarjeta {
                        Text("${Ruta.corto(desde.ifBlank { Vacaciones.DESDE_FABRICA })}  →  ${Ruta.corto(destino)}", fontWeight = FontWeight.Bold, color = k.texto, fontSize = 16.sp)
                        if (calculando) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Midiendo el camino, los días y las estaciones de servicio… (puede tardar un poco)", fontSize = 12.sp, color = k.suave) }
                        avisoRuta?.let { Text(it, fontSize = 13.sp, color = k.rojo) }
                        if (kmIda > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DatoViaje("Ida", "${kmTxt(kmIda)} km", Modifier.weight(1f))
                                DatoViaje(if (idaYVuelta) "Ida y vuelta" else "Solo ida", "${kmTxt(kmIda * if (idaYVuelta) 2 else 1)} km", Modifier.weight(1f))
                                if (v.diasManejoIda > 0) DatoViaje("Días manejando", if (idaYVuelta) "${v.diasManejoIda} + ${v.diasManejoIda}" else "${v.diasManejoIda}", Modifier.weight(1f), resaltado = true)
                            }
                            if (horasIda > 0) Text("≈ ${horasTxt(horasIda * ViajeRuta.PARADAS)} de ida contando paradas para cargar nafta, comer y descansar.", fontSize = 12.sp, color = k.suave)
                            Text("Máximo al volante por día", fontSize = 13.sp, color = k.suave)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(6, 8, 10, 12).forEach { h -> FilterChip(selected = horasMax == h, onClick = { cambiarHoras(h) }, label = { Text("$h h") }) }
                            }
                            Text("Parar a descansar cada", fontSize = 13.sp, color = k.suave)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(1.5 to "1½ h", 2.0 to "2 h", 2.5 to "2½ h", 3.0 to "3 h").forEach { (c, t) ->
                                    FilterChip(selected = cadaHoras == c, onClick = { cambiarDescanso(c) }, label = { Text(t) }) }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Contar la vuelta también", Modifier.weight(1f), color = k.texto)
                                Switch(idaYVuelta, { idaYVuelta = it })
                            }
                        }
                        if (!calculando) OutlinedButton(onClick = { calcularRuta() }, Modifier.fillMaxWidth()) { Text(if (kmIda > 0) "Volver a calcular la ruta" else "📍 Calcular la ruta") }
                        CampoNumero(textoMonto(kmIda), { kmIda = aNumero(it) }, "Km de ida (si los sabés, o para corregir)", "km")
                    }
                    if (kmIda > 0 && v.diasManejoIda > 0) Tarjeta {
                        Text("IDA, DÍA POR DÍA", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = k.suave)
                        val paradas = listOf(Ruta.corto(desde.ifBlank { Vacaciones.DESDE_FABRICA })) + etapas + listOf(Ruta.corto(destino))
                        val tramo = kmIda / v.diasManejoIda
                        (1..v.diasManejoIda).forEach { d ->
                            val llega = paradas.getOrNull(d) ?: if (d == v.diasManejoIda) Ruta.corto(destino) else "km ${(tramo * d).toLong()}"
                            Column {
                                Text("Día $d · ${paradas.getOrNull(d - 1) ?: ""} → $llega", fontWeight = FontWeight.SemiBold, color = k.texto)
                                Text("≈ ${kmTxt(Math.round(tramo).toDouble())} km · " + if (d < v.diasManejoIda) "dormís en $llega" else "¡llegan!", fontSize = 13.sp, color = k.suave)
                                descansos.filter { it.dia == d }.forEach { p ->
                                    Text("☕ Parada en ${p.lugar} (km ${kmTxt(p.km)}): baño, café y estirar las piernas", fontSize = 13.sp, color = k.texto,
                                        modifier = Modifier.padding(start = 8.dp, top = 2.dp))
                                    if (p.cargar > 0) Text("⛽ Cargá acá aunque te sobre: siguen ${kmTxt(p.cargar)} km sin estaciones", fontSize = 12.sp,
                                        color = k.naranja, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 26.dp))
                                }
                            }
                        }
                        if (v.diasManejoIda == 1) Text("Se hace en un solo día de manejo.", fontSize = 12.sp, color = k.suave)
                        if (descansos.isNotEmpty()) Text("Las paradas van cada ${horasTxt(cadaHoras)} de manejo, en una estación de servicio si hay alguna cerca. Si el que maneja tiene sueño, paren antes.", fontSize = 12.sp, color = k.suave)
                    }
                    if (kmIda > 0) Tarjeta(color = if (huecos.isNotEmpty()) k.naranja.copy(alpha = 0.12f) else k.tarjeta) {
                        Text("⛽ Dónde cargar nafta", fontWeight = FontWeight.Bold, color = k.texto)
                        when {
                            huecos.isNotEmpty() -> huecos.forEach { h ->
                                Text("Llená el tanque en ${h.lugar}: después vienen ${kmTxt(h.km)} km sin estaciones de servicio.", fontSize = 13.sp, color = k.texto, fontWeight = FontWeight.SemiBold)
                            }
                            buscoEstaciones -> Text("No hay tramos de más de ${ViajeRuta.TRAMO_LARGO_KM.toInt()} km sin estaciones en el camino.", fontSize = 13.sp, color = k.verde)
                            !calculando -> Text("No pude revisar las estaciones del camino. Igual, cargá cada vez que te quede medio tanque.", fontSize = 13.sp, color = k.suave)
                        }
                        Text("Según el mapa de OpenStreetMap: puede faltar alguna estación o haber alguna cerrada.", fontSize = 11.sp, color = k.suave)
                    }
                    if (kmIda > 0) Tarjeta {
                        Text("🚗 La nafta del viaje", fontWeight = FontWeight.Bold, color = k.texto)
                        CampoNumero(kml, { kml = it }, "¿Cuántos km hace tu auto con 1 litro?", "km/l")
                        Text("Viene puesto tu Fiat Duna: 18,1 km/l.", fontSize = 12.sp, color = k.suave)
                        CampoMonto(precioLitro, { precioLitro = it }, "Precio del litro de súper")
                        avisoNafta?.let { Text(it, fontSize = 12.sp, color = k.suave) }
                        if (v.naftaPartida) {
                            HorizontalDivider(color = k.linea)
                            NaftaPartida(v, precioAfuera) { precioAfuera = it }
                            HorizontalDivider(color = k.linea)
                            Renglon("Nafta + bencina", dinero(v.naftaAca + v.naftaAfuera) + v.entreParentesis(v.naftaAca + v.copy(conTarjeta = false).naftaAfuera))
                        } else v.viaje?.takeIf { it.kmPorLitro > 0 }?.let { vj ->
                            Renglon("${litrosTxt(vj.litros)} litros", if (vj.precioLitro > 0) dinero(v.naftaAca) + v.entreParentesis(v.naftaAca) else "falta el precio")
                            if (fuera && !calculando) Text("No pude medir cuántos km son en Argentina: tocá \"Volver a calcular la ruta\" para separar la nafta de acá de la de allá.",
                                fontSize = 12.sp, color = k.naranja)
                        }
                    }
                    if (kmIda > 0) TarjetaPeajes(v, peajes, { peajes = it }) { peajesAuto = it }
                    if (fuera) Tarjeta {
                        Text("🛂 Para cruzar la frontera", fontWeight = FontWeight.Bold, color = k.texto)
                        listOf("Documento vigente de todos los que viajan", "Cédula del auto (y autorización si no es tuyo)",
                            "Seguro con cobertura en el otro país (Carta Verde)", "Plata del otro país o una tarjeta que funcione allá")
                            .forEach { Revisar(it) }
                        Text("Confirmá los requisitos en Migraciones antes de salir.", fontSize = 12.sp, color = k.suave)
                    }
                }
                Botonera({ paso = 1 }, "Siguiente: los gastos", true) { paso = 3 }
            }

            /* ---------------- 3) Los gastos ---------------- */
            3 -> {
                Text("Los gastos · 2 personas, ${v.diasViaje} día${if (v.diasViaje > 1) "s" else ""} de viaje", fontWeight = FontWeight.Bold, color = k.texto)
                Button(onClick = { completarConIA() }, Modifier.fillMaxWidth().height(50.dp), enabled = !estimando && destino.isNotBlank()) {
                    Text(if (estimando) "Buscando precios… (puede tardar)" else "🔎 Completar con precios de internet")
                }
                if (estimando) LinearProgressIndicator(Modifier.fillMaxWidth())
                avisoIA?.let { Text(it, fontSize = 13.sp, color = k.rojo) }
                notaIA?.let { Text(it, fontSize = 12.sp, color = k.naranja) }

                /* 💱 en qué moneda cargás lo de allá y cómo lo pagás */
                Tarjeta {
                    Text("💱 LA PLATA DE ALLÁ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = k.suave)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Divisas.MONEDAS.forEach { m -> FilterChip(selected = moneda == m.codigo, onClick = { moneda = m.codigo },
                            label = { Text("${m.bandera} ${if (m.codigo == "ARS") "Argentina" else m.codigo}") }) }
                    }
                    if (moneda != "ARS") {
                        Interruptor("Cargar los gastos de allá en ${Divisas.moneda(moneda).nombre.lowercase()}", gastosAlla, { gastosAlla = it },
                            "Comida, salidas y otros. La app los pasa a pesos. (El alojamiento elige su moneda aparte.)")
                        Text("¿Cómo pagan allá?", fontSize = 13.sp, color = k.suave)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = conTarjeta, onClick = { conTarjeta = true }, label = { Text("💳 Tarjeta en pesos (+30%)") })
                            FilterChip(selected = !conTarjeta, onClick = { conTarjeta = false }, label = { Text("💵 Con dólares") })
                        }
                        val c1 = cot?.let { Divisas.cuanto(1.0, moneda, it) }
                        Text(when {
                            c1 == null -> if (buscandoCot) "Buscando el cambio de hoy…" else (avisoCot ?: "Sin cambio para ${moneda}: cargalo a mano en el panel.")
                            moneda == "USD" -> "1 US$ = ${pesosCentavos(if (conTarjeta) c1.tarjetaEnPesos else c1.tarjetaEnDolares)}" + if (conTarjeta) " con el 30%" else " (oficial)"
                            else -> "1.000 $moneda = ${dinero(1000 * if (conTarjeta) c1.tarjetaEnPesos else c1.tarjetaEnDolares)}" + if (conTarjeta) " con el 30%" else " pagando con dólares"
                        }, fontSize = 12.sp, color = if (c1 == null) k.naranja else k.suave)
                    }
                }

                Tarjeta {
                    v.viaje?.let { vj ->
                        if (enAuto) {
                            val sinT = v.copy(conTarjeta = false)
                            Renglon(if (v.naftaPartida) "⛽ Nafta y bencina" else "⛽ Nafta", dinero(v.naftaAca + v.naftaAfuera) + v.entreParentesis(v.naftaAca + sinT.naftaAfuera))
                            Text(when {
                                !vj.listoAuto -> "Falta calcular la ruta o el precio del litro"
                                v.naftaPartida -> "Argentina ${dinero(v.naftaAca)} + allá ${dinero(v.naftaAfuera)} · se cambia en \"La ruta\""
                                else -> "${litrosTxt(vj.litros)} L × ${dinero(vj.precioLitro)} · se cambia en \"La ruta\""
                            }, fontSize = 12.sp, color = k.suave)
                            if (v.peajesDeLista) {
                                Renglon("🛣️ Peajes", dinero(v.costoPeajes) + v.entreParentesis(v.costoPeajes))
                                val (nI, nV) = PeajesRuta.cantidad(v.peajesDelCamino.orEmpty())
                                TextButton(onClick = { paso = 2 }, contentPadding = PaddingValues(0.dp)) {
                                    Text("$nI de ida" + (if (idaYVuelta) " y $nV de vuelta" else "") + ": ver la lista uno por uno →", fontSize = 13.sp) }
                            } else CampoMonto(peajes, { peajes = it }, "🛣️ Peajes (todos, " + (if (idaYVuelta) "ida y vuelta)" else "solo ida)"))
                        } else Renglon("✈️ Pasajes", dinero(aNumero(pasajes)))
                    }
                    if (v.nochesPaso > 0) {
                        CampoMonto(nochePaso, { nochePaso = it }, "🛏️ Dormir en el camino (por noche)")
                        Text("${v.nochesPaso} noche${if (v.nochesPaso > 1) "s" else ""} de paso = ${dinero(v.totalNochesPaso)}", fontSize = 12.sp, color = k.suave)
                    }
                    Text("🏡 El precio del alojamiento está en:", fontSize = 13.sp, color = k.suave)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        monedasAloj.forEach { c -> val m = Divisas.moneda(c)
                            FilterChip(selected = alojMon == c, onClick = { alojElegida = c }, label = { Text("${m.bandera} ${if (c == "ARS") "Pesos" else if (c == "USD") "Dólares" else c}") }) }
                    }
                    CampoMonto(aloj, { aloj = it }, "🏡 Alojamiento allá (por noche)", prefijo = Divisas.moneda(alojMon).simbolo)
                    val noche = aNumero(aloj); val factorAloj = v.factorDe(alojMon)
                    Text("$dias noche${if (dias > 1) "s" else ""} = ${dinero(noche * factorAloj * dias)}" + v.entreParentesis(noche * v.copy(conTarjeta = false).factorDe(alojMon) * dias) +
                        when { noche <= 0 -> ""; alojMon == "ARS" -> " · precio en pesos tal cual: no le sumo impuestos"
                            else -> " · son ${montoMoneda(noche * dias, alojMon)}${if (v.conTarjeta) ", con el 30% de la tarjeta" else ", pagando con dólares"}" },
                        fontSize = 12.sp, color = k.suave)
                    if (noche > 0 && factorAloj <= 0) Text("⚠️ Falta la cotización: este gasto todavía no está sumado. Traela o cargala en ¿Cuánto me sale?, en el panel del viaje.", fontSize = 12.sp, color = k.naranja)
                    if (alojMon == "ARS" && noche > 0 && noche < 1000) Text("🤔 ${dinero(noche)} la noche es muy poco: ¿no serán dólares? Tocá 🇺🇸 Dólares acá arriba.", fontSize = 12.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { calculoOferta = !calculoOferta; if (ofertaNoches.isEmpty()) ofertaNoches = dias.toString() }, contentPadding = PaddingValues(0.dp)) {
                        Text(if (calculoOferta) "Cerrar la cuenta" else "🧮 Tengo el total (ej: 250 por 5 noches)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    if (calculoOferta) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CampoMonto(ofertaTotal, { ofertaTotal = it }, "Total", Modifier.weight(1.3f), prefijo = Divisas.moneda(alojMon).simbolo)
                            OutlinedTextField(ofertaNoches, { ofertaNoches = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f), label = { Text("Noches") }, singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                        }
                        val nOferta = (ofertaNoches.toIntOrNull() ?: 0).coerceAtMost(60)
                        val cada = Vacaciones.porNoche(aNumero(ofertaTotal), nOferta)
                        if (cada > 0) {
                            Text("Son ${montoMoneda(cada, alojMon)} por noche", color = k.texto, fontWeight = FontWeight.SemiBold)
                            if (nOferta != dias) Text("Ojo: la oferta es por $nOferta noche${if (nOferta > 1) "s" else ""} y tu viaje tiene $dias.", fontSize = 12.sp, color = k.naranja)
                            Button(onClick = { aloj = textoMonto(cada); dias = nOferta; calculoOferta = false }, Modifier.fillMaxWidth()) {
                                Text(if (nOferta == dias) "Usar este precio" else "Usar y poner el viaje en $nOferta noche${if (nOferta > 1) "s" else ""}") }
                            if (nOferta != dias) OutlinedButton(onClick = { aloj = textoMonto(cada); calculoOferta = false }, Modifier.fillMaxWidth()) { Text("Usar el precio y seguir con $dias") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { verSitios = true }, Modifier.weight(1f)) { Text("Ver sitios", fontSize = 13.sp) }
                        OutlinedButton(onClick = {
                            buscandoAloj = true; avisoAloj = null; opciones = emptyList()
                            alcance.launch {
                                val r = withContext(Dispatchers.IO) { runCatching { com.miplata.kotlin.ia.Gemini.buscarAlojamientos(ctx, destino.trim(), fechaIda, v.fechaVuelta, dias, conMascota) } }
                                buscandoAloj = false
                                r.onSuccess { opciones = it }.onFailure { avisoAloj = it.message ?: "No se pudo buscar" }
                            }
                        }, Modifier.weight(1f), enabled = !buscandoAloj) { Text(if (buscandoAloj) "Buscando…" else "🤖 Las 6 más baratas", fontSize = 13.sp) }
                    }
                    if (buscandoAloj) LinearProgressIndicator(Modifier.fillMaxWidth())
                    avisoAloj?.let { Text(it, fontSize = 13.sp, color = k.rojo) }
                    opciones.forEach { o ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable(enabled = o.link.isNotEmpty()) { runCatching { abrir.openUri(o.link) } }) {
                                Text(o.nombre, fontWeight = FontWeight.SemiBold, color = k.texto, fontSize = 14.sp)
                                Text(listOf(o.tipo, o.sitio).filter { it.isNotBlank() }.joinToString(" · ") +
                                    when (o.mascotas) { true -> " · 🐶 sí"; false -> " · sin mascotas"; null -> "" } + " · " + dinero(o.precioNoche) + "/noche",
                                    fontSize = 12.sp, color = k.suave)
                            }
                            TextButton(onClick = { aloj = textoMonto(o.precioNoche); alojElegida = "ARS"; opciones = emptyList()
                                /* y queda como el alojamiento elegido, para abrirlo desde el panel */
                                if (o.link.isNotBlank()) { linkAloj = o.link; nombreAloj = o.nombre; alojLat = 0.0; alojLon = 0.0; alojBuscado = false }
                            }) { Text("Usar") }
                        }
                    }
                    val guia = GuiaGastos.para(moneda)
                    if (guia.isNotEmpty() && v.cambio > 0) {
                        Text("💡 ¿No sabés cuánto se gasta allá? Tocá una opción:", fontSize = 13.sp, color = k.texto, fontWeight = FontWeight.SemiBold)
                        guia.forEach { n ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(k.fondo).clickable {
                                /* si los gastos se cargan en pesos argentinos, la guía se pasa al cambio de hoy */
                                fun poner(x: Double) = textoMonto(if (alla) x else Math.round(x * v.factorMoneda).toDouble())
                                comida = poner(n.comida); salidas = poner(n.salidas)
                            }.padding(12.dp)) {
                                Text("${n.icono} ${n.nombre} · ${dinero((n.comida + n.salidas) * v.factorMoneda)} por día", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = k.texto)
                                Text("${n.detalle}. Comida ${montoMoneda(n.comida, moneda)} + salidas ${montoMoneda(n.salidas, moneda)}.", fontSize = 12.sp, color = k.suave)
                            }
                        }
                        Text(GuiaGastos.FUENTE, fontSize = 11.sp, color = k.suave)
                    }
                    CampoMonto(comida, { comida = it }, "🍽️ Comida para 2 (por día)", prefijo = simbolo)
                    Text("${v.diasViaje} días = ${dinero(enPesos(aNumero(comida) * v.diasViaje))}" + v.entreParentesis(sinPesos(aNumero(comida) * v.diasViaje)), fontSize = 12.sp, color = k.suave)
                    CampoMonto(salidas, { salidas = it }, "🎡 Salidas y paseos (por día)", prefijo = simbolo)
                    Text("$dias días allá = ${dinero(enPesos(aNumero(salidas) * dias))}" + v.entreParentesis(sinPesos(aNumero(salidas) * dias)), fontSize = 12.sp, color = k.suave)
                }

                otros.forEachIndexed { i, o ->
                    Tarjeta {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(o.n, { o.n = it }, Modifier.weight(1.3f), label = { Text("Gasto") }, singleLine = true)
                            CampoMonto(o.m, { o.m = it }, "Monto", Modifier.weight(1f), prefijo = simbolo)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = !o.d, onClick = { o.d = false }, label = { Text("Una vez") })
                            FilterChip(selected = o.d, onClick = { o.d = true }, label = { Text("Por día") })
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { otros.removeAt(i) }) { Text("Quitar", color = k.rojo) }
                        }
                    }
                }
                TextButton(onClick = { otros.add(Otro("", "", false)) }) { Text("+ Agregar otro gasto", fontWeight = FontWeight.SemiBold) }

                Text("Imprevistos (por las dudas)", fontWeight = FontWeight.SemiBold, color = k.texto)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 5, 10, 15, 20).forEach { p -> FilterChip(selected = imp == p, onClick = { imp = p }, label = { Text("$p%") }) }
                }
                Tarjeta(color = k.verdeClaro) { Renglon("Total del viaje", dinero(v.total) + v.entreParentesis(v.copy(conTarjeta = false).total)) }
                Botonera({ paso = 2 }, "Ver el resumen", true) { paso = 4 }
            }

            /* ---------------- 4) El resumen ---------------- */
            else -> {
                Column(Modifier.fillMaxWidth().background(k.verde, RoundedCornerShape(22.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${Ruta.corto(desde.ifBlank { Vacaciones.DESDE_FABRICA })} → ${Ruta.corto(destino)} · ${v.diasViaje} días", color = k.sobreVerde.copy(alpha = 0.85f), fontSize = 14.sp)
                    Text(dinero(v.total), color = k.sobreVerde, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    v.dolares(v.copy(conTarjeta = false).total)?.let { Text("(${dolaresTxt(it)} al oficial del banco)", color = k.sobreVerde.copy(alpha = 0.9f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                    Text("${dinero(v.total / v.diasViaje)} por día de viaje, para 2 · con impuestos", color = k.sobreVerde.copy(alpha = 0.85f), fontSize = 14.sp)
                }

                ResumenPorRubro(v)

                Tarjeta {
                    Text("¿CÓMO LO PAGAN?", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = k.suave)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = aparte, onClick = { aparte = true }, label = { Text("Aguinaldo / ahorro") })
                        FilterChip(selected = !aparte, onClick = { aparte = false }, label = { Text("Del sueldo del mes") })
                    }
                    val agui = Aguinaldo.desde(S.crudo); val parteV = agui.parteVacaciones
                    val cubre = if (aparte && agui.cobrado > 0 && parteV != null) minOf(agui.quedaDe(parteV), v.total).coerceAtLeast(0.0) else 0.0
                    if (cubre > 0) Renglon("Lo cubre el aguinaldo (\"$parteV\")", dinero(cubre))
                    val falta = v.total - cubre
                    val meses = v.mesesHasta(hoy)
                    when {
                        falta <= 0.5 -> Text("✅ Con el aguinaldo les alcanza para todo el viaje.", fontWeight = FontWeight.SemiBold, color = k.verde)
                        v.cuantoJuntar(hoy, falta) != null -> Column(Modifier.fillMaxWidth().background(k.naranja.copy(alpha = 0.12f), RoundedCornerShape(14.dp)).padding(12.dp)) {
                            val (cada, n, monto) = v.cuantoJuntar(hoy, falta)!!
                            val unidad = if (cada == "por mes") (if (n > 1) "meses" else "mes") else (if (n > 1) "semanas" else "semana")
                            Text("Les falta ${dinero(falta)}", fontWeight = FontWeight.Bold, color = k.texto)
                            Text("Juntando ${dinero(monto)} $cada llegan para el ${Fechas.diaYMes(fechaIda)} ($n $unidad).", fontSize = 13.sp, color = k.texto)
                        }
                        else -> Text(if (fechaIda.isBlank()) "Poné la fecha de salida en el paso 1 y te digo cuánto juntar por mes." else "Les falta ${dinero(falta)}.",
                            fontSize = 13.sp, color = k.suave)
                    }
                    Text(if (aparte) "Al cargarlo entra junto con esa plata aparte: tu límite de cada día no cambia."
                         else "Al cargarlo se reparte en los días que quedan: tu límite de cada día baja ≈ ${dinero(v.total / diasQueQuedan(S))}.",
                        fontSize = 12.sp, color = if (aparte) k.verde else k.naranja)
                }

                Text("📤 Mandale este viaje a quien viaja con vos: va todo (total, combustible, peajes, plata para allá y lo que es estimado).", fontSize = 13.sp, color = k.suave)
                CompartirViaje(v, hoy, alCaptura = { elegirCaptura.launch("image/*") }, alCargarAMano = { paso = 3 })

                if (yaCargada) Text("Ya hay unas vacaciones cargadas en este período. Si querés cambiarlas, editá el gasto en \"Pagar al cobrar\".",
                    fontSize = 13.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
                Button(onClick = { alGuardar(v) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Guardar el viaje") }
                OutlinedButton(onClick = { alCargar(v) }, Modifier.fillMaxWidth().height(50.dp), enabled = v.total > 0 && !yaCargada) {
                    Text("Cargar como gasto importante de este período")
                }
                Text("Cargalo cuando arranque el período de las vacaciones. Mientras tanto, guardá el viaje.", fontSize = 12.sp, color = k.suave)
                Row {
                    TextButton(onClick = { paso = 3 }) { Text("← Volver a los gastos") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { paso = 0 }) { Text("Ver el panel →") }
                }
            }
        }
    }
}

/** Las rayitas de arriba: en qué paso estás (tocás una para ir). */
