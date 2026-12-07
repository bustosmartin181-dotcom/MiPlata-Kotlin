package com.miplata.kotlin.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.datos.NubeSuper
import com.miplata.kotlin.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* 🛒 Lista del súper: "Para comprar" y "Hay en casa", compartida con Mariela.
   En el súper vas tildando; con la foto del ticket se cargan los precios; al terminar, lo comprado pasa a "Hay en casa"
   y (si querés) se anota el gasto con la ventanita de siempre. */

private fun idNuevo() = System.currentTimeMillis().toString(36) + (1000..9999).random().toString(36)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HojaSuper(almacen: Almacen, alCerrar: () -> Unit, alAnotarGasto: (Double) -> Unit, alCompartir: (String) -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var s by remember { mutableStateOf(Super.desde(almacen.crudo)) }
    var pestana by remember { mutableIntStateOf(if (Super.desde(almacen.crudo).paraComprar.isEmpty() && Super.desde(almacen.crudo).vivos.isNotEmpty()) 1 else 0) }
    var texto by remember { mutableStateOf("") }
    var nube by remember { mutableStateOf("") }               // estado de la sincronización con Mariela
    var sincronizando by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Producto?>(null) }
    var leyendo by remember { mutableStateOf(false) }
    var lectura by remember { mutableStateOf<LecturaTicket?>(null) }
    var fallaFoto by remember { mutableStateOf<String?>(null) }
    var totalTicket by remember { mutableStateOf<Double?>(null) }
    var terminando by remember { mutableStateOf(false) }
    var elegirFoto by remember { mutableStateOf(false) }
    var verPrecios by remember { mutableStateOf(false) }
    var resumenTicket by remember { mutableStateOf<List<Pair<Producto, CambioPrecio?>>?>(null) }

    fun sincronizar() {
        if (s.codigo.isBlank() || sincronizando) return
        sincronizando = true
        alcance.launch {
            val r = runCatching { withContext(Dispatchers.IO) { NubeSuper.sincronizar(s) } }
            sincronizando = false
            r.onSuccess { nueva ->
                /* lo que cambiaste mientras se sincronizaba no se pierde: de cada producto gana lo más nuevo */
                val junta = s.juntar(nueva.productos)
                s = junta; almacen.guardarSuper(junta)
                nube = "✓ Al día con Mariela"
                if (junta.productos != nueva.productos) sincronizar()
            }.onFailure { nube = "Sin internet: se guarda en el teléfono y se comparte cuando haya señal" }
        }
    }
    fun guardar(nueva: Super) { s = nueva; almacen.guardarSuper(nueva); sincronizar() }
    fun ahora() = System.currentTimeMillis()

    /* Mientras la lista está abierta, cada 15 segundos trae lo que anotó Mariela */
    LaunchedEffect(s.codigo) { while (s.codigo.isNotBlank()) { sincronizar(); delay(15_000) } }

    /* Foto del ticket: se lee en el teléfono, sin internet */
    fun leerTicket(uri: android.net.Uri) {
        leyendo = true
        alcance.launch {
            val r = runCatching { withContext(Dispatchers.IO) {
                val piezas = com.miplata.kotlin.foto.LectorFoto.piezasTicket(ctx, uri)
                LeerTicket.leer(piezas) to LeerTicket.renglones(piezas).joinToString("\n")
            } }
            leyendo = false
            r.onSuccess { (l, crudo) ->
                if (l.renglones.isEmpty()) fallaFoto = "No encontré productos con precio en la foto. Probá otra: derecha, con buena luz y que se vea toda la hoja.\n\n" + crudo.take(1500)
                else { lectura = l; totalTicket = l.total }
            }.onFailure { e -> fallaFoto = "No pude leer la foto (${e.javaClass.simpleName}). Probá de nuevo o desde la galería." }
        }
    }
    val archivo = remember { java.io.File(ctx.cacheDir, "ticket.jpg") }
    val uriFoto = remember { androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".archivos", archivo) }
    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) leerTicket(uriFoto) }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) leerTicket(u) }

    Hoja(alCerrar, "🛒 Lista del súper", accion = {
        if (s.codigo.isNotBlank()) IconButton(onClick = { sincronizar() }) {
            if (sincronizando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Outlined.Sync, "Actualizar", tint = k.verde)
        }
    }) {
        /* Compartir con Mariela */
        if (s.codigo.isBlank()) Tarjeta(color = k.verdeClaro) {
            Text("👥 Compartila con Mariela", fontWeight = FontWeight.Bold, color = k.texto)
            Text("Ella anota desde su teléfono lo que falta y vos lo ves acá al momento (y al revés).", fontSize = 13.sp, color = k.suave)
            Button(onClick = {
                val nueva = s.copy(codigo = Super.codigoNuevo()); guardar(nueva)
                alCompartir("🛒 Nuestra lista del súper: anotá acá lo que falta en casa y lo veo en mi teléfono.\n" +
                    "Abrí el link y en Chrome tocá ⋮ → \"Agregar a pantalla principal\" para tenerla como app:\n${NubeSuper.PAGINA}#${nueva.codigo}")
            }, Modifier.fillMaxWidth()) { Text("Mandarle el link por WhatsApp") }
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (nube.isBlank()) "👥 Compartida con Mariela" else nube, Modifier.weight(1f), fontSize = 12.sp, color = k.suave)
            TextButton(onClick = { alCompartir("🛒 Nuestra lista del súper:\n${NubeSuper.PAGINA}#${s.codigo}") }) { Text("Link", fontSize = 13.sp) }
        }

        /* Las dos solapas */
        Row(Modifier.fillMaxWidth().background(k.linea, RoundedCornerShape(12.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Para comprar (${s.paraComprar.size})", "Hay en casa (${s.enCasa.size})").forEachIndexed { i, t ->
                Box(Modifier.weight(1f).background(if (pestana == i) k.tarjeta else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable { pestana = i }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text(t, fontWeight = if (pestana == i) FontWeight.Bold else FontWeight.Normal, color = if (pestana == i) k.texto else k.suave, fontSize = 14.sp)
                }
            }
        }

        /* 📈 Mis precios: lo que fue saliendo cada cosa en los tickets */
        if (s.conPrecio.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            AssistChip(onClick = { verPrecios = true }, label = { Text("📈 Mis precios (${s.conPrecio.size})", fontSize = 13.sp) })
            Spacer(Modifier.width(8.dp))
            if (pestana == 0 && s.paraComprar.isNotEmpty() && s.costoLista > 0)
                Text("🧮 Esta lista ≈ ${dinero(s.costoLista)}" + if (s.sinPrecioEnLista > 0) " (+${s.sinPrecioEnLista} sin precio)" else "",
                    Modifier.weight(1f), fontSize = 12.sp, color = k.suave)
        }

        if (pestana == 0) {
            if (s.paraComprar.isEmpty()) Text("No falta nada. Cuando algo se termine, tocá \"Se acabó\" en Hay en casa o escribilo abajo.", color = k.suave, fontSize = 14.sp)
            s.paraComprar.forEach { p ->
                Row(Modifier.fillMaxWidth().clickable { guardar(s.tildar(p.id, !p.tilde, ahora())) }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(p.tilde, { guardar(s.tildar(p.id, it, ahora())) })
                    Column(Modifier.weight(1f)) {
                        Text(p.n, color = if (p.tilde) k.suave else k.texto, textDecoration = if (p.tilde) TextDecoration.LineThrough else null, fontSize = 16.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.texto(p.comprar) + if (p.precio > 0) " · ≈ ${dinero(p.precio)} c/u" else "", fontSize = 12.sp, color = k.suave)
                            s.cambio(p.id)?.let { c -> Spacer(Modifier.width(6.dp)); EtiquetaCambio(c) }
                        }
                    }
                    Cantidad(p.comprar, p, { guardar(s.ponerComprar(p.id, it, ahora())) })
                    IconButton(onClick = { editando = p }) { Icon(Icons.Outlined.MoreVert, "Más", tint = k.suave) }
                }
                HorizontalDivider(color = k.linea)
            }
        } else {
            if (s.enCasa.isEmpty()) Text("Anotá lo que tenés en la alacena (ej.: \"arroz 2 paquetes\"). Cuando se termine, tocás \"Se acabó\".", color = k.suave, fontSize = 14.sp)
            s.enCasa.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { editando = p }) {
                        Text(p.n, color = if (p.hay > 0) k.texto else k.suave, fontSize = 16.sp)
                        Text(p.texto(p.hay), fontSize = 12.sp, color = k.suave)
                    }
                    Cantidad(p.hay, p, { guardar(s.ponerHay(p.id, it, ahora())) })
                    if (!p.enLista) AssistChip(onClick = { guardar(s.seAcabo(p.id, ahora())) }, label = { Text("Se acabó", fontSize = 12.sp) },
                        colors = AssistChipDefaults.assistChipColors(labelColor = k.naranja))
                    else Text(" 🛒", fontSize = 16.sp)
                }
                HorizontalDivider(color = k.linea)
            }
        }

        /* Agregar escribiendo (el teclado del teléfono tiene micrófono para dictar) */
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(texto, { texto = it }, Modifier.weight(1f), singleLine = true,
                placeholder = { Text(if (pestana == 0) "Ej: arroz 2 paquetes de 1 kg" else "Ej: aceite 1 botella de 1,5 L") })
            FilledTonalIconButton(onClick = {
                if (texto.isNotBlank()) { guardar(if (pestana == 0) s.agregar(texto, ahora(), idNuevo()) else s.agregarEnCasa(texto, ahora(), idNuevo())); texto = "" }
            }, Modifier.size(52.dp)) { Icon(Icons.Outlined.Add, "Agregar") }
        }
        val deSiempre = s.vivos.filter { it.siempre && !it.enLista }
        if (pestana == 0 && deSiempre.isNotEmpty()) {
            Text("De siempre", fontSize = 12.sp, color = k.suave)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                deSiempre.forEach { p -> SuggestionChip(onClick = { guardar(s.agregar(p.n, ahora(), p.id)) }, label = { Text("+ " + p.n) }) }
            }
        }

        if (pestana == 0 && s.paraComprar.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = k.linea)
            if (s.enChanguito.isNotEmpty() && s.totalEstimado > 0)
                Text("En el changuito: ${s.enChanguito.size} · ≈ ${dinero(s.totalEstimado)}", color = k.suave, fontSize = 13.sp)
            OutlinedButton(onClick = { elegirFoto = true }, Modifier.fillMaxWidth(), enabled = !leyendo) {
                if (leyendo) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text("Leyendo el ticket…") }
                else { Icon(Icons.Outlined.DocumentScanner, null); Spacer(Modifier.width(8.dp)); Text("Escanear ticket") }
            }
            Button(onClick = { terminando = true }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Check, null); Spacer(Modifier.width(8.dp)); Text("Terminé la compra") }
        }
    }

    if (elegirFoto) AlertDialog(onDismissRequest = { elegirFoto = false }, title = { Text("Foto del ticket") },
        text = { Text("Apoyá la hoja en la mesa, sacala derecha y con buena luz, que entre entera. Se lee en el teléfono, sin internet.") },
        confirmButton = { TextButton(onClick = { elegirFoto = false; runCatching { camara.launch(uriFoto) } }) { Text("📷 Sacar foto") } },
        dismissButton = { TextButton(onClick = { elegirFoto = false; galeria.launch("image/*") }) { Text("🖼️ De la galería") } })

    fallaFoto?.let { m -> AlertDialog(onDismissRequest = { fallaFoto = null }, title = { Text("Ticket") }, text = { Text(m, fontSize = 13.sp) },
        confirmButton = { TextButton(onClick = { fallaFoto = null }) { Text("Entendido") } },
        dismissButton = { TextButton(onClick = { fallaFoto = null; alCompartir("Lo que leyó Mi plata del ticket:\n$m") }) { Text("Compartir") } }) }

    lectura?.let { l -> DialogoTicket(l, s.vivos, alCerrar = { lectura = null }) { asignados, nuevos ->
        val hoy = Fechas.hoy()
        var n = s.aplicarTicket(asignados, hoy, ahora())
        nuevos.forEach { (r, nombre) -> n = n.nuevoDelTicket(r, nombre, hoy, ahora(), idNuevo()) }
        guardar(n); lectura = null
        /* 📈 Qué precios se guardaron y cuáles subieron o bajaron */
        val vistos = n.vivos.filter { n.preciosDe(it.id).lastOrNull()?.fecha == hoy }
        if (vistos.isNotEmpty()) resumenTicket = vistos.map { it to n.cambio(it.id) }
    } }

    if (verPrecios) DialogoMisPrecios(s, alCerrar = { verPrecios = false })

    resumenTicket?.let { lista -> DialogoResumenPrecios(lista, alVer = { resumenTicket = null; verPrecios = true }, alCerrar = { resumenTicket = null }) }

    editando?.let { p -> DialogoProducto(p, s.preciosDe(p.id), s.cambio(p.id), alCerrar = { editando = null },
        alGuardar = { nombre, envase, tam, siempre -> guardar(s.renombrar(p.id, nombre, envase, tam, ahora()).deSiempre(p.id, siempre, ahora())); editando = null },
        alSacar = if (p.enLista) ({ guardar(s.sacarDeLista(p.id, ahora())); editando = null }) else null,
        alBorrar = { guardar(s.borrar(p.id, ahora())); editando = null }) }

    if (terminando) {
        val estimado = totalTicket ?: s.totalEstimado
        var total by remember { mutableStateOf(if (estimado > 0) Math.round(estimado).toString() else "") }
        AlertDialog(onDismissRequest = { terminando = false }, title = { Text("¿Terminaste la compra?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (s.enChanguito.isEmpty()) "No tildaste nada todavía." else
                    "Lo tildado (${s.enChanguito.size}) pasa a \"Hay en casa\". Lo que no tildaste queda en la lista para la próxima.", fontSize = 14.sp)
                OutlinedTextField(total, { total = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Total del ticket") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            } },
            confirmButton = { TextButton(onClick = {
                val t = aNumero(total); guardar(s.terminarCompra(ahora())); terminando = false; totalTicket = null
                if (t > 0) alAnotarGasto(t)
            }) { Text("Anotar el gasto") } },
            dismissButton = { TextButton(onClick = { guardar(s.terminarCompra(ahora())); terminando = false; totalTicket = null }) { Text("Sin anotar") } })
    }
}

/** − 2 paquetes + : tocando los botones cambia de a 1 (o de a medio si es por kilo). */
@Composable
private fun Cantidad(n: Double, p: Producto, alCambiar: (Double) -> Unit) {
    val k = LocalColores.current
    val paso = if (Super.normal(p.unidad) in setOf("kg", "kilo", "kilos", "l", "lt", "litro", "litros")) 0.5 else 1.0
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("−", Modifier.clickable { alCambiar((n - paso).coerceAtLeast(0.0)) }.padding(horizontal = 10.dp, vertical = 6.dp), color = k.verde, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(Super.cantidad(n), Modifier.widthIn(min = 18.dp), color = k.texto, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text("+", Modifier.clickable { alCambiar(n + paso) }.padding(horizontal = 10.dp, vertical = 6.dp), color = k.verde, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DialogoProducto(p: Producto, precios: List<PrecioVisto>, cambio: CambioPrecio?, alCerrar: () -> Unit, alGuardar: (String, String, String, Boolean) -> Unit, alSacar: (() -> Unit)?, alBorrar: () -> Unit) {
    var nombre by remember { mutableStateOf(p.n) }
    var envase by remember { mutableStateOf(p.unidad) }
    var tam by remember { mutableStateOf(p.tam) }
    var siempre by remember { mutableStateOf(p.siempre) }
    var borrar by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = alCerrar, title = { Text(p.n) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true)
            OutlinedTextField(envase, { envase = it }, label = { Text("Cómo viene (paquete, botella, sachet…)") }, singleLine = true)
            OutlinedTextField(tam, { tam = it }, label = { Text("De cuánto (1 kg, 500 g, 1,5 L…)") }, singleLine = true)
            Text("Se ve así: " + Super.textoCantidad(2.0, Super.singular(envase), Super.tamano(tam) ?: tam.trim()), fontSize = 13.sp, color = LocalColores.current.suave)
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(siempre, { siempre = it }); Text("De siempre (atajo para sumarlo rápido)") }
            if (p.precio > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Último precio: ${dinero(p.precio)} c/u (${Fechas.diaYMes(p.fechaPrecio.ifBlank { Fechas.hoy() })})", fontSize = 13.sp)
                cambio?.let { Spacer(Modifier.width(6.dp)); EtiquetaCambio(it) }
            }
            if (precios.size > 1) Text("Antes: " + precios.dropLast(1).takeLast(4).reversed().joinToString(" · ") { "${dinero(it.precio)} (${Fechas.diaYMes(it.fecha)})" },
                fontSize = 12.sp, color = LocalColores.current.suave)
            alSacar?.let { TextButton(onClick = it) { Text("Sacar de la lista (no hace falta comprar)") } }
            TextButton(onClick = { if (borrar) alBorrar() else borrar = true }) { Text(if (borrar) "Tocá otra vez para borrarlo" else "Borrar producto", color = LocalColores.current.rojo) }
        } },
        confirmButton = { TextButton(onClick = { alGuardar(nombre, envase, tam, siempre) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}

/** Lo que leyó del ticket: cada renglón con el producto de tu lista que le corresponde (lo podés cambiar). */
@Composable
private fun DialogoTicket(l: LecturaTicket, productos: List<Producto>, alCerrar: () -> Unit,
                          alConfirmar: (List<Pair<String, RenglonTicket>>, List<Pair<RenglonTicket, String>>) -> Unit) {
    val k = LocalColores.current
    val NINGUNO = "-"; val NUEVO = "+"
    val eleccion = remember { mutableStateListOf<String>().apply { addAll(LeerTicket.emparejar(l.renglones, productos).map { it ?: NINGUNO }) } }
    val suma = l.renglones.sumOf { it.precio }
    AlertDialog(onDismissRequest = alCerrar, title = { Text("Lo que leí del ticket") },
        text = { Column(Modifier.heightIn(max = 460.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Revisá a qué producto de tu lista corresponde cada renglón. Lo que corrijas lo aprendo para la próxima.", fontSize = 13.sp, color = k.suave)
            l.renglones.forEachIndexed { i, r ->
                var menu by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().background(k.linea.copy(alpha = 0.4f), RoundedCornerShape(10.dp)).padding(8.dp)) {
                    Row { Text(r.texto, Modifier.weight(1f), fontSize = 12.sp, color = k.suave)
                        Text(dinero(r.precio) + if (r.cant != 1.0) " (${Super.cantidad(r.cant)})" else "", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = k.texto) }
                    Box {
                        val e = eleccion[i]
                        Text(when (e) { NINGUNO -> "✖ No es de la lista"; NUEVO -> "➕ Agregar como nuevo"; else -> "✓ " + (productos.firstOrNull { it.id == e }?.n ?: "") } + "  ▾",
                            Modifier.clickable { menu = true }.padding(vertical = 4.dp), color = if (e == NINGUNO) k.suave else k.verde, fontWeight = FontWeight.SemiBold)
                        DropdownMenu(menu, { menu = false }) {
                            productos.forEach { p -> DropdownMenuItem(text = { Text(p.n) }, onClick = { eleccion[i] = p.id; menu = false }) }
                            DropdownMenuItem(text = { Text("➕ Agregar como nuevo") }, onClick = { eleccion[i] = NUEVO; menu = false })
                            DropdownMenuItem(text = { Text("✖ No es de la lista") }, onClick = { eleccion[i] = NINGUNO; menu = false })
                        }
                    }
                }
            }
            Text("Suma de los renglones: ${dinero(suma)}" + (l.total?.let { "\nTotal del ticket: ${dinero(it)}" } ?: ""), fontSize = 13.sp, color = k.texto)
            if (l.total != null && Math.abs(l.total - suma) > 1) Text("⚠️ No coinciden: puede que algún renglón no se haya leído bien.", fontSize = 12.sp, color = k.naranja)
        } },
        confirmButton = { TextButton(onClick = {
            val asignados = l.renglones.indices.filter { eleccion[it] != NINGUNO && eleccion[it] != NUEVO }.map { eleccion[it] to l.renglones[it] }
            val nuevos = l.renglones.indices.filter { eleccion[it] == NUEVO }.map { l.renglones[it] to l.renglones[it].texto.lowercase().replaceFirstChar { c -> c.uppercase() } }
            alConfirmar(asignados, nuevos)
        }) { Text("Listo") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}

/** "↑ 8 %" en rojo si subió, "↓ 5 %" en verde si bajó, "= igual" si no cambió. */
@Composable
private fun EtiquetaCambio(c: CambioPrecio, conMes: Boolean = false) {
    val k = LocalColores.current
    val pct = Math.round(Math.abs(c.porcentaje))
    val (txt, color) = when {
        c.subio -> "↑ $pct %" to k.rojo
        c.bajo -> "↓ $pct %" to k.verde
        else -> "= igual" to k.suave
    }
    Text(txt + if (conMes) " vs ${Fechas.diaYMes(c.antes.fecha)}" else "", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
}

/** 📈 Mis precios: cada producto con su último precio y cómo cambió; tocándolo ves todos los precios que tuvo. */
@Composable
private fun DialogoMisPrecios(s: Super, alCerrar: () -> Unit) {
    val k = LocalColores.current
    var abierto by remember { mutableStateOf<String?>(null) }
    val lista = s.conPrecio
    val subieron = lista.count { s.cambio(it.id)?.subio == true }
    val bajaron = lista.count { s.cambio(it.id)?.bajo == true }
    AlertDialog(onDismissRequest = alCerrar, title = { Text("📈 Mis precios") },
        text = { Column(Modifier.heightIn(max = 480.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Se guardan solos cada vez que escaneás un ticket. La flechita compara con el último precio del mes anterior.", fontSize = 12.sp, color = k.suave)
            if (subieron + bajaron > 0) Text("↑ Subieron $subieron   ↓ Bajaron $bajaron", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = k.texto)
            lista.forEach { p ->
                val h = s.preciosDe(p.id)
                val ult = h.last()
                Column(Modifier.fillMaxWidth().clickable { abierto = if (abierto == p.id) null else p.id }
                    .background(k.linea.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.n, Modifier.weight(1f), color = k.texto, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(dinero(ult.precio), color = k.texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("c/u · ${Fechas.diaYMes(ult.fecha)}" + if (h.size > 1) " · ${h.size} precios ▾" else "", Modifier.weight(1f), fontSize = 12.sp, color = k.suave)
                        s.cambio(p.id)?.let { EtiquetaCambio(it, conMes = true) }
                    }
                    if (abierto == p.id) h.reversed().forEach { v ->
                        Row { Text(Fechas.diaYMes(v.fecha) + "/" + v.fecha.take(4).takeLast(2), Modifier.weight(1f), fontSize = 13.sp, color = k.suave)
                            Text(dinero(v.precio), fontSize = 13.sp, color = k.texto) }
                    }
                }
            }
        } },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } })
}

/** Después de escanear: cuántos precios se guardaron y qué subió o bajó. */
@Composable
private fun DialogoResumenPrecios(lista: List<Pair<Producto, CambioPrecio?>>, alVer: () -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val subieron = lista.filter { it.second?.subio == true }
    val bajaron = lista.filter { it.second?.bajo == true }
    AlertDialog(onDismissRequest = alCerrar, title = { Text("📈 Precios guardados: ${lista.size}") },
        text = { Column(Modifier.heightIn(max = 400.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (subieron.isEmpty() && bajaron.isEmpty()) Text("Ninguno cambió de precio respecto de la última compra (o es la primera vez que los guardo).", fontSize = 14.sp, color = k.suave)
            if (subieron.isNotEmpty()) { Text("↑ Subieron", fontWeight = FontWeight.Bold, color = k.rojo)
                subieron.forEach { (p, c) -> Text("${p.n}: ${dinero(c!!.antes.precio)} → ${dinero(c.ahora.precio)} (+${Math.round(c.porcentaje)} %)", fontSize = 13.sp, color = k.texto) } }
            if (bajaron.isNotEmpty()) { Text("↓ Bajaron", fontWeight = FontWeight.Bold, color = k.verde)
                bajaron.forEach { (p, c) -> Text("${p.n}: ${dinero(c!!.antes.precio)} → ${dinero(c.ahora.precio)} (${Math.round(c.porcentaje)} %)", fontSize = 13.sp, color = k.texto) } }
        } },
        confirmButton = { TextButton(onClick = alVer) { Text("Ver Mis precios") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Listo") } })
}
