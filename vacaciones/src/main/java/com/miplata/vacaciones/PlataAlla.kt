package com.miplata.vacaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.miplata.kotlin.nucleo.LoQueQueda
import com.miplata.kotlin.nucleo.ParaGastar
import com.miplata.kotlin.nucleo.PlataDelViaje
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.dolaresTxt
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.textoMonto

/* 🏖️ "Para gastar en Chile": la única cuenta de cuánto pueden gastar allá, en chilenos y con lo que tienen de verdad
   (nucleo/ParaGastar). La usan el panel, La plata y Gastos; la página de Mariela muestra la misma. */

/** Lo que les queda por moneda, según lo anotado. */
fun quedaPorMoneda(b: Bolsillo, anotados: List<Anotado>): Map<String, Double> = EnElCamino.bolsillo(b.inicio, anotados.salioDe(b), b.cambios)


/** null = no aplica (viaje sin otra moneda) o todavía no cargaron dólares ni plata de allá. */
fun paraGastar(ctx: android.content.Context, v: Vacaciones, b: Bolsillo, anotados: List<Anotado>, hoy: String): ParaGastar.Resultado? =
    ParaGastar.calcular(v, quedaPorMoneda(b, anotados), anotados.map { it.parada }.toSet(),
        cuentasEfectivo(ctx, v.moneda).porDolarAlla.takeIf { it > 0 } ?: if (v.cambio > 0) v.dolar / v.cambio else 0.0, hoy)

/** Todo lo que muestra "La plata": lo de allá ([pg]), lo que falta comprar y los pesos partidos. */
class LaPlata(val pg: ParaGastar.Resultado?, val faltan: List<PlataDelViaje.Compra>, val pesos: PlataDelViaje.Pesos, val donde: String, val antesDeSalir: Boolean,
              /** 📱 Los dólares que piensan llevar en Prex (0 = no lo dijeron). */
              val prex: Double = 0.0,
              /** No compran acá la moneda de allá: cambian dólares al cruzar. */
              val cambianAlla: Boolean = false)

fun laPlata(ctx: android.content.Context, v: Vacaciones, b: Bolsillo, anotados: List<Anotado>, hoy: String): LaPlata {
    val tienen = quedaPorMoneda(b, anotados); val hechas = anotados.map { it.parada }.toSet()
    val pg = paraGastar(ctx, v, b, anotados, hoy)
    val precioDolar = LoQueQueda.precioDeCompra("USD", b.cambios, 0.0).takeIf { it > 0 } ?: dolarBanco(ctx, v)
    val faltan = pg?.let { PlataDelViaje.faltaComprar(v, it, b.falta, tienen, hechas, precioDolar, cuentasEfectivo(ctx, v.moneda).pesosAca, hoy, b.cambianAlla) }.orEmpty()
    return LaPlata(pg, faltan, PlataDelViaje.pesos(v, tienen, faltan, hechas), b.donde, v.fechaIda.isEmpty() || hoy < v.fechaIda, b.prex, b.cambianAlla && (pg?.local ?: 0.0) <= 0)
}

/** 🇦🇷 Un monto de allá de "Para gastar" en pesos argentinos: sale de los dólares, así que va al dólar oficial y al cambio de esa cuenta. */
@Composable
fun enArDe(p: ParaGastar.Resultado, n: Double): String? =
    LocalAPesos.current?.takeIf { it.dolar > 0 && p.porDolar > 0 && n != 0.0 }?.let { arTxt(Math.round(n / p.porDolar * it.dolar / 100) * 100.0) }

/** 🏦 Lo que cobra el banco por 1 dólar, si alguna vez lo cargaron; si no, el oficial del viaje. */
fun dolarBanco(ctx: android.content.Context, v: Vacaciones): Double =
    ctx.getSharedPreferences("divisas", android.content.Context.MODE_PRIVATE).getString("banco_USD", null)?.toDoubleOrNull()?.takeIf { it > 0 } ?: v.dolar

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

