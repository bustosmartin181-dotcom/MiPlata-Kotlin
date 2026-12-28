package com.miplata.vacaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.EnElCamino
import com.miplata.kotlin.nucleo.EnElCamino.Parada
import com.miplata.kotlin.nucleo.EnElCamino.Tipo
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.textoMonto

/* 🚗 En el camino: durante el viaje, qué toca ahora según el plan (cargar nafta, peajes), anotar lo que pasó de verdad
   y ver plan contra real, más la plata en efectivo que les queda de cada moneda. Todo sin internet. */

/** Cómo pasar cada moneda a pesos, en efectivo: la de allá comprada en una casa de cambio de acá, los dólares al oficial. */
class APesos(val pesosPorLocal: Double, val dolar: Double) {
    fun de(n: Double, moneda: String): Double = when (moneda) {
        "ARS" -> n
        "USD" -> n * dolar
        else -> n * pesosPorLocal
    }
}

@Composable
fun aPesosDelViaje(v: Vacaciones): APesos {
    val ctx = LocalContext.current
    return remember(v.moneda, v.cambio, v.dolar) { aPesosDe(ctx, v) }
}

/** Lo mismo, fuera de las pantallas (para los gastos que llegan de la página web sin pasar a pesos). */
fun aPesosDe(ctx: android.content.Context, v: Vacaciones): APesos {
    val c = cuentasEfectivo(ctx, v.moneda)
    return APesos(c.pesosAca.takeIf { it > 0 } ?: v.cambio, c.dolar.takeIf { it > 0 } ?: v.dolar)
}

/** 🇦🇷 Con qué se pasa a pesos argentinos lo que se muestra en otra moneda. Lo pone App para todas las pantallas. */
val LocalAPesos = compositionLocalOf<APesos?> { null }

/** "🇦🇷 $ 52.500": lo mismo en pesos argentinos, para poner abajo y en chiquito. null = ya está en pesos, o falta la cotización. */
@Composable
fun enAr(n: Double, moneda: String): String? =
    if (moneda == "ARS" || moneda.isEmpty()) null else LocalAPesos.current?.de(n, moneda)?.takeIf { it != 0.0 }?.let { arTxt(it) }
fun arTxt(pesos: Double) = "🇦🇷 " + (if (pesos < 0) "−" else "") + dinero(Math.round(Math.abs(pesos)).toDouble())

/** Lo que se está anotando: un gasto nuevo de un tipo, una parada del plan o uno ya anotado ([indice]). */
private data class Edicion(val tipo: Tipo, val parada: Parada? = null, val indice: Int = -1)

