package com.miplata.vacaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.EnElCamino
import com.miplata.kotlin.nucleo.ParaGastar
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.dolaresTxt
import com.miplata.kotlin.ui.montoMoneda

/* 🏖️ "Para gastar en Chile": la única cuenta de cuánto pueden gastar allá, en chilenos y con lo que tienen de verdad
   (nucleo/ParaGastar). La usan el panel, La plata y Gastos; la página de Mariela muestra la misma. */

/** Lo que les queda por moneda, según lo anotado. */
fun quedaPorMoneda(b: Bolsillo, anotados: List<Anotado>): Map<String, Double> = EnElCamino.bolsillo(b.inicio, anotados.salioDe(b), b.cambios)

/** ¿Ya anotaron que compraron plata de allá? */
fun compraronDeAlla(b: Bolsillo, moneda: String) = b.cambios.any { it.a == moneda } || (b.inicio[moneda] ?: 0.0) > 0

/** null = no aplica (viaje sin otra moneda) o todavía no cargaron dólares ni plata de allá. */
fun paraGastar(ctx: android.content.Context, v: Vacaciones, b: Bolsillo, anotados: List<Anotado>, hoy: String): ParaGastar.Resultado? =
    ParaGastar.calcular(v, quedaPorMoneda(b, anotados), compraronDeAlla(b, v.moneda), anotados.map { it.parada }.toSet(),
        cuentasEfectivo(ctx, v.moneda).porDolarAlla.takeIf { it > 0 } ?: if (v.cambio > 0) v.dolar / v.cambio else 0.0, hoy)

/** Viaje a un país con su moneda del que no sabemos cuántos dólares ni plata de allá tienen: se pregunta, no se muestra el plan como si fuera lo que tienen. */
fun faltaLaPlata(v: Vacaciones, pg: ParaGastar.Resultado?) = pg == null && v.fuera && v.moneda.isNotEmpty() && v.moneda != "ARS" && v.moneda != "USD"

/** 💱 En qué se ven los montos de allá: en su moneda o en dólares. Queda guardado, y vale para todas las pantallas. */
object VerEn {
    private var leido by mutableStateOf<Boolean?>(null)
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("divisas", android.content.Context.MODE_PRIVATE)
    fun dolares(ctx: android.content.Context): Boolean = leido ?: prefs(ctx).getBoolean("ver_en_dolares", false)
    fun elegir(ctx: android.content.Context, si: Boolean) { leido = si; prefs(ctx).edit().putBoolean("ver_en_dolares", si).apply() }
}

/** El botón "CLP | US$". */
@Composable
private fun BotonMoneda(moneda: String) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val enDolares = VerEn.dolares(ctx)
    val forma = RoundedCornerShape(14.dp)
    Row(Modifier.clip(forma).background(k.tarjeta).border(1.dp, k.linea, forma)) {
        listOf(moneda to false, "US$" to true).forEach { (t, usd) ->
            val elegido = usd == enDolares
            Text(t, Modifier.clip(forma).background(if (elegido) k.verde else Color.Transparent).clickable { VerEn.elegir(ctx, usd) }
                .padding(horizontal = 14.dp, vertical = 11.dp), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (elegido) k.sobreVerde else k.texto)
        }
    }
}

/** Todavía no cargaron los dólares ni la plata de allá: un botón para ponerlos. */
@Composable
fun CajaFaltaPlata(v: Vacaciones, alTener: (Map<String, Double>) -> Unit) {
    val k = LocalColores.current
    var abierto by remember { mutableStateOf(false) }
    Caja(relleno = 16.dp) {
        Text("PARA GASTAR EN ${pais(v.moneda).uppercase()}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
        Text("Falta cargar cuánta plata tienen", fontSize = 20.sp, fontWeight = FontWeight.Black, color = k.texto)
        Text("No tengo anotados dólares ni plata de ${pais(v.moneda)}. Poné lo que tienen y te digo cuánto pueden gastar por día.", fontSize = 14.sp, lineHeight = 19.sp, color = k.suave)
        BotonFuerte("Poner lo que tenemos") { abierto = true }
    }
    if (abierto) DialogoSalgo(listOf("USD", v.moneda, "ARS"), emptyMap(), alGuardar = { alTener(it); abierto = false }, alCerrar = { abierto = false })
}

private fun pais(moneda: String) = com.miplata.kotlin.nucleo.RutaPorTramo.pais(moneda)

@Composable
fun CajaAlla(p: ParaGastar.Resultado, pesosAparte: Double, corta: Boolean, alTocar: (() -> Unit)? = null) {
    val k = LocalColores.current
    val enDolares = VerEn.dolares(LocalContext.current)
    fun m(n: Double) = if (enDolares) dolaresTxt(n / p.porDolar) else montoMoneda(Math.round(n).toDouble(), p.moneda)
    Caja(fondo = Brush.linearGradient(listOf(k.bien.copy(alpha = if (k.oscuro) 0.24f else 0.17f), k.tarjeta)), relleno = 16.dp, alTocar = alTocar) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PARA GASTAR EN ${pais(p.moneda).uppercase()}", Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
            BotonMoneda(p.moneda)
        }
        Text(m(p.total), fontSize = 36.sp, fontWeight = FontWeight.Black, color = if (p.total < 0) k.rojo else k.texto, maxLines = 1)
        Text(m(p.porDia) + " por día para los dos", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = k.texto)
        if (corta) Text("Tienen ${dolaresTxt(p.dolares)}" + (if (p.local > 0) " y ${m(p.local)}${if (enDolares) " en ${p.moneda}" else ""}" else "") +
            (if (p.comprar > 0) " + ${m(p.comprar)}${if (enDolares) " en ${p.moneda}" else ""} para comprar antes de salir" else "") +
            (if (p.ruta > 0) ". Ya descontado lo que falta de peajes y bencina." else "."), fontSize = 13.5.sp, lineHeight = 18.sp, color = k.suave)
        else {
            if (p.dolares != 0.0) Fila("🇺🇸 ${dolaresTxt(p.dolares)}", m(p.dolaresAlla), "a ${montoMoneda(Math.round(p.porDolar).toDouble(), p.moneda)} por dólar: puede variar si los cambian o si pagan con tarjeta")
            if (p.local > 0) Fila("${Divisas.moneda(p.moneda).bandera} Los que ya tienen", m(p.local))
            else if (p.local < 0) Fila("Ya pagado allá", "−" + m(-p.local), "con los dólares o con tarjeta")
            if (p.comprar > 0) Fila("${Divisas.moneda(p.moneda).bandera} Para comprar antes de salir", "+" + m(p.comprar), "solo para arrancar")
            if (p.alojamiento > 0) Fila("🏠 Alojamiento sin pagar", "−" + m(p.alojamiento))
            if (p.ida > 0) Fila("🚗 Falta pagar de la ida", "−" + m(p.ida), "peajes")
            if (p.vuelta > 0) Fila("🏁 Guarden para volver", "−" + m(p.vuelta), "bencina y peajes")
            if (pesosAparte > 0) Text("Aparte tienen ${dinero(pesosAparte)} argentinos, para la nafta y los peajes de acá.", fontSize = 13.sp, color = k.suave, lineHeight = 17.sp)
        }
    }
}

