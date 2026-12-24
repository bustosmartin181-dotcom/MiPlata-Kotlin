package com.miplata.vacaciones

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.PreciosDestino
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.nivelDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/* 🔎 Precios de Viña al día: el robot de GitHub junta todos los días lo que la gente publica (TikTok y la web)
   y deja precios-vina.json. Acá se baja (al abrir y 1 vez por día con wifi), se guarda para usarlo sin internet
   en Chile y se muestra "tu día allá". */

object PreciosGuardados {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("precios_destino", Context.MODE_PRIVATE)
    fun lista(ctx: Context): PreciosDestino.Lista? = PreciosDestino.leer(prefs(ctx).getString("json", null))
    fun bajadoHaceMs(ctx: Context): Long = System.currentTimeMillis() - prefs(ctx).getLong("bajado_ms", 0)

    /** Baja el archivo del robot. Solo lo guarda si se entiende (si viene roto queda el anterior). */
    fun bajar(ctx: Context): Boolean = runCatching {
        val c = (URL(PreciosDestino.URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
        }
        try {
            if (c.responseCode !in 200..299) return false
            val texto = c.inputStream.bufferedReader().use { it.readText() }
            if (PreciosDestino.leer(texto) == null) return false
            prefs(ctx).edit().putString("json", texto).putLong("bajado_ms", System.currentTimeMillis()).apply()
            true
        } finally { c.disconnect() }
    }.getOrDefault(false)
}

/** 🔄 Una vez por día, solo con wifi y batería: así en Chile queda lo último aunque no haya señal. */
class PreciosDelDia(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (PreciosGuardados.bajar(applicationContext)) Result.success() else Result.retry()
    }

    companion object {
        fun programar(ctx: Context) = runCatching {
            val pedido = PeriodicWorkRequestBuilder<PreciosDelDia>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("precios_destino", ExistingPeriodicWorkPolicy.KEEP, pedido)
        }
    }
}

/** Los precios guardados; al abrir, si los últimos tienen más de 6 horas, prueba bajar los nuevos (con cualquier internet). */
@Composable
fun rememberPrecios(): PreciosDestino.Lista? {
    val ctx = LocalContext.current
    var lista by remember { mutableStateOf(PreciosGuardados.lista(ctx)) }
    LaunchedEffect(Unit) {
        if (PreciosGuardados.bajadoHaceMs(ctx) > 6 * 3_600_000L &&
            withContext(Dispatchers.IO) { PreciosGuardados.bajar(ctx) }) lista = PreciosGuardados.lista(ctx)
    }
    return lista
}

private fun haceDias(fecha: String?, hoy: String): String = when (val d = PreciosDestino.diasDesde(fecha, hoy)) {
    null -> "sin fecha"
    in Long.MIN_VALUE..0L -> "hoy"
    1L -> "ayer"
    else -> "hace $d días"
}

private fun clp(n: Double) = montoMoneda(n, "CLP")

/** Hora local de "2026-12-21T11:00Z" → "hoy 08:00" / "20/12 08:00". */
private fun cuando(iso: String, hoy: String): String = runCatching {
    val t = java.time.Instant.parse(iso).atZone(java.time.ZoneId.systemDefault())
    val hora = "%02d:%02d".format(t.hour, t.minute)
    if (t.toLocalDate().toString() == hoy) "hoy $hora" else "${Fechas.diaYMes(t.toLocalDate().toString())} $hora"
}.getOrDefault(iso.take(10))