@Composable
fun PantallaCamino(v: Vacaciones, hoy: String, anotados: List<Anotado>, alGuardar: (List<Anotado>) -> Unit,
                   bolsillo: Bolsillo, alGuardarBolsillo: (Bolsillo) -> Unit, alVolver: () -> Unit, abrirProxima: Boolean = false,
                   sincro: Sincro? = null,
                   /** Lo guardado tal cual, sin la plata del fondo: si no, al anotar un cambio el fondo quedaba fijo. */
                   guardado: Bolsillo = bolsillo,
                   /** 🚗 En auto, esto va adentro de la pantalla de la ruta: recibe las paradas y lo anotado. */
                   ruta: (@Composable (Paradas, @Composable () -> Unit) -> Unit)? = null) {
    val k = LocalColores.current
    val aPesos = aPesosDelViaje(v)
    val paradas = remember(v) { EnElCamino.paradas(v) }
    val hechas = anotados.withIndex().filter { it.value.parada.isNotEmpty() }.associate { it.value.parada to it }
    val proxima = paradas.firstOrNull { it.id !in hechas }
    val dia = EnElCamino.diaDelViaje(v, hoy)
    val monedas = listOf("ARS", v.moneda, "USD").distinct()
    var editando by remember { mutableStateOf<Edicion?>(null) }
    var cambiando by remember { mutableStateOf(false) }
    var saliendo by remember { mutableStateOf(false) }

    fun abrir(p: Parada) {
        val h = hechas[p.id]
        editando = if (h != null) Edicion(p.tipo, p, h.index) else Edicion(p.tipo, p)
    }

    LaunchedEffect(Unit) { if (abrirProxima) proxima?.let { abrir(it) } }

    val anotar: @Composable () -> Unit = {
        Caja {
            Etiqueta("Anotar lo real")
            Tipo.entries.chunked(3).forEach { fila ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fila.forEach { t -> Opcion(t.icono, t.nombre, null, false, Modifier.weight(1f)) { editando = Edicion(t) } }
                }
            }
        }
    }
    val lasParadas: @Composable () -> Unit = {
        if (paradas.isNotEmpty()) Caja {
            Etiqueta("Las paradas del plan")
            paradas.forEachIndexed { i, p ->
                FilaParada(p, hechas[p.id]?.value, p == proxima, aPesos, linea = i < paradas.lastIndex) { abrir(p) }
            }
        }
    }
    val loAnotado: @Composable () -> Unit = {
        if (anotados.isNotEmpty()) Caja {
            Etiqueta("Lo anotado")
            anotados.withIndex().reversed().forEach { (i, a) ->
                val t = Tipo.de(a.tipoReal) ?: Tipo.OTRO
                Fila("${if (a.esAlojamiento) "🏡" else t.icono} ${a.n}", if (a.monto > 0) montoMoneda(a.monto, a.moneda) else "no hizo falta",
                    listOfNotNull(Fechas.diaYMes(a.fecha), a.litros.takeIf { it > 0 }?.let { "${litrosTxt(it)} L" },
                        if (a.mariela) "💳 $TARJETA_MARIELA" else null,
                        /* 👫 si viajan de a dos: si ya le llegó al otro */
                        sincro?.let { s -> if (a.id in s.pendientes) "⏳ esperando señal" else "✓ compartido" }).joinToString(" · "),
                    montoAbajo = arTxt(a.pesos).takeIf { a.moneda != "ARS" && a.pesos > 0 },
                    linea = i > 0, izquierda = caritaDe(a.quien, sincro)) { editando = Edicion(t, paradas.firstOrNull { it.id == a.parada }, i) }
            }
        }
    }
    /** Queda anotada con lo que dice el plan (el primer tanque, con la tarjeta de Mariela si así lo eligieron). */
    fun pagar(p: Parada) {
        val mariela = p.id == EnElCamino.SALIDA && v.tanqueMariela
        alGuardar(anotados + Anotado(p.titulo, p.monto, p.moneda, if (mariela) pesosConTarjeta(v, p.monto, p.moneda) else aPesos.de(p.monto, p.moneda), hoy, p.tipo.clave,
            Math.round(p.litros * 10) / 10.0, p.id, mariela = mariela, vence = if (mariela) com.miplata.kotlin.nucleo.LeDebo.venceDe(hoy) else ""))
    }

    if (ruta != null) ruta(Paradas(paradas, hechas.mapValues { it.value.value }, aPesos::de, ::abrir, ::pagar) { p -> alGuardar(anotados.filter { it.parada != p.id }) }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            anotar()
            if (paradas.size > 12) lasParadas()
            TarjetaBolsillo(v, monedas, bolsillo, anotados, alCambie = { cambiando = true }, alSalgo = { saliendo = true })
            PlanContraReal(v, anotados)
            loAnotado()
        }
    } else {
    Cabecera("En el camino", when {
        dia != null -> "Día $dia de ${v.diasViaje + 1} · anotá lo que va pasando"
        v.fechaIda.isNotBlank() && v.diasHasta(hoy) != null -> "Arranca el ${Fechas.diaYMes(v.fechaIda)} · ya lo podés mirar"
        else -> "Lo real contra el plan"
    }, alVolver)
    /* 👫 si viajan de a dos: cómo está la conexión (en la cordillera, "sin señal": se manda solo después) */
    sincro?.let { CartelCompartido(it) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        /* ---- 🧭 lo que toca ahora ---- */
        TarjetaProxima(v, dia, proxima, aPesos, todasHechas = paradas.isNotEmpty() && proxima == null) { proxima?.let { abrir(it) } }

        anotar()
        lasParadas()

        /* ---- 👛 plata en el bolsillo ---- */
        TarjetaBolsillo(v, monedas, bolsillo, anotados, alCambie = { cambiando = true }, alSalgo = { saliendo = true })

        /* ---- 📊 plan vs. real ---- */
        PlanContraReal(v, anotados)

        loAnotado()
    }
    }

    editando?.let { ed ->
        DialogoReal(ed, anotados.getOrNull(ed.indice), v, monedas, aPesos, hoy,
            alGuardar = { a -> alGuardar(if (ed.indice < 0) anotados + a else anotados.mapIndexed { j, x -> if (j == ed.indice) a else x }); editando = null },
            alQuitar = if (ed.indice >= 0) ({ alGuardar(anotados.filterIndexed { j, _ -> j != ed.indice }); editando = null }) else null,
            alCerrar = { editando = null })
    }
    if (cambiando) DialogoCambie(monedas, hoy, alGuardar = { c -> alGuardarBolsillo(guardado.conCambio(c)); cambiando = false },
        alCerrar = { cambiando = false })
    if (saliendo) DialogoSalgo(monedas, EnElCamino.bolsillo(bolsillo.inicio, anotados.salioDe(bolsillo), bolsillo.cambios),
        alGuardar = { tienen ->
            val b = guardado.copy(contado = true)
            alGuardarBolsillo(b.copy(inicio = com.miplata.kotlin.nucleo.LoQueQueda.inicioPara(tienen, anotados.salioDe(b), b.cambios))); saliendo = false
        }, alCerrar = { saliendo = false })
}

