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
import com.miplata.kotlin.nucleo.ParaVolver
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

/* 🏖️ Lo que tienen (igual que el banco), cómo lo llevan y cuánto da por día en Chile: una sola cuenta, con lo que tienen de verdad
   (nucleo/ParaGastar). La usan el panel, La plata y Gastos; la página de Mariela muestra la misma. */

/** Lo que les queda por moneda, según lo anotado. */
fun quedaPorMoneda(b: Bolsillo, anotados: List<Anotado>): Map<String, Double> = EnElCamino.bolsillo(b.inicio, anotados.salioDe(b), b.cambios)


/** null = no aplica (viaje sin otra moneda) o todavía no cargaron dólares ni plata de allá. */
fun paraGastar(ctx: android.content.Context, v: Vacaciones, b: Bolsillo, anotados: List<Anotado>, hoy: String): ParaGastar.Resultado? =
    ParaGastar.calcular(v, quedaPorMoneda(b, anotados), anotados.map { it.parada }.toSet(),
        cuentasEfectivo(ctx, v.moneda).porDolarAlla.takeIf { it > 0 } ?: if (v.cambio > 0) v.dolar / v.cambio else 0.0, hoy)

/** Todo lo que muestra "La plata": lo de allá ([pg]), lo que falta comprar y los pesos partidos. */
class LaPlata(val pg: ParaGastar.Resultado?, val faltan: List<PlataDelViaje.Compra>, val pesos: PlataDelViaje.Pesos, val donde: String, val antesDeSalir: Boolean,
              /** 📱 Los dólares que van en Prex: los que eligieron o, para Chile, los que sugiere la app. */
              val prex: Double = 0.0,
              /** No compran acá la moneda de allá: cambian dólares al cruzar. */
              val cambianAlla: Boolean = false,
              /** 🛣️ Los últimos días: lo que hay que guardar para volver (null = no toca). */
              val volver: ParaVolver.Aviso? = null)

fun laPlata(ctx: android.content.Context, v: Vacaciones, b: Bolsillo, anotados: List<Anotado>, hoy: String, volverListo: Boolean = false): LaPlata {
    val tienen = quedaPorMoneda(b, anotados); val hechas = anotados.map { it.parada }.toSet()
    val pg = paraGastar(ctx, v, b, anotados, hoy)
    val precioDolar = LoQueQueda.precioDeCompra("USD", b.cambios, 0.0).takeIf { it > 0 } ?: dolarBanco(ctx, v)
    val faltan = pg?.let { PlataDelViaje.faltaComprar(v, it, b.falta, precioDolar, cuentasEfectivo(ctx, v.moneda).pesosAca, hoy, b.cambianAlla) }.orEmpty()
    return LaPlata(pg, faltan, PlataDelViaje.pesos(v, tienen, faltan, hechas), b.donde, v.fechaIda.isEmpty() || hoy < v.fechaIda,
        PlataDelViaje.enPrex(b.prex ?: 0.0.takeIf { v.moneda != "CLP" }, pg?.dolares ?: 0.0), b.cambianAlla && (pg?.local ?: 0.0) <= 0,
        ParaVolver.calcular(v, hechas, hoy, volverListo))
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
        Text("🏦 LO QUE TENÉS", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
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

/** 📅 Cuánto da por día allá. El botón CLP | US$ cambia solo esta caja. [corta] = la del inicio, con lo que tienen en un renglón. */
@Composable
fun CajaPorDia(plata: LaPlata, corta: Boolean, alTocar: (() -> Unit)? = null) {
    val p = plata.pg ?: return
    val k = LocalColores.current
    val enDolares = VerEn.dolares(LocalContext.current)
    fun m(n: Double) = if (enDolares) dolaresTxt(n / p.porDolar) else montoMoneda(p.redondo(n), p.moneda)
    val dias = "${p.dias} día${if (p.dias > 1) "s" else ""}"
    Caja(fondo = Brush.linearGradient(listOf(k.bien.copy(alpha = if (k.oscuro) 0.24f else 0.17f), k.tarjeta)), relleno = 16.dp, alTocar = alTocar) {
        if (corta) Text("🏦 Tenés " + tienenTxt(plata), fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, color = k.texto)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📅 PARA GASTAR POR DÍA", Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
            BotonMoneda(p.moneda)
        }
        if (p.total < 0) Text("No alcanza: faltan ${m(-p.total)}", fontSize = 22.sp, fontWeight = FontWeight.Black, color = k.rojo)
        else {
            Text(m(p.porDia), fontSize = 34.sp, fontWeight = FontWeight.Black, color = k.texto, maxLines = 1)
            enArDe(p, p.porDia)?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = k.suave) }
            Text("para los dos, en ${pais(p.moneda)}, $dias", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = k.texto)
        }
        if (corta) {
            if (plata.faltan.isNotEmpty()) Text("🛒 Falta comprar ${plata.faltan.joinToString(" y ") { compraTxt(it) }} ›", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = k.naranja)
        } else {
            val separa = listOfNotNull(if (p.ruta > 0) "${m(p.ruta)} para " + (if (p.vuelta > 0) "peajes y bencina de ${pais(p.moneda)}" else "peajes de ${pais(p.moneda)}") else null,
                if (p.alojamiento > 0) "${m(p.alojamiento)} del alojamiento sin pagar" else null)
            if (separa.isNotEmpty()) Text("Ya separé ${separa.joinToString(" y ")}.", fontSize = 13.5.sp, lineHeight = 18.sp, color = k.suave)
        }
    }
}

