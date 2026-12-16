package com.miplata.vacaciones

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.ViajeJson
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.cotizacionesGuardadas
import com.miplata.kotlin.ui.guardarCotizaciones

/* 🤖 Pasarle el viaje a Gemini para que actualice los precios viejos, y traer lo que devuelve.
   Exportar: copia (y comparte) el JSON con las instrucciones ya escritas.
   Importar: pegás la respuesta, la app muestra QUÉ cambia y recién con "Aplicar" lo guarda. */

private const val GEMINI = "com.google.android.apps.bard"

/** 📤 Los pasos para mandarle el viaje a Gemini. */
@Composable
fun DialogoExportarGemini(v: Vacaciones, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val texto = remember(v) { ViajeJson.paraGemini(v, extrasDe(ctx, v)) }
    var copiado by remember { mutableStateOf(false) }
    fun copiar() { copiarTexto(ctx, texto); copiado = true }
    fun mandar() {
        copiar()
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
        runCatching { ctx.startActivity(Intent(i).setPackage(GEMINI)) }
            .onFailure { runCatching { ctx.startActivity(Intent.createChooser(i, "Mandar el viaje a…")) } }
    }
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("🤖 Actualizar precios con Gemini", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Paso("1", "Tocá «Mandar a Gemini». Va el viaje con las instrucciones ya escritas (también queda copiado).")
                Paso("2", "En Gemini mandalo tal cual. Te devuelve el mismo texto con los valores de hoy: dólar, cambio, casas de cambio, nafta, bencina, peajes y gastos.")
                Paso("3", "Copiá TODA la respuesta (mantené apretado → Copiar).")
                Paso("4", "Volvé acá: Mis viajes ▾ → 📥 Traer lo de Gemini, y pegalo.")
                Spacer(Modifier.height(8.dp))
                Text("Solo cambia números: el destino, las fechas, los km y la ruta no se tocan.", fontSize = 12.5.sp, color = k.suave)
                if (copiado) Text("✓ Copiado", color = k.verde, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { mandar() }) { Text("Mandar a Gemini", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { copiar() }) { Text("📋 Solo copiar") } })
}