private fun litrosTxt(l: Double) = if (l % 1.0 == 0.0) l.toLong().toString() else "%.1f".format(l).replace('.', ',')

/** La tarjeta del atardecer: el día del viaje, de dónde a dónde y la próxima parada del plan con su botón. */
@Composable
fun TarjetaProxima(v: Vacaciones, dia: Int?, proxima: Parada?, aPesos: APesos, todasHechas: Boolean, alVerTodo: (() -> Unit)? = null, alAnotar: () -> Unit) {
    val blanco = Color.White
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).atardecer().then(if (alVerTodo != null) Modifier.clickable(onClick = alVerTodo) else Modifier).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("🚗 EN EL CAMINO" + (dia?.let { " · DÍA $it DE ${v.diasViaje + 1}" } ?: ""), color = blanco.copy(alpha = 0.92f),
            fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        Text("${Ruta.corto(v.desde).substringBefore(',')} → ${Ruta.corto(v.destino).substringBefore(',')}", color = blanco,
            fontSize = 22.sp, fontWeight = FontWeight.Black)
        when {
            proxima != null -> {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(blanco.copy(alpha = 0.2f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(proxima.tipo.icono, fontSize = 28.sp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Próximo: ${proxima.titulo}", color = blanco, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        Text(planTxt(proxima, aPesos), color = blanco.copy(alpha = 0.95f), fontSize = 13.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(blanco).clickable(onClick = alAnotar).padding(11.dp),
                    contentAlignment = Alignment.Center) {
                    Text(if (proxima.tipo == Tipo.NAFTA) "✓ Ya cargué · anotar" else "✓ Ya pagué · anotar", color = Color(0xFFB3352F),
                        fontWeight = FontWeight.Black, fontSize = 15.sp)
                }
            }
            todasHechas -> Text("✓ Hiciste todas las paradas del plan. ¡Bienvenidos a casa!", color = blanco, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            else -> Text("Anotá lo que van gastando y fijate cómo vienen contra el plan.", color = blanco, fontSize = 14.sp)
        }
        if (alVerTodo != null) Text("Ver todo: anotar, plan vs. real y la plata ›", color = blanco, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

/** "plan: 9 L ≈ $ 14.400" / "plan: CLP 2.400 en efectivo (≈ $ 4.440)" */
private fun planTxt(p: Parada, aPesos: APesos): String = when {
    p.tipo == Tipo.NAFTA && p.litros > 0 -> "plan: ${Math.round(p.litros)} L" + (if (p.monto > 0) " ≈ ${montoMoneda(p.monto, p.moneda)}" else "") +
        if (p.moneda != "ARS" && p.monto > 0) " (${arTxt(aPesos.de(p.monto, p.moneda))})" else ""
    p.monto > 0 -> "plan: ${montoMoneda(p.monto, p.moneda)} en efectivo" + if (p.moneda != "ARS") " (${arTxt(aPesos.de(p.monto, p.moneda))})" else ""
    else -> p.detalle
}

/** Un renglón de las paradas: el circulito (✓ hecha, ícono = la próxima, vacío = falta), qué es y cuánto. */
@Composable
private fun FilaParada(p: Parada, hecha: Anotado?, esProxima: Boolean, aPesos: APesos, linea: Boolean, alTocar: () -> Unit) {
    val k = LocalColores.current
    val rosa = CORAL
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).then(when {
                hecha != null -> Modifier.background(k.bien)
                esProxima -> Modifier.background(rosa)
                else -> Modifier.border(2.dp, k.linea, CircleShape)
            }), contentAlignment = Alignment.Center) {
                when {
                    hecha != null -> Text("✓", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
                    esProxima -> Text(p.tipo.icono, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(p.titulo + if (p.vuelta) " ↩" else "", fontSize = 14.5.sp, color = k.texto)
                Text(when {
                    hecha == null -> planTxt(p, aPesos)
                    hecha.monto <= 0 -> "no hizo falta"
                    else -> listOfNotNull(Fechas.diaYMes(hecha.fecha), hecha.litros.takeIf { it > 0 }?.let { "${litrosTxt(it)} L" },
                        "plan ${montoMoneda(p.monto, p.moneda)}".takeIf { p.monto > 0 }, if (hecha.mariela) "💳 $TARJETA_MARIELA" else null).joinToString(" · ")
                }, fontSize = 12.sp, color = k.suave, lineHeight = 15.sp)
            }
            Spacer(Modifier.width(8.dp))
            when {
                hecha != null && hecha.monto > 0 -> Column(horizontalAlignment = Alignment.End) {
                    Text(montoMoneda(hecha.monto, hecha.moneda), fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp,
                        color = if (p.monto > 0 && hecha.pesos > aPesos.de(p.monto, p.moneda) * 1.02) k.rojo else k.bien)
                    if (hecha.moneda != "ARS" && hecha.pesos > 0) Text(arTxt(hecha.pesos), fontSize = 12.sp, color = k.suave)
                }
                hecha != null -> Text("—", color = k.suave)
                esProxima -> Text("ahora", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = k.texto)
                p.monto > 0 -> Text(montoMoneda(p.monto, p.moneda), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = k.texto)
            }
        }
        if (linea) Box(Modifier.fillMaxWidth().height(1.dp).background(k.linea))
    }
}

/** 👛 Cuánto efectivo les queda de cada moneda: con lo que salieron + lo que cambiaron − lo que anotaron. */
@Composable
private fun TarjetaBolsillo(v: Vacaciones, monedas: List<String>, b: Bolsillo, anotados: List<Anotado>, alCambie: () -> Unit, alSalgo: () -> Unit) {
    val k = LocalColores.current
    Caja {
        Etiqueta("👛 Plata en el bolsillo", ayuda = "Es el efectivo que les tendría que quedar de cada moneda:\n\n" +
            "la plata del fondo\n+ lo que recibieron al cambiar plata\n− lo que dieron al cambiar\n− todo lo que anotaron en esa moneda (menos lo de la tarjeta de Mariela).\n\n" +
            "Si no coincide con lo que tienen, contá la plata y ponela en \"Corregir lo que tenemos\": la app acomoda la cuenta sola.")
        if (b.inicio.isEmpty() && !b.contado) {
            Text("Cargá con cuánta plata en efectivo salen de cada moneda y te voy diciendo cuánto les queda.", fontSize = 13.sp, color = k.suave)
            BotonFuerte("💵 Cuánta plata tenemos") { alSalgo() }
        } else {
            val queda = EnElCamino.bolsillo(b.inicio, anotados.salioDe(b), b.cambios)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                monedas.filter { (queda[it] ?: 0.0) != 0.0 || it in b.inicio }.forEach { m ->
                    val n = queda[m] ?: 0.0
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(k.campo).padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(montoMoneda(n, m), fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, color = if (n < 0) k.rojo else k.texto,
                            maxLines = 1, textAlign = TextAlign.Center)
                        Text(when (m) { "ARS" -> "pesos"; "USD" -> "dólares"; else -> Divisas.moneda(m).nombre.lowercase() }, fontSize = 12.sp,
                            color = k.suave, fontWeight = FontWeight.Bold, maxLines = 1)
                        enAr(n, m)?.let { Text(it, fontSize = 11.5.sp, color = k.suave, maxLines = 1) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonSuave("💱 Cambié plata", Modifier.weight(1f)) { alCambie() }
                BotonSuave("✏️ Corregir lo que tenemos", Modifier.weight(1f)) { alSalgo() }
            }
            if (b.cambios.isNotEmpty()) Text(b.cambios.joinToString("\n") { "💱 ${Fechas.diaYMes(it.fecha)}: ${montoMoneda(it.montoDe, it.de)} → ${montoMoneda(it.montoA, it.a)}" },
                fontSize = 12.sp, color = k.suave)
        }
    }
}

/** 📊 Cada rubro: lo real contra el plan (en pesos, en efectivo), con su barrita. Verde si van bien, rosa si se pasaron. */
@Composable
private fun PlanContraReal(v: Vacaciones, anotados: List<Anotado>) {
    val k = LocalColores.current
    val reales = anotados.delBolsillo().filter { it.monto > 0 }.map { it.tipoReal to it.pesos }
    val rubros = remember(v, anotados) { EnElCamino.comparar(v, reales) }
    if (rubros.isEmpty()) return
    val conMariela = anotados.filter { it.mariela }.sumOf { it.pesos }
    val totalPlan = v.copy(conTarjeta = false).total
    val gastado = reales.sumOf { it.second }
    Caja {
        Etiqueta("📊 Plan vs. real", ayuda = "El plan es lo que calculó la app pagando todo en efectivo.\n\n" +
            "Lo real es lo que fuiste anotando, pasado a pesos: los pesos chilenos al precio de la casa de cambio de acá y los dólares al oficial.\n\n" +
            "El súper se cuenta junto con la comida. Lo que paga Mariela con su tarjeta no se cuenta acá." +
            (if (v.imprevistos > 0) " El total del plan incluye los imprevistos." else ""))
        rubros.forEachIndexed { i, r ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.icono} ${r.nombre}", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = k.texto, modifier = Modifier.weight(1f))
                    Text(if (r.real > 0) dinero(r.real) else "—", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                        color = when { r.real <= 0 -> k.suave; r.pasado -> k.rojo; else -> k.bien })
                }
                Spacer(Modifier.height(5.dp))
                Barra(if (r.plan > 0) (r.real / r.plan).toFloat() else if (r.real > 0) 1f else 0f, if (r.pasado) k.rojo else k.bien)
                Text(when {
                    r.plan <= 0 -> "no estaba en el plan"
                    r.real <= 0 -> "plan ${dinero(r.plan)} · todavía nada"
                    r.pasado -> "plan ${dinero(r.plan)} · te pasaste ${dinero(-r.sobra)}"
                    else -> "plan ${dinero(r.plan)} · quedan ${dinero(r.sobra)}"
                }, fontSize = 12.sp, color = k.suave, modifier = Modifier.padding(top = 3.dp))
            }
            if (i < rubros.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(k.linea))
        }
    }
    Caja {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Total gastado", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = k.texto)
                Text("de ${dinero(totalPlan)} del plan", fontSize = 12.5.sp, color = k.suave)
            }
            Text(dinero(gastado), fontWeight = FontWeight.Black, fontSize = 22.sp, color = if (gastado > totalPlan) k.rojo else k.bien)
        }
        if (conMariela > 0) Fila("💳 Con la tarjeta de Mariela", dinero(conMariela), "aparte: se lo devolvés cuando llega el resumen", linea = false)
    }
}