private fun compraTxt(c: PlataDelViaje.Compra) = if (c.moneda == "USD") dolaresTxt(c.monto) else montoMoneda(c.monto, c.moneda)
private fun nombreDe(moneda: String) = if (moneda == "USD") "Dólares" else if (moneda == "CLP") "Chilenos" else Divisas.moneda(moneda).nombre

/** ⓘ Para qué sirve cada plata. La página de Mariela dice lo mismo (paraQueSirve en app.js). */
private fun paraQueSirve(moneda: String, alla: String, donde: String): Ayuda {
    val lugar = pais(alla); val deAlla = nombreDe(alla).lowercase()
    return when (moneda) {
        "USD" -> Ayuda("🇺🇸 ¿Para qué sirven los dólares?", "Son la plata para gastar en $lugar." +
            (if (alla == "CLP") "\n\n📱 Una parte va en Prex, para pagar con el celu." else "") + "\n\n💵 Otra va en billetes, para cambiar allá.")
        "ARS" -> Ayuda("🇦🇷 ¿Para qué sirven los argentinos?", "⛽ Para la nafta y el peaje de este lado.\n\n🇺🇸 Para comprar dólares. Con los dólares, allá sacan los $deAlla.\n\n🔒 El resto queda de respaldo" +
            (if (donde.isNotEmpty()) " en $donde" else "") + ".\n\nEn $lugar no sirven.")
        else -> Ayuda("${Divisas.moneda(alla).bandera} ¿Para qué sirven los $deAlla?", "🛣️ Para los peajes de ida, que se pagan en efectivo.\n\n💵 Conviene sacarlos cambiando dólares.\n\n🛒 Con pesos argentinos salen más caros: si comprás, que sean esos pocos.")
    }
}

/** 🟢 Para gastar allá: solo lo que ya tienen. [corta] = la del inicio, sin los renglones. */
@Composable
fun CajaAlla(plata: LaPlata, corta: Boolean, alTocar: (() -> Unit)? = null) {
    val p = plata.pg ?: return
    val k = LocalColores.current
    val enDolares = VerEn.dolares(LocalContext.current)
    fun m(n: Double) = if (enDolares) dolaresTxt(n / p.porDolar) else montoMoneda(p.redondo(n), p.moneda)
    val bandera = Divisas.moneda(p.moneda).bandera
    Caja(fondo = Brush.linearGradient(listOf(k.bien.copy(alpha = if (k.oscuro) 0.24f else 0.17f), k.tarjeta)), relleno = 16.dp, alTocar = alTocar) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$bandera PARA GASTAR EN ${pais(p.moneda).uppercase()}", Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
            BotonMoneda(p.moneda)
        }
        Text(m(p.total), fontSize = 36.sp, fontWeight = FontWeight.Black, color = if (p.total < 0) k.rojo else k.texto, maxLines = 1)
        enArDe(p, p.total)?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = k.suave) }
        Text("${m(p.porDia)} por día para los dos, ${p.dias} día${if (p.dias > 1) "s" else ""}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = k.texto)
        enArDe(p, p.porDia)?.let { Text("$it por día", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = k.suave) }
        if (corta) {
            if (plata.faltan.isNotEmpty()) Text("🛒 Falta comprar ${plata.faltan.joinToString(" y ") { compraTxt(it) }} ›", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = k.naranja)
        } else {
            if (p.dolares != 0.0) Fila("🇺🇸 Dólares: ${dolaresTxt(p.dolares)}", m(p.dolaresAlla), if (plata.donde.isNotEmpty()) "en ${plata.donde}" else "al cambio de hoy, puede variar",
                montoAbajo = enArDe(p, p.dolaresAlla), ayuda = paraQueSirve("USD", p.moneda, plata.donde))
            if (p.local > 0) Fila("$bandera ${nombreDe(p.moneda)}", m(p.local), "en billetes", montoAbajo = enArDe(p, p.local), ayuda = paraQueSirve(p.moneda, p.moneda, plata.donde))
            else if (p.local < 0) Fila("💳 Ya pagado allá", "−" + m(-p.local), "con los dólares o con tarjeta", montoAbajo = enArDe(p, p.local))
            if (p.alojamiento > 0) Fila("🏠 Alojamiento sin pagar", "−" + m(p.alojamiento), montoAbajo = enArDe(p, -p.alojamiento))
            if (p.ruta > 0) Fila("🚗 Guardado para la ruta", "−" + m(p.ruta), when {
                p.ida > 0 && p.vuelta > 0 -> "peajes de ${pais(p.moneda)} y bencina para volver"; p.vuelta > 0 -> "bencina y peajes para volver"; else -> "peajes de ${pais(p.moneda)}" }, linea = false, montoAbajo = enArDe(p, -p.ruta))
        }
    }
}

