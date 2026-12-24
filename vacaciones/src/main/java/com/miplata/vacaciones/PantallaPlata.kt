package com.miplata.vacaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.InformeViaje
import com.miplata.kotlin.nucleo.LinkAlojamiento
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.SalirCon
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.ui.cotizacionesGuardadas
import com.miplata.kotlin.ui.porDolarAlla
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

/* 💰 5 · La plata: quién pone cuánto contra lo que sale el viaje. Tu aguinaldo se lee solo de Mi plata;
   lo de tu pareja (u otro ahorro) se carga acá, sin tocar tus cuentas de Mi plata. */

private val COLORES_APORTE = listOf(Color(0xFFFF7A59), Color(0xFFA66BFF), Color(0xFF3B82F6), Color(0xFF10B981), Color(0xFFF59E0B))

@Composable
fun PantallaPlata(e: EstadoViaje, v: Vacaciones, fondo: Fondo, aguinaldo: Double?, hoy: String, alCambiar: (Fondo) -> Unit, alVolver: () -> Unit,
                  alDondeCargar: (() -> Unit)? = null, precios: com.miplata.kotlin.nucleo.PreciosDestino.Lista? = null,
                  alTanque: (Boolean) -> Unit = { e.tanqueMariela = it },
                  pg: com.miplata.kotlin.nucleo.ParaGastar.Resultado? = null, pesosAparte: Double = 0.0,
                  alCambie: (com.miplata.kotlin.nucleo.EnElCamino.Cambio) -> Unit = {},
                  alTener: (Map<String, Double>) -> Unit = {}) {
    var compre by remember { mutableStateOf(false) }
    val k = LocalColores.current
    var detalle by remember { mutableStateOf<Vacaciones.Parte?>(null) }   // 🔍 la ventanita de Comida o Salidas
    var editando by remember { mutableStateOf<Int?>(null) }   // índice del aporte; -1 = uno nuevo
    val sobra = fondo.total - v.total

    Cabecera("La plata", "¿alcanza para todo?", alVolver)
    val ctxS = androidx.compose.ui.platform.LocalContext.current
    var alojEnAlla by remember { mutableStateOf(alojEnAllaGuardado(ctxS)) }
    var banco by remember { mutableStateOf(dolarBanco(ctxS, v)) }
    val libre = remember(v, fondo.total) { com.miplata.kotlin.nucleo.PlataLibre.calcular(v, fondo.total) }
    val salir = remember(v, alojEnAlla, libre, banco) {
        SalirCon.calcular(v, alojEnAlla, porDolarAlla(ctxS, v.moneda, cotizacionesGuardadas(ctxS)), pesosAca(ctxS, v.moneda))?.conLibre(libre.libre, banco) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (pg != null) {
            CajaAlla(pg, pesosAparte, corta = false)
            if (v.fechaIda.isEmpty() || hoy < v.fechaIda) SalirConLoQueTienen(pg, v, (salir?.pesosIda ?: 0.0) + (salir?.pesosVuelta ?: 0.0)) { compre = true }
            /* ya salieron y no anotaron la compra de los de allá: se puede anotar igual */
            else if (pg.local <= 0) BotonSuave("＋ Anotar los ${Divisas.moneda(pg.moneda).nombre.lowercase()} que compraste") { compre = true }
        } else if (faltaLaPlata(v, pg)) CajaFaltaPlata(v, alTener) else TarjetaDisponible(libre, v, corta = false)
        if (compre && pg != null) DialogoCompreAlla(v, pg.comprar, hoy, alGuardar = { alCambie(it); compre = false }) { compre = false }
        TarjetaPrimerTanque(v, e.tanqueMariela, alTanque)
        /* lo que calculó el plan: plegado y con su nombre, para que no se confunda con lo que tienen */
        if (pg == null && salir != null && salir.allaTotal + (salir.alojDolares ?: 0.0) > 0) Desplegable("📋 Cuánto llevar según el plan") {
            SalirConCaja(salir, Ruta.corto(v.desde).substringBefore(',').ifBlank { "casa" }, banco,
                Ruta.corto(v.destino).substringBefore(',').ifBlank { "destino" }, conImprevistos = v.imprevistos > 0)
            AlojamientoEnQue(salir, v) { alojEnAlla = it; guardarAlojEnAlla(ctxS, it) }
            if (!salir.alojEnAlla && salir.dolaresTotal > 0.5) DolarDelBanco(banco) { banco = it; guardarDolarBanco(ctxS, it) }
            TambienLlevas(salir, v.imprevistos > 0)
        }
        Caja(fondo = Brush.linearGradient(listOf((if (sobra >= 0) k.bien else k.naranja).copy(alpha = if (k.oscuro) 0.22f else 0.16f), k.tarjeta, k.tarjeta))) {
            Etiqueta("Fondo del viaje")
            Text(dinero(fondo.total), fontSize = 32.sp, fontWeight = FontWeight.Black, color = k.texto)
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
                } else "💡 Poné la fecha de salida y te digo cuánto juntar.", fontSize = 13.sp, color = k.texto)
            }
        }

        Caja {
            Etiqueta("Quién pone")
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

        Caja {
            Etiqueta("En qué se va")
            val partes = v.desglose()
            if (partes.isEmpty()) Text("Todavía no hay gastos cargados.", fontSize = 13.sp, color = k.suave)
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

        /* 💵 la plata para separar en efectivo (con plan de carga) */
        val ctxP = androidx.compose.ui.platform.LocalContext.current
        if (pg == null && salir == null) InformeViaje.efectivo(v, pesosAca(ctxP, v.moneda))?.let { ef ->
            val mo = com.miplata.kotlin.nucleo.Divisas.moneda(v.moneda)
            Caja {
                Etiqueta("💵 Plata para separar en efectivo", ayuda = "Lo que conviene llevar en efectivo, separado por moneda: pesos para la nafta y los peajes de Argentina, pesos chilenos para peajes y bencina de allá (y cuántos pesos sale comprarlos acá), y dólares para cambiar allá el resto.")
                Fila("🇦🇷 Pesos", dinero(ef.pesos), "nafta" + if (ef.pesos > v.naftaAca) " + peajes de Argentina" else "")
                if (ef.alla > 0) Fila("${mo.bandera} ${mo.nombre}", montoMoneda(ef.alla, v.moneda),
                    "peajes" + (if (v.litrosAfuera > 0) " + bencina" else "") + " · comprándolos acá: unos ${dinero(ef.pesosParaComprarAlla)}")
                ef.dolares?.let { Fila("🇺🇸 Dólares", dolaresTxt(it), "para lo demás", linea = false) }
            }
        }

        /* 💵 cuántos dólares comprar para lo de allá */
        val usd = InformeViaje.dolaresParaAfuera(v)
        if (pg == null && salir == null && v.usaOtraMoneda && usd != null && usd > 0) Caja {
            Etiqueta("💵 Dólares para comprar")
            Text(dolaresTxt(usd), fontSize = 28.sp, fontWeight = FontWeight.Black, color = k.bien)
            Text("Para lo que se paga allá (alojamiento, bencina, peajes, comida y salidas). Los comprás acá al oficial y allá los cambiás por la moneda de allá.",
                fontSize = 12.5.sp, color = k.suave)
        }
        Text("Esta plata vive solo en Mis vacaciones: en Mi plata tus cuentas quedan como están.", fontSize = 12.sp, color = k.suave)
        BotonFuerte("✓ Listo", alTocar = alVolver)
    }

    editando?.let { i ->
        val actual = fondo.aportes.getOrNull(i)
        DialogoAporte(actual, aguinaldo, alCerrar = { editando = null },
            alGuardar = { a -> alCambiar(Fondo(if (actual == null) fondo.aportes + a else fondo.aportes.mapIndexed { j, x -> if (j == i) a else x })); editando = null },
            alBorrar = if (actual == null) null else ({ alCambiar(Fondo(fondo.aportes.filterIndexed { j, _ -> j != i })); editando = null }))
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
                fontSize = 12.sp, color = k.naranja)
            if (!deMiPlata) CampoMonto(monto, { monto = it }, "¿Cuánto pone?")
        } },
        confirmButton = { Button(onClick = { alGuardar(Aporte(nombre.trim().ifBlank { "Aporte" }, if (deMiPlata) aguinaldo ?: actual?.monto ?: 0.0 else aNumero(monto), deMiPlata)) }) { Text("Guardar") } },
        dismissButton = { Row {
            if (alBorrar != null) TextButton(onClick = alBorrar) { Text("Quitar", color = k.rojo) }
            TextButton(onClick = alCerrar) { Text("Cancelar") }
        } })
}


