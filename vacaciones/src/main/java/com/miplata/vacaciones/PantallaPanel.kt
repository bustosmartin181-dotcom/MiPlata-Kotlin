package com.miplata.vacaciones

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.EnElCamino
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.InformeViaje
import com.miplata.kotlin.nucleo.LinkAlojamiento
import com.miplata.kotlin.nucleo.PeajesRuta
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.kmTxt
import com.miplata.kotlin.ui.nivelDe

/* 🏖️ 1 · El panel del viaje: lo primero que ves. Cuenta regresiva, cuánto sale todo, si la plata alcanza
   y los 4 mosaicos (La ruta, Alojamiento, Gastos allá, La plata). Tocás uno y entrás. */

/** Las partes del viaje. */
enum class Parte { PANEL, DESTINO, RUTA, ALOJAMIENTO, GASTOS, PLATA, CAMINO, LISTA, DOCUMENTOS, CARGA, DONDE, PRECIOS, ZONAS, PASEOS }

@Composable
fun PantallaPanel(e: EstadoViaje, v: Vacaciones, fondo: Double, cantidadAportes: Int, ir: (Parte) -> Unit,
                  alCambiarDeViaje: (Int?) -> Unit, alBorrar: () -> Unit, alImportar: (Vacaciones) -> Unit = {},
                  anotados: List<Anotado> = emptyList(), alAnotarProxima: () -> Unit = {},
                  lista: com.miplata.kotlin.nucleo.ListaSalir? = null, cantidadDocumentos: Int = 0, sincro: Sincro? = null,
                  precios: com.miplata.kotlin.nucleo.PreciosDestino.Lista? = null, aportes: List<Aporte> = emptyList(), bolsillo: Bolsillo = Bolsillo(),
                  pg: com.miplata.kotlin.nucleo.ParaGastar.Resultado? = null, alAnotar: (Anotado) -> Unit = {}, alConvertir: () -> Unit = {},
                  alTener: (Map<String, Double>) -> Unit = {}) {
    val k = LocalColores.current
    var ordenando by remember { mutableStateOf(false) }

    /* 🧳 otros viajes, copiar, Gemini y borrar quedaron en Ajustes → Mis viajes: acá solo el viaje de ahora */
    Cabecera("Mi viaje")

    if (e.destino.isBlank()) { SinViaje { ir(Parte.DESTINO) }; return }

    val dia = EnElCamino.diaDelViaje(v, e.hoy)
    val viajeT = v.rubros.filter { it.viaje != null }.sumOf { v.totalRubro(it) }
    val alojT = v.rubros.filter { it.n == ALOJ }.sumOf { v.totalRubro(it) }
    val gastosT = v.rubros.filter { it.viaje == null && it.n != ALOJ }.sumOf { v.totalRubro(it) }
    val sobra = fondo - v.total
    val nivel = nivelDe(v)
    val (pIda, pVuelta) = PeajesRuta.cantidad(v.peajesDelCamino.orEmpty())
    val faltaColor = k.naranja


    /* 💵 Salí de casa con… (los sobres de la ida y la vuelta, en La plata) */
    val ctxSalir = androidx.compose.ui.platform.LocalContext.current
    val enAllaP = alojEnAllaGuardado(ctxSalir)
    val libre = remember(v, fondo) { com.miplata.kotlin.nucleo.PlataLibre.calcular(v, fondo) }
    val bancoP = dolarBanco(ctxSalir, v)
    val salir = remember(v, enAllaP, libre, bancoP) { com.miplata.kotlin.nucleo.SalirCon.calcular(v, enAllaP,
        com.miplata.kotlin.ui.porDolarAlla(ctxSalir, v.moneda, com.miplata.kotlin.ui.cotizacionesGuardadas(ctxSalir)), pesosAca(ctxSalir, v.moneda))?.conLibre(libre.libre, bancoP) }
    /* 👛 lo que les va quedando: pesos + dólares (y los de allá) pasados a pesos al precio que los compraron */
    val ctxQ = androidx.compose.ui.platform.LocalContext.current
    val queda = remember(bolsillo, anotados, v.moneda) {
        val c = cuentasEfectivo(ctxQ, v.moneda.ifBlank { "ARS" })
        com.miplata.kotlin.nucleo.LoQueQueda.calcular(bolsillo.inicio, anotados.salioDe(bolsillo), bolsillo.cambios,
            c.dolar, if (v.moneda != "USD" && v.moneda != "ARS" && c.pesosAca > 0) mapOf(v.moneda to c.pesosAca) else emptyMap())
    }
    /* 👫 la página de Mariela muestra este mismo resumen (cambia solo si cambia la zona, el nivel, el alojamiento…) */
    val nombreAlojR = LinkAlojamiento.partes(e.nombreAloj).first
    val resumen = remember(v, fondo, cantidadAportes, e.kmIda, e.dias, nombreAlojR, e.pasajes, e.enAuto, e.idaYVuelta, aportes, salir, e.linkAloj, queda, libre, pg, anotados) {
        kotlinx.serialization.json.buildJsonObject {
            put("destino", kotlinx.serialization.json.JsonPrimitive(e.destino))
            put("total", kotlinx.serialization.json.JsonPrimitive(Math.round(v.total)))
            put("fondo", kotlinx.serialization.json.JsonPrimitive(Math.round(fondo)))
            put("aportes", kotlinx.serialization.json.JsonPrimitive(cantidadAportes))
            put("auto", kotlinx.serialization.json.JsonPrimitive(e.enAuto))
            put("viaje", kotlinx.serialization.json.JsonPrimitive(Math.round(if (e.enAuto) viajeT else aNumero(e.pasajes))))
            put("km", kotlinx.serialization.json.JsonPrimitive(Math.round(e.kmIda * if (e.idaYVuelta) 2 else 1)))
            put("peajes", kotlinx.serialization.json.JsonPrimitive(if (v.peajesDeLista) pIda + (if (e.idaYVuelta) pVuelta else 0) else 0))
            put("aloj", kotlinx.serialization.json.JsonPrimitive(Math.round(alojT)))
            put("alojNom", kotlinx.serialization.json.JsonPrimitive(nombreAlojR))
            put("noches", kotlinx.serialization.json.JsonPrimitive(e.dias))
            put("gastos", kotlinx.serialization.json.JsonPrimitive(Math.round(gastosT)))
            put("nivel", kotlinx.serialization.json.JsonPrimitive(nivel?.let { "${it.icono} ${it.nombre}" } ?: ""))
            put("dias", kotlinx.serialization.json.JsonPrimitive(v.diasViaje))
            /* 🔎 para entrar a cada sección desde la página (solo para mirar) */
            fun P(x: Any?): kotlinx.serialization.json.JsonElement = when (x) {
                null -> kotlinx.serialization.json.JsonNull; is Number -> kotlinx.serialization.json.JsonPrimitive(x)
                is Boolean -> kotlinx.serialization.json.JsonPrimitive(x); else -> kotlinx.serialization.json.JsonPrimitive(x.toString()) }
            put("desde", P(v.desde)); put("horas", P(v.horasIda)); put("idaYVuelta", P(e.idaYVuelta))
            put("peajesL", kotlinx.serialization.json.JsonArray(v.peajesDelCamino.orEmpty().filter { e.idaYVuelta || it.vaDeIda }.map { pj ->
                kotlinx.serialization.json.buildJsonObject { put("n", P(pj.nombre)); put("d", P(pj.donde)); put("m", P(pj.monto)); put("mo", P(pj.moneda))
                    put("s", P(pj.sentido.name)); put("sp", P(pj.sinPrecio)) } }))
            v.planCarga?.let { pl -> put("plan", kotlinx.serialization.json.buildJsonObject { put("aca", P(Math.round(pl.litrosAca))); put("alla", P(Math.round(pl.litrosAlla)))
                put("ultima", P(pl.ultimaEstacion)); put("tanque", P(pl.tanque)) }) }
            put("alojPag", P(v.alojPagado)); put("alojDir", P(v.alojDir)); put("alojLink", P(e.linkAloj)); put("alojLat", P(v.alojLat)); put("alojLon", P(v.alojLon))
            v.rubros.firstOrNull { it.n.trim().startsWith("Alojamiento", true) }?.let { r ->
                put("alojNoche", P(r.monto)); put("alojMon", P(r.moneda.ifEmpty { if (r.extranjera) v.moneda else "ARS" })) }
            put("mon", P(v.moneda))
            put("paseos", kotlinx.serialization.json.JsonArray((com.miplata.kotlin.nucleo.Paseos.itinerario(v.destino, v.dias).flatMap { d -> d.paseos.map { d to it } } +
                com.miplata.kotlin.nucleo.Paseos.siSobraTiempo(v.destino, v.dias).map { null to it }).map { (d, x) -> kotlinx.serialization.json.buildJsonObject {
                put("dia", P(d?.dia ?: 0)); put("t", P(d?.titulo ?: "Si les sobra tiempo")); put("c", P(d?.consejo ?: "")); put("s", P(d?.paraDos ?: 0)); put("q", P(d?.aparteDe ?: ""))
                put("i", P(x.icono)); put("n", P(x.nombre)); put("p", P(x.precio)); put("h", P(x.horario)); put("d", P(x.detalle))
                put("l", P(com.miplata.kotlin.nucleo.Paseos.camino(x, v.alojDir, v.destino))) } }))
            put("aportesL", kotlinx.serialization.json.JsonArray(aportes.map { ap -> kotlinx.serialization.json.buildJsonObject { put("n", P(ap.n)); put("m", P(Math.round(ap.monto))) } }))
            salir?.let { sc -> put("salir", kotlinx.serialization.json.buildJsonObject {
                put("alla", P(sc.alla)); put("allaIda", P(Math.round(sc.allaIda))); put("allaVuelta", P(Math.round(sc.allaVuelta)))
                put("pesosComprar", P(Math.round(sc.pesosParaComprar))); put("dolares", P(Math.round(sc.dolaresTotal)))
                put("pesosIda", P(Math.round(sc.pesosIda))); put("pesosVuelta", P(Math.round(sc.pesosVuelta)))
                put("libres", P(Math.round(sc.dolaresLibres))); put("imp", P(v.imprevistos > 0))
                put("peajesIda", P(sc.peajesIda)); put("peajesVuelta", P(sc.peajesVuelta)) }) }
            /* 🏖️ la plata para gastar allá */
            put("disp", kotlinx.serialization.json.buildJsonObject {
                put("total", P(Math.round(libre.disponible))); put("porDia", P(Math.round(libre.porDia)))
                put("comida", P(Math.round(libre.comida))); put("salidas", P(Math.round(libre.salidas))); put("otros", P(Math.round(libre.otros)))
                put("libre", P(Math.round(libre.libre))); put("impr", P(Math.round(libre.imprevistos))); put("tanque", P(Math.round(libre.tanque)))
                put("falta", P(Math.round(libre.falta))); put("alla", P(if (v.fuera && v.moneda != "ARS" && v.cambio > 0) Math.round(libre.disponible / v.cambio) else 0)) })
            /* 🏖️ para gastar allá: la misma cuenta que acá. "sueltos" = lo ya descontado por moneda, para que la página
               pueda restar sola lo que se marque después (aunque esta app esté cerrada) */
            pg?.let { g -> put("pg", kotlinx.serialization.json.buildJsonObject {
                put("mon", P(g.moneda)); put("usd", P(g.dolares)); put("loc", P(g.local)); put("r", P(g.porDolar)); put("comprar", P(g.comprar)); put("aloj", P(g.alojamiento)) }) }
            put("sueltos", kotlinx.serialization.json.JsonObject(anotados.delBolsillo().filter { !it.esAlojamiento }.groupBy { it.moneda }
                .mapValues { (_, l) -> kotlinx.serialization.json.JsonPrimitive(l.sumOf { it.monto }) }))
            put("queda", kotlinx.serialization.json.buildJsonObject {
                put("total", P(Math.round(queda.totalPesos)))
                put("m", kotlinx.serialization.json.JsonArray(queda.monedas.map { q -> kotlinx.serialization.json.buildJsonObject {
                    put("c", P(q.codigo)); put("q", P(q.queda)); put("p", P(Math.round(q.enPesos))); put("a", P(q.aPrecioDe))
                    put("compraron", P(q.compraron)); put("pagaron", P(Math.round(q.pagaron))) } }))
                put("cargado", P(bolsillo.inicio.isNotEmpty() || bolsillo.cambios.isNotEmpty())) })
            /* 📍 las paradas del plan (peajes, cargas), para que Mariela las marque como pagadas desde la página */
            put("paradas", kotlinx.serialization.json.JsonArray(com.miplata.kotlin.nucleo.EnElCamino.paradas(v).map { pa -> kotlinx.serialization.json.buildJsonObject {
                put("id", P(pa.id)); put("t", P(pa.tipo.clave)); put("ti", P(pa.titulo)); put("d", P(pa.detalle)); put("m", P(pa.monto))
                put("mo", P(pa.moneda)); put("l", P(Math.round(pa.litros * 10) / 10.0)); put("v", P(pa.vuelta))
                if (pa.id == com.miplata.kotlin.nucleo.EnElCamino.SALIDA && v.tanqueMariela) put("tm", P(true)) } }))
            put("partes", kotlinx.serialization.json.JsonArray(runCatching { v.desglose() }.getOrDefault(emptyList()).map { pa ->
                kotlinx.serialization.json.buildJsonObject {
                    put("i", kotlinx.serialization.json.JsonPrimitive(pa.icono)); put("n", kotlinx.serialization.json.JsonPrimitive(pa.nombre))
                    put("m", kotlinx.serialization.json.JsonPrimitive(Math.round(pa.pesos))); put("d", kotlinx.serialization.json.JsonPrimitive(pa.detalle))
                } }))
        }.toString()
    }
    LaunchedEffect(resumen, sincro) { runCatching { sincro?.subirResumen(resumen) } }
    val ctxOrden = androidx.compose.ui.platform.LocalContext.current
    var orden by remember { mutableStateOf(ordenPanel(ctxOrden)) }
    var anotando by remember { mutableStateOf(false) }
    var antesDeSalir by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val enlaces = androidx.compose.ui.platform.LocalUriHandler.current
    /* 🏖️ lo que se usa allá, primero y a un toque */
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TiraDelViaje(v, e.hoy) { ir(Parte.DESTINO) }
        if (pg != null) CajaAlla(pg, 0.0, corta = true) { ir(Parte.PLATA) } else if (faltaLaPlata(v, pg)) CajaFaltaPlata(v, alTener) else TarjetaDisponible(libre, v, corta = true) { ir(Parte.PLATA) }
        BotonFuerte("＋ Anotar un gasto") { anotando = true }
        BotonesAlla(listOfNotNull(
            Triple("💱", "Convertir un precio", alConvertir),
            Triple("🏠", "Ir al alojamiento", {
                val ciudad = Ruta.corto(e.destino).substringBefore(',')
                val a = v.alojDir.trim()
                val q = if (a.isNotBlank()) a + (if (a.contains(ciudad, true)) "" else ", $ciudad") else if (v.alojLat != 0.0) "${v.alojLat},${v.alojLon}" else ""
                if (q.isBlank()) ir(Parte.ALOJAMIENTO)
                else { runCatching { enlaces.openUri("https://www.google.com/maps/search/?api=1&query=" + android.net.Uri.encode(q)) }; Unit }
            }),
            Triple("🛣️", if (e.enAuto) "Peajes y paradas" else "Plan y gastos", { ir(Parte.CAMINO) }),
            if (e.enAuto) Triple("⛽", "Nafta", { ir(Parte.CARGA) }) else null,
            if (com.miplata.kotlin.nucleo.Paseos.para(v.destino).isNotEmpty()) Triple("🎡", "Paseos y playa", { ir(Parte.PASEOS) }) else null,
            Triple("📇", "Documentos", { ir(Parte.DOCUMENTOS) })))
        Caja(relleno = 16.dp, alTocar = { antesDeSalir = !antesDeSalir }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("🧳 Antes de salir", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = k.texto)
                    Text("fondo, cuentas, precios, lista y lo demás", fontSize = 13.sp, color = k.suave)
                }
                Text(if (antesDeSalir) "▴" else "▾", fontSize = 18.sp, color = k.texto)
            }
        }
    }
    if (anotando) DialogoAnotar(null, e.moneda, v, e.hoy, alGuardar = { alAnotar(it); anotando = false }, alQuitar = null, alCerrar = { anotando = false })
    if (!antesDeSalir) return
    Spacer(Modifier.height(10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heroe(e, v) { ir(Parte.DESTINO) }
        orden.forEach { bloque ->
            when (bloque) {
                "fondo" -> { FondoCorto(v.total, fondo, cantidadAportes) { ir(Parte.PLATA) }
                    if (fondo > 0) TarjetaQueda(queda, bolsillo.cambios.isNotEmpty()) { ir(Parte.CAMINO) } }
                /* 🗺️ el mapita con el autito y ⛽ ¿Dónde cargo? (solo viajes en auto) */
                "mapa" -> { if (e.enAuto) TarjetaMapita(v, e.hoy, sincro) { ir(Parte.CARGA) } }
                "mosaicos" -> {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
                    if (e.enAuto) Mosaico("🗺️", Color(0xFF3B82F6), "La ruta",
                        if (e.kmIda <= 0) "Medila" else if (viajeT > 0) dinero(viajeT) else "—",
                        when {
                            e.calculando -> "Midiendo el camino…"
                            e.kmIda <= 0 -> "Tocá y la mido sola"
                            else -> "${kmTxt(Math.round(e.kmIda * if (e.idaYVuelta) 2 else 1).toDouble())} km" +
                                if (pIda + pVuelta > 0 && v.peajesDeLista) " · ${pIda + (if (e.idaYVuelta) pVuelta else 0)} peajes" else ""
                        }, Modifier.weight(1f).fillMaxHeight(), colorMonto = if (e.kmIda <= 0) faltaColor else k.texto) { ir(Parte.RUTA) }
                    else Mosaico("✈️", Color(0xFF3B82F6), "El viaje", if (aNumero(e.pasajes) > 0) dinero(aNumero(e.pasajes)) else "Cargalo",
                        "pasajes en avión", Modifier.weight(1f).fillMaxHeight(), colorMonto = if (aNumero(e.pasajes) > 0) k.texto else faltaColor) { ir(Parte.RUTA) }
                    val nombreAloj = LinkAlojamiento.partes(e.nombreAloj).first.ifBlank { if (e.linkAloj.isNotBlank()) "En ${LinkAlojamiento.sitio(e.linkAloj).nombre}" else "" }
                    Mosaico("🏠", Color(0xFFF59E0B), "Alojamiento", if (alojT > 0) dinero(alojT) else "Falta",
                        listOfNotNull("✓ pagado".takeIf { v.alojPagado }, nombreAloj.ifBlank { if (v.alojPagado) null else "Pegá el link o una captura" }, "${e.dias} n").joinToString(" · "),
                        Modifier.weight(1f).fillMaxHeight(), colorMonto = if (alojT > 0) k.texto else faltaColor,
                        listo = (e.linkAloj.isNotBlank() || v.alojPagado) && alojT > 0) { ir(Parte.ALOJAMIENTO) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
                    Mosaico("🧾", Color(0xFFD946EF), "Gastos allá", if (gastosT > 0) dinero(gastosT) else "Elegí",
                        if (gastosT > 0) (nivel?.let { "${it.icono} ${it.nombre} · " } ?: "") + "${v.diasViaje} días" else "¿Cómo quieren gastar?",
                        Modifier.weight(1f).fillMaxHeight(), colorMonto = if (gastosT > 0) k.texto else faltaColor) { ir(Parte.GASTOS) }
                    Mosaico("💰", Color(0xFF10B981), "La plata",
                        when { fondo <= 0 -> "Cargala"; sobra >= 0 -> "+" + dinero(sobra); else -> "−" + dinero(-sobra) },
                        when { fondo <= 0 -> "¿quién pone cuánto?"; sobra >= 0 -> "te sobra"; else -> "falta juntar" },
                        Modifier.weight(1f).fillMaxHeight(),
                        colorMonto = when { fondo <= 0 -> faltaColor; sobra >= 0 -> k.bien; else -> k.rojo }) { ir(Parte.PLATA) }
                }
            }
                }
                /* 🔎 precios de Viña al día (los junta el robot de GitHub) */
                "precios" -> { if (com.miplata.kotlin.nucleo.PreciosDestino.sirvePara(e.destino, v.moneda)) TarjetaPrecios(v, precios, e.hoy) { ir(Parte.PRECIOS) } }
                "salir" -> {
            if (dia == null && pg == null && !faltaLaPlata(v, pg) && salir != null && (salir.allaTotal > 0 || salir.dolaresTotal > 0.5)) {
                val conDolares = !salir.alojEnAlla && salir.dolaresTotal > 0.5
                Caja(relleno = 12.dp, alTocar = { ir(Parte.PLATA) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("💵", fontSize = 24.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Salí de ${Ruta.corto(v.desde).substringBefore(',').ifBlank { "casa" }} con " +
                                (if (conDolares) com.miplata.kotlin.ui.dolaresTxt(salir.dolaresTotal) + (if (salir.allaTotal > 0) " + " else "") else "") +
                                (if (salir.allaTotal > 0) com.miplata.kotlin.ui.montoMoneda(salir.allaTotal, salir.alla) else ""),
                                fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = k.texto)
                            Text("🚗 ida ${com.miplata.kotlin.ui.montoMoneda(salir.allaIda, salir.alla)}" +
                                (if (salir.idaYVuelta) " · 🏠 vuelta ${com.miplata.kotlin.ui.montoMoneda(salir.allaVuelta, salir.alla)}" else ""),
                                fontSize = 12.5.sp, color = k.suave)
                        }
                        Text("›", fontSize = 22.sp, color = k.suave)
                    }
                }
            }
                }
                "lista" -> {
            /* 🧳 Lista para salir y 📇 Documentos (ideas de GoTripper) */
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
                val l = lista
                Mosaico("🧳", Color(0xFF8B5CF6), "Lista para salir",
                    when { l == null || l.total == 0 -> "Armala"; l.faltan == 0 -> "¡Lista!"; else -> "${l.hechos} de ${l.total}" },
                    when { l == null || l.total == 0 -> "qué llevar y qué hacer"; l.faltan == 0 -> "no falta nada"; else -> "faltan ${l.faltan}" },
                    Modifier.weight(1f).fillMaxHeight(), colorMonto = if (l != null && l.total > 0 && l.faltan == 0) k.bien else k.texto,
                    listo = l != null && l.total > 0 && l.faltan == 0) { ir(Parte.LISTA) }
                Mosaico("📇", Color(0xFF0EA5E9), "Documentos", if (cantidadDocumentos > 0) "$cantidadDocumentos" else "Sumalos",
                    if (cantidadDocumentos > 0) "para mostrar sin señal" else "DNI, cédula, seguro…",
                    Modifier.weight(1f).fillMaxHeight(), colorMonto = if (cantidadDocumentos > 0) k.texto else faltaColor) { ir(Parte.DOCUMENTOS) }
            }
                }
                "compartir" -> { Compartir(v, e.hoy, pg, (salir?.pesosIda ?: 0.0) + (salir?.pesosVuelta ?: 0.0)) { ir(Parte.ALOJAMIENTO) } }
            }
        }
    }
    Text("↕️ Ordenar el panel", fontSize = 14.sp, color = k.verde, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).clickable { ordenando = true }.padding(12.dp))
    if (ordenando) DialogoOrdenar(orden, alCerrar = { ordenando = false }) { nuevo -> orden = nuevo; guardarOrdenPanel(ctxOrden, nuevo) }
}