/** 🛒 Falta comprar: no está contado hasta que tocan "Ya compré". */
@Composable
fun CajaFaltaComprar(plata: LaPlata, alCambiarAlla: (Boolean) -> Unit, alComprar: (PlataDelViaje.Compra) -> Unit) {
    val faltan = plata.faltan; val alla = plata.pg?.moneda ?: ""
    val k = LocalColores.current
    val fondo = k.naranja.copy(alpha = if (k.oscuro) 0.16f else 0.11f)
    Caja(fondo = Brush.linearGradient(listOf(fondo, fondo)), relleno = 16.dp) {
        Text("🛒 FALTA COMPRAR", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
        if (faltan.isEmpty()) Text(if (plata.cambianAlla) "✓ Nada para comprar acá." else "✓ Nada. Ya compraron todo.", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = k.bien)
        faltan.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${Divisas.moneda(c.moneda).bandera} ${compraTxt(c)}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = k.texto)
                        if (c.moneda != "USD") BotonAyuda(paraQueSirve(c.moneda, c.moneda, ""))
                    }
                    Text(listOfNotNull(if (c.pesos > 0) arTxt(c.pesos) else null, if (c.moneda != "USD") "para los peajes de ida" else null).joinToString(", "),
                        fontSize = 13.sp, lineHeight = 17.sp, color = k.suave)
                }
                Spacer(Modifier.width(10.dp))
                val forma = RoundedCornerShape(12.dp)
                Text("Ya compré", Modifier.clip(forma).background(k.tarjeta).border(1.5.dp, k.bien, forma).clickable { alComprar(c) }.padding(horizontal = 14.dp, vertical = 12.dp),
                    fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = k.bien)
            }
            if (c.moneda == alla) Text("Mejor cambio dólares al cruzar ›", Modifier.clip(RoundedCornerShape(10.dp)).clickable { alCambiarAlla(true) }.padding(vertical = 8.dp),
                fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = k.suave)
        }
        if (plata.cambianAlla) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${Divisas.moneda(alla).bandera} ${nombreDe(alla)}: cambian dólares al cruzar", Modifier.weight(1f, fill = false), fontSize = 14.5.sp, lineHeight = 19.sp, color = k.texto)
            BotonAyuda(paraQueSirve(alla, alla, ""))
            Text("Volver", Modifier.clip(RoundedCornerShape(10.dp)).clickable { alCambiarAlla(false) }.padding(10.dp), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = k.suave)
        }
    }
}

