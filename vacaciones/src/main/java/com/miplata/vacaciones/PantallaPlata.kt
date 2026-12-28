package com.miplata.vacaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.EnElCamino
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.PlataDelViaje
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

/* 💰 5 · La plata: lo que tienen igual que el banco, cómo lo llevan y cuánto da por día. Abajo, plegado: los pasos,
   quién puso cuánto y lo que sale el viaje según el plan. Tu aguinaldo se lee solo de Mi plata;
   lo de tu pareja (u otro ahorro) se carga acá, sin tocar tus cuentas de Mi plata. */

private val COLORES_APORTE = listOf(Color(0xFFFF7A59), Color(0xFFA66BFF), Color(0xFF3B82F6), Color(0xFF10B981), Color(0xFFF59E0B))

@Composable
fun PantallaPlata(e: EstadoViaje, v: Vacaciones, fondo: Fondo, aguinaldo: Double?, hoy: String, alCambiar: (Fondo) -> Unit, alVolver: () -> Unit,
                  alDondeCargar: (() -> Unit)? = null, precios: com.miplata.kotlin.nucleo.PreciosDestino.Lista? = null,
                  alTanque: (Boolean) -> Unit = { e.tanqueMariela = it },
                  plata: LaPlata, bolsillo: Bolsillo, anotados: List<Anotado>,
                  /** Anotaron un cambio de plata; true = tocaron "Ya compré". */
                  alCambie: (EnElCamino.Cambio, Boolean) -> Unit,
                  alTener: (Map<String, Double>) -> Unit,
                  /** Borrar un cambio de plata que no hicieron. */
                  alQuitarCambio: (EnElCamino.Cambio) -> Unit,
                  /** Eligieron cambiar dólares al cruzar (true) o comprar acá la plata de allá. */
                  alCambiarAlla: (Boolean) -> Unit,
                  /** Corrigieron cuánto van a comprar de una moneda (0 = nada). */
                  alFaltar: (String, Double) -> Unit,
                  /** Ya tienen (o no) lo de los peajes y la bencina de la vuelta. */
                  alVolverListo: (Boolean) -> Unit = {}) {
    val pg = plata.pg
    var comprando by remember { mutableStateOf<PlataDelViaje.Compra?>(null) }
    var cambiando by remember { mutableStateOf(false) }
    var quitando by remember { mutableStateOf<EnElCamino.Cambio?>(null) }
    /* un viaje a otro país con su moneda: ahí la plata se separa por para qué sirve */
    val afuera = pg != null || faltaLaPlata(v, pg)
    val k = LocalColores.current
    var detalle by remember { mutableStateOf<Vacaciones.Parte?>(null) }   // 🔍 la ventanita de Comida o Salidas
    var editando by remember { mutableStateOf<Int?>(null) }   // índice del aporte; -1 = uno nuevo

    val plan = plata.plan
    var sobre by remember { mutableStateOf<String?>(null) }      // el sobre abierto
    var corregir by remember { mutableStateOf<String?>(null) }   // la moneda que están corrigiendo
    Cabecera(if (plan == null) "La plata" else if (plan.alcanza) "La plata alcanza" else "Falta un poco de plata",
        if (pg != null) "Un sobre para cada cosa." else if (afuera) "Lo que tenés y cómo lo llevás." else "¿Alcanza para todo?", alVolver)
    val ctxS = androidx.compose.ui.platform.LocalContext.current
    val libre = remember(v, fondo.total) { com.miplata.kotlin.nucleo.PlataLibre.calcular(v, fondo.total) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (afuera) {
            CajaParaVolver(plata, hoy, corta = false, alListo = alVolverListo)
            if (pg == null) CajaFaltaPlata(v, alTener)
            else {
                Sobre(SOBRE_DOLARES, "Dólares,\npara gastar allá", dolaresTxt(pg.dolares), enAr(pg.dolares, "USD")) { sobre = "USD" }
                if (pg.local != 0.0) Sobre(SOBRE_CHILENOS, "${nombreDe(pg.moneda)},\npara gastar allá", (if (pg.local < 0) "−" else "") + montoMoneda(Math.abs(pg.local), pg.moneda), enAr(pg.local, pg.moneda)) { sobre = pg.moneda }
                if (pg.vuelta > 0) Sobre(SOBRE_VUELTA, if (pg.local > 0) "Separado de eso,\npara volver" else "De esos dólares,\npara volver", montoMoneda(pg.redondo(pg.vuelta), pg.moneda), enArDe(pg, pg.vuelta)) { sobre = "vuelta" }
                Sobre(SOBRE_CUENTA, "Pesos argentinos,\npara la nafta de acá", dinero(plata.pesos.total)) { sobre = "ARS" }
            }
            if (plan != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(TINTA).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (plan.alcanza) "Sobran para imprevistos" else "Para llegar a todo faltan", Modifier.weight(1f), color = Color.White, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
                    Text(usd(plan.enDolares(Math.abs(plan.sobra)) + if (plan.alcanza || plan.sobra * -1 / plan.porDolar % 1 < 1e-6) 0 else 1), color = SOL, fontSize = 31.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                }
                Text("Gastan ${montoMoneda(plan.gastan, plan.moneda)} en todo el viaje: peajes, comida, micro, paseos y la vuelta.", color = ESPUMA, fontSize = 14.5.sp, lineHeight = 19.sp)
            } else CajaPorDia(plata, corta = false)
            if (pg != null) {
                /* si todavía falta comprar algo queda abierto: hay que tocar "Ya compré" */
                val aComprar = plata.antesDeSalir && plata.faltan.isNotEmpty()
                Desplegable("✏️ Corregir lo que tenemos", abiertoAlEmpezar = aComprar) {
                    LoQueTenes(plata, alCorregir = { corregir = it }, alFaltar = alFaltar, alCambiarAlla = alCambiarAlla) { comprando = it }
                }
            }
            BotonEscena("⇄ Cambié plata", TINTA, Color.White) { cambiando = true }
            anotados.firstOrNull { it.esAlojamiento && it.monto > 0 }?.let { a ->
                Caja { Fila("✅ Alojamiento, ya pagado", montoMoneda(a.monto, a.moneda), "no hay que guardar nada más para eso", linea = false,
                    montoAbajo = arTxt(a.pesos).takeIf { a.moneda != "ARS" && a.pesos > 0 }) }
            }
            Desplegable("📜 Los movimientos") { LosPasos(bolsillo, anotados) { quitando = it } }
        } else {
            TarjetaDisponible(libre, v, corta = false)
            CajaFondo(fondo, v, hoy)
        }
        Desplegable("👥 Quién puso la plata", abiertoAlEmpezar = !afuera || fondo.total <= 0) {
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
        Desplegable("📋 Cuánto sale el viaje, según el plan", abiertoAlEmpezar = !afuera) {
            val partes = v.desglose()
            if (partes.isEmpty()) Text("Todavía no hay gastos cargados.", fontSize = 14.sp, color = k.suave)
            /* 🇦🇷 pesos y, abajo, 🇨🇱 lo mismo en la moneda de allá (al cambio del viaje) */
            val moA = Divisas.moneda(v.moneda)
            val conAlla = v.fuera && v.moneda != "ARS" && v.moneda != "USD" && v.cambio > 0
            fun ar(n: Double) = if (conAlla) "🇦🇷 " + dinero(n) else dinero(n)
            fun alla(n: Double) = if (conAlla && pg != null && VerEn.dolares(ctxS)) "🇺🇸 " + dolaresTxt(n / v.cambio / pg.porDolar)
                else if (conAlla) "${moA.bandera} " + montoMoneda(Math.round(n / v.cambio).toDouble(), v.moneda) else null
            partes.forEachIndexed { i, p ->
                /* ⛽ la nafta y la bencina abren "Dónde cargar" (ida y vuelta, en el mapa) */
                val esNafta = p.nombre == "Nafta en Argentina" || p.nombre == "Nafta" || p.nombre == "Bencina allá"
                val conDetalle = p.nombre == "Comida" || p.nombre == "Salidas y paseos"
                /* 🇦🇷 que no se confundan los pesos argentinos con los de allá: bandera y, en comida y salidas, lo mismo por día allá */
                val textoDetalle = if (!conAlla) p.detalle else p.detalle.replace(Regex("(?<![A-Z])\\$ "), "🇦🇷 \\$ ").let { d ->
                    val dias = if (p.nombre == "Comida") v.diasViaje else v.dias.coerceAtLeast(1)
                    if (conDetalle && dias > 0) d.replaceFirst(" por día", " por día (${moA.bandera} " +
                        montoMoneda(Math.round(p.pesos / dias / v.cambio).toDouble(), v.moneda) + ")") else d
                }
                val tocar = if (esNafta && v.enAuto) alDondeCargar else if (conDetalle) ({ detalle = p }) else null
                Fila("${p.icono} ${p.nombre}" + (if (tocar != null) "  ›" else ""), ar(p.pesos),
                    if (esNafta && tocar != null) "📍 tocá para ver dónde cargar" + textoDetalle.takeIf { it.isNotBlank() && it.length < 50 }?.let { " · $it" }.orEmpty()
                    else if (conDetalle) textoDetalle.takeIf { it.length < 90 }.orEmpty().let { if (it.isBlank()) "🔍 tocá para ver en qué" else "$it\n🔍 tocá para ver en qué" }
                    else textoDetalle.takeIf { it.length < 80 }, montoAbajo = alla(p.pesos),
                    alQuitar = if (p.icono == "🧯") ({ e.sacarImprevistos() }) else null, alTocar = tocar)
            }
            VolverImprevistos(e)
            detalle?.let { d ->
                if (d.nombre == "Comida") DetalleComida(v, d.pesos, precios) { detalle = null }
                else DetalleSalidas(v, d.pesos, precios) { detalle = null }
            }
            if (partes.isNotEmpty()) Fila("Total del viaje", ar(v.total), "todo lo de arriba sumado", grande = true, linea = false, montoAbajo = alla(v.total))
        }
        TarjetaPrimerTanque(v, e.tanqueMariela, alTanque)
    }

    /* ✉️ lo que hay adentro de cada sobre */
    if (pg != null) sobre?.let { cual ->
        val cerrar = { sobre = null }
        val editar: Pair<String, () -> Unit>? = if (cual == "vuelta") null else "✏️ Corregir" to { sobre = null; corregir = cual }
        when (cual) {
            "USD" -> Ventanita("Los dólares", "Van en billetes y se cambian allá.", cerrar, editar) {
                Linea("Tienen", dolaresTxt(pg.dolares), enAr(pg.dolares, "USD").orEmpty())
                Linea("A ${montoMoneda(pg.porDolar, pg.moneda)} por dólar", montoMoneda(pg.redondo(pg.dolaresAlla), pg.moneda))
                if (pg.ida > 0) Linea("Para los peajes de ida", montoMoneda(pg.redondo(pg.ida), pg.moneda))
                if (pg.vuelta > 0) Linea("Para volver", montoMoneda(pg.redondo(pg.vuelta), pg.moneda))
                if (pg.alojamiento > 0) Linea("Alojamiento sin pagar", montoMoneda(pg.redondo(pg.alojamiento), pg.moneda))
            }
            "vuelta" -> Ventanita("Para volver", "Sale de lo que llevan y no se toca hasta ese día. Va en efectivo.", cerrar, plata.volver?.let { a ->
                (if (a.listo) "Todavía no los tenemos" else "✓ Ya los tenemos") to { alVolverListo(!a.listo); sobre = null } }) {
                val falta = EnElCamino.paradas(v).filter { it.vuelta && it.moneda == pg.moneda && it.id !in anotados.map { a -> a.parada } }
                falta.forEach { Linea(it.titulo, montoMoneda(it.monto, it.moneda)) }
                Linea("Separamos", montoMoneda(pg.redondo(pg.vuelta), pg.moneda), grande = true)
            }
            "ARS" -> Ventanita("Los pesos argentinos", "Solo para el lado argentino. En ${com.miplata.kotlin.nucleo.RutaPorTramo.pais(pg.moneda)} no sirven.", cerrar, editar) {
                Fila("Tienen", dinero(plata.pesos.total)); ParaQueSonLosPesos(plata)
            }
            else -> Ventanita(nombreDe(cual), if (pg.local < 0) "Ya lo pagaron allá, con dólares o tarjeta." else "Para los peajes de ida, que se pagan en efectivo, y para gastar.", cerrar, editar) {
                Linea("Tienen", montoMoneda(pg.local, cual), enAr(pg.local, cual).orEmpty())
            }
        }
    }
    if (pg != null) corregir?.let { mon ->
        val hay = when (mon) { "USD" -> pg.dolares; "ARS" -> plata.pesos.total; else -> pg.local }
        DialogoNumero("${Divisas.moneda(mon).bandera} ¿Cuánto tenés ahora?", if (mon == "ARS") "Argentinos" else nombreDe(mon), mon, hay, "Poné lo mismo que ves en el banco o en la mano.",
            alGuardar = { n -> alTener(quedaPorMoneda(bolsillo, anotados) + (mon to n)); corregir = null }) { corregir = null }
    }
    comprando?.let { c -> DialogoYaCompre(c, plata.donde, hoy, alGuardar = { alCambie(it, true); comprando = null }) { comprando = null } }
    quitando?.let { c ->
        AlertDialog(onDismissRequest = { quitando = null }, containerColor = k.tarjeta,
            title = { Text("¿Borrar esta compra?", fontWeight = FontWeight.Bold) },
            text = { Text("Se restan ${montoMoneda(c.montoA, c.a)} y vuelven ${montoMoneda(c.montoDe, c.de)}. Borrala solo si no la hiciste de verdad.", fontSize = 15.sp, color = k.texto) },
            confirmButton = { TextButton(onClick = { alQuitarCambio(c); quitando = null }) { Text("Borrar", color = k.rojo, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { quitando = null }) { Text("Cancelar") } })
    }
    if (cambiando) DialogoCambie(listOf("ARS", v.moneda, "USD").distinct(), hoy, alGuardar = { alCambie(it, false); cambiando = false }, alCerrar = { cambiando = false })

    editando?.let { i ->
        val actual = fondo.aportes.getOrNull(i)
        DialogoAporte(actual, aguinaldo, alCerrar = { editando = null },
            alGuardar = { a -> alCambiar(Fondo(if (actual == null) fondo.aportes + a else fondo.aportes.mapIndexed { j, x -> if (j == i) a else x })); editando = null },
            alBorrar = if (actual == null) null else ({ alCambiar(Fondo(fondo.aportes.filterIndexed { j, _ -> j != i })); editando = null }))
    }
}

/** 📜 De dónde sale lo que tienen, paso a paso. */
@Composable
private fun LosPasos(b: Bolsillo, anotados: List<Anotado>, alQuitar: (EnElCamino.Cambio) -> Unit) {
    val inicio = b.inicio.filter { it.value > 0 }
    if (b.contado) Fila("✏️ Contaron la plata", "", "la cuenta quedó acomodada a lo que tenían")
    else if (inicio.isNotEmpty()) Fila("💰 Arrancaron con", inicio.entries.joinToString(" + ") { montoMoneda(it.value, it.key) })
    b.cambios.forEach { c ->
        val compra = c.de == "ARS" && c.montoA > 0
        Fila(if (compra) "💱 Compraron ${montoMoneda(c.montoA, c.a)}" else "⇄ Cambiaron ${montoMoneda(c.montoDe, c.de)}",
            if (compra) "−" + dinero(c.montoDe) else montoMoneda(c.montoA, c.a),
            listOfNotNull(c.fecha.takeIf { it.isNotEmpty() }?.let { "el ${Fechas.diaYMes(it)}" }, if (compra) "a ${montoMoneda(c.montoDe / c.montoA, "ARS")} cada uno" else null).joinToString(", "),
            alQuitar = { alQuitar(c) })
    }
    val gastos = anotados.delBolsillo().filter { it.monto > 0 }
    gastos.filter { it.esAlojamiento }.forEach { Fila("🏠 Pagaron el alojamiento", "−" + montoMoneda(it.monto, it.moneda), "el ${Fechas.diaYMes(it.fecha)}", montoAbajo = arTxt(it.pesos).takeIf { _ -> it.moneda != "ARS" && it.pesos > 0 }) }
    gastos.filter { !it.esAlojamiento }.groupBy { it.moneda }.forEach { (m, l) -> Fila("🧾 Gastos anotados", "−" + montoMoneda(l.sumOf { it.monto }, m), "${l.size} en total", montoAbajo = arTxt(l.sumOf { it.pesos }).takeIf { m != "ARS" }) }
    val queda = quedaPorMoneda(b, anotados).filter { Math.abs(it.value) > 0.5 }
    if (queda.isEmpty()) Fila("Hoy tienen", "$ 0", grande = true, linea = false)
    queda.entries.forEachIndexed { i, (m, n) -> Fila(if (i == 0) "Hoy tienen" else "", montoMoneda(n, m), grande = true, linea = false, montoAbajo = enAr(n, m)) }
}

/** Para viajes en pesos: lo que juntaron contra lo que sale. */
@Composable
private fun CajaFondo(fondo: Fondo, v: Vacaciones, hoy: String) {
    val k = LocalColores.current
    val sobra = fondo.total - v.total
    Caja(fondo = Brush.linearGradient(listOf((if (sobra >= 0) k.bien else k.naranja).copy(alpha = if (k.oscuro) 0.22f else 0.16f), k.tarjeta, k.tarjeta))) {
        Etiqueta("Fondo del viaje")
        Text(dinero(fondo.total), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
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
            } else "💡 Poné la fecha de salida y te digo cuánto juntar.", fontSize = 14.sp, color = k.texto)
        }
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
                fontSize = 14.sp, color = k.naranja)
            if (!deMiPlata) CampoMonto(monto, { monto = it }, "¿Cuánto pone?")
        } },
        confirmButton = { Button(onClick = { alGuardar(Aporte(nombre.trim().ifBlank { "Aporte" }, if (deMiPlata) aguinaldo ?: actual?.monto ?: 0.0 else aNumero(monto), deMiPlata)) }) { Text("Guardar") } },
        dismissButton = { Row {
            if (alBorrar != null) TextButton(onClick = alBorrar) { Text("Quitar", color = k.rojo) }
            TextButton(onClick = alCerrar) { Text("Cancelar") }
        } })
}

