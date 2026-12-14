package com.miplata.kotlin.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.ResumenPeriodo

/* 📊 Resumen del período que cerraste: aparece una vez al empezar el período nuevo y queda en Plan. */

private fun fechaLinda(iso: String) = runCatching { Fechas.nombreDia(Fechas.dia(iso)) + " " + Fechas.diaYMes(iso) }.getOrDefault(iso)

@Composable
private fun ContenidoResumen(r: ResumenPeriodo) {
    val k = LocalColores.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Del ${Fechas.diaYMes(r.inicio)} al ${Fechas.diaYMes(r.fin)}", color = k.suave, fontSize = 13.sp)
        Renglon("Gastaste en el día a día", pesos(r.gastado))
        r.cambio?.let { c ->
            val txt = when {
                c > 0.5 -> "▲ ${"%.0f".format(c)} % más que el período anterior"
                c < -0.5 -> "▼ ${"%.0f".format(-c)} % menos que el período anterior"
                else -> "Igual que el período anterior"
            }
            Text(txt, fontSize = 13.sp, color = if (c > 0.5) k.naranja else k.verde, fontWeight = FontWeight.SemiBold)
        }
        Renglon("Te quedó al cerrar", pesos(r.quedo), colorDer = if (r.quedo < 0) k.rojo else k.verde)
        r.ahorro?.let { Renglon("Juntaste en el fondo", pesos(it), colorDer = k.verde) }
        if (r.dias > 0) Renglon("Días sin gastar", "${r.diasSinGastos} de ${r.dias}")
        r.peorDia?.let { (d, m) -> Renglon("El día que más gastaste", "${fechaLinda(d)} · ${pesos(m)}", negrita = false) }
        if (r.categorias.isNotEmpty()) {
            HorizontalDivider(color = k.linea)
            Text("En qué se fue", fontWeight = FontWeight.SemiBold, color = k.texto)
            val total = r.gastado.takeIf { it > 0 } ?: 1.0
            r.categorias.take(5).forEach { (c, m) ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Renglon(c, "${pesos(m)} · ${"%.0f".format(m / total * 100)} %", negrita = false)
                    LinearProgressIndicator(progress = { (m / total).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(6.dp),
                        color = k.verde, trackColor = k.linea)
                }
            }
        }
    }
}

/** Ventanita que aparece sola una vez, al empezar el período nuevo. */
@Composable
fun DialogoResumenPeriodo(r: ResumenPeriodo, alCerrar: () -> Unit) {
    AlertDialog(onDismissRequest = alCerrar,
        title = { Text("📊 Así te fue el período") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { ContenidoResumen(r) } },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Listo") } })
}

/** Tarjeta en Plan para volver a verlo. */
@Composable
fun TarjetaPeriodoAnterior(r: ResumenPeriodo, alVer: () -> Unit) {
    val k = LocalColores.current
    Tarjeta(Modifier.clickable(onClick = alVer)) {
        Titulo("📊 Período anterior")
        Renglon("Gastaste", pesos(r.gastado))
        Renglon("Te quedó", pesos(r.quedo), colorDer = if (r.quedo < 0) k.rojo else k.verde)
        Text("Tocá para ver el resumen completo", fontSize = 12.sp, color = k.suave)
    }
}
