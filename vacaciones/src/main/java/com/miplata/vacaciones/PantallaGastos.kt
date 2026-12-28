package com.miplata.vacaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.GuiaGastos
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.CampoMonto
import com.miplata.kotlin.ui.Interruptor
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda
import com.miplata.kotlin.ui.nivelDe
import com.miplata.kotlin.ui.pesosCentavos

/* 🧾 4 · Gastos allá: arriba elegís cómo quieren gastar (Cuidando, Normal, Dándose gustos) y se completan
   comida y salidas por día. Después, en qué se va, lo que ya gastaron y, para el que quiere, los montos a mano. */

@Composable
fun PantallaGastos(e: EstadoViaje, v: Vacaciones, anotados: List<Anotado>, alAnotar: (List<Anotado>) -> Unit, alVolver: () -> Unit,
                   sincro: Sincro? = null, alVerPrecios: (() -> Unit)? = null, fondo: Double = 0.0,
                   plata: LaPlata? = null, alTener: (Map<String, Double>) -> Unit = {}) {
    val pg = plata?.pg
    val k = LocalColores.current
    val guia = v.guiaGastos.takeIf { v.moneda == e.moneda } ?: GuiaGastos.para(e.moneda)
    val elegido = nivelDe(v)
    val mon = Divisas.moneda(e.moneda)
    val libre = remember(v, fondo) { com.miplata.kotlin.nucleo.PlataLibre.calcular(v, fondo) }
    var anotando by remember { mutableStateOf<Int?>(null) }   // índice; -1 = uno nuevo

    Cabecera("Lo que gastaron", null, alVolver)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        /* ---- 🧾 el ticket: lo anotado, del día más nuevo al más viejo ---- */
        Ticket {
            if (anotados.isEmpty()) {
                Text("Todavía nada", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = TINTA)
                Text("Cuando estén allá, anotá lo que van gastando y acá se suma solo.", fontSize = 15.sp, lineHeight = 20.sp, color = GRIS)
            }
            anotados.withIndex().groupBy { it.value.fecha }.toSortedMap(compareByDescending { it }).forEach { (fecha, delDia) ->
                Text(Fechas.nombreDia(Fechas.dia(fecha)).replaceFirstChar { it.uppercase() } + " " + Fechas.diaYMes(fecha), Modifier.padding(top = 6.dp), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = TINTA)
                delDia.forEach { (i, a) ->
                    Fila(a.n, if (a.monto > 0) montoMoneda(a.monto, a.moneda) else "no hizo falta",
                        if (a.mariela) "💳 $TARJETA_MARIELA" else if (a.esAlojamiento) "va aparte, no cuenta abajo" else null, montoAbajo = arTxt(a.pesos).takeIf { a.moneda != "ARS" && a.pesos > 0 },
                        izquierda = caritaDe(a.quien, sincro)) { anotando = i }
                }
            }
            if (anotados.isNotEmpty()) {
                Box(Modifier.padding(top = 10.dp, bottom = 4.dp).fillMaxWidth().height(3.dp).background(TINTA))
                val gastado = anotados.delBolsillo().filter { !it.esAlojamiento }.sumOf { it.pesos }
                val previsto = v.rubros.filter { it.viaje == null && it.n != ALOJ }.sumOf { v.totalRubro(it) } + libre.libre
                val porMoneda = anotados.delBolsillo().filter { !it.esAlojamiento && it.monto > 0 }.groupBy { it.moneda }
                if (pg != null) { if (porMoneda.isEmpty()) Fila("Total", "$ 0", grande = true, linea = false); porMoneda.entries.forEachIndexed { i, (m, l) ->
                    Fila(if (i == 0) "Total" else "", montoMoneda(l.sumOf { it.monto }, m), if (porMoneda.size > 1) "en ${Divisas.moneda(m).nombre.lowercase()}" else null, grande = true, linea = false,
                        montoAbajo = arTxt(l.sumOf { it.pesos }).takeIf { m != "ARS" }) }
                } else Fila("Total", dinero(gastado), if (previsto > 0) "de ${dinero(previsto)} previstos, quedan ${dinero(previsto - gastado)}" else null,
                    colorMonto = if (gastado <= previsto) k.bien else k.rojo, grande = true, linea = false)
            }
        }
        BotonEscena("＋ Anotar un gasto", TINTA, androidx.compose.ui.graphics.Color.White, Modifier.padding(horizontal = 12.dp).fillMaxWidth()) { anotando = -1 }
        val conMariela = anotados.filter { it.mariela }.sumOf { it.pesos }
        if (conMariela > 0) Caja { Fila("💳 Con la tarjeta de Mariela", dinero(conMariela), "para devolverle: no sale de la plata del viaje", linea = false) }

        if (plata?.plan != null) CajaAlcanza(plata.plan) else if (plata != null && pg != null) CajaPorDia(plata, corta = false) else if (faltaLaPlata(v, pg)) CajaFaltaPlata(v, alTener) else TarjetaDisponible(libre, v, corta = false)

        Suelto("Cuánto pensamos gastar", Modifier.padding(top = 10.dp), grande = true)
        /* ---- 💡 la guía ---- */
        if (guia.isNotEmpty()) Caja {
            Etiqueta("💡 ¿Cómo quieren gastar?", ayuda = "Tres formas de gastar allá, con montos POR DÍA para 2 personas (comida + salidas), pensando que el alojamiento tiene cocina.\n\nTocás una y se completan solas la comida y las salidas del viaje. Después las podés cambiar a mano abajo.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
                guia.forEach { n ->
                    Opcion(n.icono, n.nombre.substringBefore(' ').let { if (n.nombre.startsWith("Dándose")) "Gustos" else it },
                        "${montoMoneda(n.comida + n.salidas, e.moneda)}\npor día" + (enAr(n.comida + n.salidas, e.moneda)?.let { "\n$it" } ?: ""), n == elegido, Modifier.weight(1f).fillMaxHeight()) { e.ponerNivel(n, v) }
                }
            }
            Text((elegido ?: guia[1]).let { "${it.icono} ${it.nombre}: ${it.detalle}." }, fontSize = 14.sp, color = k.suave)
            Text(if (v.guia.isNotEmpty()) "Montos corregidos con Gemini, para 2 personas por día." else GuiaGastos.FUENTE, fontSize = 14.sp, color = k.suave)
        } else Caja {
            Etiqueta("💡 Cuánto gastar allá")
            Text(if (e.destino.isBlank()) "Primero elegí a dónde van." else "Para ${mon.nombre.lowercase()} todavía no tengo guía. Buscá precios con la IA o cargalos a mano abajo.",
                fontSize = 14.sp, color = k.suave)
        }
        Caja {
        if (alVerPrecios != null && com.miplata.kotlin.nucleo.PreciosDestino.sirvePara(e.destino, v.moneda))
            BotonSuave("🔎 Precios de Viña al día (lo que publica la gente)") { alVerPrecios() }
        BotonSuave(if (e.estimando) "Buscando precios… (puede tardar)" else "🔎 Completar con precios de internet",
            habilitado = e.destino.isNotBlank(), cargando = e.estimando) { e.completarConIA() }
        e.avisoIA?.let { Text(it, fontSize = 14.sp, color = k.rojo) }
        e.notaIA?.let { Text(it, fontSize = 14.sp, color = k.naranja) }
        }
        /* ---- en qué se va ---- */
        Desplegable("📋 En qué se va") {
            val c = aNumero(e.comida); val s = aNumero(e.salidas)
            val sim = if (e.alla) e.moneda else "ARS"
            val comidaT = v.rubros.filter { it.n == COMIDA }.sumOf { v.totalRubro(it) }
            val salidasT = v.rubros.filter { it.n == SALIDAS }.sumOf { v.totalRubro(it) }
            Fila("🍽️ Comida y súper", dinero(comidaT), "${montoMoneda(c, sim)} × ${v.diasViaje} días" + if (v.nochesPaso > 0) " (con los de ruta)" else "")
            Fila("🎡 Salidas", dinero(salidasT), "${montoMoneda(s, sim)} × ${e.dias} días")
            e.otros.filter { it.n.isNotBlank() || aNumero(it.m) > 0 }.forEach { o ->
                Fila("🧾 ${o.n.ifBlank { "Otro gasto" }}", dinero(e.enPesos(v, aNumero(o.m) * if (o.d) e.dias else 1)),
                    "${montoMoneda(aNumero(o.m), sim)}" + if (o.d) " por día" else " una vez")
            }
            if (v.montoImprevistos > 0) Fila("🧯 Imprevistos (${e.imp}%)", dinero(v.montoImprevistos), "de todo el viaje · ✕ y pasa a plata libre", alQuitar = { e.sacarImprevistos() })
            VolverImprevistos(e)
            val total = v.rubros.filter { it.viaje == null && it.n != ALOJ }.sumOf { v.totalRubro(it) }
            Fila("Total allá", dinero(total), when {
                !e.alla -> "en pesos"
                v.cambio > 0 -> "1 ${e.moneda} = ${pesosCentavos(v.factorMoneda)}" + when { e.efectivo -> " · en efectivo"; e.conTarjeta -> " · con tarjeta (+30%)"; else -> " · con dólares" }
                else -> "⚠️ falta el cambio: traelo en Cambio"
            }, grande = true, linea = false)
        }

        /* ---- ✏️ los montos a mano ---- */
        Desplegable("✏️ Cambiar los montos a mano") {
            if (e.moneda != "ARS") Interruptor("Cargar lo de allá en ${mon.nombre.lowercase()}", e.gastosAlla, { e.gastosAlla = it }, "La app lo pasa a pesos")
            val sim = if (e.alla) mon.simbolo else "$"
            CampoMonto(e.comida, { e.comida = it }, "🍽️ Comida para 2, por día", prefijo = sim)
            CampoMonto(e.salidas, { e.salidas = it }, "🎡 Salidas y paseos, por día", prefijo = sim)
            e.otros.forEachIndexed { i, o ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(o.n, { o.n = it }, Modifier.weight(1.3f), label = { Text("Gasto") }, singleLine = true)
                    CampoMonto(o.m, { o.m = it }, "Monto", Modifier.weight(1f), prefijo = sim)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Opcion("", "Una vez", null, !o.d, Modifier.weight(1f)) { o.d = false }
                    Opcion("", "Por día", null, o.d, Modifier.weight(1f)) { o.d = true }
                    Text("Quitar", color = k.rojo, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { e.otros.removeAt(i) }.padding(8.dp))
                }
            }
            BotonPunteado("＋ Agregar otro gasto") { e.otros.add(Otro("", "", false)) }
            Text("Imprevistos (por las dudas)", fontSize = 14.sp, color = k.suave)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 5, 10, 15, 20).forEach { p -> Opcion("", "$p%", null, e.imp == p, Modifier.weight(1f)) { e.ponerImprevistos(p) } }
            }
            if (e.moneda != "ARS" && !e.efectivo) {
                Text("¿Cómo pagan allá?", fontSize = 14.sp, color = k.suave)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Opcion("💳", "Tarjeta", "en pesos, +30%", e.conTarjeta, Modifier.weight(1f)) { e.conTarjeta = true }
                    Opcion("💵", "Dólares", "propios, sin 30%", !e.conTarjeta, Modifier.weight(1f)) { e.conTarjeta = false }
                }
            }
            Text("La moneda de allá", fontSize = 14.sp, color = k.suave)
            Row(Modifier.horizontalScrollSeguro(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Divisas.MONEDAS.filter { !e.fuera || it.codigo != "ARS" }.forEach { m ->
                    FilterChip(selected = e.moneda == m.codigo, onClick = { e.moneda = m.codigo }, label = { Text("${m.bandera} ${if (m.codigo == "ARS") "Argentina" else m.codigo}") })
                }
            }
        }
    }

    anotando?.let { i ->
        DialogoAnotar(anotados.getOrNull(i), e.moneda, v, e.hoy,
            alGuardar = { a -> alAnotar(if (i < 0) anotados + a else anotados.mapIndexed { j, x -> if (j == i) a else x }); anotando = null },
            alQuitar = if (i >= 0) ({ alAnotar(anotados.filterIndexed { j, _ -> j != i }); anotando = null }) else null,
            alCerrar = { anotando = null })
    }
}

