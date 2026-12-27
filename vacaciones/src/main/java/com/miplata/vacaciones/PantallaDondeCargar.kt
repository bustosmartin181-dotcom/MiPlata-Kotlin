package com.miplata.vacaciones

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.DondeCargo
import com.miplata.kotlin.nucleo.DondeCargo.Estacion
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda

/**
 * ⛽ Dónde cargar, antes de salir: se abre tocando "Nafta en Argentina" o "Bencina allá" en "En qué se va".
 * Pocas paradas y bien elegidas (salís lleno de casa; no en Potrerillos, sí en Uspallata antes de la cordillera…),
 * separadas en IDA y VUELTA, y marcadas en el mapa. Es la misma cuenta que hace "¿Dónde cargo?" en el viaje con el GPS.
 */
@Composable
fun PantallaDondeCargar(e: EstadoViaje, v: Vacaciones, irACarga: () -> Unit, alVolver: () -> Unit, cabecera: Boolean = true) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val s = remember(v) { situacion(ctx, v, null, e.hoy) }
    val m = s.mapa
    val desde = (m?.desde ?: v.desde).substringBefore(',').ifBlank { "casa" }
    val hasta = (m?.hasta ?: v.destino).substringBefore(',').ifBlank { "destino" }
    if (cabecera) Cabecera("⛽ Dónde cargar", "ida y vuelta · $desde → $hasta", alVolver)

    if (m == null) {
        Caja {
            Etiqueta("📥 Primero, las estaciones de tu ruta")
            Text("Para decirte dónde cargar, la app baja una vez (con internet) las estaciones del camino y el precio de cada una. " +
                "Después anda sin señal.", fontSize = 13.5.sp, color = k.suave, lineHeight = 18.sp)
            BotonFuerte("📥 Bajar estaciones y precios", alTocar = irACarga)
        }
        return
    }

    val enPesos: (Estacion) -> Double = { est -> if (est.pais == "AR") s.precioLocal(est) else s.precioLocal(est) * s.pesosPorLocal }
    var paseo by remember { mutableStateOf(Tanqueo.paseo(ctx, v)) }
    val plan = remember(m, s.kml, s.tanque, paseo) {
        DondeCargo.planEntero(m, s.kml, s.tanque, enPesos, idaYVuelta = v.viaje?.idaYVuelta ?: true, paseo = paseo)
    }
    val marcadas = remember(plan) {
        plan.paradas.mapIndexed { i, p -> p.estacion to "${i + 1} · ${if (p.vuelta) "Vuelta" else "Ida"} · ${if (p.lleno) "lleno" else "${litrosPlan(p.litros)} L"}" }
    }
    var elegida by remember { mutableStateOf<Estacion?>(null) }
    var grande by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caja {
            MapaReal(m, null, null, true, null, { est -> precioCorto(s, est) }, alto = 330.dp, interactivo = true,
                alTocar = { elegida = it }, marcadas = marcadas)
            elegida?.let { est -> FichaEstacion(s, est, alLlevar = { llevarA(ctx, est.lat, est.lon) }, alCerrar = { elegida = null }) }
            BotonSuave("⤢ Ver el mapa grande") { grande = true }
        }

        @Composable
        fun tramo(titulo: String, inicio: Pair<String, String>, paradas: List<IndexedValue<DondeCargo.Parada>>, fin: Pair<String, String>?) {
            Caja {
                Etiqueta(titulo)
                Fila(inicio.first, "", inicio.second)
                if (paradas.isEmpty()) Fila("👍 No hace falta cargar", "", "con lo que tenés llegás bien")
                paradas.forEach { (i, p) ->
                    val est = p.estacion
                    val costo = p.litros * s.precioLocal(est)
                    Fila("${i + 1}. ${est.titulo}",
                        if (est.pais == "AR") dinero(costo) else montoMoneda(Math.round(costo).toDouble(), s.moneda),
                        (if (p.lleno) "Llená el tanque (≈ ${litrosPlan(p.litros)} L)" else "Cargá ${litrosPlan(p.litros)} L") +
                            " · " + precioTxt(s, est) + "\n" + p.porque + "\n📍 Tocá para ir con Google Maps",
                        colorMonto = k.bien, montoAbajo = if (est.pais == "AR") null else enAr(costo, s.moneda)) { llevarA(ctx, est.lat, est.lon) }
                }
                fin?.let { Fila(it.first, "", it.second, linea = false) }
            }
        }

        /* 🚙 los km que van a dar vueltas allá: cambian cuánto cargar (y dónde) */
        if (plan.llegasACasaCon != null) Caja {
            Etiqueta("🚙 ¿Cuánto van a pasear allá?", ayuda = "Los km que van a andar con el auto en $hasta y alrededores (salidas, playas, " +
                "ir al súper). La app los suma entre la llegada y la vuelta para saber cuánta nafta llevar y dónde cargar.")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(50.0, 100.0, 200.0, 300.0, 500.0).forEach { km ->
                    Opcion("", "${km.toInt()} km", null, paseo == km, Modifier.weight(1f)) { paseo = km; Tanqueo.guardarPaseo(ctx, v, km) }
                }
            }
        }

        val conIndice = plan.paradas.withIndex().toList()
        tramo("🚗 Ida", "🏠 Salís de $desde" to "con el tanque lleno (${litrosPlan(plan.salisCon)} L)", conIndice.filter { !it.value.vuelta },
            "🏖️ Llegás a $hasta" to "con unos ${litrosPlan(plan.llegasAlDestinoCon.coerceAtLeast(0.0))} L en el tanque")
        if (plan.llegasACasaCon != null) tramo("🏠 Vuelta", "🏖️ Salís de $hasta" to "después de pasear unos ${paseo.toInt()} km allá",
            conIndice.filter { it.value.vuelta },
            "🏠 Llegás a $desde" to "con unos ${litrosPlan((plan.llegasACasaCon ?: 0.0).coerceAtLeast(0.0))} L en el tanque")

        Caja {
            Text("La cuenta usa ${"%.1f".format(s.kml).replace('.', ',')} km/l en llano (${if (m.conRelieve) "más gasto en cada subida y menos en las bajadas" else "un 15% más en la cordillera"}), un tanque de " +
                "${litrosPlan(s.tanque)} L y siempre ${DondeCargo.RESERVA.toInt()} L de reserva. En el viaje, \"¿Dónde cargo?\" lo vuelve a " +
                "calcular con el GPS y con lo que de verdad gasta tu auto.", fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
            BotonSuave("📍 Pasar a En la ruta (con GPS)", alTocar = irACarga)
        }
    }

    if (grande) MapaGrande(m, null, null, true, null, { est -> precioCorto(s, est) },
        alTocar = { elegida = it; grande = false }, alCerrar = { grande = false }, marcadas = marcadas)
}

