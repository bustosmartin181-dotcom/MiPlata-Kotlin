package com.miplata.kotlin.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.foto.LectorFoto
import com.miplata.kotlin.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/* 📸 Reajustar con capturas de Mercado Pago: elegís hasta 15 capturas (inicio, reservas, actividad),
   la app las lee en el teléfono, te muestra lo que falta anotar, te pregunta si tenés efectivo y deja todo igual que MP. */

private const val MAX_CAPTURAS = 15

@Composable
fun HojaReajusteMP(S: Estado, nombre: String, almacen: Almacen, alCambiar: () -> Unit, aviso: (String) -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val hoy = Fechas.hoy()

    var paso by remember { mutableStateOf(0) }            // 0 elegir · 1 revisar · 2 efectivo · 3 listo
    var leyendo by remember { mutableStateOf(0 to 0) }    // (leídas, total)
    var lectura by remember { mutableStateOf<LecturaMP?>(null) }
    var nuevos by remember { mutableStateOf<List<MovMP>>(emptyList()) }
    var yaAnotados by remember { mutableStateOf(0) }
    /* gastos importantes / planes reconocidos en la captura */
    var fijosPagados by remember { mutableStateOf<List<LeerMP.Reconocido>>(emptyList()) }
    var fijosPendientes by remember { mutableStateOf<List<LeerMP.Reconocido>>(emptyList()) }
    val marcarFijo = remember { mutableStateMapOf<String, Boolean>() }
    /* cuotas que pagaste antes de tiempo (la de este mes ya estaba pagada) */
    var adelantadas by remember { mutableStateOf<List<LeerMP.Reconocido>>(emptyList()) }
    val marcarAdelantada = remember { mutableStateMapOf<String, Boolean>() }
    /* lo que se leyó pero no hay que anotar */
    var yaMovs by remember { mutableStateOf<List<MovMP>>(emptyList()) }
    var deAntes by remember { mutableStateOf<List<MovMP>>(emptyList()) }
    var rechazados by remember { mutableStateOf<List<MovMP>>(emptyList()) }
    /* ¿Qué es cada movimiento? "nuevo" = se anota (con el nombre que elijas) · "ya" = ya lo anotaste con otro nombre
       · "cuota" = es una cuota de una compra que no está en Mis cuotas: se carga ahí y queda pagada */
    val modo = remember { mutableStateMapOf<String, String>() }
    val nombreNuevo = remember { mutableStateMapOf<String, String>() }
    val recordar = remember { mutableStateMapOf<String, Boolean>() }
    val vinculo = remember { mutableStateMapOf<String, LeerMP.Candidato>() }
    val prefsAlias = remember { ctx.getSharedPreferences("alias_mp", android.content.Context.MODE_PRIVATE) }
    val recordados = remember { mutableStateMapOf<String, String>().apply { prefsAlias.all.forEach { (k2, v) -> if (v is String) put(k2, v) } } }
    val tildes = remember { mutableStateMapOf<String, Boolean>() }
    var saldoTxt by remember { mutableStateOf("") }
    var tieneEfectivo by remember { mutableStateOf<Boolean?>(null) }
    var efectivoTxt by remember { mutableStateOf("") }
    var errores by remember { mutableStateOf(0) }
    /* gastos grandes que elegiste pagar con el aguinaldo (van a "Se lo debo al mes") */
    val alAguinaldo = remember { mutableStateMapOf<String, Boolean>() }
    var anotarDif by remember { mutableStateOf(true) }
    var difAlAguinaldo by remember { mutableStateOf(false) }
    val repartirA = remember { com.miplata.kotlin.aviso.EntradasMP.repartirA(ctx).split(",").map { it.trim() }.filter { it.isNotBlank() } }
    val quedaHoy = remember(S) { runCatching { Nucleo.calcular(S, hoy).quedaHoy }.getOrDefault(0.0) }
    fun esGrande(monto: Double) = monto > Math.max(quedaHoy, 0.0)

    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (uris.size > MAX_CAPTURAS) aviso("Uso las primeras $MAX_CAPTURAS capturas")
        val lista = uris.take(MAX_CAPTURAS)
        leyendo = 0 to lista.size
        alcance.launch {
            val lecturas = mutableListOf<LecturaMP>(); var mal = 0
            lista.forEachIndexed { i, u ->
                runCatching { withContext(Dispatchers.IO) { LeerMP.leer(LeerTicket.renglones(LectorFoto.piezasTicket(ctx, u)), hoy) } }
                    .onSuccess { lecturas += it }.onFailure { mal++ }
                leyendo = (i + 1) to lista.size
            }
            errores = mal
            val j = LeerMP.juntar(lecturas)
            /* los rechazados no movieron plata y los de antes de cobrar ya están en el saldo anterior: no se anotan */
            val rech = j.movimientos.filter { LeerMP.esRechazado(it) }
            val antes = j.movimientos.filter { !LeerMP.esRechazado(it) && LeerMP.antesDelCobro(it, S) }
            val delPeriodo = j.movimientos.filter { !LeerMP.esRechazado(it) && !LeerMP.antesDelCobro(it, S) }
            val (sinAnotar, ya) = LeerMP.nuevos(delPeriodo, LeerMP.anotados(S), hoy)
            val sep = LeerMP.separarFijos(sinAnotar, LeerMP.fijos(S), nombre, recordados.toMap())
            val n = sep.quedan
            lectura = j; nuevos = n; yaAnotados = ya.size + sep.pagados.size
            yaMovs = ya; deAntes = antes; rechazados = rech
            fijosPagados = sep.pagados; fijosPendientes = sep.pendientes; adelantadas = sep.adelantadas
            marcarFijo.clear(); sep.pendientes.forEach { marcarFijo[it.mov.clave] = true }
            marcarAdelantada.clear(); sep.adelantadas.forEach { marcarAdelantada[it.mov.clave] = true }
            modo.clear(); nombreNuevo.clear(); recordar.clear(); vinculo.clear()
            n.forEach { m ->
                val recordado = LeerMP.alias(m.nombre, recordados)
                if (!m.entrada && LeerMP.cuotaDe(m.nombre) != null) { modo[m.clave] = "cuota"; nombreNuevo[m.clave] = recordado ?: LeerMP.nombreSugerido(m.nombre) }
                else recordado?.let { nombreNuevo[m.clave] = it }
            }
            tildes.clear(); alAguinaldo.clear(); n.forEach { tildes[it.clave] = LeerMP.tildarDeEntrada(it, nombre) }
            saldoTxt = j.saldo?.let { textoMonto(Math.round(it * 100) / 100.0) } ?: ""
            leyendo = 0 to 0
            paso = 1
        }
    }

    Hoja(alCerrar, "📸 Reajustar con Mercado Pago") {
        when (paso) {
            0 -> {
                Subtitulo("Sacá capturas de Mercado Pago y la app las lee en el teléfono, sin internet. Así ves qué te faltó anotar y tus cuentas quedan igual que en MP.")
                Text("Qué capturas sirven (hasta $MAX_CAPTURAS):", fontWeight = FontWeight.SemiBold, color = k.texto)
                Text("• Inicio, pestaña Pesos: tu saldo\n• Inicio, pestaña Reservas: cada reserva\n• Actividad: los movimientos (bajando, varias capturas; si se pisan no pasa nada)",
                    fontSize = 14.sp, color = k.texto)
                Text("Tip: corré la burbuja azul de MP para que no tape los montos.", fontSize = 13.sp, color = k.suave)
                if (leyendo.second > 0) {
                    LinearProgressIndicator({ leyendo.first.toFloat() / leyendo.second }, Modifier.fillMaxWidth())
                    Text("Leyendo captura ${leyendo.first} de ${leyendo.second}…", fontSize = 13.sp, color = k.suave)
                } else Button(onClick = { elegir.launch("image/*") }, Modifier.fillMaxWidth()) { Text("Elegir capturas") }
            }
            1 -> {
                val l = lectura ?: LecturaMP()
                if (errores > 0) Text("⚠️ $errores captura${if (errores == 1) "" else "s"} no se pudo abrir.", fontSize = 13.sp, color = k.naranja)
                Tarjeta {
                    Titulo("💙 Saldo en Mercado Pago")
                    CampoMonto(saldoTxt, { saldoTxt = it }, if (l.saldo != null) "Leí este saldo (corregilo si hace falta)" else "No vi el saldo: ponelo a mano o dejalo vacío")
                    if (l.reservas.isNotEmpty()) {
                        Text("Reservas:", fontWeight = FontWeight.SemiBold, color = k.texto)
                        l.reservas.forEach { (n, v) ->
                            val esta = S.cuentas.any { LeerMP.normal(it.n) == LeerMP.normal(n) }
                            Renglon(n + if (esta) "" else " (no la tenés en Mis cuentas)", dinero(v), negrita = false)
                        }
                    }
                }
                Tarjeta {
                    Titulo("🧾 Movimientos que no tenés anotados")
                    Text("Leí ${l.movimientos.size} movimientos: $yaAnotados ya estaban en Mi plata." +
                        (if (deAntes.isNotEmpty()) " ${deAntes.size} son de antes de que cobraras." else "") +
                        (if (rechazados.isNotEmpty()) " ${rechazados.size} rechazado${if (rechazados.size == 1) "" else "s"} (no salió plata)." else "") +
                        (if (l.sinLeer > 0) " ${l.sinLeer} no se pudieron leer (monto tapado o cortado)." else ""), fontSize = 13.sp, color = k.suave)
                    if (nuevos.isEmpty()) Text("✅ No te falta anotar nada.", color = k.verde, fontWeight = FontWeight.SemiBold)
                    nuevos.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { tildes[m.clave] = !(tildes[m.clave] ?: false) }) {
                            Checkbox(tildes[m.clave] ?: false, { tildes[m.clave] = it })
                            Column(Modifier.weight(1f)) {
                                Text(m.nombre, fontWeight = FontWeight.SemiBold, color = k.texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(m.tipo, m.fecha?.let { Fechas.diaYMes(it) }, m.hora).joinToString(" · ") +
                                    (if (m.esReserva) " · pasaste a una reserva" else "") +
                                    (LeerMP.cuotaDe(m.nombre)?.let { " · cuota ${it.actual} de ${it.total}" } ?: ""), fontSize = 12.sp, color = k.suave)
                            }
                            Text((if (m.entrada) "+" else "-") + dinero(Math.abs(m.monto)), fontWeight = FontWeight.SemiBold,
                                color = if (m.entrada) k.verde else k.texto)
                        }
                        if (tildes[m.clave] == true && m.entrada && LeerMP.esDeAlguno(m.nombre, repartirA))
                            Text("💙 Se reparte en los días que quedan (como cuando te llega el aviso)", fontSize = 12.sp, color = k.verde,
                                modifier = Modifier.padding(start = 48.dp))
                        if (tildes[m.clave] == true && !m.entrada && !m.esReserva) {
                            val usadosG = vinculo.filterKeys { it != m.clave }.values.mapNotNull { it.gastoId }.toSet()
                            val usadosF = (fijosPagados + fijosPendientes).map { LeerMP.fijoId(it.fijo) }.toSet() +
                                vinculo.filterKeys { it != m.clave }.values.mapNotNull { c -> c.fijo?.let { LeerMP.fijoId(it) } }
                            QueEs(m, LeerMP.cuotaDe(m.nombre), modo[m.clave] ?: "nuevo", { modo[m.clave] = it },
                                nombreNuevo[m.clave] ?: m.nombre, { nombreNuevo[m.clave] = it },
                                recordar[m.clave] ?: true, { recordar[m.clave] = it },
                                LeerMP.candidatos(m, S, hoy, usadosG, usadosF), vinculo[m.clave]) { vinculo[m.clave] = it }
                        }
                        if (tildes[m.clave] == true && !m.entrada && (modo[m.clave] ?: "nuevo") == "nuevo" && esGrande(Math.abs(m.monto)))
                            EleccionAguinaldo(alAguinaldo[m.clave] == true) { alAguinaldo[m.clave] = it }
                    }
                    if (nuevos.isNotEmpty()) Text("Destildé los pasos a reserva y las transferencias a vos mismo: no son gastos. Tildalos si querés anotarlos igual.",
                        fontSize = 12.sp, color = k.suave)
                }
                if (fijosPendientes.isNotEmpty() || adelantadas.isNotEmpty()) Tarjeta {
                    Titulo("📌 Gastos importantes y cuotas que vi en Mercado Pago")
                    if (fijosPendientes.isNotEmpty()) Text("Estos los pagaste pero en Mi plata siguen pendientes. Tildados se marcan como pagados (no se anotan como gasto nuevo, así no se descuentan dos veces):",
                        fontSize = 13.sp, color = k.suave)
                    fijosPendientes.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { marcarFijo[r.mov.clave] = !(marcarFijo[r.mov.clave] ?: false) }) {
                            Checkbox(marcarFijo[r.mov.clave] ?: false, { marcarFijo[r.mov.clave] = it })
                            Column(Modifier.weight(1f)) {
                                Text("Marcar pagado: ${r.fijo.nombre}${textoCuota(r)}", fontWeight = FontWeight.SemiBold, color = k.texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("En MP: ${r.mov.nombre}" + (r.mov.fecha?.let { " · " + Fechas.diaYMes(it) } ?: ""), fontSize = 12.sp, color = k.suave,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("-" + dinero(Math.abs(r.mov.monto)), fontWeight = FontWeight.SemiBold, color = k.texto)
                        }
                        val dif = Math.abs(r.mov.monto) - r.fijo.monto
                        if (r.fijo.cuotas != null && Math.abs(dif) >= 1) Text(
                            (if (dif > 0) "Pagaste ${dinero(dif)} más que la cuota (recargo por mover la fecha, por ejemplo)"
                             else "Pagaste ${dinero(-dif)} menos que la cuota (un descuento, por ejemplo)") + ": se descuenta lo que pagaste.",
                            fontSize = 11.sp, color = k.suave, modifier = Modifier.padding(start = 48.dp))
                    }
                    if (adelantadas.isNotEmpty()) Text("Estas cuotas ya estaban pagadas este mes y en MP aparece la siguiente: la pagaste antes. Tildadas se anotan como gasto y la cuota avanza (el mes que viene te toca la que sigue).",
                        fontSize = 13.sp, color = k.suave)
                    adelantadas.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { marcarAdelantada[r.mov.clave] = !(marcarAdelantada[r.mov.clave] ?: false) }) {
                            Checkbox(marcarAdelantada[r.mov.clave] ?: false, { marcarAdelantada[r.mov.clave] = it })
                            Column(Modifier.weight(1f)) {
                                Text("Adelantaste: ${r.fijo.nombre}${textoCuota(r)}", fontWeight = FontWeight.SemiBold, color = k.texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("En MP: ${r.mov.nombre}" + (r.mov.fecha?.let { " · " + Fechas.diaYMes(it) } ?: ""), fontSize = 12.sp, color = k.suave,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("-" + dinero(Math.abs(r.mov.monto)), fontWeight = FontWeight.SemiBold, color = k.texto)
                        }
                    }
                }
                if (yaMovs.isNotEmpty() || fijosPagados.isNotEmpty()) Tarjeta {
                    val pl = rememberPlegado("reajuste_mp_ya", false)
                    CabeceraPlegable(pl, Modifier.fillMaxWidth()) { Box(Modifier.weight(1f)) { Titulo("✅ Ya estaban anotados (${yaMovs.size + fijosPagados.size})") } }
                    if (pl.abierto) {
                        yaMovs.forEach { m -> Renglon(m.nombre + (m.fecha?.let { " · " + Fechas.diaYMes(it) } ?: ""),
                            (if (m.entrada) "+" else "-") + dinero(Math.abs(m.monto)), negrita = false) }
                        fijosPagados.forEach { r -> Renglon("${r.mov.nombre} → ${r.fijo.nombre}${textoCuota(r)} (ya pagado)", "-" + dinero(Math.abs(r.mov.monto)), negrita = false) }
                    }
                }
                if (deAntes.isNotEmpty() || rechazados.isNotEmpty()) Tarjeta {
                    val pl = rememberPlegado("reajuste_mp_antes", false)
                    CabeceraPlegable(pl, Modifier.fillMaxWidth()) { Box(Modifier.weight(1f)) { Titulo("🕒 No se anotan (${deAntes.size + rechazados.size})") } }
                    if (pl.abierto) {
                        if (deAntes.isNotEmpty()) Text("De antes de que cobraras (${Fechas.diaYMes(S.start)}): ya estaban en tu saldo anterior.", fontSize = 12.sp, color = k.suave)
                        deAntes.forEach { m -> Renglon(m.nombre + (m.fecha?.let { " · " + Fechas.diaYMes(it) } ?: ""),
                            (if (m.entrada) "+" else "-") + dinero(Math.abs(m.monto)), negrita = false) }
                        if (rechazados.isNotEmpty()) Text("Rechazados o cancelados: no salió plata.", fontSize = 12.sp, color = k.suave)
                        rechazados.forEach { m -> Renglon(m.nombre + (m.fecha?.let { " · " + Fechas.diaYMes(it) } ?: ""), dinero(Math.abs(m.monto)), negrita = false) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { paso = 0 }, Modifier.weight(1f)) { Text("Otras capturas") }
                    Button(onClick = { paso = 2 }, Modifier.weight(1f)) { Text("Siguiente") }
                }
            }
            2 -> {
                Titulo("💵 ¿Tenés algo de efectivo?")
                Text("Plata en la billetera, en la mano o guardada en casa (no en Mercado Pago).", fontSize = 14.sp, color = k.suave)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (if (tieneEfectivo == true) Button(onClick = { tieneEfectivo = true }, Modifier.weight(1f)) { Text("Sí") }
                     else OutlinedButton(onClick = { tieneEfectivo = true }, Modifier.weight(1f)) { Text("Sí") })
                    (if (tieneEfectivo == false) Button(onClick = { tieneEfectivo = false; efectivoTxt = "" }, Modifier.weight(1f)) { Text("No") }
                     else OutlinedButton(onClick = { tieneEfectivo = false; efectivoTxt = "" }, Modifier.weight(1f)) { Text("No") })
                }
                if (tieneEfectivo == true) CampoMonto(efectivoTxt, { efectivoTxt = it }, "¿Cuánto efectivo tenés?")
                /* "ya lo anoté con otro nombre": no se anota; si elegiste un gasto importante pendiente, se marca pagado */
                val vinculados = nuevos.filter { tildes[it.clave] == true && modo[it.clave] == "ya" && vinculo[it.clave] != null }
                val elegidosOrig = nuevos.filter { tildes[it.clave] == true && (it.entrada || (modo[it.clave] ?: "nuevo") == "nuevo") }
                fun nombreFinal(m: MovMP) = if (m.entrada) m.nombre else (nombreNuevo[m.clave]?.trim()?.takeIf { it.isNotEmpty() } ?: m.nombre)
                /* cuotas nuevas: se cargan en Mis cuotas (gasto importante en cuotas) y quedan pagadas */
                val cuotasNuevas = nuevos.filter { tildes[it.clave] == true && !it.entrada && modo[it.clave] == "cuota" && LeerMP.cuotaDe(it.nombre) != null }
                /* cuotas adelantadas: se anotan como gasto y la cuota avanza */
                val adelantar = adelantadas.filter { marcarAdelantada[it.mov.clave] == true }
                val elegidos = elegidosOrig.map { it.copy(nombre = nombreFinal(it)) } +
                    adelantar.map { r -> r.mov.copy(nombre = "${r.fijo.nombre}${textoCuota(r)} (adelantada)") }
                val claveFinal = elegidosOrig.associate { it.clave to it.copy(nombre = nombreFinal(it)).clave }
                val aPagar = fijosPendientes.filter { marcarFijo[it.mov.clave] == true } +
                    vinculados.mapNotNull { m -> vinculo[m.clave]?.takeIf { it.marcaPagado }?.let { LeerMP.Reconocido(m, it.fijo!!) } }
                /* lo que no cierra: lo que va a quedar en cada cuenta menos lo que quedaría solo con lo anotado */
                val nn = LeerMP::normal
                val mpAntes = S.cuentas.firstOrNull { nn(it.n).contains("mercado") }?.m
                val efAntes = S.cuentas.firstOrNull { nn(it.n).contains("efectivo") }?.m ?: 0.0
                val difMP = if (aNumero(saldoTxt) > 0 && mpAntes != null) redondear2(aNumero(saldoTxt) - (mpAntes + elegidos.sumOf { it.monto } + aPagar.sumOf { it.mov.monto } + cuotasNuevas.sumOf { it.monto })) else 0.0
                val difEf = if (tieneEfectivo != null) redondear2((if (tieneEfectivo == true) aNumero(efectivoTxt) else 0.0) - efAntes) else 0.0
                if (Math.abs(difMP) >= 1 || Math.abs(difEf) >= 1) Tarjeta {
                    Titulo("🧩 Lo que no cierra")
                    Text("Plata que se movió y no está en las capturas ni anotada (gastos chicos, efectivo, algo que te pagaron).",
                        fontSize = 13.sp, color = k.suave)
                    if (Math.abs(difMP) >= 1) Renglon(if (difMP < 0) "Falta en Mercado Pago" else "Sobra en Mercado Pago",
                        (if (difMP < 0) "-" else "+") + dinero(Math.abs(difMP)), negrita = false)
                    if (Math.abs(difEf) >= 1) Renglon(if (difEf < 0) "Falta en efectivo" else "Sobra en efectivo",
                        (if (difEf < 0) "-" else "+") + dinero(Math.abs(difEf)), negrita = false)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { anotarDif = !anotarDif }) {
                        Checkbox(anotarDif, { anotarDif = it })
                        Text("Anotarlo como \"Sin anotar\" para que tus días cierren con tu plata", fontSize = 14.sp, color = k.texto)
                    }
                    if (anotarDif && difMP < 0 && esGrande(-difMP)) EleccionAguinaldo(difAlAguinaldo) { difAlAguinaldo = it }
                }
                Tarjeta {
                    Titulo("Lo que voy a hacer")
                    if (elegidos.isNotEmpty()) Renglon("Anotar ${elegidos.size} movimiento${if (elegidos.size == 1) "" else "s"}",
                        dinero(elegidos.sumOf { -it.monto }), negrita = false)
                    if (aPagar.isNotEmpty()) Renglon("Marcar pagado${if (aPagar.size == 1) "" else "s"} ${aPagar.size} gasto${if (aPagar.size == 1) "" else "s"} importante${if (aPagar.size == 1) "" else "s"}",
                        dinero(aPagar.sumOf { -it.mov.monto }), negrita = false)
                    if (cuotasNuevas.isNotEmpty()) Renglon("Cargar ${cuotasNuevas.size} cuota${if (cuotasNuevas.size == 1) "" else "s"} en Mis cuotas (pagada${if (cuotasNuevas.size == 1) "" else "s"})",
                        dinero(cuotasNuevas.sumOf { -it.monto }), negrita = false)
                    val yaAnot = vinculados.count { vinculo[it.clave]?.marcaPagado == false }
                    if (yaAnot > 0) Renglon("Ya anotado${if (yaAnot == 1) "" else "s"} con otro nombre (no se toca${if (yaAnot == 1) "" else "n"})", "$yaAnot", negrita = false)
                    val conAgui = elegidosOrig.filter { alAguinaldo[it.clave] == true }.sumOf { -it.monto } +
                        (if (anotarDif && difAlAguinaldo && difMP < 0) -difMP else 0.0)
                    if (conAgui >= 1) Renglon("A \"Se lo debo al mes\" (aguinaldo)", dinero(conAgui), negrita = false)
                    if (aNumero(saldoTxt) > 0) Renglon("Mercado Pago queda en", dinero(aNumero(saldoTxt)), negrita = false)
                    if (tieneEfectivo != null) Renglon("Efectivo queda en", dinero(if (tieneEfectivo == true) aNumero(efectivoTxt) else 0.0), negrita = false)
                    val res = (lectura?.reservas ?: emptyList()).filter { (n, _) -> S.cuentas.any { LeerMP.normal(it.n) == LeerMP.normal(n) } }
                    if (res.isNotEmpty()) Text("Y ${res.size} reserva${if (res.size == 1) "" else "s"} con el saldo de la captura.", fontSize = 13.sp, color = k.suave)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { paso = 1 }, Modifier.weight(1f)) { Text("Atrás") }
                    Button(enabled = tieneEfectivo != null, onClick = {
                        /* primero se marcan pagados (baja Mercado Pago), después se reajusta contra la captura */
                        aPagar.forEach { r ->
                            val monto = Math.abs(r.mov.monto)
                            if (r.fijo.planId != null) almacen.marcarPlanPagado(r.fijo.planId, true, "mp", monto)
                            else almacen.marcarPagado(r.fijo.indice, true, "mp", monto)
                        }
                        /* la cuota adelantada pasa a la que pagaste (el mes que viene te toca la siguiente) */
                        adelantar.forEach { r ->
                            val q = r.cuota ?: return@forEach
                            val antes = r.fijo.cuotas ?: return@forEach
                            almacen.cambiarItem(r.fijo.indice, mapOf("q" to JsonObject(buildMap {
                                put("actual", JsonPrimitive(q.actual.coerceAtMost(antes.total))); put("total", JsonPrimitive(antes.total))
                                if (antes.compra > 0) put("compra", num(antes.compra))
                            })))
                        }
                        /* las cuotas nuevas se cargan como gasto importante en cuotas y quedan pagadas con Mercado Pago */
                        cuotasNuevas.forEach { m ->
                            val q = LeerMP.cuotaDe(m.nombre) ?: return@forEach
                            val monto = Math.abs(m.monto)
                            val k2 = almacen.agregarItem()
                            almacen.cambiarItem(k2, mapOf("n" to JsonPrimitive(nombreFinal(m)), "a" to num(redondear2(monto)),
                                "f" to JsonPrimitive(true), "v" to JsonPrimitive(false),
                                "q" to JsonObject(mapOf("actual" to JsonPrimitive(q.actual), "total" to JsonPrimitive(q.total),
                                    "compra" to num(redondear2(monto * q.total))))))
                            almacen.marcarPagado(k2, true, "mp", monto)
                        }
                        val n = almacen.reajustarConMP(elegidos, aNumero(saldoTxt).takeIf { it > 0 },
                            if (tieneEfectivo == true) aNumero(efectivoTxt) else 0.0, lectura?.reservas ?: emptyList(),
                            repartirA = repartirA, anotarDiferencia = anotarDif,
                            aguinaldo = elegidosOrig.filter { alAguinaldo[it.clave] == true }.mapNotNull { claveFinal[it.clave] }.toSet(),
                            diferenciaAlAguinaldo = anotarDif && difAlAguinaldo)
                        /* recordar los nombres: la próxima vez "Brian Martin Uloa" ya viene como "Peluquería" */
                        fun recordarAlias(m: MovMP, nf: String) {
                            val clave = LeerMP.claveAlias(m.nombre)
                            prefsAlias.edit().putString(clave, nf).apply(); recordados[clave] = nf
                        }
                        (elegidosOrig + cuotasNuevas).forEach { m ->
                            val nf = nombreFinal(m)
                            if (!m.entrada && nf != m.nombre && recordar[m.clave] != false) recordarAlias(m, nf)
                        }
                        /* "Ya lo anoté": también se recuerda con qué nombre lo tenés */
                        vinculados.forEach { m ->
                            val c = vinculo[m.clave] ?: return@forEach
                            val nf = c.fijo?.nombre ?: c.texto
                            if (recordar[m.clave] != false && nf.isNotBlank() && c.gastoId?.let { c.texto != "Gasto sin nombre" } != false) recordarAlias(m, nf)
                        }
                        alCambiar(); paso = 3
                        aviso("Listo: " + (if (n > 0) "$n anotados, " else "") + (if (aPagar.isNotEmpty()) "${aPagar.size} pagados, " else "") + (if (cuotasNuevas.isNotEmpty()) "${cuotasNuevas.size} cuotas cargadas y " else "") + "cuentas reajustadas")
                    }, modifier = Modifier.weight(1f)) { Text("Reajustar") }
                }
            }
            else -> {
                Titulo("✅ Listo")
                Text("Tus cuentas quedaron igual que en Mercado Pago. Lo que anotaste ya se descontó de tus días.", color = k.texto)
                Button(onClick = alCerrar, Modifier.fillMaxWidth()) { Text("Cerrar") }
            }
        }
    }
}

