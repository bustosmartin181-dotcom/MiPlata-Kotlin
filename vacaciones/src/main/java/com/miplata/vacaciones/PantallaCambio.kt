package com.miplata.vacaciones

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aDecimal
import com.miplata.kotlin.ui.aDecimalPesos
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.cotizacionesGuardadas
import com.miplata.kotlin.ui.cotizacionVieja
import com.miplata.kotlin.ui.soloEfectivo
import com.miplata.kotlin.ui.ponerSoloEfectivo
import com.miplata.kotlin.ui.horaCotizacion
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.guardarCotizaciones
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.porDolarAlla as cambioDeAlla
import com.miplata.kotlin.ui.textoMonto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* 💱 6 · Cambio: "¿Cuánto me sale?" con los impuestos incluidos y las tres formas de pagar lado a lado.
   Las cotizaciones se traen solas y se pueden corregir a mano (lo que te dicen en la casa de cambio). */

/** Lo que suele cobrar de más una casa de cambio de acá sobre el cambio oficial cruzado (estimado). */
private const val MARGEN_ACA = com.miplata.kotlin.nucleo.InformeViaje.MARGEN_CASA_ACA

private fun prefs(ctx: Context) = ctx.getSharedPreferences("divisas", Context.MODE_PRIVATE)

@Composable
fun PantallaCambio(monedaViaje: String, alVolver: () -> Unit, alAnotar: ((String, Double, String, Double) -> Unit)? = null) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val hoy = Fechas.hoy()
    var cot by remember { mutableStateOf(cotizacionesGuardadas(ctx)) }
    var buscando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var hora by remember { mutableStateOf("") }
    fun actualizar() {
        buscando = true; aviso = null
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Divisas.bajar(hoy) } }
            buscando = false
            r.onSuccess { cot = it; guardarCotizaciones(ctx, it); hora = java.time.LocalTime.now().toString().take(5) }.onFailure { aviso = it.message }
        }
    }
    LaunchedEffect(Unit) { if (cotizacionVieja(ctx, hoy)) actualizar() }
    var efectivo by remember { mutableStateOf(soloEfectivo(ctx)) }
    var camara by remember { mutableStateOf(false) }

    /* la moneda de allá: la del viaje (CLP). El dólar y el peso argentino están siempre, así que no se eligen */
    val monViaje = Divisas.monedaDeAlla(monedaViaje)
    var mon by remember { mutableStateOf(monViaje ?: "USD") }
    var monto by remember { mutableStateOf("") }
    var en by remember { mutableStateOf(if (mon == "USD") Divisas.Escribe.DOLARES else Divisas.Escribe.ALLA) }   // en qué renglón se escribe
    val alReves = en == Divisas.Escribe.ARGENTINOS   // escribís pesos y ves cuánto es allá
    val m = Divisas.moneda(mon)
    /* lo que dan allá por cada dólar: el mismo cambio que usa La plata */
    var porDolarAlla by remember(mon, cot) { mutableStateOf(if (mon == "USD") 0.0 else cambioDeAlla(ctx, mon, cot)) }
    val ops = cot?.let { Divisas.opciones(mon, it, it.oficial, porDolarAlla) }.orEmpty()
    /* 🏦 la moneda de allá comprada ACÁ (casa de cambio de tu ciudad) pagando con pesos argentinos en efectivo.
       Por defecto: el cambio oficial cruzado + 8% de margen (estimado: poné lo que te diga la casa de cambio). */
    val pesosCruce = cot?.pesos(mon)?.takeIf { it > 0 }
    var pesosAca by remember(mon, cot != null) { mutableStateOf(
        prefs(ctx).getString("aca_$mon", null)?.toDoubleOrNull() ?: pesosCruce?.let { it * (1 + MARGEN_ACA) } ?: 0.0) }
    val acaEditado = prefs(ctx).getString("aca_$mon", null) != null
    data class Forma(val titulo: String, val nota: String, val ppu: Double, val cara: Boolean = false, val corto: String)
    val formas = (ops.map { o -> when (o.forma) {
        Divisas.Forma.EFECTIVO -> Forma("💵 Efectivo", if (mon == "USD") "dólares comprados en el banco" else "dólares del banco cambiados allá", o.pesosPorUnidad, corto = "dólares cambiados allá")
        Divisas.Forma.TARJETA_DOLARES -> Forma("💳 Tarjeta, pagás en dólares", "sin el 30%", o.pesosPorUnidad, corto = "tarjeta pagando en dólares")
        Divisas.Forma.TARJETA_PESOS -> Forma("💳 Tarjeta en pesos", "dólar oficial + ${(Divisas.PERCEPCION * 100).toInt()}%", o.pesosPorUnidad, cara = true, corto = "tarjeta en pesos")
    } } + listOfNotNull(if (mon != "USD" && pesosAca > 0) Forma("🏦 ${m.codigo} comprados acá", "con pesos en efectivo, en una casa de cambio de acá" +
        if (acaEditado) "" else " · estimado (+${(MARGEN_ACA * 100).toInt()}%)", pesosAca, corto = "comprarlos acá con pesos") else null)).filter { !efectivo || !it.titulo.startsWith("💳") }.sortedBy { it.ppu }
    val mejor = formas.firstOrNull()
    /* sin nada escrito se muestra un ejemplo, clarito */
    val escrito = aDecimalPesos(monto).takeIf { it > 0 }
    val valor = escrito ?: when (en) { Divisas.Escribe.DOLARES -> 10.0; Divisas.Escribe.ALLA -> if (mon == "EUR") 10.0 else 10_000.0; else -> 10_000.0 }
    val tres = Divisas.tres(valor, en, porDolarAlla, cot?.oficial ?: 0.0)
    /* para las formas de pagar: los pesos si se escriben pesos; si no, lo que cuesta allá */
    val n = (if (alReves) tres.argentinos else if (mon == "USD") tres.dolares else tres.alla) ?: 0.0
    fun resultado(ppu: Double) = if (alReves) montoMoneda(n / ppu, mon) else dinero(n * ppu)

    Cabecera("¿Cuánto es?", "Escribí en cualquier billete. " + when {
        buscando -> "Buscando el cambio…"
        cot == null -> "Falta la cotización."
        cot!!.fecha == hoy -> "Cambio de hoy, " + (hora.ifBlank { horaCotizacion(ctx).substringAfter(' ') })
        else -> "Cambio del ${Fechas.diaYMes(cot!!.fecha)}"
    }, alVolver)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        /* 🇨🇱 🇺🇸 🇦🇷 tres billetes juntos: se escribe en cualquiera y los otros se calculan solos */
        val ejemplo = escrito == null
        fun poner(q: Divisas.Escribe): (String) -> Unit = { t -> if (q == en || t.isNotEmpty()) { en = q; monto = t } }
        fun texto(q: Divisas.Escribe) = monto.takeIf { q == en }
        if (mon != "USD") Billete(m.nombre, mon, tres.alla, texto(Divisas.Escribe.ALLA), ejemplo, poner(Divisas.Escribe.ALLA))
        Billete("Dólares", "USD", tres.dolares, texto(Divisas.Escribe.DOLARES), ejemplo, poner(Divisas.Escribe.DOLARES))
        Billete("Pesos argentinos", "ARS", tres.argentinos, texto(Divisas.Escribe.ARGENTINOS), ejemplo, poner(Divisas.Escribe.ARGENTINOS))
        Caja {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                val q = if (mon == "USD") Divisas.Escribe.DOLARES else Divisas.Escribe.ALLA
                (if (mon == "CLP") listOf(1000, 5000, 10000, 20000) else listOf(10, 20, 50, 100)).forEach { x ->
                    Opcion("", miles(x.toDouble()), null, en == q && escrito == x.toDouble(), Modifier.weight(1f)) { en = q; monto = "$x" } }
            }
            if (mon != "USD") BotonCamara { camara = true }
            val porUno = listOfNotNull(porDolarAlla.takeIf { it > 0 && mon != "USD" }?.let { montoMoneda(it, mon) }, cot?.oficial?.takeIf { it > 0 }?.let { "🇦🇷 " + dinero(it) })
            if (porUno.isNotEmpty()) Text("1 dólar = " + porUno.joinToString(" = "), fontSize = 15.sp, color = k.suave,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (mon != "USD" && porDolarAlla <= 0 && !buscando) Text("Falta el cambio del ${m.nombre.lowercase()}: cargalo abajo o traelo de nuevo.",
                fontSize = 15.sp, color = k.naranja, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }

        Caja {
            Etiqueta("Las cotizaciones", ayuda = "Los números con los que la app hace todas las cuentas. Se bajan solos de internet cada día, pero si ves otro precio (en el banco o en la casa de cambio), tocalo y cambialo: lo que cargás a mano queda guardado.")
            val cargado = cot != null
            var txtDolar by remember(cargado) { mutableStateOf(cot?.oficial?.let { textoMonto(Math.round(it * 100) / 100.0) } ?: "") }
            FilaEditable("🇺🇸 Dólar oficial (venta)", txtDolar, "$") { t ->
                txtDolar = t; val d = aDecimalPesos(t)
                if (d > 0) { cot = cot?.let { Divisas.conOficial(it, d, hoy) } ?: Divisas.Cotizaciones(mapOf("USD" to d), hoy); guardarCotizaciones(ctx, cot!!) }
            }
            if (mon != "USD") {
                var txtAlla by remember(mon, cot) { mutableStateOf(if (porDolarAlla > 0) textoMonto(porDolarAlla) else "") }
                FilaEditable("${m.bandera} 1 US$ allá (casa de cambio)", txtAlla, mon) { t ->
                    txtAlla = t; val d = aDecimalPesos(t)
                    if (d > 0) { porDolarAlla = d; prefs(ctx).edit().putString("alla_$mon", d.toString()).apply() }
                }
            }
            if (mon != "USD") {
                var txtUnidad by remember(mon, cargado, cot?.oficial) { mutableStateOf(cot?.pesos(mon)?.takeIf { it > 0 }?.let {
                    "%.4f".format(java.util.Locale.US, it).trimEnd('0').trimEnd('.').replace('.', ',') } ?: "") }
                FilaEditable("${m.bandera} 1 ${m.codigo} en pesos", txtUnidad, "$") { t ->
                    txtUnidad = t; val d = aDecimal(t)
                    if (d > 0) { cot = Divisas.Cotizaciones((cot?.pesosPor ?: emptyMap()) + (mon to d), hoy, cot?.aproximado == true); guardarCotizaciones(ctx, cot!!) }
                }
            }
            if (mon != "USD") {
                var txtAca by remember(mon, cargado) { mutableStateOf(if (pesosAca > 0)
                    "%.4f".format(java.util.Locale.US, pesosAca).trimEnd('0').trimEnd('.').replace('.', ',') else "") }
                FilaEditable("🏦 1 ${m.codigo} en la casa de cambio de acá", txtAca, "$") { t ->
                    txtAca = t; val d = aDecimal(t)
                    if (d > 0) { pesosAca = d; prefs(ctx).edit().putString("aca_$mon", d.toString()).apply() }
                }
            }
            if (cot?.aproximado == true) Text("⚠️ No pude traer el dólar del banco: es aproximado.", fontSize = 14.sp, color = k.naranja)
            BotonSuave(if (buscando) "Buscando…" else "🔄 Traer las de hoy", cargando = buscando) { actualizar() }
        }
        /* con una sola forma de pagar no hay nada que comparar: ese valor ya está arriba, en 🇦🇷 */
        val hayFormas = formas.size > 1
        if (formas.isNotEmpty()) { if (hayFormas) Caja {
            Etiqueta(if (alReves) "Te alcanza para" else "Formas de pagarlo", ayuda = "Lo mismo que cuesta allá, pagado de distintas formas.\n\n" + (if (efectivo) "" else "💳 Tarjeta en dólares: pagás el resumen con dólares que ya tenés, sin el 30%.\n") + "💵 Efectivo: dólares del banco cambiados en una casa de cambio de allá.\n🏦 Comprados acá: la moneda de allá comprada en una casa de cambio de Mendoza con pesos.\n" + (if (efectivo) "" else "💳 Tarjeta en pesos: dólar oficial + 30% de percepción.\n") + "\nEn verde la más barata, en rojo la más cara. Las cuentas salen de las cotizaciones de arriba.")
            formas.forEachIndexed { i, f ->
                Fila(f.titulo, resultado(f.ppu), f.nota, linea = i < formas.lastIndex,
                    colorMonto = when { f == mejor && formas.size > 1 -> k.bien; f.cara -> k.rojo; else -> k.texto })
            }
        } } else if (!buscando) Suelto(aviso ?: "Sin cotización para ${m.nombre.lowercase()}: cargala arriba o traela de nuevo.")
        mejor?.takeIf { formas.size > 1 }?.let { f -> Suelto("✓ Lo más barato: " + f.corto) }
        Caja(relleno = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("💵 Solo efectivo", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = k.texto)
                    Text(if (efectivo) "Las formas con tarjeta están escondidas" else "También muestra pagar con tarjeta", fontSize = 12.5.sp, color = k.suave)
                }
                Switch(efectivo, { efectivo = it; ponerSoloEfectivo(ctx, it) })
            }
        }
        /* cuánta plata llevar a la casa de cambio de acá */
        if (!alReves && mon != "USD" && pesosAca > 0 && n > 0) {
            val llevar = Math.ceil(n * pesosAca / 1000.0) * 1000.0
            Caja {
                Etiqueta("Para comprarlos acá", ayuda = "Cuántos pesos en efectivo llevar a una casa de cambio de acá (Mendoza) para comprar esa cantidad de la moneda de allá.\n\nCuenta: lo que escribiste arriba × lo que cobra la casa de cambio por cada unidad (el último renglón de Cotizaciones), redondeado para arriba a los mil.\n\nSi no cargaste lo que cobra tu casa de cambio, se estima con el oficial + 16%.")
                Text("Para ${montoMoneda(n, mon)} llevá unos ${dinero(llevar)} en efectivo a la casa de cambio.", fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, color = k.texto)
                Text(if (acaEditado) "Con la cotización que cargaste arriba." else
                    "Es un estimado: preguntá cuánto te cobran el ${m.nombre.lowercase()} y cargalo arriba en \"1 ${m.codigo} en la casa de cambio de acá\".",
                    fontSize = 12.5.sp, color = k.suave)
            }
        }

        Desplegable("🌎 Otra moneda") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Divisas.MONEDAS.filter { it.codigo != "ARS" && (it.codigo != "USD" || monViaje == null) }.sortedByDescending { it.codigo == monViaje }.forEach { mo ->
                    FilterChip(selected = mon == mo.codigo, onClick = { mon = mo.codigo; if (mon == "USD" && en == Divisas.Escribe.ALLA) { en = Divisas.Escribe.DOLARES; monto = "" } }, label = { Text("${mo.bandera} ${mo.codigo}") })
                }
            }
        }
        if (!efectivo) Suelto("El 30% de la tarjeta se puede descontar de Ganancias o Bienes Personales, o pedir que te lo devuelvan.")
    }
    if (camara) CamaraPrecios(mon, alCerrar = { camara = false; cot = cotizacionesGuardadas(ctx) }, alAnotar = alAnotar)
}