/** El cartel para anotar lo real: los litros (si es nafta), cuánto pagaste y en qué moneda, y cómo te fue contra el plan. */
@Composable
private fun DialogoReal(ed: Edicion, a: Anotado?, v: Vacaciones, monedas: List<String>, aPesos: APesos, hoy: String,
                        alGuardar: (Anotado) -> Unit, alQuitar: (() -> Unit)?, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val p = ed.parada
    val tipo = Tipo.de(a?.tipoReal ?: "") ?: ed.tipo
    var tipoElegido by remember { mutableStateOf(tipo) }
    var n by remember { mutableStateOf(a?.n ?: "") }
    var litros by remember { mutableStateOf(a?.litros?.let { textoMonto(it) } ?: "") }
    var m by remember { mutableStateOf(a?.monto?.let { textoMonto(it) } ?: "") }
    var mon by remember { mutableStateOf(a?.moneda ?: p?.moneda ?: if (tipo == Tipo.NAFTA) "ARS" else v.moneda) }
    var camara by remember { mutableStateOf(false) }
    val monto = aNumero(m)
    var mariela by remember { mutableStateOf(a?.mariela ?: (p?.id == EnElCamino.SALIDA && v.tanqueMariela)) }
    var vence by remember { mutableStateOf(a?.vence?.ifEmpty { null } ?: com.miplata.kotlin.nucleo.LeDebo.venceDe(a?.fecha ?: hoy)) }
    fun enPesos(x: Double) = if (mariela) pesosConTarjeta(v, x, mon) else aPesos.de(x, mon)
    val pesos = enPesos(monto)
    val esNafta = tipoElegido == Tipo.NAFTA

    fun guardar(montoFinal: Double) {
        val nombre = n.trim().ifBlank { p?.titulo ?: tipoElegido.nombre }
        alGuardar(Anotado(nombre, montoFinal, mon, enPesos(montoFinal), a?.fecha ?: hoy, tipoElegido.clave,
            if (esNafta) aNumero(litros) else 0.0, p?.id ?: a?.parada ?: "", a?.id ?: "", a?.quien ?: "",
            mariela && montoFinal > 0, if (mariela && montoFinal > 0) vence else ""))
    }

    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("${tipoElegido.icono} ${p?.titulo ?: if (a != null) "Lo anotado" else tipoElegido.nombre}", fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (p != null && p.monto > 0) Text("📋 " + planTxt(p, aPesos).replaceFirstChar { it.uppercase() }, fontSize = 13.5.sp, color = k.texto,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(k.campo).padding(10.dp))
            if (p == null && a != null) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScrollSeguro()) {
                Tipo.entries.forEach { t -> FilterChip(t == tipoElegido, { tipoElegido = t }, { Text("${t.icono} ${t.nombre}", fontSize = 12.sp) }) }
            }
            if (p == null) OutlinedTextField(n, { n = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(if (esNafta) "¿Dónde? (ej: YPF Uspallata)" else "¿En qué? (ej: Jumbo, cena)") })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                monedas.forEach { c -> Opcion(Divisas.moneda(c).bandera, c, null, mon == c, Modifier.weight(1f)) { mon = c } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (esNafta) CampoMonto(litros, { litros = it }, "Litros", Modifier.weight(0.8f), prefijo = "L")
                CampoMonto(m, { m = it }, "Pagaste", Modifier.weight(1.2f), prefijo = Divisas.moneda(mon).simbolo)
                if (mon != "ARS") Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(k.campo).clickable { camara = true },
                    contentAlignment = Alignment.Center) { Text("📷", fontSize = 22.sp) }
            }
            if (mon != "ARS" && monto > 0) Text(if (pesos > 0) "${arTxt(pesos)} " + (if (mariela) "con la tarjeta (+30%)" else "en efectivo") else "Falta la cotización: lo anoto sin pasarlo a pesos.",
                fontSize = 12.5.sp, color = k.suave)
            QuienPago(mariela, { mariela = it }, vence, { vence = it }, pesos, mon)
            /* cómo te fue contra el plan */
            if (p != null && p.monto > 0 && monto > 0) {
                val plan = aPesos.de(p.monto, p.moneda)
                val dif = pesos - plan
                val porque = if (esNafta && aNumero(litros) > 0 && p.litros > 0) {
                    val l = aNumero(litros); val dl = l - p.litros
                    val porLitro = monto / l
                    val litroPlan = p.monto / p.litros
                    listOfNotNull(
                        if (Math.abs(dl) >= 0.5) "cargaste ${litrosTxt(Math.abs(Math.round(dl * 10) / 10.0))} L ${if (dl > 0) "más" else "menos"}" else null,
                        if (Math.abs(porLitro - litroPlan) >= 1) "el litro estaba a ${montoMoneda(porLitro, mon)}" else null
                    ).joinToString(" y ").takeIf { it.isNotBlank() }
                } else null
                val bien = dif <= plan * 0.02
                Text(if (Math.abs(dif) < 1) "Justo lo del plan 👌" else
                    "Gastaste ${dinero(Math.abs(dif))} ${if (dif > 0) "más" else "menos"} que el plan" + (porque?.let { ": $it." } ?: "."),
                    fontSize = 13.5.sp, color = k.texto,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background((if (bien) k.bien else k.naranja).copy(alpha = 0.14f)).padding(10.dp))
            }
        } },
        confirmButton = { TextButton(onClick = { if (monto > 0) guardar(monto) }) { Text("Guardar", fontWeight = FontWeight.Bold) } },
        dismissButton = { Row {
            if (alQuitar != null) TextButton(onClick = alQuitar) { Text("Quitar", color = k.rojo) }
            else if (p != null) TextButton(onClick = { guardar(0.0) }) { Text("No hizo falta") }
            TextButton(onClick = alCerrar) { Text("Cancelar") }
        } })

    if (camara) CamaraPrecios(mon, alCerrar = { camara = false }, alAnotar = { _, leido, _, _ -> m = textoMonto(leido); camara = false })
}

