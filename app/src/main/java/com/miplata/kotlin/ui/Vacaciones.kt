package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.miplata.kotlin.nucleo.Aguinaldo
import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.NaftaRuta
import com.miplata.kotlin.nucleo.Rubro
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.Viaje
import com.miplata.kotlin.nucleo.ViajeRuta

/* 🏖️ Vacaciones (nueva): un viaje por pasos.
   1) ¿A dónde y cuándo?  2) La ruta (km, días de manejo, dónde dormir y dónde cargar nafta)
   3) Los gastos (con precios de internet)  4) El resumen (total, aguinaldo y cuánto juntar por mes).
   No toca tus números hasta que tocás "Cargar": entra como un solo gasto importante del período. */

/** ¿Ya hay unas vacaciones cargadas en este período? */
fun vacacionesCargadas(S: Estado) = S.items.any { it.n == Vacaciones.NOMBRE_GASTO }

/** La tarjeta de la pantalla Plan que abre la ventanita. */
@Composable
fun TarjetaVacaciones(S: Estado, alAbrir: () -> Unit) {
    val k = LocalColores.current
    val v = Vacaciones.desde(S.crudo)
    Tarjeta(Modifier.clickable(onClick = alAbrir)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Titulo("🏖️ Vacaciones"); Spacer(Modifier.weight(1f))
            Text("Abrir", color = k.verde, fontWeight = FontWeight.SemiBold)
        }
        Text(when {
            vacacionesCargadas(S) -> "Cargadas en este período como gasto importante"
            v.total > 0 && v.destino.isNotBlank() -> "${Ruta.corto(v.destino)} · ${v.diasViaje} días · ${dinero(v.total)}"
            v.total > 0 -> "Simulación: ${v.diasViaje} días · ${dinero(v.total)}"
            else -> "Armá el viaje paso a paso y mirá cuánto sale"
        }, fontSize = 14.sp, color = if (vacacionesCargadas(S)) k.verde else k.suave, fontWeight = FontWeight.SemiBold)
    }
}

private const val ALOJ = "Alojamiento (por noche)"
private const val COMIDA = "Comida (por día)"
private const val SALIDAS = "Salidas y paseos (por día)"

/** Un gasto extra que agregás vos. */
private class Otro(n: String, m: String, d: Boolean) { var n by mutableStateOf(n); var m by mutableStateOf(m); var d by mutableStateOf(d) }

