package com.miplata.vacaciones

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.PreciosDestino
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.ZonasDestino
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda

/* 🏘️ ¿Dónde conviene alojarse? Tu reserva contra otra zona (Concón, Valparaíso, Reñaca…).
   El precio por noche de las otras zonas lo cargás vos (Airbnb y Booking no dejan leer sus precios) y queda guardado.
   Esta pantalla NO cambia el destino del viaje. Las cuentas están en nucleo/ZonasDestino. */

private object ZonasGuardadas {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("zonas", Context.MODE_PRIVATE)
    fun noche(ctx: Context, zona: String): Double? = prefs(ctx).getFloat("noche_$zona", 0f).toDouble().takeIf { it > 0 }
    fun guardarNoche(ctx: Context, zona: String, clp: Double) = prefs(ctx).edit().putFloat("noche_$zona", clp.toFloat()).apply()
    fun diasAVina(ctx: Context): Int = prefs(ctx).getInt("dias_vina", 3)
    fun guardarDiasAVina(ctx: Context, n: Int) = prefs(ctx).edit().putInt("dias_vina", n).apply()
    fun elegida(ctx: Context): String? = prefs(ctx).getString("elegida", null)
    fun guardarElegida(ctx: Context, z: String) = prefs(ctx).edit().putString("elegida", z).apply()
}

private fun clp(n: Double) = montoMoneda(n, "CLP")
private val ROSA = Color(0xFFE8487E)