/** La tarjeta del panel: tu día allá con los precios de esta semana y cuánto cambió contra la guía. */
@Composable
fun TarjetaPrecios(v: Vacaciones, lista: PreciosDestino.Lista?, hoy: String, alAbrir: () -> Unit) {
    val k = LocalColores.current
    val blanco = Color.White
    if (lista == null) {
        Caja(relleno = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔎", fontSize = 24.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Precios de Viña al día", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = k.texto)
                    Text("Se bajan solos la próxima vez que haya internet", fontSize = 12.5.sp, color = k.suave)
                }
            }
        }
        return
    }
    val dia = remember(lista) { PreciosDestino.dia(lista) }
    val aPesos = aPesosDelViaje(v)
    val guia = nivelDe(v)?.comida?.takeIf { v.moneda == "CLP" && it > 0 }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(Brush.linearGradient(listOf(Color(0xFFFF7A45), Color(0xFFE8487E), Color(0xFF8A4BE0))))
        .clickable(onClick = alAbrir).padding(16.dp)) {
        Text("🔎 PRECIOS DE VIÑA AL DÍA", color = blanco.copy(alpha = 0.9f), fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        Text("Tu día allá: ${clp(dia.total)}", color = blanco, fontSize = 24.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 4.dp))
        Text("pesos chilenos, para los dos · ${arTxt(aPesos.de(dia.total, "CLP"))}", color = blanco.copy(alpha = 0.95f), fontSize = 13.5.sp)
        if (guia != null) {
            val cambio = Math.round((dia.comida / guia - 1) * 100)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Comida (guía)" to clp(guia), "Comida ahora" to clp(dia.comida), "Cambio" to (if (cambio > 0) "+" else "") + "$cambio%").forEach { (t, n) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(blanco.copy(alpha = 0.2f)).padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t, color = blanco, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Text(n, color = blanco, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
        Text("Actualizado ${cuando(lista.actualizado, hoy)} · ${lista.items.size} precios de ${lista.publicaciones} publicaciones",
            color = blanco.copy(alpha = 0.9f), fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(blanco).padding(10.dp),
            contentAlignment = Alignment.Center) {
            Text("Ver de dónde sale ›", color = Color(0xFFE8487E), fontWeight = FontWeight.Black, fontSize = 15.sp)
        }
    }
}

