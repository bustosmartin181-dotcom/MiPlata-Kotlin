package com.miplata.kotlin

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.aviso.AvisoReserva
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Nucleo
import com.miplata.kotlin.nucleo.num
import kotlinx.serialization.json.JsonPrimitive
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.hayCompraTaller
import com.miplata.kotlin.nucleo.esCompraDesayuno
import com.miplata.kotlin.nucleo.favoresTaller
import com.miplata.kotlin.nucleo.Taller
import com.miplata.kotlin.nucleo.Movimiento
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.ui.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var almacen: Almacen
    private var enSegundoPlanDesde = 0L
    /** Bloqueada con PIN: al abrir, y si estuvo más de un minuto en segundo plano. */
    val bloqueada = mutableStateOf(false)
    /** color y modo (claro/oscuro/auto) del tema elegido */
    val apariencia = mutableStateOf("verde" to "auto")
    /** Se tocó el aviso del taller: abrir la ventanita en modo Taller */
    val pedidoTaller = mutableStateOf(false)

    private fun pidePin() = almacen.estado?.let { it.pin.isNotEmpty() && it.pinApp } ?: false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        almacen = Almacen(applicationContext)
        com.miplata.kotlin.ui.Bordes.cargar(applicationContext)
        com.miplata.kotlin.ui.Estilo.cargar(applicationContext)
        bloqueada.value = pidePin()
        almacen.estado?.let { apariencia.value = it.color to it.tema }
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        if (intent?.getBooleanExtra(com.miplata.kotlin.aviso.AvisoTaller.EXTRA_ABRIR, false) == true) pedidoTaller.value = true
        setContent { TemaMiPlata(apariencia.value.first, apariencia.value.second) { App(almacen, version, bloqueada, pedidoTaller) { apariencia.value = it } } }
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(com.miplata.kotlin.aviso.AvisoTaller.EXTRA_ABRIR, false)) pedidoTaller.value = true
    }
    override fun onStop() { super.onStop(); enSegundoPlanDesde = System.currentTimeMillis() }
    override fun onStart() {
        super.onStart()
        if (enSegundoPlanDesde > 0 && System.currentTimeMillis() - enSegundoPlanDesde > 60_000 && pidePin()) bloqueada.value = true
    }
}

enum class Pestana(val titulo: String, val icono: ImageVector) {
    HOY("Hoy", Icons.Outlined.Home), PLAN("Plan", Icons.Outlined.ListAlt),
    DIAS("Días", Icons.Outlined.CalendarMonth), AJUSTES("Ajustes", Icons.Outlined.Settings)
}

