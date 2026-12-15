package com.miplata.kotlin.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.miplata.kotlin.actualizar.Actualizador
import com.miplata.kotlin.actualizar.Novedad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Pedido de "Buscar actualización" desde Ajustes (lo atiende [AvisoActualizacion]). */
internal object PedidoActualizacion { var pedido by mutableStateOf(0) }

private sealed interface Paso {
    data object Nada : Paso
    data object Buscando : Paso
    data object AlDia : Paso
    data class Hay(val n: Novedad) : Paso
    data class Bajando(val n: Novedad, val progreso: Float) : Paso
    data class Permiso(val apk: File) : Paso
    data class Error(val texto: String) : Paso
}

/**
 * Al abrir la app se fija si hay una versión nueva en GitHub y ofrece "Actualizar":
 * la baja, la revisa (misma firma) y abre el instalador de Android. Sin links ni Chrome.
 */
@Composable
internal fun AvisoActualizacion() {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var paso by remember { mutableStateOf<Paso>(Paso.Nada) }

    fun instalar(apk: File) {
        Actualizador.revisar(ctx, apk)?.let { paso = Paso.Error(it); return }
        if (!Actualizador.puedeInstalar(ctx)) { paso = Paso.Permiso(apk); return }
        paso = Paso.Nada
        runCatching { Actualizador.instalar(ctx, apk) }.onFailure { paso = Paso.Error("No pude abrir el instalador: ${it.message}") }
    }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        (paso as? Paso.Permiso)?.let { p ->
            if (Actualizador.puedeInstalar(ctx)) instalar(p.apk)
            else paso = Paso.Error("Sin ese permiso Android no deja que Mis cosas instale la versión nueva. " +
                "Podés darlo a mano: Ajustes del teléfono → Aplicaciones → Mis cosas → Instalar apps desconocidas.")
        }
    }
    fun bajar(n: Novedad) {
        paso = Paso.Bajando(n, 0f)
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Actualizador.descargar(ctx, n) { p -> paso = Paso.Bajando(n, p) } } }
            r.onSuccess { instalar(it) }
                .onFailure { paso = Paso.Error("No se pudo bajar la versión nueva (${it.message ?: "sin internet"}). Probá de nuevo en un rato.") }
        }
    }

    // Al abrir: busca en silencio (si no hay nada nuevo o no hay internet, no muestra nada).
    // Si justo es la primera vez y se está pidiendo el permiso del botón flotante, espera a la próxima apertura.
    LaunchedEffect(Unit) {
        if (com.miplata.kotlin.widget.Burbuja.faltaPedirPermiso(ctx)) return@LaunchedEffect
        withContext(Dispatchers.IO) { Actualizador.buscar(ctx) }?.let { if (paso == Paso.Nada) paso = Paso.Hay(it) }
    }
    // Desde Ajustes → "Buscar actualización": avisa también si ya está al día
    val pedido = PedidoActualizacion.pedido
    LaunchedEffect(pedido) {
        if (pedido == 0) return@LaunchedEffect
        paso = Paso.Buscando
        val n = withContext(Dispatchers.IO) { Actualizador.buscar(ctx) }
        paso = if (n != null) Paso.Hay(n) else Paso.AlDia
    }

    when (val p = paso) {
        Paso.Nada -> {}
        Paso.Buscando -> AlertDialog(onDismissRequest = { paso = Paso.Nada }, title = { Text("Buscando versión nueva…") },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { paso = Paso.Nada }) { Text("Cancelar") } })
        Paso.AlDia -> AlertDialog(onDismissRequest = { paso = Paso.Nada }, title = { Text("Estás al día ✅") },
            text = { Text("Tenés la última versión (o no hay internet para fijarse).") },
            confirmButton = { TextButton(onClick = { paso = Paso.Nada }) { Text("Listo") } })
        is Paso.Hay -> AlertDialog(onDismissRequest = { paso = Paso.Nada },
            title = { Text("🎉 Hay una versión nueva") },
            text = { Text("Mis cosas ${p.n.nombre}" + (if (p.n.bytes > 0) " (${p.n.bytes / 1_000_000} MB)" else "") +
                ".\n\nSe instala encima: no perdés nada de lo que tenés anotado.") },
            confirmButton = { Button(onClick = { bajar(p.n) }) { Text("Actualizar") } },
            dismissButton = { TextButton(onClick = { paso = Paso.Nada }) { Text("Más tarde") } })
        is Paso.Bajando -> AlertDialog(onDismissRequest = {}, title = { Text("Bajando Mis cosas ${p.n.nombre}…") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(progress = { p.progreso }, modifier = Modifier.fillMaxWidth())
                Text("${(p.progreso * 100).toInt()}%")
            } },
            confirmButton = {})
        is Paso.Permiso -> AlertDialog(onDismissRequest = { paso = Paso.Nada },
            title = { Text("Un permiso, solo la primera vez") },
            text = { Text("Para instalar la versión nueva, Android pide que le des permiso a Mis cosas.\n\n" +
                "En la pantalla que se abre, prendé \"Permitir de esta fuente\" y después tocá la flecha para volver atrás.") },
            confirmButton = { Button(onClick = {
                runCatching { pedirPermiso.launch(Actualizador.intentPermiso(ctx)) }
                    .onFailure { paso = Paso.Error("Dalo a mano: Ajustes del teléfono → Aplicaciones → Mis cosas → Instalar apps desconocidas.") }
            }) { Text("Dar permiso") } },
            dismissButton = { TextButton(onClick = { paso = Paso.Nada }) { Text("Ahora no") } })
        is Paso.Error -> AlertDialog(onDismissRequest = { paso = Paso.Nada }, title = { Text("No se pudo actualizar") },
            text = { Text(p.texto) },
            confirmButton = { TextButton(onClick = { paso = Paso.Nada }) { Text("Entendido") } })
    }
}