/** Los dos colores de cada billete: el papel y la tinta. */
private fun coloresDe(codigo: String): Pair<Color, Color> = when (codigo) {
    "CLP" -> Color(0xFFA9C1EF) to Color(0xFF3B5FB0); "USD" -> Color(0xFFA8D8B1) to Color(0xFF2F7A4B); "ARS" -> Color(0xFFF3C795) to Color(0xFFB5672A)
    else -> Color(0xFFD9B8E0) to Color(0xFF7B4A8C)
}

/** Un billete con su monto grande. Al tocarlo queda vacío para escribir (con lo que valía, clarito);
    mientras no se escriba nada, los otros no cambian. */
@Composable
private fun Billete(nombre: String, codigo: String, valor: Double?, texto: String?, ejemplo: Boolean, alEscribir: (String) -> Unit) {
    var tocado by remember { mutableStateOf(false) }
    val foco = remember { FocusRequester() }
    val monto = valor?.let { montoSolo(it, codigo) } ?: "—"
    val (papel, tinta) = coloresDe(codigo)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(papel).then(if (tocado) Modifier.border(3.dp, SOL, RoundedCornerShape(14.dp)) else Modifier).clickable { foco.requestFocus() }) {
        Lienzo(400f, 134f, Modifier.matchParentSize(), Encaje.ESTIRAR) {
            for (i in 0..6) { val rx = 34f + i * 13; val ry = 24f + i * 9
                s.drawOval(tinta, androidx.compose.ui.geometry.Offset(318f - rx, 67f - ry), androidx.compose.ui.geometry.Size(rx * 2, ry * 2), 0.45f, androidx.compose.ui.graphics.drawscope.Stroke(1.5f)) }
            f("M0 100q50 -30 100 0t100 0 100 0 100 0v34H0z", tinta, 0.28f)
            s.drawRoundRect(tinta, androidx.compose.ui.geometry.Offset(8f, 8f), androidx.compose.ui.geometry.Size(384f, 118f), androidx.compose.ui.geometry.CornerRadius(7f), androidx.compose.ui.graphics.drawscope.Stroke(2.5f))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 112.dp).padding(start = 20.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(nombre, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = TINTA)
                val visible = if (tocado) texto.orEmpty() else if (ejemplo) "" else monto
                val letra = if (maxOf(visible.length, if (visible.isEmpty()) monto.length else 0) > 9) 28.sp else 38.sp
                val estilo = TextStyle(fontFamily = OUTFIT, fontSize = letra, fontWeight = FontWeight.ExtraBold, color = TINTA)
                BasicTextField(visible, { t -> if (tocado) alEscribir(t.filter { it.isDigit() || it == ',' || it == '.' }) }, textStyle = estilo,
                    cursorBrush = SolidColor(CORAL), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().focusRequester(foco).onFocusChanged { tocado = it.isFocused }.semantics { contentDescription = nombre },
                    decorationBox = { campo -> Box(contentAlignment = Alignment.CenterStart) {
                        if (visible.isEmpty()) Text(monto, style = estilo, color = TINTA.copy(alpha = 0.55f), maxLines = 1, modifier = Modifier.fillMaxWidth())
                        campo()
                    } })
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Lienzo(60f, 60f, Modifier.size(58.dp)) { c(30f, 30f, 29f, PAPEL); sello(codigo, tinta) }
                Text(codigo, Modifier.padding(top = 2.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TINTA)
            }
        }
    }
}

