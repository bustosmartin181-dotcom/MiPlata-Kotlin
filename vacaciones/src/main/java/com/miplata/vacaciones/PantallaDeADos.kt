package com.miplata.vacaciones

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.ViajeCompartido
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import kotlinx.coroutines.launch

/* 👫 Ajustes → Viajar de a dos (maqueta aprobada: vacaciones/compartir/maqueta-viajar-de-a-dos.png).
   Uno toca "Compartir mi viaje" y le manda el código al otro; el otro toca "Tengo un código" y lo escribe. Listo, quedan unidos. */

@Composable
fun SeccionDeADos(datos: Datos, avisar: (String) -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val s = remember { Sincro.de(ctx, datos) }
    var pidiendo by remember { mutableStateOf<Boolean?>(null) }   // true = compartir, false = tengo un código
    var dejar by remember { mutableStateOf(false) }
    var esperando by remember { mutableStateOf(false) }

    if (!s.activo) {
        Caja {
            Etiqueta("👫 Viajar de a dos")
            Text("Compartí la Lista para salir y lo que van gastando con quien viaja con vos: los dos ven lo mismo y cualquiera anota. " +
                "Sin señal se anota igual, y se manda solo cuando vuelve.", fontSize = 13.5.sp, color = k.texto, lineHeight = 19.sp)
            if (!s.configurado) Text("Falta un paso para que ande: conectar la app con Firebase.", fontSize = 12.5.sp, color = k.naranja)
            BotonFuerte("Compartir mi viaje", habilitado = s.configurado && !esperando, cargando = esperando && pidiendo == true) { pidiendo = true }
            BotonSuave("Tengo un código", habilitado = s.configurado && !esperando, cargando = esperando && pidiendo == false) { pidiendo = false }
        }
    } else {
        val v = s.viaje ?: Vacaciones()
        /* 🌅 arriba, el viaje compartido */
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).atardecer().padding(16.dp)) {
            Text("VIAJAR DE A DOS", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text(Ruta.corto(v.destino).substringBefore(',').ifBlank { "Tu viaje" }, color = Color.White, fontSize = 24.sp,
                fontWeight = FontWeight.Black, modifier = Modifier.padding(vertical = 4.dp))
            Text(if (s.esElAbierto) "Compartido: la lista para salir y lo que van gastando"
                else if (s.viaje != null) "Compartido solo este. El viaje que tenés abierto lo ves solo vos."
                else "El viaje que compartías no está más en este teléfono.", color = Color.White, fontSize = 14.sp)
        }
        CartelCompartido(s)
        if (s.armaElPlan) Text("¿Tiene que ver otro viaje? Abrilo desde Mis viajes y, en Mi viaje, tocá \"Que vea este viaje\". El link sigue siendo el mismo.",
            fontSize = 12.5.sp, color = k.suave, lineHeight = 17.sp)
        Caja {
            Etiqueta("Código del viaje")
            Text(ViajeCompartido.mostrarCodigo(s.codigo), fontSize = 36.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp,
                color = k.texto, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text("Mandale el link: lo abre en el navegador, sin instalar nada, y ya puede tildar la lista y anotar gastos.", fontSize = 12.5.sp, color = k.suave,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            BotonWhatsApp("📤 Mandar el link por WhatsApp") {
                val texto = "🏖️ Nuestro viaje: tocá el link para ver la lista para salir y anotar lo que gastamos (no hay que instalar nada)\n" +
                    WEB_VIAJE + "#" + s.codigo + "\n\n(Si tenés Mis vacaciones: Ajustes → Viajar de a dos → Tengo un código: " +
                    ViajeCompartido.mostrarCodigo(s.codigo) + ")"
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
                runCatching { ctx.startActivity(Intent(i).setPackage("com.whatsapp")) }
                    .onFailure { runCatching { ctx.startActivity(Intent.createChooser(i, "Mandar el código")) } }
            }
        }
        Caja {
            Etiqueta("Quiénes viajan")
            val gente = (s.gente + s.yo).filter { it.isNotBlank() }.distinctBy { it.trim().lowercase() }
            gente.forEachIndexed { i, n ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Carita(n, gente, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(n, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = k.texto)
                        if (n.equals(s.yo, true)) Text("este teléfono", fontSize = 12.5.sp, color = k.suave)
                    }
                    Text("✓", color = k.bien, fontWeight = FontWeight.ExtraBold)
                }
                if (i < gente.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(k.linea))
            }
            if (gente.size < 2) Text("Todavía no se sumó nadie: mandale el código.", fontSize = 12.5.sp, color = k.suave)
            Text(if (s.armaElPlan) "📋 El plan del viaje lo armás vos; al otro teléfono le llega solo."
                else "📋 El plan del viaje lo arma quien lo compartió; a vos te llega solo.", fontSize = 12.5.sp, color = k.suave, lineHeight = 17.sp)
            Text("🔒 Las fotos de documentos no se comparten: quedan solo en cada teléfono.", fontSize = 12.5.sp, color = k.suave, lineHeight = 17.sp)
        }
        Caja(alTocar = { dejar = true }) {
            Text("Dejar de compartir", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = k.rojo)
            Text("Lo que ya anotaron queda en este teléfono.", fontSize = 12.5.sp, color = k.suave)
        }
    }

    pidiendo?.let { compartir ->
        if (!esperando) DialogoSumarse(compartir, s.yo, alCerrar = { pidiendo = null }) { nombre, codigo ->
            esperando = true
            alcance.launch {
                val error = if (compartir) s.crear(nombre) else s.unirse(codigo, nombre)
                esperando = false
                pidiendo = null
                if (error != null) avisar(error)
                else avisar(if (compartir) "👫 Listo: mandale el link" else "👫 Listo: ya están viajando de a dos")
            }
        }
    }
    if (dejar) AlertDialog(onDismissRequest = { dejar = false }, containerColor = k.tarjeta,
        title = { Text("¿Dejar de compartir?", fontWeight = FontWeight.Bold) },
        text = { Text("Este teléfono deja de recibir y mandar cambios. Lo que ya anotaron queda acá. Para volver a compartir, hace falta un código de nuevo.") },
        confirmButton = { TextButton(onClick = { s.dejar(); dejar = false; avisar("Dejaste de compartir el viaje") }) { Text("Dejar", color = k.rojo) } },
        dismissButton = { TextButton(onClick = { dejar = false }) { Text("No") } })
}

