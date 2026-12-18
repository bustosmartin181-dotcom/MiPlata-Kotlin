package com.miplata.vacaciones

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.PeajesArgentina
import com.miplata.kotlin.nucleo.PeajesChile
import com.miplata.kotlin.nucleo.PeajesRuta
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.ViajeRuta
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.CampoNumero
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.horasTxt
import com.miplata.kotlin.ui.kmTxt
import com.miplata.kotlin.ui.litrosTxt
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.textoMonto

/* 🗺️ 2 · La ruta: el camino dibujado por tramos y lo que sale ida y vuelta (nafta en Argentina, bencina allá,
   cada peaje). Abajo, para el que quiere tocar: el auto, los precios, las horas al volante y los peajes uno por uno. */

@Composable
fun PantallaRuta(e: EstadoViaje, v: Vacaciones, alVolver: () -> Unit) {
    val k = LocalColores.current
    LaunchedEffect(Unit) { if (e.faltaMedir) e.calcularRuta() }

    if (!e.enAuto) {
        Cabecera("El viaje", "en avión", alVolver)
        Caja {
            Etiqueta("✈️ Pasajes")
            CampoMonto(e.pasajes, { e.pasajes = it }, "Todos los pasajes, ida y vuelta")
            Text("Sumá también el traslado al aeropuerto si lo vas a pagar. Si van en auto, cambialo tocando la tarjeta del panel.", fontSize = 12.5.sp, color = k.suave)
        }
        Spacer(Modifier.height(12.dp)); BotonFuerte("✓ Listo", alTocar = alVolver); return
    }

    val iyv = e.idaYVuelta
    val mon = Divisas.moneda(e.moneda)
    Cabecera("La ruta", if (iyv) "ida y vuelta en auto" else "solo ida, en auto", alVolver)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        /* ---- el camino ---- */
        Caja {
            Etiqueta("El camino")
            if (e.calculando) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Midiendo el camino, la frontera, los peajes y las estaciones… (puede tardar un poco)", fontSize = 12.5.sp, color = k.suave)
            }
            e.avisoRuta?.let { Text(it, fontSize = 13.sp, color = k.rojo) }
            val desde = Ruta.corto(e.desde.ifBlank { Vacaciones.DESDE_FABRICA })
            val puntos = buildList {
                add(desde to listOfNotNull(if (e.fechaIda.isNotBlank()) "sale el ${Fechas.diaYMes(e.fechaIda)}" else null,
                    if (aNumero(e.precioLitro) > 0) "nafta ${dinero(aNumero(e.precioLitro))}/L" else null).joinToString(" · "))
                if (e.kmIda > 0 && v.diasManejoIda > 1) e.etapas.forEachIndexed { i, lugar ->
                    add(lugar to "fin del día ${i + 1} de manejo: duermen acá") }
                if (e.fuera && e.frontera.isNotBlank()) add(e.frontera to "${kmTxt(Math.round(e.kmAr).toDouble())} km · frontera 🇦🇷→${mon.bandera}")
                val (pI, _) = PeajesRuta.cantidad(v.peajesDelCamino.orEmpty().filter { it.moneda != "ARS" })
                if (e.fuera && pI > 0) add((if (e.moneda == "CLP") "Rutas de Chile" else "Rutas de allá") to "$pI peajes de ida")
                add(Ruta.corto(e.destino) to if (e.kmIda > 0) "${kmTxt(e.kmIda)} km de ida" +
                    (if (e.horasIda > 0) " · ~${horasTxt(e.horasIda * ViajeRuta.PARADAS)}" else "") else "falta medir")
            }
            Tramos(puntos)
        }

        /* ---- cuánto sale ---- */
        if (e.kmIda > 0) Caja {
            Etiqueta(if (iyv) "Cuánto sale (ida y vuelta)" else "Cuánto sale (solo ida)", ayuda = "Nafta + peajes del camino.\n\n⛽ Nafta: km ÷ km por litro × precio del litro. Los km en Argentina van con el precio de acá y los de Chile con la bencina de allá.\n🛣️ Peajes: la lista de la app para tu ruta (algunos se pagan solo a la ida o solo a la vuelta). Los de Chile se pagan en efectivo en pesos chilenos, sin el 30%.")
            val lista = v.peajesDelCamino.orEmpty().filter { iyv || it.vaDeIda }
            fun cuantos(ar: Boolean) = lista.filter { (it.moneda == "ARS") == ar }.sumOf { (if (it.vaDeIda) 1 else 0) + (if (iyv && it.vaDeVuelta) 1 else 0) }
            val vj = v.viaje
            if (v.naftaPartida) {
                val pl = v.planCarga
                Fila("⛽ Nafta en Argentina", dinero(v.naftaAca), if (pl != null) "${litrosTxt(v.litrosAca)} L (con ${pl.ultimaEstacion})"
                    else "${kmTxt(Math.round(v.kmAca).toDouble())} km · ${litrosTxt(v.litrosAca)} L")
                Fila("⛽ ${if (e.moneda == "CLP") "Bencina en Chile" else "Nafta allá"}", dinero(v.naftaAfuera),
                    if (pl != null) "${litrosTxt(v.litrosAfuera)} L que cargás allá · ${montoMoneda(vj?.precioAfuera ?: 0.0, e.moneda)}/L"
                    else "${kmTxt(Math.round(v.kmAfuera).toDouble())} km · ${montoMoneda(vj?.precioAfuera ?: 0.0, e.moneda)}/L")
            } else Fila("⛽ Nafta", if ((vj?.precioLitro ?: 0.0) > 0) dinero(v.naftaAca) else "falta el precio",
                "${kmTxt(Math.round(v.kmAca).toDouble())} km · ${litrosTxt(v.litrosAca)} L")
            if (v.peajesDeLista) {
                val ars = PeajesRuta.suma(v.peajesDelCamino.orEmpty(), "ARS", iyv)
                if (ars > 0) Fila("🚧 Peajes Argentina", dinero(ars), "${cuantos(true)} pasadas · con TelePASE")
                if (e.fuera) Fila("🚧 Peajes ${if (e.moneda == "CLP") "Chile" else "allá"}", dinero(v.costoPeajes - ars), "${cuantos(false)} pasadas · en efectivo")
            } else if (v.peajesDelCamino != null && v.cambio <= 0 && e.peajesAuto)
                Fila("🚧 Peajes", "—", "tengo la lista, pero falta el cambio del peso chileno: tocá Cambio y actualizalo")
            else Fila("🚧 Peajes", dinero(aNumero(e.peajes)), "cargados a mano o estimados por la IA")
            Fila("Total ruta", dinero(v.costoAuto), grande = true, linea = false)
            e.avisoNafta?.let { Text(it, fontSize = 12.sp, color = k.suave) }
        }
        /* ---- plan de carga: dónde llenar y cuánto cargar allá ---- */
        val plan = v.planCarga
        val vjP = v.viaje
        if (plan != null && vjP != null) Caja {
            Etiqueta("⛽ Plan de carga", ayuda = "Dónde cargar para no quedarte corto: llenás en la última estación antes de la cordillera (Uspallata) y la app calcula cuántos litros cargar allá para pasear y volver, sumando +15% por la subida y una reserva de 8 litros.")
            Fila("🇦🇷 Salís lleno y llenás en ${plan.ultimaEstacion}", "${kmTxt(Math.round(v.litrosAca).toDouble())} L",
                "a la ida y a la vuelta · ${dinero(v.naftaAca)}")
            Fila("${mon.bandera} De ${plan.ultimaEstacion} a ${Ruta.corto(e.destino)}, paseo y vuelta", "${kmTxt(Math.round(plan.desdeUltima).toDouble())} L",
                "con ~${kmTxt(plan.kmPaseo)} km de paseo allá")
            if (plan.alcanza) Fila("✅ Con el tanque de ${plan.ultimaEstacion} alcanza", "0 L", "no hace falta cargar allá", colorMonto = k.bien, linea = false)
            else Fila("⛽ Cargá allá antes de volver", "${kmTxt(plan.litrosAlla)} L",
                "en Los Andes · ${montoMoneda(Math.ceil(plan.litrosAlla * vjP.precioAfuera), e.moneda)} ≈ ${dinero(v.naftaAfuera)}", colorMonto = k.naranja, linea = false)
            Text(com.miplata.kotlin.nucleo.PlanCarga.NOTA, fontSize = 11.5.sp, color = k.suave)
        } else if (v.naftaPartida) Text("💡 Poné cuántos litros entran en el tanque (en \"El auto y la nafta\") y te armo el plan: dónde llenar y cuánto cargar allá.",
            fontSize = 12.5.sp, color = k.suave)

        BotonSuave(if (e.kmIda > 0) "🔄 Volver a medir la ruta" else "📍 Medir la ruta", cargando = e.calculando) { e.calcularRuta() }

        if (e.kmIda > 0) {
            Desplegable("⛽ El auto y la nafta") {
                CampoNumero(e.kml, { e.kml = it }, "¿Cuántos km hace con 1 litro?", "km/l")
                CampoMonto(e.precioLitro, { e.precioLitro = it }, "Litro de súper en Argentina")
                if (v.naftaPartida) CampoNumero(e.tanque, { e.tanque = it }, "¿Cuántos litros entran en el tanque?", "L")
                if (v.naftaPartida) CampoMonto(e.precioAfuera, { e.precioAfuera = it },
                    if (e.moneda == "CLP") "Litro de bencina 93 en Chile" else "Litro de nafta allá", prefijo = mon.simbolo)
                if (v.naftaPartida && e.frontera == PeajesRuta.CRISTO_REDENTOR.nombre && (v.viaje?.precioLitro ?: 0.0) in 1.0..v.litroAfueraEnPesos)
                    Text("💡 Llená el tanque en Uspallata, la última estación antes de la frontera: el litro acá sale menos que allá.",
                        fontSize = 13.sp, color = k.bien, fontWeight = FontWeight.SemiBold)
                if (e.huecos.isNotEmpty()) e.huecos.forEach { h ->
                    Text("⚠️ Llená el tanque en ${h.lugar}: después vienen ${kmTxt(h.km)} km sin estaciones.", fontSize = 13.sp, color = k.naranja, fontWeight = FontWeight.SemiBold) }
                else if (e.buscoEstaciones) Text("✓ No hay tramos de más de ${ViajeRuta.TRAMO_LARGO_KM.toInt()} km sin estaciones.", fontSize = 13.sp, color = k.bien)
            }
            Desplegable("🕐 Días de manejo y descansos") {
                Text("Máximo al volante por día", fontSize = 13.sp, color = k.suave)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(6, 8, 10, 12).forEach { h -> Opcion("", "$h h", null, e.horasMax == h, Modifier.weight(1f)) { e.cambiarHoras(h) } }
                }
                Text("Parar a descansar cada", fontSize = 13.sp, color = k.suave)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1.5 to "1½ h", 2.0 to "2 h", 2.5 to "2½ h", 3.0 to "3 h").forEach { (c, t) ->
                        Opcion("", t, null, e.cadaHoras == c, Modifier.weight(1f)) { e.cambiarDescanso(c) } }
                }
                e.descansos.forEach { p ->
                    Text("☕ Día ${p.dia}: parada en ${p.lugar} (km ${kmTxt(p.km)})" + if (p.cargar > 0) " · cargá nafta: siguen ${kmTxt(p.cargar)} km sin estaciones" else "",
                        fontSize = 13.sp, color = if (p.cargar > 0) k.naranja else k.texto)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Contar la vuelta también", Modifier.weight(1f), color = k.texto)
                    Switch(e.idaYVuelta, { e.idaYVuelta = it })
                }
                CampoNumero(textoMonto(e.kmIda), { e.kmIda = aNumero(it) }, "Km de ida (para corregir)", "km")
                if (v.nochesPaso > 0) CampoMonto(e.nochePaso, { e.nochePaso = it }, "🛏️ Dormir en el camino (por noche)")
            }
            Desplegable("🚧 Los peajes uno por uno") {
                val lista = v.peajesDelCamino
                if (lista != null && e.peajesAuto) {
                    lista.filter { iyv || it.vaDeIda }.forEach { p ->
                        Fila((if (p.moneda == "ARS") "🇦🇷 " else "${mon.bandera} ") + p.nombre,
                            if (p.sinPrecio) "sin precio" else montoMoneda(p.monto, p.moneda),
                            p.donde + when (p.sentido) { PeajesRuta.Sentido.IDA -> " · solo de ida"; PeajesRuta.Sentido.VUELTA -> " · solo a la vuelta"; else -> "" },
                            colorMonto = if (p.sinPrecio) k.naranja else k.texto)
                    }
                    val clp = PeajesRuta.suma(lista, "CLP", iyv)
                    if (clp > 0) Text("💵 Llevá ${montoMoneda(clp, "CLP")} en efectivo, mejor en billetes chicos. " + if (e.efectivo) "Los paso a pesos como dólares comprados acá y cambiados allá." else "Los paso a pesos al oficial, sin el 30%.",
                        fontSize = 12.5.sp, color = k.texto)
                    if (clp > 0 && v.cambio <= 0) Text("⚠️ Falta el cambio del peso chileno: traelo en Cambio. Hasta entonces los peajes de allá no se suman.", fontSize = 12.5.sp, color = k.naranja)
                    if (lista.any { it.moneda == "ARS" }) Text("🇦🇷 " + PeajesArgentina.FUENTE, fontSize = 11.sp, color = k.suave)
                    if (lista.any { it.moneda != "ARS" }) Text("${mon.bandera} " + PeajesChile.FUENTE, fontSize = 11.sp, color = k.suave)
                    Text("✏️ Prefiero cargarlos a mano", fontSize = 13.sp, color = k.verde, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { e.peajesAuto = false }.padding(vertical = 4.dp))
                } else {
                    CampoMonto(e.peajes, { e.peajes = it }, "Peajes (todos, " + (if (iyv) "ida y vuelta)" else "solo ida)"))
                    if (lista != null) Text("↩️ Usar la lista de peajes de la app", fontSize = 13.sp, color = k.verde, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { e.peajesAuto = true }.padding(vertical = 4.dp))
                    else Text("En este camino no encontré peajes de mi lista (Argentina y Chile). Si hay alguno, cargalo a mano.", fontSize = 12.5.sp, color = k.naranja)
                }
            }
            if (e.fuera) Desplegable("🛂 Para cruzar la frontera") {
                listOf("Documento vigente de todos los que viajan", "Cédula del auto (y autorización si no es tuyo)",
                    "Seguro con cobertura en el otro país (Carta Verde)", if (e.efectivo) "Efectivo: dólares o plata del otro país" else "Plata del otro país o una tarjeta que funcione allá")
                    .forEach { Text("☐  $it", fontSize = 14.sp, color = k.texto) }
                Text("Confirmá los requisitos en Migraciones antes de salir. Para tildarlos, usá 🧳 Lista para salir en el panel.", fontSize = 12.sp, color = k.suave)
            }
        }
        Spacer(Modifier.height(4.dp))
        BotonFuerte("✓ Listo", alTocar = alVolver)
    }
}

/** Una caja que se abre y se cierra tocando el título (para los detalles que no hace falta ver siempre). */
@Composable
fun Desplegable(titulo: String, abiertoAlEmpezar: Boolean = false, contenido: @Composable ColumnScope.() -> Unit) {
    val k = LocalColores.current
    var abierto by remember { mutableStateOf(abiertoAlEmpezar) }
    Caja {
        Row(Modifier.fillMaxWidth().clickable { abierto = !abierto }, verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = k.texto)
            Text(if (abierto) "▴" else "▾", fontSize = 16.sp, color = k.suave)
        }
        AnimatedVisibility(abierto) { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = contenido) }
    }
}
