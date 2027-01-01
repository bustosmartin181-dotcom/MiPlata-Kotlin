package com.miplata.kotlin.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.nucleo.*

/* 🔄 Empezar de hoy: ponés la plata que tenés ahora y la app arranca de cero desde hoy hasta el cobro.
   La cuenta está en nucleo/ArrancarHoy.kt. */
@Composable
fun HojaEmpezarDeHoy(S: Estado, c: Calculo, alCerrar: () -> Unit, alEmpezar: (List<Almacen.CuentaEditable>) -> Unit) {
    val k = LocalColores.current
    val hoy = Fechas.hoy()
    /* Las mismas cuentas de "Mis cuentas"; si no hay ninguna, Mercado Pago y Efectivo */
    val filas = remember { mutableStateListOf(*S.cuentas.map { Triple(it.n, textoMonto(it.m), !it.excluida) }
        .ifEmpty { listOf(Triple("Mercado Pago", "", true)) + (if (c.fondo.activo) listOf(Triple("Reserva (fondo de ahorro)", "", true)) else emptyList()) }
        .let { l -> if (l.any { it.first.lowercase().contains("efectivo") }) l else l + Triple("Efectivo", "", true) }
        .toTypedArray()) }
    var confirmar by remember { mutableStateOf(false) }
    val cuentas = filas.map { Cuenta(it.first, aNumero(it.second), !it.third) }
    val v = ArrancarHoy.vista(S, c, hoy, cuentas)

    Hoja(alCerrar, "🔄 Empezar de hoy") {
        Text("¿Te desordenaste y no querés anotar todo lo de atrás? Poné cuánta plata tenés HOY y la app arranca de cero desde hoy hasta el cobro.",
            color = k.texto, fontSize = 15.sp)
        if (!v.enPeriodo) {
            Text("Tu período ya terminó (cobrabas el ${Fechas.diaYMes(S.end)}). Primero empezá el período nuevo y después usá esto.",
                color = k.naranja, fontSize = 14.sp)
            return@Hoja
        }
        Titulo("1. ¿Cuánto tenés hoy?")
        Text("Mirá Mercado Pago y la billetera y poné el saldo de cada una. Destildá la plata que no es para gastar.", color = k.suave, fontSize = 13.sp)
        filas.forEachIndexed { i, (n, m, cuenta) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Checkbox(cuenta, { filas[i] = Triple(n, m, it) })
                Text(n, Modifier.weight(1f), color = if (cuenta) k.texto else k.suave)
                CampoMonto(m, { filas[i] = Triple(n, it, cuenta) }, "Saldo", Modifier.weight(1.2f))
            }
        }

        if (v.tengo > 0) Titulo("2. Lo que ya tiene dueño")
        if (v.tengo > 0) Tarjeta(color = k.verdeClaro) {
            Renglon("Tenés hoy", dinero(v.tengo))
            if (v.fijosSinPagar >= 1) Renglon("− Gastos importantes sin pagar", dinero(v.fijosSinPagar), negrita = false)
            if (v.planesSinPagar >= 1) Renglon("− Mis planes sin pagar", dinero(v.planesSinPagar), negrita = false)
            if (v.fondo >= 1) Renglon("− Fondo de ahorro y metas", dinero(v.fondo), negrita = false)
            HorizontalDivider(color = k.linea)
            Renglon("Libre hasta el cobro (${Fechas.diaYMes(v.cobro)})", dinero(v.libre), colorDer = if (v.alcanza) k.verde else k.rojo)
        }
        if (v.tengo > 0 && v.fijosSinPagar >= 1) Text("Si algún gasto importante ya lo pagaste, marcalo pagado en Plan antes de seguir: si no, se descuenta dos veces.",
            color = k.suave, fontSize = 13.sp)

        if (v.tengo > 0) Titulo("3. ¿Te alcanza?")
        if (v.alcanza && v.tengo > 0) {
            Text("Sí: podés gastar ${dinero(v.porDia)} por día", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = k.verde)
            Text("durante ${v.faltan} día${if (v.faltan == 1) "" else "s"} (contando hoy).", color = k.texto)
            if (v.gastoHoy >= 1) Text("Hoy ya anotaste ${dinero(v.gastoHoy)}: para hoy te quedan ${dinero(v.porDia - v.gastoHoy)}.", color = k.suave, fontSize = 13.sp)
        } else if (v.tengo <= 0) {
            Text("Estás en ${dinero(0.0)} hasta que cobres, el ${Fechas.diaYMes(v.cobro)}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = k.texto)
        } else {
            Text("No te alcanza: te faltan ${dinero(-v.libre)}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = k.rojo)
            Text("Lo que tenés no cubre los gastos importantes que te quedan. Revisá si alguno se puede pasar al mes que viene o cubrir con el aguinaldo.",
                color = k.texto, fontSize = 14.sp)
        }

        Text("Tus gastos viejos no se borran: quedan en el historial. Lo apartado (aguinaldo, vacaciones) no se toca. Desde hoy, anotá cada gasto.",
            color = k.suave, fontSize = 13.sp)
        Button(onClick = { confirmar = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(if (v.tengo > 0) "Empezar de hoy" else "No tengo nada hasta que cobre") }
    }
    if (confirmar) AlertDialog(onDismissRequest = { confirmar = false }, title = { Text("¿Empezar de hoy?") },
        text = { Text("Tus cuentas quedan con lo que pusiste y desde hoy cada día vale ${dinero(maxOf(0.0, v.porDia))}. " +
            "Si te equivocás, lo podés volver atrás en Ajustes → Copias de seguridad.") },
        confirmButton = { TextButton(onClick = { confirmar = false; alEmpezar(filas.map { Almacen.CuentaEditable(it.first.trim(), aNumero(it.second), it.third) }) }) { Text("Empezar") } },
        dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } })
}