/** Antes de cambiar qué viaje ve el otro: muestra cuál es, con fecha y total, para no elegir a ciegas. */
@Composable
fun DialogoCompartirEste(v: Vacaciones, elDeAntes: String, conQuien: String, alCerrar: () -> Unit, alListo: () -> Unit) {
    val k = LocalColores.current
    val quien = conQuien.ifBlank { "El otro" }
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("¿Que $quien vea este viaje?", fontWeight = FontWeight.Bold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Ruta.corto(v.destino).substringBefore(',') + datosDelViaje(v), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = k.texto)
            Text("Deja de ver $elDeAntes y pasa a ver este, con sus gastos y su plata. Sigue con el mismo link: no hay que mandarle nada. $elDeAntes queda guardado en Mis viajes.",
                fontSize = 13.5.sp, color = k.suave, lineHeight = 18.sp)
        } },
        confirmButton = { TextButton(onClick = alListo) { Text("Sí, que vea este", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("No") } })
}

/** " · 4/1 al 9/1 · $972.364": para distinguir dos viajes al mismo lugar. */
fun datosDelViaje(v: Vacaciones, completo: Boolean = true): String =
    (if (v.fechaIda.length == 10) " · ${com.miplata.kotlin.nucleo.Fechas.diaYMes(v.fechaIda)}" + (if (v.fechaVuelta.length == 10) " al ${com.miplata.kotlin.nucleo.Fechas.diaYMes(v.fechaVuelta)}" else "") else " · sin fecha") +
        (if (completo && v.total > 0) " · ${com.miplata.kotlin.ui.dinero(v.total)}" else "") +
        (if (completo && v.nombreAloj.isNotBlank()) "\n🏡 ${com.miplata.kotlin.nucleo.LinkAlojamiento.partes(v.nombreAloj).first.ifBlank { v.nombreAloj }}" else "")

/** La ventanita para empezar: el nombre (y el código, si se suma a un viaje del otro). */
@Composable
private fun DialogoSumarse(compartir: Boolean, nombreAntes: String, alCerrar: () -> Unit, alListo: (String, String) -> Unit) {
    val k = LocalColores.current
    var nombre by remember { mutableStateOf(nombreAntes) }
    var codigo by remember { mutableStateOf("") }
    val codigoOk = compartir || ViajeCompartido.normalizarCodigo(codigo).isNotEmpty()
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text(if (compartir) "👫 Compartir mi viaje" else "👫 Sumarme a un viaje", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (compartir) "Se arma un código para mandarle a quien viaja con vos. Hace falta señal solo para empezar."
                    else "Escribí el código que te mandaron. Lo de este teléfono (lista y gastos) se reemplaza por lo del viaje compartido.",
                    fontSize = 13.5.sp, color = k.suave, lineHeight = 18.sp)
                OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("¿Cómo te llamás?") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                if (!compartir) OutlinedTextField(codigo, { codigo = it.uppercase().take(8) }, Modifier.fillMaxWidth(),
                    label = { Text("Código (ej: K7Q-4M2)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
            }
        },
        confirmButton = { TextButton(onClick = { alListo(nombre.trim(), codigo) }, enabled = nombre.isNotBlank() && codigoOk) {
            Text(if (compartir) "Compartir" else "Sumarme", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}
