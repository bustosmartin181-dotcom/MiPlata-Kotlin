package com.miplata.kotlin.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Calculo
import com.miplata.kotlin.nucleo.Cobro
import com.miplata.kotlin.nucleo.Estado

/* 💰 Ventanitas del día de cobro: el sueldo nuevo (empieza el período) y el aguinaldo. */

@Composable
fun HojaCobroSueldo(S: Estado, c: Calculo, inicio: String, alEmpezar: (sueldo: Double, previo: Double, inicio: String, fin: String) -> Unit,
                    alTodaviaNo: () -> Unit) {
    val k = LocalColores.current
    val cfg = Cobro.config(S.crudo)
    val fin = Cobro.finDelPeriodo(inicio, cfg.dia)
    val sueldoAntes = S.ingresos.firstOrNull { it.cat.equals("Sueldo", true) }?.a ?: S.sueldo
    var sueldo by remember { mutableStateOf(textoMonto(sueldoAntes)) }
    var previo by remember { mutableStateOf(com.miplata.kotlin.nucleo.Nucleo.sobranteDelPeriodo(c)) }
    Hoja(alTodaviaNo, "💰 ¡Período nuevo!") {
        Text("Hoy, ${Cobro.conNombre(inicio)}, es tu ${cfg.dia}º día hábil. ¿Cuál es tu sueldo nuevo?", color = k.texto, fontSize = 16.sp)
        CampoMonto(sueldo, { sueldo = it }, "Sueldo nuevo")
        SaldoPrevioAuto(previo, { previo = it })
        Text("Período nuevo: del ${Cobro.conNombre(inicio)} al ${Cobro.conNombre(fin)} (tu próximo cobro).", fontSize = 13.sp, color = k.suave)
        Text("Se guarda el período actual en el historial. Quedan tus ingresos y los gastos importantes que se repiten; las cuotas avanzan y tus planes del mes que viene se activan.",
            fontSize = 13.sp, color = k.suave)
        val monto = aNumero(sueldo)
        Button(onClick = { if (monto > 0) alEmpezar(monto, previo, inicio, fin) }, Modifier.fillMaxWidth().height(52.dp), enabled = monto > 0) {
            Text("Empezar período nuevo", fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(onClick = alTodaviaNo, Modifier.fillMaxWidth()) { Text("⏳ Todavía no depositaron") }
        Text("Con \"Todavía no depositaron\" te vuelvo a preguntar en una hora.", fontSize = 12.sp, color = k.suave)
    }
}

@Composable
fun HojaCobroAguinaldo(alCargar: (Double) -> Unit, alTodaviaNo: () -> Unit) {
    val k = LocalColores.current
    var monto by remember { mutableStateOf("") }
    Hoja(alTodaviaNo, "💰 ¿Te depositaron el aguinaldo?") {
        Text("Si ya lo cobraste, poné cuánto y lo repartís. Queda aparte: no se suma a tu día.", color = k.texto, fontSize = 15.sp)
        CampoMonto(monto, { monto = it }, "¿Cuánto cobraste?")
        val m = aNumero(monto)
        Button(onClick = { if (m > 0) alCargar(m) }, Modifier.fillMaxWidth().height(52.dp), enabled = m > 0) { Text("Sí, cargarlo y repartirlo", fontWeight = FontWeight.SemiBold) }
        OutlinedButton(onClick = alTodaviaNo, Modifier.fillMaxWidth()) { Text("⏳ Todavía no depositaron") }
        Text("Te vuelvo a preguntar mañana a la misma hora (solo días hábiles).", fontSize = 12.sp, color = k.suave)
    }
}

/** La tarjeta de Ajustes: "¿Cuándo cobrás?" */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TarjetaCuandoCobras(S: Estado, alPrender: (Boolean) -> Unit, alDia: (Int) -> Unit, alHora: (String) -> Unit) {
    val k = LocalColores.current
    val cfg = Cobro.config(S.crudo)
    var eligiendoHora by remember { mutableStateOf(false) }
    Tarjeta {
        Titulo("💰 ¿Cuándo cobrás?")
        Interruptor("Cobro automático", cfg.on, alPrender,
            "El día que cobrás, a la hora del depósito, te pregunto el sueldo nuevo y arranca el período. También te pregunto por el aguinaldo desde la fecha legal.")
        if (cfg.on) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { alDia((cfg.dia - 1).coerceAtLeast(1)) }) { Text("−") }
                Text("${cfg.dia}º día hábil del mes", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = k.texto)
                OutlinedButton(onClick = { alDia((cfg.dia + 1).coerceAtMost(20)) }) { Text("+") }
            }
            OutlinedButton(onClick = { eligiendoHora = true }, Modifier.fillMaxWidth()) { Text("Hora del depósito: ${cfg.hora}") }
            val hoy = com.miplata.kotlin.nucleo.Fechas.hoy()
            Text("Próximo cobro: ${Cobro.conNombre(Cobro.siguienteCobro(hoy, cfg.dia))} a las ${cfg.hora}. Cuenta los feriados de Argentina.",
                fontSize = 13.sp, color = k.verde, fontWeight = FontWeight.SemiBold)
        }
    }
    if (eligiendoHora) {
        val (h, m) = cfg.hora.split(":").map { it.toIntOrNull() ?: 0 }
        val est = rememberTimePickerState(h, m, is24Hour = true)
        AlertDialog(onDismissRequest = { eligiendoHora = false }, title = { Text("Hora del depósito") }, text = { TimePicker(est) },
            confirmButton = { TextButton(onClick = { alHora("%02d:%02d".format(est.hour, est.minute)); eligiendoHora = false }) { Text("Listo") } },
            dismissButton = { TextButton(onClick = { eligiendoHora = false }) { Text("Cancelar") } })
    }
}