/** La cordillera en el chileno, el edificio en el dólar, el sol en el argentino; en los demás, el signo de la moneda. */
private fun Dibujo.sello(codigo: String, tinta: Color) = when (codigo) {
    "CLP" -> { f("M8 44L22 22l8 11 8 -16 14 27z", tinta); f("M22 22l4 6 -4 3 -4 -3zM38 17l5 9 -5 3 -4 -4z", Color.White) }
    "USD" -> f("M10 44h40v5H10zM14 24h32L30 12zM16 26h5v16h-5zM27 26h6v16h-6zM39 26h5v16h-5z", tinta)
    "ARS" -> { c(30f, 30f, 11f, Color(0xFFE39A2F)); l("M30 8v8M30 44v8M8 30h8M44 30h8M15 15l5 5M40 40l5 5M45 15l-5 5M20 40l-5 5", Color(0xFFE39A2F), 4f, true) }
    else -> { aro(30f, 30f, 15f, tinta, 5f); c(30f, 30f, 6f, tinta) }
}

/** "1.500", "10,05": el número solo, sin la moneda (los centavos solo en dólares, euros… y si hacen falta). */
private fun montoSolo(n: Double, codigo: String): String {
    val conCentavos = codigo !in setOf("ARS", "CLP", "PYG") && Math.abs(n) < 1000
    val t = if (conCentavos) "%,.2f".format(java.util.Locale.US, n).removeSuffix(".00") else "%,d".format(java.util.Locale.US, Math.round(n))
    return t.replace(',', '#').replace('.', ',').replace('#', '.')
}

/** Un renglón de cotización: el nombre a la izquierda y el número a la derecha, que se toca y se cambia. */
@Composable
private fun FilaEditable(etiqueta: String, valor: String, unidad: String, alCambiar: (String) -> Unit) {
    val k = LocalColores.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(etiqueta, fontSize = 15.sp, lineHeight = 18.sp, color = k.texto, modifier = Modifier.weight(1f))
        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(k.campo).border(1.dp, k.linea, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$unidad ", fontSize = 13.sp, color = k.suave, fontWeight = FontWeight.Bold)
            BasicTextField(valor, { t -> alCambiar(t.filter { it.isDigit() || it == ',' || it == '.' }) },
                textStyle = TextStyle(fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = k.texto, textAlign = TextAlign.End),
                cursorBrush = SolidColor(k.verde), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(92.dp))
            Text(" ✏️", fontSize = 11.sp)
        }
    }
}
