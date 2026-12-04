package com.miplata.kotlin.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.miplata.kotlin.nucleo.Aguinaldo
import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Rubro
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.Viaje

/* 🏖️ Vacaciones: una "app chiquita" dentro de Mi plata. Simulás tranquilo y no toca tus números
   hasta que tocás "Cargar". Entra como un solo gasto importante del período. */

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
            v.total > 0 -> "Simulación: ${v.dias} días · ${dinero(v.total)}"
            else -> "Simulá cuánto vas a gastar antes de irte"
        }, fontSize = 14.sp, color = if (vacacionesCargadas(S)) k.verde else k.suave, fontWeight = FontWeight.SemiBold)
    }
}

/** La ventanita emergente con el simulador. */
@Composable
fun HojaVacaciones(S: Estado, alCerrar: () -> Unit, alGuardar: (Vacaciones) -> Unit, alCargar: (Vacaciones) -> Unit) {
    val k = LocalColores.current
    val guardada = remember { Vacaciones.desde(S.crudo) }
    var dias by remember { mutableIntStateOf(guardada.dias) }
    var imp by remember { mutableIntStateOf(guardada.imprevistos) }
    var aparte by remember { mutableStateOf(guardada.aparte) }
    var destino by remember { mutableStateOf(guardada.destino) }
    var desde by remember { mutableStateOf(guardada.desde) }
    var presu by remember { mutableStateOf(textoMonto(guardada.presupuesto)) }
    var lugarDestino by remember { mutableStateOf(guardada.lugarDestino) }   // elegido de la lista: se usan sus coordenadas
    var lugarDesde by remember { mutableStateOf(guardada.lugarDesde) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val alcance = rememberCoroutineScope()
    var ubicando by remember { mutableStateOf(false) }
    var avisoUbicacion by remember { mutableStateOf<String?>(null) }
    fun usarUbicacion() {
        ubicando = true; avisoUbicacion = null
        alcance.launch {
            val pos = ubicacionDelTelefono(ctx)
            if (pos == null) { ubicando = false; avisoUbicacion = "No pude saber dónde estás. Prendé la ubicación del teléfono y probá de nuevo, o escribí el lugar."; return@launch }
            val l = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Ruta.dondeEstoy(pos.first, pos.second) }
            ubicando = false; desde = l.nombre; lugarDesde = l
        }
    }
    val pedirPermiso = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) usarUbicacion() else avisoUbicacion = "Sin permiso de ubicación no puedo saber de dónde salís. Podés escribirlo."
    }
    var fechaIda by remember { mutableStateOf(guardada.fechaIda) }
    var conMascota by remember { mutableStateOf(guardada.conMascota) }
    var verSitios by remember { mutableStateOf(false) }
    var buscandoAloj by remember { mutableStateOf(false) }
    var opciones by remember { mutableStateOf<List<com.miplata.kotlin.nucleo.OpcionAlojamiento>>(emptyList()) }
    var avisoAloj by remember { mutableStateOf<String?>(null) }
    var estimando by remember { mutableStateOf(false) }
    var estimacion by remember { mutableStateOf<com.miplata.kotlin.nucleo.EstimacionViaje?>(null) }
    var avisoIA by remember { mutableStateOf<String?>(null) }
    val abrir = androidx.compose.ui.platform.LocalUriHandler.current
    val nombres = remember { mutableStateListOf(*guardada.rubros.map { it.n }.toTypedArray()) }
    val montos = remember { mutableStateListOf(*guardada.rubros.map { textoMonto(it.monto) }.toTypedArray()) }
    val porDia = remember { mutableStateListOf(*guardada.rubros.map { it.porDia }.toTypedArray()) }
    val viajes = remember { mutableStateListOf(*guardada.rubros.map { it.viaje }.toTypedArray()) }
    var calculando by remember { mutableStateOf<Int?>(null) }      // la calculadora de nafta abierta (índice del rubro)
    val yaCargada = vacacionesCargadas(S)

    fun armar() = Vacaciones(dias, nombres.indices.map { Rubro(nombres[it].trim(), aNumero(montos[it]), porDia[it], viajes[it]) }
        .filter { it.n.isNotBlank() || it.monto > 0 }, imp, aparte, destino.trim(), desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, aNumero(presu),
        lugarDestino?.lat ?: 0.0, lugarDestino?.lon ?: 0.0, lugarDesde?.lat ?: 0.0, lugarDesde?.lon ?: 0.0, fechaIda, conMascota)
    val v = armar()

    /** Pone en la simulación los números que estimó la IA (todo se puede cambiar a mano después). */
    fun usarEstimacion(e: com.miplata.kotlin.nucleo.EstimacionViaje) {
        fun poner(empieza: String, monto: Double, nombreNuevo: String) {
            if (monto <= 0) return
            val i = nombres.indices.firstOrNull { viajes[it] == null && nombres[it].trim().startsWith(empieza, ignoreCase = true) }
            if (i != null) { montos[i] = textoMonto(monto); porDia[i] = true }
            else { nombres.add(nombreNuevo); montos.add(textoMonto(monto)); porDia.add(true); viajes.add(null) }
        }
        poner("Alojamiento", e.alojamientoNoche, "Alojamiento (por noche)")
        poner("Comida", e.comidaDia, "Comida (por día)")
        poner("Salidas", e.salidasDia, "Salidas y paseos (por día)")
        val iv = viajes.indexOfFirst { it != null }
        if (iv >= 0) viajes[iv]?.let { vj ->
            viajes[iv] = vj.copy(peajes = if (e.peajesIda > 0) e.peajesIda * (if (vj.idaYVuelta) 2 else 1) else vj.peajes,
                precioLitro = if (vj.precioLitro <= 0 && e.naftaSuper > 0) e.naftaSuper else vj.precioLitro,
                kmPorLitro = if (vj.kmPorLitro <= 0) Viaje.KML_DUNA else vj.kmPorLitro)
        }
    }

    calculando?.let { i ->
        val vj = viajes.getOrNull(i)
        if (vj == null) LaunchedEffect(i) { calculando = null }
        else CalculadoraNafta(vj, destino.trim(), desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, lugarDesde, lugarDestino, alCerrar = { calculando = null }) { nuevo -> viajes[i] = nuevo; calculando = null }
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
        Subtitulo("Simulá antes de gastar. Nada de esto toca tus números hasta que tocás \"Cargar\".")

        Tarjeta {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("¿Cuántos días?", fontSize = 13.sp, color = k.suave)
                    Text("$dias día${if (dias > 1) "s" else ""}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = k.texto)
                }
                OutlinedButton(onClick = { if (dias > 1) dias-- }, Modifier.size(52.dp), contentPadding = PaddingValues(0.dp)) { Text("−", fontSize = 22.sp) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { if (dias < 60) dias++ }, Modifier.size(52.dp), contentPadding = PaddingValues(0.dp)) { Text("+", fontSize = 22.sp) }
            }
        }

        /* 📍 A dónde vas: con esto la app mide los km y te deja buscar alojamiento */
        Tarjeta {
            CampoLugar(destino, lugarDestino, "📍 ¿A dónde vas?", "Escribí y elegí de la lista", cerca = lugarDesde?.let { it.lat to it.lon },
                alEscribir = { destino = it; lugarDestino = null }, alElegir = { destino = it.nombre; lugarDestino = it })
            CampoLugar(desde, lugarDesde, "Salís desde", null, cerca = null,
                alEscribir = { desde = it; lugarDesde = null }, alElegir = { desde = it.nombre; lugarDesde = it })
            OutlinedButton(onClick = {
                val tiene = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                if (tiene) usarUbicacion() else pedirPermiso.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION))
            }, Modifier.fillMaxWidth(), enabled = !ubicando) { Text(if (ubicando) "Buscando dónde estás…" else "📍 Salgo desde donde estoy ahora") }
            avisoUbicacion?.let { Text(it, fontSize = 12.sp, color = k.rojo) }
        }

        /* 🏡 Alojamiento: cabaña o depto, del más barato, con mascota */
        Tarjeta {
            Text("🏡 Buscar alojamiento", fontWeight = FontWeight.Bold, color = k.texto)
            CampoFecha("¿Qué día salís?", fechaIda, { fechaIda = it })
            if (v.fechaVuelta.isNotEmpty()) Text("Volvés el ${Fechas.diaYMes(v.fechaVuelta)} (${v.dias} noches)", fontSize = 12.sp, color = k.suave)
            else Text("Con la fecha, los sitios te muestran precios de verdad.", fontSize = 12.sp, color = k.suave)
            Interruptor("🐶 Viajamos con mascota", conMascota, { conMascota = it }, "Solo lugares que acepten mascotas")
            Button(onClick = { verSitios = true }, Modifier.fillMaxWidth(), enabled = destino.isNotBlank()) { Text("🔎 Buscar el más barato en todos los sitios") }
            OutlinedButton(onClick = {
                buscandoAloj = true; avisoAloj = null; opciones = emptyList()
                alcance.launch {
                    val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { com.miplata.kotlin.ia.Gemini.buscarAlojamientos(ctx, destino.trim(), fechaIda, v.fechaVuelta, dias, conMascota) } }
                    buscandoAloj = false
                    r.onSuccess { opciones = it }.onFailure { avisoAloj = it.message ?: "No se pudo buscar" }
                }
            }, Modifier.fillMaxWidth(), enabled = destino.isNotBlank() && !buscandoAloj) {
                Text(if (buscandoAloj) "La IA está buscando… (puede tardar)" else "🤖 Que la IA busque las 6 más baratas")
            }
            if (buscandoAloj) LinearProgressIndicator(Modifier.fillMaxWidth())
            avisoAloj?.let { Text(it, fontSize = 13.sp, color = k.rojo) }
            if (opciones.isNotEmpty()) {
                Text("De la más barata a la más cara (precios aproximados: confirmalos en el sitio)", fontSize = 12.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
                opciones.forEach { o ->
                    Tarjeta(color = k.verdeClaro) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(o.nombre, fontWeight = FontWeight.SemiBold, color = k.texto)
                                Text(listOf(o.tipo, o.sitio).filter { it.isNotBlank() }.joinToString(" · ") +
                                    when (o.mascotas) { true -> " · 🐶 acepta mascotas"; false -> " · sin mascotas"; null -> "" }, fontSize = 12.sp, color = k.suave)
                            }
                            Text(dinero(o.precioNoche) + "/noche", fontWeight = FontWeight.Bold, color = k.texto)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (o.link.isNotEmpty()) OutlinedButton(onClick = { runCatching { abrir.openUri(o.link) } }) { Text("Ver") }
                            Button(onClick = {
                                val i = nombres.indices.firstOrNull { viajes[it] == null && nombres[it].trim().startsWith("Alojamiento", true) }
                                if (i != null) { montos[i] = textoMonto(o.precioNoche); porDia[i] = true }
                                else { nombres.add("Alojamiento (por noche)"); montos.add(textoMonto(o.precioNoche)); porDia.add(true); viajes.add(null) }
                            }) { Text("Usar este precio") }
                        }
                    }
                }
            }
        }

        /* 🤖 La IA busca en internet cuánto se gasta (normal, sin lujos) para 2 personas */
        Tarjeta {
            Text("🤖 ¿Cuánto se gasta allá?", fontWeight = FontWeight.Bold, color = k.texto)
            Text("La IA busca precios actuales en internet y estima comida, salidas, alojamiento, peajes y nafta para 2 personas, gastando normal (sin lujos).",
                fontSize = 12.sp, color = k.suave)
            Button(onClick = {
                estimando = true; avisoIA = null; estimacion = null
                val kmIda = viajes.firstOrNull { it != null }?.kmIda ?: 0.0
                alcance.launch {
                    val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { com.miplata.kotlin.ia.Gemini.estimarViaje(ctx, desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, destino.trim(), dias, kmIda) } }
                    estimando = false
                    r.onSuccess { estimacion = it }.onFailure { avisoIA = it.message ?: "No se pudo estimar" }
                }
            }, Modifier.fillMaxWidth(), enabled = destino.isNotBlank() && !estimando) {
                Text(if (estimando) "Buscando precios… (puede tardar)" else "🤖 Estimar con IA")
            }
            if (estimando) LinearProgressIndicator(Modifier.fillMaxWidth())
            avisoIA?.let { Text(it, fontSize = 13.sp, color = k.rojo) }
            estimacion?.let { e ->
                Tarjeta(color = k.verdeClaro) {
                    if (e.comidaDia > 0) Renglon("🍽️ Comida (2 personas, por día)", dinero(e.comidaDia))
                    if (e.salidasDia > 0) Renglon("🎡 Salidas y paseos (por día)", dinero(e.salidasDia))
                    if (e.alojamientoNoche > 0) Renglon("🏨 Alojamiento (por noche)", dinero(e.alojamientoNoche))
                    if (e.peajesIda > 0) Renglon("🛣️ Peajes (solo ida)", dinero(e.peajesIda))
                    if (e.naftaSuper > 0) Renglon("⛽ Súper en la zona (litro)", dinero(e.naftaSuper))
                    if (e.explicacion.isNotBlank()) Text(e.explicacion, fontSize = 12.sp, color = k.suave)
                    if (com.miplata.kotlin.ia.Gemini.SIN_BUSQUEDA in e.fuentes) Text("⚠️ Hoy se agotaron las búsquedas gratis: estos números los estimó la IA sin buscar en internet. Tomalos como referencia.",
                        fontSize = 12.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
                    else if (e.fuentes.isNotEmpty()) Text("Fuentes: " + e.fuentes.joinToString(", "), fontSize = 11.sp, color = k.suave)
                    Text("Es un estimado: revisalo antes de cargar.", fontSize = 12.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
                }
                Button(onClick = { usarEstimacion(e); estimacion = null }, Modifier.fillMaxWidth()) { Text("Usar estos valores") }
            }
        }

        nombres.indices.forEach { i ->
            val vj = viajes[i]
            val r = Rubro(nombres[i], aNumero(montos[i]), porDia[i], vj)
            fun quitar() { nombres.removeAt(i); montos.removeAt(i); porDia.removeAt(i); viajes.removeAt(i) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (vj == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(nombres[i], { nombres[i] = it }, Modifier.weight(1.3f), label = { Text("Gasto") }, singleLine = true)
                        CampoMonto(montos[i], { montos[i] = it }, "Monto", Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = !porDia[i], onClick = { porDia[i] = false }, label = { Text("Una vez") })
                        FilterChip(selected = porDia[i], onClick = { porDia[i] = true }, label = { Text("Por día") })
                        Spacer(Modifier.weight(1f))
                        Text(dinero(v.totalRubro(r)), fontWeight = FontWeight.Bold, color = k.texto)
                        TextButton(onClick = { quitar() }) { Text("Quitar", color = k.rojo) }
                    }
                } else {
                    /* El viaje: ¿en auto o en avión? */
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Viaje", fontWeight = FontWeight.Bold, color = k.texto, fontSize = 16.sp)
                        Spacer(Modifier.width(4.dp))
                        FilterChip(selected = vj.medio == Viaje.AUTO, onClick = { viajes[i] = vj.copy(medio = Viaje.AUTO) }, label = { Text("🚗 Auto") })
                        FilterChip(selected = vj.medio == Viaje.AVION, onClick = { viajes[i] = vj.copy(medio = Viaje.AVION) }, label = { Text("✈️ Avión") })
                    }
                    if (vj.medio == Viaje.AVION) {
                        CampoMonto(montos[i], { montos[i] = it }, "Pasajes de avión (todos, ida y vuelta)")
                    } else {
                        OutlinedButton(onClick = { calculando = i }, Modifier.fillMaxWidth()) { Text(if (vj.listoAuto) "⛽ Cambiar la cuenta de nafta" else "⛽ Calcular la nafta") }
                        if (vj.listoAuto) Text("${km(vj.km)} km · ${litrosTxt(vj.litros)} litros" + (if (vj.peajes > 0) " · peajes ${dinero(vj.peajes)}" else ""),
                            fontSize = 13.sp, color = k.suave)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        Text(dinero(v.totalRubro(r)), fontWeight = FontWeight.Bold, color = k.texto)
                        TextButton(onClick = { quitar() }) { Text("Quitar", color = k.rojo) }
                    }
                }
            }
        }
        if (viajes.none { it != null }) TextButton(onClick = { nombres.add(0, "Viaje"); montos.add(0, ""); porDia.add(0, false); viajes.add(0, Viaje()) }) {
            Text("+ Agregar el viaje (auto o avión)", fontWeight = FontWeight.SemiBold) }
        TextButton(onClick = { nombres.add(""); montos.add(""); porDia.add(false); viajes.add(null) }) { Text("+ Agregar otro gasto", fontWeight = FontWeight.SemiBold) }

        Text("Imprevistos (por las dudas)", fontWeight = FontWeight.SemiBold, color = k.texto)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 5, 10, 15, 20).forEach { p -> FilterChip(selected = imp == p, onClick = { imp = p }, label = { Text("$p%") }) }
        }

        CampoMonto(presu, { presu = it }, "💰 Tu presupuesto para las vacaciones (opcional)")

        Tarjeta(color = k.verdeClaro) {
            Renglon("Total de las vacaciones", dinero(v.total))
            if (v.montoImprevistos > 0) Text("Incluye ${dinero(v.montoImprevistos)} de imprevistos", fontSize = 12.sp, color = k.suave)
            v.sobraDelPresupuesto?.let { s ->
                Text(if (s >= 0) "✅ Entra en tu presupuesto: te sobran ${dinero(s)}" else "⚠️ Te pasás del presupuesto por ${dinero(-s)}",
                    fontWeight = FontWeight.SemiBold, color = if (s >= 0) k.verde else k.rojo)
            }
            v.maximoPorNoche?.let { m ->
                Text("🏨 Para no pasarte, el alojamiento puede costar hasta ${dinero(m)} por noche", fontSize = 13.sp, color = k.texto)
            }
            v.nochesQueAlcanzan?.let { n ->
                val a = v.alojamiento!!
                Text("A ${dinero(a.monto)} la noche te alcanza para $n noche${if (n == 1) "" else "s"}" +
                    if (n < v.dias) " (querés ${v.dias})" else "", fontSize = 13.sp, color = if (n < v.dias) k.rojo else k.suave)
            }
        }

        Text("¿Con qué lo pagás?", fontWeight = FontWeight.SemiBold, color = k.texto)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = aparte, onClick = { aparte = true }, label = { Text("Aguinaldo / ahorro") })
            FilterChip(selected = !aparte, onClick = { aparte = false }, label = { Text("Del sueldo del mes") })
        }
        val agui = Aguinaldo.desde(S.crudo); val parteV = agui.parteVacaciones
        if (aparte && agui.cobrado > 0 && parteV != null) {
            val queda = agui.quedaDe(parteV)
            Text("En tu aguinaldo, la parte \"$parteV\" tiene ${dinero(queda)}" + if (v.total > queda) " · te faltan ${dinero(v.total - queda)}" else " · te sobran ${dinero(queda - v.total)}",
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (v.total > queda) k.rojo else k.verde)
        }
        Text(if (aparte) "Entra como gasto importante junto con esa plata aparte: tu límite de cada día no cambia."
             else "Entra como gasto importante y se reparte en los días que quedan: tu límite de cada día baja ≈ ${dinero(v.total / diasQueQuedan(S))}.",
            fontSize = 13.sp, color = if (aparte) k.verde else k.naranja)

        if (yaCargada) Text("Ya hay unas vacaciones cargadas en este período. Si querés cambiarlas, editá el gasto en \"Pagar al cobrar\".",
            fontSize = 13.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
        Button(onClick = { alCargar(v) }, Modifier.fillMaxWidth().height(52.dp), enabled = v.total > 0 && !yaCargada) {
            Text("Cargar como gasto importante de este período")
        }
        Text("Cargalo cuando arranque el período de las vacaciones. Mientras tanto, guardá la simulación.", fontSize = 12.sp, color = k.suave)
        OutlinedButton(onClick = { alGuardar(v) }, Modifier.fillMaxWidth()) { Text("Guardar la simulación") }
    }
}

