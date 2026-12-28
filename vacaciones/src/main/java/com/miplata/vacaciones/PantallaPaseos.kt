package com.miplata.vacaciones

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Paseos
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import kotlinx.coroutines.delay

/** 📍 La guía con GPS: un interruptor, cómo está y la prueba para ver el aviso con el teléfono bloqueado. */
@Composable
private fun CajaGuia(v: Vacaciones) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    var vuelta by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3_000); vuelta++ } }
    val avisos = remember(vuelta) { GuiaPaseos.avisos(ctx) }
    val gps = remember(vuelta) { GuiaPaseos.prendida(ctx) }
    var probando by remember { mutableStateOf(false) }
    var cartel by remember { mutableStateOf<String?>(null) }
    var alTerminar by remember { mutableStateOf({}) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { alTerminar(); vuelta++ }
    val pedirLuego = { permisos: List<String>, f: () -> Unit ->
        val faltan = permisos.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (faltan.isEmpty()) f() else { alTerminar = f; pedir.launch(faltan.toTypedArray()) }
    }
    val paraAvisar = if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
    val hoy = Fechas.hoy()
    val enViaje = v.fechaIda.isNotEmpty() && hoy >= v.fechaIda && (v.fechaVuelta.isEmpty() || hoy <= v.fechaVuelta)
    fun prender() = pedirLuego(paraAvisar + Manifest.permission.ACCESS_FINE_LOCATION + Manifest.permission.ACCESS_COARSE_LOCATION) {
        GuiaPaseos.prender(ctx)
        val l = ctx.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        cartel = when {
            !AvisoVolver.tienePermiso(ctx) -> "Falta el permiso para notificar: Ajustes del teléfono → Aplicaciones → Mis vacaciones → Notificaciones."
            !Seguimiento.tienePermiso(ctx) -> "Falta el permiso de ubicación precisa: Ajustes del teléfono → Aplicaciones → Mis vacaciones → Permisos. Mientras tanto van solo los avisos por hora."
            !androidx.core.location.LocationManagerCompat.isLocationEnabled(l) -> "Prendé la Ubicación del teléfono (deslizá desde arriba)."
            else -> null
        }
        vuelta++
    }
    Caja {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Guiarme con GPS", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
                Text(when {
                    !avisos -> "Sabe en qué paseo están y les avisa a dónde ir después, aun con el teléfono bloqueado."
                    gps -> "Prendida. Se apaga sola a las 23."
                    enViaje -> "Los avisos por hora están puestos, pero el GPS está apagado."
                    else -> "Lista. El día que viajan, a las 9, les llega un aviso: tóquenlo y se prende el GPS."
                }, fontSize = 15.sp, color = k.texto, lineHeight = 19.sp)
            }
            Spacer(Modifier.width(8.dp))
            Switch(avisos, { si -> if (si) prender() else { GuiaPaseos.apagarTodo(ctx); cartel = null; vuelta++ } })
        }
        cartel?.let { Text("⚠️ $it", fontSize = 13.sp, color = k.naranja, lineHeight = 17.sp) }
        if (avisos && enViaje && !gps) BotonSuave("Prender el GPS ahora") { prender() }
        if (gps) BotonSuave("¿A dónde vamos ahora?") { GuiaPaseos.otraIdea(ctx) }
        if (!enViaje) BotonSuave(if (probando) "Bloqueá el teléfono: llega en 10 segundos" else "🔔 Probar un aviso", habilitado = !probando) {
            pedirLuego(paraAvisar) { probando = true; AvisosGuia.probarEnUnRato(ctx) } }
        LaunchedEffect(probando) { if (probando) { delay(14_000); probando = false } }
    }
}

