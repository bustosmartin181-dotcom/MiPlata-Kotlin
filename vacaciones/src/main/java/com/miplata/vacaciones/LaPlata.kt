package com.miplata.vacaciones

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.Interruptor
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.textoMonto

/* 💰 La plata del viaje: el fondo (quién pone cuánto) contra lo que sale el viaje.
   Vive solo en Mis vacaciones: el aguinaldo de tu pareja o un ahorro de la casa se suman acá, sin tocar tus cuentas de Mi plata. */

@Composable
fun PlataDelViaje(v: Vacaciones, fondo: Fondo, aguinaldo: Double?, alCambiar: (Fondo) -> Unit) {
    val k = LocalColores.current
    val hoy = Fechas.hoy()
    val hayMiPlata = aguinaldo != null
    var editando by remember { mutableStateOf<Int?>(null) }   // índice del aporte; -1 = uno nuevo
    val sobra = fondo.total - v.total
    val forma = RoundedCornerShape(22.dp)

    Column(Modifier.fillMaxWidth().clip(forma).background(k.tarjeta).border(1.dp, k.linea, forma).padding(16.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("FONDO DEL VIAJE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = k.suave, letterSpacing = 0.8.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(dinero(fondo.total), fontSize = 30.sp, fontWeight = FontWeight.Black, color = k.texto)
            Text("  entre todos", fontSize = 13.sp, color = k.suave, modifier = Modifier.padding(bottom = 5.dp))
        }
        if (v.total > 0) {
            /* la barra: cuánto del viaje ya está cubierto */
            val parte = (fondo.total / v.total).coerceIn(0.0, 1.0).toFloat()
            LinearProgressIndicator(progress = { parte }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
                color = if (sobra >= 0) k.bien else k.naranja, trackColor = k.linea)
            Text(if (sobra >= 0) "El viaje sale ${dinero(v.total)} · te sobran ${dinero(sobra)} ✓" else "El viaje sale ${dinero(v.total)} · faltan ${dinero(-sobra)}",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (sobra >= 0) k.bien else k.texto)
        }

        Text("QUIÉN PONE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = k.suave, letterSpacing = 0.8.sp, modifier = Modifier.padding(top = 6.dp))
        fondo.aportes.forEachIndexed { i, a ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(k.fondo).clickable { editando = i }
                .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (a.deMiPlata) "🙋" else "💛", fontSize = 20.sp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(a.n.ifBlank { "Aporte" }, fontWeight = FontWeight.SemiBold, color = k.texto, fontSize = 15.sp)
                    Text(when {
                        a.deMiPlata && !hayMiPlata -> "lo leo de Mi plata (no la encontré: cargalo a mano)"
                        a.deMiPlata && a.monto <= 0 -> "lo leo de Mi plata: todavía no cargaste el aguinaldo"
                        a.deMiPlata -> "lo leo de Mi plata · se actualiza solo"
                        else -> "cargado a mano · tocá para cambiarlo"
                    }, fontSize = 12.sp, color = k.suave)
                }
                Text(if (a.monto > 0) dinero(a.monto) else "—", fontWeight = FontWeight.Bold, color = k.texto, fontSize = 16.sp)
            }
        }
        OutlinedButton(onClick = { editando = -1 }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Text("＋ Sumar otro aporte", fontWeight = FontWeight.SemiBold)
        }

        if (v.total > 0 && sobra < 0) {
            val juntar = v.cuantoJuntar(hoy, -sobra)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(k.naranja.copy(alpha = 0.12f)).padding(12.dp)) {
                Text("Faltan ${dinero(-sobra)}", fontWeight = FontWeight.Bold, color = k.texto)
                Text(if (juntar != null) {
                    val (cada, n, monto) = juntar
                    val unidad = if (cada == "por mes") (if (n > 1) "meses" else "mes") else (if (n > 1) "semanas" else "semana")
                    "Juntando ${dinero(monto)} $cada llegan para el ${Fechas.diaYMes(v.fechaIda)} ($n $unidad)."
                } else "Poné la fecha de salida (tocando la tarjeta del viaje) y te digo cuánto juntar.", fontSize = 13.sp, color = k.texto)
            }
        }
        Text("Esta plata vive solo en Mis vacaciones: en Mi plata tus cuentas quedan como están.", fontSize = 12.sp, color = k.suave)
    }

    editando?.let { i ->
        val actual = fondo.aportes.getOrNull(i)
        DialogoAporte(actual, aguinaldo, alCerrar = { editando = null },
            alGuardar = { a -> alCambiar(Fondo(if (actual == null) fondo.aportes + a else fondo.aportes.mapIndexed { j, x -> if (j == i) a else x })); editando = null },
            alBorrar = if (actual == null) null else ({ alCambiar(Fondo(fondo.aportes.filterIndexed { j, _ -> j != i })); editando = null }))
    }
}

@Composable
private fun DialogoAporte(actual: Aporte?, aguinaldo: Double?, alCerrar: () -> Unit, alGuardar: (Aporte) -> Unit, alBorrar: (() -> Unit)?) {
    val k = LocalColores.current
    var nombre by remember { mutableStateOf(actual?.n ?: "") }
    var monto by remember { mutableStateOf(textoMonto(actual?.monto ?: 0.0)) }
    var deMiPlata by remember { mutableStateOf(actual?.deMiPlata == true) }
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text(if (actual == null) "Sumar un aporte" else "Cambiar el aporte", fontWeight = FontWeight.Bold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("¿De quién o de qué?") },
                placeholder = { Text("Ej: Aguinaldo de mi pareja") }, singleLine = true)
            Interruptor("Leerlo de Mi plata", deMiPlata, { deMiPlata = it }, "Usa el aguinaldo que cargaste en Mi plata y se actualiza solo")
            if (deMiPlata && aguinaldo == null) Text("No encontré Mi plata en este teléfono (o es una versión vieja). Actualizala y abrí Mis vacaciones de nuevo.",
                fontSize = 12.sp, color = k.naranja)
            if (!deMiPlata) CampoMonto(monto, { monto = it }, "¿Cuánto pone?")
        } },
        confirmButton = { Button(onClick = { alGuardar(Aporte(nombre.trim().ifBlank { "Aporte" }, if (deMiPlata) aguinaldo ?: actual?.monto ?: 0.0 else aNumero(monto), deMiPlata)) }) { Text("Guardar") } },
        dismissButton = { Row {
            if (alBorrar != null) TextButton(onClick = alBorrar) { Text("Quitar", color = k.rojo) }
            TextButton(onClick = alCerrar) { Text("Cancelar") }
        } })
}