/** 🛣️ Los últimos días: cuánto guardar para los peajes y la bencina de la vuelta. "Ya los tengo" lo apaga en los dos teléfonos.
    En el inicio ([corta]) después desaparece; en La plata queda un renglón para volver atrás. */
@Composable
fun CajaParaVolver(plata: LaPlata, hoy: String, corta: Boolean, alListo: (Boolean) -> Unit) {
    val a = plata.volver ?: return
    val k = LocalColores.current
    val monto = montoMoneda(a.monto, a.moneda)
    if (a.listo) {
        if (!corta) Caja { Row(verticalAlignment = Alignment.CenterVertically) {
            Text("✓ Ya tenés $monto para volver", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = k.bien)
            Text("Todavía no", Modifier.clip(RoundedCornerShape(12.dp)).clickable { alListo(false) }.padding(horizontal = 10.dp, vertical = 13.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = k.suave)
        } }
        return
    }
    Caja(fondo = Brush.linearGradient(listOf(k.naranja.copy(alpha = if (k.oscuro) 0.30f else 0.24f), k.tarjeta)), relleno = 16.dp) {
        Text("🛣️ PARA VOLVER ${ParaVolver.cuando(a.fechaVuelta, hoy).uppercase()}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.naranja)
        Text("Guardá $monto", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black, color = k.texto)
        (plata.pg?.let { enArDe(it, a.monto) } ?: enAr(a.monto, a.moneda))?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = k.suave) }
        Text("En efectivo, para ${a.para} de ${pais(a.moneda)}." + if (corta) "" else " Ya están separados de lo que gastan por día.", fontSize = 15.sp, lineHeight = 20.sp, color = k.texto)
        BotonSuave("✓ Ya los tengo", Modifier) { alListo(true) }
    }
}

private fun tienenTxt(plata: LaPlata): String {
    val p = plata.pg ?: return ""
    val l = listOfNotNull(dolaresTxt(p.dolares).takeIf { p.dolares != 0.0 }, montoMoneda(p.local, p.moneda).takeIf { p.local > 0 }, dinero(plata.pesos.total).takeIf { plata.pesos.total != 0.0 })
    return if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " y " + l.last()
}

/** Un número que se corrige tocándolo. */
@Composable
private fun Corregible(titulo: String, monto: String, abajo: String?, detalle: String?, ayuda: Ayuda?, linea: Boolean, alTocar: () -> Unit) {
    val k = LocalColores.current
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(titulo, Modifier.weight(1f, fill = false), fontSize = 15.5.sp, color = k.texto)
                    if (ayuda != null) BotonAyuda(ayuda)
                }
                if (detalle != null) Text(detalle, fontSize = 12.5.sp, lineHeight = 16.sp, color = k.suave)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = alTocar).padding(horizontal = 6.dp, vertical = 5.dp), horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(monto, fontSize = 21.sp, fontWeight = FontWeight.Black, color = k.texto, maxLines = 1)
                    Text(" ✎", fontSize = 15.sp, color = k.suave)
                }
                if (abajo != null) Text(abajo, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = k.suave)
            }
        }
        if (linea) Box(Modifier.fillMaxWidth().height(1.dp).background(k.linea))
    }
}

