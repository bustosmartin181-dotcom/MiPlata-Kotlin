package com.miplata.vacaciones

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.PaisesRuta
import com.miplata.kotlin.nucleo.PeajesArgentina
import com.miplata.kotlin.nucleo.PeajesChile
import com.miplata.kotlin.nucleo.PeajesRuta
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.RutaPorTramo
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.ViajeLargo
import com.miplata.kotlin.nucleo.ViajeRuta
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.CampoNumero
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.horasTxt
import com.miplata.kotlin.ui.kmTxt
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.textoMonto

/* 🗺️ 2 · La ruta: el camino dibujado por tramos y lo que sale ida y vuelta (nafta en Argentina, bencina allá,
   cada peaje). Abajo, para el que quiere tocar: el auto, los precios, las horas al volante y los peajes uno por uno. */

/** [c] = las paradas del plan (viaje en auto). [loAnotado] = anotar por tipo, el bolsillo y plan contra real. [alOtro] = medir otro destino. */
@Composable
fun PantallaRuta(e: EstadoViaje, v: Vacaciones, hoy: String, plata: LaPlata, c: Paradas?, sincro: Sincro?, alVolver: () -> Unit, alOtro: () -> Unit, loAnotado: @Composable () -> Unit = {}) {
    val k = LocalColores.current
    LaunchedEffect(Unit) { if (e.faltaMedir) e.calcularRuta() }

    if (!e.enAuto) {
        Cabecera("El viaje", "en avión", alVolver)
        Caja {
            Etiqueta("✈️ Pasajes")
            CampoMonto(e.pasajes, { e.pasajes = it }, "Todos los pasajes, ida y vuelta")
            Text("Sumá también el traslado al aeropuerto si lo vas a pagar. Si van en auto, cambialo tocando la tarjeta del panel.", fontSize = 12.5.sp, color = k.suave)
        }
        return
    }

    val iyv = e.idaYVuelta
    val mon = Divisas.moneda(e.moneda)
    val dibujo = tieneDibujo(e, v)
    val dia = com.miplata.kotlin.nucleo.EnElCamino.diaDelViaje(v, hoy)
    var vuelta by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(iyv && dia != null && dia > v.diasViaje / 2 + 1) }
    var abierto by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val lugar = Ruta.corto(e.destino).substringBefore(',')
    Cabecera(if (vuelta) "La vuelta a casa" else "El camino a $lugar", null, alVolver)
    EscenaRuta(e, v, hoy, plata, c ?: Paradas(emptyList(), emptyMap(), { _, _ -> 0.0 }, {}, {}, {}), vuelta) { vuelta = it }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        /* 👫 si viajan de a dos: cómo está la conexión (en la cordillera, "sin señal": se manda solo después) */
        sincro?.let { CartelCompartido(it) }
        if (c != null && e.kmIda > 0) Caja {
            Etiqueta(if (vuelta) "Para volver" else "Para la ida")
            val deAlla = plata.plan?.dias.orEmpty().flatMap { it.cosas }.firstOrNull { it.tipo == if (vuelta) "vue" else "ida" }?.monto
                ?: c.todas.filter { it.vuelta == vuelta && it.moneda == v.moneda && it.moneda != "ARS" && it.id !in c.hechas }.sumOf { it.monto }
            if (deAlla > 0) Fila("${mon.bandera} " + if (vuelta && c.todas.any { it.id == "alla" }) "Peajes y bencina de allá" else "Peajes de allá", montoMoneda(deAlla, v.moneda),
                if (vuelta) "no se toca hasta ese día" else "con margen, por si toca el horario caro")
            val deAca = c.todas.filter { it.vuelta == vuelta && it.moneda == "ARS" && it.id != com.miplata.kotlin.nucleo.EnElCamino.SALIDA && it.id !in c.hechas }
            if (deAca.sumOf { it.monto } > 0) Fila(if (deAca.any { it.litros > 0 } && deAca.any { it.litros <= 0 }) "🇦🇷 Peaje y nafta de acá" else if (deAca.any { it.litros > 0 }) "🇦🇷 Nafta de acá" else "🇦🇷 Peajes de acá",
                dinero(deAca.sumOf { it.monto }), "de los pesos de la cuenta")
            fun ver(t: String) { abierto = if (abierto == t) "" else t }
            fun flecha(t: String) = if (abierto == t) "▴" else "▾"
            Toque("🧾", "Cuánto sale todo el camino", "paso por paso, ida y vuelta", flecha("cuanto")) { ver("cuanto") }
            Toque("🚗", "El auto, la nafta y los peajes", "consumo, tanque, descansos y frontera", flecha("auto")) { ver("auto") }
            Toque("📊", "Lo que anotaron", "contra el plan, y la plata que queda", flecha("real")) { ver("real") }
            Toque("🌎", "Medir otro destino", "no toca este viaje", linea = false, alTocar = alOtro)
        }
        if (abierto == "real") loAnotado()

        /* ---- el camino por tramos (los viajes que no tienen dibujo) ---- */
        if (!dibujo) Caja {
            Etiqueta("El camino")
            val desde = Ruta.corto(e.desde.ifBlank { Vacaciones.DESDE_FABRICA })
            val puntos = buildList {
                add(desde to listOfNotNull(if (e.fechaIda.isNotBlank()) "sale el ${Fechas.diaYMes(e.fechaIda)}" else null,
                    if (aNumero(e.precioLitro) > 0) "nafta ${dinero(aNumero(e.precioLitro))}/L" else null).joinToString(" · "))
                if (e.kmIda > 0 && v.diasManejoIda > 1) e.etapas.forEachIndexed { i, lugar ->
                    add(lugar to "fin del día ${i + 1} de manejo: duermen acá") }
                /* 🌎 cruza otro país para llegar: los pasos, uno por uno, con los km que van hasta ahí */
                if (v.paisesDePaso.isNotEmpty()) e.paises.zipWithNext().forEachIndexed { i, (a, b) ->
                    add((e.pasos.getOrNull(i) ?: "Frontera") to "km ${kmTxt(e.paises.take(i + 1).sumOf { it.km })} · ${PaisesRuta.nombre(a.pais)} → ${PaisesRuta.nombre(b.pais)}")
                    e.balsas.forEach { bal -> if (b.pais != "AR" && Divisas.dePais(b.pais) == bal.moneda) add("⛴️ Balsa" to bal.nombre) }
                }
                else if (e.fuera && e.frontera.isNotBlank()) add(e.frontera to "${kmTxt(Math.round(e.kmAr).toDouble())} km · frontera 🇦🇷→${mon.bandera}")
                val (pI, _) = PeajesRuta.cantidad(v.peajesDelCamino.orEmpty().filter { it.moneda != "ARS" })
                if (e.fuera && pI > 0) add((if (e.moneda == "CLP") "Rutas de Chile" else "Rutas de allá") to "$pI peajes de ida")
                add(Ruta.corto(e.destino) to if (e.kmIda > 0) "${kmTxt(e.kmIda)} km de ida" +
                    (if (e.horasIda > 0) " · ~${horasTxt(e.horasIda * ViajeRuta.PARADAS)}" else "") else "falta medir")
            }
            Tramos(puntos)
        }

        /* ---- cuánto sale: 🚗 la ida y 🏠 la vuelta por separado, cada una con sus pasos en orden ---- */
        if (e.kmIda > 0 && (abierto == "cuanto" || !dibujo)) {
            val tramos = RutaPorTramo.tramos(v)
            val desdeC = Ruta.corto(e.desde.ifBlank { Vacaciones.DESDE_FABRICA }).substringBefore(',')
            val destC = Ruta.corto(e.destino).substringBefore(',')
            val km = "${kmTxt(e.kmIda)} km" + (if (e.horasIda > 0) " · ~${horasTxt(e.horasIda * ViajeRuta.PARADAS)}" else "")
            tramos.forEach { t ->
                val fecha = if (t.vuelta) v.fechaVuelta.takeIf { it.isNotBlank() }?.let { "vuelve el ${Fechas.diaYMes(it)} · " }
                    else e.fechaIda.takeIf { it.isNotBlank() }?.let { "sale el ${Fechas.diaYMes(it)} · " }
                CajaTramo(t, if (t.vuelta) "VUELTA · $destC → $desdeC" else "IDA · $desdeC → $destC", (fecha ?: "") + km)
            }
            if (v.peajesDelCamino != null && !v.peajesDeLista && v.cambio <= 0 && e.peajesAuto)
                Text("🚧 Tengo la lista de peajes, pero falta el cambio del peso chileno: tocá Cambio y actualizalo.", modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(k.tarjeta).padding(12.dp), fontSize = 14.sp, color = k.rojo)
            if (tramos.isNotEmpty()) TotalRuta(tramos, v.planCarga != null)
            e.avisoNafta?.let { Suelto(it) }
            if (v.naftaPartida && v.planCarga == null) Suelto("💡 Poné cuántos litros entran en el tanque (en \"El auto y la nafta\") y te armo el plan: dónde llenar y cuánto cargar allá.")
        }

        /* 🧳 la ruta sola no es lo que sale el viaje: el total, con dormir y comer */
        if (e.kmIda > 0 && v.nochesPaso > 0) Caja {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("🧳 Todo el viaje", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = k.texto)
                    Text("${v.diasViaje} días: ruta, dormir, comer y paseos", fontSize = 13.sp, color = k.suave)
                }
                Text(dinero(v.total), fontSize = 20.sp, fontWeight = FontWeight.Black, color = k.texto)
            }
            val sin = listOfNotNull("alojamiento".takeIf { aNumero(e.aloj) <= 0 }, "comida".takeIf { aNumero(e.comida) <= 0 })
            if (sin.isNotEmpty()) Text("⚠️ Todavía falta cargar: ${sin.joinToString(" y ")}.", fontSize = 13.sp, color = k.naranja)
        }

        /* ---- 🧭 lo que hay que resolver antes de salir (solo si el camino tiene algo especial) ---- */
        val falta = if (e.calculando) emptyList() else ViajeLargo.hacenFalta(v)
        if (falta.isNotEmpty()) Caja {
            Etiqueta("Qué hace falta para este viaje")
            falta.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(c.icono, fontSize = 20.sp); Spacer(Modifier.width(10.dp))
                    Column {
                        Text(c.titulo, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (c.ojo) k.naranja else k.texto)
                        Text(c.detalle, fontSize = 13.sp, color = k.suave, lineHeight = 18.sp)
                    }
                }
            }
        }
        if (e.balsas.isNotEmpty()) Caja {
            Etiqueta("⛴️ Balsas del camino")
            e.balsas.forEachIndexed { i, b ->
                CampoMonto(textoMonto(b.monto), { e.ponerBalsa(i, aNumero(it)) }, "${b.nombre.substringBefore(" (")}: un cruce", prefijo = Divisas.moneda(b.moneda).simbolo)
                if (b.monto > 0 && v.balsas.getOrNull(i)?.pesos == 0.0) Text("Falta el cambio de esa moneda: traelo en Cambio.", fontSize = 12.5.sp, color = k.naranja)
            }
            if (iyv) Text("Se suma dos veces: ida y vuelta.", fontSize = 12.5.sp, color = k.suave)
        }
        if (e.kmIda > 0 && v.nochesPaso > 0) Caja {
            Etiqueta("🛏️ Dormir en el camino")
            CampoMonto(e.nochePaso, { e.nochePaso = it }, "Una noche para los dos (son ${v.nochesPaso})")
            Text("Si no lo cambiaste, es un estimado: unos US$ ${ViajeRuta.NOCHE_USD.toInt()} la noche.", fontSize = 12.5.sp, color = k.suave)
        }

        if (e.kmIda > 0 && (abierto == "auto" || c == null)) {
            Desplegable("⛽ El auto y la nafta") {
                CampoNumero(e.kml, { e.kml = it }, "¿Cuántos km hace con 1 litro?", "km/l")
                CampoMonto(e.precioLitro, { e.precioLitro = it }, "Litro de súper en Argentina")
                CampoNumero(e.tanque, { e.tanque = it }, "¿Cuántos litros entran en el tanque?", "L")
                if (v.naftaPartida) CampoMonto(e.precioAfuera, { e.precioAfuera = it },
                    if (e.moneda == "CLP") "Litro de bencina 93 en Chile" else "Litro de nafta allá", prefijo = mon.simbolo)
                if (v.naftaPartida && e.frontera == PeajesRuta.CRISTO_REDENTOR.nombre && (v.viaje?.precioLitro ?: 0.0) in 1.0..v.litroAfueraEnPesos)
                    Text("💡 Llená el tanque en Uspallata, la última estación antes de la frontera: el litro acá sale menos que allá.",
                        fontSize = 13.sp, color = k.bien, fontWeight = FontWeight.SemiBold)
                if (e.buscandoParadas) Text("Buscando las estaciones del camino…", fontSize = 13.sp, color = k.suave)
                else if (!e.buscoEstaciones) Text("No pude buscar las estaciones del camino (el mapa no contestó). Tocá Volver a medir la ruta.", fontSize = 13.sp, color = k.naranja)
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
                    listOf(1.5 to "1:30 h", 2.0 to "2 h", 2.5 to "2:30 h", 3.0 to "3 h").forEach { (c, t) ->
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
            }
            Desplegable(if (iyv) "🚧 Los peajes: ida y vuelta" else "🚧 Los peajes uno por uno") {
                val lista = v.peajesDelCamino
                if (lista != null && e.peajesAuto) {
                    /* 🚗 los de ida y 🏠 los de vuelta por separado (los de vuelta en el orden en que se pasan) */
                    val tandas = listOfNotNull(false to lista.filter { it.vaDeIda },
                        if (iyv) true to lista.filter { it.vaDeVuelta }.reversed() else null)
                    tandas.forEach { (vuelta, ps) ->
                        Text(if (vuelta) "🏠 DE VUELTA · ${ps.size}" else "🚗 DE IDA · ${ps.size}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp, color = if (vuelta) androidx.compose.ui.graphics.Color(0xFF0A7550) else androidx.compose.ui.graphics.Color(0xFFD8432F),
                            modifier = Modifier.padding(top = 6.dp))
                        if (ps.isEmpty()) Text("No hay peajes en este sentido.", fontSize = 13.sp, color = k.suave)
                        ps.forEach { p ->
                            Fila((if (p.moneda == "ARS") "🇦🇷 " else "${mon.bandera} ") + p.nombre,
                                if (p.sinPrecio) "sin precio" else montoMoneda(p.monto, p.moneda), p.donde, montoAbajo = if (p.sinPrecio) null else enAr(p.monto, p.moneda),
                                colorMonto = if (p.sinPrecio) k.naranja else k.texto)
                        }
                        val sumas = ps.filter { !it.sinPrecio }.groupBy { it.moneda }.map { (m, xs) -> if (m == "ARS") dinero(xs.sumOf { it.monto }) else montoMoneda(xs.sumOf { it.monto }, m) }
                        if (sumas.isNotEmpty()) Fila(if (vuelta) "Peajes de vuelta" else "Peajes de ida", sumas.joinToString(" + "), grande = true, linea = false,
                            montoAbajo = ps.filter { !it.sinPrecio && it.moneda != "ARS" }.groupBy { it.moneda }.entries.singleOrNull()?.let { (m, xs) -> enAr(xs.sumOf { it.monto }, m) })
                    }
                    val clpIda = PeajesRuta.suma(lista.filter { it.vaDeIda }, "CLP", false)
                    val clp = PeajesRuta.suma(lista, "CLP", iyv)
                    if (clp > 0) Text("💵 Llevá en efectivo, mejor en billetes chicos: ${montoMoneda(clpIda, "CLP")} para la ida" +
                        (if (iyv) " y ${montoMoneda(clp - clpIda, "CLP")} aparte para la vuelta. " else ". ") +
                        if (e.efectivo) "Los paso a pesos como dólares comprados acá y cambiados allá." else "Los paso a pesos al oficial, sin el 30%.",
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
    }
}

/** Una caja que se abre y se cierra tocando el título (para los detalles que no hace falta ver siempre). */
@Composable
fun Desplegable(titulo: String, abiertoAlEmpezar: Boolean = false, contenido: @Composable ColumnScope.() -> Unit) {
    val k = LocalColores.current
    var abierto by remember { mutableStateOf(abiertoAlEmpezar) }
    Caja {
        Row(Modifier.fillMaxWidth().clickable { abierto = !abierto }.heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = k.texto)
            Text(if (abierto) "▴" else "▾", fontSize = 16.sp, color = k.suave)
        }
        AnimatedVisibility(abierto) { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = contenido) }
    }
}

/** 🚗 / 🏠 Un tramo: cabecera de color, los pasos numerados y el subtotal. */
@Composable
private fun CajaTramo(t: RutaPorTramo.Tramo, titulo: String, sub: String) {
    val k = LocalColores.current
    val forma = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
    val color = if (t.vuelta) Brush.linearGradient(listOf(MAR, HONDO))
        else Brush.linearGradient(listOf(CORAL, Color(0xFFB3352F)))
    Column(Modifier.fillMaxWidth().clip(forma).background(k.tarjeta)) {
        Row(Modifier.fillMaxWidth().background(color).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (t.vuelta) "🏠" else "🚗", fontSize = 26.sp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(titulo, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text(sub, fontSize = 13.sp, color = Color.White.copy(alpha = 0.95f))
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            if (t.pasos.isEmpty()) Text("Nada que pagar en este tramo.", fontSize = 13.sp, color = k.suave, modifier = Modifier.padding(vertical = 8.dp))
            t.pasos.forEachIndexed { i, p ->
                val alla = p.moneda != "ARS"
                val monto = if (p.lleno) "${kmTxt(Math.round(p.litros).toDouble())} L" else if (alla) montoMoneda(p.monto, p.moneda) else dinero(p.monto)
                val abajo = if (p.lleno) "ya lo tenés" else listOfNotNull(if (p.litros > 0) "${kmTxt(Math.round(p.litros).toDouble())} L" else null,
                    if (alla) arTxt(p.pesos) else null).joinToString(" · ")
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(k.campo), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${p.icono} ${p.titulo}" + (if (alla) " ${Divisas.moneda(p.moneda).bandera}" else ""), fontSize = 15.sp, color = k.texto)
                        Text(p.detalle, fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(monto, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold,
                            color = if (alla && p.litros > 0) k.naranja else k.texto)
                        if (abajo.isNotBlank()) Text(abajo, fontSize = 12.sp, color = k.suave)
                    }
                }
                if (i < t.pasos.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(k.linea))
            }
        }
        Row(Modifier.fillMaxWidth().background(k.campo).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (t.vuelta) "Subtotal vuelta" else "Subtotal ida", fontSize = 15.sp, color = k.texto)
                val partes = listOfNotNull(t.enPesos.takeIf { it > 0 }?.let { "${dinero(it)} en pesos" }) +
                    t.enOtras.filter { it.value > 0 }.map { (m, n) -> montoMoneda(n, m) }
                if (partes.size > 1 || t.enOtras.isNotEmpty()) Text(partes.joinToString(" + "), fontSize = 12.sp, color = k.suave)
            }
            Text(dinero(t.subtotal), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = k.texto)
        }
    }
}