/** La ventanita emergente: el viaje por pasos. */
@Composable
fun HojaVacaciones(S: Estado, alCerrar: () -> Unit, alGuardar: (Vacaciones) -> Unit, alCargar: (Vacaciones) -> Unit) {
    val k = LocalColores.current
    val g = remember { Vacaciones.desde(S.crudo) }
    fun montoDe(empieza: String) = g.rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith(empieza, true) }?.monto ?: 0.0
    val vjG = g.viaje ?: Viaje()

    var paso by remember { mutableIntStateOf(1) }
    /* 1) destino y fechas */
    var destino by remember { mutableStateOf(g.destino) }
    var desde by remember { mutableStateOf(g.desde) }
    var lugarDestino by remember { mutableStateOf(g.lugarDestino) }
    var lugarDesde by remember { mutableStateOf(g.lugarDesde) }
    var fechaIda by remember { mutableStateOf(g.fechaIda) }
    var dias by remember { mutableIntStateOf(g.dias) }
    var conMascota by remember { mutableStateOf(g.conMascota) }
    var enAuto by remember { mutableStateOf(vjG.medio != Viaje.AVION) }
    /* 2) la ruta */
    var kmIda by remember { mutableStateOf(vjG.kmIda) }
    var horasIda by remember { mutableStateOf(g.horasIda) }
    var horasMax by remember { mutableIntStateOf(g.horasMax) }
    var etapas by remember { mutableStateOf(g.etapas) }
    var huecos by remember { mutableStateOf(g.huecos) }
    var cadaHoras by remember { mutableStateOf(g.cadaHoras) }
    var descansos by remember { mutableStateOf(g.paradas) }
    var kmEst by remember { mutableStateOf<List<Double>>(emptyList()) }
    var fuera by remember { mutableStateOf(g.fuera) }
    var kml by remember { mutableStateOf(textoMonto(if (vjG.kmPorLitro > 0) vjG.kmPorLitro else Viaje.KML_DUNA).replace('.', ',')) }
    var precioLitro by remember { mutableStateOf(textoMonto(vjG.precioLitro)) }
    var idaYVuelta by remember { mutableStateOf(vjG.idaYVuelta) }
    var pasajes by remember { mutableStateOf(textoMonto(g.rubros.firstOrNull { it.viaje?.medio == Viaje.AVION }?.monto ?: 0.0)) }
    var ruta by remember { mutableStateOf<Ruta.Resultado?>(null) }
    var calculando by remember { mutableStateOf(false) }
    var avisoRuta by remember { mutableStateOf<String?>(null) }
    var buscoEstaciones by remember { mutableStateOf(g.huecos.isNotEmpty()) }
    var avisoNafta by remember { mutableStateOf<String?>(null) }
    /* 3) los gastos */
    var peajes by remember { mutableStateOf(textoMonto(vjG.peajes)) }
    var nochePaso by remember { mutableStateOf(textoMonto(g.nochePaso)) }
    var aloj by remember { mutableStateOf(textoMonto(montoDe("Alojamiento"))) }
    var comida by remember { mutableStateOf(textoMonto(montoDe("Comida"))) }
    var salidas by remember { mutableStateOf(textoMonto(montoDe("Salidas"))) }
    var imp by remember { mutableIntStateOf(g.imprevistos) }
    val otros = remember { mutableStateListOf(*g.rubros.filter { r -> r.viaje == null && listOf("Alojamiento", "Comida", "Salidas").none { r.n.trim().startsWith(it, true) } }
        .map { Otro(it.n, textoMonto(it.monto), it.porDia) }.toTypedArray()) }
    var estimando by remember { mutableStateOf(false) }
    var avisoIA by remember { mutableStateOf<String?>(null) }
    var notaIA by remember { mutableStateOf<String?>(null) }
    var verSitios by remember { mutableStateOf(false) }
    var buscandoAloj by remember { mutableStateOf(false) }
    var opciones by remember { mutableStateOf<List<com.miplata.kotlin.nucleo.OpcionAlojamiento>>(emptyList()) }
    var avisoAloj by remember { mutableStateOf<String?>(null) }
    /* 4) el resumen */
    var aparte by remember { mutableStateOf(g.aparte) }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val alcance = rememberCoroutineScope()
    val abrir = androidx.compose.ui.platform.LocalUriHandler.current
    val yaCargada = vacacionesCargadas(S)
    val hoy = Fechas.hoy()

    fun armar(): Vacaciones {
        val viaje = if (enAuto) Viaje(Viaje.AUTO, kmIda, aDecimal(kml), aNumero(precioLitro), idaYVuelta, aNumero(peajes)) else Viaje(Viaje.AVION)
        val rubros = listOf(Rubro("Viaje", if (enAuto) 0.0 else aNumero(pasajes), false, viaje),
            Rubro(ALOJ, aNumero(aloj), true), Rubro(COMIDA, aNumero(comida), true), Rubro(SALIDAS, aNumero(salidas), true)) +
            otros.filter { it.n.isNotBlank() || aNumero(it.m) > 0 }.map { Rubro(it.n.trim(), aNumero(it.m), it.d) }
        return Vacaciones(dias, rubros, imp, aparte, destino.trim(), desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, g.presupuesto,
            lugarDestino?.lat ?: 0.0, lugarDestino?.lon ?: 0.0, lugarDesde?.lat ?: 0.0, lugarDesde?.lon ?: 0.0, fechaIda, conMascota,
            horasMax, if (enAuto) horasIda else 0.0, etapas, huecos, aNumero(nochePaso), fuera,
            cadaHoras = cadaHoras, paradas = if (enAuto) descansos else emptyList())
    }
    val v = armar()

    /** Mide la ruta, arma los días de manejo y busca estaciones y el precio de la súper. */
    fun calcularRuta() {
        if (destino.isBlank()) return
        calculando = true; avisoRuta = null; avisoNafta = null
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Ruta.calcular(desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, destino.trim(), lugarDesde, lugarDestino) } }
            r.onFailure { calculando = false; avisoRuta = (it.message ?: "No se pudo calcular la ruta") + ". Podés poner los km a mano."; return@launch }
            val res = r.getOrThrow()
            ruta = res; kmIda = res.kmIda; horasIda = res.horasIda
            val plan = withContext(Dispatchers.IO) { runCatching { ViajeRuta.planificar(res, horasMax, cadaHoras) }.getOrNull() }
            etapas = plan?.etapas.orEmpty(); huecos = plan?.huecos.orEmpty(); buscoEstaciones = plan?.buscoEstaciones == true
            descansos = plan?.paradas.orEmpty(); kmEst = plan?.kmEstaciones.orEmpty()
            val pais = withContext(Dispatchers.IO) { Ruta.pais(res.hasta.lat, res.hasta.lon) }
            fuera = pais != null && pais != "AR"
            calculando = false
            if (aNumero(precioLitro) <= 0 && res.puntos.isNotEmpty()) {
                avisoNafta = "Buscando el precio de la súper en el camino…"
                val p = withContext(Dispatchers.IO) { runCatching { NaftaRuta.buscar(res.puntos) } }
                avisoNafta = p.fold({ x ->
                    if (!x.viejo) { precioLitro = textoMonto(x.promedio); "Súper en tu ruta (Argentina): ${dinero(x.promedio)} el litro, promedio de ${x.estaciones} estaciones." }
                    else "El precio oficial de la súper está atrasado: cargalo a mano o usá \"Completar con precios de internet\"."
                }, { "No encontré el precio de la súper: cargalo a mano o usá \"Completar con precios de internet\"." })
            }
        }
    }
    /** Con otras horas al volante cambian los días y dónde dormís (los km son los mismos). */
    fun cambiarHoras(h: Int) {
        horasMax = h
        val res = ruta ?: return
        alcance.launch {
            val e = withContext(Dispatchers.IO) { ViajeRuta.cortes(res.kmIda, ViajeRuta.diasManejo(res.horasIda, h)).map { km ->
                val pts = NaftaRuta.adelgazar(res.puntos, 1.0); val acum = ViajeRuta.acumulado(pts)
                ViajeRuta.lugar(ViajeRuta.puntoEnKm(pts, acum, km * (acum.lastOrNull() ?: 0.0) / res.kmIda)).ifEmpty { "km ${km.toLong()}" } } }
            etapas = e
            descansos = withContext(Dispatchers.IO) { runCatching { ViajeRuta.paradas(res, h, cadaHoras, kmEst, huecos) }.getOrDefault(emptyList()) }
        }
    }
    /** Con otro rato entre descansos cambian solo las paradas. */
    fun cambiarDescanso(c: Double) {
        cadaHoras = c
        val res = ruta ?: return
        alcance.launch { descansos = withContext(Dispatchers.IO) { runCatching { ViajeRuta.paradas(res, horasMax, c, kmEst, huecos) }.getOrDefault(emptyList()) } }
    }
    LaunchedEffect(paso) { if (paso == 2 && enAuto && kmIda <= 0 && destino.isNotBlank() && !calculando) calcularRuta() }

    /** Pone los precios que buscó la IA (todo se puede cambiar a mano). */
    fun completarConIA() {
        estimando = true; avisoIA = null; notaIA = null
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                com.miplata.kotlin.ia.Gemini.estimarViaje(ctx, desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, destino.trim(), dias, kmIda) } }
            estimando = false
            r.onSuccess { e ->
                if (e.alojamientoNoche > 0) { aloj = textoMonto(e.alojamientoNoche); if (aNumero(nochePaso) <= 0) nochePaso = textoMonto(e.alojamientoNoche) }
                if (e.comidaDia > 0) comida = textoMonto(e.comidaDia)
                if (e.salidasDia > 0) salidas = textoMonto(e.salidasDia)
                if (enAuto && e.peajesIda > 0) peajes = textoMonto(e.peajesIda * if (idaYVuelta) 2 else 1)
                if (enAuto && aNumero(precioLitro) <= 0 && e.naftaSuper > 0) precioLitro = textoMonto(e.naftaSuper)
                notaIA = (if (com.miplata.kotlin.ia.Gemini.SIN_BUSQUEDA in e.fuentes) "⚠️ Hoy se agotaron las búsquedas gratis: la IA estimó sin buscar en internet. Tomalo como referencia. "
                    else if (com.miplata.kotlin.ia.Gemini.SIN_BUSQUEDA_GRATIS in e.fuentes) "⚠️ Google hoy no deja buscar en internet gratis: la IA estimó con lo que sabe. Revisá los precios. "
                    else if (e.fuentes.isNotEmpty()) "Fuentes: ${e.fuentes.joinToString(", ")}. " else "") + e.explicacion.trim() + " Es un estimado: revisalo."
            }.onFailure { avisoIA = it.message ?: "No se pudo estimar" }
        }
    }

    if (verSitios) AlertDialog(onDismissRequest = { verSitios = false }, containerColor = k.tarjeta,
        title = { Text("🔎 Buscar en todos los sitios", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cabañas y departamentos para 2" + (if (conMascota) " que aceptan mascotas" else "") + ", en pesos argentinos" +
                    (if (v.fechaVuelta.isNotEmpty()) ", del ${Fechas.diaYMes(fechaIda)} al ${Fechas.diaYMes(v.fechaVuelta)}" else "") +
                    ". Abrí cada uno, mirá el más barato y volvé a Mi plata.", fontSize = 13.sp, color = k.suave)
                Ruta.sitios(destino.trim(), fechaIda, v.fechaVuelta, conMascota).forEach { st ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(st.nombre, fontWeight = FontWeight.SemiBold, color = k.texto)
                            Text(st.nota, fontSize = 12.sp, color = k.suave)
                        }
                        Button(onClick = { runCatching { abrir.openUri(st.link) } }) { Text("Abrir") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { verSitios = false }) { Text("Listo") } })

    Hoja(alCerrar, "🏖️ Vacaciones") {
        Pasos(paso, listOf("¿A dónde?", "La ruta", "Los gastos", "El resumen")) { if (it < paso || destino.isNotBlank()) paso = it }

        when (paso) {
            /* ---------------- 1) ¿A dónde y cuándo? ---------------- */
            1 -> {
                Tarjeta {
                    CampoLugar(destino, lugarDestino, "📍 ¿A dónde van?", "Escribí y elegí de la lista", cerca = lugarDesde?.let { it.lat to it.lon },
                        alEscribir = { destino = it; lugarDestino = null; kmIda = 0.0; horasIda = 0.0; etapas = emptyList(); huecos = emptyList(); descansos = emptyList(); ruta = null },
                        alElegir = { destino = it.nombre; lugarDestino = it; kmIda = 0.0; horasIda = 0.0; etapas = emptyList(); huecos = emptyList(); descansos = emptyList(); ruta = null })
                    if (lugarDestino == null) Text("¿Un complejo o una cabaña que no aparece en la lista? En Google Maps abrí el lugar, tocá Compartir → Copiar y pegá el link acá.", fontSize = 12.sp, color = k.suave)
                    SalidaDesde(desde, lugarDesde) { texto, lugar -> desde = texto; lugarDesde = lugar; kmIda = 0.0; ruta = null }
                }
                Tarjeta {
                    CampoFecha("¿Qué día salen?", fechaIda, { fechaIda = it })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("¿Cuántas noches allá?", fontSize = 13.sp, color = k.suave)
                            Text("$dias noche${if (dias > 1) "s" else ""}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = k.texto)
                        }
                        OutlinedButton(onClick = { if (dias > 1) dias-- }, Modifier.size(52.dp), contentPadding = PaddingValues(0.dp)) { Text("−", fontSize = 22.sp) }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { if (dias < 60) dias++ }, Modifier.size(52.dp), contentPadding = PaddingValues(0.dp)) { Text("+", fontSize = 22.sp) }
                    }
                    Text("Sin contar los días de ruta: esos los calcula la app.", fontSize = 12.sp, color = k.suave)
                    Interruptor("🐶 Viajamos con mascota", conMascota, { conMascota = it }, "Para buscar alojamiento que la acepte")
                    Text("¿Cómo van?", fontSize = 13.sp, color = k.suave)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = enAuto, onClick = { enAuto = true }, label = { Text("🚗 En auto") })
                        FilterChip(selected = !enAuto, onClick = { enAuto = false }, label = { Text("✈️ En avión") })
                    }
                }
                Botonera(null, if (enAuto) "Siguiente: la ruta" else "Siguiente: el viaje", destino.isNotBlank()) { paso = 2 }
                if (destino.isBlank()) Text("Escribí a dónde van para seguir.", fontSize = 12.sp, color = k.suave)
            }

            /* ---------------- 2) La ruta ---------------- */
            2 -> {
                if (!enAuto) Tarjeta {
                    Text("✈️ El viaje en avión", fontWeight = FontWeight.Bold, color = k.texto)
                    CampoMonto(pasajes, { pasajes = it }, "Pasajes (todos, ida y vuelta)")
                    Text("Sumá también el traslado al aeropuerto si lo vas a pagar.", fontSize = 12.sp, color = k.suave)
                } else {
                    Tarjeta {
                        Text("${Ruta.corto(desde.ifBlank { Vacaciones.DESDE_FABRICA })}  →  ${Ruta.corto(destino)}", fontWeight = FontWeight.Bold, color = k.texto, fontSize = 16.sp)
                        if (calculando) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Midiendo el camino, los días y las estaciones de servicio… (puede tardar un poco)", fontSize = 12.sp, color = k.suave) }
                        avisoRuta?.let { Text(it, fontSize = 13.sp, color = k.rojo) }
                        if (kmIda > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Dato("Ida", "${km(kmIda)} km", Modifier.weight(1f))
                                Dato(if (idaYVuelta) "Ida y vuelta" else "Solo ida", "${km(kmIda * if (idaYVuelta) 2 else 1)} km", Modifier.weight(1f))
                                if (v.diasManejoIda > 0) Dato("Días manejando", if (idaYVuelta) "${v.diasManejoIda} + ${v.diasManejoIda}" else "${v.diasManejoIda}", Modifier.weight(1f), resaltado = true)
                            }
                            if (horasIda > 0) Text("≈ ${horasTxt(horasIda * ViajeRuta.PARADAS)} de ida contando paradas para cargar nafta, comer y descansar.", fontSize = 12.sp, color = k.suave)
                            Text("Máximo al volante por día", fontSize = 13.sp, color = k.suave)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(6, 8, 10, 12).forEach { h -> FilterChip(selected = horasMax == h, onClick = { cambiarHoras(h) }, label = { Text("$h h") }) }
                            }
                            Text("Parar a descansar cada", fontSize = 13.sp, color = k.suave)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(1.5 to "1½ h", 2.0 to "2 h", 2.5 to "2½ h", 3.0 to "3 h").forEach { (c, t) ->
                                    FilterChip(selected = cadaHoras == c, onClick = { cambiarDescanso(c) }, label = { Text(t) }) }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Contar la vuelta también", Modifier.weight(1f), color = k.texto)
                                Switch(idaYVuelta, { idaYVuelta = it })
                            }
                        }
                        if (!calculando) OutlinedButton(onClick = { calcularRuta() }, Modifier.fillMaxWidth()) { Text(if (kmIda > 0) "Volver a calcular la ruta" else "📍 Calcular la ruta") }
                        CampoNumero(textoMonto(kmIda), { kmIda = aNumero(it) }, "Km de ida (si los sabés, o para corregir)", "km")
                    }
                    if (kmIda > 0 && v.diasManejoIda > 0) Tarjeta {
                        Text("IDA, DÍA POR DÍA", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = k.suave)
                        val paradas = listOf(Ruta.corto(desde.ifBlank { Vacaciones.DESDE_FABRICA })) + etapas + listOf(Ruta.corto(destino))
                        val tramo = kmIda / v.diasManejoIda
                        (1..v.diasManejoIda).forEach { d ->
                            val llega = paradas.getOrNull(d) ?: if (d == v.diasManejoIda) Ruta.corto(destino) else "km ${(tramo * d).toLong()}"
                            Column {
                                Text("Día $d · ${paradas.getOrNull(d - 1) ?: ""} → $llega", fontWeight = FontWeight.SemiBold, color = k.texto)
                                Text("≈ ${km(Math.round(tramo).toDouble())} km · " + if (d < v.diasManejoIda) "dormís en $llega" else "¡llegan!", fontSize = 13.sp, color = k.suave)
                                descansos.filter { it.dia == d }.forEach { p ->
                                    Text("☕ Parada en ${p.lugar} (km ${km(p.km)}): baño, café y estirar las piernas", fontSize = 13.sp, color = k.texto,
                                        modifier = Modifier.padding(start = 8.dp, top = 2.dp))
                                    if (p.cargar > 0) Text("⛽ Cargá acá aunque te sobre: siguen ${km(p.cargar)} km sin estaciones", fontSize = 12.sp,
                                        color = k.naranja, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 26.dp))
                                }
                            }
                        }
                        if (v.diasManejoIda == 1) Text("Se hace en un solo día de manejo.", fontSize = 12.sp, color = k.suave)
                        if (descansos.isNotEmpty()) Text("Las paradas van cada ${horasTxt(cadaHoras)} de manejo, en una estación de servicio si hay alguna cerca. Si el que maneja tiene sueño, paren antes.", fontSize = 12.sp, color = k.suave)
                    }
                    if (kmIda > 0) Tarjeta(color = if (huecos.isNotEmpty()) k.naranja.copy(alpha = 0.12f) else k.tarjeta) {
                        Text("⛽ Dónde cargar nafta", fontWeight = FontWeight.Bold, color = k.texto)
                        when {
                            huecos.isNotEmpty() -> huecos.forEach { h ->
                                Text("Llená el tanque en ${h.lugar}: después vienen ${km(h.km)} km sin estaciones de servicio.", fontSize = 13.sp, color = k.texto, fontWeight = FontWeight.SemiBold)
                            }
                            buscoEstaciones -> Text("No hay tramos de más de ${ViajeRuta.TRAMO_LARGO_KM.toInt()} km sin estaciones en el camino.", fontSize = 13.sp, color = k.verde)
                            !calculando -> Text("No pude revisar las estaciones del camino. Igual, cargá cada vez que te quede medio tanque.", fontSize = 13.sp, color = k.suave)
                        }
                        Text("Según el mapa de OpenStreetMap: puede faltar alguna estación o haber alguna cerrada.", fontSize = 11.sp, color = k.suave)
                    }
                    if (kmIda > 0) Tarjeta {
                        Text("🚗 La nafta del viaje", fontWeight = FontWeight.Bold, color = k.texto)
                        CampoNumero(kml, { kml = it }, "¿Cuántos km hace tu auto con 1 litro?", "km/l")
                        Text("Viene puesto tu Fiat Duna: 18,1 km/l.", fontSize = 12.sp, color = k.suave)
                        CampoMonto(precioLitro, { precioLitro = it }, "Precio del litro de súper")
                        avisoNafta?.let { Text(it, fontSize = 12.sp, color = k.suave) }
                        v.viaje?.takeIf { it.kmPorLitro > 0 }?.let { vj ->
                            Renglon("${litrosTxt(vj.litros)} litros", if (vj.precioLitro > 0) dinero(Math.round(vj.litros * vj.precioLitro).toDouble()) else "falta el precio")
                        }
                    }
                    if (fuera) Tarjeta {
                        Text("🛂 Para cruzar la frontera", fontWeight = FontWeight.Bold, color = k.texto)
                        listOf("Documento vigente de todos los que viajan", "Cédula del auto (y autorización si no es tuyo)",
                            "Seguro con cobertura en el otro país (Carta Verde)", "Plata del otro país o una tarjeta que funcione allá")
                            .forEach { Revisar(it) }
                        Text("Confirmá los requisitos en Migraciones antes de salir.", fontSize = 12.sp, color = k.suave)
                    }
                }
                Botonera({ paso = 1 }, "Siguiente: los gastos", true) { paso = 3 }
            }

            /* ---------------- 3) Los gastos ---------------- */
            3 -> {
                Text("Los gastos · 2 personas, ${v.diasViaje} día${if (v.diasViaje > 1) "s" else ""} de viaje", fontWeight = FontWeight.Bold, color = k.texto)
                Button(onClick = { completarConIA() }, Modifier.fillMaxWidth().height(50.dp), enabled = !estimando && destino.isNotBlank()) {
                    Text(if (estimando) "Buscando precios… (puede tardar)" else "🔎 Completar con precios de internet")
                }
                if (estimando) LinearProgressIndicator(Modifier.fillMaxWidth())
                avisoIA?.let { Text(it, fontSize = 13.sp, color = k.rojo) }
                notaIA?.let { Text(it, fontSize = 12.sp, color = k.naranja) }

                Tarjeta {
                    v.viaje?.let { vj ->
                        if (enAuto) {
                            Renglon("⛽ Nafta", dinero(Math.round(vj.litros * vj.precioLitro).toDouble()))
                            Text(if (vj.listoAuto) "${litrosTxt(vj.litros)} L × ${dinero(vj.precioLitro)} · se cambia en \"La ruta\"" else "Falta calcular la ruta o el precio del litro", fontSize = 12.sp, color = k.suave)
                            CampoMonto(peajes, { peajes = it }, "🛣️ Peajes (todos, " + (if (idaYVuelta) "ida y vuelta)" else "solo ida)"))
                        } else Renglon("✈️ Pasajes", dinero(aNumero(pasajes)))
                    }
                    if (v.nochesPaso > 0) {
                        CampoMonto(nochePaso, { nochePaso = it }, "🛏️ Dormir en el camino (por noche)")
                        Text("${v.nochesPaso} noche${if (v.nochesPaso > 1) "s" else ""} de paso = ${dinero(v.totalNochesPaso)}", fontSize = 12.sp, color = k.suave)
                    }
                    CampoMonto(aloj, { aloj = it }, "🏡 Alojamiento allá (por noche)")
                    Text("$dias noche${if (dias > 1) "s" else ""} = ${dinero(aNumero(aloj) * dias)}", fontSize = 12.sp, color = k.suave)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { verSitios = true }, Modifier.weight(1f)) { Text("Ver sitios", fontSize = 13.sp) }
                        OutlinedButton(onClick = {
                            buscandoAloj = true; avisoAloj = null; opciones = emptyList()
                            alcance.launch {
                                val r = withContext(Dispatchers.IO) { runCatching { com.miplata.kotlin.ia.Gemini.buscarAlojamientos(ctx, destino.trim(), fechaIda, v.fechaVuelta, dias, conMascota) } }
                                buscandoAloj = false
                                r.onSuccess { opciones = it }.onFailure { avisoAloj = it.message ?: "No se pudo buscar" }
                            }
                        }, Modifier.weight(1f), enabled = !buscandoAloj) { Text(if (buscandoAloj) "Buscando…" else "🤖 Las 6 más baratas", fontSize = 13.sp) }
                    }
                    if (buscandoAloj) LinearProgressIndicator(Modifier.fillMaxWidth())
                    avisoAloj?.let { Text(it, fontSize = 13.sp, color = k.rojo) }
                    opciones.forEach { o ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable(enabled = o.link.isNotEmpty()) { runCatching { abrir.openUri(o.link) } }) {
                                Text(o.nombre, fontWeight = FontWeight.SemiBold, color = k.texto, fontSize = 14.sp)
                                Text(listOf(o.tipo, o.sitio).filter { it.isNotBlank() }.joinToString(" · ") +
                                    when (o.mascotas) { true -> " · 🐶 sí"; false -> " · sin mascotas"; null -> "" } + " · " + dinero(o.precioNoche) + "/noche",
                                    fontSize = 12.sp, color = k.suave)
                            }
                            TextButton(onClick = { aloj = textoMonto(o.precioNoche); opciones = emptyList() }) { Text("Usar") }
                        }
                    }
                    CampoMonto(comida, { comida = it }, "🍽️ Comida para 2 (por día)")
                    Text("${v.diasViaje} días = ${dinero(aNumero(comida) * v.diasViaje)}", fontSize = 12.sp, color = k.suave)
                    CampoMonto(salidas, { salidas = it }, "🎡 Salidas y paseos (por día)")
                    Text("$dias días allá = ${dinero(aNumero(salidas) * dias)}", fontSize = 12.sp, color = k.suave)
                }

                otros.forEachIndexed { i, o ->
                    Tarjeta {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(o.n, { o.n = it }, Modifier.weight(1.3f), label = { Text("Gasto") }, singleLine = true)
                            CampoMonto(o.m, { o.m = it }, "Monto", Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = !o.d, onClick = { o.d = false }, label = { Text("Una vez") })
                            FilterChip(selected = o.d, onClick = { o.d = true }, label = { Text("Por día") })
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { otros.removeAt(i) }) { Text("Quitar", color = k.rojo) }
                        }
                    }
                }
                TextButton(onClick = { otros.add(Otro("", "", false)) }) { Text("+ Agregar otro gasto", fontWeight = FontWeight.SemiBold) }

                Text("Imprevistos (por las dudas)", fontWeight = FontWeight.SemiBold, color = k.texto)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 5, 10, 15, 20).forEach { p -> FilterChip(selected = imp == p, onClick = { imp = p }, label = { Text("$p%") }) }
                }
                Tarjeta(color = k.verdeClaro) { Renglon("Total del viaje", dinero(v.total)) }
                Botonera({ paso = 2 }, "Ver el resumen", true) { paso = 4 }
            }

            /* ---------------- 4) El resumen ---------------- */
            else -> {
                Column(Modifier.fillMaxWidth().background(k.verde, RoundedCornerShape(22.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${Ruta.corto(desde.ifBlank { Vacaciones.DESDE_FABRICA })} → ${Ruta.corto(destino)} · ${v.diasViaje} días", color = k.sobreVerde.copy(alpha = 0.85f), fontSize = 14.sp)
                    Text(dinero(v.total), color = k.sobreVerde, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text("${dinero(v.total / v.diasViaje)} por día de viaje, para 2", color = k.sobreVerde.copy(alpha = 0.85f), fontSize = 14.sp)
                }

                Tarjeta {
                    Text("¿CÓMO LO PAGAN?", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = k.suave)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = aparte, onClick = { aparte = true }, label = { Text("Aguinaldo / ahorro") })
                        FilterChip(selected = !aparte, onClick = { aparte = false }, label = { Text("Del sueldo del mes") })
                    }
                    val agui = Aguinaldo.desde(S.crudo); val parteV = agui.parteVacaciones
                    val cubre = if (aparte && agui.cobrado > 0 && parteV != null) minOf(agui.quedaDe(parteV), v.total).coerceAtLeast(0.0) else 0.0
                    if (cubre > 0) Renglon("Lo cubre el aguinaldo (\"$parteV\")", dinero(cubre))
                    val falta = v.total - cubre
                    val meses = v.mesesHasta(hoy)
                    when {
                        falta <= 0.5 -> Text("✅ Con el aguinaldo les alcanza para todo el viaje.", fontWeight = FontWeight.SemiBold, color = k.verde)
                        meses != null -> Column(Modifier.fillMaxWidth().background(k.naranja.copy(alpha = 0.12f), RoundedCornerShape(14.dp)).padding(12.dp)) {
                            Text("Les falta ${dinero(falta)}", fontWeight = FontWeight.Bold, color = k.texto)
                            Text("Juntando ${dinero(Math.ceil(falta / meses))} por mes llegan para el ${Fechas.diaYMes(fechaIda)} ($meses mes${if (meses > 1) "es" else ""}).", fontSize = 13.sp, color = k.texto)
                        }
                        else -> Text(if (fechaIda.isBlank()) "Poné la fecha de salida en el paso 1 y te digo cuánto juntar por mes." else "Les falta ${dinero(falta)}.",
                            fontSize = 13.sp, color = k.suave)
                    }
                    Text(if (aparte) "Al cargarlo entra junto con esa plata aparte: tu límite de cada día no cambia."
                         else "Al cargarlo se reparte en los días que quedan: tu límite de cada día baja ≈ ${dinero(v.total / diasQueQuedan(S))}.",
                        fontSize = 12.sp, color = if (aparte) k.verde else k.naranja)
                }

                Tarjeta {
                    Text("EN QUÉ SE VA LA PLATA", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = k.suave)
                    val viajeT = v.rubros.filter { it.viaje != null }.sumOf { v.totalRubro(it) }
                    val alojT = v.rubros.filter { it.n == ALOJ }.sumOf { v.totalRubro(it) } + v.totalNochesPaso
                    val comT = v.rubros.filter { it.n == COMIDA || it.n == SALIDAS }.sumOf { v.totalRubro(it) }
                    val otrosT = v.subtotal - viajeT - alojT - comT
                    fun pct(x: Double) = if (v.total > 0) " (${Math.round(x * 100 / v.total)}%)" else ""
                    Renglon(if (enAuto) "Nafta y peajes" else "Pasajes", dinero(viajeT) + pct(viajeT))
                    Renglon("Alojamiento", dinero(alojT) + pct(alojT))
                    Renglon("Comida y salidas", dinero(comT) + pct(comT))
                    if (otrosT > 0.5) Renglon("Otros", dinero(otrosT) + pct(otrosT))
                    if (v.montoImprevistos > 0) Renglon("Imprevistos ($imp%)", dinero(v.montoImprevistos) + pct(v.montoImprevistos))
                }

                if (yaCargada) Text("Ya hay unas vacaciones cargadas en este período. Si querés cambiarlas, editá el gasto en \"Pagar al cobrar\".",
                    fontSize = 13.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
                Button(onClick = { alGuardar(v) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Guardar el viaje") }
                OutlinedButton(onClick = { alCargar(v) }, Modifier.fillMaxWidth().height(50.dp), enabled = v.total > 0 && !yaCargada) {
                    Text("Cargar como gasto importante de este período")
                }
                Text("Cargalo cuando arranque el período de las vacaciones. Mientras tanto, guardá el viaje.", fontSize = 12.sp, color = k.suave)
                TextButton(onClick = { paso = 3 }) { Text("← Volver a los gastos") }
            }
        }
    }
}

/** Las rayitas de arriba: en qué paso estás (tocás una para ir). */
@Composable
private fun Pasos(actual: Int, nombres: List<String>, alTocar: (Int) -> Unit) {
    val k = LocalColores.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            nombres.indices.forEach { i ->
                Box(Modifier.weight(1f).height(5.dp).background(if (i < actual) k.verde else k.linea, RoundedCornerShape(3.dp)).clickable { alTocar(i + 1) })
            }
        }
        Text("Paso $actual de ${nombres.size} · ${nombres[actual - 1]}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = k.suave)
    }
}

