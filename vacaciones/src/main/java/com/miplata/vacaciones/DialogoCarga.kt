package com.miplata.vacaciones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.CargaViaje
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda

/** 📥 Llegaron datos del viaje en un link: muestra qué va a cargar y pregunta una sola vez. */
@Composable
fun DialogoCarga(c: CargaViaje, v: Vacaciones, alCerrar: () -> Unit, alCargar: () -> Unit) {
    val k = LocalColores.current
    val sirve = c.esPara(v)
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("📥 Datos del viaje", fontWeight = FontWeight.Bold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sirve) {
                Text("Cargo esto en tu viaje a ${Ruta.corto(v.destino).substringBefore(',')}:", fontSize = 14.sp, color = k.suave)
                listOfNotNull(
                    if (c.arranque > 0) "💰 Arrancaron con ${dinero(c.arranque)}" + (if (c.donde.isNotBlank()) " en ${c.donde}" else "") else null,
                    if (c.arranque <= 0 && c.donde.isNotBlank()) "🏦 La plata está en ${c.donde}" else null,
                    if (c.fechaIda.isNotEmpty()) "📅 Salen el ${Fechas.diaYMes(c.fechaIda)}" + (if (c.noches > 0) ", ${c.noches} noches" else "") else null,
                    if (c.dolares > 0) "💱 Compraron ${montoMoneda(c.dolares, "USD")} por ${dinero(c.pesosPagados)}" else null,
                    if (c.alojTotal > 0) "🏠 Alojamiento: ${montoMoneda(c.alojTotal, "USD")}" + (if (c.alojPagado) ", ya pagado" else "") else null,
                    if (c.alojDir.isNotBlank()) "📍 ${c.alojDir}" else null,
                    c.falta.filter { it.value > 0 }.takeIf { it.isNotEmpty() }?.let { f -> "🛒 Falta comprar: " + f.entries.joinToString(" y ") { montoMoneda(it.value, it.key) } },
                    c.contaron.filter { it.value > 0 }.takeIf { it.isNotEmpty() }?.let { m -> "👛 Tienen " + m.entries.joinToString(" y ") { montoMoneda(it.value, it.key) } },
                    if (c.porDolar > 0) "💱 Por dólar les dan ${montoMoneda(c.porDolar, v.moneda)}" else null,
                    if (c.tanqueMariela) "💳 El primer tanque, con la tarjeta de Mariela" else null,
                    if (c.hechos.isNotEmpty()) "✅ Ya está listo: ${c.hechos.joinToString(", ")}" else null,
                    if (c.prex > 0) "📱 En Prex: ${montoMoneda(c.prex, "USD")}" else null,
                ).forEach { Text(it, fontSize = 15.sp, color = k.texto) }
                Text((if (c.arranque > 0) "La cuenta de la plata empieza de nuevo con estos números; los gastos y las compras que anotaste quedan. " else "Lo demás queda como está. ") + "Si algo ya estaba cargado, no se repite.", fontSize = 12.5.sp, color = k.suave)
            } else Text(if (v.destino.isBlank()) "Estos datos son para el viaje a ${c.lugar}, y todavía no hay ningún viaje abierto."
                else "Estos datos son para el viaje a ${c.lugar}, pero el viaje abierto es a ${Ruta.corto(v.destino).substringBefore(',')}. Abrí el otro en Ajustes → Mis viajes y tocá el link de nuevo.",
                fontSize = 14.5.sp, color = k.texto)
        } },
        confirmButton = { if (sirve) Button(onClick = alCargar) { Text("Cargar todo") } else TextButton(onClick = alCerrar) { Text("Entendido") } },
        dismissButton = { if (sirve) TextButton(onClick = alCerrar) { Text("Cancelar") } })
}