private fun litrosPlan(l: Double) = Math.round(l).toString()

/**
 * ⛽ Nafta: UNA sola pantalla con dos pestañas. "Antes de salir" = el plan de paradas de ida y vuelta;
 * "En la ruta" = ¿Dónde cargo? con el GPS, la aguja y las cargas. Antes del viaje abre en el plan; desde el día que salen, en la ruta.
 */
@Composable
fun PantallaNafta(e: EstadoViaje, v: Vacaciones, alAnotar: (Anotado) -> Unit, sincro: Sincro?, alVolver: () -> Unit, enLaRuta: Boolean? = null) {
    val enViaje = v.fechaIda.isNotBlank() && e.hoy >= v.fechaIda
    var ruta by remember { mutableStateOf(enLaRuta ?: enViaje) }
    Cabecera("⛽ Nafta", (v.desde.substringBefore(',').ifBlank { "casa" }) + " → " + v.destino.substringBefore(',').ifBlank { "destino" }, alVolver)
    Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Opcion("🗓️", "Antes de salir", null, !ruta, Modifier.weight(1f)) { ruta = false }
        Opcion("📍", "En la ruta", null, ruta, Modifier.weight(1f)) { ruta = true }
    }
    if (ruta) PantallaCarga(e, v, alAnotar, sincro, alVolver, cabecera = false)
    else PantallaDondeCargar(e, v, irACarga = { ruta = true }, alVolver = alVolver, cabecera = false)
}