/** 🧳 Cómo llevarla: qué va en la mano y qué en Prex. Los montos salen antes de viajar; allá queda dónde sirve cada una. */
@Composable
fun CajaComoLlevarla(plata: LaPlata) {
    val p = plata.pg ?: return
    val ll = PlataDelViaje.comoLlevarla(p, plata.faltan, plata.prex)
    if (ll == null && p.moneda != "CLP") return   // dónde sirve cada una lo averiguamos para Chile
    val k = LocalColores.current
    val antes = plata.antesDeSalir && ll != null
    val efectivo = "peajes, ferias y propinas"
    Caja(relleno = 16.dp) {
        Text(if (antes) "🧳 CÓMO LLEVARLA, PARA LOS DOS" else "🧳 CON QUÉ PAGAR", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
        if (ll != null && antes) {
            if (ll.billetesUsd > 0) Fila("💵 En mano", dolaresTxt(ll.billetesUsd), "para cambiar allá", montoAbajo = enAr(ll.billetesUsd, "USD"))
            if (ll.billetesAlla > 0) Fila("💵 En mano", montoMoneda(ll.billetesAlla, p.moneda), efectivo,
                /* lo que van a pagar si falta comprarlos; si ya los tienen, lo mismo que dice "Para gastar" */
                montoAbajo = if (plata.faltan.any { it.moneda == p.moneda }) enAr(ll.billetesAlla, p.moneda) else enArDe(p, ll.billetesAlla))
            if (ll.prex > 0) Fila("📱 Con Prex", dolaresTxt(ll.prex), "súper, restaurantes y negocios", montoAbajo = enAr(ll.prex, "USD"))
        } else {
            Fila("💵 En mano", "", efectivo)
            Fila("📱 Con Prex", "", "súper, restaurantes y negocios")
        }
        Fila("❓ Preguntá antes", "", "bencina, tren y museos: puede que no tomen Prex", linea = false)
    }
}

/** 🔵 Los pesos argentinos, siempre partidos en para qué son. */
@Composable
fun CajaPesos(plata: LaPlata, alla: String) {
    val k = LocalColores.current
    val p = plata.pesos
    Caja(fondo = Brush.linearGradient(listOf(Color(0xFF3B82F6).copy(alpha = if (k.oscuro) 0.24f else 0.15f), k.tarjeta)), relleno = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🇦🇷 TUS PESOS" + (if (plata.donde.isNotEmpty()) " EN ${plata.donde.uppercase()}" else " ARGENTINOS"), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
            BotonAyuda(paraQueSirve("ARS", alla, plata.donde))
        }
        Text(dinero(p.total), fontSize = 30.sp, fontWeight = FontWeight.Black, color = if (p.total < 0) k.rojo else k.texto, maxLines = 1)
        if (p.comprar > 0) Fila("🛒 Para comprar lo que falta", dinero(p.comprar))
        if (p.ruta > 0) Fila("⛽ Nafta y peaje de acá", dinero(p.ruta), if (plata.antesDeSalir) "ida y vuelta, con un margen" else "lo que falta pagar, con un margen")
        if (p.sinTocar >= 0) Fila("🔒 Sin tocar", dinero(p.sinTocar), "su respaldo", colorMonto = k.bien, grande = true, linea = false)
        else Fila("⚠️ No alcanza", "faltan " + dinero(-p.sinTocar), "para todo lo de arriba", colorMonto = k.rojo, linea = false)
    }
}

/** "Ya compré": viene todo puesto y se corrige solo si fue distinto. */
@Composable
fun DialogoYaCompre(c: PlataDelViaje.Compra, donde: String, hoy: String, alGuardar: (EnElCamino.Cambio) -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    var monto by remember { mutableStateOf(textoMonto(c.monto)) }
    var precio by remember { mutableStateOf(if (c.precio > 0) textoMonto(Math.round(c.precio * 100) / 100.0) else "") }
    val nueva = c.copy(monto = aNumero(monto), precio = aNumero(precio))
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("${Divisas.moneda(c.moneda).bandera} ¿Compraste esto?", fontWeight = FontWeight.Bold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Ya viene puesto. Cambialo solo si fue distinto.", fontSize = 14.sp, color = k.suave)
            CampoMonto(monto, { monto = it }, nombreDe(c.moneda), prefijo = Divisas.moneda(c.moneda).simbolo)
            CampoMonto(precio, { precio = it }, "A cuánto cada uno")
            Fila("Pagaste" + (if (donde.isNotEmpty()) " desde $donde" else ""), dinero(nueva.pesos), linea = false)
            BotonFuerte("✓ Sí, sumalos", habilitado = nueva.monto > 0 && nueva.pesos > 0) { alGuardar(EnElCamino.Cambio("ARS", nueva.pesos, c.moneda, nueva.monto, hoy)) }
        } },
        confirmButton = {}, dismissButton = { TextButton(onClick = alCerrar) { Text("Todavía no") } })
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
