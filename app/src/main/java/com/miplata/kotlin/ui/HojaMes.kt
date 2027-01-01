package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.*
import kotlinx.serialization.json.JsonObject

/* 📋 Los gastos del mes en una sola lista: sirve para preparar el cobro que viene, para el día que cobrás
   y para corregir después. Siempre vienen puestos; cada cambio recalcula lo que queda por día. */

enum class ModoMes { PREPARAR, COBRAR, CORREGIR }

private class FilaEditable(f: Preparar.Fila) {
    val base = f
    var va by mutableStateOf(f.va)
    var monto by mutableStateOf(textoMonto(f.monto))
    var duda by mutableStateOf(f.duda)
    fun fila() = base.copy(va = va, monto = aNumero(monto), duda = duda)
}

@Composable
fun HojaMes(S: Estado, o: JsonObject, c: Calculo, modo: ModoMes, inicio: String, alCerrar: () -> Unit, alTodaviaNo: () -> Unit = {},
            alGuardar: (filas: List<Preparar.Fila>, sueldo: Double, previo: Double) -> Unit) {
    val k = LocalColores.current; val g = aguas(); val hoy = Fechas.hoy()
    val mes = Dique.nombreMes(if (modo == ModoMes.CORREGIR) S.start else S.end)
    val l = remember { mutableStateListOf(*(if (modo == ModoMes.CORREGIR) Preparar.filasDeAhora(o) else Preparar.filas(o)).map(::FilaEditable).toTypedArray()) }
    val (sugerido, estimado) = remember { Preparar.sueldoQueViene(o) }
    var sueldo by remember { mutableStateOf(textoMonto(Math.round(sugerido).toDouble())) }
    val sinDatos = remember { Dique.sinDatos(S, hoy) }
    var previo by remember { mutableStateOf(textoMonto(if (modo != ModoMes.COBRAR || sinDatos) 0.0 else Nucleo.sobranteDelPeriodo(c))) }
    var agregando by remember { mutableStateOf(false) }
    var escrito by remember { mutableStateOf<Preparar.Fila?>(null) }      // un gasto nuevo sin tocar "Agregar": igual se guarda

    val filas = l.map { it.fila() } + listOfNotNull(escrito.takeIf { agregando }); val plata = aNumero(sueldo)
    /* la cuenta se hace aparte, así escribir un monto no se traba */
    val resultado by produceState<Pair<Double, Double>?>(null, filas, plata, previo) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching {
            if (modo == ModoMes.CORREGIR) { val n = Estado.desdeJson(Preparar.corregir(o, filas, hoy)); val x = Nucleo.calcular(n, hoy); x.quedaHoy to Dique.separado(n) }
            else { val r = Dique.proximo(Preparar.guardar(o, filas, plata), hoy, if (Dique.desde(o).on) Dique.desde(o).porMes else 0.0); (r.libre + (if (modo == ModoMes.COBRAR) aNumero(previo) else 0.0)) / r.dias.coerceAtLeast(1) to r.dique }
        }.getOrNull() }
    }

    Hoja(alCerrar, when (modo) { ModoMes.PREPARAR -> "Preparar $mes"; ModoMes.COBRAR -> "¡Cobraste! Arranca $mes"; ModoMes.CORREGIR -> "Gastos de $mes" }) {
        if (modo != ModoMes.CORREGIR) {
            CampoMonto(sueldo, { sueldo = it }, if (modo == ModoMes.COBRAR) "¿Cuánto te depositaron?" else "¿Cuánto vas a cobrar?")
            Text(when {
                modo == ModoMes.COBRAR && estimado -> "Puse lo estimado: cambialo por lo que te entró."
                estimado && Preparar.estimado(o) > 0 -> "Estimado por Mi sueldo, con tus vacaciones, en el peor caso. El día que cobres ponés el real."
                estimado -> "Es lo mismo que el mes pasado. El día que cobres ponés el real."
                else -> "El día que cobres lo confirmás."
            }, fontSize = 14.sp, color = k.suave)
        }
        if (modo == ModoMes.COBRAR) {
            CampoMonto(previo, { previo = it }, "¿Te quedó algo del mes anterior?")
            if (sinDatos) Text("Como hace días que no anotabas, no lo adivino. Si no sabés, dejalo vacío.", fontSize = 14.sp, color = k.suave)
        }
        Text(if (modo == ModoMes.CORREGIR) "Cambiá un monto, sacá uno o agregá otro. Lo que te queda por día se acomoda solo." else "Ya vienen puestos. Destildá lo que no va en $mes y corregí lo que cambió.",
            fontSize = 16.sp, color = k.texto, fontWeight = FontWeight.SemiBold)
        l.forEachIndexed { i, f -> Raya(); FilaGasto(f) { if (f.base.indice == Preparar.NUEVO) l.removeAt(i) else f.va = !f.va } }
        Raya()
        if (agregando) NuevoGasto({ agregando = false; escrito = null }, { escrito = it }) { l += FilaEditable(it); agregando = false; escrito = null }
        else BotonDique("Agregar un gasto", Tono.ARENA) { agregando = true }
        if (l.any { it.duda }) Text("Lo que marcaste \"a confirmar\" te lo recuerdo unos días después de cobrar.", fontSize = 14.sp, color = k.suave)

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(g.agua).padding(16.dp)) {
            val (dia, ahorro) = resultado ?: (0.0 to 0.0)
            if (modo != ModoMes.CORREGIR && ahorro > 0) Letra("Primero, al dique: ${dinero(ahorro)}", 16.sp, g.sol, peso = FontWeight.ExtraBold)
            Letra("Gastos: ${dinero(filas.filter { it.va }.sumOf { it.monto })}", 16.sp, g.espuma)
            Letra(if (resultado == null) "…" else dinero(dia) + if (modo == ModoMes.CORREGIR) " para hoy" else " por día", 30.sp, if (dia < 0) androidx.compose.ui.graphics.Color(0xFFFFB9A3) else g.sobreAgua, peso = FontWeight.ExtraBold)
            if (dia < 0) Letra("No alcanza: bajá algún gasto o lo que va al dique.", 15.sp, g.espuma)
        }
        BotonDique(when (modo) { ModoMes.PREPARAR -> "Guardar, lo confirmo al cobrar"; ModoMes.COBRAR -> "Empezar $mes"; ModoMes.CORREGIR -> "Guardar" }, Tono.SOL,
            prendido = modo == ModoMes.CORREGIR || plata > 0) { alGuardar(filas, plata, aNumero(previo)) }
        if (modo == ModoMes.COBRAR) BotonDique("Todavía no me depositaron", Tono.ARENA, alTocar = alTodaviaNo)
    }
}