/* ---------- 💵 Salí de Mendoza con… ---------- */

/** ¿El alojamiento se paga con la moneda de allá? (si no, en dólares). Arranca en dólares. */
fun alojEnAllaGuardado(ctx: android.content.Context): Boolean =
    ctx.getSharedPreferences("divisas", android.content.Context.MODE_PRIVATE).getBoolean("aloj_en_alla", false)
fun guardarAlojEnAlla(ctx: android.content.Context, si: Boolean) =
    ctx.getSharedPreferences("divisas", android.content.Context.MODE_PRIVATE).edit().putBoolean("aloj_en_alla", si).apply()

/** 🏦 Lo que cobra el banco de Martin por 1 dólar (prefs "divisas"/"banco_USD"); si no lo cargó, el oficial del viaje. */
fun dolarBanco(ctx: android.content.Context, v: Vacaciones): Double =
    ctx.getSharedPreferences("divisas", android.content.Context.MODE_PRIVATE).getString("banco_USD", null)?.toDoubleOrNull()?.takeIf { it > 0 } ?: v.dolar
fun guardarDolarBanco(ctx: android.content.Context, n: Double) =
    ctx.getSharedPreferences("divisas", android.content.Context.MODE_PRIVATE).edit().putString("banco_USD", n.toString()).apply()

