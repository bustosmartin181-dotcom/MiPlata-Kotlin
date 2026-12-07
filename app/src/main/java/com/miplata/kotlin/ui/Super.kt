package com.miplata.kotlin.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.datos.NubeSuper
import com.miplata.kotlin.nucleo.Super
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* 🛒 La lista del súper se mudó a una app aparte: "Súper de casa" (página web instalable, la misma para Martín y Mariela).
   Allá están la lista, la Caja del súper (los $400.000 de los dos), el escaneo del ticket y Mis precios.
   Mi plata ya no descuenta las compras del súper: la Mercadería queda solo como tu gasto fijo del mes.
   Acá queda un botón que sube tus productos y precios guardados (una sola vez alcanza) y abre la app. */

@Composable
fun HojaSuper(almacen: Almacen, alCerrar: () -> Unit, @Suppress("UNUSED_PARAMETER") alAnotarGasto: (Double) -> Unit, alCompartir: (String) -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var s by remember { mutableStateOf(Super.desde(almacen.crudo)) }
    var subiendo by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf("") }
    val conPrecios = s.vivos.count { s.preciosDe(it.id).isNotEmpty() }

    fun abrir(codigo: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("${NubeSuper.PAGINA}#$codigo")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { mensaje = "No pude abrir el navegador. El link es:\n${NubeSuper.PAGINA}#$codigo" }
    }

    Hoja(alCerrar, "🛒 Súper de casa") {
        Tarjeta(color = k.verdeClaro) {
            Text("La lista del súper ahora es una app aparte", fontWeight = FontWeight.Bold, color = k.texto)
            Text("\"Súper de casa\" la usan vos y Mariela desde el mismo link: la lista, la Caja del súper con la plata de los dos, " +
                "escanear el ticket, Mis precios, ¿Me alcanza? y cuánto pone cada uno.", fontSize = 13.sp, color = k.suave)
            Text("Las compras del súper ya no se descuentan de Mi plata: salen de la caja del súper.", fontSize = 13.sp, color = k.suave)
        }
        Text("Tenés ${s.vivos.size} productos" + (if (conPrecios > 0) " y $conPrecios con precios guardados" else "") + " en el teléfono. " +
            "Con el botón se pasan a la app nueva (no se pierde nada de lo que ya anotó Mariela).", fontSize = 14.sp, color = k.texto)
        Button(onClick = {
            if (subiendo) return@Button
            subiendo = true; mensaje = ""
            alcance.launch {
                val r = runCatching { withContext(Dispatchers.IO) { NubeSuper.mudar(s) } }
                subiendo = false
                r.onSuccess { nueva -> s = nueva; almacen.guardarSuper(nueva); mensaje = "✓ Listo, ya está todo en Súper de casa"; abrir(nueva.codigo) }
                    .onFailure { mensaje = "Sin internet: probá de nuevo cuando haya señal" }
            }
        }, Modifier.fillMaxWidth(), enabled = !subiendo) {
            if (subiendo) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text("Pasando tus datos…") }
            else Text("Pasar mis datos y abrir Súper de casa")
        }
        if (s.codigo.isNotBlank()) {
            OutlinedButton(onClick = { abrir(s.codigo) }, Modifier.fillMaxWidth()) { Text("Solo abrir Súper de casa") }
            OutlinedButton(onClick = {
                alCompartir("🛒 Súper de casa: la lista, la caja del súper y los precios, para los dos.\n" +
                    "Abrí el link y en Chrome tocá ⋮ → \"Agregar a pantalla principal\" para tenerla como app:\n${NubeSuper.PAGINA}#${s.codigo}")
            }, Modifier.fillMaxWidth()) { Text("Mandarle el link a Mariela") }
        }
        if (mensaje.isNotBlank()) Text(mensaje, fontSize = 13.sp, color = k.suave)
        Text("Para tenerla como app: al abrirse en Chrome tocá ⋮ → \"Agregar a pantalla principal\".", fontSize = 12.sp, color = k.suave)
    }
}
