package com.miplata.kotlin.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Estado

/** Lo que Ajustes necesita poder hacer. */
class AccionesAjustes(
    val importar: () -> Unit, val exportar: () -> Unit,
    val nombre: (String) -> Unit, val aviso: (Double) -> Unit,
    val fondo: (Boolean) -> Unit, val excesoAparte: (Boolean) -> Unit, val sobraReparte: (Int) -> Unit = {}, val fondoPrev: (Double) -> Unit,
    val avisoReserva: (Boolean) -> Unit, val horaReserva: (String) -> Unit, val probarAviso: () -> Unit, val pasado: (Double) -> Unit,
    val rendDisp: (Boolean) -> Unit, val rendFondo: (Boolean) -> Unit, val tasa: (Double) -> Unit, val rendEnMP: (Boolean) -> Unit,
    val estadoAviso: () -> String,
    val abrirPin: () -> Unit, val pinAlAbrir: (Boolean) -> Unit,
    val tema: (String) -> Unit, val color: (String) -> Unit,
    val copiaElegir: () -> Unit, val copiaDesactivar: () -> Unit, val copiaEstado: () -> String?,
    val copiarAlias: () -> Unit = {}, val abrirMP: () -> Unit = {},
    val borrarTodo: (pin: String) -> String? = { null },
    val ocultar: (Boolean) -> Unit = {}, val recordatorio: (Boolean) -> Unit = {}, val horaRecordatorio: (String) -> Unit = {},
    val excel: () -> Unit = {}, val pdf: () -> Unit = {}, val copias: List<String> = emptyList(), val restaurarCierre: (Int) -> Unit = {},
    val demo: (Boolean) -> Unit = {},
    val tasaAuto: (Boolean) -> Unit = {},
    val reproducirDemo: () -> Unit = {},
    val abrirWebIA: () -> Unit = {}, val avisar: (String) -> Unit = {},
    val abrirTaller: () -> Unit = {},
    val repartirGastosDesde29: (Boolean) -> Unit = {},
    val cobroOn: (Boolean) -> Unit = {}, val cobroDia: (Int) -> Unit = {}, val cobroHora: (String) -> Unit = {},
    val finMesModo: (String) -> Unit = {}, val finMesNumero: (String, Int) -> Unit = { _, _ -> }, val finMesAviso: (String) -> Unit = {},
    val historial: List<String> = emptyList(), val restaurarDia: (String) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaAjustes(S: Estado, version: String, a: AccionesAjustes) {
    val k = LocalColores.current
    var nombre by remember(S.nombre) { mutableStateOf(S.nombre) }
    var avisoPct by remember(S.aviso) { mutableStateOf(((S.aviso ?: 20.0).toInt()).toString()) }
    var fondoPrev by remember(S.fondoPrev) { mutableStateOf(textoMonto(S.fondoPrev)) }
    var pasado by remember(S.resPasado) { mutableStateOf(textoMonto(S.resPasado)) }
    var tasa by remember(S.rendTasa) { mutableStateOf(textoMonto(S.rendTasa)) }
    var eligiendoHora by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 110.dp),
        verticalArrangement = Arrangement.spacedBy(Estilo.separacion)) {
        TituloPantalla("Ajustes")

        Tarjeta {
            Titulo("Vos")
            OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("Tu nombre (para el saludo)") }, singleLine = true)
            OutlinedTextField(avisoPct, { avisoPct = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Avisarme (naranja) cuando me quede menos de este % del día") }, suffix = { Text("%") })
            Button(onClick = { a.nombre(nombre.trim()); a.aviso((avisoPct.toDoubleOrNull() ?: 20.0).coerceIn(0.0, 100.0)) }) { Text("Guardar") }
        }

        Tarjeta {
            Titulo("Botón flotante")
            InterruptorBurbuja()
        }

        Tarjeta {
            Titulo("Apariencia")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("auto" to "Automático", "claro" to "Claro", "oscuro" to "Oscuro").forEachIndexed { i, (v, t) ->
                    SegmentedButton(S.tema == v, { a.tema(v) }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(t, fontSize = 13.sp) }
                }
            }
            val ctxB = androidx.compose.ui.platform.LocalContext.current
            Text("Estilo visual", color = k.suave, fontSize = 13.sp)
            /* De a dos por fila: con cuatro estilos en una sola fila no entran los nombres en el teléfono */
            Estilo.OPCIONES.chunked(2).forEach { fila ->
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    fila.forEachIndexed { i, (v, t) ->
                        SegmentedButton(Estilo.actual == v, { Estilo.guardar(ctxB, v) }, SegmentedButtonDefaults.itemShape(i, fila.size)) { Text(t, fontSize = 13.sp, maxLines = 1) }
                    }
                }
            }
            Text(when (Estilo.actual) {
                "dique" -> "El rediseño de 2027: papel crema, agua y montaña, con la letra de Mis vacaciones. Va siempre con sus colores: el Color de abajo se usa en los otros estilos."
                "original" -> "Como era Mi plata al principio: bordes de color, barra de abajo plana y botón + redondo."
                "oneui" -> "Al estilo Samsung One UI: títulos grandes, tarjetas bien redondeadas y barra de abajo flotante."
                "neobanco" -> "Estilo banco digital: verde menta, letra Plus Jakarta Sans y tarjetas con borde finito. En oscuro, negro con verde neón. Va siempre en verde menta: el Color de abajo se usa en los otros estilos."
                else -> "Sombras suaves, más aire entre bloques y barra con puntas redondeadas."
            }, fontSize = 12.sp, color = k.suave)
            Text("Color", color = k.suave, fontSize = 13.sp)
            SelectorColor(S.color, a.color)
            Interruptor("Línea de color en el borde de los bloques", Bordes.activos, { Bordes.guardar(ctxB, it) },
                "Para ver bien dónde empieza y termina cada bloque")
            Interruptor("Modo compacto", Estilo.compacto, { Estilo.guardarCompacto(ctxB, it) },
                "Todo un poco más chico y con menos espacio entre bloques: entra más en la pantalla")
        }

        Tarjeta {
            val ctxS = androidx.compose.ui.platform.LocalContext.current
            Titulo("Secciones de la app")
            Subtitulo("Apagá lo que no usás y desaparece de Hoy, de Plan y de los Accesos rápidos. No se borra nada: si la volvés a prender, está todo como lo dejaste.")
            Secciones.TODAS.forEach { s ->
                Interruptor(s.nombre, Secciones.prendida(s.id), { Secciones.poner(ctxS, s.id, it) }, s.detalle)
            }
        }

        if (Secciones.prendida("taller")) Tarjeta {
            Titulo("🔧 Compras del taller")
            Subtitulo("Los muchachos, los precios y tu horario. A la hora del desayuno o la merienda la app se pone en modo Taller sola.")
            Button(onClick = a.abrirTaller, Modifier.fillMaxWidth()) { Text("Abrir Compras del taller") }
        }

        TarjetaCuandoCobras(S, a.cobroOn, a.cobroDia, a.cobroHora)

        var eligiendoHoraRec by remember { mutableStateOf(false) }
        Tarjeta {
            Titulo("Recordatorio y privacidad")
            Interruptor("Recordarme anotar los gastos", S.recOn, a.recordatorio, "Una notificación cada día a la hora que elijas")
            if (S.recOn) OutlinedButton(onClick = { eligiendoHoraRec = true }, Modifier.fillMaxWidth()) { Text("Hora del recordatorio: ${S.recHora}") }
            Interruptor("Ocultar los montos al abrir", S.ocultar, a.ocultar, "Se ven como $ •••• hasta que tocás el ojito en Hoy")
        }
        if (eligiendoHoraRec) {
            val (h, m) = S.recHora.split(":").map { it.toIntOrNull() ?: 0 }
            val est = rememberTimePickerState(h, m, is24Hour = true)
            AlertDialog(onDismissRequest = { eligiendoHoraRec = false }, title = { Text("Hora del recordatorio") }, text = { TimePicker(est) },
                confirmButton = { TextButton(onClick = { a.horaRecordatorio("%02d:%02d".format(est.hour, est.minute)); eligiendoHoraRec = false }) { Text("Listo") } },
                dismissButton = { TextButton(onClick = { eligiendoHoraRec = false }) { Text("Cancelar") } })
        }

        Tarjeta {
            Titulo("🗓️ Fin de mes: repartir gastos")
            Subtitulo("En los últimos días antes de cobrar, un gasto grande no te come el día: se reparte en partes iguales entre ese día y los que quedan hasta el cobro. Tus cuentas no cambian.")
            Interruptor("Repartir gastos a fin de mes", S.reparteGastosDesde29, a.repartirGastosDesde29)
            if (S.reparteGastosDesde29) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("dias" to "Últimos días", "dia" to "Desde un día").forEachIndexed { i, (v, t) ->
                        SegmentedButton(S.finMesModo == v, { a.finMesModo(v) }, SegmentedButtonDefaults.itemShape(i, 2)) { Text(t, fontSize = 13.sp) }
                    }
                }
                val esDias = S.finMesModo == "dias"
                val n = if (esDias) S.finMesN else S.finMesDia
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { a.finMesNumero(S.finMesModo, (n - 1).coerceAtLeast(1)) }) { Text("−") }
                    Text(if (esDias) "Los últimos $n día${if (n == 1) "" else "s"} antes de cobrar" else "Desde el día $n del mes",
                        Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = k.texto)
                    OutlinedButton(onClick = { a.finMesNumero(S.finMesModo, (n + 1).coerceAtMost(if (esDias) 20 else 31)) }) { Text("+") }
                }
                com.miplata.kotlin.nucleo.Nucleo.finMesDesde(S)?.let {
                    Text("Este período: desde el ${com.miplata.kotlin.nucleo.Cobro.conNombre(it)} hasta que cobrás." +
                        (if (!esDias && n > 28) " Si el mes es más corto (febrero), arranca el último día del mes." else ""),
                        fontSize = 13.sp, color = k.verde, fontWeight = FontWeight.SemiBold)
                }
                Text("¿Te pregunto si lo repartís?", color = k.texto, fontWeight = FontWeight.SemiBold)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("todos" to "En todos", "grandes" to "Solo grandes", "nunca" to "Sin preguntar").forEachIndexed { i, (v, t) ->
                        SegmentedButton(S.finMesAviso == v, { a.finMesAviso(v) }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(t, fontSize = 12.sp, maxLines = 1) }
                    }
                }
                Text(when (S.finMesAviso) {
                    "todos" -> "Cada gasto de esos días te abre la ventanita \"¿Lo repartís?\" y elegís."
                    "nunca" -> "Se reparten todos los gastos de esos días, sin preguntar."
                    else -> "Solo pregunta si el gasto pasa lo que te queda del día. Los chicos se descuentan normal."
                }, fontSize = 13.sp, color = k.suave)
            }
        }

        Tarjeta {
            Titulo("Repartir lo que me sobra")
            Subtitulo("Lo que no gastás en el día no se junta en un solo día: se reparte en partes iguales en todos los días que quedan hasta el cobro. Si te pasás, se descuenta del día siguiente, como siempre.")
            val rep = S.sobraReparteDia
            Interruptor("Activar el reparto", rep > 0, { a.sobraReparte(if (it) 22 else 0) },
                if (S.modoFondo) "Con el fondo prendido: antes del día elegido lo que sobra va al fondo; desde ese día se reparte." else null)
            if (rep > 0) {
                val todo = rep == Estado.REPARTE_TODO
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = todo, onClick = { a.sobraReparte(Estado.REPARTE_TODO) }, label = { Text("Todo el mes") })
                    FilterChip(selected = !todo, onClick = { if (todo) a.sobraReparte(22) }, label = { Text("Desde un día") })
                }
                if (todo) Text("Desde el día del cobro hasta el próximo cobro.", fontSize = 13.sp, color = k.suave)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Desde el día $rep de cada mes", Modifier.weight(1f), color = k.texto)
                    TextButton(onClick = { a.sobraReparte(if (rep <= 1) 1 else rep - 1) }) { Text("−", fontSize = 20.sp) }
                    TextButton(onClick = { a.sobraReparte(if (rep >= 31) 31 else rep + 1) }) { Text("+", fontSize = 20.sp) }
                }
            }
        }

        Tarjeta(Modifier.demo("aj.fondo").luz("aj.fondo")) {
            Titulo("Fondo de ahorro")
            Subtitulo("Lo que no gastás cada día no pasa al día siguiente: se guarda en un fondo aparte. Cuenta desde el día que lo activás.")
            Interruptor("Activar el fondo de ahorro", S.modoFondo, a.fondo, demoClave = "aj.fondo.activar")
            if (S.modoFondo) {
                Interruptor("Si me paso, no descontarlo de ningún lado", S.fondoExceso == "aparte", a.excesoAparte,
                    "Apagado: lo que te pasás se descuenta del día siguiente")
                CampoMonto(fondoPrev, { fondoPrev = it }, "Fondo que ya tenías juntado de antes")
                CampoMonto(pasado, { pasado = it }, "Ya pasé a la reserva (en total)")
                Button(onClick = { a.fondoPrev(aNumero(fondoPrev)); a.pasado(aNumero(pasado)) }) { Text("Guardar montos") }
                HorizontalDivider(color = k.linea)
                Interruptor("Avisarme cada noche cuánto pasar a la reserva", S.resAviso, a.avisoReserva)
                if (S.resAviso) {
                    OutlinedButton(onClick = { eligiendoHora = true }, Modifier.fillMaxWidth()) { Text("Hora del aviso: ${S.resHora}") }
                    Text(a.estadoAviso(), fontSize = 13.sp, color = k.suave)
                    TextButton(onClick = a.probarAviso) { Text("Probar aviso ahora") }
                }
            }
        }

        Tarjeta {
            Titulo("Rendimiento de Mercado Pago")
            Subtitulo("Tu plata va sumando lo que rendiría con la tasa que pongas. Se acredita en días hábiles (lo del fin de semana llega el lunes) y respeta los feriados. Es una estimación.")
            Interruptor("Sumar rendimiento a mi dinero disponible", S.rendDispOn, a.rendDisp)
            if (S.modoFondo) Interruptor("Sumar rendimiento a mi fondo de ahorro", S.rendOn, a.rendFondo)
            if (S.rendDispOn || S.rendOn) {
                Interruptor("Actualizar la tasa sola", S.rendTasaAuto, a.tasaAuto,
                    "La baja de internet: la TNA de Mercado Fondo (el fondo donde rinde tu plata de Mercado Pago), publicada por la CNV. Si escribís una tasa a mano, se apaga.")
                OutlinedTextField(tasa, { tasa = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Tasa anual (TNA)") }, suffix = { Text("%") })
                Button(onClick = { a.tasa(aNumero(tasa).coerceIn(0.0, 300.0)) }) { Text("Guardar tasa") }
            }
            if (S.rendOn && S.modoFondo) Interruptor("Mi fondo ya está en Mercado Pago", S.rendEnMP, a.rendEnMP,
                "Así el rendimiento del fondo cuenta al comparar con tus cuentas")
        }

        Tarjeta {
            val ctxE = androidx.compose.ui.platform.LocalContext.current
            var activaE by remember { mutableStateOf(com.miplata.kotlin.aviso.EntradasMP.activa(ctxE)) }
            /* se revisa solo, por si volvés de darle el permiso */
            LaunchedEffect(Unit) { while (true) { activaE = com.miplata.kotlin.aviso.EntradasMP.activa(ctxE); kotlinx.coroutines.delay(1500) } }
            Titulo("💰 Plata que te entra (Mercado Pago)")
            Subtitulo("Cuando Mercado Pago te avisa que te transfirieron, Mi plata lo anota SOLA: si es un compañero que te debe del taller, lo marca cobrado; si es alguien de \"Repartir siempre\", lo reparte en los días que quedan; si no, lo suma a tu día. Te deja un aviso con \"Deshacer\". Solo lee las notificaciones de Mercado Pago.")
            if (activaE) {
                var onE by remember { mutableStateOf(com.miplata.kotlin.aviso.EntradasMP.encendida(ctxE)) }
                Interruptor("Anotar sola la plata que me entra", onE, { onE = it; com.miplata.kotlin.aviso.EntradasMP.encender(ctxE, it) },
                    "Importante: con esto prendido, no anotes a mano las transferencias que te entran (se contarían dos veces)")
                var repE by remember { mutableStateOf(com.miplata.kotlin.aviso.EntradasMP.repartirA(ctxE)) }
                OutlinedTextField(repE, { repE = it }, Modifier.fillMaxWidth(), label = { Text("Repartir siempre lo que me mande (separá con coma)") })
                var nuncaE by remember { mutableStateOf(com.miplata.kotlin.aviso.EntradasMP.nuncaDe(ctxE)) }
                OutlinedTextField(nuncaE, { nuncaE = it }, Modifier.fillMaxWidth(), label = { Text("No anotar nunca lo que venga de (vos, la empresa)") })
                Text("Tampoco se anota solo nada de más de ${com.miplata.kotlin.ui.pesos(com.miplata.kotlin.aviso.EntradasMP.TOPE)} (sueldo, aguinaldo): te avisa y lo cargás vos.", color = k.suave, fontSize = 13.sp)
                Button(onClick = { com.miplata.kotlin.aviso.EntradasMP.guardarRepartirA(ctxE, repE); com.miplata.kotlin.aviso.EntradasMP.guardarNuncaDe(ctxE, nuncaE); a.avisar("Guardado") }) { Text("Guardar nombres") }
                val ult = com.miplata.kotlin.aviso.EntradasMP.ultimas(ctxE)
                if (ult.isNotEmpty()) {
                    Text("Últimas notificaciones de Mercado Pago que leyó:", color = k.suave, fontSize = 13.sp)
                    ult.forEach { Text("• $it", color = k.suave, fontSize = 12.sp) }
                }
                TextButton(onClick = { com.miplata.kotlin.aviso.EntradasMP.abrirPermiso(ctxE) }) { Text("Desactivar (permiso de notificaciones)") }
            } else {
                Text("Para que funcione, Android te pide darle a Mi plata el permiso \"Acceso a notificaciones\". Tocá el botón, buscá Mis cosas y activalo.", color = k.texto, fontSize = 14.sp)
                Button(onClick = { if (!com.miplata.kotlin.aviso.EntradasMP.abrirPermiso(ctxE)) a.avisar("Buscalo en Ajustes del teléfono → Notificaciones → Acceso a notificaciones") }) { Text("Dar permiso") }
            }
        }

        Tarjeta {
            Titulo("Seguridad")
            Subtitulo(if (S.pin.isNotEmpty()) "Tenés un PIN puesto." else "Poné un PIN para que nadie vea tu plata si agarra el teléfono.")
            OutlinedButton(onClick = a.abrirPin, Modifier.fillMaxWidth()) { Text(if (S.pin.isNotEmpty()) "Cambiar o quitar PIN" else "Poner PIN") }
            if (S.pin.isNotEmpty()) Interruptor("Pedir el PIN al abrir la app", S.pinApp, a.pinAlAbrir)
        }

        Tarjeta {
            Titulo("Copia automática")
            val estadoCopia = a.copiaEstado()
            Subtitulo(estadoCopia ?: "Elegí un archivo una sola vez (en el teléfono o en Drive) y la app lo actualiza sola cada vez que anotás algo. Siempre el mismo archivo, con todo.")
            Button(onClick = a.copiaElegir, Modifier.fillMaxWidth()) { Text(if (estadoCopia == null) "Activar copia automática" else "Cambiar archivo") }
            if (estadoCopia != null) TextButton(onClick = a.copiaDesactivar) { Text("Desactivar") }
        }

        Tarjeta {
            Titulo("Copias de seguridad")
            Subtitulo("Tus datos se guardan solo en este teléfono. Hacé una copia cada tanto.")
            Button(onClick = a.exportar, Modifier.fillMaxWidth()) { Text("Guardar copia (.json)") }
            OutlinedButton(onClick = a.importar, Modifier.fillMaxWidth()) { Text("Recuperar desde una copia") }
            Text("Las copias son compatibles con tu Mi plata de siempre: podés pasar datos de una a otra.", fontSize = 12.sp, color = k.suave)
            if (!S.demo) CopiasDiarias(a.historial, a.restaurarDia)
        }
        Tarjeta {
            Titulo("Exportar")
            Subtitulo("Resumen, día por día, gastos anotados y gastos importantes.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = a.excel, Modifier.weight(1f)) { Text("Excel") }
                OutlinedButton(onClick = a.pdf, Modifier.weight(1f)) { Text("PDF") }
            }
        }

        TarjetaIA(a.abrirWebIA, a.avisar)

        TarjetaCierres(a.copias, a.restaurarCierre)

        Tarjeta {
            Titulo("Modo demo")
            Subtitulo(if (S.demo) "Estás viendo datos de ejemplo. Tus datos reales están guardados aparte." else "Muestra datos de ejemplo para grabar un video o sacar capturas sin mostrar tu plata. Tus datos quedan guardados aparte.")
            if (S.demo) {
                Text("▶️ Demo automática para grabar", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = LocalColores.current.texto)
                Subtitulo("Se escribe sola: carga el sueldo y los gastos, anota gastos, muestra cómo pasa a mañana y pone el objetivo por día. " +
                    "Pasos: 1) empezá a grabar la pantalla del teléfono, 2) volvé acá y tocá Reproducir, 3) hay 5 segundos de cuenta regresiva y arranca. Para cortarla, tocá 3 veces la pantalla.")
                Interruptor("Mostrar frases en pantalla", Demo.conFrases, { Demo.conFrases = it })
                Button(onClick = a.reproducirDemo, Modifier.fillMaxWidth()) { Text("▶️ Reproducir demo") }
                OutlinedButton(onClick = { a.demo(false) }, Modifier.fillMaxWidth()) { Text("Salir del modo demo") }
            }
            else OutlinedButton(onClick = { a.demo(true) }, Modifier.fillMaxWidth()) { Text("Activar modo demo") }
        }

        TarjetaNovedades()

        TarjetaColabora(a.copiarAlias, a.abrirMP)

        var borrando by remember { mutableStateOf(false) }
        var pinBorrar by remember { mutableStateOf("") }
        var errorBorrar by remember { mutableStateOf<String?>(null) }
        Tarjeta {
            Titulo("Borrar todo")
            Subtitulo("Deja la app vacía, como recién instalada. Antes guardá una copia por si la necesitás.")
            OutlinedButton(onClick = { borrando = true }, Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = k.rojo)) { Text("Borrar todos mis datos") }
        }
        if (borrando) AlertDialog(onDismissRequest = { borrando = false; pinBorrar = ""; errorBorrar = null },
            title = { Text("¿Borrar todo?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Se borran tus gastos, el plan, el fondo y los ajustes de este teléfono. No se puede deshacer (salvo con una copia).")
                if (S.pin.isNotEmpty()) CampoPin(pinBorrar, { pinBorrar = it }, "Tu PIN")
                errorBorrar?.let { Text(it, color = k.rojo) }
            } },
            confirmButton = { TextButton(onClick = { errorBorrar = a.borrarTodo(pinBorrar); if (errorBorrar == null) borrando = false },
                colors = ButtonDefaults.textButtonColors(contentColor = k.rojo)) { Text("Borrar todo") } },
            dismissButton = { TextButton(onClick = { borrando = false; pinBorrar = ""; errorBorrar = null }) { Text("Cancelar") } })

        Tarjeta {
            Titulo("Acerca de")
            Renglon("Versión", version, negrita = false)
            TextButton(onClick = { PedidoActualizacion.pedido++ }) { Text("🔄 Buscar actualización") }
            Renglon("Motor de cálculo", "igual a Mi plata v9.9.36", negrita = false)
        }
    }

    if (eligiendoHora) {
        val (h, m) = S.resHora.split(":").map { it.toIntOrNull() ?: 0 }
        val estado = rememberTimePickerState(h, m, is24Hour = true)
        AlertDialog(onDismissRequest = { eligiendoHora = false }, title = { Text("Hora del aviso") },
            text = { TimePicker(estado) },
            confirmButton = { TextButton(onClick = { a.horaReserva("%02d:%02d".format(estado.hour, estado.minute)); eligiendoHora = false }) { Text("Listo") } },
            dismissButton = { TextButton(onClick = { eligiendoHora = false }) { Text("Cancelar") } })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectorColor(actual: String, alElegir: (String) -> Unit) {
    val k = LocalColores.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PALETAS.forEach { (clave, p) ->
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                val borde = if (clave == actual) k.texto else androidx.compose.ui.graphics.Color.Transparent
                androidx.compose.foundation.Canvas(Modifier.size(44.dp)
                    .border(3.dp, borde, androidx.compose.foundation.shape.CircleShape).padding(5.dp)
                    .clickable { alElegir(clave) }) {
                    if (clave == "argentina") {
                        val cel = androidx.compose.ui.graphics.Color(0xFF74ACDF)
                        drawCircle(androidx.compose.ui.graphics.Color.White)
                        drawArc(cel, 180f + 30f, 120f, false)    // franja de arriba
                        drawArc(cel, 30f, 120f, false)            // franja de abajo
                        drawCircle(androidx.compose.ui.graphics.Color(0xFFF6B40E), size.minDimension * 0.14f)
                    } else drawCircle(if (k.oscuro) p.oscuro else p.claro)
                }
                Text(p.nombre, fontSize = 11.sp, color = k.suave)
            }
        }
    }
}