@Composable
fun App(almacen: Almacen, version: String, bloqueada: MutableState<Boolean>, pedidoTaller: MutableState<Boolean> = mutableStateOf(false),
        alCambiarTema: (Pair<String, String>) -> Unit = {}) {
    val ctx = LocalContext.current
    val k = LocalColores.current
    var vuelta by remember { mutableIntStateOf(0) }          // sube cada vez que cambian los datos
    val estado = remember(vuelta) { almacen.estado }
    val nombre = remember(vuelta) { almacen.crudo?.get("nombre").texto()?.takeIf { it.isNotBlank() } ?: "" }
    var pestana by rememberSaveable { mutableStateOf(Pestana.HOY) }
    var hojaAbierta by remember { mutableStateOf(false) }
    var conDictado by remember { mutableStateOf(false) }           // abrir la ventanita escuchando
    var ordenandoBloques by remember { mutableStateOf(false) }     // ✏️ en Hoy
    var editando by remember { mutableStateOf<Movimiento?>(null) }
    var hojaHoy by remember { mutableStateOf("") }
    var personaAbierta by remember { mutableStateOf<Pair<String, String>?>(null) }   // (fecha, compañero) del taller
    var colaboraAbierta by remember { mutableStateOf(false) }          // "fondo", "cuentas", "pase", "pin"
    var errorPin by remember { mutableStateOf<String?>(null) }
    var irAPeriodoNuevo by remember { mutableStateOf(false) }
    var irAAguinaldo by remember { mutableStateOf(false) }
    var preguntaReparto by remember { mutableStateOf<Long?>(null) }
    /* "¿Es este pago?": ya te entró plata de esa persona por Mercado Pago y la app la había anotado sola */
    var preguntaEntrada by remember { mutableStateOf<Triple<com.miplata.kotlin.datos.Almacen.EntradaSuelta, String, (Boolean) -> Unit>?>(null) }
    var pendientePase by remember { mutableDoubleStateOf(0.0) }
    var pendienteDejar by remember { mutableDoubleStateOf(0.0) }
    val taller = remember(vuelta) { com.miplata.kotlin.nucleo.Taller.de(almacen.crudo) }
    var tallerAlAbrir by remember { mutableStateOf(false) }
    var leyendoFoto by remember { mutableStateOf(false) }
    var montoIni by remember { mutableStateOf("") }
    var partesIni by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var queLlevoIni by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var notaIni by remember { mutableStateOf("") }
    var catIni by remember { mutableStateOf<String?>(null) }
    /** Qué cosas del desayuno se están pagando (para marcarlas como pagadas al anotar). */
    var cosasEnPago by remember { mutableStateOf<Map<String, Map<String, Int>>?>(null) }
    /** Llena la ventanita con los pedidos de hoy: total y lo de cada uno. Con [cosas], solo esa parte de la compra. */
    fun prepararPago(cosas: Set<String>? = null) {
        val hoy = Fechas.hoy()
        val taller = com.miplata.kotlin.nucleo.Taller.de(almacen.crudo)   // siempre lo último guardado (p. ej. recién deshecho)
        val todo = taller.listaCompra(hoy).keys
        val hay = taller.hayCompraDe(hoy, almacen.estado?.hayCompraTaller(hoy) == true)
        val pend = cosas ?: taller.pendientesDe(hoy, hay)
        val dia = taller.pedidosSolo(hoy, pend, hay)
        cosasEnPago = dia
        /* El total es lo que cobró el negocio (si pusiste el total de los sándwiches, ese); la parte de cada uno sale de repartirlo.
           Lo que sobra por redondear al peso queda en tu parte. */
        montoIni = taller.totalDe(hoy, dia).let { if (it > 0) textoMonto(it) else "" }
        partesIni = dia.filterKeys { it != "yo" }.mapValues { textoMonto(taller.costoDe(hoy, it.value)) }
        queLlevoIni = dia.filterKeys { it != "yo" }.mapValues { taller.texto(it.value) }
        notaIni = if (pend.size < todo.size || hay) dia.values.flatMap { it.keys }.toSortedSet().joinToString(", ") else ""
    }
    /** El + abre en modo Taller solo si es la hora de comprar para los muchachos */
    fun abrirAnotar(dictar: Boolean = false) {
        editando = null; conDictado = dictar
        tallerAlAbrir = !dictar && taller.enVentana(Fechas.hoy(), horaAhora()) && almacen.estado?.demo != true
        if (tallerAlAbrir) prepararPago() else { montoIni = ""; partesIni = emptyMap(); queLlevoIni = emptyMap(); notaIni = ""; catIni = null; cosasEnPago = null }
        hojaAbierta = true
    }
    /** Desayuno / merienda: pedidos, lista para comprar y "Ya pagué" */
    fun abrirTaller() { hojaAbierta = false; pestana = Pestana.HOY; hojaHoy = "pedidos" }
    fun pagarTaller(cosas: Set<String>? = null) { hojaHoy = ""; editando = null; conDictado = false; tallerAlAbrir = true; prepararPago(cosas); hojaAbierta = true }
    fun aviso(t: String) = Toast.makeText(ctx, t, Toast.LENGTH_SHORT).show()

    /* "Me lo pagaron": lo que te entregó paga sus deudas (esta primero); lo que sobra, a su favor o vuelto */
    fun nombreDe(tp: String) = Taller.de(almacen.crudo).muchachos.firstOrNull { it.id == tp }?.mostrar ?: ""
    /** Lo que te entregó un compañero: si fue parte y parte, primero la transferencia y después el efectivo
        (así, si sobra, el vuelto o lo que queda a favor es en efectivo). */
    fun recibir(tp: String, c: Cobro, dejarAFavor: Boolean, primero: Long? = null, chequear: Boolean = true) {
        /* Si te lo pagó por transferencia y la app ya había anotado sola una entrada suya de Mercado Pago, se pregunta
           si es la misma plata (así no se cuenta dos veces) */
        if (chequear && c.transferencia > 0.005) {
            val mu = Taller.de(almacen.crudo).muchachos.firstOrNull { it.id == tp }
            val e = mu?.let { m -> almacen.entradaMPSuelta { com.miplata.kotlin.aviso.EntradasMP.coincide(it, m.nombre, flexible = true) } }
            if (mu != null && e != null) {
                preguntaEntrada = Triple(e, mu.apodo.ifBlank { mu.nombre }) { usar ->
                    if (usar) {
                        almacen.entradaAFavor(e.id, tp, nombreDe(tp), primero)
                        if (c.enEfectivo > 0.005) almacen.cobrarPersona(tp, nombreDe(tp), c.enEfectivo, true, dejarAFavor, primero = primero)
                        aviso("Listo: usé los ${pesos(e.monto)} que ya te había pasado")
                    } else recibir(tp, c, dejarAFavor, primero, chequear = false)
                    vuelta++
                }
                return
            }
        }
        /* el vuelto sale de la cuenta con la que se lo diste (no siempre es la misma con la que te pagó) */
        val medioVuelto = c.vueltoEfectivo?.let { if (it) com.miplata.kotlin.datos.MEDIO_EFECTIVO else com.miplata.kotlin.datos.MEDIO_MP }
        if (c.transferencia > 0.005) almacen.cobrarPersona(tp, nombreDe(tp), c.transferencia, false,
            dejarAFavor = dejarAFavor || c.enEfectivo > 0.005, primero = primero, medioVuelto = medioVuelto)
        if (c.enEfectivo > 0.005) almacen.cobrarPersona(tp, nombreDe(tp), c.enEfectivo, true, dejarAFavor, primero = primero, medioVuelto = medioVuelto)
        /* si el vuelto ya se descontó antes (cobro "hasta" lo que debía) por el medio equivocado, se pasa de una cuenta a la otra */
        if (c.vueltoCruzado > 0.005) almacen.corregirVuelto(tp, nombreDe(tp), c.vueltoCruzado, c.vueltoEfectivo == true)
    }
    fun cobrarDeuda(id: Long, tp: String?, previo: Boolean, monto: Double, c: Cobro, chequear: Boolean = true) {
        if (tp != null && !previo) recibir(tp, c, c.aFavor, primero = id)
        else {
            /* sin compañero (o del período anterior): se cobra hasta lo que debía, en una o dos partes */
            val pago = c.hasta(monto)
            /* ¿ya te entró por Mercado Pago (anotado solo) de esa persona? Se pregunta si es este pago */
            if (chequear && !previo && pago.transferencia > 0.005) {
                val nota = almacen.estado?.spent?.firstOrNull { it.id == id }?.note ?: ""
                val e = almacen.entradaMPSuelta { com.miplata.kotlin.aviso.EntradasMP.notaEsDe(nota, it) }
                if (e != null) {
                    preguntaEntrada = Triple(e, e.nombre) { usar ->
                        if (usar) {
                            almacen.entradaPagaDeuda(e.id, id)
                            if (pago.enEfectivo > 0.005 && almacen.estado?.spent?.any { it.id == id && it.dev == 1 } == true)
                                almacen.cobrado(id, false, true, pago.enEfectivo)
                            aviso("Listo: usé los ${pesos(e.monto)} que ya te había pasado")
                        } else cobrarDeuda(id, tp, previo, monto, c, chequear = false)
                        vuelta++
                    }
                    return
                }
            }
            if (pago.transferencia > 0.005) almacen.cobrado(id, previo, false, if (pago.transferencia >= monto - 0.005) null else pago.transferencia)
            if (pago.enEfectivo > 0.005) almacen.cobrado(id, previo, true, if (pago.dado >= monto - 0.005 && pago.transferencia < 0.005) null else pago.enEfectivo)
            if (pago.vueltoCruzado > 0.005) almacen.corregirVuelto(null, "", pago.vueltoCruzado, pago.vueltoEfectivo == true)
        }
        vuelta++
        val sobra = c.dado - monto
        aviso(when {
            sobra > 0.005 && c.aFavor -> "Cobrado · le quedan ${pesos(sobra)} a favor 🤝"
            sobra > 0.005 -> "Cobrado · dale ${pesos(sobra)} de vuelto"
            sobra < -0.005 -> "Cobrado · te sigue debiendo ${pesos(-sobra)}"
            else -> if (c.enEfectivo > 0.005 && c.transferencia > 0.005) "¡Cobrado! Parte en efectivo y parte por transferencia"
                else if (c.efectivo) "¡Cobrado en efectivo! 💵" else "¡Cobrado!"
        })
    }

    /* Cada vez que cambian los datos se reprograma el aviso de la noche */
    LaunchedEffect(vuelta) {
        if (runCatching { almacen.aplicarRendimientos() }.getOrDefault(false)) { vuelta++; return@LaunchedEffect }   // rendimientos a Mis cuentas
        runCatching { AvisoReserva.programar(ctx) }
        runCatching { AvisoReserva.programarRecordatorio(ctx) }
        runCatching { com.miplata.kotlin.aviso.AvisoCobro.programar(ctx) }
        runCatching { com.miplata.kotlin.aviso.AvisoTaller.programar(ctx) }
        com.miplata.kotlin.widget.Widget.actualizar(ctx)
        /* la copia automática ya la escribe el Almacén cada vez que guarda un cambio */
    }
    /* Al abrir: cierre nocturno de los días que quedaron sin cerrar (si la app estaba cerrada a medianoche) */
    LaunchedEffect(Unit) { if (almacen.cambiarSiHace { com.miplata.kotlin.nucleo.Periodo.congelarDias(it, Fechas.hoy()) }) vuelta++ }
    LaunchedEffect(Unit) { runCatching { almacen.asegurarCorteFinMes() } }
    LaunchedEffect(Unit) {
        val hayIpc = estado?.items?.any { Ipc.de(it) != null } == true
        val cuando = ctx.getSharedPreferences("ipc", android.content.Context.MODE_PRIVATE).getLong("cuando", 0)
        if (hayIpc && System.currentTimeMillis() - cuando > 2 * 86_400_000L) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Ipc.bajar(ctx) }; vuelta++ }
    }
    LaunchedEffect(estado?.ocultar) { Privacidad.ocultar = estado?.ocultar == true; Privacidad.mostrando = false }
    val prefsCopia = remember { ctx.getSharedPreferences("aviso_copia", android.content.Context.MODE_PRIVATE) }
    var avisoCopiaVersion by remember { mutableIntStateOf(0) }
    fun copiaHecha() { prefsCopia.edit().putLong("ultima", System.currentTimeMillis()).apply(); avisoCopiaVersion++ }
    val exportarExcel = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if (uri != null && estado != null) runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { com.miplata.kotlin.exportar.Exportar.xlsx(com.miplata.kotlin.exportar.Exportar.datos(estado, Fechas.hoy()), it) } }
            .onSuccess { aviso("Excel guardado") }.onFailure { aviso("No pude guardar el Excel") }
    }
    val exportarPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null && estado != null) runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { com.miplata.kotlin.exportar.Exportar.pdf(com.miplata.kotlin.exportar.Exportar.datos(estado, Fechas.hoy()), "Mi plata v$version", it) } }
            .onSuccess { aviso("PDF guardado") }.onFailure { aviso("No pude guardar el PDF") }
    }
    var pidiendoPinOjo by remember { mutableStateOf(false) }
    fun compartirTexto(t: String, paquete: String? = null) {
        val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, t)
        if (paquete != null) i.setPackage(paquete)
        runCatching { ctx.startActivity(if (paquete == null) android.content.Intent.createChooser(i, "Compartir resumen") else i) }
            .onFailure { if (paquete != null) compartirTexto(t) }
    }
    LaunchedEffect(estado?.color, estado?.tema) { estado?.let { alCambiarTema(it.color to it.tema) } }
    val elegirCopia = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) { com.miplata.kotlin.datos.CopiaAutomatica.elegir(ctx, uri); vuelta++
            aviso(if (com.miplata.kotlin.datos.CopiaAutomatica.error(ctx) == null) "Copia automática activada" else "No pude escribir ahí: elegí otro lugar") }
    }
    val pedirNotis = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) aviso("Sin permiso de notificaciones no te puedo avisar. Activalo en Ajustes del teléfono → Apps → Mi plata.")
        vuelta++
    }
    fun asegurarNotis() { if (!AvisoReserva.hayPermiso(ctx) && android.os.Build.VERSION.SDK_INT >= 33) pedirNotis.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
    /* Al abrir: si el aviso de la noche está activo y falta el permiso, pedirlo (si no, el aviso queda mudo) */
    LaunchedEffect(Unit) { if (estado?.modoFondo == true && estado.resAviso) asegurarNotis() }
    fun campo(clave: String, valor: kotlinx.serialization.json.JsonElement) { almacen.cambiarCampo(clave, valor); vuelta++ }
    /* Una sola vez: la tasa ya había bajado sola hoy (19,8% → 18,9%) antes de que existiera el historial de tasas.
       Se anota ese cambio con su fecha, así los días anteriores vuelven a contar con 19,8%. */
    LaunchedEffect(Unit) {
        val pm = ctx.getSharedPreferences("migraciones", android.content.Context.MODE_PRIVATE)
        val e = estado
        if (!pm.getBoolean("tasa_hist_1", false) && e != null) {
            if (e.rendTasas.isEmpty() && Math.abs(e.rendTasa - 18.9) < 0.01 && Fechas.hoy() <= "2026-11-23")
                campo("rendTasas", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonObject(mapOf(
                    "d" to kotlinx.serialization.json.JsonPrimitive("2026-11-20"), "t" to com.miplata.kotlin.nucleo.num(18.9), "a" to com.miplata.kotlin.nucleo.num(19.8))))))
            pm.edit().putBoolean("tasa_hist_1", true).apply()
        }
    }
    /* Tasa de Mercado Pago automática (Mercado Fondo, datos de la CNV): si cambió, se actualiza sola */
    LaunchedEffect(Unit) {
        val e = estado
        if (e != null && (e.rendOn || e.rendDispOn) && e.rendTasaAuto && TasaMP.toca(ctx)) {
            val d = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { TasaMP.bajar(ctx) }
            if (d != null && Math.abs(d.tasa - e.rendTasa) >= 0.05) {
                almacen.cambiarTasa(d.tasa); vuelta++
                aviso("Mercado Pago ahora rinde ${formatoTasa(d.tasa)}%: tasa actualizada")
            }
        }
    }
    fun abrirMP() { if (!MercadoPago.abrir(ctx)) aviso("No encontré la app de Mercado Pago") }

    /* Pagar un gasto importante en Mercado Pago: copia el alias o código, abre MP,
       y al volver pregunta "¿Ya lo pagaste?" (como la app original). */
    var pagando by remember { mutableStateOf<Triple<Int, String, Long>?>(null) }
    var preguntarPago by remember { mutableStateOf<Pair<Int, String>?>(null) }
    fun pagarMP(i: Int) {
        val it = almacen.estado?.items?.getOrNull(i) ?: return
        val dato = it.extra["mp"].texto() ?: it.extra["cod"].texto()
        if (dato != null) { MercadoPago.copiar(ctx, "Mercado Pago", dato); aviso((if (it.extra["mp"] != null) "Alias" else "Código") + " copiado: $dato · pegalo en Mercado Pago") }
        pagando = Triple(i, it.n, System.currentTimeMillis())
        abrirMP()
    }
    val dueño = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(dueño) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME && almacen.recargarSiCambio()) vuelta++   // p. ej. "Ya lo pasé" desde el aviso
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) pagando?.let { (i, n, desde) ->
                if (System.currentTimeMillis() - desde > 2500) { pagando = null
                    val item = almacen.estado?.items?.getOrNull(i)
                    if (item != null && !item.p && item.n == n) preguntarPago = i to n }
            }
        }
        dueño.lifecycle.addObserver(obs); onDispose { dueño.lifecycle.removeObserver(obs) }
    }

    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val texto = runCatching { ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText() }.getOrNull()
            val error = if (texto == null) "No pude abrir el archivo." else almacen.importar(texto)
            if (error == null) { vuelta++; aviso("Datos recuperados") } else aviso(error)
        }
    }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.bufferedWriter().use { it.write(almacen.exportar()) }
        }.onSuccess { aviso("Copia guardada"); ctx.getSharedPreferences("aviso_copia", android.content.Context.MODE_PRIVATE).edit().putLong("ultima", System.currentTimeMillis()).apply() }
            .onFailure { aviso("No pude guardar la copia") }
    }
    /* Demo automática: arranca siempre de los mismos datos de ejemplo y al terminar los deja limpios */
    val alcance = rememberCoroutineScope()
    fun cargarDemo() { almacen.entrarDemo(estadoDemo(almacen.crudo)); hojaAbierta = false; editando = null; hojaHoy = ""; vuelta++ }
    fun reproducirDemo() { alcance.launch {
        val colorAntes = almacen.crudo?.get("color")
        Demo.correr(preparar = { cargarDemo(); pestana = Pestana.HOY },
            guion = { guionMiPlata(AccionesDemo(
                calculo = { almacen.estado?.let { Nucleo.calcular(it, Fechas.hoy()) } },
                ultimoGasto = { almacen.estado?.spent?.maxByOrNull { it.id }?.id },
                borrar = { almacen.borrarMovimiento(it); vuelta++ },
                ajustar = { m -> m.forEach { (k, v) -> almacen.cambiarCampo(k, v) }; vuelta++ },
                hoja = { hojaHoy = it },
                estado = { almacen.estado })) },
            alTerminar = { cargarDemo(); colorAntes?.let { almacen.cambiarCampo("color", it); vuelta++ } })   // datos de ejemplo de nuevo y tu color
    } }
    val abrirImportar = { importar.launch(arrayOf("application/json", "text/plain", "*/*")) }
    val abrirExportar = { exportar.launch("mi-plata-copia-${Fechas.hoy()}.json") }

    /* ---------- Compras del taller ---------- */
    val importarTaller = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val texto = runCatching { ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText() }.getOrNull()
            val nuevo = texto?.let { com.miplata.kotlin.nucleo.Taller.importarCompras(it, taller) }
            if (nuevo == null) aviso("Ese archivo no es una copia de Compras del taller")
            else { almacen.guardarTaller(nuevo); vuelta++; aviso("Listo: ${nuevo.activos.size} muchachos y ${nuevo.precios.size} precios") }
        }
    }
    /** Lee la foto de la planilla en el teléfono (sin internet) y carga el horario del mes. */
    /** Resultado de la última foto: mensaje + lo que leyó el teléfono (para mandármelo si salió mal). */
    var lecturaFoto by remember { mutableStateOf<Pair<String, String>?>(null) }
    fun leerFoto(uri: android.net.Uri) {
        leyendoFoto = true
        alcance.launch {
            val r = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val hoy = java.time.LocalDate.now()
                val piezas = com.miplata.kotlin.foto.LectorFoto.piezas(ctx, uri)
                val crudo = piezas.joinToString("\n") { "${it.texto}\t${it.x.toInt()}\t${it.y.toInt()}" }
                val mes = com.miplata.kotlin.nucleo.LeerPlanilla.leer(piezas).mes ?: hoy.monthValue
                val anio = if (mes < hoy.monthValue - 6) hoy.year + 1 else if (mes > hoy.monthValue + 6) hoy.year - 1 else hoy.year
                val primero = java.time.LocalDate.of(anio, mes, 1)
                val dias = com.miplata.kotlin.nucleo.LeerPlanilla.leer(piezas, primero.lengthOfMonth()).entradas
                Triple(primero, dias.mapKeys { primero.withDayOfMonth(it.key).toString() }.mapValues { com.miplata.kotlin.nucleo.Taller.turnoPorEntrada(it.value) }, crudo)
            } }
            leyendoFoto = false
            r.onSuccess { (primero, h, crudo) ->
                val m = h.values.count { it == "M" }; val t = h.values.count { it == "T" }; val f = h.values.count { it == "F" }
                if (m + t == 0) lecturaFoto = "No pude leer las horas de la planilla, así que no cambié nada. Probá otra foto (derecha, con buena luz, que entre toda la tabla) o tocá cada día." to crudo
                else {
                    val tl = com.miplata.kotlin.nucleo.Taller.de(almacen.crudo); val delMes = primero.toString().take(7)   // la foto nueva reemplaza lo que había de ese mes
                    almacen.guardarTaller(tl.copy(horario = tl.horario.filterKeys { !it.startsWith(delMes) } + h)); vuelta++
                    val faltan = primero.lengthOfMonth() - h.size
                    if (faltan > 0) lecturaFoto = "Leí $m de mañana, $t de tarde y $f francos. No pude leer $faltan días: completalos tocando. Revisá toda la lista." to crudo
                    else aviso("Horario cargado: $m mañana, $t tarde, $f francos. Revisalo.")
                }
            }.onFailure { e -> lecturaFoto = "No pude leer la foto: falló el lector de texto del teléfono. Mientras lo arreglo, cargá los días tocando." to
                ("ERROR: " + e.javaClass.name + ": " + (e.message ?: "") + "\n" + e.stackTraceToString().lines().take(14).joinToString("\n") + "\n" + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + " Android " + android.os.Build.VERSION.RELEASE) }
        }
    }
    lecturaFoto?.let { (msg, crudo) -> AlertDialog(onDismissRequest = { lecturaFoto = null }, title = { Text("Foto de la planilla") },
        text = { Text(msg + "\n\nSi querés que lo mejore, mandale a Claude lo que leyó el teléfono.") },
        confirmButton = { TextButton(onClick = { lecturaFoto = null }) { Text("Entendido") } },
        dismissButton = { TextButton(onClick = { lecturaFoto = null; compartirTexto("Lo que leyó Mi plata de la planilla:\n" + crudo) }) { Text("Compartir el detalle") } }) }
    var elegirFoto by remember { mutableStateOf(false) }
    val archivoFoto = remember { java.io.File(ctx.cacheDir, "planilla.jpg") }
    val uriFoto = remember { androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".archivos", archivoFoto) }
    val sacarFoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) leerFoto(uriFoto) }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) leerFoto(uri) }
    if (elegirFoto) AlertDialog(onDismissRequest = { elegirFoto = false }, title = { Text("Foto de la planilla") },
        text = { Text("Sacala derecha, con buena luz y que se vean todos los días del mes. Se lee en el teléfono, sin internet.") },
        confirmButton = { TextButton(onClick = { elegirFoto = false; runCatching { sacarFoto.launch(uriFoto) }.onFailure { aviso("No pude abrir la cámara") } }) { Text("📷 Sacar foto") } },
        dismissButton = { TextButton(onClick = { elegirFoto = false; galeria.launch("image/*") }) { Text("🖼️ De la galería") } })
    /* Se tocó el aviso del taller */
    LaunchedEffect(pedidoTaller.value) { if (pedidoTaller.value && estado != null) { pedidoTaller.value = false; pestana = Pestana.HOY; abrirTaller() } }

    if (bloqueada.value && estado != null) {
        PantallaBloqueo(errorPin) { pin ->
            val espera = com.miplata.kotlin.datos.Seguridad.segundosDeEspera(ctx)
            when {
                espera > 0 -> errorPin = "Esperá $espera segundos."
                almacen.pinCorrecto(pin) -> { com.miplata.kotlin.datos.Seguridad.limpiarFallos(ctx); errorPin = null; bloqueada.value = false }
                else -> { com.miplata.kotlin.datos.Seguridad.registrarFallo(ctx); errorPin = "PIN incorrecto." }
            }
        }
        return
    }

    Box(Modifier.fillMaxSize().background(k.fondo)) { FondoArgentina() }
    /* Con el cartel "Ayudá al creador" abierto, la app queda borrosa detrás (Android 12 o más nuevo) */
    val borroso by androidx.compose.animation.core.animateDpAsState(if (colaboraAbierta || com.miplata.kotlin.ui.FocoDeuda.abierto) 14.dp else 0.dp, label = "borroso")
    Scaffold(modifier = Modifier.blur(borroso), containerColor = if (k.argentina) androidx.compose.ui.graphics.Color.Transparent else k.fondo, bottomBar = {
        if (estado != null && !Demo.bienvenida) BarraAbajo(pestana, { pestana = it; ordenandoBloques = false }) { abrirAnotar() }
    }) { relleno ->
        Box(Modifier.padding(relleno).fillMaxSize()) {
            if (estado == null || Demo.bienvenida) Bienvenida(abrirImportar) { n, sueldo, ini, fin, gastos ->
                if (Demo.corriendo) { almacen.entrarDemo(estadoDemo(almacen.crudo)); Demo.bienvenida = false; pestana = Pestana.HOY; vuelta++ }
                else { almacen.empezarDeCero(n, sueldo, ini, fin, gastos); vuelta++; aviso("¡Bienvenido a Mi plata!") } }
            else {
                val tocar: (Movimiento) -> Unit = { editando = it; conDictado = false; hojaAbierta = true }
                when (pestana) {
                    Pestana.HOY -> PantallaHoy(estado, nombre.ifEmpty { "Martín" }, tocar,
                        alAbrirFondo = { hojaHoy = "fondo" }, alAbrirCuentas = { hojaHoy = "cuentas" },
                        alYaPase = { pendientePase = it; hojaHoy = "pase" }, alDejarEnDisponible = { pendienteDejar = it; hojaHoy = "dejar" }, alAbrirMP = ::abrirMP,
                        alCobrar = { d, c -> cobrarDeuda(d.id, d.tp, d.previo, d.monto, c) },
                        alDevolviFavor = { d -> almacen.cobrado(d.id, false, d.efectivo); vuelta++; aviso("Listo: se lo devolviste") },
                        alMeLoDejo = { l -> almacen.meLoDejo(l.map { it.id }); vuelta++; aviso("Listo: ${pesos(-l.sumOf { it.monto })} quedan para vos 💵") },
                        alAbrirPersona = { personaAbierta = it.fecha to it.tp },
                        alNoPagaron = { d -> almacen.noPagaron(d.id, d.previo); vuelta++; aviso("Pasó a ser un gasto tuyo") },
                        alPeriodoNuevo = { irAPeriodoNuevo = true; pestana = Pestana.PLAN },
                        alIrAPlan = { pestana = Pestana.PLAN },
                        alOjo = { if (Privacidad.mostrando || estado.pin.isEmpty()) Privacidad.mostrando = !Privacidad.mostrando else pidiendoPinOjo = true },
                        alCompartir = { hojaHoy = "resumen" },
                        alIA = { hojaHoy = "ia" },
                        alAnotar = { abrirAnotar() },
                        alDictar = { abrirAnotar(dictar = true) },
                        taller = taller, alAnotarTaller = { abrirTaller() }, alGuardarTaller = { almacen.guardarTaller(it); vuelta++ },
                        alPlanes = { pestana = Pestana.PLAN }, alCobrarSeccion = { hojaHoy = "cobrar" }, alSuper = { hojaHoy = "super" }, alSueldo = { hojaHoy = "sueldo" }, alReajuste = { hojaHoy = "reajuste" },
                        editandoBloques = ordenandoBloques && !Demo.corriendo,
                        alEditarBloques = { ordenandoBloques = !ordenandoBloques },
                        alTerminarEdicion = { ordenandoBloques = false },
                        alSalirDemo = { almacen.salirDemo(); vuelta++; aviso("Volviste a tus datos") },
                        alReproducirDemo = ::reproducirDemo,
                        avisoCopia = run {
                            val auto = com.miplata.kotlin.datos.CopiaAutomatica.uri(ctx) != null
                            val ultima = maxOf(prefsCopia.getLong("ultima", 0), com.miplata.kotlin.datos.CopiaAutomatica.ultima(ctx))
                            val dias = if (ultima > 0) ((System.currentTimeMillis() - ultima) / 86_400_000L).toInt() else null
                            val pospuesto = System.currentTimeMillis() < prefsCopia.getLong("posponer", 0)
                            avisoCopiaVersion.let { }
                            if (!auto && !pospuesto && !estado.demo && (if (dias == null) estado.spent.size >= 3 else dias >= 7)) ({
                                TarjetaAvisoCopia(dias, alGuardar = { abrirExportar() }, alAutomatica = { elegirCopia.launch("mi-plata-copia-automatica.json") },
                                    alMasTarde = { prefsCopia.edit().putLong("posponer", System.currentTimeMillis() + 3 * 86_400_000L).apply(); avisoCopiaVersion++ })
                            }) else null
                        })
                    Pestana.PLAN -> PantallaPlan(estado, almacen, { vuelta++ }, ::aviso, ::pagarMP, irAPeriodoNuevo, alAbrirPeriodo = { irAPeriodoNuevo = false },
                        abrirAguinaldo = irAAguinaldo, alAbrirAgui = { irAAguinaldo = false })
                    Pestana.DIAS -> PantallaDias(estado, tocar,
                        alObjetivo = { n -> almacen.aplicarObjetivo(n); vuelta++; aviso(if (n > 0) "Listo: tu límite de hoy ahora es ${pesos(n)}" else "Volviste a tu límite normal") },
                        alRecalibrar = { almacen.recalibrar(); vuelta++; aviso("Recalibrado desde hoy") },
                        alQuitarRecal = { almacen.quitarRecalibracion(); vuelta++ })
                    Pestana.AJUSTES -> PantallaAjustes(estado, version, AccionesAjustes(
                        importar = abrirImportar, exportar = abrirExportar,
                        nombre = { campo("nombre", JsonPrimitive(it)); aviso("Guardado") },
                        aviso = { campo("aviso", num(it)) },
                        fondo = { on -> almacen.activarFondo(on); vuelta++; if (on) asegurarNotis() },
                        excesoAparte = { campo("fondoExceso", JsonPrimitive(if (it) "aparte" else "siguiente")) },
                        repartirGastosDesde29 = { on -> almacen.finDeMes(on); vuelta++ },
                        finMesModo = { campo("finMesModo", JsonPrimitive(it)) },
                        finMesNumero = { modo, n -> campo(if (modo == "dias") "finMesN" else "finMesDia", JsonPrimitive(n)) },
                        finMesAviso = { campo("finMesAviso", JsonPrimitive(it)) },
                        sobraReparte = { d -> almacen.sobraSeReparte(d); vuelta++; aviso(when { d == Estado.REPARTE_TODO -> "Todo el mes, lo que te sobre se reparte en los días que quedan"; d > 0 -> "Desde el día $d lo que te sobre se reparte en los días que quedan"; else -> "Reparto apagado: lo que te sobre vuelve a funcionar como antes" }) },
                        fondoPrev = { campo("fondoPrev", num(it)) },
                        avisoReserva = { on -> campo("resAviso", JsonPrimitive(on)); if (on) asegurarNotis() },
                        horaReserva = { campo("resHora", JsonPrimitive(it)); aviso("Te aviso todas las noches a las $it") },
                        probarAviso = { if (!AvisoReserva.hayPermiso(ctx)) asegurarNotis() else { AvisoReserva.probar(ctx) } },
                        pasado = { almacen.fijarPasado(it); vuelta++; aviso("Montos guardados") },
                        rendDisp = { almacen.activarRendDisp(it); vuelta++ },
                        rendFondo = { almacen.activarRendFondo(it); vuelta++ },
                        tasa = { almacen.cambiarTasa(it, auto = false); vuelta++; aviso("Tasa guardada desde hoy (ya no se actualiza sola)") },
                        tasaAuto = { on -> campo("rendTasaAuto", kotlinx.serialization.json.JsonPrimitive(on))
                            if (on) { ctx.getSharedPreferences("tasa_mp", android.content.Context.MODE_PRIVATE).edit().putLong("cuando", 0).apply()
                                aviso("Listo: la tasa se actualiza sola al abrir la app") } },
                        rendEnMP = { campo("rendEnMP", JsonPrimitive(it)) },
                        abrirPin = { hojaHoy = "pin" },
                        copiarAlias = { MercadoPago.copiar(ctx, "Alias", MercadoPago.ALIAS_CREADOR); aviso("Alias copiado: ${MercadoPago.ALIAS_CREADOR} 🙌") },
                        abrirMP = ::abrirMP,
                        abrirTaller = { hojaHoy = "taller" },
                        abrirWebIA = { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://aistudio.google.com/apikey"))) } },
                        avisar = ::aviso,
                        ocultar = { campo("ocultar", JsonPrimitive(it)) },
                        recordatorio = { on -> campo("recOn", JsonPrimitive(on)); if (on) { asegurarNotis(); aviso("Te recuerdo todos los días a las ${estado.recHora}") } },
                        horaRecordatorio = { campo("recHora", JsonPrimitive(it)); aviso("Te recuerdo a las $it") },
                        cobroOn = { on -> campo("cobroOn", JsonPrimitive(on)); if (on) { asegurarNotis(); aviso("Listo: el día que cobrás te pregunto el sueldo nuevo") } },
                        cobroDia = { campo("cobroDia", JsonPrimitive(it)) },
                        cobroHora = { campo("cobroHora", JsonPrimitive(it)); aviso("Te pregunto a las $it") },
                        excel = { exportarExcel.launch("mi-plata-${Fechas.hoy()}.xlsx") },
                        pdf = { exportarPdf.launch("mi-plata-${Fechas.hoy()}.pdf") },
                        copias = (estado.crudo["copias"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? kotlinx.serialization.json.JsonObject)?.get("iso").texto() } ?: emptyList(),
                        restaurarCierre = { i -> if (almacen.cambiarSiHace { com.miplata.kotlin.nucleo.Periodo.restaurarCierre(it, i) }) { vuelta++; aviso("Restaurado") } },
                        reproducirDemo = ::reproducirDemo,
                        demo = { on -> if (on) { almacen.entrarDemo(estadoDemo(almacen.crudo)); pestana = Pestana.HOY; aviso("Modo demo: tus datos quedaron guardados aparte") }
                                       else { almacen.salirDemo(); aviso("Volviste a tus datos") }; vuelta++ },
                        borrarTodo = { pin ->
                            if (estado.pin.isNotEmpty() && !almacen.pinCorrecto(pin)) "PIN incorrecto."
                            else { almacen.borrarTodo(); vuelta++; pestana = Pestana.HOY; aviso("Listo: la app quedó vacía"); null }
                        },
                        tema = { campo("tema", JsonPrimitive(it)) },
                        color = { campo("color", JsonPrimitive(it)) },
                        historial = almacen.diasHistorial(),
                        restaurarDia = { d -> val error = almacen.restaurarDia(d); vuelta++; aviso(error ?: "Listo: volviste a como estaba el ${Fechas.diaYMes(d)}") },
                        copiaElegir = { elegirCopia.launch("mi-plata-copia-automatica.json") },
                        copiaDesactivar = { com.miplata.kotlin.datos.CopiaAutomatica.desactivar(ctx); vuelta++; aviso("Copia automática desactivada") },
                        copiaEstado = {
                            val c = com.miplata.kotlin.datos.CopiaAutomatica
                            c.error(ctx) ?: c.nombre(ctx)?.let { n -> "Se guarda sola en \"$n\"" + (c.ultima(ctx).takeIf { it > 0 }?.let { t ->
                                " · última: " + java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale("es", "AR")).format(java.util.Date(t)) } ?: "") }
                        },
                        pinAlAbrir = { campo("pinApp", JsonPrimitive(it)) },
                        estadoAviso = {
                            (if (AvisoReserva.hayPermiso(ctx)) "Permiso de notificaciones: concedido." else "Falta el permiso de notificaciones: tocá \"Probar aviso\" para darlo.") +
                            (AvisoReserva.proximo(ctx).takeIf { it > 0 }?.let { t -> " Próximo aviso: " +
                                java.text.SimpleDateFormat("EEEE d 'a las' HH:mm", java.util.Locale("es", "AR")).format(java.util.Date(t)) + "." } ?: " No hay aviso programado.") +
                            (if (!AvisoReserva.alarmasExactas(ctx)) " Puede llegar tarde (Android ahorra batería)." else "")
                        },
                    ))
                }
            }
        }
    }

    if (estado != null) {
        val c = remember(vuelta) { Nucleo.calcular(estado, Fechas.hoy()) }
        /* 💰 Día de cobro: a la hora del depósito salta la ventanita del sueldo nuevo (o la del aguinaldo) */
        var reloj by remember { mutableStateOf(java.time.LocalTime.now()) }
        LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); reloj = java.time.LocalTime.now() } }
        val hhmm = "%02d:%02d".format(reloj.hour, reloj.minute)
        val crudoCobro = remember(vuelta, hhmm) { almacen.crudo }
        val cobroInicio = if (hojaHoy.isEmpty() && !Demo.corriendo && !estado.demo) crudoCobro?.let {
            com.miplata.kotlin.nucleo.Cobro.sueldoPendiente(it, Fechas.hoy(), hhmm, System.currentTimeMillis()) } else null
        val aguiPend = if (cobroInicio == null && hojaHoy.isEmpty() && !Demo.corriendo && !estado.demo) crudoCobro?.let {
            com.miplata.kotlin.nucleo.Cobro.aguinaldoPendiente(it, Fechas.hoy(), hhmm) } else null
        preguntaReparto?.let { id ->
            com.miplata.kotlin.ui.HojaRepartirGasto(estado, id,
                alSi = { almacen.marcarReparto(id, true); preguntaReparto = null; vuelta++; aviso("Repartido en los días que quedan") },
                alNo = { almacen.marcarReparto(id, false); preguntaReparto = null; vuelta++ },
                alCerrar = { preguntaReparto = null })
        }
        preguntaEntrada?.let { (e, quien, seguir) ->
            com.miplata.kotlin.ui.HojaEsEstePago(quien, e.monto, e.fecha,
                alSi = { preguntaEntrada = null; seguir(true) }, alNo = { preguntaEntrada = null; seguir(false) },
                alCerrar = { preguntaEntrada = null })
        }
        if (cobroInicio != null) com.miplata.kotlin.ui.HojaCobroSueldo(estado, c, cobroInicio,
            alEmpezar = { sueldo, previo, ini, fin ->
                val terminadas = almacen.periodoNuevoConSueldo(sueldo, previo, ini, fin); vuelta++
                aviso(if (terminadas.isEmpty()) "¡Período nuevo! Cobraste ${pesos(sueldo)}" else "Período nuevo. Terminaste de pagar: " + terminadas.joinToString(", "))
            },
            alTodaviaNo = { almacen.cobroTodaviaNo(); vuelta++; aviso("Dale, te pregunto de nuevo en una hora") })
        else if (aguiPend != null) com.miplata.kotlin.ui.HojaCobroAguinaldo(
            alCargar = { m -> almacen.cargarAguinaldoNuevo(m); vuelta++; irAAguinaldo = true; pestana = Pestana.PLAN; aviso("Aguinaldo cargado: ${pesos(m)}. Ahora repartilo") },
            alTodaviaNo = { almacen.aguiTodaviaNo(); vuelta++; aviso("Dale, te pregunto mañana") })
        when (hojaHoy) {
            "fondo" -> if (c.fondo.activo) HojaFondo(estado, c, { hojaHoy = "" },
                alSacar = { m, n, p -> almacen.usarFondo(m, n, p); vuelta++; hojaHoy = ""; aviso("Listo: sacaste ${pesos(m)} del fondo") },
                alQuitarUso = { almacen.quitarUsoFondo(it); vuelta++ }, alAbrirMP = ::abrirMP) else LaunchedEffect(Unit) { hojaHoy = "" }
            "cuentas" -> HojaCuentas(estado, c, { hojaHoy = "" },
                alGuardar = { almacen.guardarCuentas(it); vuelta++; aviso("Saldos guardados") },
                alAjustar = { almacen.agregarRecomposicion(it); vuelta++; hojaHoy = ""; aviso("Recomposición anotada") },
                alAnotarDiferencia = { d -> almacen.anotar(Math.abs(d), if (d < 0) "Gasto sin anotar" else "Entrada sin anotar", null, d > 0, false, moverCuenta = false)
                    vuelta++; hojaHoy = ""; aviso(if (d < 0) "Anotado como gasto" else "Anotado como entrada") },
                alQuitarAjuste = { almacen.quitarRecomposicion(it); vuelta++ })
            "pin" -> HojaPin(estado.pin.isNotEmpty(), { hojaHoy = "" },
                alGuardar = { actual, nuevo ->
                    if (estado.pin.isNotEmpty() && !almacen.pinCorrecto(actual)) "El PIN actual no es correcto."
                    else { almacen.ponerPin(nuevo); vuelta++; hojaHoy = ""; aviso("PIN guardado"); null }
                },
                alQuitar = { actual ->
                    if (!almacen.pinCorrecto(actual)) "Escribí el PIN actual para quitarlo."
                    else { almacen.quitarPin(); vuelta++; hojaHoy = ""; aviso("PIN quitado"); null }
                })
            "ia" -> PantallaIA(estado, { hojaHoy = "" }) { hojaHoy = ""; pestana = Pestana.AJUSTES }
            "resumen" -> HojaResumen(com.miplata.kotlin.exportar.Exportar.resumenTexto(estado, Fechas.hoy()), { hojaHoy = "" },
                alCompartir = { compartirTexto(it) }, alWhatsApp = { compartirTexto(it, "com.whatsapp") },
                alCopiar = { MercadoPago.copiar(ctx, "Resumen", it); aviso("Copiado") })
            "sueldo" -> com.miplata.kotlin.ui.HojaMiSueldo(estado, almacen, { vuelta++ }, ::aviso) { hojaHoy = "" }
            "reajuste" -> com.miplata.kotlin.ui.HojaReajusteMP(estado, nombre, almacen, { vuelta++ }, ::aviso) { hojaHoy = "" }
            "super" -> HojaSuper(almacen, { hojaHoy = "" },
                alAnotarGasto = { total ->
                    hojaHoy = ""; editando = null; conDictado = false; tallerAlAbrir = false
                    montoIni = textoMonto(total); notaIni = "Súper"; catIni = "Súper"
                    partesIni = emptyMap(); queLlevoIni = emptyMap(); cosasEnPago = null; hojaAbierta = true
                },
                alCompartir = { compartirTexto(it, "com.whatsapp") })
            "cobrar" -> HojaCobrar(estado, taller, { hojaHoy = "" },
                alAnotar = { m, monto, detalle ->
                    almacen.anotarTaller(Fechas.hoy(), 0.0, detalle, listOf(m to monto), mapOf(m.id to detalle), suelto = true)
                    vuelta++
                    val S2 = almacen.estado
                    if (S2 != null) mandarCobro(ctx, m.id, deudas(S2), com.miplata.kotlin.nucleo.Taller.de(almacen.crudo))
                },
                alGuardarTaller = { almacen.guardarTaller(it); vuelta++ },
                alMeDio = { id, c -> recibir(id, c, c.aFavor); vuelta++; aviso("Anotado lo que te entregó 💵") })
            "pedidos" -> HojaPedidos(taller, Fechas.hoy(), { hojaHoy = "" },
                alGuardar = { almacen.guardarTaller(it); vuelta++ }, alPagar = { pagarTaller(it) },
                hayCompra = taller.hayCompraDe(Fechas.hoy(), estado.hayCompraTaller(Fechas.hoy())),
                anotado = estado.spent.filter { it.date == Fechas.hoy() && it.esCompraDesayuno }.sumOf { it.amt },
                favores = estado.favoresTaller(),
                alMeDio = { id, c -> recibir(id, c, dejarAFavor = true); vuelta++; aviso("Anotado: te dio ${pesos(c.dado)}") },
                alDeshacer = {
                    val hoy = Fechas.hoy()
                    estado.spent.filter { it.date == hoy && it.esCompraDesayuno }.forEach { almacen.borrarMovimiento(it.id) }
                    almacen.guardarTaller(taller.copy(compradas = taller.compradas - hoy))
                    vuelta++; aviso("Compra del taller deshecha. La lista sigue igual.")
                })
            "taller" -> HojaTaller(taller, { hojaHoy = "" },
                alGuardar = { almacen.guardarTaller(it); vuelta++ },
                alImportar = { importarTaller.launch(arrayOf("application/json", "text/plain", "*/*")) },
                alFoto = { elegirFoto = true }, leyendoFoto = leyendoFoto, alPermisoAvisos = { asegurarNotis() })
            "dejar" -> DialogoDejarEnDisponible(pendienteDejar, Nucleo.calcular(estado, Fechas.hoy()).faltan, { hojaHoy = "" }) {
                almacen.dejarEnDisponible(it); vuelta++; hojaHoy = ""; aviso("Listo: ${pesos(it)} quedan en tu disponible, repartidos en los días que quedan") }
            "pase" -> DialogoYaPase(pendientePase, { hojaHoy = "" }) { almacen.sumarPasado(it); vuelta++; hojaHoy = ""; aviso("Anotado: pasaste ${pesos(it)} a tu reserva") }
        }
    }

    if (pidiendoPinOjo) {
        var pin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(onDismissRequest = { pidiendoPinOjo = false }, title = { Text("Ingresá tu PIN") },
            text = { Column { CampoPin(pin, { pin = it }, "PIN"); err?.let { Text(it, color = k.rojo) } } },
            confirmButton = { TextButton(onClick = { if (almacen.pinCorrecto(pin)) { Privacidad.mostrando = true; pidiendoPinOjo = false } else err = "PIN incorrecto." }) { Text("Mostrar") } },
            dismissButton = { TextButton(onClick = { pidiendoPinOjo = false }) { Text("Cancelar") } })
    }

    /* Ficha de un compañero del taller: todo lo de ese día junto */
    personaAbierta?.let { (fecha, tp) ->
        val S = estado
        val g = S?.let { gruposTaller(it.spent.filter { e -> e.date == fecha }, taller).firstOrNull { x -> x.tp == tp } }
        if (S == null || g == null) LaunchedEffect(Unit) { personaAbierta = null }
        else HojaPersonaTaller(g, alCerrar = { personaAbierta = null },
            alTocarMovimiento = { personaAbierta = null; editando = it; conDictado = false; hojaAbierta = true },
            alMeEntrego = { c -> recibir(tp, c, c.aFavor); vuelta++
                aviso(if (c.dado > g.debe + 0.005 && c.aFavor) "Anotado · le quedan ${pesos(c.dado - g.debe)} a favor 🤝" else "Anotado lo que te entregó 💵") },
            alWhatsApp = { if (!mandarCobro(ctx, tp, deudas(S), taller)) aviso("Cargale el WhatsApp en Ajustes → Compras del taller") },
            alDevolviFavor = { e -> almacen.cobrado(e.id, false, e.extra["med"].texto() == com.miplata.kotlin.datos.MEDIO_EFECTIVO); vuelta++
                aviso("Listo: se lo devolviste") },
            alMeLoDejo = { e -> almacen.meLoDejo(listOf(e.id)); vuelta++; aviso("Listo: ${pesos(-e.amt)} quedan para vos 💵") })
    }

    preguntarPago?.let { (i, n) ->
        val item = estado?.items?.getOrNull(i)
        AlertDialog(onDismissRequest = { preguntarPago = null }, title = { Text("¿Ya lo pagaste?") },
            text = { Text("${n.ifBlank { "Gasto" }} · ${pesos(item?.a ?: 0.0)}") },
            confirmButton = { TextButton(onClick = { preguntarPago = null; val monto = almacen.estado?.items?.getOrNull(i)?.a ?: 0.0
                almacen.marcarPagado(i, true, com.miplata.kotlin.datos.MEDIO_MP, monto); vuelta++
                aviso("Pagado ✅ · bajaron ${pesos(monto)} de Mercado Pago") }) { Text("Sí, marcar pagado") } },
            dismissButton = { TextButton(onClick = { preguntarPago = null }) { Text("Todavía no") } })
    }

    if (hojaAbierta) HojaAnotar(
        editando = editando,
        dictarAlAbrir = conDictado,
        alCerrar = { hojaAbierta = false; conDictado = false },
        alGuardar = { m ->
            if (m.partesTaller.isNotEmpty()) {
                val deEllos = m.partesTaller.sumOf { it.second }
                almacen.anotarTaller(m.fecha, m.monto - deEllos, m.nota, m.partesTaller, m.queLlevo, efectivo = m.efectivo)
                /* lo que se pagó queda marcado: en la lista aparece "✅ pagado" y no se vuelve a cobrar */
                cosasEnPago?.let { cosas -> if (m.fecha == Fechas.hoy())
                    almacen.guardarTaller(com.miplata.kotlin.nucleo.Taller.de(almacen.crudo).conCompradas(m.fecha, cosas)) }
                cosasEnPago = null
                hojaAbierta = false; vuelta++
                aviso("Taller anotado: te deben ${pesos(deEllos)}")
            } else {
                val quedabaHoy = almacen.estado?.let { Nucleo.calcular(it, Fechas.hoy()).quedaHoy }
                val idGasto = almacen.anotar(m.monto, m.nota, m.categoria, m.entrada, m.meLoDevuelven, m.fecha, m.editarId, efectivo = m.efectivo)
                hojaAbierta = false; vuelta++
                /* 🗓️ Fin de mes: un gasto que pasa lo que te queda del día → "¿Lo repartís en los días que quedan?" */
                almacen.estado?.let { S2 ->
                    val desde = Nucleo.finMesDesde(S2)
                    if (m.editarId == null && !m.entrada && !m.meLoDevuelven && desde != null && m.fecha >= desde) when (S2.finMesAviso) {
                        /* sin preguntar: queda marcado como repartido (así no cambia si después elegís otra opción) */
                        "nunca" -> almacen.marcarReparto(idGasto, true)
                        "todos" -> preguntaReparto = idGasto
                        else -> if (m.fecha == Fechas.hoy() && quedabaHoy != null && m.monto > quedabaHoy) preguntaReparto = idGasto
                    }
                }
                if (!m.pagarConMP) aviso(when { m.entrada -> "Entrada anotada: +${pesos(m.monto)}"; m.meLoDevuelven -> "Anotado en \"Me deben\""; else -> "Gasto anotado" })
            }
            if (m.pagarConMP) {
                /* el monto queda copiado para pegarlo en Mercado Pago (sin puntos de miles: 5000 o 5000,50) */
                val texto = if (m.monto % 1.0 == 0.0) m.monto.toLong().toString() else "%.2f".format(java.util.Locale("es", "AR"), m.monto)
                MercadoPago.copiar(ctx, "Monto", texto)
                val directo = MercadoPago.abrirTransferir(ctx)
                aviso("Gasto anotado · monto $texto copiado" + (if (directo) ": pegalo en Transferir" else ": tocá Transferir y pegalo"))
            }
        },
        taller = taller, tallerAlAbrir = tallerAlAbrir,
        montoInicial = montoIni, partesIniciales = partesIni, queLlevo = queLlevoIni, notaInicial = notaIni, categoriaInicial = if (editando == null) catIni else null,
        alBorrar = { id -> almacen.borrarMovimiento(id); hojaAbierta = false; vuelta++; aviso("Borrado") },
        alMarcarDevuelto = { id -> almacen.marcarDevuelto(id); hojaAbierta = false; vuelta++; aviso("Marcado como devuelto") },
        alCobrar = { mov, c -> hojaAbierta = false; cobrarDeuda(mov.id, mov.extra["tp"].texto(), false, mov.amt, c) },
        alCambiarCobro = { mov, c ->
            val (sobraTr, sobraEf) = almacen.cambiarCobro(mov.id, c.dado, c.enEfectivo)
            /* lo que te dio de más y no le devolviste: queda a su favor */
            val tp = mov.extra["tp"].texto()
            if (c.aFavor && tp != null) {
                if (sobraTr > 0.005) almacen.cobrarPersona(tp, nombreDe(tp), sobraTr, false, dejarAFavor = true)
                if (sobraEf > 0.005) almacen.cobrarPersona(tp, nombreDe(tp), sobraEf, true, dejarAFavor = true)
            } else if (c.vueltoEfectivo != null) {
                /* le diste el vuelto: si fue por el otro medio, se pasa esa plata de una cuenta a la otra */
                val cruzado = if (c.vueltoEfectivo) sobraTr else sobraEf
                if (cruzado > 0.005) almacen.corregirVuelto(tp, tp?.let { nombreDe(it) } ?: "", cruzado, c.vueltoEfectivo)
            }
            hojaAbierta = false; vuelta++
            aviso(if (c.aFavor && sobraTr + sobraEf > 0.005) "Corregido · le quedan ${pesos(sobraTr + sobraEf)} a favor 🤝" else "Listo, corregido cómo te pagó")
        },
    )

    /* La tarjeta de una persona de "Me deben", levantada al frente (fuera del borroso) */
    LaunchedEffect(pestana) { com.miplata.kotlin.ui.FocoDeuda.cerrarYa() }

    /* Sin burbuja "Ayudá al creador" (queda solo en la app web pública) */

    CapaDemo()
}