/** 🏦 Lo que tienen, igual que el banco, y lo que falta comprar. Cada número se corrige tocándolo.
    [alTener] recibe la moneda y cuánto tienen; [alFaltar], cuánto quieren comprar de la moneda de allá. */
@Composable
fun CajaLoQueTenes(plata: LaPlata, alTener: (String, Double) -> Unit, alFaltar: (String, Double) -> Unit, alCambiarAlla: (Boolean) -> Unit, alComprar: (PlataDelViaje.Compra) -> Unit) {
    val p = plata.pg ?: return
    val k = LocalColores.current
    val alla = p.moneda
    var tocada by remember { mutableStateOf<String?>(null) }
    var falta by remember { mutableStateOf<PlataDelViaje.Compra?>(null) }
    Caja(relleno = 16.dp) {
        Text("🏦 LO QUE TENÉS", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
        Text("Si un número no es ese, tocalo y corregilo.", fontSize = 13.sp, color = k.suave)
        Corregible("🇺🇸 Dólares", dolaresTxt(p.dolares), enAr(p.dolares, "USD"), null, paraQueSirve("USD", alla, plata.donde), true) { tocada = "USD" }
        Corregible("🇦🇷 Argentinos", dinero(plata.pesos.total), null, null, paraQueSirve("ARS", alla, plata.donde), true) { tocada = "ARS" }
        Corregible("${Divisas.moneda(alla).bandera} ${nombreDe(alla)}", (if (p.local < 0) "−" else "") + montoMoneda(Math.abs(p.local), alla), enAr(p.local, alla),
            if (p.local < 0) "ya pagado allá, con dólares o tarjeta" else null, paraQueSirve(alla, alla, plata.donde), false) { tocada = alla }
        if (plata.antesDeSalir) FaltaComprar(plata, alCambiarAlla, { falta = it }, alComprar)
    }
    tocada?.let { mon ->
        val hay = when (mon) { "USD" -> p.dolares; "ARS" -> plata.pesos.total; else -> p.local }
        DialogoNumero("${Divisas.moneda(mon).bandera} ¿Cuánto tenés ahora?", if (mon == "ARS") "Argentinos" else nombreDe(mon), mon, hay, "Poné lo mismo que ves en el banco o en la mano.",
            alGuardar = { alTener(mon, it); tocada = null }) { tocada = null }
    }
    falta?.let { c ->
        DialogoNumero("${Divisas.moneda(c.moneda).bandera} ¿Cuánto vas a comprar?", nombreDe(c.moneda), c.moneda, c.monto, "Si no vas a comprar, poné 0.",
            alGuardar = { alFaltar(c.moneda, it); falta = null }) { falta = null }
    }
}

/** 🛒 Falta comprar: no está contado hasta que tocan "Ya compré". */
@Composable
private fun FaltaComprar(plata: LaPlata, alCambiarAlla: (Boolean) -> Unit, alCorregir: (PlataDelViaje.Compra) -> Unit, alComprar: (PlataDelViaje.Compra) -> Unit) {
    val alla = plata.pg?.moneda ?: return
    val k = LocalColores.current
    plata.faltan.forEach { c ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(k.naranja.copy(alpha = if (k.oscuro) 0.16f else 0.11f)).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { alCorregir(c) }) {
                    Text("🛒 Falta comprar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = k.naranja)
                    Text("${compraTxt(c)} ✎", fontSize = 18.sp, fontWeight = FontWeight.Black, color = k.texto)
                    Text(listOfNotNull(if (c.pesos > 0) arTxt(c.pesos) else null, if (c.moneda != "USD") "para los peajes de ida" else null).joinToString(", "),
                        fontSize = 13.sp, lineHeight = 17.sp, color = k.suave)
                    /* eligieron menos de lo que conviene: se dice, no se les pisa el número */
                    val conviene = ParaGastar.paraArrancar(plata.pg.ida)
                    if (c.moneda == alla && c.monto < conviene) Text("Mejor ${montoMoneda(conviene, alla)}, por si suben o tocan horario caro",
                        fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = k.naranja)
                }
                Spacer(Modifier.width(10.dp))
                val forma = RoundedCornerShape(12.dp)
                Text("Ya compré", Modifier.clip(forma).background(k.tarjeta).border(1.5.dp, k.bien, forma).clickable { alComprar(c) }.padding(horizontal = 14.dp, vertical = 12.dp),
                    fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = k.bien)
            }
            if (c.moneda == alla) Text("Mejor cambio dólares al cruzar ›", Modifier.clip(RoundedCornerShape(10.dp)).clickable { alCambiarAlla(true) }.padding(vertical = 8.dp),
                fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = k.suave)
        }
    }
    if (plata.cambianAlla) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Los ${nombreDe(alla).lowercase()} los sacás cambiando dólares al cruzar.", Modifier.weight(1f), fontSize = 13.5.sp, lineHeight = 18.sp, color = k.suave)
        Text("Volver", Modifier.clip(RoundedCornerShape(10.dp)).clickable { alCambiarAlla(false) }.padding(10.dp), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = k.suave)
    }
}