/** La tarjeta grande. Con el alojamiento en dólares: arriba los dólares del banco y abajo los de allá solo para la ruta.
    Con el alojamiento en la moneda de allá: cuánta comprar acá y los dos sobres (como antes). */
@Composable
fun SalirConCaja(s: SalirCon.Resultado, desde: String, banco: Double = 0.0, destino: String = "destino", conImprevistos: Boolean = true) {
    val blanco = Color.White
    val mo = Divisas.moneda(s.alla)
    if (!s.alojEnAlla && s.dolaresTotal > 0.5) { SalirConDolares(s, desde, banco, destino, conImprevistos); return }
    Caja(fondo = ATARDECER, relleno = 16.dp) {
        Text("💵 SALÍ DE ${desde.uppercase()} CON", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = blanco.copy(alpha = 0.9f))
        Text(montoMoneda(s.allaTotal, s.alla), fontSize = 30.sp, fontWeight = FontWeight.Black, color = blanco)
        Text(plural(mo.nombre) + if (s.pesosParaComprar > 0) " · comprándolos en $desde te salen unos ${dinero(s.pesosParaComprar)}" else "",
            fontSize = 13.5.sp, color = blanco.copy(alpha = 0.95f))
        fun cuantos(n: Int) = "$n peaje${if (n != 1) "s" else ""}"
        Sobre("🚗", "Sobre de la IDA",
            listOfNotNull(if (s.peajesIda > 0) cuantos(s.peajesIda) + " de ${com.miplata.kotlin.nucleo.RutaPorTramo.pais(s.alla)}" else null,
                if (s.alojEnAlla) "alojamiento" else null).joinToString(" + ").ifBlank { "nada para pagar allá" },
            montoMoneda(s.allaIda, s.alla))
        if (s.idaYVuelta) Sobre("🏠", "Sobre de la VUELTA",
            listOfNotNull(if (s.bencinaVuelta) "bencina en Los Andes" else null, if (s.peajesVuelta > 0) cuantos(s.peajesVuelta) else null)
                .joinToString(" + ").ifBlank { "nada para pagar allá" } + " · ¡no lo toques!",
            montoMoneda(s.allaVuelta, s.alla))
    }
}