@Composable
fun PantallaZonas(v: Vacaciones, lista: PreciosDestino.Lista?, hoy: String, alVolver: () -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val aPesos = aPesosDelViaje(v)
    val noches = v.dias.coerceAtLeast(1)
    val reserva = ZonasDestino.zonaDe(v.destino) ?: "Viña del Mar"
    Cabecera("¿Dónde conviene?", "$noches noches · 2 personas · el viaje sigue en $reserva hasta que lo cambies", alVolver)
    if (lista == null) {
        Caja { Text("Todavía no hay precios guardados. Se bajan solos cuando el teléfono tiene internet.", fontSize = 14.sp, color = k.suave) }
        return
    }
    /* tu reserva, pasada a pesos chilenos (el alojamiento puede estar en dólares o en pesos) */
    val nocheReserva: Double? = remember(v, aPesos) {
        v.alojamiento?.let { a ->
            val mon = a.moneda.ifEmpty { if (a.extranjera) v.moneda else "ARS" }
            val unClp = aPesos.de(1.0, "CLP")
            if (a.monto <= 0 || unClp <= 0) null
            else if (mon == "CLP") a.monto else Math.round(aPesos.de(a.monto, mon) / unClp / 100.0) * 100.0
        }
    }
    val otras = ZonasDestino.ZONAS.filter { it != reserva }
    var elegida by remember { mutableStateOf(ZonasGuardadas.elegida(ctx)?.takeIf { it in otras } ?: otras.firstOrNull { it == "Concón" } ?: otras.first()) }
    var diasAVina by remember { mutableIntStateOf(ZonasGuardadas.diasAVina(ctx)) }
    var version by remember { mutableIntStateOf(0) }   // para releer el precio guardado después de editarlo
    var editando by remember { mutableStateOf<String?>(null) }
    val nocheOtra = remember(elegida, version) { ZonasGuardadas.noche(ctx, elegida) }
    val base = ZonasDestino.opcion(lista, reserva, nocheReserva, noches, diasAVina)
    val otra = ZonasDestino.opcion(lista, elegida, nocheOtra, noches, diasAVina)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        /* las zonas para comparar */
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChipZona(reserva, reservada = true, elegida = false) {}
            otras.forEach { z -> ChipZona(z, reservada = false, elegida = z == elegida) { elegida = z; ZonasGuardadas.guardarElegida(ctx, z) } }
        }

        TarjetaZona(base, "TU RESERVA", k.bien, borde = null,
            alojDetalle = nocheReserva?.let { "${clp(it)} por noche × $noches" } ?: "cargalo en Alojamiento", alEditar = null,
            alDias = null, lista = lista)
        TarjetaZona(otra, if (nocheOtra != null) "LO QUE ENCONTRASTE" else "PARA COMPARAR", ROSA, borde = ROSA,
            alojDetalle = nocheOtra?.let { "${clp(it)} por noche × $noches" } ?: "todavía no cargaste un precio",
            alEditar = { editando = elegida },
            alDias = { n -> diasAVina = n; ZonasGuardadas.guardarDiasAVina(ctx, n) }, lista = lista)

        /* el resultado */
        val a = ZonasDestino.ahorro(base, otra)
        if (a == null) Caja {
            Text(if (base.alojamiento == null) "Para comparar falta el precio de tu reserva: cargalo en Alojamiento."
                else "Cargá lo que encontraste por noche en $elegida y te digo cuánto te ahorrás (o cuánto más te sale).",
                fontSize = 14.sp, color = k.suave)
            if (base.alojamiento != null) BotonFuerte("✏️ Cargar el precio de $elegida") { editando = elegida }
        } else {
            val ahorra = a.total >= 0
            val color = if (ahorra) k.bien else k.rojo
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(k.tarjeta)
                .border(2.dp, color, RoundedCornerShape(20.dp)).padding(16.dp)) {
                Text(if (ahorra) "${elegida.uppercase()} TE AHORRA" else "${elegida.uppercase()} TE SALE MÁS",
                    fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = color)
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(clp(Math.abs(a.total)), fontSize = 24.sp, fontWeight = FontWeight.Black, color = k.texto)
                    Spacer(Modifier.width(8.dp))
                    Text(arTxt(aPesos.de(Math.abs(a.total), "CLP")), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = k.suave,
                        modifier = Modifier.padding(bottom = 3.dp))
                }
                val partes = buildList {
                    add((if (a.alojamiento >= 0) "${clp(a.alojamiento)} menos" else "${clp(-a.alojamiento)} más") + " de alojamiento")
                    if (a.micro > 0) add("− ${clp(a.micro)} de micros a Viña")
                    if (a.conComida && Math.abs(a.comida) >= 1) add((if (a.comida >= 0) "+ ${clp(a.comida)} menos" else "− ${clp(-a.comida)} más") + " de comida")
                }
                Text(partes.joinToString(" ") + "." + if (a.conComida) "" else " Sin contar la comida (falta saber si en $elegida es más cara o más barata).",
                    fontSize = 14.sp, color = k.texto, lineHeight = 19.sp)
            }
        }

        DetalleZona(elegida, lista, hoy)

        Caja(relleno = 12.dp) {
            Text("🔎 El robot busca todos los días a las 8 en Viña, Concón, Valparaíso y Reñaca. Cuando una zona junta precios, aparece sola acá. " +
                "Esta pantalla no cambia tu viaje: si te cambiás, cargá el alojamiento nuevo en Alojamiento.", fontSize = 13.sp, color = k.suave, lineHeight = 17.sp)
        }
    }

    editando?.let { z ->
        var texto by remember(z) { mutableStateOf(ZonasGuardadas.noche(ctx, z)?.let { Math.round(it).toString() } ?: "") }
        AlertDialog(onDismissRequest = { editando = null }, containerColor = k.tarjeta,
            title = { Text("Por noche en $z", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Lo que encontraste por noche, en pesos chilenos, para los dos.", fontSize = 14.sp, color = k.suave)
                    CampoMonto(texto, { texto = it }, "Por noche", prefijo = "CLP ")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = texto.replace(".", "").replace(',', '.').toDoubleOrNull() ?: 0.0
                    ZonasGuardadas.guardarNoche(ctx, z, n); version++; editando = null
                }) { Text("Guardar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { editando = null }) { Text("Cancelar") } })
    }
}

@Composable
private fun ChipZona(z: String, reservada: Boolean, elegida: Boolean, alTocar: () -> Unit) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(20.dp)
    val (fondo, color) = when {
        reservada -> k.texto to k.tarjeta
        elegida -> ROSA.copy(alpha = 0.12f) to ROSA
        else -> k.tarjeta to k.texto
    }
    Text((ZonasDestino.ICONO[z] ?: "📍") + " " + z, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = color,
        modifier = Modifier.clip(forma).background(fondo)
            .border(if (elegida) 2.dp else 1.dp, if (elegida) ROSA else if (reservada) k.texto else k.linea, forma)
            .clickable(enabled = !reservada, onClick = alTocar).padding(horizontal = 12.dp, vertical = 7.dp))
}

@Composable
private fun TarjetaZona(o: ZonasDestino.Opcion, cartel: String, colorCartel: Color, borde: Color?, alojDetalle: String,
                        alEditar: (() -> Unit)?, alDias: ((Int) -> Unit)?, lista: PreciosDestino.Lista) {
    val k = LocalColores.current
    val forma = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(forma).background(k.tarjeta).border(if (borde != null) 2.dp else 1.dp, borde ?: k.linea, forma)
        .padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text((ZonasDestino.ICONO[o.zona] ?: "📍") + " " + o.zona, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = k.texto,
                modifier = Modifier.weight(1f))
            Text(cartel, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = colorCartel,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colorCartel.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp))
        }
        Fila("Alojamiento", o.alojamiento?.let { clp(it) } ?: "—", alojDetalle + if (alEditar != null) "  ✏️ cambiar" else "",
            colorMonto = if (o.alojamiento == null) k.suave else k.texto, montoAbajo = o.alojamiento?.let { enAr(it, "CLP") }, alTocar = alEditar)
        val propios = ZonasDestino.propios(lista, o.zona)
        Fila("Comida y salidas por día", o.comidaDia?.let { clp(it) } ?: "sin datos",
            if (o.comidaDia != null) "$propios precio${if (propios == 1) "" else "s"} de ${o.zona} + súper de Chile"
            else "todavía no hay precios de ${o.zona}", colorMonto = if (o.comidaDia == null) k.suave else k.texto, montoAbajo = o.comidaDia?.let { enAr(it, "CLP") })
        if (o.zona == "Viña del Mar") Fila("Moverse a la playa y al centro", clp(0.0), "ya estás ahí", linea = false)
        else {
            Fila("Micro a Viña (ida y vuelta, 2)", clp(o.micro), "${o.diasAVina} días que van a Viña · ${clp(o.pasaje)} c/pasaje", linea = alDias != null, montoAbajo = enAr(o.micro, "CLP"))
            if (alDias != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text("¿Cuántos días van a Viña?", fontSize = 13.sp, color = k.suave, modifier = Modifier.weight(1f))
                Boton("−") { alDias((o.diasAVina - 1).coerceAtLeast(0)) }
                Text("${o.diasAVina}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = k.texto, modifier = Modifier.padding(horizontal = 12.dp))
                Boton("+") { alDias((o.diasAVina + 1).coerceAtMost(o.noches + 1)) }
            }
        }
        if (o.pocosDatos) Text("⚠️ De ${o.zona} el robot encontró " + when (propios) { 0 -> "ningún precio"; 1 -> "1 solo precio"; else -> "$propios precios" } +
            " de comer afuera. No te pongo los de otra zona como si fueran de acá" +
            (if (o.comidaDia == null) ": la comida no entra en la cuenta hasta que haya datos." else "."),
            fontSize = 12.5.sp, color = Color(0xFF5A4214), lineHeight = 17.sp,
            modifier = Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF8EC)).padding(10.dp))
    }
}

