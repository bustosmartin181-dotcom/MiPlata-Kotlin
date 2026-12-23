package com.miplata.kotlin.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.*

/* 🤝 "Le debo a Mariela": lo que pagó con su tarjeta en el viaje (llega solo de Mis vacaciones).
   Tocando un renglón se corrige el monto o la fecha; "Ya se lo devolví" lo deja pagado en Pagar al cobrar. */

@Composable
fun TarjetaLeDebo(S: Estado, alDevolver: (String?, Double) -> Unit, alCorregir: (String, Double, String) -> Unit, alQuitar: (String) -> Unit) {
    val k = LocalColores.current
    val l = LeDebo.pendientes(S.crudo)
    if (l.isEmpty()) return
    val total = l.sumOf { it.monto }
    var devolviendo by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<DeudaMia?>(null) }
    val yaEntro = S.items.any { !it.p && LeDebo.idsDelItem(it.extra).isNotEmpty() }
    Tarjeta {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Titulo("🤝 Le debo a Mariela")
                Subtitulo("Lo que pagó con su tarjeta en el viaje")
            }
            Text(dinero(total), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = k.naranja)
        }
        l.forEach { d ->
            Row(Modifier.fillMaxWidth().clickable { editando = d }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.n.ifBlank { "Gasto del viaje" }, color = k.texto, fontSize = 15.sp)
                    Text("devolver el ${Fechas.diaYMes(d.vence)} · tocá para corregir", color = k.suave, fontSize = 12.sp)
                }
                Text(if (d.monto > 0) dinero(d.monto) else "falta el monto", color = k.texto, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(if (yaEntro) "Ya está descontado en Pagar al cobrar, como un gasto más del mes."
            else "Vence después de este período: entra solo en Pagar al cobrar cuando empieces el próximo.", fontSize = 12.sp, color = k.suave)
        Button(onClick = { devolviendo = true }, Modifier.fillMaxWidth(), enabled = total > 0) { Text("✓ Ya se lo devolví") }
    }
    if (devolviendo) DialogoConQuePagaste("lo de Mariela", total, alCerrar = { devolviendo = false }) { medio, monto ->
        devolviendo = false; alDevolver(medio, monto) }
    editando?.let { d ->
        var monto by remember(d.id) { mutableStateOf(if (d.monto > 0) textoMonto(d.monto) else "") }
        var vence by remember(d.id) { mutableStateOf(d.vence) }
        AlertDialog(onDismissRequest = { editando = null },
            title = { Text(d.n.ifBlank { "Gasto del viaje" }) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Cuando llegue el resumen, poné lo que vino de verdad.", fontSize = 13.sp, color = k.suave)
                CampoMonto(monto, { monto = it }, "Cuánto le debo")
                CampoFecha("Devolver el", vence, { vence = it })
            } },
            confirmButton = { TextButton(enabled = aNumero(monto) > 0, onClick = { alCorregir(d.id, aNumero(monto), vence); editando = null }) { Text("Guardar") } },
            dismissButton = { Row {
                TextButton(onClick = { alQuitar(d.id); editando = null }) { Text("Quitar", color = k.rojo) }
                TextButton(onClick = { editando = null }) { Text("Cancelar") }
            } })
    }
}
