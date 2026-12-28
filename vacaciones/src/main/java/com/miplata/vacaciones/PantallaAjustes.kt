package com.miplata.vacaciones

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.ia.Gemini
import com.miplata.kotlin.ia.Poe
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.ModoPantalla
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* ⚙️ 7 · Ajustes: el simulador, cómo se ve la app (Claro, Oscuro o Auto), viajar de a dos, la conexión con Mi plata, las claves de la IA y la versión. */

/** El modo de pantalla elegido, guardado en el teléfono. */
object Pantalla {
    var modo by mutableStateOf(ModoPantalla.CLARO)
    /** La escena que se está viendo: los íconos del teléfono (hora, batería) se acomodan a su color. */
    var escena by mutableStateOf(ESCENA_INICIO)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    /* se guarda con otro nombre que antes: con el diseño nuevo todos arrancan en claro, como la maqueta */
    fun cargar(ctx: Context) { modo = runCatching { ModoPantalla.valueOf(prefs(ctx).getString("hojas", null) ?: "CLARO") }.getOrDefault(ModoPantalla.CLARO) }
    fun cambiar(ctx: Context, m: ModoPantalla) { modo = m; prefs(ctx).edit().putString("hojas", m.name).apply() }
}

@Composable
fun PantallaAjustes(datos: Datos, aguinaldo: Double?, avisar: (String) -> Unit, alIrAlViaje: () -> Unit = {}, alDestino: () -> Unit = {}, alVolver: () -> Unit = {}) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var gemini by remember { mutableStateOf(Gemini.clave(ctx)) }
    var poe by remember { mutableStateOf(Poe.clave(ctx)) }
    var claves by remember { mutableStateOf(false) }
    var traer by remember { mutableStateOf(false) }
    val hayMiPlata = aguinaldo != null

    var abierta by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val v = remember(datos.crudo, datos.vuelta) { com.miplata.kotlin.nucleo.Vacaciones.desde(datos.crudo) }
    /* un renglón que abre su parte abajo; se abre una por vez */
    @Composable fun Parte(id: String, icono: String, titulo: String, detalle: String, contenido: @Composable () -> Unit) {
        Caja(relleno = 12.dp) { Toque(icono, titulo, detalle, if (abierta == id) "▴" else "▾", linea = false) { abierta = if (abierta == id) "" else id } }
        if (abierta == id) contenido()
    }
    Cabecera("Ajustes", null, alVolver)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        /* 🧪 primero de todo, para encontrarlo rápido */
        SobreSol { SeccionSimulador(datos, avisar) }
        Caja(relleno = 12.dp) { Toque("📅", "Destino y fechas", if (v.destino.isBlank()) "todavía no elegiste" else com.miplata.kotlin.nucleo.Ruta.corto(v.destino).substringBefore(',') +
            (if (v.fechaIda.isNotEmpty()) ", del ${com.miplata.kotlin.nucleo.Fechas.diaYMes(v.fechaIda)} al ${com.miplata.kotlin.nucleo.Fechas.diaYMes(v.fechaVuelta)}" else ""), linea = false, alTocar = alDestino) }
        Caja {
            Etiqueta("🎨 Pantalla")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ModoPantalla.entries.forEach { m ->
                    Opcion(m.icono, m.nombre, null, Pantalla.modo == m, Modifier.weight(1f)) { Pantalla.cambiar(ctx, m) }
                }
            }
            Text("Auto cambia solo cuando el teléfono pasa a modo oscuro.", fontSize = 14.sp, color = k.suave)
        }
        /* 🧳 los viajes guardados, copiar, Gemini y borrar (antes estaban en el menú de Mi viaje) */
        Parte("viajes", "🧳", "Mis viajes", "cambiar, copiar o borrar") { SeccionMisViajes(datos, avisar, alIrAlViaje) }
        /* 👫 compartir el viaje con quien viaja con vos */
        Parte("dos", "👫", "Viajar de a dos", if (datos.sincro?.activo == true) "compartido ${datos.sincro?.conQuienes.orEmpty()}".trim() else "que lo vea quien viaja con vos") { SeccionDeADos(datos, avisar) }
        Parte("cosas", "🔗", "Mis cosas", if (hayMiPlata) "✓ lee tu aguinaldo" else "no la encontré") { Caja {
            Fila(if (hayMiPlata) "Conectada" else "No la encontré", if (hayMiPlata) "✓" else "!",
                if (hayMiPlata) "lee tu aguinaldo: ${dinero(aguinaldo ?: 0.0)}" else "Actualizá Mi plata y abrí Mis vacaciones de nuevo",
                colorMonto = if (hayMiPlata) k.bien else k.naranja)
            Fila("Traer de nuevo mis viajes", "›", "los de Mis cosas reemplazan a los de acá", linea = PuenteMiPlata.instalada(ctx)) { if (hayMiPlata) traer = true }
            if (PuenteMiPlata.instalada(ctx)) Fila("Abrir Mis cosas", "↗", linea = false) { PuenteMiPlata.abrir(ctx) }
        } }
        Parte("ia", "✨", "Inteligencia artificial", if (Gemini.clave(ctx).isNotBlank()) "clave guardada" else "falta la clave") { Caja {
            Fila("Clave de Gemini", "›", if (Gemini.clave(ctx).isNotBlank()) "guardada" else "falta: sin ella no leo capturas") { claves = !claves }
            Fila("Clave de Poe (respaldo)", "›", if (Poe.clave(ctx).isNotBlank()) "guardada" else "opcional", linea = claves) { claves = !claves }
            if (claves) {
                OutlinedTextField(gemini, { gemini = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Clave de Gemini") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(poe, { poe = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Clave de Poe") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation())
                BotonFuerte("Guardar las claves") { Gemini.guardarClave(ctx, gemini); Poe.guardarClave(ctx, poe); claves = false; avisar("Claves guardadas") }
            }
        } }
        Caja {
            Etiqueta("La app")
            Fila("Mis vacaciones ${runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""}", "",
                "se actualiza sola: al abrir, si hay una nueva te ofrece Actualizar", linea = false)
            BotonSuave("⬇️ Buscar actualización") { PedidoActualizacion.pedido++ }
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

/** 🧪 El simulador: una página web aparte. Se lleva de dónde salen, el auto y el cambio; no toca ningún viaje de la app. */
@Composable
private fun SeccionSimulador(datos: Datos, avisar: (String) -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    Caja {
        Etiqueta("¿Y si vamos a otro lado?")
        Text("Probá cuánto sale cualquier viaje. No toca tu viaje ni tu plata.", fontSize = 14.sp, color = k.texto)
        BotonEscena("🌎 Abrir el simulador", TINTA, androidx.compose.ui.graphics.Color.White) {
            val v = com.miplata.kotlin.nucleo.Vacaciones.desde(datos.crudo)
            val tema = when (Pantalla.modo) { ModoPantalla.CLARO -> "claro"; ModoPantalla.OSCURO -> "oscuro"; ModoPantalla.AUTO -> "" }
            val link = com.miplata.kotlin.nucleo.SimuladorWeb.link(v, com.miplata.kotlin.ui.cotizacionesGuardadas(ctx), tema)
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { avisar("No pude abrir el navegador") }
        }
    }
}

/** 🧳 Mis viajes: cambiar de viaje, armar otro, copiar para comparar, pasar precios con Gemini y borrar. */
@Composable
private fun SeccionMisViajes(datos: Datos, avisar: (String) -> Unit, alIrAlViaje: () -> Unit) {
    val k = LocalColores.current
    val v = remember(datos.crudo, datos.vuelta) { com.miplata.kotlin.nucleo.Vacaciones.desde(datos.crudo) }
    val otros = remember(datos.crudo, datos.vuelta) { com.miplata.kotlin.nucleo.Vacaciones.otros(datos.crudo) }
    var gemini by remember { mutableStateOf<Boolean?>(null) }   // true = exportar, false = importar
    var borrando by remember { mutableStateOf(false) }
    var sacar by remember(datos.crudo, datos.vuelta) { mutableStateOf<Int?>(null) }
    val codigo = datos.sincro?.codigo ?: ""
    fun loVe(x: com.miplata.kotlin.nucleo.Vacaciones) = codigo.isNotEmpty() && x.compartido == codigo
    val quienes = datos.sincro?.conQuienes?.removePrefix("con ")?.ifBlank { null } ?: "el otro"
    fun nombre(d: String, t: Double) = (if (d.isBlank()) "Viaje nuevo" else com.miplata.kotlin.nucleo.Ruta.corto(d).substringBefore(',')) +
        if (t > 0) " · ${dinero(t)}" else ""
    fun ir(i: Int?) { datos.cambiarDeViaje(v, i); alIrAlViaje() }
    Caja {
        Etiqueta("Los viajes guardados")
        Fila("✓ " + nombre(v.destino, v.total), "", "abierto" + datosDelViaje(v, completo = false) + if (loVe(v)) " · 👫 lo ve $quienes" else "")
        otros.forEachIndexed { i, o ->
            Fila(nombre(o.destino, o.total), "›", (if (loVe(o)) "👫 lo ve $quienes" else "tocá para abrirlo") + datosDelViaje(o, completo = false),
                alQuitar = { sacar = i }) { ir(i) }
        }
        Fila("＋ Armar otro viaje", "›", colorMonto = k.verde) { ir(null) }
        if (v.destino.isNotBlank()) {
            Fila("⧉ Copiar este (para comparar)", "›") { ir(com.miplata.kotlin.nucleo.Vacaciones.COPIAR); avisar("Copia lista: cambiá lo que quieras comparar") }
            Fila("🤖 Actualizar precios con Gemini", "›", "copiás el viaje y se lo pasás a Gemini") { gemini = true }
            Fila("📥 Traer lo de Gemini", "›", "pegás lo que te devolvió") { gemini = false }
            Fila("🗑️ Borrar este viaje", "", colorMonto = k.rojo, linea = false) { borrando = true }
        }
    }
    when (gemini) {
        true -> DialogoExportarGemini(v) { gemini = null }
        false -> DialogoImportarGemini(v, alCerrar = { gemini = null }, alAplicar = { nuevo ->
            gemini = null
            datos.cambiarYRecargar { kotlinx.serialization.json.JsonObject(it + (com.miplata.kotlin.nucleo.Vacaciones.CLAVE to nuevo.aJson())) }
            avisar("✨ Precios actualizados con Gemini"); alIrAlViaje()
        })
        null -> {}
    }
    /* ✕ sacar uno que no van a hacer: muestra cuál es, y el que ve el otro no se saca */
    sacar?.let { i -> otros.getOrNull(i)?.let { o ->
        if (loVe(o)) NoSeSaca(quienes) { sacar = null }
        else AlertDialog(onDismissRequest = { sacar = null }, containerColor = k.tarjeta,
            title = { Text("¿Sacar este viaje?", fontWeight = FontWeight.Bold) },
            text = { Text(nombre(o.destino, 0.0) + datosDelViaje(o) + "\n\n" +
                (if ((listOf(v) + otros.filterIndexed { j, _ -> j != i }).any { it.destino == o.destino }) "Tenés otro viaje a este mismo lugar: ese queda.\n\n" else "") +
                "Se borra de la lista y no se puede deshacer.") },
            confirmButton = { TextButton(onClick = { sacar = null; datos.quitarViaje(i); avisar("✕ Viaje sacado") }) { Text("Sacar", color = k.rojo) } },
            dismissButton = { TextButton(onClick = { sacar = null }) { Text("No") } })
    } }
    if (borrando && loVe(v)) NoSeSaca(quienes) { borrando = false }
    else if (borrando) AlertDialog(onDismissRequest = { borrando = false }, containerColor = k.tarjeta,
        title = { Text("¿Borrar el viaje a ${com.miplata.kotlin.nucleo.Ruta.corto(v.destino)}?", fontWeight = FontWeight.Bold) },
        text = { Text(if (otros.isEmpty()) "Queda la hoja en blanco para armar otro." else "Se abre el siguiente viaje que tenés guardado.") },
        confirmButton = { TextButton(onClick = { borrando = false; datos.borrarViaje(); avisar("Viaje borrado") }) { Text("Borrar", color = k.rojo) } },
        dismissButton = { TextButton(onClick = { borrando = false }) { Text("No") } })
}

/** El viaje que ve el otro no se borra sin querer. */
@Composable
private fun NoSeSaca(quienes: String, alCerrar: () -> Unit) {
    val k = LocalColores.current
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("Este viaje lo está viendo $quienes", fontWeight = FontWeight.Bold) },
        text = { Text("Primero abrí el viaje que sí van a hacer y tocá \"Que vea este viaje\". Después podés sacar este.") },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Entendido") } })
}