/** Copias diarias guardadas en el teléfono (últimos 7 días), con botón para volver a ese día. */
@Composable
private fun CopiasDiarias(dias: List<String>, alRestaurar: (String) -> Unit) {
    val k = LocalColores.current
    var confirmar by remember { mutableStateOf<String?>(null) }
    val F = com.miplata.kotlin.nucleo.Fechas
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = k.linea)
    Text("Copias diarias en el teléfono", fontWeight = FontWeight.SemiBold, color = k.texto)
    Text("Cada día, antes del primer cambio, la app guarda cómo estaban tus datos (los últimos ${com.miplata.kotlin.datos.Historial.DIAS} días). " +
        "Si algo salió mal, volvé a como estaba ese día.", fontSize = 12.sp, color = k.suave)
    if (dias.isEmpty()) Text("Todavía no hay copias diarias: se arman solas a partir de mañana.", fontSize = 14.sp, color = k.suave)
    dias.forEach { d ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Al empezar el ${F.nombreDia(F.dia(d))} ${F.diaYMes(d)}", Modifier.weight(1f), color = k.texto)
            TextButton(onClick = { confirmar = d }) { Text("Volver") }
        }
    }
    confirmar?.let { d -> AlertDialog(onDismissRequest = { confirmar = null }, title = { Text("¿Volver a ese día?") },
        text = { Text("Tus datos vuelven a como estaban al empezar el ${F.diaYMes(d)}. Lo que anotaste después se pierde (salvo que tengas otra copia).") },
        confirmButton = { TextButton(onClick = { confirmar = null; alRestaurar(d) }) { Text("Volver") } },
        dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } }) }
}
