package com.miplata.vacaciones

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.LinkAlojamiento
import com.miplata.kotlin.nucleo.Paseos
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.Interruptor
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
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

    val hay = e.linkAloj.isNotBlank() || noche > 0
    val calle = e.alojDir.trim().substringBefore(',')
    Cabecera(if (!hay) "¿Dónde duermen?" else calle.ifBlank { "Dónde duermen" },
        if (hay) (if (calle.isNotEmpty()) titulo.ifBlank { null } else null) ?: Ruta.corto(e.destino).substringBefore(',') else null, alVolver)
    Lienzo(400f, 236f, Modifier.aSangre().fillMaxWidth().aspectRatio(400f / 236f)) { edificio() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!hay) Caja {
            Text("¿Ya eligieron dónde dormir?", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = k.texto)
            Text("En Airbnb o Booking tocá Compartir → Copiar link y después Pegar acá. O compartilo directo a Mis vacaciones.",
                fontSize = 14.sp, color = k.suave)
            BotonFuerte("📋 Pegar el link") { e.pegarLink(portapapeles.getText()?.text.orEmpty()) }
            e.avisoLink?.let { Text(it, fontSize = 14.sp, color = k.naranja) }
        } else Caja {
            val sitio = if (e.linkAloj.isNotBlank()) LinkAlojamiento.sitio(e.linkAloj) else null
            CompositionLocalProvider(LocalSobre provides k.texto) { Row(Modifier.padding(bottom = 6.dp)) {
                val noches = "${e.dias} noche${if (e.dias > 1) "s" else ""}"
                if (v.fechaVuelta.isNotEmpty()) {
                    fun dia(f: String) = Fechas.nombreDia(Fechas.dia(f)).take(3).replaceFirstChar { it.uppercase() } + " " + f.takeLast(2).toInt()
                    NumeroGrande(dia(v.fechaLlegada), if (Paseos.para(v.destino).isNotEmpty()) "entran a las ${Paseos.CHECK_IN.toString().take(2)}" else "llegan", Modifier.weight(1f))
                    NumeroGrande(dia(v.fechaVuelta), noches, derecha = true)
                } else NumeroGrande(noches, "falta la fecha de salida")
            } }
            if (calle.isEmpty() && titulo.isNotBlank()) Text(titulo, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
            val detalles = listOfNotNull(sitio?.nombre, detalleNombre.ifBlank { null }, if (e.ubicando || e.calculando) "buscando dónde queda…" else if (e.alojLat != 0.0) "la ruta llega a la puerta" else null)
            if (detalles.isNotEmpty()) Text(detalles.joinToString(" · "), fontSize = 14.sp, color = k.suave)

            if (noche > 0) {
                val totalMon = noche * e.dias
                Fila("Precio publicado", montoMoneda(totalMon, mon), "${montoMoneda(noche, mon)} la noche", montoAbajo = enAr(totalMon, mon))
                if (pagado != null) {
                    Fila("✅ Ya está pagado", montoMoneda(pagado.monto, pagado.moneda), "el ${Fechas.diaYMes(pagado.fecha)} · no hay que llevar esta plata", colorMonto = k.bien, linea = false, montoAbajo = arTxt(pagado.pesos).takeIf { pagado.moneda != "ARS" && pagado.pesos > 0 })
                    if (pagado.moneda != mon || Math.abs(pagado.monto - v.alojTotal) >= 1)
                        Text("⚠️ El precio cambió después de marcarlo: apagá y prendé \"Ya lo pagué\" para corregirlo.", fontSize = 14.sp, color = k.naranja)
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
                    } else Text("⚠️ Falta la cotización para pasarlo a pesos: traela en Cambio.", fontSize = 14.sp, color = k.naranja)
                } else {
                    val conTarj = v.copy(conTarjeta = true).factorDe(mon) * totalMon
                    val sinTarj = v.copy(conTarjeta = false).factorDe(mon) * totalMon
                    if (conTarj > 0) {
                        Fila("Con tarjeta en pesos", dinero(conTarj), "dólar oficial + 30%", colorMonto = if (e.conTarjeta) k.texto else k.suave)
                        Fila("Pagando con dólares propios", dinero(sinTarj), "sin el 30%", colorMonto = k.bien, linea = false)
                    } else Text("⚠️ Falta la cotización para pasarlo a pesos: traela en Cambio.", fontSize = 14.sp, color = k.naranja)
                }
                Interruptor("Ya lo pagué", pagado != null, alPagar, "Sale de la plata del viaje y ya no lo cuento en lo que hay que llevar")
            } else Text("Falta el precio: leelo de una captura o cargalo a mano.", fontSize = 14.sp, color = k.naranja)
            e.resumenLectura?.let { Text("✨ Leído: $it", fontSize = 14.sp, color = k.bien) }
        }

        val ciudad = Ruta.corto(e.destino).substringBefore(',')
        val q = if (e.alojDir.isNotBlank()) e.alojDir.trim() + (if (e.alojDir.contains(ciudad, true)) "" else ", $ciudad") else if (e.alojLat != 0.0) "${e.alojLat},${e.alojLon}" else e.destino
        if (hay || e.alojDir.isNotBlank()) {
            BotonEscena("🏠 Cómo volver", CORAL, Color.White) { runCatching { abrir.openUri("https://www.google.com/maps/search/?api=1&query=" + android.net.Uri.encode(q)) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (e.linkAloj.isNotBlank()) BotonEscena("Ver la reserva", ARENA, TINTA, Modifier.weight(1f)) { runCatching { abrir.openUri(e.linkAloj) } }
                if (e.alojDir.isNotBlank()) BotonEscena("Copiar dirección", ARENA, TINTA, Modifier.weight(1f)) { portapapeles.setText(androidx.compose.ui.text.AnnotatedString(q)) }
            }
        }
        Desplegable("🔗 Cambiar la dirección o la reserva") {
            if (hay) OutlinedTextField(e.alojDir, { e.alojDir = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("📍 Dirección") }, placeholder = { Text("Calle y número") })
            BotonPunteado(if (e.leyendoCaptura) "Leyendo la captura…" else "📷 Leer fechas y precio de una captura", alTocar = alCaptura)
            e.avisoCaptura?.let { Text(it, fontSize = 14.sp, color = k.rojo) }
            if (e.linkAloj.isNotBlank()) {
                BotonPunteado("📋 Pegar otro link") { e.pegarLink(portapapeles.getText()?.text.orEmpty()) }
                Text("Quitar este alojamiento", fontSize = 15.sp, color = k.rojo, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { e.quitarAlojamiento() }.padding(vertical = 12.dp))
            }
        }

        Desplegable("✏️ Cargar o corregir el precio", abiertoAlEmpezar = aMano || (noche <= 0 && e.linkAloj.isNotBlank())) {
            Text("El precio está en:", fontSize = 14.sp, color = k.suave)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                e.monedasAloj.forEach { c -> val m = Divisas.moneda(c)
                    Opcion(m.bandera, if (c == "ARS") "Pesos" else if (c == "USD") "Dólares" else c, null, mon == c, Modifier.weight(1f)) { e.alojElegida = c } }
            }
            CampoMonto(e.aloj, { e.aloj = it }, "Por noche", prefijo = Divisas.moneda(mon).simbolo)
            var total by remember { mutableStateOf("") }
            CampoMonto(total, { total = it; val t = aNumero(it); if (t > 0) e.aloj = textoMonto(Vacaciones.porNoche(t, e.dias)) },
                "O el total de las ${e.dias} noches", prefijo = Divisas.moneda(mon).simbolo)
            if (mon == "ARS" && noche in 1.0..999.0) Text("🤔 ${dinero(noche)} la noche es muy poco: ¿no serán dólares?", fontSize = 14.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
        }
        Desplegable("🔎 Buscar alojamiento") {
            BotonSuave("Ver los sitios (Airbnb, Booking…)") { verSitios = !verSitios }
            if (verSitios) Ruta.sitios(e.destino.trim(), v.fechaLlegada, v.fechaVuelta, e.conMascota).forEach { st ->
                Fila(st.nombre, "Abrir ›", st.nota, colorMonto = k.verde) { runCatching { abrir.openUri(st.link) } }
            }
            BotonSuave(if (e.buscandoAloj) "Buscando…" else "🤖 Las 6 más baratas (con IA)", cargando = e.buscandoAloj) { e.buscarAlojamientos(v.fechaLlegada, v.fechaVuelta) }
            e.avisoAloj?.let { Text(it, fontSize = 14.sp, color = k.rojo) }
            e.opciones.forEach { o ->
                Fila(o.nombre, dinero(o.precioNoche) + "/noche", listOf(o.tipo, o.sitio).filter { it.isNotBlank() }.joinToString(" · ") +
                    when (o.mascotas) { true -> " · 🐶 sí"; false -> " · sin mascotas"; null -> "" } + " · tocá para usarla") { e.usarOpcion(o) }
            }
        }
        if (alZonas != null && com.miplata.kotlin.nucleo.PreciosDestino.sirvePara(e.destino, v.moneda))
            BotonSuave("🏘️ ¿Dónde conviene? Viña, Concón, Valparaíso o Reñaca", alTocar = alZonas)
    }
}