@Composable
private fun FilaGasto(f: FilaEditable, alTildar: () -> Unit) {
    val k = LocalColores.current; val g = aguas()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(f.va, { alTildar() }, Modifier.semantics { contentDescription = (if (f.va) "Sacar " else "Poner ") + f.base.nombre })
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Letra(f.base.nombre, 16.sp, if (f.va) k.texto else k.suave, peso = FontWeight.SemiBold)
            val detalle = if (f.va || !f.base.va) f.base.detalle else "este mes no va"
            if (detalle.isNotEmpty()) Letra(detalle, 13.sp, k.suave)
            if (f.va) Box(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(if (f.duda) g.sol else g.arena)
                .clickable(role = Role.Checkbox) { f.duda = !f.duda }.padding(horizontal = 10.dp, vertical = 7.dp)) {
                Letra(if (f.duda) "A confirmar ✓" else "A confirmar", 13.sp, if (f.duda) g.oscura else g.tinta, peso = FontWeight.SemiBold) }
        }
        OutlinedTextField(f.monto, { t -> f.monto = t.filter { it.isDigit() || it == ',' || it == '.' } }, Modifier.width(132.dp).semantics { contentDescription = "Monto de ${f.base.nombre}" },
            enabled = f.va, singleLine = true, prefix = { Text("$") }, textStyle = TextStyle(fontFamily = Outfit, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    }
}

@Composable
private fun NuevoGasto(alCancelar: () -> Unit, alEscribir: (Preparar.Fila?) -> Unit, alAgregar: (Preparar.Fila) -> Unit) {
    var n by remember { mutableStateOf("") }; var m by remember { mutableStateOf("") }; var rep by remember { mutableIntStateOf(1) }
    val fila = if (n.isBlank() || aNumero(m) <= 0) null else Preparar.Fila(Preparar.NUEVO, n.trim(), aNumero(m), true, rep == 0, if (rep == 0) "nuevo, se repite" else "nuevo, solo este mes")
    LaunchedEffect(fila) { alEscribir(fila) }
    OutlinedTextField(n, { n = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("¿Qué es?") }, placeholder = { Text("Nafta de la vuelta") }, singleLine = true)
    CampoMonto(m, { m = it }, "¿Cuánto?")
    Opciones(listOf("Todos los meses", "Solo este mes"), rep) { rep = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BotonDique("Cancelar", Tono.ARENA, Modifier.weight(1f), alTocar = alCancelar)
        BotonDique("Agregar", Tono.TINTA, Modifier.weight(1f), prendido = fila != null) { fila?.let(alAgregar) }
    }
}