/** El total de la ruta: ida + vuelta, y cuánto va en pesos y cuánto en la moneda de allá (en efectivo). */
@Composable
private fun TotalRuta(tramos: List<RutaPorTramo.Tramo>, conPlan: Boolean) {
    var ayuda by remember { mutableStateOf(false) }
    val blanco = Color.White
    Caja(fondo = ATARDECER, relleno = 16.dp) {
        Row(Modifier.clickable { ayuda = true }, verticalAlignment = Alignment.CenterVertically) {
            Text("TOTAL DE LA RUTA", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = blanco.copy(alpha = 0.9f))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(blanco.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                Text("i", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = blanco)
            }
        }
        tramos.forEach { t ->
            Row(Modifier.fillMaxWidth()) {
                Text(if (t.vuelta) "🏠 Vuelta" else "🚗 Ida", Modifier.weight(1f), fontSize = 14.5.sp, color = blanco)
                Text(dinero(t.subtotal), fontSize = 14.5.sp, color = blanco)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(blanco.copy(alpha = 0.35f)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Total", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Black, color = blanco)
            Text(dinero(tramos.sumOf { it.subtotal }), fontSize = 22.sp, fontWeight = FontWeight.Black, color = blanco)
        }
        val pesos = tramos.sumOf { it.enPesos }
        val otras = tramos.flatMap { it.enOtras.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }.filter { it.value > 0 }
        if (otras.isNotEmpty()) Text(
            "🇦🇷 ${dinero(pesos)} en pesos · " + otras.entries.joinToString(" · ") { (m, n) ->
                "${Divisas.moneda(m).bandera} ${montoMoneda(n, m)} en efectivo para ${RutaPorTramo.pais(m)}" },
            Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(blanco.copy(alpha = 0.2f))
                .padding(horizontal = 10.dp, vertical = 8.dp), fontSize = 13.sp, color = blanco, fontWeight = FontWeight.SemiBold)
    }
    if (ayuda) VentanaAyuda("Total de la ruta",
        "Nafta + peajes + balsas (si hay), separados en ida y vuelta.\n\n⛽ Nafta: km ÷ km por litro × precio del litro." +
        (if (conPlan) "\n\nLa bencina que gastás de ida en Chile y paseando sale del tanque que llenaste en Uspallata. Por eso cargás en Los Andes recién a la vuelta. " +
            com.miplata.kotlin.nucleo.PlanCarga.NOTA else "") +
        "\n\n🚧 Peajes: algunos se pagan solo a la ida o solo a la vuelta. Los de Chile se pagan en efectivo en pesos chilenos, sin el 30%.") { ayuda = false }
}