@Composable
private fun Boton(t: String, alTocar: () -> Unit) {
    val k = LocalColores.current
    Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(k.campo).clickable(onClick = alTocar), contentAlignment = Alignment.Center) {
        Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = k.texto)
    }
}

/** De dónde salen los precios de la zona elegida (solo los publicados en esa zona). */
@Composable
private fun DetalleZona(z: String, lista: PreciosDestino.Lista, hoy: String) {
    val k = LocalColores.current
    val zona = ZonasDestino.zona(lista, z)
    val afuera = zona?.items?.filter { it.grupo == "afuera" }.orEmpty()
    Caja {
        Etiqueta("Comer afuera (precios de $z)", ayuda = "Solo precios que la gente publicó sobre negocios de $z. Si de algo no hay, " +
            "dice \"sin precios de acá\": no se usan los de Viña ni de otra zona como si fueran de $z.")
        if (afuera.isEmpty()) Text("Todavía no hay precios publicados de $z.", fontSize = 14.sp, color = k.suave)
        afuera.forEachIndexed { i, it ->
            Fila(it.nombre, clp(it.precio), "${it.n} publicaci${if (it.n == 1) "ón" else "ones"}", linea = i < afuera.lastIndex, montoAbajo = enAr(it.precio, "CLP"))
        }
        val faltan = listOf("menu_dia" to "Menú del día", "cafe" to "Café", "helado" to "Helado", "cerveza" to "Cerveza")
            .filter { (c, _) -> afuera.none { it.clave == c } }.map { it.second }
        if (afuera.isNotEmpty() && faltan.isNotEmpty()) Text("Sin precios de acá: ${faltan.joinToString(", ")}.", fontSize = 12.5.sp, color = k.suave)
    }
    Caja {
        Etiqueta("Alojamiento por noche")
        val a = zona?.item("alojamiento_noche")?.takeIf { it.n >= 2 }
        if (a != null) Fila("Lo que publica la gente", clp(a.precio), "${a.n} publicaciones · ${clp(a.min)} a ${clp(a.max)}", linea = false, montoAbajo = enAr(a.precio, "CLP"))
        else Fila("Lo que publica la gente", "sin datos", "ninguna publicación con precio claro (o una sola)", colorMonto = k.suave, linea = false)
        Text("Airbnb y Booking no dejan leer sus precios desde afuera. Para comparar, cargá vos el que encontraste (✏️ en la zona).",
            fontSize = 12.5.sp, color = Color(0xFF5A4214), lineHeight = 17.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF8EC)).padding(10.dp))
    }
}