/** La tarjeta grande del atardecer: de dónde a dónde, cuánto falta, las fechas y el total. Tocándola se cambian destino y fechas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Heroe(e: EstadoViaje, v: Vacaciones, alTocar: () -> Unit) {
    val blanco = Color.White
    val faltan = v.diasHasta(e.hoy)
    val bandera = Divisas.MONEDAS.firstOrNull { it.codigo == e.moneda && e.moneda != "USD" && e.moneda != "ARS" }?.bandera ?: ""
    val chips = listOfNotNull(
        if (v.fechaVuelta.isNotEmpty()) "${Fechas.diaYMes(e.fechaIda)} → ${Fechas.diaYMes(v.fechaVuelta)}" else "Sin fecha",
        "${e.dias} noche${if (e.dias > 1) "s" else ""}",
        if (v.nochesPaso > 0) "+${v.nochesPaso} en ruta" else null,
        if (e.enAuto) "🚗 en auto" else "✈️ en avión",
        if (e.conMascota) "🐶" else null)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).atardecer().clickable(onClick = alTocar).padding(20.dp)) {
        Text("${Ruta.corto(e.desde.ifBlank { Vacaciones.DESDE_FABRICA }).substringBefore(',')} → ${Ruta.corto(e.destino).substringBefore(',')} $bandera".trim(),
            color = blanco, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(when {
            faltan == null -> "¿Cuándo\nsalen?"
            faltan > 1 -> "Faltan\n$faltan días"
            faltan == 1 -> "¡Mañana\nsalen!"
            faltan == 0 -> "¡Hoy\nsalen!"
            -faltan < v.diasViaje -> "¡Buen\nviaje!"
            else -> "Ya\nvolvieron"
        }, color = blanco, fontSize = 38.sp, lineHeight = 40.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEach { Text(it, color = blanco, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(blanco.copy(alpha = 0.22f)).padding(horizontal = 10.dp, vertical = 4.dp)) }
        }
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.Bottom) {
            Text(if (v.total > 0) dinero(v.total) else "$ —", color = blanco, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Text("  todo el viaje", color = blanco.copy(alpha = 0.92f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp))
        }
    }
}

/** El fondo en una línea: cuánto juntaron, si alcanza y la barrita. */
@Composable
private fun FondoCorto(total: Double, fondo: Double, aportes: Int, alTocar: () -> Unit) {
    val k = LocalColores.current
    val sobra = fondo - total
    Caja(relleno = 12.dp, alTocar = alTocar) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("💰 Fondo del viaje ", fontSize = 14.sp, color = k.suave)
            Text(dinero(fondo), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = k.texto, modifier = Modifier.weight(1f))
            Text(when { fondo <= 0 -> "cargalo ›"; sobra >= 0 -> "✓ alcanza"; else -> "falta" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = when { fondo <= 0 -> k.naranja; sobra >= 0 -> k.bien; else -> k.rojo })
        }
        Barra(if (total > 0) (fondo / total).toFloat() else if (fondo > 0) 1f else 0f, if (sobra >= 0) k.bien else k.naranja)
        Row {
            Text(if (sobra >= 0) "Te sobran " else "Faltan ", fontSize = 12.5.sp, color = k.suave)
            Text(dinero(Math.abs(sobra)), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (sobra >= 0) k.bien else k.rojo, modifier = Modifier.weight(1f))
            Text("$aportes aporte${if (aportes != 1) "s" else ""}", fontSize = 12.5.sp, color = k.suave)
        }
    }
}