@Composable
private fun SalirConDolares(s: SalirCon.Resultado, desde: String, banco: Double, destino: String, conImprevistos: Boolean) {
    val blanco = Color.White
    @Composable fun Bloque(contenido: @Composable ColumnScope.() -> Unit) =
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(blanco.copy(alpha = 0.18f)).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp), content = contenido)
    @Composable fun Titulo(monto: String, cual: String) = Row(verticalAlignment = Alignment.Bottom) {
        Text(monto, fontSize = 26.sp, fontWeight = FontWeight.Black, color = blanco, modifier = Modifier.weight(1f))
        Text(cual, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = blanco)
    }
    Caja(fondo = ATARDECER, relleno = 16.dp) {
        Text("💵 SALÍ DE ${desde.uppercase()} CON", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = blanco.copy(alpha = 0.9f))
        Bloque {
            Titulo(dolaresTxt(s.dolaresTotal), "🇺🇸 dólares")
            if (banco > 0) Text("comprados en tu banco a ${dinero(banco)} → ${dinero(Math.ceil(s.dolaresTotal) * banco)}",
                fontSize = 13.sp, color = blanco, fontWeight = FontWeight.SemiBold)
            Text(listOfNotNull(s.alojDolares?.let { "alojamiento ${dolaresTxt(it)}" },
                s.dolaresResto?.takeIf { it > 0.5 }?.let { (if (conImprevistos) "comida, salidas e imprevistos " else "comida y salidas ") + dolaresTxt(it) },
                s.dolaresLibres.takeIf { it >= 1 }?.let { "libre ${dolaresTxt(it)}" }).joinToString(" + ") +
                " · para cambiar en $destino o pagar con tarjeta", fontSize = 12.5.sp, color = blanco.copy(alpha = 0.95f), lineHeight = 16.sp)
        }
        if (s.allaTotal > 0) Bloque {
            Titulo(montoMoneda(s.allaTotal, s.alla), "${Divisas.moneda(s.alla).bandera} solo la ruta")
            if (s.pesosParaComprar > 0) Text("comprándolos en $desde te salen unos ${dinero(s.pesosParaComprar)}", fontSize = 13.sp, color = blanco)
            fun cuantos(n: Int) = "$n peaje${if (n != 1) "s" else ""}"
            Row(Modifier.padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOfNotNull(
                    Triple("🚗 Sobre de la IDA", montoMoneda(s.allaIda, s.alla), if (s.peajesIda > 0) cuantos(s.peajesIda) + " de ${com.miplata.kotlin.nucleo.RutaPorTramo.pais(s.alla)}" else "nada para pagar"),
                    if (s.idaYVuelta) Triple("🏠 Sobre de la VUELTA", montoMoneda(s.allaVuelta, s.alla),
                        listOfNotNull(if (s.bencinaVuelta) "bencina" else null, if (s.peajesVuelta > 0) cuantos(s.peajesVuelta) else null).joinToString(" + ")
                            .ifBlank { "nada para pagar" } + " · ¡no lo toques!") else null
                ).forEach { (t, m, d) ->
                    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(blanco.copy(alpha = 0.16f)).padding(8.dp)) {
                        Text(t, fontSize = 11.5.sp, color = blanco)
                        Text(m, fontSize = 15.sp, fontWeight = FontWeight.Black, color = blanco)
                        Text(d, fontSize = 11.5.sp, color = blanco.copy(alpha = 0.95f), lineHeight = 14.sp)
                    }
                }
            }
        }
        s.ahorroConDolares(banco)?.takeIf { it >= 1000 }?.let { a ->
            Text("✓ Así gastás unos ${dinero(Math.round(a / 1000.0) * 1000.0)} menos que comprando todos los ${plural(Divisas.moneda(s.alla).nombre)} en $desde",
                fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0C7A4A),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(blanco).padding(horizontal = 12.dp, vertical = 10.dp))
        }
    }
}

/** 🏦 El dólar de tu banco, para saber cuántos pesos separar. Se toca y se cambia. */
@Composable
private fun DolarDelBanco(banco: Double, alCambiar: (Double) -> Unit) {
    val k = LocalColores.current
    var editando by remember { mutableStateOf(false) }
    Caja(alTocar = { editando = true }) {
        Etiqueta("🏦 Dólar en tu banco ✏️")
        Fila("Lo que te cobra tu banco por 1 dólar", if (banco > 0) dinero(banco) else "Cargalo", "tocá para cambiarlo si sube o baja", linea = false)
    }
    if (editando) {
        var txt by remember { mutableStateOf(if (banco > 0) textoMonto(banco) else "") }
        AlertDialog(onDismissRequest = { editando = false }, containerColor = k.tarjeta,
            title = { Text("🏦 Dólar en tu banco", fontWeight = FontWeight.Bold) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cuántos pesos te cobra tu banco por 1 dólar hoy (para comprarlos y sacarlos en efectivo).", fontSize = 14.sp, color = k.suave)
                CampoMonto(txt, { txt = it }, "Pesos por dólar")
            } },
            confirmButton = { TextButton(onClick = { aNumero(txt).takeIf { it > 0 }?.let(alCambiar); editando = false }) { Text("Guardar", fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { editando = false }) { Text("Cancelar") } })
    }
}

@Composable
private fun Sobre(icono: String, titulo: String, detalle: String, monto: String) {
    val blanco = Color.White
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(blanco.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(icono, fontSize = 24.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = blanco)
            Text(detalle, fontSize = 12.5.sp, color = blanco.copy(alpha = 0.95f), lineHeight = 16.sp)
        }
        Spacer(Modifier.width(8.dp))
        Text(monto, fontSize = 16.sp, fontWeight = FontWeight.Black, color = blanco)
    }
}