/** Días que quedan del período, contando hoy (para mostrar cuánto bajaría el día). */
private fun diasQueQuedan(S: Estado): Int {
    val hoy = com.miplata.kotlin.nucleo.Fechas.hoy()
    val fin = com.miplata.kotlin.nucleo.Fechas.dia(S.end)
    val desde = maxOf(com.miplata.kotlin.nucleo.Fechas.dia(hoy), com.miplata.kotlin.nucleo.Fechas.dia(S.start))
    return (fin - desde).toInt().coerceAtLeast(1)
}

/** ⛽ La mini ventana: cuánto sale ir en auto (nafta + peajes). */
@Composable
private fun CalculadoraNafta(inicial: Viaje, destino: String, desde: String, lugarDesde: Ruta.Lugar?, lugarDestino: Ruta.Lugar?, alCerrar: () -> Unit, alUsar: (Viaje) -> Unit) {
    val k = LocalColores.current
    var kmIda by remember { mutableStateOf(textoMonto(inicial.kmIda)) }
    var idaYVuelta by remember { mutableStateOf(inicial.idaYVuelta) }
    var kml by remember { mutableStateOf(textoMonto(if (inicial.kmPorLitro > 0) inicial.kmPorLitro else Viaje.KML_DUNA).replace('.', ',')) }
    var buscando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<Pair<String, Boolean>?>(null) }   // texto y si salió bien
    var buscandoPrecio by remember { mutableStateOf(false) }
    var avisoPrecio by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var precioViejo by remember { mutableStateOf<com.miplata.kotlin.nucleo.NaftaRuta.Resultado?>(null) }   // dato viejo: se usa solo si tocás "Usar igual"
    var precio by remember { mutableStateOf(textoMonto(inicial.precioLitro)) }
    val alcance = rememberCoroutineScope()
    fun medir() {
        buscando = true; aviso = null; avisoPrecio = null; precioViejo = null
        alcance.launch {
            val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Ruta.calcular(desde, destino, lugarDesde, lugarDestino) } }
            buscando = false
            r.onSuccess { kmIda = textoMonto(it.kmIda); aviso = "${Ruta.corto(it.desde.nombre)} → ${Ruta.corto(it.hasta.nombre)}: ${km(it.kmIda)} km por ruta (ida)" to true }
             .onFailure { aviso = (it.message ?: "No se pudo calcular") + ". Podés poner los km a mano." to false }
            val ruta = r.getOrNull()?.puntos.orEmpty()
            if (ruta.isEmpty()) return@launch
            /* ⛽ y ahora, cuánto sale la súper en ese camino */
            buscandoPrecio = true
            val p = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.miplata.kotlin.nucleo.NaftaRuta.buscar(ruta) } }
            buscandoPrecio = false
            p.onSuccess { x ->
                val fecha = if (x.fechaMasNueva.length == 10) x.fechaMasNueva.substring(8) + "/" + x.fechaMasNueva.substring(5, 7) + "/" + x.fechaMasNueva.substring(0, 4) else "sin fecha"
                if (!x.viejo) {
                    precio = textoMonto(x.promedio)
                    avisoPrecio = "⛽ Súper en tu ruta: ${dinero(x.promedio)} el litro (promedio de ${x.estaciones} estaciones, de ${dinero(x.minimo)} a ${dinero(x.maximo)}; dato más nuevo del $fecha)" to true
                } else {
                    precioViejo = x
                    avisoPrecio = "⚠️ Encontré la súper a ${dinero(x.promedio)} en ${x.estaciones} estaciones, pero el dato más nuevo es del $fecha (hace ${x.diasDelDato} días): puede estar atrasado. Mejor cargá el precio a mano." to false
                }
            }.onFailure { avisoPrecio = "⛽ " + (it.message ?: "No pude buscar el precio") + ". Cargá el precio del litro a mano." to false }
        }
    }
    var peajes by remember { mutableStateOf(textoMonto(inicial.peajes)) }
    val vj = Viaje(Viaje.AUTO, aNumero(kmIda), aDecimal(kml), aNumero(precio), idaYVuelta, aNumero(peajes))
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("⛽ Calculadora de nafta", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (destino.isNotBlank()) {
                    Button(onClick = { medir() }, Modifier.fillMaxWidth(), enabled = !buscando) {
                        Text(when { buscando -> "Buscando la ruta…"; buscandoPrecio -> "Buscando el precio de la súper…"
                            else -> "📍 Calcular km y precio de la súper hasta $destino" })
                    }
                    if (buscando || buscandoPrecio) LinearProgressIndicator(Modifier.fillMaxWidth())
                    aviso?.let { (t, ok) -> Text(t, fontSize = 13.sp, color = if (ok) k.verde else k.rojo, fontWeight = FontWeight.SemiBold) }
                    if (aviso?.second == true) Text("Fijate que el lugar sea el correcto.", fontSize = 12.sp, color = k.suave)
                    if (buscandoPrecio) Text("Revisando las estaciones de servicio del camino (base oficial de la Secretaría de Energía). Puede tardar un poco…", fontSize = 12.sp, color = k.suave)
                    avisoPrecio?.let { (t, ok) -> Text(t, fontSize = 13.sp, color = if (ok) k.verde else k.naranja, fontWeight = FontWeight.SemiBold) }
                    precioViejo?.let { x -> TextButton(onClick = { precio = textoMonto(x.promedio); precioViejo = null }) { Text("Usar igual ${dinero(x.promedio)}") } }
                } else Text("Tip: si escribís el destino en \"¿A dónde vas?\", la app calcula los km sola.", fontSize = 12.sp, color = k.suave)
                CampoNumero(kmIda, { kmIda = it }, "¿Cuántos km hay hasta el destino?", "km")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Contar ida y vuelta", Modifier.weight(1f), color = k.texto)
                    Switch(idaYVuelta, { idaYVuelta = it })
                }
                CampoNumero(kml, { kml = it }, "¿Cuántos km hace tu auto con 1 litro?", "km/l")
                Text("Viene puesto tu Fiat Duna: 18,1 km/l (≈ 5,5 litros cada 100 km)", fontSize = 12.sp, color = k.suave)
                CampoMonto(precio, { precio = it }, "Precio del litro de nafta")
                CampoMonto(peajes, { peajes = it }, "Peajes (si hay, todos juntos)")
                if (vj.listoAuto) Tarjeta(color = k.verdeClaro) {
                    Text("${km(vj.km)} km ÷ ${textoMonto(vj.kmPorLitro)} km/l = ${litrosTxt(vj.litros)} litros", fontSize = 13.sp, color = k.texto)
                    Renglon("El viaje te sale", dinero(vj.costoAuto))
                } else Text("Completá los km, cuánto rinde y el precio del litro.", fontSize = 13.sp, color = k.suave)
            }
        },
        confirmButton = { Button(onClick = { alUsar(vj) }, enabled = vj.listoAuto) { Text(if (vj.listoAuto) "Usar ${dinero(vj.costoAuto)}" else "Usar") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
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
        if (!escribiendo || elegido != null || texto.trim().length < 3) { lista = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(450)   // espera a que dejes de escribir
        lista = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Ruta.sugerencias(texto, cerca) }.getOrDefault(emptyList()) }
    }
    Column {
        OutlinedTextField(texto, { escribiendo = true; alEscribir(it) }, Modifier.fillMaxWidth(), label = { Text(etiqueta) },
            placeholder = if (ayuda != null) ({ Text(ayuda) }) else null, singleLine = true,
            trailingIcon = if (elegido != null) ({ Text("✓", color = k.verde, fontWeight = FontWeight.Bold, fontSize = 18.sp) }) else null)
        if (lista.isNotEmpty()) Surface(color = k.tarjeta, tonalElevation = 3.dp, shadowElevation = 3.dp, shape = MaterialTheme.shapes.medium) {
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
