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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Calculo
import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.PlanesSim
import com.miplata.kotlin.nucleo.Plan

/* "Mis planes": gastos que tenés en mente (el radiador, un regalo, una compra grande).
   Desactivados no tocan tu plata. Al activarlos se descuentan como un gasto prioritario,
   repartidos entre los días que quedan. Se pueden pagar en varios meses (una cuota por período). */
@Composable
fun TarjetaPlanes(S: Estado, c: Calculo, alAgregar: () -> Unit, alEditar: (Plan) -> Unit,
                  alActivar: (Plan, Boolean) -> Unit, alPagado: (Plan, Boolean) -> Unit,
                  alActivarVarios: (List<Plan>) -> Unit = { l -> l.forEach { alActivar(it, true) } }) {
    val k = LocalColores.current
    val pleg = rememberPlegado("planes")
    val enCurso = PlanesSim.enCurso(S)
    val espera = PlanesSim.enEspera(S)
    val pagados = PlanesSim.pagados(S)
    val totCurso = enCurso.sumOf { it.cuota }
    val totEspera = espera.sumOf { it.cuota }
    /* Los que marcás en "En espera" para simular (no se guarda nada hasta tocar Activar) */
    var marcados by remember { mutableStateOf(setOf<Long>()) }
    marcados = marcados.filter { id -> espera.any { it.id == id && it.total > 0 } }.toSet()
    val hoy = Fechas.hoy()
    val simulado = if (marcados.isEmpty()) null else remember(S, marcados) { PlanesSim.baseHoySimulada(S, hoy, marcados) }
    Column(verticalArrangement = Arrangement.spacedBy(Estilo.separacion)) {
        Tarjeta {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CabeceraPlegable(pleg, Modifier.weight(1f)) { Titulo("🎯 Mis planes"); Spacer(Modifier.weight(1f)) }
                TextButton(onClick = alAgregar) { Text("+ Agregar", fontWeight = FontWeight.SemiBold) }
            }
            if (S.planes.isEmpty()) {
                Text("Todavía no anotaste planes", color = k.suave, fontWeight = FontWeight.SemiBold)
                if (pleg.abierto) Text("Ej.: arreglar el radiador del auto · $100.000", fontSize = 13.sp, color = k.suave)
                return@Tarjeta
            }
            /* El total de lo que tenés planeado gastar (lo que falta pagar este período) */
            Text("Total planeado", fontSize = 13.sp, color = k.suave)
            Text(dinero(totCurso + totEspera), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = k.texto)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Etiqueta("🟢 Activos ${dinero(totCurso)}", k.verdeClaro, k.verde)
                Etiqueta("💡 En espera ${dinero(totEspera)}", k.naranja.copy(alpha = 0.15f), k.naranja)
            }
            if (!pleg.abierto) return@Tarjeta
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = k.linea)
            Renglon("Tu base del día hoy", dinero(c.baseHoy))
            if (simulado != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Si hacés lo marcado", Modifier.weight(1f), color = k.texto)
                    Text(dinero(simulado) + " por día", fontWeight = FontWeight.Bold, color = if (simulado < 0) k.rojo else k.naranja)
                }
                Text("Es una simulación: no toca tu plata hasta que toques Activar.", fontSize = 12.sp, color = k.suave)
            } else if (espera.any { it.total > 0 })
                Text("Marcá planes en espera para ver cómo te quedaría el día antes de activarlos.", fontSize = 12.sp, color = k.suave)
        }
        if (!pleg.abierto) return@Column

        if (enCurso.isNotEmpty()) {
            GrupoPlanes("🟢 Activos · se reparten en los días")
            enCurso.forEach { p -> key(p.id) { TarjetaUnPlan(p, c, { alEditar(p) }, { alActivar(p, it) }, { alPagado(p, it) }) } }
        }
        if (espera.isNotEmpty()) {
            GrupoPlanes("💡 En espera · ideados, no tocan tu plata")
            espera.forEach { p -> key(p.id) {
                TarjetaUnPlan(p, c, { alEditar(p) }, { alActivar(p, it) }, { alPagado(p, it) },
                    marcado = if (p.total > 0) p.id in marcados else null,
                    alMarcar = { on -> marcados = if (on) marcados + p.id else marcados - p.id })
            } }
            if (marcados.isNotEmpty()) Button(onClick = {
                alActivarVarios(espera.filter { it.id in marcados }); marcados = emptySet()
            }, Modifier.fillMaxWidth()) { Text("✅ Activar marcados (${marcados.size})") }
        }
        if (pagados.isNotEmpty()) {
            val plegPag = rememberPlegado("planes_pagados", abiertoAlPrincipio = false)
            CabeceraPlegable(plegPag, Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text("✅ Ya pagados (${pagados.size})", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = k.suave)
            }
            if (plegPag.abierto) {
                Text("Los que terminaron de pagarse se borran solos cuando cobrás.", fontSize = 12.sp, color = k.suave, modifier = Modifier.padding(horizontal = 4.dp))
                pagados.forEach { p -> key(p.id) { TarjetaUnPlan(p, c, { alEditar(p) }, { alActivar(p, it) }, { alPagado(p, it) }) } }
            }
        }
    }
}

