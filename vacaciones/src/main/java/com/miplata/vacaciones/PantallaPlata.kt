package com.miplata.vacaciones

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.InformeViaje
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.Interruptor
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.dolaresTxt
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.textoMonto

/* 💰 5 · La plata: quién pone cuánto contra lo que sale el viaje. Tu aguinaldo se lee solo de Mi plata;
   lo de tu pareja (u otro ahorro) se carga acá, sin tocar tus cuentas de Mi plata. */

private val COLORES_APORTE = listOf(Color(0xFFFF7A59), Color(0xFFA66BFF), Color(0xFF3B82F6), Color(0xFF10B981), Color(0xFFF59E0B))

@Composable
fun PantallaPlata(v: Vacaciones, fondo: Fondo, aguinaldo: Double?, hoy: String, alCambiar: (Fondo) -> Unit, alVolver: () -> Unit) {
    val k = LocalColores.current
    var editando by remember { mutableStateOf<Int?>(null) }   // índice del aporte; -1 = uno nuevo
    val sobra = fondo.total - v.total

    Cabecera("La plata", "¿alcanza para todo?", alVolver)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caja(fondo = Brush.linearGradient(listOf((if (sobra >= 0) k.bien else k.naranja).copy(alpha = if (k.oscuro) 0.22f else 0.16f), k.tarjeta, k.tarjeta))) {
            Etiqueta("Fondo del viaje")
            Text(dinero(fondo.total), fontSize = 32.sp, fontWeight = FontWeight.Black, color = k.texto)
            Barra(if (v.total > 0) (fondo.total / v.total).toFloat() else if (fondo.total > 0) 1f else 0f, if (sobra >= 0) k.bien else k.naranja)
            Row {
                Text("El viaje sale ", fontSize = 14.sp, color = k.texto)
                Text(dinero(v.total), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = k.texto)
                Text(if (sobra >= 0) " · te sobran " else " · faltan ", fontSize = 14.sp, color = k.texto)
                Text(dinero(Math.abs(sobra)), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (sobra >= 0) k.bien else k.rojo)
            }
            if (v.total > 0 && sobra < 0) {
                val juntar = v.cuantoJuntar(hoy, -sobra)
                Text(if (juntar != null) {
                    val (cada, n, monto) = juntar
                    val unidad = if (cada == "por mes") (if (n > 1) "meses" else "mes") else (if (n > 1) "semanas" else "semana")
                    "💡 Juntando ${dinero(monto)} $cada llegan para el ${Fechas.diaYMes(v.fechaIda)} ($n $unidad)."
                } else "💡 Poné la fecha de salida y te digo cuánto juntar.", fontSize = 13.sp, color = k.texto)
            }
        }

        Caja {
            Etiqueta("Quién pone")
            fondo.aportes.forEachIndexed { i, a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Inicial(a.n, COLORES_APORTE[i % COLORES_APORTE.size])
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        Fila(a.n.ifBlank { "Aporte" }, if (a.monto > 0) dinero(a.monto) else "—", when {
                            a.deMiPlata && aguinaldo == null -> "🔗 de Mi plata (no la encontré: cargalo a mano)"
                            a.deMiPlata && a.monto <= 0 -> "🔗 de Mi plata: todavía no cargaste el aguinaldo"
                            a.deMiPlata -> "🔗 leído de Mi plata"
                            else -> "cargado a mano"
                        }, linea = i < fondo.aportes.lastIndex) { editando = i }
                    }
                }
            }
            BotonPunteado("＋ Sumar otro aporte") { editando = -1 }
        }

        Caja {
            Etiqueta("En qué se va")
            val partes = v.desglose()
            if (partes.isEmpty()) Text("Todavía no hay gastos cargados.", fontSize = 13.sp, color = k.suave)
            partes.forEachIndexed { i, p ->
                Fila("${p.icono} ${p.nombre}", dinero(p.pesos), p.detalle.takeIf { it.length < 70 }, linea = i < partes.lastIndex)
            }
        }

        /* 💵 la plata para separar en efectivo (con plan de carga) */
        val ctxP = androidx.compose.ui.platform.LocalContext.current
        InformeViaje.efectivo(v, pesosAca(ctxP, v.moneda))?.let { ef ->
            val mo = com.miplata.kotlin.nucleo.Divisas.moneda(v.moneda)
            Caja {
                Etiqueta("💵 Plata para separar en efectivo", ayuda = "Lo que conviene llevar en efectivo, separado por moneda: pesos para la nafta y los peajes de Argentina, pesos chilenos para peajes y bencina de allá (y cuántos pesos sale comprarlos acá), y dólares para cambiar allá el resto.")
                Fila("🇦🇷 Pesos", dinero(ef.pesos), "nafta" + if (ef.pesos > v.naftaAca) " + peajes de Argentina" else "")
                if (ef.alla > 0) Fila("${mo.bandera} ${mo.nombre}", montoMoneda(ef.alla, v.moneda),
                    "peajes" + (if (v.litrosAfuera > 0) " + bencina" else "") + " · comprándolos acá: unos ${dinero(ef.pesosParaComprarAlla)}")
                ef.dolares?.let { Fila("🇺🇸 Dólares", dolaresTxt(it), "para lo demás", linea = false) }
            }
        }

        /* 💵 cuántos dólares comprar para lo de allá */
        val usd = InformeViaje.dolaresParaAfuera(v)
        if (v.usaOtraMoneda && usd != null && usd > 0) Caja {
            Etiqueta("💵 Dólares para comprar")
            Text(dolaresTxt(usd), fontSize = 28.sp, fontWeight = FontWeight.Black, color = k.bien)
            Text("Para lo que se paga allá (alojamiento, bencina, peajes, comida y salidas). Los comprás acá al oficial y allá los cambiás por la moneda de allá.",
                fontSize = 12.5.sp, color = k.suave)
        }
        Text("Esta plata vive solo en Mis vacaciones: en Mi plata tus cuentas quedan como están.", fontSize = 12.sp, color = k.suave)
        BotonFuerte("✓ Listo", alTocar = alVolver)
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
