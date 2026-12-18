package com.miplata.vacaciones

import android.content.Context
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

/* ⚙️ 7 · Ajustes: cómo se ve la app (Claro, Oscuro o Auto), viajar de a dos, la conexión con Mi plata, las claves de la IA y la versión. */

/** El modo de pantalla elegido, guardado en el teléfono. */
object Pantalla {
    var modo by mutableStateOf(ModoPantalla.AUTO)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    fun cargar(ctx: Context) { modo = runCatching { ModoPantalla.valueOf(prefs(ctx).getString("pantalla", null) ?: "AUTO") }.getOrDefault(ModoPantalla.AUTO) }
    fun cambiar(ctx: Context, m: ModoPantalla) { modo = m; prefs(ctx).edit().putString("pantalla", m.name).apply() }
}

@Composable
fun PantallaAjustes(datos: Datos, aguinaldo: Double?, avisar: (String) -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var gemini by remember { mutableStateOf(Gemini.clave(ctx)) }
    var poe by remember { mutableStateOf(Poe.clave(ctx)) }
    var claves by remember { mutableStateOf(false) }
    var traer by remember { mutableStateOf(false) }
    val hayMiPlata = aguinaldo != null

    Cabecera("Ajustes")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caja {
            Etiqueta("🎨 Pantalla")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ModoPantalla.entries.forEach { m ->
                    Opcion(m.icono, m.nombre, null, Pantalla.modo == m, Modifier.weight(1f)) { Pantalla.cambiar(ctx, m) }
                }
            }
            Text("Auto cambia solo cuando el teléfono pasa a modo oscuro.", fontSize = 12.5.sp, color = k.suave)
        }
        /* 👫 compartir el viaje con quien viaja con vos */
        SeccionDeADos(datos, avisar)
        Caja {
            Etiqueta("🔗 Mi plata")
            Fila(if (hayMiPlata) "Conectada" else "No la encontré", if (hayMiPlata) "✓" else "!",
                if (hayMiPlata) "lee tu aguinaldo: ${dinero(aguinaldo ?: 0.0)}" else "Actualizá Mi plata y abrí Mis vacaciones de nuevo",
                colorMonto = if (hayMiPlata) k.bien else k.naranja)
            Fila("Traer de nuevo mis viajes", "›", "los de Mis cosas reemplazan a los de acá", linea = PuenteMiPlata.instalada(ctx)) { if (hayMiPlata) traer = true }
            if (PuenteMiPlata.instalada(ctx)) Fila("Abrir Mis cosas", "↗", linea = false) { PuenteMiPlata.abrir(ctx) }
        }
        Caja {
            Etiqueta("✨ Inteligencia artificial")
            Fila("Clave de Gemini", "›", if (Gemini.clave(ctx).isNotBlank()) "guardada" else "falta: sin ella no leo capturas") { claves = !claves }
            Fila("Clave de Poe (respaldo)", "›", if (Poe.clave(ctx).isNotBlank()) "guardada" else "opcional", linea = claves) { claves = !claves }
            if (claves) {
                OutlinedTextField(gemini, { gemini = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Clave de Gemini") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(poe, { poe = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Clave de Poe") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation())
                BotonFuerte("Guardar las claves") { Gemini.guardarClave(ctx, gemini); Poe.guardarClave(ctx, poe); claves = false; avisar("Claves guardadas") }
            }
        }
        Caja {
            Etiqueta("ℹ️ Acerca de")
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
