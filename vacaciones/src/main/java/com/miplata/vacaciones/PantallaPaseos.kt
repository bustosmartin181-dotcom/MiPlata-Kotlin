package com.miplata.vacaciones

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Paseos
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero

/** 🎡 Un itinerario para seguir o no: qué visitar cada día, cuánto sale y el camino en Google Maps. No suma en los gastos. Se ve sin internet. */
@Composable
fun PantallaPaseos(v: Vacaciones, alVolver: () -> Unit) {
    val k = LocalColores.current
    val dias = Paseos.itinerario(v.destino, v.dias)
    val otros = Paseos.siSobraTiempo(v.destino, v.dias)
    val total = dias.sumOf { it.paraDos }
    /** "CLP 12.000 (🇦🇷 $ 19.800)" */
    fun plata(clp: Int) = "CLP ${Paseos.miles(clp)}" + (if (v.moneda == "CLP" && v.cambio > 0) " (${arTxt(clp * v.cambio)})" else "")
    fun fecha(dia: Int) = runCatching { java.time.LocalDate.parse(v.fechaIda).plusDays(dia - 1L) }.getOrNull()
    Cabecera("Paseos", "ideas para cada día, nada es obligatorio", alVolver)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caja {
            Text("Hacer todo sale ${plata(total)} para los dos", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
            Text("Son entradas, tren y estacionamiento, sin comida ni nafta. No está sumado en los gastos del viaje: sale de lo que tienen para salidas.", fontSize = 13.sp, color = k.suave)
            Text("Tocá un lugar para ver el camino" + (if (v.alojDir.isNotBlank()) " desde ${v.alojDir}." else ". Si cargás la dirección en Alojamiento, sale desde ahí."), fontSize = 13.sp, color = k.suave)
        }
        dias.forEach { d ->
            val f = fecha(d.dia)
            Caja {
                Etiqueta(if (f != null) "${DIAS[f.dayOfWeek.value - 1]} ${Fechas.diaYMes(f.toString())}" else "Día ${d.dia}")
                Text(d.titulo, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
                Text(d.consejo, fontSize = 13.sp, color = k.suave)
                d.paseos.forEachIndexed { i, p -> FilaPaseo(p, v, lunes = f?.dayOfWeek?.value == 1, linea = i < d.paseos.lastIndex) }
                Text(if (d.paraDos == 0) "Todo gratis" else "Para los dos: ${plata(d.paraDos)}" + (if (d.aparte > 0) ". Incluye ${d.aparteDe}." else ""),
                    fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (d.paraDos == 0) k.bien else k.texto)
            }
        }
        if (otros.isNotEmpty()) Caja {
            Etiqueta("Si les sobra tiempo")
            otros.forEachIndexed { i, p -> FilaPaseo(p, v, lunes = false, linea = i < otros.lastIndex) }
        }
        Text("Precios por persona y horarios publicados, averiguados el ${Fechas.diaYMes(Paseos.FECHA)}. Pueden cambiar: confirmá antes de ir.", fontSize = 12.5.sp, color = k.suave)
        BotonFuerte("✓ Listo", alTocar = alVolver)
    }
}

private val DIAS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")

@Composable
private fun FilaPaseo(p: Paseos.Paseo, v: Vacaciones, lunes: Boolean, linea: Boolean) {
    val k = LocalColores.current
    val abrir = LocalUriHandler.current
    Row(Modifier.fillMaxWidth().clickable { runCatching { abrir.openUri(Paseos.camino(p, v.alojDir, v.destino)) } }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(p.icono, fontSize = 24.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(p.nombre, Modifier.weight(1f), fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(p.precio, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (p.gratis) k.bien else k.texto)
                    if (p.clp > 0) enAr(p.clp.toDouble(), "CLP")?.let { Text(it, fontSize = 12.sp, color = k.suave) }
                }
            }
            Text("🕐 ${p.horario}", fontSize = 13.sp, color = k.texto, lineHeight = 17.sp)
            Text(p.detalle, fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
            if (lunes && p.detalle.contains("Lunes cerrado")) Text("⚠️ Ese día es lunes: está cerrado.", fontSize = 12.5.sp, color = k.naranja)
        }
        Text(" ›", fontSize = 22.sp, color = k.suave)
    }
    if (linea) androidx.compose.material3.HorizontalDivider(color = k.linea)
}