@Composable
private fun GrupoPlanes(texto: String) {
    val k = LocalColores.current
    Text(texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = k.suave, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
}

@Composable
private fun Etiqueta(texto: String, fondo: androidx.compose.ui.graphics.Color, color: androidx.compose.ui.graphics.Color) {
    Text(texto, Modifier.background(fondo, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color)
}

/** Un plan = una tarjeta propia. Plegada solo se ve el título con un ícono de estado:
    🟢 activo · ✅ pagado · ⚪ desactivado · 🏁 cumplido. Desplegada salen los botones. */
@Composable
private fun TarjetaUnPlan(p: Plan, c: Calculo, alEditar: () -> Unit, alActivar: (Boolean) -> Unit, alPagado: (Boolean) -> Unit,
                          marcado: Boolean? = null, alMarcar: (Boolean) -> Unit = {}) {
    val k = LocalColores.current
    val pleg = rememberPlegado("plan_${p.id}", abiertoAlPrincipio = false)
    val icono = when { p.fin -> "🏁"; p.activo && p.p -> "✅"; p.activo -> "🟢"; else -> "⚪" }
    val pagado = p.fin || (p.activo && p.p)
    Tarjeta(Modifier.alpha(if (pagado) 0.6f else 1f)) {
        CabeceraPlegable(pleg, Modifier.fillMaxWidth()) {
            if (marcado != null) Checkbox(marcado, onCheckedChange = alMarcar, modifier = Modifier.size(32.dp))
            else Text(icono, fontSize = 16.sp)
            Spacer(Modifier.width(8.dp))
            Text(p.n.ifBlank { "Plan" }, Modifier.weight(1f), fontWeight = FontWeight.Bold, color = k.texto, fontSize = 16.sp,
                textDecoration = if (pagado) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
            if (p.total > 0) Text(dinero(p.total), fontWeight = FontWeight.Bold, color = k.texto)
            else Text("Monto a definir", fontWeight = FontWeight.SemiBold, color = k.naranja, fontSize = 14.sp)
            Spacer(Modifier.width(4.dp))
        }
        if (!pleg.abierto) return@Tarjeta
        Text(when {
            p.fin -> "✅ Cumplido" + if (p.meses > 1) " · ${p.meses} cuotas" else ""
            p.total <= 0 -> "Cuando sepas cuánto sale, tocá Editar y cargá el monto para poder activarlo."
            p.meses > 1 -> "En ${p.meses} meses · cuota ${p.cuotaNumero} de ${p.meses}: ${dinero(p.cuota)}"
            else -> "Un solo pago"
        }, fontSize = 13.sp, color = k.suave)
        if (p.activo && !p.fin) {
            val dias = if (p.desde != null) c.faltan else c.dias
            Text("Se descuenta ${dinero(p.cuota)} en este período (≈ ${dinero(p.cuota / dias.coerceAtLeast(1))} por día)", fontSize = 13.sp, color = k.verde, fontWeight = FontWeight.SemiBold)
        }
        if (!p.fin) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.activo) {
                OutlinedButton(onClick = { alActivar(false) }, colors = ButtonDefaults.outlinedButtonColors(contentColor = k.rojo)) { Text("❌ Desactivar") }
                FilterChip(selected = p.p, onClick = { alPagado(!p.p) }, label = { Text(if (p.p) "✅ Pagado" else "Pendiente") })
            } else if (p.total > 0) Button(onClick = { alActivar(true) }) { Text("✅ Activar") }
        }
        TextButton(onClick = alEditar) { Text(if (p.total <= 0) "✏️ Poner monto" else "✏️ Editar") }
    }
}

@Composable
fun HojaPlanEditar(plan: Plan?, alCerrar: () -> Unit, alGuardar: (String, Double, Int) -> Unit, alBorrar: () -> Unit) {
    val k = LocalColores.current
    var nombre by remember { mutableStateOf(plan?.n ?: "") }
    var monto by remember { mutableStateOf(plan?.total?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    var meses by remember { mutableIntStateOf(plan?.meses ?: 1) }
    Hoja(alCerrar, if (plan == null) "Nuevo plan" else "Editar plan") {
        OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("¿Qué querés hacer o comprar?") }, singleLine = true)
        CampoMonto(monto, { monto = it }, "¿Cuánto sale? (si no sabés, dejalo vacío)")
        Text("¿En cuántos meses lo querés pagar?", color = k.texto, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1, 2, 3, 4, 6, 12).forEach { m -> FilterChip(selected = meses == m, onClick = { meses = m }, label = { Text(if (m == 1) "1 mes" else "$m") }) }
        }
        val total = aNumero(monto)
        if (total > 0) Text(if (meses == 1) "Se descuenta todo en el período en que lo actives." else "≈ ${dinero(total / meses)} por mes, durante $meses períodos.", fontSize = 13.sp, color = k.suave)
        if (plan?.activo == true) Text("Está activo: si cambiás el monto, se ajusta lo que se descuenta.", fontSize = 13.sp, color = k.naranja)
        if (total <= 0 && nombre.isNotBlank()) Text("Se guarda como \"Monto a definir\". Lo vas a poder activar cuando le cargues cuánto sale.", fontSize = 13.sp, color = k.suave)
        val sePuede = total > 0 || nombre.isNotBlank()
        Button(onClick = { if (sePuede) alGuardar(nombre.trim(), total.coerceAtLeast(0.0), meses) }, Modifier.fillMaxWidth(), enabled = sePuede) { Text("Guardar") }
        if (plan != null) TextButton(onClick = alBorrar, Modifier.fillMaxWidth()) { Text("Borrar plan", color = k.rojo) }
    }
}