/** 🧳 Cómo lo llevan: qué va en Prex y qué en la mano. Se toca el de Prex y lo de la mano sale solo.
    Los montos salen antes de viajar; allá queda dónde sirve cada una. */
@Composable
fun CajaComoLlevarla(plata: LaPlata, alPrex: (Double) -> Unit) {
    val p = plata.pg ?: return
    if (plata.prex <= 0 && p.moneda != "CLP") return   // dónde sirve cada una lo averiguamos para Chile
    val ll = PlataDelViaje.comoLlevarla(p, plata.prex)
    val k = LocalColores.current
    var tocado by remember { mutableStateOf(false) }
    val antes = plata.antesDeSalir && p.dolares > 0
    Caja(relleno = 16.dp) {
        Text(if (antes) "🧳 CÓMO LO LLEVÁS" else "🧳 CON QUÉ PAGAR", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
        if (antes) {
            Corregible("📱 En Prex", dolaresTxt(ll.prex), enAr(ll.prex, "USD"), "súper, restaurantes y negocios", null, true) { tocado = true }
            Fila("💵 En mano", dolaresTxt(ll.billetesUsd), "para cambiar allá", montoAbajo = enAr(ll.billetesUsd, "USD"), grande = true)
            if (ll.billetesAlla > 0) Fila("💵 En mano", montoMoneda(ll.billetesAlla, p.moneda), "peajes, ferias y propinas", montoAbajo = enAr(ll.billetesAlla, p.moneda), grande = true)
        } else {
            Fila("💵 En mano", "", "peajes, ferias y propinas")
            Fila("📱 Con Prex", "", "súper, restaurantes y negocios")
        }
        Fila("❓ Preguntá antes", "", "bencina, tren y museos: puede que no tomen Prex", linea = false)
    }
    if (tocado) DialogoNumero("📱 ¿Cuántos dólares van en Prex?", "Dólares", "USD", ll.prex, "El resto de los ${dolaresTxt(p.dolares)} queda en mano.",
        alGuardar = { alPrex(it.coerceAtMost(p.dolares)); tocado = false }) { tocado = false }
}

/** 🇦🇷 Los pesos argentinos, partidos en para qué son. Va plegado. */
@Composable
fun ParaQueSonLosPesos(plata: LaPlata) {
    val k = LocalColores.current
    val p = plata.pesos
    if (p.comprar > 0) Fila("🛒 Para comprar lo que falta", dinero(p.comprar))
    if (p.ruta > 0) Fila("⛽ Nafta y peaje de acá", dinero(p.ruta), if (plata.antesDeSalir) "ida y vuelta, con un margen" else "lo que falta pagar, con un margen")
    if (p.sinTocar >= 0) Fila("🔒 Sin tocar", dinero(p.sinTocar), "su respaldo", colorMonto = k.bien, grande = true, linea = false)
    else Fila("⚠️ No alcanza", "faltan " + dinero(-p.sinTocar), "para todo lo de arriba", colorMonto = k.rojo, linea = false)
}

/** ✎ Corregir un solo número. */
@Composable
private fun DialogoNumero(titulo: String, etiqueta: String, moneda: String, valor: Double, texto: String, alGuardar: (Double) -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    var t by remember { mutableStateOf(textoMonto(Math.round(valor).toDouble().coerceAtLeast(0.0))) }
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text(titulo, fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(texto, fontSize = 14.sp, color = k.suave)
            CampoMonto(t, { t = it }, etiqueta, prefijo = Divisas.moneda(moneda).simbolo)
        } },
        confirmButton = { TextButton(onClick = { alGuardar(aNumero(t)) }) { Text("Guardar", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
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
