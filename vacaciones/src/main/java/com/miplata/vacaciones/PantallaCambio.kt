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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.cotizacionesGuardadas
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.guardarCotizaciones
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.pesosCentavos
import com.miplata.kotlin.ui.textoMonto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* 💱 6 · Cambio: "¿Cuánto me sale?" con los impuestos incluidos y las tres formas de pagar lado a lado.
   Las cotizaciones se traen solas y se pueden corregir a mano (lo que te dicen en la casa de cambio). */

private fun prefs(ctx: Context) = ctx.getSharedPreferences("divisas", Context.MODE_PRIVATE)

@Composable
fun PantallaCambio(monedaViaje: String) {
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
    LaunchedEffect(Unit) { if (cot?.fecha != hoy) actualizar() }

    var mon by remember { mutableStateOf(if (monedaViaje == "ARS") "USD" else monedaViaje) }
    var monto by remember { mutableStateOf("") }
    var alReves by remember { mutableStateOf(false) }   // true = escribís pesos y ves cuánto es allá
    val m = Divisas.moneda(mon)
    var porDolarAlla by remember(mon, cot != null) { mutableStateOf(
        prefs(ctx).getString("alla_$mon", null)?.toDoubleOrNull() ?: cot?.let { Divisas.porDolarCasa(mon, it) } ?: 0.0) }
    val ops = cot?.let { Divisas.opciones(mon, it, it.oficial, porDolarAlla) }.orEmpty().sortedBy { it.pesosPorUnidad }
    val mejor = ops.firstOrNull()
    val n = aNumero(monto).takeIf { it > 0 } ?: if (alReves) 10_000.0 else (if (mon == "USD" || mon == "EUR") 10.0 else 10_000.0)
    fun resultado(o: Divisas.Opcion) = if (alReves) montoMoneda(n / o.pesosPorUnidad, mon) else dinero(n * o.pesosPorUnidad)

    Cabecera("¿Cuánto me sale?", "${m.nombre.lowercase()} ${m.bandera} · " + when {
        buscando -> "buscando…"
        cot == null -> "sin cotización"
        cot!!.fecha == hoy -> "hoy" + if (hora.isNotBlank()) " $hora" else ""
        else -> "del ${Fechas.diaYMes(cot!!.fecha)}"
    })
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Divisas.MONEDAS.filter { it.codigo != "ARS" }.forEach { mo ->
                FilterChip(selected = mon == mo.codigo, onClick = { mon = mo.codigo }, label = { Text("${mo.bandera} ${mo.codigo}") })
            }
        }
        /* lo que escribís, grande */
        Caja(fondo = Brush.linearGradient(listOf(k.verde.copy(alpha = if (k.oscuro) 0.22f else 0.14f), k.tarjeta, k.tarjeta))) {
            Etiqueta(if (alReves) "Tengo en pesos" else "Allá cuesta", Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                Text(if (alReves) "$ " else "${m.codigo} ", fontSize = 30.sp, fontWeight = FontWeight.Black, color = k.suave)
                BasicTextField(monto, { t -> monto = t.filter { it.isDigit() || it == ',' || it == '.' } },
                    textStyle = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Black, color = k.texto),
                    cursorBrush = SolidColor(k.verde), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(IntrinsicSize.Min).widthIn(min = 60.dp),
                    decorationBox = { campo -> Box { if (monto.isEmpty()) Text(textoMonto(n), fontSize = 34.sp, fontWeight = FontWeight.Black, color = k.suave.copy(alpha = 0.5f)); campo() } })
            }
            Text("⇅ tocá para escribir en ${if (alReves) m.nombre.lowercase() else "pesos"}", fontSize = 13.sp, color = k.suave, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { alReves = !alReves; monto = "" }.padding(4.dp))
        }

        if (ops.isNotEmpty()) Caja {
            Etiqueta(if (alReves) "Te alcanza para" else "Te sale en pesos")
            ops.forEachIndexed { i, o ->
                val (titulo, nota) = when (o.forma) {
                    Divisas.Forma.EFECTIVO -> "💵 Efectivo" to (if (mon == "USD") "dólares comprados en el banco" else "dólares del banco cambiados allá")
                    Divisas.Forma.TARJETA_DOLARES -> "💳 Tarjeta, pagás en dólares" to "sin el 30%"
                    Divisas.Forma.TARJETA_PESOS -> "💳 Tarjeta en pesos" to "dólar oficial + ${(Divisas.PERCEPCION * 100).toInt()}%"
                }
                Fila(titulo, resultado(o), nota, linea = i < ops.lastIndex,
                    colorMonto = when { o == mejor && ops.size > 1 -> k.bien; o.forma == Divisas.Forma.TARJETA_PESOS -> k.rojo; else -> k.texto })
            }
        } else if (!buscando) Text(aviso ?: "Sin cotización para ${m.nombre.lowercase()}: cargala abajo o traela de nuevo.", fontSize = 12.5.sp, color = k.naranja)
        mejor?.takeIf { ops.size > 1 }?.let { o ->
            Pastilla("✓ Lo más barato: " + when (o.forma) { Divisas.Forma.EFECTIVO -> "efectivo"; Divisas.Forma.TARJETA_DOLARES -> "tarjeta pagando en dólares"; else -> "tarjeta en pesos" })
        }

        Caja {
            Etiqueta("Cotizaciones (tocá para cambiarlas)")
            val cargado = cot != null
            var txtDolar by remember(cargado) { mutableStateOf(cot?.oficial?.let { textoMonto(Math.round(it * 100) / 100.0) } ?: "") }
            FilaEditable("🇺🇸 Dólar oficial (venta)", txtDolar, "$") { t ->
                txtDolar = t; val d = aDecimalPesos(t)
                if (d > 0) { cot = cot?.let { Divisas.conOficial(it, d, hoy) } ?: Divisas.Cotizaciones(mapOf("USD" to d), hoy); guardarCotizaciones(ctx, cot!!) }
            }
            if (mon != "USD") {
                var txtAlla by remember(mon, cargado) { mutableStateOf(if (porDolarAlla > 0) textoMonto(porDolarAlla) else "") }
                FilaEditable("${m.bandera} 1 US$ allá (casa de cambio)", txtAlla, m.codigo) { t ->
                    txtAlla = t; val d = aDecimalPesos(t)
                    if (d > 0) { porDolarAlla = d; prefs(ctx).edit().putString("alla_$mon", d.toString()).apply() }
                }
                var txtUnidad by remember(mon, cargado, cot?.oficial) { mutableStateOf(cot?.pesos(mon)?.takeIf { it > 0 }?.let {
                    "%.4f".format(java.util.Locale.US, it).trimEnd('0').trimEnd('.').replace('.', ',') } ?: "") }
                FilaEditable("${m.bandera} 1 ${m.codigo} en pesos", txtUnidad, "$") { t ->
                    txtUnidad = t; val d = aDecimal(t)
                    if (d > 0) { cot = Divisas.Cotizaciones((cot?.pesosPor ?: emptyMap()) + (mon to d), hoy, cot?.aproximado == true); guardarCotizaciones(ctx, cot!!) }
                }
            }
            if (cot?.aproximado == true) Text("⚠️ No pude traer el dólar del banco: es aproximado.", fontSize = 12.sp, color = k.naranja)
        }
        BotonSuave(if (buscando) "Buscando…" else "🔄 Traer las cotizaciones de hoy", cargando = buscando) { actualizar() }
        Text("El 30% de la tarjeta se puede descontar de Ganancias o Bienes Personales, o pedir que te lo devuelvan.", fontSize = 12.sp, color = k.suave)
    }
}

/** Un renglón de cotización: el nombre a la izquierda y el número a la derecha, que se toca y se cambia. */
@Composable
private fun FilaEditable(etiqueta: String, valor: String, unidad: String, alCambiar: (String) -> Unit) {
    val k = LocalColores.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(etiqueta, fontSize = 14.5.sp, color = k.texto, modifier = Modifier.weight(1f))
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