/** 💵 Salí de casa con: lo que ya tienen, más unos pocos de allá para arrancar. */
@Composable
fun SalirConLoQueTienen(p: ParaGastar.Resultado, v: Vacaciones, pesosRuta: Double, alCompre: () -> Unit) {
    val ctx = LocalContext.current
    val casa = Ruta.corto(v.desde).substringBefore(',').ifBlank { "casa" }
    val local = if (p.comprar > 0) p.comprar else p.local
    Caja {
        Etiqueta("💵 Salí de $casa con")
        if (p.dolares > 0) Fila("🇺🇸 Dólares", dolaresTxt(p.dolares), "los que ya tenés")
        if (local > 0) Fila("${Divisas.moneda(p.moneda).bandera} ${Divisas.moneda(p.moneda).nombre}", montoMoneda(local, p.moneda),
            (if (p.comprar > 0) "comprarlos te sale unos ${dinero(Math.round(p.comprar * cuentasEfectivo(ctx, p.moneda).pesosAca / 1000) * 1000.0)} · " else "ya los tenés · ") +
                "para los peajes de la ida (${montoMoneda(p.ida, p.moneda)}) y la primera noche",
            montoAbajo = if (VerEn.dolares(ctx)) "≈ " + dolaresTxt(local / p.porDolar) else null)
        if (pesosRuta > 0) Fila("🇦🇷 Pesos argentinos", dinero(pesosRuta), "nafta y peajes de acá, ida y vuelta", linea = false)
        if (p.comprar > 0) BotonSuave("✓ Ya compré los ${montoMoneda(p.comprar, p.moneda)}", alTocar = alCompre)
    }
}

/** 💱 La compra de los de allá, ya completada: se corrige si fue otro monto. */
@Composable
fun DialogoCompreAlla(v: Vacaciones, comprar: Double, hoy: String, alGuardar: (EnElCamino.Cambio) -> Unit, alCerrar: () -> Unit) {
    val pesos = comprar * cuentasEfectivo(LocalContext.current, v.moneda).pesosAca
    DialogoCambie(listOf("ARS", v.moneda, "USD").distinct(), hoy, alGuardar, alCerrar, EnElCamino.Cambio("ARS", Math.round(pesos / 1000) * 1000.0, v.moneda, comprar))
}

/** Los botones de lo que se usa allá: ícono y nombre, sin números. */
@Composable
fun BotonesAlla(botones: List<Triple<String, String, () -> Unit>>) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(18.dp)
    botones.chunked(2).forEach { fila ->
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            fila.forEach { (icono, nombre, tocar) ->
                Row(Modifier.weight(1f).fillMaxHeight().clip(forma).background(k.tarjeta).border(1.dp, k.linea, forma).clickable(onClick = tocar)
                    .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(icono, fontSize = 25.sp); Spacer(Modifier.width(10.dp))
                    Text(nombre, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = k.texto)
                }
            }
            if (fila.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** La tira de arriba: a dónde van y cuánto falta (o qué día del viaje es). */
@Composable
fun TiraDelViaje(v: Vacaciones, hoy: String, alTocar: () -> Unit) {
    val faltan = v.diasHasta(hoy); val dia = EnElCamino.diaDelViaje(v, hoy)
    val bandera = Divisas.MONEDAS.firstOrNull { it.codigo == v.moneda && v.moneda != "USD" && v.moneda != "ARS" }?.bandera ?: ""
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ATARDECER).clickable(onClick = alTocar).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("${Ruta.corto(v.destino).substringBefore(',')} $bandera".trim(), Modifier.weight(1f), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(when { dia != null -> "Día $dia de ${v.diasViaje + 1}"; faltan == null -> "¿Cuándo salen?"; faltan > 1 -> "Faltan $faltan días"; faltan == 1 -> "¡Mañana salen!"; else -> "Ya volvieron" },
            color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}
