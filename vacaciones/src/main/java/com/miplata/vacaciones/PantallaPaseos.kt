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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Paseos
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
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
                Text("📍 Guiarme con GPS", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
                Text(when {
                    !avisos -> "Sabe en qué paseo están y les avisa a dónde ir después, aun con el teléfono bloqueado."
                    gps -> "Prendida. Se apaga sola a las 23."
                    enViaje -> "Los avisos por hora están puestos, pero el GPS está apagado."
                    else -> "Lista. El día que viajan, a las 9, les llega un aviso: tóquenlo y se prende el GPS."
                }, fontSize = 13.sp, color = k.suave, lineHeight = 17.sp)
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
    Cabecera("Paseos", "ideas para cada día, nada es obligatorio", alVolver)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CajaGuia(v)
        Caja {
            Text("Hacer todo sale ${plata(total)} para los dos", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
            Text("Son entradas, tren, micro y ascensor, sin la comida. No está sumado en los gastos del viaje: sale de lo que tienen para salidas.", fontSize = 13.sp, color = k.suave)
            Text("Un lugar se marca solo como visitado si se quedan un rato, y lo pueden corregir. Tocá uno para ver el camino" + (if (v.alojDir.isNotBlank()) " desde ${v.alojDir}." else ". Si cargás la dirección en Alojamiento, sale desde ahí."), fontSize = 13.sp, color = k.suave)
        }
        dias.forEach { d ->
            val f = fecha(d.dia)
            Caja {
                Etiqueta(if (f != null) "${DIAS[f.dayOfWeek.value - 1]} ${Fechas.diaYMes(f.toString())}" else "Día ${d.dia}")
                Text(d.titulo, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
                Text(d.consejo, fontSize = 13.sp, color = k.suave)
                if (d.auto != null && v.enAuto && f != null) Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val clave = Paseos.enAuto(f.toString())
                    listOf("🚌 En micro" to false, "🚗 En auto" to true).forEach { (t, auto) ->
                        val on = (clave in marcas) == auto
                        Text(t, Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) k.verde else k.campo).clickable { alMarcas(if (auto) marcas + clave else marcas - clave) }.padding(12.dp),
                            fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = if (on) k.sobreVerde else k.texto)
                    }
                }
                d.turnos.forEachIndexed { i, t -> FilaPaseo(t.paseo, v, lunes = f?.dayOfWeek?.value == 1, linea = i < d.turnos.lastIndex, hora = t.hora, fuimos = t.paseo.nombre in hechos, alMarcar = { marcar(t.paseo) }) }
                Text(if (d.paraDos == 0) "Todo gratis" else "Para los dos: ${plata(d.paraDos)}" + (if (d.aparte > 0) ". Incluye ${d.aparteDe}." else ""),
                    fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (d.paraDos == 0) k.bien else k.texto)
            }
        }
        if (otros.isNotEmpty()) Caja {
            Etiqueta("Si les sobra tiempo")
            otros.forEachIndexed { i, p -> FilaPaseo(p, v, lunes = false, linea = i < otros.lastIndex, fuimos = p.nombre in hechos, alMarcar = { marcar(p) }) }
        }
        Text("Precios por persona y horarios publicados, averiguados el ${Fechas.diaYMes(Paseos.FECHA)}. Pueden cambiar: confirmá antes de ir.", fontSize = 12.5.sp, color = k.suave)
        BotonFuerte("✓ Listo", alTocar = alVolver)
    }
}

private val DIAS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")

@Composable
private fun FilaPaseo(p: Paseos.Paseo, v: Vacaciones, lunes: Boolean, linea: Boolean, hora: String? = null, fuimos: Boolean = false, alMarcar: () -> Unit = {}) {
    val k = LocalColores.current
    val abrir = LocalUriHandler.current
    Row(Modifier.fillMaxWidth().clickable { runCatching { abrir.openUri(Paseos.camino(p, v.alojDir, v.destino)) } }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(46.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(p.icono, fontSize = 24.sp)
            hora?.let { Text(it, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = k.texto) }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(p.nombre, Modifier.weight(1f), fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(p.precio, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (p.gratis) k.bien else k.texto)
                    if (p.clp > 0) enAr(p.clp.toDouble(), "CLP")?.let { Text(it, fontSize = 12.sp, color = k.suave) }
                }
            }
            Text("🕐 ${p.horario}", fontSize = 13.sp, color = k.texto, lineHeight = 17.sp)
            if (p.llegar.isNotEmpty()) Text("${if (p.como == Paseos.Como.AUTO) "🚗" else "🚌"} ${p.llegar}", fontSize = 12.5.sp, color = k.texto, lineHeight = 16.sp)
            Text(p.detalle, fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
            Text(if (fuimos) "✅ Ya fuimos" else "☐ Marcar que ya fuimos", Modifier.clickable(onClick = alMarcar).padding(vertical = 8.dp),
                fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (fuimos) k.bien else k.suave)
            if (lunes && p.detalle.contains("Lunes cerrado")) Text("⚠️ Ese día es lunes: está cerrado.", fontSize = 12.5.sp, color = k.naranja)
        }
        Text(" ›", fontSize = 22.sp, color = k.suave)
    }
    if (linea) androidx.compose.material3.HorizontalDivider(color = k.linea)
}