/** Atrás / Siguiente. */
@Composable
private fun Botonera(alVolver: (() -> Unit)?, texto: String, habilitado: Boolean, alSeguir: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (alVolver != null) OutlinedButton(onClick = alVolver, Modifier.height(52.dp)) { Text("Atrás") }
        Button(onClick = alSeguir, Modifier.weight(1f).height(52.dp), enabled = habilitado) { Text(texto, fontWeight = FontWeight.SemiBold) }
    }
}

/** Un numerito con su etiqueta (km, días). */
@Composable
private fun Dato(etiqueta: String, valor: String, modifier: Modifier = Modifier, resaltado: Boolean = false) {
    val k = LocalColores.current
    Column(modifier.background(if (resaltado) k.verdeClaro else k.fondo, RoundedCornerShape(12.dp)).padding(10.dp)) {
        Text(etiqueta, fontSize = 11.sp, color = k.suave, maxLines = 1)
        Text(valor, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = k.texto, maxLines = 1)
    }
}

/** Un renglón para tildar (no se guarda: es un recordatorio). */
@Composable
private fun Revisar(texto: String) {
    var listo by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { listo = !listo }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(listo, { listo = it })
        Text(texto, fontSize = 14.sp, color = LocalColores.current.texto)
    }
}

/** "Salís desde": escribir, elegir de la lista o usar la ubicación del teléfono. */
@Composable
private fun SalidaDesde(desde: String, lugarDesde: Ruta.Lugar?, alCambiar: (String, Ruta.Lugar?) -> Unit) {
    val k = LocalColores.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val alcance = rememberCoroutineScope()
    var ubicando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    fun usarUbicacion() {
        ubicando = true; aviso = null
        alcance.launch {
            val pos = ubicacionDelTelefono(ctx)
            if (pos == null) { ubicando = false; aviso = "No pude saber dónde estás. Prendé la ubicación del teléfono y probá de nuevo, o escribí el lugar."; return@launch }
            val l = withContext(Dispatchers.IO) { Ruta.dondeEstoy(pos.first, pos.second) }
            ubicando = false; alCambiar(l.nombre, l)
        }
    }
    val pedirPermiso = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) usarUbicacion() else aviso = "Sin permiso de ubicación no puedo saber de dónde salís. Podés escribirlo."
    }
    CampoLugar(desde, lugarDesde, "Salen desde", null, cerca = null,
        alEscribir = { alCambiar(it, null) }, alElegir = { alCambiar(it.nombre, it) })
    OutlinedButton(onClick = {
        val tiene = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (tiene) usarUbicacion() else pedirPermiso.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION))
    }, Modifier.fillMaxWidth(), enabled = !ubicando) { Text(if (ubicando) "Buscando dónde estás…" else "📍 Salgo desde donde estoy ahora") }
    aviso?.let { Text(it, fontSize = 12.sp, color = k.rojo) }
}