/** Para un gasto grande: ¿lo dejás en este mes o lo pagás con el aguinaldo ("Se lo debo al mes")? */
@Composable
private fun EleccionAguinaldo(conAguinaldo: Boolean, alCambiar: (Boolean) -> Unit) {
    val k = LocalColores.current
    Column(Modifier.padding(start = 48.dp, bottom = 4.dp)) {
        Text("Gasto grande: ¿cómo lo pagás?", fontSize = 12.sp, color = k.naranja, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(!conAguinaldo, { alCambiar(false) }, label = { Text("Este mes", fontSize = 13.sp) })
            FilterChip(conAguinaldo, { alCambiar(true) }, label = { Text("Con el aguinaldo", fontSize = 13.sp) })
        }
        if (conAguinaldo) Text("Queda en \"Se lo debo al mes\" (Mi sueldo): cuando cobres el aguinaldo, lo devolvés y la plata vuelve a tus días.",
            fontSize = 11.sp, color = k.suave)
    }
}

/** Debajo de cada gasto de la captura: ¿lo anoto como nuevo (y con qué nombre) o ya lo anotaste con otro nombre? */
@Composable
private fun QueEs(m: MovMP, cuota: LeerMP.CuotaMP?, modo: String, alModo: (String) -> Unit, nombre: String, alNombre: (String) -> Unit,
                  recordar: Boolean, alRecordar: (Boolean) -> Unit,
                  candidatos: List<LeerMP.Candidato>, elegido: LeerMP.Candidato?, alElegir: (LeerMP.Candidato) -> Unit) {
    val k = LocalColores.current
    Column(Modifier.padding(start = 48.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("¿Qué es esto?", fontSize = 12.sp, color = k.suave, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (cuota != null) FilterChip(modo == "cuota", { alModo("cuota") }, label = { Text("Es una cuota", fontSize = 13.sp) })
            FilterChip(modo == "nuevo", { alModo("nuevo") }, label = { Text("Anotar nuevo", fontSize = 13.sp) })
            FilterChip(modo == "ya", { alModo("ya") }, label = { Text("Ya lo anoté", fontSize = 13.sp) })
        }
        if (modo == "cuota" && cuota != null) {
            Text("Cuota ${cuota.actual} de ${cuota.total}: la cargo en Mis cuotas como gasto importante de ${dinero(Math.abs(m.monto))} por mes y queda pagada. " +
                "Los meses que vienen la reconozco sola.", fontSize = 12.sp, color = k.texto)
            OutlinedTextField(nombre, alNombre, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Nombre de la compra (ej.: Farmacia Santa Ana)") })
            if (nombre.trim() != m.nombre) Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { alRecordar(!recordar) }) {
                Checkbox(recordar, alRecordar)
                Text("Recordar: \"${cuota.limpio}\" es \"${nombre.trim()}\"", fontSize = 12.sp, color = k.texto)
            }
        } else if (modo != "ya") {
            OutlinedTextField(nombre, alNombre, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Nombre en Mi plata (ej.: Peluquería)") })
            if (nombre.trim() != m.nombre) Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { alRecordar(!recordar) }) {
                Checkbox(recordar, alRecordar)
                Text("Recordar: \"${m.nombre}\" es \"${nombre.trim()}\"", fontSize = 12.sp, color = k.texto)
            }
        } else {
            if (candidatos.isEmpty()) Text("No encontré nada parecido anotado cerca de esa fecha. Si no está, elegí \"Anotar nuevo\".",
                fontSize = 12.sp, color = k.naranja)
            else Text("¿Con cuál lo anotaste?", fontSize = 12.sp, color = k.suave)
            candidatos.forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { alElegir(c) }) {
                    RadioButton(elegido?.id == c.id, { alElegir(c) })
                    Column(Modifier.weight(1f)) {
                        Text(c.texto, fontSize = 14.sp, color = k.texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (c.fijo != null) "Gasto importante" + (if (c.fijo.planId != null) " (plan)" else "") else c.fecha?.let { Fechas.diaYMes(it) } ?: "") +
                            (if (c.marcaPagado) " · se marca pagado" else ""), fontSize = 11.sp, color = k.suave)
                    }
                    Text(dinero(c.monto), fontSize = 13.sp, color = k.texto)
                }
            }
            if (elegido == null && candidatos.isNotEmpty()) Text("Elegí uno; si no, este movimiento no se toca.", fontSize = 11.sp, color = k.suave)
            if (elegido != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { alRecordar(!recordar) }) {
                Checkbox(recordar, alRecordar)
                Text("Recordar para la próxima", fontSize = 12.sp, color = k.texto)
            }
        }
    }
}

/** " · cuota 2 de 4" si Mercado Pago dice qué cuota es (o el gasto importante está en cuotas). */
private fun textoCuota(r: LeerMP.Reconocido): String =
    r.cuota?.let { " · cuota ${it.actual} de ${it.total}" } ?: r.fijo.cuotas?.let { " · cuota ${it.actual} de ${it.total}" } ?: ""
