package com.miplata.vacaciones

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Avance
import com.miplata.kotlin.nucleo.EnElCamino
import com.miplata.kotlin.nucleo.EnElCamino.Parada
import com.miplata.kotlin.nucleo.EnElCamino.Tipo
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Paseos
import com.miplata.kotlin.nucleo.PeajesRuta
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.montoMoneda
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

/* 🚗 La ruta dibujada: el camino baja por la pantalla cruzando los viñedos, la cordillera y los valles hasta el mar.
   Cada parada del plan es un cartel que se toca, y al medir el autito recorre el camino. */

/** Las paradas del plan y lo que se puede hacer con cada una. */
class Paradas(val todas: List<Parada>, val hechas: Map<String, Anotado>, val pesosDe: (Double, String) -> Double,
              /** Abre el cartel para anotar otro monto. */ val alAbrir: (Parada) -> Unit,
              /** La anota con lo que dice el plan. */ val alPagar: (Parada) -> Unit, val alSacar: (Parada) -> Unit)

private enum class Clase { LUGAR, PEAJE, NAFTA, FRONTERA }
private class Hito(val clase: Clase, val nombre: String, val sub: String, val monto: String = "", val info: String = "", val parada: Parada? = null)

/** El mismo hito con su lugar en el mapa: el primero y el último, los del viaje; los demás, por su nombre. */
private fun List<Hito>.conLugar(v: Vacaciones, vuelta: Boolean): List<Pair<Double, Double>?> {
    val casa = v.lugarDesde?.let { it.lat to it.lon }
    val alla = if (v.alojLat != 0.0) v.alojLat to v.alojLon else v.lugarDestino?.let { it.lat to it.lon }
    return mapIndexed { i, h -> when (i) { 0 -> if (vuelta) alla else casa; lastIndex -> if (vuelta) casa else alla
        else -> Avance.lugar(h.parada?.takeIf { it.tipo == Tipo.PEAJE }?.titulo?.removePrefix("Peaje ") ?: h.nombre) } }
}

/** El dibujo es el de Mendoza a la costa de Chile: para otros caminos se muestran los tramos de siempre. */
fun tieneDibujo(e: EstadoViaje, v: Vacaciones): Boolean = e.enAuto && v.moneda == "CLP" && v.paisesDePaso.isEmpty() && v.diasManejoIda <= 1 &&
    (e.frontera.isBlank() || e.frontera == PeajesRuta.CRISTO_REDENTOR.nombre)

