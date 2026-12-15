package com.miplata.vacaciones

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.LinkAlojamiento
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.ui.CampoFecha
import com.miplata.kotlin.ui.CampoLugar
import com.miplata.kotlin.ui.Interruptor
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.SalidaDesde
import com.miplata.kotlin.ui.bien

/* 📍 A dónde y cuándo: se entra tocando la tarjeta del atardecer (y es lo primero en un viaje nuevo).
   Con el link del alojamiento solo, la app ya sabe a dónde van, las fechas y dónde duermen. */

@Composable
fun PantallaDestino(e: EstadoViaje, alCaptura: () -> Unit, alListo: () -> Unit) {
    val k = LocalColores.current
    val portapapeles = LocalClipboardManager.current

    Cabecera("El viaje", "a dónde, cuándo y cómo van", alVolver = alListo)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caja {
            Etiqueta("📍 ¿A dónde van?")
            CampoLugar(e.destino, e.lugarDestino, "Destino", "Escribí y elegí de la lista", cerca = e.lugarDesde?.let { it.lat to it.lon },
                alEscribir = { e.destino = it; e.lugarDestino = null; e.olvidarRuta() },
                alElegir = { e.monedaDelDestino(it); e.destino = it.nombre; e.lugarDestino = it; e.olvidarRuta() },
                alPegarAlojamiento = { c, lec, l ->
                    e.linkAloj = c.link; e.nombreAloj = c.nombre; e.alojBuscado = true
                    e.alojLat = l?.lat ?: 0.0; e.alojLon = l?.lon ?: 0.0; e.aplicarLectura(lec) })
            if (e.lugarDestino == null && !e.destino.contains("://")) {
                BotonSuave("📋 Pegar el link del alojamiento") {
                    val t = portapapeles.getText()?.text.orEmpty()
                    if (LinkAlojamiento.extraer(t) == null && !Ruta.esLinkOCoordenadas(t))
                        e.avisoLink = "No hay ningún link copiado. En Airbnb abrí la propiedad, tocá Compartir → Copiar link y volvé a tocar acá."
                    else { e.avisoLink = null; e.destino = t.trim(); e.lugarDestino = null; e.olvidarRuta() }
                }
                e.avisoLink?.let { Text(it, fontSize = 12.5.sp, color = k.naranja) }
                Text("Sirve el de Airbnb, Booking, Despegar o cualquier sitio (también Google Maps): con el link solo sé a dónde van y guardo el alojamiento.",
                    fontSize = 12.5.sp, color = k.suave)
            }
            if (e.linkAloj.isNotBlank()) Text("🏠 " + LinkAlojamiento.partes(e.nombreAloj).first.ifBlank { "Alojamiento guardado" } +
                (if (e.alojLat != 0.0) " · la ruta llega hasta la puerta" else ""), fontSize = 13.sp, color = k.bien, fontWeight = FontWeight.SemiBold)
            e.resumenLectura?.let { Text("✨ Leído: $it", fontSize = 13.sp, color = k.bien) }
            BotonSuave(if (e.leyendoCaptura) "Leyendo la captura…" else "📷 Leer fechas y precio de una captura", cargando = e.leyendoCaptura, alTocar = alCaptura)
            e.avisoCaptura?.let { Text(it, fontSize = 12.5.sp, color = k.rojo) }
        }
        Caja {
            Etiqueta("🏁 ¿De dónde salen?")
            SalidaDesde(e.desde, e.lugarDesde) { texto, lugar -> e.desde = texto; e.lugarDesde = lugar; e.olvidarRuta() }
        }
        Caja {
            Etiqueta("📅 ¿Cuándo?")
            CampoFecha("Salen el", e.fechaIda, { e.fechaIda = it })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Noches allá", fontSize = 13.sp, color = k.suave)
                    Text("${e.dias} noche${if (e.dias > 1) "s" else ""}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
                }
                BotonSuave("−", Modifier.width(54.dp)) { if (e.dias > 1) e.dias-- }
                Spacer(Modifier.width(8.dp))
                BotonFuerte("+", Modifier.width(54.dp)) { if (e.dias < 60) e.dias++ }
            }
            Text("Sin contar los días de ruta: esos los calculo yo.", fontSize = 12.5.sp, color = k.suave)
        }
        Caja {
            Etiqueta("🚗 ¿Cómo van?")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Opcion("🚗", "En auto", "nafta y peajes", e.enAuto, Modifier.weight(1f)) { e.enAuto = true }
                Opcion("✈️", "En avión", "pasajes", !e.enAuto, Modifier.weight(1f)) { e.enAuto = false }
            }
            Interruptor("🐶 Viajamos con mascota", e.conMascota, { e.conMascota = it }, "Para buscar alojamiento que la acepte")
        }
        BotonFuerte("✓ Listo", habilitado = e.destino.isNotBlank(), alTocar = alListo)
        if (e.destino.isBlank()) Text("Escribí a dónde van para seguir.", fontSize = 12.5.sp, color = k.suave)
    }
}
