package com.miplata.kotlin.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.*
import kotlinx.serialization.json.JsonObject

/* 🔔 "Que no se me pase": los permisos del teléfono uno por uno, qué se recuerda y los recordatorios propios. */

/** Un permiso del teléfono: si ya está, queda tildado; si falta, qué tocar. */
data class PasoAviso(val titulo: String, val detalle: String, val listo: Boolean, val boton: String, val alTocar: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoHora(etiqueta: String, hora: String, modifier: Modifier = Modifier.fillMaxWidth(), alCambiar: (String) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { abierto = true }, modifier) { Text(if (etiqueta.isEmpty()) hora else "$etiqueta: $hora") }
    if (abierto) {
        val (h, m) = hora.split(":").map { it.toIntOrNull() ?: 0 }
        val est = rememberTimePickerState(h, m, is24Hour = true)
        AlertDialog(onDismissRequest = { abierto = false }, title = { Text(etiqueta.ifEmpty { "Hora" }) }, text = { TimePicker(est) },
            confirmButton = { TextButton(onClick = { alCambiar("%02d:%02d".format(est.hour, est.minute)); abierto = false }) { Text("Listo") } },
            dismissButton = { TextButton(onClick = { abierto = false }) { Text("Cancelar") } })
    }
}

@Composable
fun HojaAvisos(S: Estado, o: JsonObject, pasos: List<PasoAviso>, alCerrar: () -> Unit, alProbar: () -> Unit,
               alCambiar: (Recordatorios.Config) -> Unit, alVence: (Int, Int) -> Unit, alHecho: (Long) -> Unit) {
    val k = LocalColores.current; val c = Recordatorios.config(o)
    Hoja(alCerrar, "Que no se me pase") {
        val faltan = pasos.filter { !it.listo }
        if (faltan.isEmpty()) Text("✓ Tu teléfono está listo para avisarte, también bloqueado.", color = k.verde, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        else {
            Text(if (faltan.size == 1) "Falta un paso para que los avisos lleguen siempre" else "Faltan ${faltan.size} pasos para que los avisos lleguen siempre", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = k.texto)
            pasos.forEachIndexed { i, p ->
                Raya()
                Letra((if (p.listo) "✓ " else "${i + 1}. ") + p.titulo, 17.sp, if (p.listo) k.verde else k.texto, peso = FontWeight.ExtraBold)
                if (!p.listo) { Letra(p.detalle, 15.sp, k.suave); BotonDique(p.boton, Tono.SOL, alTocar = p.alTocar) }
            }
            Raya()
        }
        BotonDique("Probar: me llega en 10 segundos", Tono.TINTA, alTocar = alProbar)
        Text("Tocalo y bloqueá el teléfono: tiene que sonar y verse en la pantalla bloqueada.", fontSize = 14.sp, color = k.suave)

        Interruptor("Recordarme lo importante", c.on, { alCambiar(c.copy(on = it)) }, "Cobro, ahorro, cuentas sin pagar, cuotas y lo de Mariela. Insiste hasta que lo marcás hecho.")
        if (c.on) {
            CampoHora("Avisarme a las", c.hora) { alCambiar(c.copy(hora = it)) }
            Interruptor("Mostrar los montos en el aviso", c.montos, { alCambiar(c.copy(montos = it)) }, if (c.montos) "Cualquiera que vea tu pantalla bloqueada los ve" else "Con el teléfono bloqueado se ve qué es, pero no cuánto")
        }

        Titulo("Mis recordatorios")
        c.propios.sortedBy { it.dia + it.hora }.forEach { p ->
            Raya()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Letra(p.n, 16.sp, k.texto, peso = FontWeight.SemiBold)
                    Letra("${Fechas.diaYMes(p.dia)} a las ${p.hora}" + when (p.rep) { 1 -> ", cada semana"; 2 -> ", cada mes"; else -> "" }, 14.sp, k.suave) }
                TextButton(onClick = { alHecho(p.id) }) { Text("Ya está") }
                TextButton(onClick = { alCambiar(c.copy(propios = c.propios.filter { it.id != p.id })) }, Modifier.semantics { contentDescription = "Borrar ${p.n}" }) { Text("✕") }
            }
        }
        NuevoRecordatorio { n, d, h, r -> alCambiar(c.copy(on = true, propios = c.propios + Recordatorios.Propio(System.currentTimeMillis(), n, d, h, r))) }

        val cuentas = S.items.withIndex().filter { (_, i) -> i.f != false && !Dique.esDelDique(i) && LeDebo.idsDelItem(i.extra).isEmpty() && i.extra["vac"] == null && i.extra[Compras.VENCE1] == null }
        if (cuentas.isNotEmpty()) {
            Titulo("¿Qué día vence cada cuenta?")
            Text("Si ponés el día, te aviso dos días antes, ese día y después hasta que la pagues. Sin día, te recuerdo todas juntas cada tres días.", fontSize = 14.sp, color = k.suave)
            cuentas.forEach { (i, x) ->
                var t by remember(x.n) { mutableStateOf(x.extra[Recordatorios.VENCE].num().toInt().takeIf { it > 0 }?.toString() ?: "") }
                Raya()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Letra(x.n.ifBlank { "Gasto" }, 16.sp, k.texto, Modifier.weight(1f), FontWeight.SemiBold)
                    OutlinedTextField(t, { v -> t = v.filter(Char::isDigit).take(2); val n = t.toIntOrNull() ?: 0; if (n in 0..31) alVence(i, n) }, Modifier.width(96.dp).semantics { contentDescription = "Día en que vence ${x.n}" },
                        singleLine = true, placeholder = { Text("día") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            }
        }
    }
}

@Composable
private fun NuevoRecordatorio(alAgregar: (String, String, String, Int) -> Unit) {
    var n by remember { mutableStateOf("") }; var rep by remember { mutableIntStateOf(0) }; var hora by remember { mutableStateOf("10:00") }
    val hoy = Fechas.hoy(); val manana = Fechas.manana(hoy); var dia by remember { mutableStateOf(manana) }
    OutlinedTextField(n, { n = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("¿Qué no te tenés que olvidar?") }, singleLine = true)
    if (n.isBlank()) return
    Opciones(listOf("Hoy", "Mañana"), if (dia == hoy) 0 else if (dia == manana) 1 else -1) { dia = if (it == 0) hoy else manana }
    CampoFecha("Otro día", dia, { dia = it })
    CampoHora("A las", hora) { hora = it }
    Opciones(listOf("Una vez", "Cada semana", "Cada mes"), rep) { rep = it }
    val paso = "${dia}T$hora" <= java.time.LocalDateTime.now().toString().take(16)
    if (paso) Text("Esa hora ya pasó.", color = LocalColores.current.rojo, fontSize = 14.sp)
    BotonDique("Recordármelo", Tono.SOL, prendido = !paso) { alAgregar(n.trim(), dia, hora, rep); n = ""; dia = manana; rep = 0 }
}