/** 🎡 Un itinerario para seguir o no: qué visitar cada día, cuánto sale y el camino en Google Maps. No suma en los gastos. Se ve sin internet. */
@Composable
fun PantallaPaseos(v: Vacaciones, alVolver: () -> Unit, marcas: Set<String> = emptySet(), alMarcas: (Set<String>) -> Unit = {}) {
    val k = LocalColores.current
    val dias = Paseos.itinerario(v, marcas)
    val otros = Paseos.siSobraTiempo(v.destino, v.dias)
    val ctx = LocalContext.current
    var hechos by remember { mutableStateOf(GuiaPaseos.estado(ctx).hechos) }
    LaunchedEffect(Unit) { while (true) { delay(3_000); hechos = GuiaPaseos.estado(ctx).hechos } }
    fun marcar(p: Paseos.Paseo) { GuiaPaseos.marcar(ctx, p.nombre, p.nombre !in hechos); hechos = GuiaPaseos.estado(ctx).hechos }
    val total = dias.sumOf { it.paraDos }
    /** "CLP 12.000 (🇦🇷 $ 19.800)" */
    fun plata(clp: Int) = "CLP ${Paseos.miles(clp)}" + (if (v.moneda == "CLP" && v.cambio > 0) " (${arTxt(clp * v.cambio)})" else "")
    fun fecha(dia: Int) = runCatching { java.time.LocalDate.parse(v.fechaIda).plusDays(dia - 1L) }.getOrNull()
    val hoy = Fechas.hoy()
    /* abre en el día de hoy si ya están allá; si no, en el primero. -1 = "si les sobra tiempo" */
    var elegido by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(dias.firstOrNull { fecha(it.dia)?.toString() == hoy }?.dia ?: dias.firstOrNull()?.dia ?: -1) }
    var mirando by remember { mutableStateOf<Pair<Paseos.Paseo, Boolean>?>(null) }
    val d = dias.firstOrNull { it.dia == elegido }
    Cabecera("Paseos", null, alVolver)
    LetraTope(1.05f) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        @Composable fun RowScope.solapa(arriba: String, abajo: String, on: Boolean, tocar: () -> Unit) =
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) SOL else androidx.compose.ui.graphics.Color.Transparent).clickable(onClick = tocar).heightIn(min = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val color = if (on) TINTA else androidx.compose.ui.graphics.Color.White
                Text(arriba, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1); Text(abajo, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
            }
        dias.forEach { x -> val f = fecha(x.dia)
            solapa(f?.let { DIAS[it.dayOfWeek.value - 1].take(3).replaceFirstChar { c -> c.uppercase() } } ?: "Día", "${f?.dayOfMonth ?: x.dia}", x.dia == elegido) { elegido = x.dia } }
        if (otros.isNotEmpty()) solapa("Otros", "＋", elegido == -1) { elegido = -1 }
    } }
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        /* 🏞️ la postal del día */
        Column(Modifier.padding(horizontal = 8.dp).rotate(-1.4f).fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(androidx.compose.ui.graphics.Color.White).padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 14.dp)) {
            Lienzo(360f, 210f, Modifier.fillMaxWidth().aspectRatio(360f / 210f).clip(RoundedCornerShape(2.dp))) { postal(d?.let { postalDe(it) } ?: Postal.JARDIN) }
            Text(d?.titulo ?: "Si les sobra tiempo", Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp), fontSize = 23.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, color = TINTA)
            Text(d?.consejo ?: "Otros lugares lindos, sin día fijo.", Modifier.padding(horizontal = 4.dp, vertical = 2.dp), fontSize = 15.sp, lineHeight = 19.sp, color = GRIS)
        }
        Caja {
            val f = d?.let { fecha(it.dia) }
            if (d != null && d.auto != null && v.enAuto && f != null) Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val clave = Paseos.enAuto(f.toString())
                listOf("🚌 En micro" to false, "🚗 En auto" to true).forEach { (t, auto) ->
                    Opcion("", t, null, (clave in marcas) == auto, Modifier.weight(1f)) { alMarcas(if (auto) marcas + clave else marcas - clave) } }
            }
            val lunes = f?.dayOfWeek?.value == 1
            d?.turnos?.forEach { t -> FilaPaseo(t.paseo, t.hora, t.paraDos, t.paseo.nombre in hechos, lunes, { marcar(t.paseo) }) { mirando = t.paseo to lunes } }
            if (d == null) otros.forEach { p -> FilaPaseo(p, null, p.paraDos, p.nombre in hechos, false, { marcar(p) }) { mirando = p to false } }
            if (d != null && d.aparte > 0) Fila("🚌 " + d.aparteDe.replaceFirstChar { it.uppercase() }, Paseos.miles(d.aparte), null)
            if (d != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Para los dos", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (d.paraDos == 0) "Gratis" else "CLP ${Paseos.miles(d.paraDos)}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = if (d.paraDos == 0) k.bien else k.texto)
                    if (d.paraDos > 0 && v.moneda == "CLP" && v.cambio > 0) Text(arTxt(d.paraDos * v.cambio), fontSize = 14.sp, color = k.suave)
                }
            }
        }
        SobreSol { CajaGuia(v) }
        Suelto("Hacer todo sale ${plata(total)} para los dos: entradas, tren, micro y ascensor, sin la comida. No está sumado en los gastos: sale de lo que tienen para salidas.")
        Suelto("Precios y horarios averiguados el ${Fechas.diaYMes(Paseos.FECHA)}. Pueden cambiar: confirmen antes de ir.")
    }
    mirando?.let { (p, lunes) -> VentanaPaseo(p, v, lunes, p.nombre in hechos, { marcar(p) }) { mirando = null } }
}