private fun hitos(e: EstadoViaje, v: Vacaciones, plata: LaPlata, ps: List<Parada>, vuelta: Boolean): List<Hito> {
    val casa = Ruta.corto(e.desde.ifBlank { Vacaciones.DESDE_FABRICA }).substringBefore(','); val lugar = Ruta.corto(e.destino).substringBefore(',')
    val usp = v.planCarga?.ultimaEstacion?.substringBefore(" (")?.ifBlank { null } ?: "Uspallata"
    fun hito(p: Parada): Hito {
        val m = if (p.monto > 0) montoMoneda(p.monto, p.moneda) else ""
        return when {
            p.id == EnElCamino.SALIDA -> Hito(Clase.LUGAR, casa, if (v.tanqueMariela) "tanque lleno, con tarjeta" else "salir con el tanque lleno", "",
                if (v.tanqueMariela) "El primer tanque va con la tarjeta de crédito de Mariela, antes de salir." else "Lo que le falte al tanque, antes de salir. Sale de los pesos.", p)
            p.id == "usp-ida" -> Hito(Clase.NAFTA, usp, "cargar nafta", m, "Es la última estación antes de la frontera. Sale de los pesos de la cuenta.", p)
            p.id == "usp-vuelta" -> Hito(Clase.NAFTA, usp, "cargar lo justo, unos ${Math.round(p.litros)} litros", m, "Sale de los pesos de la cuenta. Es un cálculo: si cargan otro monto, lo corrigen acá.", p)
            p.id == "alla" -> Hito(Clase.NAFTA, "Los Andes", "lo justo de bencina", m, "Lo necesario para llegar a $usp. En efectivo, en pesos chilenos.", p)
            else -> Hito(Clase.PEAJE, p.titulo.removePrefix("Peaje "), if (p.moneda == "ARS") "peaje, en pesos" else "peaje", m,
                p.detalle.trimEnd('.') + (if (p.detalle.isBlank()) "" else ". ") + "En efectivo" + if (p.moneda == "ARS") "." else ", en pesos chilenos.", p)
        }
    }
    val frontera = Hito(Clase.FRONTERA, "Cristo Redentor", "la frontera", "", if (vuelta) "El papel del auto que les dieron en la Aduana a la ida, y los documentos a mano."
        else "Documentos, seguro del auto y declaración del SAG a mano. Nada de fruta, carne ni queso.")
    if (!vuelta) {
        val ida = ps.filter { !it.vuelta }.ifEmpty { return listOf(Hito(Clase.LUGAR, casa, "la salida"), frontera, Hito(Clase.LUGAR, lugar, "la llegada")) }
        val r = ida.map(::hito).toMutableList()
        if (ida.none { it.id == EnElCamino.SALIDA }) r.add(0, Hito(Clase.LUGAR, casa, "la salida"))
        val corte = r.indexOfLast { it.parada?.moneda == "ARS" || it.parada == null } + 1
        r.add(corte, frontera)
        val cambio = plata.plan?.porDolar ?: 0.0
        if (plata.cambianAlla && cambio > 0) r.add(corte + 1, Hito(Clase.LUGAR, "Los Andes", "cambiar dólares", "${miles(cambio)} por dólar",
            "Antes del primer peaje. La cuenta usa ${miles(cambio)} pesos chilenos por dólar: llamen antes de salir para confirmarlo."))
        val fecha = v.fechaIda.takeIf { Paseos.para(v.destino).isNotEmpty() && it.isNotEmpty() }
        return r + Hito(Clase.LUGAR, lugar, if (fecha != null) "entran a las ${Paseos.CHECK_IN.substringBefore(':')}" else "la llegada", "", if (fecha != null) "El check-in es a las ${Paseos.CHECK_IN}." else "")
    }
    val r = ps.filter { it.vuelta }.toMutableList()
    /* la bencina se carga en Los Andes: justo antes del último peaje, que ya es subiendo la cordillera */
    val arriba = r.indexOfFirst { it.titulo.contains("Guardia Vieja") }; val alla = r.firstOrNull { it.id == "alla" }
    if (alla != null && arriba > 0) { r.remove(alla); r.add(arriba - 1, alla) }
    val l = r.map(::hito).toMutableList()
    val corte = l.indexOfFirst { it.parada?.moneda == "ARS" }.let { if (it < 0) l.size else it }
    l.add(corte, frontera)
    return listOf(Hito(Clase.LUGAR, lugar, v.fechaVuelta.takeIf { it.isNotEmpty() }?.let { "salen el ${Fechas.nombreDia(Fechas.dia(it)).lowercase()} ${it.takeLast(2).toInt()}" } ?: "la vuelta")) + l + Hito(Clase.LUGAR, casa, "en casa")
}
internal fun miles(n: Double) = "%,d".format(Math.round(n)).replace(',', '.')

private const val PASO = 112f
private fun altoDe(n: Int) = n * PASO + 70f
private fun equis(i: Int) = if (i % 2 == 0) 78f else 322f
private fun ygriega(i: Int) = 56f + i * PASO
private fun camino(n: Int): Path = Path().apply {
    moveTo(equis(0), ygriega(0))
    for (i in 1 until n) cubicTo(equis(i - 1), ygriega(i - 1) + 62, equis(i), ygriega(i) - 62, equis(i), ygriega(i))
}