/** El cartelito para anotar un gasto: qué, cuánto y en qué moneda. */
@Composable
fun DialogoAnotar(a: Anotado?, monedaViaje: String, v: Vacaciones, hoy: String, alGuardar: (Anotado) -> Unit, alQuitar: (() -> Unit)?, alCerrar: () -> Unit) {
    val k = LocalColores.current
    var n by remember { mutableStateOf(a?.n ?: "") }
    var m by remember { mutableStateOf(a?.monto?.let { com.miplata.kotlin.ui.textoMonto(it) } ?: "") }
    var mon by remember { mutableStateOf(a?.moneda ?: if (monedaViaje != "ARS") monedaViaje else "ARS") }
    val monedas = listOf(monedaViaje, "ARS", "USD").distinct()
    var mariela by remember { mutableStateOf(a?.mariela == true) }
    var vence by remember { mutableStateOf(a?.vence?.ifEmpty { null } ?: com.miplata.kotlin.nucleo.LeDebo.venceDe(a?.fecha ?: hoy)) }
    val factor = if (mon == "ARS") 1.0 else if (mariela) pesosConTarjeta(v, 1.0, mon) else v.factorDe(mon)
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text(if (a == null) "✍️ Anotar un gasto" else "✍️ El gasto", fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(n, { n = it }, Modifier.fillMaxWidth(), label = { Text("¿En qué? (ej: Jumbo, cena)") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                monedas.forEach { c -> val d = Divisas.moneda(c)
                    Opcion(d.bandera, c, null, mon == c, Modifier.weight(1f)) { mon = c } }
            }
            CampoMonto(m, { m = it }, "Cuánto", prefijo = Divisas.moneda(mon).simbolo)
            if (mon != "ARS") Text(if (factor > 0) arTxt(aNumero(m) * factor) + if (v.conTarjeta || mariela) " con la tarjeta (+30%)" else " en efectivo"
                else "Falta la cotización: lo anoto, pero sin pasarlo a pesos.", fontSize = 14.sp, color = k.suave)
            QuienPago(mariela, { mariela = it }, vence, { vence = it }, aNumero(m) * factor, mon)
        } },
        confirmButton = { TextButton(onClick = {
            if (aNumero(m) > 0) alGuardar(Anotado(n.trim().ifBlank { "Gasto" }, aNumero(m), mon, aNumero(m) * factor, a?.fecha ?: hoy,
                a?.tipo ?: "", a?.litros ?: 0.0, a?.parada ?: "", a?.id ?: "", a?.quien ?: "", mariela, if (mariela) vence else ""))
        }) { Text("Guardar") } },
        dismissButton = { Row {
            alQuitar?.let { TextButton(onClick = it) { Text("Quitar", color = k.rojo) } }
            TextButton(onClick = alCerrar) { Text("Cancelar") }
        } })
}

/** Una fila que se puede deslizar de costado si no entra. */
@Composable
fun Modifier.horizontalScrollSeguro(): Modifier = this.horizontalScroll(androidx.compose.foundation.rememberScrollState())