/** 💱 Cambiaron plata en el camino (ej: dólares por pesos chilenos en Viña). */
@Composable
fun DialogoCambie(monedas: List<String>, hoy: String, alGuardar: (EnElCamino.Cambio) -> Unit, alCerrar: () -> Unit, sugerido: EnElCamino.Cambio? = null) {
    val k = LocalColores.current
    var de by remember { mutableStateOf(sugerido?.de ?: if ("USD" in monedas) "USD" else "ARS") }
    var a by remember { mutableStateOf(sugerido?.a ?: monedas.firstOrNull { it != "ARS" && it != "USD" } ?: "ARS") }
    var md by remember { mutableStateOf(sugerido?.montoDe?.takeIf { it > 0 }?.let { textoMonto(it) } ?: "") }
    var ma by remember { mutableStateOf(sugerido?.montoA?.takeIf { it > 0 }?.let { textoMonto(it) } ?: "") }
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("💱 Cambié plata", fontWeight = FontWeight.Bold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Di", fontSize = 12.sp, color = k.suave, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { monedas.forEach { c -> Opcion("", c, null, de == c, Modifier.weight(1f)) { de = c } } }
            CampoMonto(md, { md = it }, "Cuánto di", prefijo = Divisas.moneda(de).simbolo)
            Text("Recibí", fontSize = 12.sp, color = k.suave, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { monedas.forEach { c -> Opcion("", c, null, a == c, Modifier.weight(1f)) { a = c } } }
            CampoMonto(ma, { ma = it }, "Cuánto recibí", prefijo = Divisas.moneda(a).simbolo)
            if (aNumero(md) > 0 && aNumero(ma) > 0 && de == "USD" && a != "USD")
                Text("Te dieron ${montoMoneda(aNumero(ma) / aNumero(md), a)} por dólar.", fontSize = 12.5.sp, color = k.suave)
        } },
        confirmButton = { TextButton(onClick = { if (aNumero(md) > 0 && aNumero(ma) > 0 && de != a) alGuardar(EnElCamino.Cambio(de, aNumero(md), a, aNumero(ma), hoy)) }) {
            Text("Guardar", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}

/** 💵 Lo que tienen ahora de cada moneda (viene completado con lo que calcula la app). */
@Composable
internal fun DialogoSalgo(monedas: List<String>, inicial: Map<String, Double>, alGuardar: (Map<String, Double>) -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val valores = remember { mutableStateMapOf<String, String>().apply { monedas.forEach { put(it, inicial[it]?.let { n -> textoMonto(Math.round(n).toDouble()) } ?: "") } } }
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("💵 Cuánta plata tenemos", fontWeight = FontWeight.Bold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Contá lo que tienen AHORA de cada moneda y ponelo acá. No hace falta restar nada: lo que ya compraron o pagaron lo tiene en cuenta la app.",
                fontSize = 13.sp, color = k.suave)
            monedas.forEach { c ->
                CampoMonto(valores[c] ?: "", { valores[c] = it }, when (c) { "ARS" -> "Pesos"; "USD" -> "Dólares"; else -> Divisas.moneda(c).nombre },
                    prefijo = Divisas.moneda(c).simbolo)
            }
        } },
        confirmButton = { TextButton(onClick = { alGuardar(monedas.associateWith { aNumero(valores[it] ?: "") }.filterValues { it > 0 }) }) {
            Text("Guardar", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}