/** Días que quedan del período, contando hoy (para mostrar cuánto bajaría el día). */
private fun diasQueQuedan(S: Estado): Int {
    val hoy = Fechas.hoy()
    val fin = Fechas.dia(S.end)
    val desde = maxOf(Fechas.dia(hoy), Fechas.dia(S.start))
    return (fin - desde).toInt().coerceAtLeast(1)
}

/** "31 h" o "5 h 30 min". */
private fun horasTxt(h: Double): String {
    val min = Math.round(h * 60)
    val hh = min / 60; val mm = min % 60
    return if (hh >= 10 || mm == 0L) "$hh h" else "$hh h $mm min"
}

@Composable
private fun CampoNumero(valor: String, alCambiar: (String) -> Unit, etiqueta: String, sufijo: String) =
    OutlinedTextField(valor, { alCambiar(it.filter { c -> c.isDigit() || c == ',' || c == '.' }) }, Modifier.fillMaxWidth(),
        label = { Text(etiqueta) }, suffix = { Text(sufijo) }, singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))

private fun km(n: Double) = if (n % 1.0 == 0.0) "%,d".format(n.toLong()).replace(',', '.') else "%.1f".format(n)
private fun litrosTxt(n: Double) = "%.1f".format(n).replace('.', ',')

/** Para "km por litro": acepta 12,5 o 12.5 como decimal (no como miles). */
fun aDecimal(t: String): Double {
    val c = t.replace(',', '.').filter { it.isDigit() || it == '.' }
    val i = c.lastIndexOf('.')
    val limpio = if (i < 0) c else c.substring(0, i).replace(".", "") + "." + c.substring(i + 1)
    return limpio.toDoubleOrNull() ?: 0.0
}

