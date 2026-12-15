package com.miplata.kotlin.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.widget.Burbuja

/** Prende y apaga el botón flotante 💱. La primera vez lleva a la pantalla de Android para dar el permiso. */
@Composable
internal fun InterruptorBurbuja() {
    val ctx = LocalContext.current
    val k = LocalColores.current
    var aviso by remember { mutableStateOf<String?>(null) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Burbuja.permitida(ctx)) { aviso = null; Burbuja.poner(ctx, true) }
        else aviso = "Sin el permiso \"Mostrar sobre otras apps\" no puedo mostrar el botón."
    }
    Column {
        Interruptor("💱 Botón flotante ¿Cuánto me sale?", Burbuja.prendida(ctx), { on ->
            aviso = null
            if (!on || Burbuja.permitida(ctx)) Burbuja.poner(ctx, on)
            else runCatching { pedir.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }
                .onFailure { aviso = "Dale el permiso a mano: Ajustes del teléfono → Aplicaciones → Mis cosas → Aparecer encima." }
        }, "Queda encima de cualquier app (Airbnb, Booking…). Lo tocás, ves el precio en pesos y seguís donde estabas")
        aviso?.let { Text(it, fontSize = 12.sp, color = k.naranja) }
    }
}

/** Al abrir la app: como el botón viene prendido, la primera vez se explica y se pide el permiso de Android.
    Una sola vez: si decís "Ahora no", no vuelve a molestar (se puede prender después en Ajustes → Botón flotante). */
@Composable
internal fun PedirPermisoBurbuja() {
    val ctx = LocalContext.current
    var mostrar by remember { mutableStateOf(Burbuja.faltaPedirPermiso(ctx)) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Burbuja.permitida(ctx)) Burbuja.poner(ctx, true)
    }
    if (!mostrar) return
    AlertDialog(onDismissRequest = { Burbuja.marcarPermisoPedido(ctx); mostrar = false },
        title = { Text("💱 Botón flotante ¿Cuánto me sale?") },
        text = { Text("Es el botoncito que queda encima de Airbnb, Booking o cualquier app: lo tocás y ves el precio en pesos.\n\n" +
            "Para mostrarlo, Android pide un permiso que solo podés dar vos: en la pantalla que se abre, buscá Mis cosas y prendé \"Mostrar sobre otras apps\". Después volvé atrás.") },
        confirmButton = { TextButton(onClick = {
            Burbuja.marcarPermisoPedido(ctx); mostrar = false
            runCatching { pedir.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }
        }) { Text("Dar permiso") } },
        dismissButton = { TextButton(onClick = { Burbuja.marcarPermisoPedido(ctx); mostrar = false }) { Text("Ahora no") } })
}