/** "Gustavo ya te pasó $2.000 por Mercado Pago. ¿Es este pago?" — para no contar la misma plata dos veces. */
@Composable
fun HojaEsEstePago(quien: String, monto: Double, fecha: String, alSi: () -> Unit, alNo: () -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val cuando = if (fecha == com.miplata.kotlin.nucleo.Fechas.hoy()) "hoy" else "el " + Cobro.conNombre(fecha)
    Hoja(alCerrar, "¿Es este pago?") {
        Text("$quien ya te pasó ${dinero(monto)} por Mercado Pago $cuando, y la app lo anotó sola.", color = k.texto, fontSize = 16.sp)
        Text("Si es la misma plata, la uso para este pago y no se cuenta dos veces.", fontSize = 14.sp, color = k.suave)
        Button(onClick = alSi, Modifier.fillMaxWidth().height(52.dp)) { Text("✅ Sí, es ese pago", fontWeight = FontWeight.SemiBold) }
        OutlinedButton(onClick = alNo, Modifier.fillMaxWidth()) { Text("No, es otra plata") }
    }
}

/** 🗓️ Fin de mes: "¿Lo repartís en los días que quedan?" para un gasto grande. */
@Composable
fun HojaRepartirGasto(S: Estado, id: Long, alSi: () -> Unit, alNo: () -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val mov = S.spent.firstOrNull { it.id == id } ?: run { LaunchedEffect(id) { alCerrar() }; return }
    val hoy = com.miplata.kotlin.nucleo.Fechas.hoy()
    val sin = remember(S, id) { com.miplata.kotlin.nucleo.Nucleo.calcular(S, hoy) }
    val con = remember(S, id) {
        val S2 = S.copy(spent = S.spent.map { if (it.id == id) it.copy(extra = kotlinx.serialization.json.JsonObject(it.extra + ("rep" to kotlinx.serialization.json.JsonPrimitive(true)))) else it })
        com.miplata.kotlin.nucleo.Nucleo.calcular(S2, hoy)
    }
    val parte = mov.amt / sin.faltan.coerceAtLeast(1)
    Hoja(alCerrar, "¿Lo repartís en los días que quedan?") {
        Text("${mov.note.ifBlank { "Este gasto" }} · ${dinero(mov.amt)}", fontWeight = FontWeight.Bold, color = k.texto, fontSize = 17.sp)
        Text("Todo hoy: te quedaría ${dinero(sin.quedaHoy)} para hoy.", fontSize = 15.sp, color = if (sin.quedaHoy < 0) k.rojo else k.texto)
        Text("Repartido en los ${sin.faltan} días que quedan hasta que cobrás: ${dinero(parte)} por día. Hoy te quedaría ${dinero(con.quedaHoy)}.",
            fontSize = 15.sp, color = k.verde, fontWeight = FontWeight.SemiBold)
        Button(onClick = alSi, Modifier.fillMaxWidth().height(52.dp)) { Text("🗓️ Sí, repartir", fontWeight = FontWeight.SemiBold) }
        OutlinedButton(onClick = alNo, Modifier.fillMaxWidth()) { Text("No, todo hoy") }
    }
}

/** Lo que te sobró del período: la app lo calcula sola y lo muestra; solo si querés lo corregís. */
@Composable
fun SaldoPrevioAuto(valor: Double, alCambiar: (Double) -> Unit) {
    val k = LocalColores.current
    var corrigiendo by remember { mutableStateOf(false) }
    var texto by remember { mutableStateOf(textoMonto(valor)) }
    Column(Modifier.fillMaxWidth()) {
        Text(if (valor > 0) "✅ Te sobró de este período: ${dinero(valor)}" else "Este período no te sobró nada: arrancás el nuevo con tu sueldo.",
            fontWeight = FontWeight.SemiBold, color = if (valor > 0) k.verde else k.texto, fontSize = 15.sp)
        Text(if (valor > 0) "Lo calculé solo (lo que te quedó, sin lo del fondo) y se suma al período nuevo." else "Lo calculé solo, sin contar lo del fondo.",
            fontSize = 12.sp, color = k.suave)
        if (!corrigiendo) TextButton(onClick = { corrigiendo = true }) { Text("✏️ Corregir", fontSize = 13.sp) }
        else CampoMonto(texto, { texto = it; alCambiar(aNumero(it)) }, "Lo que te sobró (saldo previo)")
    }
}
