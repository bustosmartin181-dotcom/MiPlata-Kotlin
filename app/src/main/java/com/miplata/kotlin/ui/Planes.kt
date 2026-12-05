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
                  alParaProximo: (Plan, Boolean) -> Unit = { _, _ -> }) {
    val k = LocalColores.current
    val pleg = rememberPlegado("planes")
    val enCurso = PlanesSim.enCurso(S)
    val prox = PlanesSim.paraProximo(S)
    val espera = PlanesSim.enEspera(S)
    val pagados = PlanesSim.pagados(S)
    val totCurso = enCurso.sumOf { it.cuota }
    val totProx = prox.sumOf { it.cuota }
    val totEspera = espera.sumOf { it.cuota }
    /* El tilde activa de verdad, pero antes pregunta en una ventanita */
    var preguntando by remember { mutableStateOf<Plan?>(null) }
    val tildar: (Plan, Boolean) -> Unit = { p, on ->
        when {
            on -> preguntando = p
            p.prox -> alParaProximo(p, false)
            else -> alActivar(p, false)
        }
    }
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
            /* Lo tildado: lo que ya se descuenta (o se va a descontar al cobrar) */
            Text("Tildados", fontSize = 13.sp, color = k.suave)
            Text(dinero(totCurso + totProx), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = k.texto)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Etiqueta("🟢 Este mes ${dinero(totCurso)}", k.verdeClaro, k.verde)
                if (totProx > 0) Etiqueta("📅 Mes que viene ${dinero(totProx)}", k.verdeClaro, k.verde)
            }
            if (totEspera > 0) Text("💡 Sin tildar (ideados): ${dinero(totEspera)}", fontSize = 13.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
            if (!pleg.abierto) return@Tarjeta
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = k.linea)
            Renglon("Tu base del día hoy", dinero(c.baseHoy), colorDer = if (c.baseHoy < 0) k.rojo else k.texto)
            Text("Tildá un plan para descontarlo. Destildalo y la plata vuelve.", fontSize = 12.sp, color = k.suave)
        }
        if (!pleg.abierto) return@Column

        val tarjeta: @Composable (Plan) -> Unit = { p -> key(p.id) {
            TarjetaUnPlan(p, c, { alEditar(p) }, { alPagado(p, it) },
                tildado = if (p.total > 0 && !p.p && !p.fin) (p.activo || p.prox) else null,
                alTildar = { on -> tildar(p, on) })
        } }
        if (enCurso.isNotEmpty()) { GrupoPlanes("🟢 Este mes · se reparten en los días"); enCurso.forEach { tarjeta(it) } }
        if (prox.isNotEmpty()) { GrupoPlanes("📅 Para el mes que viene · se activan al cobrar"); prox.forEach { tarjeta(it) } }
        if (espera.isNotEmpty()) { GrupoPlanes("💡 Sin tildar · ideados, no tocan tu plata"); espera.forEach { tarjeta(it) } }
        if (pagados.isNotEmpty()) {
            val plegPag = rememberPlegado("planes_pagados", abiertoAlPrincipio = false)
            CabeceraPlegable(plegPag, Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text("✅ Ya pagados (${pagados.size})", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = k.suave)
            }
            if (plegPag.abierto) {
                Text("Los que terminaron de pagarse se borran solos cuando cobrás.", fontSize = 12.sp, color = k.suave, modifier = Modifier.padding(horizontal = 4.dp))
                pagados.forEach { tarjeta(it) }
            }
        }
    }

    preguntando?.let { p ->
        val hoy = Fechas.hoy()
        val conEste = remember(S, p.id) { PlanesSim.baseHoySimulada(S, hoy, setOf(p.id)) }
        val cfgCobro = com.miplata.kotlin.nucleo.Cobro.config(S.crudo)
        val proxCobro = if (cfgCobro.on) com.miplata.kotlin.nucleo.Cobro.siguienteCobro(hoy, cfgCobro.dia) else S.end
        val faltanCobro = (Fechas.dia(proxCobro) - Fechas.dia(hoy)).toInt().coerceAtLeast(0)
        val finDeMes = faltanCobro <= PlanesSim.DIAS_FIN_DE_MES
        Hoja({ preguntando = null }, if (finDeMes) "¿Lo dejás para el mes que viene?" else "¿Lo descontamos de este mes?") {
            Text(p.n.ifBlank { "Plan" } + " · " + dinero(p.cuota) + if (p.meses > 1) " (cuota ${p.cuotaNumero} de ${p.meses})" else "",
                fontWeight = FontWeight.Bold, color = k.texto, fontSize = 17.sp)
            if (finDeMes) {
                Text("Faltan $faltanCobro día${if (faltanCobro == 1) "" else "s"} para que cobres (${com.miplata.kotlin.nucleo.Cobro.conNombre(proxCobro)}). Si lo dejás para el mes que viene, se activa solo cuando cobrás y se reparte en todo el período.",
                    fontSize = 14.sp, color = k.suave)
                Text("Si lo descontás ahora, tu base del día pasa de ${dinero(c.baseHoy)} a ${dinero(conEste)}.",
                    fontSize = 14.sp, color = if (conEste < 0) k.rojo else k.naranja, fontWeight = FontWeight.SemiBold)
                Button(onClick = { alParaProximo(p, true); preguntando = null }, Modifier.fillMaxWidth()) { Text("📅 Sí, para el mes que viene") }
                OutlinedButton(onClick = { alActivar(p, true); preguntando = null }, Modifier.fillMaxWidth()) { Text("Descontarlo ahora") }
            } else {
                Text("Se reparte en los ${c.faltan} días que quedan.", fontSize = 14.sp, color = k.suave)
                Text("Tu base del día pasa de ${dinero(c.baseHoy)} a ${dinero(conEste)}.",
                    fontSize = 15.sp, color = if (conEste < 0) k.rojo else k.naranja, fontWeight = FontWeight.SemiBold)
                Button(onClick = { alActivar(p, true); preguntando = null }, Modifier.fillMaxWidth()) { Text("✅ Sí, descontarlo") }
            }
            TextButton(onClick = { preguntando = null }, Modifier.fillMaxWidth()) { Text("Cancelar") }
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

/** Un plan = una tarjeta propia. El tilde lo activa (o lo deja para el mes que viene); destildado no toca tu plata.
    Desplegada: el detalle y "Ya lo pagué". Pagados y cumplidos quedan en gris y tachados. */
@Composable
private fun TarjetaUnPlan(p: Plan, c: Calculo, alEditar: () -> Unit, alPagado: (Boolean) -> Unit,
                          tildado: Boolean? = null, alTildar: (Boolean) -> Unit = {}) {
    val k = LocalColores.current
    val pleg = rememberPlegado("plan_${p.id}", abiertoAlPrincipio = false)
    val pagado = p.fin || (p.activo && p.p)
    Tarjeta(Modifier.alpha(if (pagado) 0.6f else 1f)) {
        CabeceraPlegable(pleg, Modifier.fillMaxWidth()) {
            if (tildado != null) Checkbox(tildado, onCheckedChange = alTildar, modifier = Modifier.size(32.dp))
            else Text(if (pagado) "✅" else "⚪", fontSize = 16.sp)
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
            p.total <= 0 -> "Cuando sepas cuánto sale, tocá Poner monto para poder tildarlo."
            p.meses > 1 -> "En ${p.meses} meses · cuota ${p.cuotaNumero} de ${p.meses}: ${dinero(p.cuota)}"
            else -> "Un solo pago"
        }, fontSize = 13.sp, color = k.suave)
        if (p.prox) Text("📅 Se activa solo cuando cobrás", fontSize = 13.sp, color = k.verde, fontWeight = FontWeight.SemiBold)
        if (p.cta != null && !p.fin) Text("💰 La plata está guardada en: ${p.cta}", fontSize = 13.sp, color = k.texto, fontWeight = FontWeight.SemiBold)
        if (p.activo && !p.fin && !p.p) {
            val dias = if (p.desde != null) c.faltan else c.dias
            Text("Se descuenta ${dinero(p.cuota)} en este período (≈ ${dinero(p.cuota / dias.coerceAtLeast(1))} por día)", fontSize = 13.sp, color = k.verde, fontWeight = FontWeight.SemiBold)
        }
        if (p.activo && !p.fin) FilterChip(selected = p.p, onClick = { alPagado(!p.p) },
            label = { Text(if (p.p) "✅ Pagado (tocá para volver a pendiente)" else "💸 Ya lo pagué") })
        TextButton(onClick = alEditar) { Text(if (p.total <= 0) "✏️ Poner monto" else "✏️ Editar") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HojaPlanEditar(plan: Plan?, alCerrar: () -> Unit, alGuardar: (String, Double, Int) -> Unit, alBorrar: () -> Unit,
                   cuentas: List<String> = emptyList(), saldoDe: (String) -> Double = { 0.0 },
                   alApartar: (String?, Boolean) -> Unit = { _, _ -> }) {
    val k = LocalColores.current
    var nombre by remember { mutableStateOf(plan?.n ?: "") }
    /* 💰 ¿Dónde está la plata del plan? null = Mercado Pago (con todo lo demás) */
    var cta by remember { mutableStateOf(plan?.cta) }
    var otra by remember { mutableStateOf(false) }
    var nombreOtra by remember { mutableStateOf("") }
    var moverAhora by remember { mutableStateOf<Boolean?>(null) }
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
        if (plan != null && !plan.fin) {
            HorizontalDivider()
            Text("💰 ¿Dónde guardás esta plata?", color = k.texto, fontWeight = FontWeight.SemiBold)
            Text("Si la separás en otra cuenta (por ejemplo una reserva \"Radiador\" en Mercado Pago), elegila acá: la app la mueve sola cuando pagás o descartás el plan.",
                fontSize = 13.sp, color = k.suave)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = cta == null && !otra, onClick = { cta = null; otra = false }, label = { Text("En Mercado Pago") })
                cuentas.forEach { n -> FilterChip(selected = cta.equals(n, true) && !otra, onClick = { cta = n; otra = false }, label = { Text(n) }) }
                FilterChip(selected = otra, onClick = { otra = true; if (nombreOtra.isBlank()) nombreOtra = nombre.trim() }, label = { Text("➕ Cuenta nueva") })
            }
            if (otra) OutlinedTextField(nombreOtra, { nombreOtra = it }, Modifier.fillMaxWidth(), label = { Text("Nombre de la cuenta (ej. Radiador)") }, singleLine = true)
            val elegida = if (otra) nombreOtra.trim().takeIf { it.isNotEmpty() } else cta
            val cambio = !elegida.equals(plan.cta, ignoreCase = true)
            if (cambio && plan.activo && !plan.p) {
                val yaEsta = elegida != null && saldoDe(elegida) >= plan.cuota - 0.5
                val mover = moverAhora ?: !yaEsta
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(mover, { moverAhora = it })
                    Text(if (elegida == null) "Pasar los ${dinero(plan.cuota)} de ${plan.cta} a Mercado Pago en Mis cuentas"
                        else "Pasar ahora ${dinero(plan.cuota)} de ${plan.cta ?: "Mercado Pago"} a $elegida en Mis cuentas", fontSize = 13.sp, color = k.texto)
                }
                Text(if (mover) "La transferencia de verdad hacela vos en Mercado Pago." else "Destildalo si la plata ya está cargada en esa cuenta.", fontSize = 12.sp, color = k.suave)
            }
        }
        if (total <= 0 && nombre.isNotBlank()) Text("Se guarda como \"Monto a definir\". Lo vas a poder activar cuando le cargues cuánto sale.", fontSize = 13.sp, color = k.suave)
        val sePuede = total > 0 || nombre.isNotBlank()
        Button(onClick = { if (sePuede) {
            alGuardar(nombre.trim(), total.coerceAtLeast(0.0), meses)
            if (plan != null) {
                val elegida = if (otra) nombreOtra.trim().takeIf { it.isNotEmpty() } else cta
                if (!elegida.equals(plan.cta, ignoreCase = true)) {
                    val yaEsta = elegida != null && saldoDe(elegida) >= plan.cuota - 0.5
                    alApartar(elegida, moverAhora ?: !yaEsta)
                }
            }
        } }, Modifier.fillMaxWidth(), enabled = sePuede) { Text("Guardar") }
        if (plan != null) TextButton(onClick = alBorrar, Modifier.fillMaxWidth()) { Text("Borrar plan", color = k.rojo) }
    }
}