/** 📥 Pegar lo que devolvió Gemini, revisar qué cambia y aplicarlo. */
@Composable
fun DialogoImportarGemini(v: Vacaciones, alCerrar: () -> Unit, alAplicar: (Vacaciones) -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    var texto by remember { mutableStateOf("") }
    val antes = remember(v) { extrasDe(ctx, v) }
    var resultado by remember { mutableStateOf<ViajeJson.Resultado?>(null) }
    val archivo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        u?.let { runCatching { ctx.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() } }.getOrNull() }
            ?.let { texto = it; resultado = ViajeJson.importar(v, it, antes) }
    }
    fun revisar() { resultado = ViajeJson.importar(v, texto, antes) }

    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("📥 Traer lo de Gemini", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when (val r = resultado) {
                    null -> {
                        Text("Pegá acá toda la respuesta de Gemini. Antes de guardar te muestro qué cambia.", fontSize = 13.sp, color = k.suave)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(texto, { texto = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp),
                            placeholder = { Text("{ \"destino\": … }") }, textStyle = LocalTextStyle.current.copy(fontSize = 12.sp))
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { pegarTexto(ctx)?.let { texto = it; revisar() } }) { Text("📋 Pegar") }
                            TextButton(onClick = { archivo.launch("*/*") }) { Text("📄 Desde un archivo") }
                        }
                    }
                    is ViajeJson.Resultado.Mal -> CajaColor(k.rojo) { Text("⚠️ " + r.motivo, fontSize = 14.sp) }
                    is ViajeJson.Resultado.Bien -> {
                        if (r.cambios.isEmpty()) CajaColor(k.naranja) { Text("Gemini no cambió ningún número. Tu viaje queda igual.", fontSize = 14.sp) }
                        else {
                            Text("Esto cambia:", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            r.cambios.forEach { Text(it, fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                        }
                        if (r.notas.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            CajaColor(k.verde) { Text("🤖 " + r.notas, fontSize = 13.sp) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (val r = resultado) {
                null -> TextButton(onClick = { revisar() }, enabled = texto.isNotBlank()) { Text("Revisar", fontWeight = FontWeight.Bold) }
                is ViajeJson.Resultado.Mal -> TextButton(onClick = { resultado = null }) { Text("Probar de nuevo") }
                is ViajeJson.Resultado.Bien -> if (r.cambios.isEmpty()) TextButton(onClick = alCerrar) { Text("Listo") }
                    else TextButton(onClick = { guardarAjustes(ctx, v, r, antes); alAplicar(r.viaje) }) { Text("✓ Aplicar", fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}

@Composable
private fun Paso(n: String, t: String) {
    val k = LocalColores.current
    Row(Modifier.padding(vertical = 4.dp)) {
        Text(n, fontWeight = FontWeight.Bold, color = k.verde, modifier = Modifier.width(20.dp))
        Text(t, fontSize = 14.sp)
    }
}

@Composable
private fun CajaColor(color: androidx.compose.ui.graphics.Color, contenido: @Composable () -> Unit) =
    Box(Modifier.fillMaxWidth().background(color.copy(alpha = 0.14f), RoundedCornerShape(12.dp)).padding(12.dp)) { contenido() }

private fun copiarTexto(ctx: Context, t: String) =
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Viaje para Gemini", t))

private fun pegarTexto(ctx: Context): String? =
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)?.coerceToText(ctx)?.toString()?.takeIf { it.isNotBlank() }

/** Los valores de la pantalla Cambio para esta moneda (los cargados a mano o los estimados). */
private fun extrasDe(ctx: Context, v: Vacaciones): ViajeJson.Extras {
    if (!v.usaOtraMoneda) return ViajeJson.Extras()
    val p = ctx.getSharedPreferences("divisas", Context.MODE_PRIVATE)
    val alla = p.getString("alla_${v.moneda}", null)?.toDoubleOrNull()
        ?: cotizacionesGuardadas(ctx)?.let { runCatching { Divisas.porDolarCasa(v.moneda, it) }.getOrNull() } ?: 0.0
    val aca = pesosAca(ctx, v.moneda).takeIf { it > 0 } ?: Math.round(v.cambio * (1 + com.miplata.kotlin.nucleo.InformeViaje.MARGEN_CASA_ACA) * 100) / 100.0
    return ViajeJson.Extras(alla, aca)
}

/** Lo que Gemini cambió fuera del viaje: la casa de cambio (pantalla Cambio) y las cotizaciones de hoy. */
private fun guardarAjustes(ctx: Context, v: Vacaciones, r: ViajeJson.Resultado.Bien, antes: ViajeJson.Extras) {
    val p = ctx.getSharedPreferences("divisas", Context.MODE_PRIVATE).edit()
    if (r.extras.porDolarAlla > 0 && r.extras.porDolarAlla != antes.porDolarAlla) p.putString("alla_${v.moneda}", r.extras.porDolarAlla.toString())
    if (r.extras.pesosAca > 0 && r.extras.pesosAca != antes.pesosAca) p.putString("aca_${v.moneda}", r.extras.pesosAca.toString())
    p.apply()
    val n = r.viaje
    if (n.dolar != v.dolar || n.cambio != v.cambio) {
        val c = cotizacionesGuardadas(ctx)
        val mapa = (c?.pesosPor.orEmpty()) + ("USD" to n.dolar) + (if (n.usaOtraMoneda && n.cambio > 0) mapOf(n.moneda to n.cambio) else emptyMap())
        /* con la fecha de hoy, así la app no la pisa al abrir; mañana vuelve a bajar las del día */
        if (n.dolar > 0) guardarCotizaciones(ctx, Divisas.Cotizaciones(mapa.filterValues { it > 0 }, Fechas.hoy(), c?.aproximado == true))
    }
}