/** 👛 Lo que les queda: los pesos sin cambiar, los dólares (y los de allá) con su valor en pesos, y el total. */
@Composable
private fun TarjetaQueda(q: com.miplata.kotlin.nucleo.LoQueQueda.Resultado, hayCambios: Boolean, alTocar: () -> Unit) {
    val k = LocalColores.current
    Caja(relleno = 12.dp, alTocar = alTocar) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("👛 Les queda ", fontSize = 14.sp, color = k.suave)
            Text(dinero(q.totalPesos), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (q.totalPesos < 0) k.rojo else k.texto, modifier = Modifier.weight(1f))
            Text("en total ›", fontSize = 12.5.sp, color = k.suave)
        }
        if (!hayCambios) Text("¿Compraron dólares? Tocá y anotalo en \"💱 Cambié plata\": no es un gasto, es la misma plata en dólares.",
            fontSize = 12.5.sp, color = k.suave)
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            q.monedas.filter { it.queda != 0.0 || it.codigo == "ARS" }.forEach { m ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(k.campo).padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(com.miplata.kotlin.ui.montoMoneda(m.queda, m.codigo), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                        color = if (m.queda < 0) k.rojo else k.texto, maxLines = 1)
                    Text(if (m.codigo == "ARS") "pesos sin cambiar" else "= " + dinero(m.enPesos), fontSize = 12.sp, color = k.suave, maxLines = 1)
                }
            }
        }
    }
}

