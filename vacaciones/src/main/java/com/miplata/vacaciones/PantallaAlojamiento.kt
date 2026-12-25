package com.miplata.vacaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.LinkAlojamiento
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.Interruptor
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.kmTxt
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.textoMonto

/* 🏠 3 · Alojamiento: pegás el link de Airbnb o Booking (o lo compartís desde su app) y se completa solo.
   Arriba la tarjeta del lugar; abajo el precio: en efectivo (dólares a llevar y pesos para comprarlos) o, sin Solo efectivo, con tarjeta / con dólares. */

@Composable
fun PantallaAlojamiento(e: EstadoViaje, v: Vacaciones, alCaptura: () -> Unit, alVolver: () -> Unit, alZonas: (() -> Unit)? = null,
                        pagado: Anotado? = null, alPagar: (Boolean) -> Unit = {}) {
    val k = LocalColores.current
    val abrir = LocalUriHandler.current
    val portapapeles = LocalClipboardManager.current
    var aMano by remember { mutableStateOf(false) }
    var verSitios by remember { mutableStateOf(false) }
    val noche = aNumero(e.aloj)
    val mon = e.alojMon
    val (titulo, detalleNombre) = LinkAlojamiento.partes(LinkAlojamiento.limpiarNombre(e.nombreAloj))

    Cabecera("Alojamiento", "dónde duermen", alVolver)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (e.linkAloj.isBlank() && noche <= 0) Caja {
            Text("🏠", fontSize = 34.sp)
            Text("¿Ya eligieron dónde dormir?", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = k.texto)
            Text("En Airbnb o Booking tocá Compartir → Copiar link y después Pegar acá. O compartilo directo a Mis vacaciones.",
                fontSize = 13.sp, color = k.suave)
            BotonFuerte("📋 Pegar el link") { e.pegarLink(portapapeles.getText()?.text.orEmpty()) }
            e.avisoLink?.let { Text(it, fontSize = 12.5.sp, color = k.naranja) }
        } else Caja {
            /* la "foto": el color del sitio y dónde queda */
            val sitio = if (e.linkAloj.isNotBlank()) LinkAlojamiento.sitio(e.linkAloj) else null
            Box(Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF3B82C4), Color(0xFF61B3D9), Color(0xFFF3C98B), Color(0xFFE9B36E))))) {
                sitio?.let { s ->
                    Box(Modifier.padding(10.dp).size(40.dp).clip(RoundedCornerShape(50)).background(Color(s.color)), contentAlignment = Alignment.Center) {
                        Text(s.letra, color = Color.White, fontWeight = FontWeight.Black, fontSize = if (s.letra.length > 1) 14.sp else 20.sp)
                    }
                }
                Text("📍 " + Ruta.corto(e.destino).substringBefore(',').ifBlank { "Sin lugar" } + when {
                        e.ubicando || e.calculando -> " · buscando dónde queda…"
                        e.alojLat != 0.0 -> " · la ruta llega a la puerta"
                        else -> "" },
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 9.dp, vertical = 4.dp))
            }
            Text(titulo.ifBlank { "Alojamiento en ${Ruta.corto(e.destino).substringBefore(',')}" }, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
            Text(listOfNotNull(sitio?.nombre, if (v.fechaVuelta.isNotEmpty()) "${Fechas.diaYMes(v.fechaLlegada)} → ${Fechas.diaYMes(v.fechaVuelta)}" else null,
                "${e.dias} noche${if (e.dias > 1) "s" else ""}", detalleNombre.ifBlank { null }).joinToString(" · "), fontSize = 13.5.sp, color = k.suave)

            if (noche > 0) {
                val totalMon = noche * e.dias
                Fila("Precio publicado", montoMoneda(totalMon, mon), "${montoMoneda(noche, mon)} la noche", montoAbajo = enAr(totalMon, mon))
                if (pagado != null) {
                    Fila("✅ Ya está pagado", montoMoneda(pagado.monto, pagado.moneda), "el ${Fechas.diaYMes(pagado.fecha)} · no hay que llevar esta plata", colorMonto = k.bien, linea = false, montoAbajo = arTxt(pagado.pesos).takeIf { pagado.moneda != "ARS" && pagado.pesos > 0 })
                    if (pagado.moneda != mon || Math.abs(pagado.monto - v.alojTotal) >= 1)
                        Text("⚠️ El precio cambió después de marcarlo: apagá y prendé \"Ya lo pagué\" para corregirlo.", fontSize = 12.5.sp, color = k.naranja)
                } else if (mon == "ARS") Fila("En pesos", dinero(totalMon), "tal cual la página: no le sumo impuestos", linea = false)
                else if (e.efectivo) {
                    /* 💵 solo efectivo: dólares comprados acá al oficial; si el precio no es en dólares, se cambian allá */
                    val oficial = e.cot?.oficial ?: v.dolar
                    val alla = if (mon == "USD") 1.0 else e.dolarAlla(mon)
                    if (oficial > 0 && alla > 0) {
                        val dolares = Math.ceil(totalMon / alla - 1e-9)
                        Fila("💵 Dólares para llevar", montoMoneda(dolares, "USD"),
                            if (mon == "USD") "lo pagás directo en dólares" else "allá te dan ${montoMoneda(alla, mon)} por dólar")
                        Fila("Pesos para comprarlos", dinero(dolares * oficial), "en Mendoza, al oficial (${dinero(oficial)} el dólar)",
                            colorMonto = k.bien, linea = false)
                    } else Text("⚠️ Falta la cotización para pasarlo a pesos: traela en Cambio.", fontSize = 12.5.sp, color = k.naranja)
                } else {
                    val conTarj = v.copy(conTarjeta = true).factorDe(mon) * totalMon
                    val sinTarj = v.copy(conTarjeta = false).factorDe(mon) * totalMon
                    if (conTarj > 0) {
                        Fila("Con tarjeta en pesos", dinero(conTarj), "dólar oficial + 30%", colorMonto = if (e.conTarjeta) k.texto else k.suave)
                        Fila("Pagando con dólares propios", dinero(sinTarj), "sin el 30%", colorMonto = k.bien, linea = false)
                    } else Text("⚠️ Falta la cotización para pasarlo a pesos: traela en Cambio.", fontSize = 12.5.sp, color = k.naranja)
                }
                Interruptor("Ya lo pagué", pagado != null, alPagar, "Sale de la plata del viaje y ya no lo cuento en lo que hay que llevar")
            } else Text("Falta el precio: leelo de una captura o cargalo a mano.", fontSize = 13.sp, color = k.naranja)
            e.resumenLectura?.let { Text("✨ Leído: $it", fontSize = 12.5.sp, color = k.bien) }
        }

        if (e.linkAloj.isNotBlank() || noche > 0) OutlinedTextField(e.alojDir, { e.alojDir = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("📍 Dirección") }, placeholder = { Text("Calle y número") })
        if (e.linkAloj.isNotBlank() || e.alojDir.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonSuave("🗺️ Ver en el mapa", Modifier.weight(1f)) {
                val ciudad = Ruta.corto(e.destino).substringBefore(',')
                val q = if (e.alojDir.isNotBlank()) e.alojDir.trim() + (if (e.alojDir.contains(ciudad, true)) "" else ", $ciudad") else if (e.alojLat != 0.0) "${e.alojLat},${e.alojLon}" else e.destino
                runCatching { abrir.openUri("https://www.google.com/maps/search/?api=1&query=" + android.net.Uri.encode(q)) }
            }
            if (e.linkAloj.isNotBlank()) BotonSuave("🔗 Abrir el aviso", Modifier.weight(1f)) { runCatching { abrir.openUri(e.linkAloj) } }
        }
        BotonPunteado(if (e.leyendoCaptura) "Leyendo la captura…" else "📷 Leer fechas y precio de una captura", alTocar = alCaptura)
        e.avisoCaptura?.let { Text(it, fontSize = 12.5.sp, color = k.rojo) }
        if (e.linkAloj.isNotBlank()) BotonPunteado("📋 Pegar otro link") { e.pegarLink(portapapeles.getText()?.text.orEmpty()) }

        Desplegable("✏️ Cargar o corregir el precio", abiertoAlEmpezar = aMano || (noche <= 0 && e.linkAloj.isNotBlank())) {
            Text("El precio está en:", fontSize = 13.sp, color = k.suave)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                e.monedasAloj.forEach { c -> val m = Divisas.moneda(c)
                    Opcion(m.bandera, if (c == "ARS") "Pesos" else if (c == "USD") "Dólares" else c, null, mon == c, Modifier.weight(1f)) { e.alojElegida = c } }
            }
            CampoMonto(e.aloj, { e.aloj = it }, "Por noche", prefijo = Divisas.moneda(mon).simbolo)
            var total by remember { mutableStateOf("") }
            CampoMonto(total, { total = it; val t = aNumero(it); if (t > 0) e.aloj = textoMonto(Vacaciones.porNoche(t, e.dias)) },
                "O el total de las ${e.dias} noches", prefijo = Divisas.moneda(mon).simbolo)
            if (mon == "ARS" && noche in 1.0..999.0) Text("🤔 ${dinero(noche)} la noche es muy poco: ¿no serán dólares?", fontSize = 12.5.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
        }
        Desplegable("🔎 Buscar alojamiento") {
            BotonSuave("Ver los sitios (Airbnb, Booking…)") { verSitios = !verSitios }
            if (verSitios) Ruta.sitios(e.destino.trim(), v.fechaLlegada, v.fechaVuelta, e.conMascota).forEach { st ->
                Fila(st.nombre, "Abrir ›", st.nota, colorMonto = k.verde) { runCatching { abrir.openUri(st.link) } }
            }
            BotonSuave(if (e.buscandoAloj) "Buscando…" else "🤖 Las 6 más baratas (con IA)", cargando = e.buscandoAloj) { e.buscarAlojamientos(v.fechaLlegada, v.fechaVuelta) }
            e.avisoAloj?.let { Text(it, fontSize = 12.5.sp, color = k.rojo) }
            e.opciones.forEach { o ->
                Fila(o.nombre, dinero(o.precioNoche) + "/noche", listOf(o.tipo, o.sitio).filter { it.isNotBlank() }.joinToString(" · ") +
                    when (o.mascotas) { true -> " · 🐶 sí"; false -> " · sin mascotas"; null -> "" } + " · tocá para usarla") { e.usarOpcion(o) }
            }
        }
        if (alZonas != null && com.miplata.kotlin.nucleo.PreciosDestino.sirvePara(e.destino, v.moneda))
            BotonSuave("🏘️ ¿Dónde conviene? Viña, Concón, Valparaíso o Reñaca", alTocar = alZonas)
        if (e.linkAloj.isNotBlank()) Text("Quitar este alojamiento", fontSize = 13.sp, color = k.rojo, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { e.quitarAlojamiento() }.padding(vertical = 6.dp))
        BotonFuerte("✓ Listo", alTocar = alVolver)
    }
}