@Composable
fun EscenaRuta(e: EstadoViaje, v: Vacaciones, hoy: String, plata: LaPlata, c: Paradas, vuelta: Boolean, alSentido: (Boolean) -> Unit) {
    val dibujo = tieneDibujo(e, v)
    val lista = if (dibujo) remember(v, plata, c.todas, vuelta) { hitos(e, v, plata, c.todas, vuelta) } else emptyList()
    val desliza = LocalDesliza.current
    val alcance = rememberCoroutineScope()
    var arribaDelDibujo by remember { mutableFloatStateOf(0f) }
    val densidad = LocalDensity.current; val altoPantalla = LocalConfiguration.current.screenHeightDp
    val f = remember(vuelta) { Animatable(0f) }
    /* true = tocaron "Medir la ruta" acá: el autito sale, espera casi llegando hasta que termina de medir, y llega */
    var midiendo by remember(vuelta) { mutableStateOf(false) }
    var km by remember { mutableDoubleStateOf(e.kmIda) }
    LaunchedEffect(e.kmIda) { if (e.kmIda > 0) km = e.kmIda }

    /* 📍 el autito va por donde van ustedes: el GPS dice el km del camino, y eso, en qué parte del dibujo están */
    val ctx = LocalContext.current
    var permiso by remember { mutableStateOf(Seguimiento.tienePermiso(ctx)) }
    val pedirGps = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ -> permiso = Seguimiento.tienePermiso(ctx); if (permiso) Seguimiento.arrancarSiViajan(ctx) }
    val fijo by rememberFijo(permiso && dibujo)
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); ahora = System.currentTimeMillis() } }
    val avance = remember(lista, vuelta, e.kmIda, e.calculando, e.buscandoParadas) {
        if (lista.size < 2 || e.kmIda <= 0) null else Avance.de(lista.conLugar(v, vuelta), Tanqueo.mapa(ctx, v)?.puntos.orEmpty(), vuelta, e.kmIda) }
    var ensayo by remember(vuelta) { mutableStateOf<Double?>(null) }   // 🧪 el km inventado, para probarlo sin viajar
    val deVerdad = fijo?.let { p -> avance?.donde(p.lat, p.lon) }
    val van = ensayo?.let { avance?.enKm(it) } ?: deVerdad?.takeIf { it.lejos < Avance.EN_CAMINO }
    fun seguir(x: Float): Int { val vista = with(densidad) { altoPantalla.dp.toPx() }
        return (arribaDelDibujo + with(densidad) { (ygriega(0) + x * (lista.size - 1) * PASO).dp.toPx() } - vista * 0.5f).toInt().coerceAtLeast(0) }
    var yaMostro by remember(vuelta) { mutableStateOf(false) }
    LaunchedEffect(van?.indice, midiendo) {
        if (midiendo || van == null || lista.size < 2) return@LaunchedEffect
        val x = (van.indice / (lista.size - 1)).toFloat()
        if (ensayo != null) { f.snapTo(x); desliza?.scrollTo(seguir(x)); return@LaunchedEffect }
        /* en pleno viaje, la primera vez la pantalla baja sola hasta el autito */
        if (!yaMostro && van.km > 5 && van.proxima != null) { yaMostro = true; launch { delay(500); desliza?.animateScrollTo(seguir(x), tween(1400)) } }
        f.animateTo(x, tween(1400, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(ensayo != null) {
        val a = avance; if (ensayo == null || a == null) return@LaunchedEffect
        val t0 = withFrameMillis { it }; val dura = 26_000f
        while (ensayo != null) { val p = (withFrameMillis { it } - t0) / dura; if (p >= 1f) break; ensayo = a.total * p }
        if (ensayo == null) return@LaunchedEffect
        ensayo = a.total; delay(2500); ensayo = null
        if (deVerdad == null || deVerdad.lejos >= Avance.EN_CAMINO) f.snapTo(0f)
    }
    LaunchedEffect(midiendo, e.calculando) {
        if (!midiendo) return@LaunchedEffect
        if (e.calculando) f.animateTo(0.85f, tween(9000, easing = LinearOutSlowInEasing))
        else if (e.avisoRuta != null) { f.animateTo(0f, tween(500)); midiendo = false }
        else { f.animateTo(1f, tween(maxOf(700, ((1f - f.value) * 4800).toInt()), easing = FastOutSlowInEasing)); midiendo = false }
    }
    val casa = Ruta.corto(e.desde.ifBlank { Vacaciones.DESDE_FABRICA }).substringBefore(','); val lugar = Ruta.corto(e.destino).substringBefore(',')
    val hecho = when { e.kmIda <= 0 -> null; midiendo && dibujo -> Math.round(km * f.value); else -> Math.round(e.kmIda) }

    Column(Modifier.padding(horizontal = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            val fecha = if (vuelta) v.fechaVuelta else e.fechaIda
            NumeroGrande(if (hecho == null) (if (e.calculando) "Midiendo…" else "Sin medir") else "${miles(hecho.toDouble())} km",
                fecha.takeIf { it.isNotBlank() }?.let { "${Fechas.nombreDia(Fechas.dia(it)).lowercase()} ${it.takeLast(2).toInt()}" } ?: if (vuelta) "la vuelta" else "la ida", Modifier.weight(1f))
            val peajes = c.todas.filter { it.vuelta == vuelta && it.tipo == Tipo.PEAJE && it.moneda == v.moneda }.sumOf { it.monto }
            if (peajes > 0) NumeroGrande(miles(peajes), "${v.moneda} en peajes")
        }
        if (e.idaYVuelta) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Opcion("", "Ida", null, !vuelta, Modifier.weight(1f)) { alSentido(false) }
            Opcion("", "Vuelta", null, vuelta, Modifier.weight(1f)) { alSentido(true) }
        }
        BotonEscena(when { e.calculando || midiendo -> "Midiendo…"; e.kmIda > 0 -> "Volver a medir"; else -> "Medir la ruta" }, CORAL, Color.White, Modifier.padding(top = 12.dp).fillMaxWidth(), habilitado = !e.calculando && !midiendo) {
            ensayo = null; midiendo = dibujo; e.calcularRuta()
            if (dibujo && desliza != null) {
                /* la pantalla sigue al autito; si la mueven con el dedo, deja de seguirlo */
                alcance.launch {
                    snapshotFlowDe { if (midiendo) f.value else -1f }.takeWhile { it >= 0f }.collect { x -> if (x > 0f) desliza.scrollTo(seguir(x)) }
                }
            }
        }
        if (dibujo && avance != null && !midiendo) PorDondeVan(van, avance.total, lista.map { it.nombre }, ensayo != null, permiso, fijo, deVerdad, ahora,
            alPermiso = { pedirGps.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) { ensayo = if (ensayo == null) 0.0 else null }
        if (e.buscandoParadas) Text("✓ Ruta medida. Sigo buscando las estaciones del camino; ya podés usar todo.", Modifier.padding(top = 8.dp), fontSize = 14.sp, lineHeight = 18.sp, color = TINTA)
        e.avisoRuta?.let { Text(it, Modifier.padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(PAPEL).padding(12.dp), fontSize = 15.sp, color = Color(0xFFB3261E)) }
    }
    if (!dibujo) return

    var tocado by remember { mutableStateOf<Hito?>(null) }
    val alto = altoDe(lista.size)
    val medida = remember(lista.size) { PathMeasure().apply { setPath(camino(lista.size), false) } }
    Box(Modifier.padding(top = 14.dp).aSangre().height(alto.dp).onGloballyPositioned { arribaDelDibujo = it.positionInRoot().y + (desliza?.value ?: 0) }) {
        Lienzo(400f, alto, Modifier.fillMaxSize(), Encaje.ESTIRAR) { paisaje(alto, vuelta); carretera(lista) }
        LetraTope { lista.forEachIndexed { i, h ->
            val pago = h.parada?.let { c.hechas[it.id] }
            val (fondo, letra, suave) = when (h.clase) { Clase.PEAJE -> Triple(SOL, TINTA, TINTA); Clase.FRONTERA -> Triple(TINTA, Color.White, ESPUMA)
                Clase.NAFTA -> Triple(CORAL, Color.White, Color.White); Clase.LUGAR -> Triple(PAPEL, TINTA, GRIS) }
            Row(Modifier.fillMaxWidth().padding(top = (ygriega(i) - 38).dp).padding(horizontal = 12.dp)) {
                if (i % 2 == 0) Spacer(Modifier.weight(0.27f))
                Box(Modifier.weight(0.67f).heightIn(min = 80.dp)) {
                    Box(Modifier.matchParentSize().padding(top = 4.dp).clip(RoundedCornerShape(18.dp)).background(TINTA.copy(alpha = 0.22f)))
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(18.dp)).background(fondo).clickable { tocado = h }.heightIn(min = 76.dp).padding(horizontal = 13.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.nombre, color = letra, fontSize = 16.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(h.sub, color = suave, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            val monto = pago?.takeIf { it.monto > 0 }?.let { montoMoneda(it.monto, it.moneda) } ?: h.monto
                            if (monto.isNotEmpty()) Text(monto, color = letra, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                        if (pago != null) Box(Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).background(VERDE), contentAlignment = Alignment.Center) { Text("✓", color = Color.White, fontWeight = FontWeight.ExtraBold) }
                    }
                }
                if (i % 2 == 1) Spacer(Modifier.weight(0.27f))
            }
        } }
        /* encima de los carteles, así nunca queda tapado */
        Canvas(Modifier.fillMaxSize()) {
            val p = medida.getPosition(medida.length * f.value).takeIf { it != Offset.Unspecified } ?: Offset(equis(0), ygriega(0))
            scale(size.width / 400f, size.height / alto, Offset.Zero) { Dibujo(this).auto(p.x, p.y - 12f) }
        }
    }
    tocado?.let { h -> VentanaParada(h, c) { tocado = null } }
}

/** 📍 En palabras: el km, qué parada viene y si el GPS está al día. Y el ensayo, para verlo andar sin viajar. */
@Composable
private fun PorDondeVan(van: Avance.Lugar?, total: Double, nombres: List<String>, esEnsayo: Boolean, permiso: Boolean, fijo: Fijo?, real: Avance.Lugar?, ahora: Long, alPermiso: () -> Unit, alEnsayo: () -> Unit) {
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TINTA).padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (van != null) {
            val km = if (van.km < 20 && !esEnsayo) "%.1f".format(java.util.Locale.ROOT, van.km).replace('.', ',') else miles(van.km)
            Text("${if (esEnsayo) "🧪 Ensayo: km" else "🚗 Van por el km"} $km de ${miles(total)}", color = SOL, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold)
            Text(van.proxima?.let { "Sigue ${nombres[it]}, a ${if (van.faltan < 10) "%.1f".format(java.util.Locale.ROOT, van.faltan).replace('.', ',') else miles(van.faltan)} km" } ?: "Llegaron a ${nombres.last()}",
                color = Color.White, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        val min = fijo?.let { ((ahora - it.t) / 60_000).coerceAtLeast(0) }
        if (!esEnsayo) Text(when {
            !permiso -> "El autito puede avanzar con ustedes en el viaje. Falta el permiso de ubicación."
            min == null -> "📍 Buscando el GPS. Al aire libre tarda menos."
            real != null && real.lejos >= Avance.EN_CAMINO -> "📍 El GPS anda, pero están a ${miles(real.lejos)} km de este camino."
            min < 3 -> "📍 GPS al día. Anda sin señal de internet."
            else -> "📍 Última vez que los vi: hace ${if (min < 60) "$min min" else if (min < 48 * 60) "${min / 60} h" else "${min / 1440} días"}."
        }, Modifier.padding(top = if (van != null) 3.dp else 0.dp), color = ESPUMA, fontSize = 14.5.sp, lineHeight = 19.sp)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!permiso && !esEnsayo) BotonEscena("Dar permiso", SOL, TINTA, Modifier.weight(1f), alTocar = alPermiso)
            BotonEscena(if (esEnsayo) "Terminar el ensayo" else "Hacer un ensayo", ARENA, TINTA, Modifier.weight(1f), alTocar = alEnsayo)
        }
    }
}