/** Campo de lugar con sugerencias: vas escribiendo y aparecen los lugares posibles; tocás uno y queda elegido (✓). */
@Composable
private fun CampoLugar(texto: String, elegido: Ruta.Lugar?, etiqueta: String, ayuda: String?, cerca: Pair<Double, Double>?,
                       alEscribir: (String) -> Unit, alElegir: (Ruta.Lugar) -> Unit) {
    val k = LocalColores.current
    var lista by remember { mutableStateOf<List<Ruta.Lugar>>(emptyList()) }
    var escribiendo by remember { mutableStateOf(false) }
    LaunchedEffect(texto, escribiendo) {
        if (!escribiendo || elegido != null || texto.trim().length < 3 || Ruta.esLinkOCoordenadas(texto)) { lista = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(450)   // espera a que dejes de escribir
        lista = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Ruta.sugerencias(texto, cerca) }.getOrDefault(emptyList()) }
    }
    Column {
        OutlinedTextField(texto, { escribiendo = true; alEscribir(it) }, Modifier.fillMaxWidth(), label = { Text(etiqueta) },
            placeholder = if (ayuda != null) ({ Text(ayuda) }) else null, singleLine = true,
            trailingIcon = if (elegido != null) ({ Text("✓", color = k.verde, fontWeight = FontWeight.Bold, fontSize = 18.sp) }) else null)
        val esLink = elegido == null && Ruta.esLinkOCoordenadas(texto)
        if (esLink) {
            var buscando by remember(texto) { mutableStateOf(false) }
            var error by remember(texto) { mutableStateOf<String?>(null) }
            val alcance = rememberCoroutineScope()
            Button(onClick = {
                buscando = true; error = null
                alcance.launch {
                    val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Ruta.lugarDeLink(texto) } }
                    buscando = false
                    r.onSuccess { escribiendo = false; lista = emptyList(); alElegir(it) }.onFailure { error = it.message }
                }
            }, Modifier.fillMaxWidth(), enabled = !buscando) { Text(if (buscando) "Buscando el lugar…" else "📍 Usar este lugar de Google Maps") }
            error?.let { Text(it, fontSize = 12.sp, color = k.rojo) }
        }
        if (lista.isNotEmpty() && !esLink) Surface(color = k.tarjeta, tonalElevation = 3.dp, shadowElevation = 3.dp, shape = MaterialTheme.shapes.medium) {
            Column {
                lista.forEach { l ->
                    Text("📍 " + l.nombre, Modifier.fillMaxWidth().clickable { escribiendo = false; lista = emptyList(); alElegir(l) }
                        .padding(horizontal = 14.dp, vertical = 12.dp), color = k.texto)
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Dónde está el teléfono (lat, lon), sin Google Play Services. null = no se pudo. */
@android.annotation.SuppressLint("MissingPermission")
private suspend fun ubicacionDelTelefono(ctx: android.content.Context): Pair<Double, Double>? = runCatching {
    val lm = ctx.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
    val proveedores = listOf(android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.GPS_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    if (android.os.Build.VERSION.SDK_INT >= 30) for (p in proveedores) {
        val l = kotlinx.coroutines.withTimeoutOrNull(15_000) {
            kotlinx.coroutines.suspendCancellableCoroutine<android.location.Location?> { c ->
                lm.getCurrentLocation(p, null, ctx.mainExecutor) { c.resumeWith(Result.success(it)) }
            }
        }
        if (l != null) return@runCatching l.latitude to l.longitude
    }
    (proveedores + android.location.LocationManager.PASSIVE_PROVIDER).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }?.let { it.latitude to it.longitude }
}.getOrNull()