/** Todavía no hay viaje: una invitación a armarlo. */
@Composable
private fun SinViaje(alEmpezar: () -> Unit) {
    val k = LocalColores.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).atardecer().padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("🏖️", fontSize = 40.sp)
        Text("¿A dónde van\nestas vacaciones?", color = Color.White, fontSize = 30.sp, lineHeight = 33.sp, fontWeight = FontWeight.Black)
        Text("Pegá el link del alojamiento o escribí el destino: la ruta, la nafta, los peajes y el cambio salen solos.",
            color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp)
        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).clickable(onClick = alEmpezar).padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text("Armar el viaje →", color = Color(0xFFC2409A), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        }
    }
    Spacer(Modifier.height(10.dp))
    Text("Tus viajes de Mis cosas se traen solos la primera vez. Si no aparecen, andá a Ajustes → Traer de nuevo mis viajes.",
        fontSize = 12.5.sp, color = k.suave)
}

/** 📤 Mandar ESTE viaje por WhatsApp (el informe completo). Si falta el precio del alojamiento, avisa antes. */
@Composable
fun Compartir(v: Vacaciones, hoy: String, pg: com.miplata.kotlin.nucleo.ParaGastar.Resultado?, pesosRuta: Double, alCargarAlojamiento: () -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    var preguntar by remember { mutableStateOf<Boolean?>(null) }
    val faltaAloj = (v.alojamiento?.monto ?: 0.0) <= 0
    fun mandar(porWhatsApp: Boolean) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, InformeViaje.texto(v, hoy, "Mis vacaciones", cuentasEfectivo(ctx, v.moneda).pesosAca, pg, pesosRuta))
        if (porWhatsApp) i.setPackage("com.whatsapp")
        runCatching { ctx.startActivity(if (porWhatsApp) i else Intent.createChooser(i, "Compartir el viaje")) }.onFailure { if (porWhatsApp) mandar(false) }
    }
    fun tocar(porWhatsApp: Boolean) { if (faltaAloj) preguntar = porWhatsApp else mandar(porWhatsApp) }
    BotonWhatsApp(habilitado = v.destino.isNotBlank()) { tocar(true) }
    Text("o compartirlo por otro lado", fontSize = 13.sp, color = k.suave, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().clickable { tocar(false) }.padding(vertical = 10.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    preguntar?.let { porWhatsApp ->
        AlertDialog(onDismissRequest = { preguntar = null }, containerColor = k.tarjeta,
            title = { Text("🏠 Falta el precio del alojamiento", fontWeight = FontWeight.Bold) },
            text = { Text("Si lo mandás así, el total no incluye el alojamiento. Cargalo antes y el informe sale completo.") },
            confirmButton = { TextButton(onClick = { preguntar = null; alCargarAlojamiento() }) { Text("Cargarlo") } },
            dismissButton = { TextButton(onClick = { preguntar = null; mandar(porWhatsApp) }) { Text("Mandar igual") } })
    }
}


/** Lo que cobra una casa de cambio de acá por 1 unidad de la moneda de allá, si se cargó en Cambio (0 = no se cargó). */
fun pesosAca(ctx: android.content.Context, moneda: String): Double =
    ctx.getSharedPreferences("divisas", android.content.Context.MODE_PRIVATE).getString("aca_$moneda", null)?.toDoubleOrNull() ?: 0.0


/* ↕️ El orden de los bloques del panel (la foto del viaje va siempre arriba). Se guarda en prefs "ajustes"/"panel_orden". */
val BLOQUES_PANEL = listOf("fondo" to "💰 Fondo del viaje", "mosaicos" to "🗺️ Ruta, alojamiento, gastos y plata",
    "precios" to "🔎 Precios de Viña al día",
    "mapa" to "🗺️ El mapita y ¿Dónde cargo?", "salir" to "💵 Salí de … con", "lista" to "🧳 Lista y documentos", "compartir" to "📤 Compartir el viaje")

fun ordenPanel(ctx: android.content.Context): List<String> {
    val guardado = ctx.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE).getString("panel_orden", null)
        ?.split(',')?.filter { id -> BLOQUES_PANEL.any { it.first == id } }.orEmpty().distinct()
    /* los nuevos van donde están de fábrica: después del bloque que tienen antes en la lista */
    val r = guardado.toMutableList()
    BLOQUES_PANEL.forEachIndexed { i, (id, _) ->
        if (id in r) return@forEachIndexed
        val antes = BLOQUES_PANEL.take(i).map { it.first }.lastOrNull { it in r }
        r.add(if (antes == null) 0 else r.indexOf(antes) + 1, id)
    }
    return r
}
fun guardarOrdenPanel(ctx: android.content.Context, orden: List<String>) =
    ctx.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE).edit().putString("panel_orden", orden.joinToString(",")).apply()