private val DIAS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")

/** Un lugar del día: la hora, qué es, cuánto sale para los dos y el tilde de "ya fuimos". Tocando el nombre se abre lo demás. */
@Composable
private fun FilaPaseo(p: Paseos.Paseo, hora: String?, paraDos: Int, fuimos: Boolean, lunes: Boolean, alMarcar: () -> Unit, alTocar: () -> Unit) {
    val k = LocalColores.current
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(hora ?: p.icono, Modifier.widthIn(min = 50.dp).padding(end = 6.dp), fontSize = if (hora != null) 16.sp else 22.sp, fontWeight = FontWeight.ExtraBold, color = k.texto, maxLines = 1)
        Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = alTocar).padding(vertical = 8.dp)) {
            Text(p.nombre, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = if (fuimos) k.suave else k.texto,
                textDecoration = if (fuimos) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
            if (lunes && p.detalle.contains("Lunes cerrado")) Text("⚠️ Ese día está cerrado", fontSize = 14.sp, color = k.naranja)
            else Text(p.horario, fontSize = 14.sp, lineHeight = 17.sp, color = k.suave, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Text(if (p.gratis) "Gratis" else if (p.clp < 0) "A la carta" else Paseos.miles(paraDos), fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = if (p.gratis) k.bien else k.texto, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (fuimos) k.bien else k.campo).clickable(onClick = alMarcar)
            .semantics { contentDescription = if (fuimos) "Ya fuimos a ${p.nombre}" else "Marcar que ya fuimos a ${p.nombre}" }, contentAlignment = Alignment.Center) {
            if (fuimos) Text("✓", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = if (k.oscuro) TINTA else androidx.compose.ui.graphics.Color.White)
        }
    }
    Rayita()
}

/** Todo lo de un lugar: horario, cómo llegar, consejos y el camino en Google Maps. */
@Composable
private fun VentanaPaseo(p: Paseos.Paseo, v: Vacaciones, lunes: Boolean, fuimos: Boolean, alMarcar: () -> Unit, alCerrar: () -> Unit) {
    val abrir = LocalUriHandler.current
    Ventanita("${p.icono} ${p.nombre}", null, alCerrar) {
        if (lunes && p.detalle.contains("Lunes cerrado")) Text("⚠️ Ese día es lunes: está cerrado.", fontSize = 15.sp, color = LocalColores.current.naranja)
        Text("🕐 ${p.horario}", Modifier.padding(vertical = 4.dp), fontSize = 15.5.sp, lineHeight = 20.sp)
        if (p.llegar.isNotEmpty()) Text("${if (p.como == Paseos.Como.AUTO) "🚗" else "🚌"} ${p.llegar}", Modifier.padding(vertical = 4.dp), fontSize = 15.5.sp, lineHeight = 20.sp)
        Text(p.detalle, Modifier.padding(vertical = 4.dp), fontSize = 15.5.sp, lineHeight = 20.sp, color = GRIS)
        Linea("Cada uno", p.precio, if (p.clp > 0) enAr(p.clp.toDouble(), "CLP").orEmpty() else "")
        BotonEscena("Cómo llegar", CORAL, androidx.compose.ui.graphics.Color.White, Modifier.padding(top = 8.dp).fillMaxWidth()) { runCatching { abrir.openUri(Paseos.camino(p, v.alojDir, v.destino)) } }
        BotonEscena(if (fuimos) "✓ Ya fuimos (tocá para desmarcar)" else "Ya fuimos", ARENA, TINTA, Modifier.padding(top = 10.dp).fillMaxWidth(), alTocar = alMarcar)
    }
}
