package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.*

/* ---------- Metas (en Plan) ---------- */
@Composable
fun TarjetaMetas(S: Estado, alAbrir: (Meta?) -> Unit) {
    val k = LocalColores.current
    val metas = S.metas.filter { it.n.isNotBlank() || it.t > 0 }
    val pleg = rememberPlegado("metas")
    Tarjeta {
        CabeceraPlegable(pleg) { Titulo("Metas de ahorro"); Spacer(Modifier.weight(1f)) }
        if (!pleg.abierto) {
            Text(if (metas.isEmpty()) "Sin metas" else "${metas.size} meta${if (metas.size > 1) "s" else ""} · juntado ${dinero(metas.sumOf { Nucleo.juntadoEnMeta(S, it) })}",
                color = k.suave, fontWeight = FontWeight.SemiBold)
            return@Tarjeta
        }
        if (metas.isEmpty()) Subtitulo("Juntá para algo: vacaciones, un arreglo del auto… Lo que apartás sale de tu plata disponible.")
        metas.forEach { m ->
            val juntado = Nucleo.juntadoEnMeta(S, m)
            Column(Modifier.fillMaxWidth().clickable { alAbrir(m) }.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row { Text(m.n.ifBlank { "Meta" }, Modifier.weight(1f), color = k.texto, fontWeight = FontWeight.SemiBold)
                    Text("${dinero(juntado)} de ${dinero(m.t)}", color = k.texto) }
                if (m.t > 0) LinearProgressIndicator(progress = { (juntado / m.t).coerceIn(0.0, 1.0).toFloat() }, Modifier.fillMaxWidth().height(6.dp),
                    color = k.verde, trackColor = k.linea, gapSize = 0.dp, drawStopIndicator = {})
                val sug = Nucleo.aporteMensualSugerido(S, m, Fechas.hoy())
                if (sug > 0) Text("Para llegar al ${Fechas.diaYMes(m.f)}: ${dinero(sug)} por mes", fontSize = 12.sp, color = k.suave)
            }
        }
        OutlinedButton(onClick = { alAbrir(null) }, Modifier.fillMaxWidth()) { Text("+ Nueva meta") }
    }
}

@Composable
fun HojaMeta(S: Estado, meta: Meta?, alCerrar: () -> Unit, alGuardar: (String, Double, Double, String) -> Unit,
             alAportar: (Double) -> Unit, alQuitar: () -> Unit) {
    val k = LocalColores.current
    var nombre by remember { mutableStateOf(meta?.n ?: "") }
    var objetivo by remember { mutableStateOf(textoMonto(meta?.t ?: 0.0)) }
    var previo by remember { mutableStateOf(textoMonto(meta?.g0 ?: 0.0)) }
    var fecha by remember { mutableStateOf(meta?.f ?: "") }
    var aporte by remember { mutableStateOf("") }
    var borrar by remember { mutableStateOf(false) }
    Hoja(alCerrar, if (meta == null) "Meta nueva" else "Meta") {
        if (meta != null) {
            Text("Juntaste ${dinero(Nucleo.juntadoEnMeta(S, meta))}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = k.verde)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoMonto(aporte, { aporte = it }, "Apartar hoy", Modifier.weight(1f))
                Button(onClick = { val n = aNumero(aporte); if (n > 0) alAportar(n) }) { Text("Apartar") }
            }
            HorizontalDivider(color = k.linea)
        }
        OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("¿Para qué juntás?") }, singleLine = true)
        CampoMonto(objetivo, { objetivo = it }, "¿Cuánto necesitás?")
        CampoMonto(previo, { previo = it }, "Lo que ya tenías juntado")
        CampoFecha("¿Para cuándo? (opcional)", fecha, { fecha = it })
        Button(onClick = { alGuardar(nombre.trim(), aNumero(objetivo), aNumero(previo), fecha) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Guardar") }
        if (meta != null) TextButton(onClick = { borrar = true }, Modifier.fillMaxWidth(),
            colors = ButtonDefaults.textButtonColors(contentColor = k.rojo)) { Text("Borrar meta") }
    }
    if (borrar) AlertDialog(onDismissRequest = { borrar = false }, title = { Text("¿Borrar la meta?") },
        text = { Text("Los aportes ya hechos quedan descontados de tu plata.") },
        confirmButton = { TextButton(onClick = { borrar = false; alQuitar() }) { Text("Borrar") } },
        dismissButton = { TextButton(onClick = { borrar = false }) { Text("Cancelar") } })
}