@Composable
private fun DialogoOrdenar(inicial: List<String>, alCerrar: () -> Unit, alGuardar: (List<String>) -> Unit) {
    val k = LocalColores.current
    var orden by remember { mutableStateOf(inicial) }
    var movido by remember { mutableStateOf<String?>(null) }
    fun mover(i: Int, d: Int) {
        val j = i + d
        if (j !in orden.indices) return
        orden = orden.toMutableList().also { val x = it[i]; it[i] = it[j]; it[j] = x }
        movido = orden[j]; alGuardar(orden)
    }
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text("↕️ Ordenar el panel", fontWeight = FontWeight.Bold) },
        text = { Column {
            Text("Tocá ▲ o ▼ para mover cada bloque.", fontSize = 13.sp, color = k.suave, modifier = Modifier.padding(bottom = 6.dp))
            orden.forEachIndexed { i, id ->
                val nombre = BLOQUES_PANEL.firstOrNull { it.first == id }?.second ?: id
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (id == movido) Color(0xFFFF7A45).copy(alpha = 0.12f) else Color.Transparent).padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(nombre, Modifier.weight(1f), fontSize = 15.sp, color = k.texto)
                    listOf(-1 to "▲", 1 to "▼").forEach { (d, f) ->
                        val puede = i + d in orden.indices
                        Box(Modifier.padding(start = 6.dp).size(38.dp).clip(RoundedCornerShape(10.dp)).background(k.campo)
                            .clickable(enabled = puede) { mover(i, d) }, contentAlignment = Alignment.Center) {
                            Text(f, fontWeight = FontWeight.Black, color = if (puede) k.texto else k.suave.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        } },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Listo", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { orden = BLOQUES_PANEL.map { it.first }; movido = null; alGuardar(orden) }) { Text("Como venía") } })
}