private fun <T> snapshotFlowDe(leer: () -> T) = snapshotFlow(leer)

/** Lo que hay que hacer en una parada, y el botón para dejarla pagada sin escribir nada. */
@Composable
private fun VentanaParada(h: Hito, c: Paradas, alCerrar: () -> Unit) {
    val p = h.parada; val hecha = p?.let { c.hechas[it.id] }
    Ventanita(h.nombre, h.info.ifBlank { null }, alCerrar) {
        if (p == null) { if (h.monto.isNotEmpty()) Linea("Les dan", h.monto); return@Ventanita }
        val nafta = p.tipo == Tipo.NAFTA
        if (p.monto > 0) Linea(if (nafta && p.litros > 0) "El plan: unos ${Math.round(p.litros)} litros" else "El plan", montoMoneda(p.monto, p.moneda), if (p.moneda != "ARS") arTxt(c.pesosDe(p.monto, p.moneda)) else "")
        if (hecha != null) {
            Linea(if (hecha.monto > 0) "Ya lo pagaron" else "No hizo falta", if (hecha.monto > 0) montoMoneda(hecha.monto, hecha.moneda) else "✓",
                listOfNotNull(Fechas.diaYMes(hecha.fecha), if (hecha.mariela) "💳 $TARJETA_MARIELA" else null).joinToString(" · "), color = VERDE)
            BotonEscena("Corregir el monto", CORAL, Color.White, Modifier.padding(top = 10.dp).fillMaxWidth()) { alCerrar(); c.alAbrir(p) }
            BotonEscena("Todavía no lo pagamos", ARENA, TINTA, Modifier.padding(top = 10.dp).fillMaxWidth()) { alCerrar(); c.alSacar(p) }
        } else {
            if (p.monto > 0) BotonEscena(if (nafta) "✓ Ya cargamos eso" else "✓ Ya lo pagamos", CORAL, Color.White, Modifier.padding(top = 10.dp).fillMaxWidth()) { alCerrar(); c.alPagar(p) }
            BotonEscena(if (p.monto > 0) "Pagamos otro monto" else "Anotar lo que pagamos", ARENA, TINTA, Modifier.padding(top = 10.dp).fillMaxWidth()) { alCerrar(); c.alAbrir(p) }
        }
    }
}