@Composable
fun BarraAbajo(actual: Pestana, alElegir: (Pestana) -> Unit, alSumar: () -> Unit) {
    val k = LocalColores.current
    val estilo = com.miplata.kotlin.ui.Estilo.actual
    /* original: plana de lado a lado · moderno: puntas de arriba redondeadas · oneui: píldora flotante con sombra */
    val forma = when (estilo) {
        "original" -> androidx.compose.ui.graphics.RectangleShape
        "oneui" -> RoundedCornerShape(30.dp)
        else -> RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    }
    val fondo = when (estilo) {
        "original" -> Modifier.fillMaxWidth().background(k.tarjeta).navigationBarsPadding()
        "oneui" -> Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
            .shadow(10.dp, forma, clip = false, ambientColor = androidx.compose.ui.graphics.Color(0x40192819), spotColor = androidx.compose.ui.graphics.Color(0x33192819))
            .background(k.tarjeta, forma)
        else -> Modifier.fillMaxWidth().background(k.tarjeta, forma).border(1.dp, k.linea, forma).navigationBarsPadding()
    }
    Row(
        fondo.padding(horizontal = 8.dp, vertical = if (estilo == "oneui") 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        @Composable fun Boton(p: Pestana) {
            val elegido = p == actual
            if (estilo == "original") Column(Modifier.weight(1f).demo("nav.${p.name}", accion = { alElegir(p) }).clickable { alElegir(p) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.background(if (elegido) k.verdeClaro else k.tarjeta, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Icon(p.icono, contentDescription = p.titulo, tint = if (elegido) k.verde else k.suave)
                }
                Text(p.titulo, fontSize = 12.sp, color = if (elegido) k.verde else k.suave, fontWeight = if (elegido) FontWeight.SemiBold else FontWeight.Normal)
            }
            else Column(
                Modifier.weight(1f)
                    .demo("nav.${p.name}", accion = { alElegir(p) })
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { alElegir(p) }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    Modifier.width(52.dp).height(30.dp)
                        .background(if (elegido) k.verdeClaro else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(p.icono, contentDescription = p.titulo, tint = if (elegido) k.verde else k.suave)
                }
                Text(
                    p.titulo, fontSize = 11.sp,
                    color = if (elegido) k.verde else k.suave,
                    fontWeight = if (elegido) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
        Boton(Pestana.HOY)
        Boton(Pestana.PLAN)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            when (estilo) {
                "original", "neobanco" -> FloatingActionButton(onClick = alSumar, modifier = Modifier.then(if (estilo == "neobanco") Modifier.size(56.dp) else Modifier).demo("fab", alSumar), shape = CircleShape, containerColor = k.verde, contentColor = k.sobreVerde,
                    elevation = FloatingActionButtonDefaults.elevation(2.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "Anotar gasto")
                }
                else -> FloatingActionButton(
                    onClick = alSumar,
                    modifier = Modifier.size(if (estilo == "oneui") 58.dp else 54.dp).demo("fab", alSumar),
                    shape = RoundedCornerShape(if (estilo == "oneui") 22.dp else 19.dp),
                    containerColor = k.verde,
                    contentColor = k.sobreVerde,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 5.dp, pressedElevation = 2.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Anotar gasto", modifier = Modifier.size(27.dp))
                }
            }
        }
        Boton(Pestana.DIAS)
        Boton(Pestana.AJUSTES)
    }
}
