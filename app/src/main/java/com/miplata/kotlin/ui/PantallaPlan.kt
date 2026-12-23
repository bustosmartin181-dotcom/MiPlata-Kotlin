package com.miplata.kotlin.ui

import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.nucleo.*

private sealed interface HojaPlan {
    data class Gasto(val k: Int, val nuevo: Boolean) : HojaPlan
    data object Ingresos : HojaPlan
    data object Proximos : HojaPlan
    data object Actual : HojaPlan
    data object Nuevo : HojaPlan
    data class UnaMeta(val m: Meta?) : HojaPlan
    data class UnPlan(val p: Plan?) : HojaPlan
    data class Detalle(val k: Int) : HojaPlan
    data class IPC(val k: Int) : HojaPlan
    data object Vacas : HojaPlan
    data object Agui : HojaPlan
    data object Sueldo : HojaPlan
}

@Composable
fun PantallaPlan(S: Estado, almacen: Almacen, alCambiar: () -> Unit, aviso: (String) -> Unit, alPagarMP: (Int) -> Unit = {}, abrirPeriodoNuevo: Boolean = false, alAbrirPeriodo: () -> Unit = {},
                abrirAguinaldo: Boolean = false, alAbrirAgui: () -> Unit = {},
                abrirVacaciones: Boolean = false, alAbrirVacas: () -> Unit = {}) {
    val k = LocalColores.current
    val c = Nucleo.calcular(S, Fechas.hoy())
    var hoja by remember { mutableStateOf<HojaPlan?>(if (abrirPeriodoNuevo) HojaPlan.Nuevo else null) }
    var ordenando by remember { mutableStateOf(false) }      // ✏️: ordenar las tarjetas
    var pagandoPlan by remember { mutableStateOf<Plan?>(null) }   // ✅ Pagado: ¿con qué lo pagaste?
    var pagandoGasto by remember { mutableStateOf<Int?>(null) }   // lo mismo, para un gasto importante
    var moviendoPlan by remember { mutableStateOf<Pair<Plan, Boolean>?>(null) }   // 💰 plan con cuenta propia: ¿muevo la plata?
    LaunchedEffect(abrirPeriodoNuevo) { if (abrirPeriodoNuevo) { hoja = HojaPlan.Nuevo; alAbrirPeriodo() } }
    LaunchedEffect(abrirVacaciones) { if (abrirVacaciones) { hoja = HojaPlan.Vacas; alAbrirVacas() } }
    LaunchedEffect(abrirAguinaldo) { if (abrirAguinaldo) { hoja = HojaPlan.Agui; alAbrirAgui() } }

    fun avisoPago(medio: String?, monto: Double) = aviso(when (medio) {
        null -> "Marcado como pagado ✅ (sin tocar tus cuentas)"
        com.miplata.kotlin.datos.MEDIO_EFECTIVO -> "Pagado ✅ · bajaron ${dinero(monto)} de tu Efectivo"
        else -> "Pagado ✅ · bajaron ${dinero(monto)} de Mercado Pago" })
    fun avisoPendiente(med: String?, monto: Double) = aviso("Marcado como pendiente" +
        (if (med != null) ": ${dinero(monto)} volvieron a ${when {
            med == com.miplata.kotlin.datos.MEDIO_EFECTIVO -> "Efectivo"
            med.startsWith(com.miplata.kotlin.datos.MEDIO_CUENTA) -> med.removePrefix(com.miplata.kotlin.datos.MEDIO_CUENTA)
            else -> "Mercado Pago" }}" else ""))
    /* 💰 Tildar o destildar un plan que tiene la plata guardada en otra cuenta */
    moviendoPlan?.let { (p, on) ->
        val cta = p.cta ?: ""
        AlertDialog(onDismissRequest = { moviendoPlan = null },
            title = { Text(if (on) "¿Apartás la plata?" else "¿Devolvés la plata?") },
            text = { Text(if (on) "¿Pasás ${dinero(p.cuota)} de Mercado Pago a \"$cta\" en Mis cuentas?"
                else "Descartaste \"${p.n.ifBlank { "el plan" }}\". ¿Devolvés los ${dinero(p.cuota)} de \"$cta\" a Mercado Pago en Mis cuentas?\n\nAcordate de hacer la transferencia de verdad en Mercado Pago.") },
            confirmButton = { TextButton(onClick = { moviendoPlan = null; almacen.moverPlataPlan(p.id, aMercadoPago = !on); alCambiar()
                aviso(if (on) "Listo: ${dinero(p.cuota)} pasaron a $cta" else "Listo: ${dinero(p.cuota)} volvieron a Mercado Pago") }) { Text("Sí") } },
            dismissButton = { TextButton(onClick = { moviendoPlan = null }) { Text("No, dejala como está") } })
    }
    pagandoPlan?.let { p ->
        DialogoConQuePagaste(p.n.ifBlank { "el plan" }, p.cuota, alCerrar = { pagandoPlan = null }) { medio, monto ->
            pagandoPlan = null; almacen.marcarPlanPagado(p.id, true, medio, monto); alCambiar()
            if (p.cta != null && medio == com.miplata.kotlin.datos.MEDIO_MP && monto >= 0.005) aviso("Pagado ✅ · bajaron ${dinero(monto)} de ${p.cta}")
            else avisoPago(medio, monto)
        }
    }
    pagandoGasto?.let { i ->
        val it = S.items.getOrNull(i)
        if (it == null) LaunchedEffect(i) { pagandoGasto = null }
        else DialogoConQuePagaste(it.n, it.a, alCerrar = { pagandoGasto = null }) { medio, monto ->
            pagandoGasto = null; almacen.marcarPagado(i, true, medio, monto); alCambiar(); avisoPago(medio, monto)
        }
    }
    /** Tocar Pagado/Pendiente en un gasto importante: pagado → ventanita; pendiente → la plata vuelve. */
    fun tocarPagadoGasto(i: Int, v: Boolean) {
        if (v) { pagandoGasto = i; return }
        val it = S.items.getOrNull(i) ?: return
        val med = it.extra["pMed"].texto(); val monto = it.extra["pMonto"].num()
        almacen.marcarPagado(i, false); alCambiar(); avisoPendiente(med, monto)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 110.dp),
        verticalArrangement = Arrangement.spacedBy(Estilo.separacion)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TituloPantalla("Plan del período", Modifier.weight(1f))
            IconButton(onClick = { ordenando = !ordenando }) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Edit, "Ordenar bloques", tint = if (ordenando) k.verde else k.suave) }
            FilledTonalButton(onClick = { hoja = HojaPlan.Nuevo }) { Text("Período nuevo") }
        }

        val resumenAnterior = remember(S) { com.miplata.kotlin.nucleo.ResumenPeriodo.desdeJson(S.crudo[com.miplata.kotlin.nucleo.ResumenPeriodo.CLAVE]) }
        var viendoResumen by remember { mutableStateOf(false) }
        if (viendoResumen) resumenAnterior?.let { DialogoResumenPeriodo(it) { viendoResumen = false } }
        BloquesPantalla(Bloques.PLAN, ordenando && !Demo.corriendo, alTerminar = { ordenando = false },
            hay = { id -> when (id) {
                "aguinaldo" -> Aguinaldo.seMuestra(S.crudo, Fechas.hoy())
                "anterior" -> resumenAnterior != null
                "ledebo" -> LeDebo.pendientes(S.crudo).isNotEmpty()
                else -> true } }) { id ->
            when (id) {
                "resumen" -> {
                Tarjeta(Modifier.clickable { hoja = HojaPlan.Actual }) {
                    Renglon("Período", "${Fechas.diaYMes(S.start)} al ${Fechas.diaYMes(S.end)}")
                    Renglon("Ingresos", dinero(S.sueldo))
                    if (S.previo != 0.0) Renglon("Saldo previo", dinero(S.previo))
                    Renglon("Gastos importantes", dinero(c.total))
                    Renglon("Falta pagar", dinero(c.porPagar), colorDer = if (c.porPagar > 0) k.naranja else k.verde)
                    val enPlanes = S.planes.filter { it.activo && !it.fin }.sumOf { it.cuota }
                    if (enPlanes > 0) Renglon("Mis planes activos", dinero(enPlanes))
                    HorizontalDivider(color = k.linea)
                    Renglon("Para el día a día", dinero(S.sueldo + S.previo - c.total - enPlanes))
                    Text("Tocá para cambiar fechas o saldo previo", fontSize = 12.sp, color = k.suave)
                }
                }
                "ledebo" -> TarjetaLeDebo(S,
                    alDevolver = { medio, monto -> almacen.devolverDeudas(medio, monto); alCambiar()
                        aviso("🤝 Listo, ya se lo devolviste" + when (medio) { null -> " (sin tocar tus cuentas)"
                            com.miplata.kotlin.datos.MEDIO_EFECTIVO -> " · bajaron ${dinero(monto)} de tu Efectivo"
                            else -> " · bajaron ${dinero(monto)} de Mercado Pago" }) },
                    alCorregir = { id, monto, vence -> almacen.corregirDeuda(id, monto, vence); alCambiar(); aviso("Guardado") },
                    alQuitar = { id -> almacen.quitarDeudas(listOf(id)); alCambiar(); aviso("Quitado: ya no figura como deuda") })
                "ingresos" -> {
                Tarjeta(Modifier.clickable { hoja = HojaPlan.Ingresos }) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Titulo("Ingresos"); Spacer(Modifier.weight(1f)); Text("Editar", color = k.verde, fontWeight = FontWeight.SemiBold) }
                    S.ingresos.forEach { Renglon(it.cat, dinero(it.a), negrita = false) }
                    if (S.ingresos.size > 1) Renglon("Total", dinero(S.sueldo))
                }
                }
                "pagar" -> {
                Box(Modifier.demo("plan.pagar").luz("plan.pagar")) { TarjetaPagarAlCobrar(S,
                    alPagado = { i, v -> tocarPagadoGasto(i, v) },
                    alDetalles = { i -> hoja = HojaPlan.Detalle(i) },
                    alAgregar = { val n = almacen.agregarItem(); alCambiar(); hoja = HojaPlan.Gasto(n, true) },
                    alPagarMP = alPagarMP, alIPC = { i -> hoja = HojaPlan.IPC(i) }) }
                }
                "planes" -> {
                TarjetaPlanes(S, c, alAgregar = { hoja = HojaPlan.UnPlan(null) }, alEditar = { hoja = HojaPlan.UnPlan(it) },
                    alActivar = { p, on -> almacen.activarPlan(p.id, on); alCambiar()
                        aviso(if (on) "Tildado: se descuentan ${dinero(p.cuota)} de este período" else "Destildado: la plata vuelve a tu disponible")
                        if (p.cta != null && !p.p && p.total > 0) moviendoPlan = p to on },
                    alParaProximo = { p, on -> almacen.planParaProximo(p.id, on); alCambiar()
                        aviso(if (on) "Listo: se activa solo cuando cobrás" else "Sacado del mes que viene: no toca tu plata") },
                    alPagado = { p, v ->
                        if (v) pagandoPlan = p
                        else { almacen.marcarPlanPagado(p.id, false); alCambiar(); avisoPendiente(p.pMed, p.pMonto) } })
                }
                "sueldo" -> TarjetaMiSueldo(S) { hoja = HojaPlan.Sueldo }
                "aguinaldo" -> TarjetaAguinaldo(S) { hoja = HojaPlan.Agui }
                "vacaciones" -> TarjetaVacaciones(S) { hoja = HojaPlan.Vacas }
                "cuotas" -> TarjetaCuotas(S)
                "metas" -> {
                TarjetaMetas(S) { hoja = HojaPlan.UnaMeta(it) }
                }
                "proximos" -> {
                Tarjeta(Modifier.clickable { hoja = HojaPlan.Proximos }) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Titulo("Para el próximo período"); Spacer(Modifier.weight(1f)); Text("Editar", color = k.verde, fontWeight = FontWeight.SemiBold) }
                    if (S.proximos.isEmpty()) Subtitulo("Anotá gastos que ya sabés que vas a tener cuando cobres.")
                    S.proximos.forEach { Renglon(it.n.ifBlank { "Sin nombre" }, dinero(it.a), negrita = false) }
                    S.items.filter { it.f != false && it.extra["prox"] != null }.forEach {
                        Renglon(it.n + " (próximo)", dinero(it.extra["prox"].num()), negrita = false)
                    }
                    /* 🧮 Totales: lo que vas a tener que pagar el mes que viene (cuentas + planes que dejaste para el mes que viene) */
                    val totCuentas = com.miplata.kotlin.nucleo.PlanesSim.totalCuentasProximo(S)
                    val planesProx = com.miplata.kotlin.nucleo.PlanesSim.paraProximo(S)
                    val totPlanes = planesProx.sumOf { it.cuota }
                    if (totCuentas > 0 || totPlanes > 0) {
                        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = k.linea)
                        Renglon("Total de cuentas", dinero(totCuentas))
                        if (totPlanes > 0) {
                            /* Los planes, uno por uno y en negrita, para distinguirlos de las cuentas */
                            planesProx.forEach { p ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("📅 " + p.n.ifBlank { "Plan" } + if (p.meses > 1) " (cuota ${p.cuotaNumero} de ${p.meses})" else "",
                                        Modifier.weight(1f), fontWeight = FontWeight.Bold, color = k.texto, fontSize = 15.sp)
                                    Spacer(Modifier.width(12.dp))
                                    Text(dinero(p.cuota), fontWeight = FontWeight.Bold, color = k.texto, fontSize = 15.sp)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Total a pagar el mes que viene", Modifier.weight(1f), fontWeight = FontWeight.Bold, color = k.texto)
                                Text(dinero(totCuentas + totPlanes), fontWeight = FontWeight.Bold, color = k.texto, fontSize = 18.sp)
                            }
                        }
                    }
                }
                }
                "anterior" -> resumenAnterior?.let { r -> TarjetaPeriodoAnterior(r) { viendoResumen = true } }
                "cobraste" -> {
                Tarjeta {
                    Titulo("¿Cobraste?")
                    Subtitulo("Cuando cobres, empezá el período nuevo. El actual termina el ${Fechas.diaYMes(S.end)}.")
                    Button(onClick = { hoja = HojaPlan.Nuevo }, Modifier.fillMaxWidth()) { Text("Empezar período nuevo") }
                }
                }
            }
        }
    }

    when (val h = hoja) {
        is HojaPlan.Gasto -> S.items.getOrNull(h.k)?.let { item ->
            HojaGasto(item, h.nuevo,
                alCerrar = {
                    if (h.nuevo && item.n.isBlank() && item.a == 0.0) { almacen.quitarItem(h.k); alCambiar() }
                    hoja = null
                },
                alGuardar = { _, monto, campos ->
                    almacen.cambiarItem(h.k, campos)
                    if (monto != item.a) almacen.cambiarMontoItem(h.k, monto)
                    alCambiar(); hoja = null; aviso("Guardado")
                },
                alQuitar = { almacen.quitarItem(h.k); alCambiar(); hoja = null; aviso("Gasto quitado") })
        }
        HojaPlan.Ingresos -> HojaIngresos(S.ingresos, { hoja = null }) { almacen.guardarIngresos(it); alCambiar(); hoja = null; aviso("Ingresos guardados") }
        HojaPlan.Proximos -> HojaProximos(S.proximos, { hoja = null }) { almacen.guardarProximos(it); alCambiar(); hoja = null; aviso("Guardado") }
        HojaPlan.Actual -> HojaPeriodoActual(S, { hoja = null }) { ini, fin, previo ->
            almacen.cambiarTodo { o -> kotlinx.serialization.json.JsonObject(o + mapOf("start" to kotlinx.serialization.json.JsonPrimitive(ini),
                "end" to kotlinx.serialization.json.JsonPrimitive(fin), "previo" to num(previo))) }
            alCambiar(); hoja = null; aviso("Período actualizado")
        }
        HojaPlan.Nuevo -> HojaPeriodoNuevo(S, c, { hoja = null }) { previo, ini, fin ->
            val terminadas = almacen.periodoNuevo(previo, ini, fin)
            alCambiar(); hoja = null
            aviso(if (terminadas.isEmpty()) "¡Período nuevo! Revisá tus gastos importantes." else "Período nuevo. Terminaste de pagar: " + terminadas.joinToString(", "))
        }
        is HojaPlan.Detalle -> S.items.getOrNull(h.k)?.let { item ->
            val ctx = androidx.compose.ui.platform.LocalContext.current
            HojaDetalleGasto(item, { hoja = null },
                alPagarMP = { hoja = null; alPagarMP(h.k) },
                alPagado = { v -> hoja = null; tocarPagadoGasto(h.k, v) },
                alEditar = { hoja = HojaPlan.Gasto(h.k, false) },
                alCopiar = { titulo, valor -> MercadoPago.copiar(ctx, titulo, valor); aviso("Copiado: $valor") })
        }
        is HojaPlan.IPC -> S.items.getOrNull(h.k)?.let { item ->
            HojaIPC(item, { hoja = null }) { cada, factor ->
                almacen.cambiarTodo { Ipc.aplicar(it, h.k, cada, factor) }; alCambiar(); hoja = null
                aviso("Nuevo: ${dinero(cada)}" + (if ((Ipc.de(item)?.partes ?: 1) > 1) " cada uno" else "") + " desde ${mesYAnio(Ipc.de(item)!!.prox)}")
            }
        }
        is HojaPlan.UnaMeta -> HojaMeta(S, h.m, { hoja = null },
            alGuardar = { n, t, g0, f -> almacen.guardarMeta(h.m?.id, n, t, g0, f); alCambiar(); hoja = null; aviso("Meta guardada") },
            alAportar = { monto -> h.m?.let { almacen.aportar(it.id, it.n, monto) }; alCambiar(); hoja = null; aviso("Apartaste ${dinero(monto)}") },
            alQuitar = { h.m?.let { almacen.quitarMeta(it.id) }; alCambiar(); hoja = null; aviso("Meta borrada") })
        is HojaPlan.UnPlan -> HojaPlanEditar(h.p, { hoja = null },
            alGuardar = { n, t, m -> almacen.guardarPlan(h.p?.id, n, t, m); alCambiar(); hoja = null; aviso("Plan guardado") },
            alBorrar = { h.p?.let { almacen.borrarPlan(it.id) }; alCambiar(); hoja = null; aviso("Plan borrado") },
            cuentas = S.cuentas.map { it.n.trim() }.filter { n -> n.isNotEmpty() && !n.lowercase().let { it.contains("mercado") || it.contains("efectivo") } },
            saldoDe = { n -> S.cuentas.firstOrNull { it.n.trim().equals(n.trim(), true) }?.m ?: 0.0 },
            alApartar = { cta, mover -> h.p?.let { almacen.apartarPlan(it.id, cta, mover) }; alCambiar()
                aviso(if (cta == null) "La plata del plan queda en Mercado Pago" else "💰 La plata del plan queda guardada en $cta") })
        /* la hoja se arma de nuevo cuando cambiás de viaje (cambia el viaje abierto guardado) */
        HojaPlan.Vacas -> key(S.crudo[com.miplata.kotlin.nucleo.Vacaciones.CLAVE].toString() + S.crudo[com.miplata.kotlin.nucleo.Vacaciones.CLAVE_OTROS].toString()) {
            HojaVacaciones(S, { hoja = null },
            alGuardar = { almacen.guardarVacaciones(it); alCambiar(); hoja = null; aviso("Viaje guardado 🏖️") },
            alCargar = { almacen.cargarVacaciones(it); alCambiar(); hoja = null
                aviso("Vacaciones cargadas: ${dinero(it.total)}" + if (it.aparte) " · tu día no cambia" else " · se reparten en los días que quedan") },
            alCambiarDeViaje = { actual, i -> almacen.cambiarDeViaje(actual, i); alCambiar()
                aviso(when (i) { null -> "Viaje guardado. Armá el nuevo 🧳"; com.miplata.kotlin.nucleo.Vacaciones.COPIAR -> "Copia lista: cambiale lo que quieras"; else -> "Viaje guardado 🧳" }) },
            alBorrarViaje = { almacen.borrarViaje(); alCambiar(); aviso("Viaje borrado") },
            alGuardarSinCerrar = { almacen.guardarVacaciones(it); alCambiar() })
        }
        HojaPlan.Agui -> HojaAguinaldo(S, { hoja = null },
            alGuardar = { t, p -> almacen.guardarAguinaldo(t, p); alCambiar(); aviso("Aguinaldo guardado 💰") },
            alUsar = { parte, n, m, como -> almacen.usarAguinaldo(parte, n, m, como); alCambiar()
                aviso("Usaste ${dinero(m)} de $parte" + if (como == "gasto") " · tu día no cambia" else " · se reparte en tus días") },
            alDeshacer = { almacen.deshacerUsoAguinaldo(it); alCambiar(); aviso("Deshecho: la plata volvió a su parte") },
            alPasar = { m -> almacen.pasarAguinaldoAMP(m); alCambiar(); aviso("Pasaste ${dinero(m)} al dinero del mes 💸") },
            cuentaAguinaldo = almacen.cuentaAguinaldo())
        HojaPlan.Sueldo -> HojaMiSueldo(S, almacen, alCambiar, aviso) { hoja = null }
        null -> {}
    }
}