private fun Dibujo.carretera(l: List<Hito>) {
    val via = camino(l.size)
    fun raya(color: Color, ancho: Float, guion: Boolean = false, alpha: Float = 1f) = s.drawPath(via, color, alpha,
        androidx.compose.ui.graphics.drawscope.Stroke(ancho, cap = if (guion) androidx.compose.ui.graphics.StrokeCap.Butt else androidx.compose.ui.graphics.StrokeCap.Round,
            pathEffect = if (guion) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 12f)) else null))
    raya(TINTA, 40f, alpha = .18f); raya(Color(0xFF43505B), 32f); raya(Color.White, 3f, guion = true)
    l.forEachIndexed { i, h ->
        c(equis(i), ygriega(i), 11.5f, TINTA)
        c(equis(i), ygriega(i), 8.5f, when (h.clase) { Clase.PEAJE -> SOL; Clase.NAFTA -> CORAL; else -> PAPEL })
    }
}

/** Los viñedos, la cordillera, el valle y el mar, de arriba para abajo (y al revés a la vuelta). */
private fun Dibujo.paisaje(alto: Float, vuelta: Boolean) {
    val zonas = if (vuelta) listOf("mar", "valle", "nieve", "viña") else listOf("viña", "nieve", "valle", "mar")
    val cortes = if (vuelta) listOf(0f, .36f, .62f, .83f, 1f) else listOf(0f, .18f, .42f, .73f, 1f)
    zonas.forEachIndexed { i, z ->
        val y = cortes[i] * alto; val h = cortes[i + 1] * alto - y
        val color = when (z) { "viña" -> Color(0xFFE8B56C); "nieve" -> Color(0xFF8FB1BF); "valle" -> Color(0xFFA8BF73); else -> Color(0xFFF6DCA6) }
        f("M0 $y${if (i > 0) "q100 -34 200 -8t200 -6" else "h400"}V${alto}H0z", color)
        when (z) {
            "viña" -> { for (a in 0..3) l("M${200 + a * 52} ${y + h - 6}q18 -50 60 -${h * .62f}", Color(0xFF6F9A4D), 9f, true, floatArrayOf(3f, 9f))
                alamo(24f, y + h * .62f, 86f); alamo(50f, y + h * .68f, 72f); alamo(372f, y + h * .44f, 80f) }
            "nieve" -> { cerro(320f, y + h + 30, 210f, h * .93f, Color(0xFF64909F), Color(0xFF4F7C90)); cerro(60f, y + h + 30, 190f, h * .8f, Color(0xFF54829A), Color(0xFF3B677F))
                cerro(352f, y + h + 30, 130f, h * .5f, Color(0xFF3F7089), Color(0xFF2F5C74)) }
            "valle" -> { f("M0 ${y + h * .35f}q90 -50 190 -10t210 -20v400H0z", Color(0xFF93AD60)); f("M0 ${y + h * .72f}q140 -40 230 0t170 -10v300H0z", Color(0xFF829F55))
                alamo(376f, y + h * .3f, 60f); alamo(20f, y + h * .6f, 74f); alamo(384f, y + h * .8f, 70f) }
            else -> if (vuelta) { f("M0 0h400v${h * .2f}q-100 26 -200 6t-200 8z", Color(0xFF1B8EA3)); l("M0 ${h * .2f + 14}q100 6 200 -8t200 -6", Color.White, 5f)
                palmera(30f, h * .62f, 1.2f); palmera(376f, h * .78f) }
            else { palmera(372f, y + h * .42f, 1.2f); f("M0 ${alto - 62}q100 -20 200 -4t200 -6v80H0z", Color(0xFF1B8EA3)); l("M0 ${alto - 60}q100 -20 200 -4t200 -6", Color.White, 5f) }
        }
    }
}