/** 🏡 El alojamiento: ¿lo pagás en dólares o en la moneda de allá? */
@Composable
private fun AlojamientoEnQue(s: SalirCon.Resultado, v: Vacaciones, alCambiar: (Boolean) -> Unit) {
    if (s.alojamiento <= 0 || s.alojMoneda == "ARS") return
    val k = LocalColores.current
    val mo = Divisas.moneda(s.alla)
    Caja {
        Etiqueta("🏡 Alojamiento · lo pago en")
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(k.campo).padding(3.dp)) {
            listOf(false to "🇺🇸 Dólares → ${corta(s.alla).lowercase()} allá", true to "${mo.bandera} ${corta(s.alla)} de acá").forEach { (enAlla, txt) ->
                val elegido = s.alojEnAlla == enAlla
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (elegido) k.tarjeta else Color.Transparent)
                    .clickable(enabled = enAlla.not() || s.alojAlla != null) { alCambiar(enAlla) }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center) {
                    Text(txt, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (elegido) k.texto else k.suave)
                }
            }
        }
        val nombre = LinkAlojamiento.partes(LinkAlojamiento.limpiarNombre(v.nombreAloj)).first.ifBlank { "Alojamiento" }
        val noches = "${v.dias} noche${if (v.dias != 1) "s" else ""}"
        if (s.alojEnAlla && s.alojAlla != null)
            Fila(nombre, montoMoneda(s.alojAlla, s.alla),
                if (s.alojMoneda == "USD") "$noches · ${montoMoneda(s.alojamiento, "USD")} al cambio de hoy · va en el sobre de la ida" else "$noches · va en el sobre de la ida", linea = false)
        else Fila(nombre, s.alojDolares?.let { montoMoneda(it, "USD") } ?: montoMoneda(s.alojamiento, s.alojMoneda),
            "$noches" + (if (s.alojMoneda != "USD") " · ${montoMoneda(s.alojamiento, s.alojMoneda)} · cambiás los dólares al llegar" else " · lo pagás al llegar"), linea = false)
        if (s.alojAlla == null) Text("Para pasarlo a ${plural(mo.nombre)} falta la cotización: traela en Cambio.", fontSize = 12.sp, color = k.naranja)
    }
}

/** Lo demás que llevás: dólares para comer y pasear, y los pesos de cada tramo. */
@Composable
private fun TambienLlevas(s: SalirCon.Resultado, conImprevistos: Boolean) {
    Caja {
        Etiqueta("También llevás")
        val filas = buildList {
            if (s.alojEnAlla) s.dolaresResto?.takeIf { it > 0.5 }?.let { add(Triple("🇺🇸 Dólares para lo demás", if (conImprevistos) "comida, salidas e imprevistos · los cambiás allá" else "comida y salidas · los cambiás allá", dolaresTxt(it))) }
            if (s.alojEnAlla && s.dolaresLibres >= 1) add(Triple("🎉 Dólares libres", "para gastar allá en lo que quieran", dolaresTxt(s.dolaresLibres)))
            if (s.pesosIda > 0) add(Triple("🇦🇷 Pesos para la ida", "nafta y peajes de Argentina", dinero(s.pesosIda)))
            if (s.idaYVuelta && s.pesosVuelta > 0) add(Triple("🇦🇷 Pesos para la vuelta", "llenar en Uspallata y reponer al llegar", dinero(s.pesosVuelta)))
        }
        filas.forEachIndexed { i, (t, d, m) -> Fila(t, m, d, linea = i < filas.lastIndex) }
    }
}

/** "Peso chileno" → "pesos chilenos". */
private fun plural(nombre: String): String = nombre.lowercase().split(' ').joinToString(" ") { p ->
    if (p.endsWith("s") || p.isEmpty()) p else if (p.last() in "aeiou") p + "s" else p + "es" }
/** Para el botón: "Chilenos", "Uruguayos", "Reales"… */
private fun corta(codigo: String): String = when (codigo) {
    "CLP" -> "Chilenos"; "UYU" -> "Uruguayos"; "BRL" -> "Reales"; "PYG" -> "Guaraníes"; "BOB" -> "Bolivianos"
    else -> Divisas.moneda(codigo).nombre }