/** Pantalla con cada precio, de dónde salió y cómo se arma tu día. */
@Composable
fun PantallaPrecios(v: Vacaciones, lista: PreciosDestino.Lista?, hoy: String, alVolver: () -> Unit, e: EstadoViaje? = null,
                   alZonas: (() -> Unit)? = null) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    Cabecera("Precios de Viña", if (lista != null) "Actualizado ${cuando(lista.actualizado, hoy)}" else null, alVolver = alVolver)
    if (lista == null) {
        Caja { Text("Todavía no hay precios guardados. Se bajan solos cuando el teléfono tiene internet.", fontSize = 14.sp, color = k.suave) }
        return
    }
    val dia = remember(lista) { PreciosDestino.dia(lista) }
    val aPesos = aPesosDelViaje(v)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caja {
            Etiqueta("Un día para los dos", ayuda = "Es un día como lo van a hacer ustedes: desayuno y cena cocinando en el depto con cosas del súper, " +
                "almuerzo afuera (menú del día) y una merienda. Cada cosa usa el precio del medio de lo que publicó la gente este último tiempo. " +
                "Si de algo no hay precio publicado, se usa un valor de referencia y dice \"estimado\". En Chile, sin internet, se usa lo último que se bajó.")
            dia.renglones.forEach { r ->
                Fila("${r.icono} ${r.nombre}", clp(r.monto), r.detalle + if (r.todoReal) "" else " · estimado", linea = true, montoAbajo = enAr(r.monto, "CLP"))
            }
            Fila("Total por día", clp(dia.total), grande = true, linea = false, montoAbajo = arTxt(aPesos.de(dia.total, "CLP")))
        }
        /* ✅ pasar la comida de estos precios al plan (Gastos allá); las salidas no se tocan */
        if (e != null && v.moneda == "CLP") {
            var confirmando by remember { mutableStateOf(false) }
            val nueva = Math.round(dia.comida / 100.0) * 100.0
            val actual = e.comidaEnAlla(v)
            if (Math.abs(actual - nueva) < 100) Text("✓ Gastos allá ya usa estos precios: ${clp(nueva)} de comida por día.",
                fontSize = 13.5.sp, color = k.bien, fontWeight = FontWeight.Bold)
            else BotonFuerte("✅ Usar estos precios en Gastos allá") { confirmando = true }
            if (confirmando) androidx.compose.material3.AlertDialog(onDismissRequest = { confirmando = false }, containerColor = k.tarjeta,
                title = { Text("¿Usar los precios de Viña?", fontWeight = FontWeight.Bold) },
                text = { Text("La comida por día en Gastos allá pasa de ${clp(actual)} a ${clp(nueva)} (para los dos, sin la micro). " +
                    "Las salidas quedan como están. Lo podés cambiar cuando quieras.", fontSize = 15.sp) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { confirmando = false; e.ponerComida(nueva, v) }) { Text("Usar", fontWeight = FontWeight.Bold) } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmando = false }) { Text("No") } })
        }
        if (alZonas != null) BotonSuave("🏘️ ¿Dónde conviene alojarse? Comparar zonas", alTocar = alZonas)
        lista.masSubio?.let { s ->
            Caja(relleno = 12.dp) {
                Fila("Lo que más subió: ${s.nombre}", "▲", "${clp(s.antes!!)} → ${clp(s.precio)}", colorMonto = k.rojo, linea = false)
            }
        }
        listOf("afuera" to "☕ Afuera", "super" to "🛒 Súper", "transporte" to "🚌 Moverse").forEach { (g, titulo) ->
            val items = lista.items.filter { it.grupo == g }
            if (items.isEmpty()) return@forEach
            Caja {
                Etiqueta(titulo)
                items.forEachIndexed { i, it ->
                    val f = it.fuentes.firstOrNull()
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = f?.url != null) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(f!!.url))) } }
                        .padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(it.nombre, fontSize = 15.sp, color = k.texto)
                                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    it.fuentes.map { x -> x.tipo }.distinct().take(3).forEach { t -> ChipFuente(t); Spacer(Modifier.width(4.dp)) }
                                    Text(haceDias(f?.fecha, hoy) + if (it.n > 1) " · ${it.n} fuentes" else "", fontSize = 11.5.sp, color = k.suave)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(clp(it.precio), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = k.texto)
                                enAr(it.precio, "CLP")?.let { ar -> Text(ar, fontSize = 12.sp, color = k.suave) }
                                if (it.max > it.min) Text("${clp(it.min)} a ${clp(it.max)}", fontSize = 11.5.sp, color = k.suave)
                            }
                        }
                    }
                    if (i < items.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(k.linea))
                }
            }
        }
        if (lista.descartados.isNotEmpty()) Caja {
            Etiqueta("Descartados", ayuda = "Precios que aparecieron pero no se usan: publicados hace más de 2 meses, o muy distintos a todos los demás.")
            lista.descartados.take(5).forEach { d ->
                val nombre = lista.items.firstOrNull { it.clave == d.clave }?.nombre ?: d.clave.replace('_', ' ').replaceFirstChar { it.uppercase() }
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(nombre, fontSize = 14.sp, color = k.suave, textDecoration = TextDecoration.LineThrough)
                        Text("${d.tipo} · ${haceDias(d.fecha, hoy)} · ${d.motivo}", fontSize = 11.5.sp, color = k.suave)
                    }
                    Text(clp(d.clp), fontSize = 14.sp, color = k.suave, textDecoration = TextDecoration.LineThrough)
                }
            }
        }
        Caja {
            Etiqueta("🔎 Cómo averigua solo")
            listOf("📶" to "Todos los días un robot busca en TikTok (por hashtags como #viñadelmar o #preciosenchile) y en la web lo publicado sobre precios en Viña.",
                "🤖" to "Gemini lee lo que dicen los videos y las páginas, y saca solo los precios claros en pesos chilenos.",
                "🧹" to "Se descarta lo viejo y lo raro. El teléfono baja el resultado con wifi y lo guarda para usarlo sin señal.").forEach { (i, t) ->
                Row { Text(i, fontSize = 17.sp); Spacer(Modifier.width(10.dp)); Text(t, fontSize = 13.sp, color = k.suave, lineHeight = 17.sp) }
            }
        }
    }
}

@Composable
private fun ChipFuente(tipo: String) {
    val (texto, fondo, color) = when (tipo) {
        "tiktok" -> Triple("TikTok", Color(0xFF111111), Color.White)
        "youtube" -> Triple("YouTube", Color(0xFFFFE3E3), Color(0xFFC92A2A))
        "instagram" -> Triple("Instagram", Color(0xFFFDE7F3), Color(0xFFC2255C))
        "super" -> Triple("súper", Color(0xFFE6F7EE), Color(0xFF0C7A4A))
        else -> Triple("web", Color(0xFFE7F0FF), Color(0xFF1C5FD4))
    }
    Text(texto, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = color,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(fondo).padding(horizontal = 7.dp, vertical = 2.dp))
}
