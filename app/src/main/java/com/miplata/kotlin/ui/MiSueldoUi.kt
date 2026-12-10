package com.miplata.kotlin.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.foto.ConvertirJpg
import com.miplata.kotlin.foto.LectorFoto
import com.miplata.kotlin.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/* 🧾 Mi sueldo: diagrama del mes, cuánto vas a cobrar, recibos, aguinaldo estimado y "Se lo debo al mes". */

private val AZUL_VAC = Color(0xFF2F7DE1)
private val GRIS_FRANCO = Color(0xFF9AA0A6)
private val VERDE_ENFERMO = Color(0xFF16A085)

private fun nombreMes(mes: String): String =
    LocalDate.parse("$mes-01").month.getDisplayName(TextStyle.FULL, Locale("es", "AR")) + " " + mes.take(4)

private fun mesMas(mes: String, n: Long) = LocalDate.parse("$mes-01").plusMonths(n).toString().take(7)

private fun colorTipo(t: String?, k: Colores): Color? = when (t) {
    "dom" -> k.naranja; "fer" -> k.rojo; "vac" -> AZUL_VAC; "fra" -> GRIS_FRANCO; "enf" -> VERDE_ENFERMO; else -> null
}

@Composable
fun TarjetaMiSueldo(S: Estado, alAbrir: () -> Unit) {
    val k = LocalColores.current
    val s = MiSueldo.desde(S.crudo)
    val hoy = Fechas.hoy()
    val mes = hoy.take(7)
    val e = s.estimar(mes)
    val ag = s.aguinaldo(hoy)
    Tarjeta(Modifier.clickable(onClick = alAbrir)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Titulo("🧾 Mi sueldo"); Spacer(Modifier.weight(1f))
            Text("Abrir", color = k.verde, fontWeight = FontWeight.SemiBold)
        }
        val cobro = MiSueldo.diaDeCobro(mes)
        Renglon("Cobrás el ${Fechas.diaYMes(cobro)}", "≈ " + dinero(e.netoParaPlanear))
        if (e.netoRefriProporcional < e.neto - 1 && s.cfg.refriVac == "nose")
            Text("Entre ${dinero(e.netoRefriProporcional)} y ${dinero(e.neto)} (depende del refrigerio en vacaciones)", fontSize = 13.sp, color = k.naranja)
        Text("Para vivir ${nombreMes(cobro.take(7)).substringBefore(' ')} · por lo trabajado en ${nombreMes(mes).substringBefore(' ')}" +
            (if (e.horasExtra > 0) " · ${fmtHoras(e.horasExtra)} h extra" else "") +
            (if (e.diasVacaciones > 0) " · ${e.diasVacaciones} días de vacaciones" else ""), fontSize = 13.sp, color = k.suave)
        Renglon("Aguinaldo de ${ag.semestre.substringBefore(' ')}", "≈ " + dinero(ag.neto), negrita = false)
        if (s.pendiente >= 1) Renglon("Se lo debés al mes", dinero(s.pendiente), colorDer = k.naranja, negrita = false)
    }
}

private fun fmtHoras(h: Double) = if (h % 1.0 == 0.0) h.toLong().toString() else h.toString().replace('.', ',')

@Composable
fun HojaMiSueldo(S: Estado, almacen: Almacen, alCambiar: () -> Unit, aviso: (String) -> Unit, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var s by remember { mutableStateOf(MiSueldo.desde(S.crudo)) }
    fun guardar(n: MiSueldo) { s = n; almacen.guardarMiSueldo(n); alCambiar() }

    var mes by remember { mutableStateOf(Fechas.hoy().take(7)) }
    var diaTocado by remember { mutableStateOf<String?>(null) }
    var vacDesde by remember { mutableStateOf<String?>(null) }       // modo vacaciones: ya tocaste el primer día
    var modoVac by remember { mutableStateOf(false) }
    var verDatos by remember { mutableStateOf(false) }
    var leyendo by remember { mutableStateOf(false) }
    var confirmarRecibo by remember { mutableStateOf<Triple<String, String, String?>?>(null) }  // rem, neto, foto
    var verFoto by remember { mutableStateOf<String?>(null) }
    var convirtiendo by remember { mutableStateOf(false) }
    var editandoEscala by remember { mutableStateOf<Escala?>(null) }

    /* ---------- Fotos: el recibo (se pasa a JPG antes de leerlo) y el conversor HEIF → JPG ---------- */
    val carpetaRecibos = remember { File(ctx.filesDir, "recibos") }
    fun leerRecibo(uri: Uri) {
        leyendo = true
        alcance.launch {
            val r = runCatching { withContext(Dispatchers.IO) {
                val foto = ConvertirJpg.aArchivo(ctx, uri, File(carpetaRecibos, "recibo_$mes.jpg"))
                val piezas = LectorFoto.piezasTicket(ctx, Uri.fromFile(foto))
                foto.name to LeerRecibo.leer(LeerTicket.renglones(piezas))
            } }
            leyendo = false
            r.onSuccess { (foto, l) ->
                confirmarRecibo = Triple(textoMonto(l.remunerativo ?: 0.0), textoMonto(l.neto ?: 0.0), foto)
                if (l.neto == null && l.remunerativo == null) aviso("No encontré los montos: cargalos a mano, la foto queda guardada")
            }.onFailure { aviso("No pude abrir la foto: " + (it.message ?: "error").take(80)) }
        }
    }
    val archivoCamara = remember { File(ctx.cacheDir, "recibo_camara.jpg") }
    val uriCamara = remember { androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".archivos", archivoCamara) }
    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) leerRecibo(uriCamara) }
    var elegirRecibo by remember { mutableStateOf(false) }
    var elegirDiagrama by remember { mutableStateOf(false) }
    fun guardarDiagrama(uri: Uri) {
        val m = mes
        alcance.launch {
            runCatching { withContext(Dispatchers.IO) { ConvertirJpg.aArchivo(ctx, uri, File(carpetaRecibos, "diagrama_$m.jpg")).name } }
                .onSuccess { f -> guardar(s.copy(diagramas = s.diagramas + (m to f))); aviso("Diagrama de ${nombreMes(m)} guardado. Ahora marcá los días en el calendario") }
                .onFailure { aviso("No pude abrir la foto: " + (it.message ?: "error").take(80)) }
        }
    }
    val camaraDiag = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) guardarDiagrama(uriCamara) }
    val galeriaDiag = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) guardarDiagrama(u) }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) leerRecibo(u) }
    val aConvertir = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        convirtiendo = true
        alcance.launch {
            var bien = 0; var mal = 0
            withContext(Dispatchers.IO) { uris.forEach { u -> runCatching { ConvertirJpg.aGaleria(ctx, u) }.onSuccess { bien++ }.onFailure { mal++ } } }
            convirtiendo = false
            aviso(if (mal == 0) "Listo: $bien foto${if (bien == 1) "" else "s"} en JPG, en Galería › Mi plata"
                  else "Convertí $bien; $mal no se pudieron abrir")
        }
    }

    val e = s.estimar(mes)
    val recibo = s.recibo(mes)

    Hoja(alCerrar, "🧾 Mi sueldo") {
        Subtitulo("Marcá tu diagrama y te digo cuánto vas a cobrar. Es solo para saber: no toca tu plata del día.")

        /* ---------- Mes ---------- */
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { mes = mesMas(mes, -1) }) { Text("◀", fontSize = 18.sp) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Diagrama de " + nombreMes(mes), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = k.texto)
                Text("se cobra el ${Fechas.diaYMes(MiSueldo.diaDeCobro(mes))}", fontSize = 12.sp, color = k.suave)
            }
            TextButton(onClick = { mes = mesMas(mes, 1) }) { Text("▶", fontSize = 18.sp) }
        }

        /* ---------- Subir lo de este mes ---------- */
        Tarjeta {
            Text("📎 Subir lo de ${nombreMes(mes).substringBefore(' ')}", fontWeight = FontWeight.Bold, color = k.texto)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(onClick = { elegirDiagrama = true }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(if (s.diagramas[mes] != null) "🗓️ Diagrama ✓" else "🗓️ Diagrama", fontSize = 13.sp) }
                FilledTonalButton(onClick = { elegirRecibo = true }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(if (recibo?.foto != null) "📄 Recibo ✓" else "📄 Recibo", fontSize = 13.sp) }
                FilledTonalButton(onClick = { confirmarRecibo = Triple(textoMonto(recibo?.remunerativo ?: 0.0), textoMonto(recibo?.neto ?: 0.0), recibo?.foto) },
                    Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) { Text(if (recibo != null) "💵 Cifra ✓" else "💵 Cifra", fontSize = 13.sp) }
            }
            if (leyendo) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Text("Leyendo el recibo…", fontSize = 13.sp, color = k.suave) }
            Text("Diagrama: foto de tus horarios (después marcás los días). Recibo: foto del bono de sueldo. Cifra: si no tenés el recibo, solo lo que cobraste.",
                fontSize = 12.sp, color = k.suave)
            s.diagramas[mes]?.let { f -> Row {
                TextButton(onClick = { verFoto = f }) { Text("Ver diagrama") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { guardar(s.copy(diagramas = s.diagramas - mes)); File(carpetaRecibos, f).delete() }) { Text("Quitar foto", color = k.rojo) }
            } }
        }

        /* ---------- Modo vacaciones ---------- */
        if (modoVac) Text(if (vacDesde == null) "🔵 Tocá el PRIMER día de vacaciones" else "🔵 Desde el ${Fechas.diaYMes(vacDesde!!)}: ahora tocá el ÚLTIMO día (podés pasar de mes con ▶)",
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AZUL_VAC)

        CalendarioMes(mes, s, alTocar = { iso ->
            if (modoVac) {
                val d = vacDesde
                if (d == null) vacDesde = iso
                else {
                    val antes = s.pisados.values.sum()
                    val n = s.vacaciones(d, iso); guardar(n)
                    val perdidas = n.pisados.values.sum() - antes
                    modoVac = false; vacDesde = null
                    aviso("Vacaciones del ${Fechas.diaYMes(minOf(d, iso))} al ${Fechas.diaYMes(maxOf(d, iso))}" +
                        if (perdidas > 0) " · se cayeron ${fmtHoras(perdidas)} h extra" else "")
                }
            } else diaTocado = iso
        })
        Leyenda()

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { modoVac = !modoVac; vacDesde = null }, Modifier.weight(1f)) {
                Text(if (modoVac) "Cancelar" else "🔵 Marcar vacaciones") }
            OutlinedButton(onClick = { guardar(s.limpiarMes(mes)); aviso("Borré lo marcado en ${nombreMes(mes)}") }) { Text("Limpiar mes") }
        }

        /* ---------- Cuánto vas a cobrar ---------- */
        Tarjeta {
            val cobro = MiSueldo.diaDeCobro(mes)
            Titulo("💵 Cobrás el ${Fechas.diaYMes(cobro)}")
            Text("Plata para vivir ${nombreMes(cobro.take(7)).substringBefore(' ')}, por lo que trabajás en ${nombreMes(mes).substringBefore(' ')} (cobrás mes vencido, el 4º día hábil)", fontSize = 13.sp, color = k.suave)
            Renglon("Básico (${e.fila.lowercase()} años)", dinero(e.basico), negrita = false)
            Renglon("Adic. art. 45", dinero(e.adicional), negrita = false)
            if (e.dia31 > 0) Renglon("Día 31 al 50 %", dinero(e.dia31), negrita = false)
            Text(e.escalaDesde?.let { "Escala desde ${nombreMes(it)}" + (if (s.escalas.none { x -> x.desde > it } && mes > it.take(7)) " (la última que cargaste)" else "") }
                ?: "Sin escala cargada para este mes: uso el básico de Mis datos", fontSize = 12.sp, color = k.suave)
            if (e.horasExtra > 0) Renglon("${e.domingos} dom. + ${e.feriados} fer. · ${fmtHoras(e.horasExtra)} h al 100 %", dinero(e.extras), negrita = false)
            if (e.diasVacaciones > 0) Renglon("Plus vacaciones (${e.diasVacaciones} días)", dinero(e.plusVacaciones), negrita = false)
            Renglon("Descuentos (${s.cfg.descuentos.toString().replace('.', ',')} %)", "-" + dinero(e.descuentos), colorDer = k.rojo, negrita = false)
            if (e.noRemunerativo > 0) Renglon("No remunerativo", dinero(e.noRemunerativo), negrita = false)
            HorizontalDivider(color = k.linea)
            if (e.diasEnfermo > 0) {
                Renglon("🤒 ${fmtHoras(e.diasEnfermo)} días de enfermo", "se pagan igual", colorDer = k.verde, negrita = false)
                Renglon("El refrigerio podría bajar", "-" + dinero(e.refriEnfermo), colorDer = k.naranja, negrita = false)
                Text("Con certificado y aviso a tiempo, el sueldo no cambia (ley 20.744, art. 208). El refrigerio es por días trabajados: puede venir con esos días menos.", fontSize = 12.sp, color = k.suave)
            }
            if (e.netoRefriProporcional < e.neto - 1 && s.cfg.refriVac != "completo") {
                Renglon("Si te pagan el refrigerio completo", "≈ " + dinero(e.neto), negrita = false)
                Renglon(if (e.diasVacaciones > 0) "Si lo descuentan por las vacaciones" else "Si te descuentan el refrigerio", "≈ " + dinero(e.netoRefriProporcional), colorDer = k.naranja, negrita = false)
                Renglon(if (s.cfg.refriVac == "prop") "Te quedaría en mano" else "Para planear (el peor caso)", "≈ " + dinero(e.netoParaPlanear), colorDer = k.verde)
                if (s.cfg.refriVac == "nose") Text("Cuando lo sepas (recibo de vacaciones o Personal), elegilo en ⚙️ Mis datos del sueldo.", fontSize = 12.sp, color = k.suave)
            } else Renglon("Te quedaría en mano", "≈ " + dinero(e.neto), colorDer = k.verde)
            if (e.horasPerdidas > 0) Text("⚠️ Por las vacaciones se cayeron ${fmtHoras(e.horasPerdidas)} h extra (≈ ${dinero(e.horasPerdidas * s.hora100(mes) * (1 - s.cfg.descuentos / 100))} en mano)",
                fontSize = 13.sp, color = k.naranja)
            if (e.diasVacaciones > 0) Text("Las vacaciones se pagan ÷ 25 (no ÷ 30) y, por ley, al empezarlas. Preguntá en Personal cuándo te las depositan: puede que no lleguen junto con este sueldo.",
                fontSize = 12.sp, color = k.suave)
            recibo?.let { r ->
                HorizontalDivider(color = k.linea)
                Renglon("Recibo real", dinero(r.neto), colorDer = k.texto)
                val dif = r.neto - e.netoParaPlanear
                Text(if (Math.abs(dif) < 1000) "✅ La cuenta dio casi justo" else "La cuenta le erró por ${dinero(Math.abs(dif))} " +
                    (if (dif > 0) "(cobraste más)" else "(cobraste menos)") + ". Si siempre pasa, ajustá tus datos abajo.",
                    fontSize = 13.sp, color = if (Math.abs(dif) < 1000) k.verde else k.naranja)
            }
        }

        /* ---------- Recibo ---------- */
        if (recibo != null) Tarjeta {
            Titulo("📄 Cobraste por ${nombreMes(mes).substringBefore(' ')}")
            if (recibo.remunerativo > 0) Renglon("Remunerativo", dinero(recibo.remunerativo), negrita = false)
            Renglon("Neto", dinero(recibo.neto))
            Row {
                recibo.foto?.let { f -> TextButton(onClick = { verFoto = f }) { Text("Ver recibo") } }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { guardar(s.copy(recibos = s.recibos.filter { it.mes != mes })); aviso("Borrado") }) { Text("Borrar", color = k.rojo) }
            }
        }

        /* ---------- Aguinaldo ---------- */
        val ag = s.aguinaldo(Fechas.hoy())
        Tarjeta {
            Titulo("🎁 Aguinaldo de ${ag.semestre}")
            Renglon("En mano, aprox.", "≈ " + dinero(ag.neto), colorDer = k.verde)
            Text("Es la mitad de tu mejor sueldo remunerativo del semestre" +
                (ag.mejorMes?.let { " (${nombreMes(it).substringBefore(' ')}: ${dinero(ag.mejorRemunerativo)}" + (if (ag.conRecibo) ", del recibo)" else ", calculado)") } ?: "") +
                ", menos descuentos. Con los recibos cargados la cuenta es más exacta.", fontSize = 13.sp, color = k.suave)
        }

        /* ---------- Se lo debo al mes ---------- */
        SeLoDeboAlMes(S, s, alGuardar = ::guardar, alDevolver = {
            val m = almacen.devolverDeudasConAguinaldo(); alCambiar()
            if (m > 0) { s = MiSueldo.desde(almacen.estado?.crudo); aviso("Devolviste ${dinero(m)} al mes: se reparten entre hoy y los días que quedan") }
            else aviso("Primero cargá el aguinaldo y dejá esa plata sin repartir en Mi aguinaldo")
        })

        /* ---------- Mis datos del convenio ---------- */
        Tarjeta(Modifier.clickable { verDatos = !verDatos }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Titulo("⚙️ Mis datos del sueldo"); Spacer(Modifier.weight(1f)); Text(if (verDatos) "▲" else "▼", color = k.suave) }
            if (!verDatos) Text("Antigüedad ${s.anios(mes)} años · hora al 100 % ${dinero(s.hora100(mes))} · descuentos ${s.cfg.descuentos.toString().replace('.', ',')} %", fontSize = 13.sp, color = k.suave)
        }
        if (verDatos) DatosSueldo(s.cfg) { guardar(s.copy(cfg = it)); verDatos = false; aviso("Datos guardados") }

        /* ---------- Escalas salariales ---------- */
        TarjetaEscalas(s, mes, alEditar = { editandoEscala = it }, alNueva = {
            val ult = s.escalas.maxByOrNull { it.desde }
            editandoEscala = Escala(System.currentTimeMillis(), mesMas(ult?.desde ?: mes, 2), ult?.filas ?: List(6) { 0.0 }, ult?.refrigerio ?: 0.0)
        }, alVerFoto = { verFoto = it })

        /* ---------- Herramienta HEIF → JPG ---------- */
        Tarjeta {
            Titulo("📸 Pasar fotos HEIF a JPG")
            Text("Elegí una o varias fotos: las guardo en JPG en Galería › Mi plata (las originales quedan como están).", fontSize = 13.sp, color = k.suave)
            if (convirtiendo) LinearProgressIndicator(Modifier.fillMaxWidth())
            FilledTonalButton(onClick = { aConvertir.launch("image/*") }, enabled = !convirtiendo, modifier = Modifier.fillMaxWidth()) { Text("Elegir fotos") }
        }
    }

    /* ---------- Ventanitas ---------- */
    diaTocado?.let { iso ->
        DialogoDia(iso, s.dias[iso], s.cfg.horasDomingo, alCerrar = { diaTocado = null }) { d, repetir ->
            var n = s.marcar(iso, d)
            if (repetir && d != null) n = n.domingoPorMedio(iso, d.horas)
            guardar(n); diaTocado = null
        }
    }
    confirmarRecibo?.let { (r0, n0, foto) ->
        var rem by remember(r0) { mutableStateOf(r0) }
        var neto by remember(n0) { mutableStateOf(n0) }
        AlertDialog(onDismissRequest = { confirmarRecibo = null },
            title = { Text("Recibo de lo trabajado en ${nombreMes(mes)}") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Revisá que los números estén bien. Con solo la cifra que cobraste alcanza.", fontSize = 14.sp)
                CampoMonto(neto, { neto = it }, "Lo que cobraste (neto)")
                CampoMonto(rem, { rem = it }, "Total remunerativo (si no lo sabés, dejalo vacío)")
            } },
            confirmButton = { TextButton(enabled = aNumero(neto) > 0, onClick = {
                val r = ReciboSueldo(mes, aNumero(rem), aNumero(neto), foto)
                guardar(s.copy(recibos = s.recibos.filter { it.mes != mes } + r)); confirmarRecibo = null; aviso("Recibo guardado 📄")
            }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { confirmarRecibo = null }) { Text("Cancelar") } })
    }
    editandoEscala?.let { e0 ->
        DialogoEscala(e0, nueva = s.escalas.none { it.id == e0.id }, carpeta = carpetaRecibos, alCerrar = { editandoEscala = null },
            alBorrar = { guardar(s.copy(escalas = s.escalas.filter { it.id != e0.id })); editandoEscala = null; aviso("Escala borrada") }) { e ->
            guardar(s.copy(escalas = s.escalas.filter { it.id != e.id && it.desde != e.desde } + e)); editandoEscala = null
            aviso("Escala desde ${nombreMes(e.desde)} guardada")
        }
    }
    if (elegirDiagrama) AlertDialog(onDismissRequest = { elegirDiagrama = false }, title = { Text("Diagrama de ${nombreMes(mes)}") },
        text = { Text("Se guarda en el teléfono para que lo consultes. Los días los marcás vos en el calendario.") },
        confirmButton = { TextButton(onClick = { elegirDiagrama = false; runCatching { camaraDiag.launch(uriCamara) }.onFailure { aviso("No pude abrir la cámara") } }) { Text("📷 Sacar foto") } },
        dismissButton = { TextButton(onClick = { elegirDiagrama = false; galeriaDiag.launch("image/*") }) { Text("🖼️ De la galería") } })
    if (elegirRecibo) AlertDialog(onDismissRequest = { elegirRecibo = false }, title = { Text("Recibo de lo trabajado en ${nombreMes(mes)}") },
        text = { Text("Leo el neto y el remunerativo y vos los confirmás. Si la foto es HEIF, la paso a JPG sola.") },
        confirmButton = { TextButton(onClick = { elegirRecibo = false; runCatching { camara.launch(uriCamara) }.onFailure { aviso("No pude abrir la cámara") } }) { Text("📷 Sacar foto") } },
        dismissButton = { TextButton(onClick = { elegirRecibo = false; galeria.launch("image/*") }) { Text("🖼️ De la galería") } })
    verFoto?.let { f ->
        val bmp = remember(f) { runCatching { BitmapFactory.decodeFile(File(carpetaRecibos, f).path) }.getOrNull() }
        AlertDialog(onDismissRequest = { verFoto = null },
            text = { if (bmp != null) Image(bmp.asImageBitmap(), "Foto del recibo", Modifier.fillMaxWidth()) else Text("No encuentro la foto") },
            confirmButton = { TextButton(onClick = { verFoto = null }) { Text("Cerrar") } })
    }
}

/* ---------- El calendario ---------- */

@Composable
private fun CalendarioMes(mes: String, s: MiSueldo, alTocar: (String) -> Unit) {
    val k = LocalColores.current
    val primero = LocalDate.parse("$mes-01")
    val hueco = primero.dayOfWeek.value - 1               // lunes = 0
    val dias = primero.lengthOfMonth()
    val hoy = Fechas.hoy()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row { listOf("L", "M", "M", "J", "V", "S", "D").forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = k.suave) } }
        val celdas = List(hueco) { null } + (1..dias).toList()
        celdas.chunked(7).forEach { semana ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { i ->
                    val d = semana.getOrNull(i)
                    if (d == null) Spacer(Modifier.weight(1f).height(48.dp))
                    else {
                        val iso = "$mes-%02d".format(d)
                        val marca = s.dias[iso]
                        val color = colorTipo(marca?.tipo, k)
                        val feriado = Fechas.feriado(iso) != null
                        val domingo = primero.withDayOfMonth(d).dayOfWeek.value == 7
                        Column(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp))
                            .background(color?.copy(alpha = 0.85f) ?: k.fondo)
                            .border(if (iso == hoy) 2.dp else 1.dp, if (iso == hoy) k.verde else if (feriado) k.rojo.copy(alpha = 0.6f) else k.linea, RoundedCornerShape(10.dp))
                            .clickable { alTocar(iso) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("$d", fontSize = 15.sp, fontWeight = if (domingo || feriado) FontWeight.Bold else FontWeight.Normal,
                                color = if (color != null) Color.White else if (domingo || feriado) k.rojo else k.texto)
                            val chico = when (marca?.tipo) { "dom", "fer" -> "${fmtHoras(marca.horas)}h"; "vac" -> "vac"; "fra" -> "franco"; "enf" -> "enfermo"; else -> if (feriado) "fer." else "" }
                            if (chico.isNotEmpty()) Text(chico, fontSize = 9.sp, color = if (color != null) Color.White else k.suave)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Leyenda() {
    val k = LocalColores.current
    @Composable fun punto(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c)); Spacer(Modifier.width(4.dp)); Text(t, fontSize = 11.sp, color = k.suave) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        punto(k.naranja, "Domingo 100 %"); punto(k.rojo, "Feriado"); punto(AZUL_VAC, "Vacaciones"); punto(GRIS_FRANCO, "Franco")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { punto(VERDE_ENFERMO, "Enfermo (con certificado)") }
    Text("Los días sin color son trabajo normal (ya van en el básico). Tocá un día para marcarlo.", fontSize = 11.sp, color = k.suave)
}

@Composable
private fun DialogoDia(iso: String, actual: DiaMarcado?, horasDef: Double, alCerrar: () -> Unit, alElegir: (DiaMarcado?, Boolean) -> Unit) {
    val k = LocalColores.current
    val ld = LocalDate.parse(iso)
    val esDomingo = ld.dayOfWeek.value == 7
    val feriado = Fechas.feriado(iso)
    var horas by remember { mutableStateOf(fmtHoras(actual?.horas?.takeIf { it > 0 } ?: horasDef)) }
    var repetir by remember { mutableStateOf(false) }
    fun h() = horas.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: horasDef
    AlertDialog(onDismissRequest = alCerrar,
        title = { Text(ld.dayOfWeek.getDisplayName(TextStyle.FULL, Locale("es", "AR")).replaceFirstChar { it.uppercase() } + " " + Fechas.diaYMes(iso)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            feriado?.let { Text("Feriado: ${it.nombre}", fontSize = 13.sp, color = k.rojo) }
            OutlinedTextField(horas, { horas = it }, Modifier.fillMaxWidth(), label = { Text("Horas (domingo o feriado)") }, singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
            if (esDomingo) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { repetir = !repetir }) {
                Checkbox(repetir, { repetir = it }); Text("Repetir domingo por medio en el mes", fontSize = 14.sp) }
            @Composable fun opcion(c: Color, t: String, al: () -> Unit) = Button(onClick = al, Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = c, contentColor = Color.White)) { Text(t) }
            opcion(k.naranja, "🟠 Domingo al 100 %") { alElegir(DiaMarcado("dom", h()), repetir) }
            opcion(k.rojo, "🔴 Feriado trabajado") { alElegir(DiaMarcado("fer", h()), false) }
            opcion(AZUL_VAC, "🔵 Vacaciones (solo este día)") { alElegir(DiaMarcado("vac"), false) }
            opcion(GRIS_FRANCO, "⚪ Franco / no trabajo") { alElegir(DiaMarcado("fra"), false) }
            opcion(VERDE_ENFERMO, "🤒 Enfermo (con certificado)") { alElegir(DiaMarcado("enf"), false) }
            OutlinedButton(onClick = { alElegir(null, false) }, Modifier.fillMaxWidth()) { Text("Día normal (sin marcar)") }
        } },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } })
}

/* ---------- Se lo debo al mes ---------- */

@Composable
private fun SeLoDeboAlMes(S: Estado, s: MiSueldo, alGuardar: (MiSueldo) -> Unit, alDevolver: () -> Unit) {
    val k = LocalColores.current
    var nombre by remember { mutableStateOf("") }
    var monto by remember { mutableStateOf("") }
    val agui = Aguinaldo.desde(S.crudo)
    Tarjeta {
        Titulo("🔁 Se lo debo al mes")
        Text("Gastos que sacaste de la plata del mes y vas a devolver con el aguinaldo.", fontSize = 13.sp, color = k.suave)
        s.deudas.filter { !it.devuelto }.forEach { d ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.n, color = k.texto, fontWeight = FontWeight.SemiBold)
                    Text(Fechas.diaYMes(d.date), fontSize = 12.sp, color = k.suave)
                }
                Text(dinero(d.amt), fontWeight = FontWeight.SemiBold, color = k.naranja)
                TextButton(onClick = { alGuardar(s.copy(deudas = s.deudas.filter { it.id != d.id })) }) { Text("✕", color = k.rojo) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(nombre, { nombre = it }, Modifier.weight(1.3f), label = { Text("Qué (ej. cubierta moto)") }, singleLine = true)
            CampoMonto(monto, { monto = it }, "Monto", Modifier.weight(1f))
        }
        TextButton(enabled = nombre.isNotBlank() && aNumero(monto) > 0, onClick = {
            alGuardar(s.copy(deudas = s.deudas + DeudaMes(System.currentTimeMillis(), nombre.trim(), aNumero(monto), Fechas.hoy())))
            nombre = ""; monto = ""
        }) { Text("+ Agregar", fontWeight = FontWeight.SemiBold) }
        if (s.pendiente >= 1) {
            HorizontalDivider(color = k.linea)
            Renglon("Total a devolver", dinero(s.pendiente), colorDer = k.naranja)
            val alcanza = agui.cobrado > 0 && agui.sinRepartir >= s.pendiente - 0.5
            Button(onClick = alDevolver, enabled = alcanza, modifier = Modifier.fillMaxWidth()) { Text("Devolver con el aguinaldo") }
            Text(if (alcanza) "La plata vuelve al mes y se reparte entre hoy y los días que quedan."
                 else if (agui.cobrado <= 0) "Cuando cobres el aguinaldo y lo cargues en Mi aguinaldo, se habilita este botón."
                 else "En Mi aguinaldo dejá al menos ${dinero(s.pendiente)} sin repartir (te quedan ${dinero(agui.sinRepartir)}).",
                fontSize = 12.sp, color = k.suave)
        }
        val devueltas = s.deudas.filter { it.devuelto }
        if (devueltas.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("✅ Ya devolviste ${dinero(devueltas.sumOf { it.amt })}", Modifier.weight(1f), fontSize = 13.sp, color = k.verde)
            TextButton(onClick = { alGuardar(s.copy(deudas = s.deudas.filter { !it.devuelto })) }) { Text("Limpiar", fontSize = 13.sp) }
        }
    }
}

/* ---------- Mis datos ---------- */

@Composable
private fun DatosSueldo(cfg: ConfigSueldo, alGuardar: (ConfigSueldo) -> Unit) {
    val k = LocalColores.current
    var basico by remember { mutableStateOf(textoMonto(cfg.basico)) }
    var divisor by remember { mutableStateOf(fmtHoras(cfg.divisor)) }
    var adic by remember { mutableStateOf("%.2f".format(cfg.adicPct).replace('.', ',')) }
    var noRem by remember { mutableStateOf(textoMonto(cfg.noRemunerativo)) }
    var desc by remember { mutableStateOf(cfg.descuentos.toString().replace('.', ',')) }
    var horas by remember { mutableStateOf(fmtHoras(cfg.horasDomingo)) }
    var plus by remember { mutableStateOf(cfg.plusVacacional) }
    var refriVac by remember { mutableStateOf(cfg.refriVac) }
    var ingreso by remember { mutableStateOf(cfg.ingreso.let { it.substring(5, 7) + "/" + it.take(4) }) }
    fun ingresoIso(): String = Regex("""(\d{1,2})\D+(\d{4})""").find(ingreso)?.let { m -> "%s-%02d".format(m.groupValues[2], m.groupValues[1].toInt().coerceIn(1, 12)) } ?: cfg.ingreso
    fun d(t: String, def: Double) = t.replace(',', '.').toDoubleOrNull() ?: def
    val dec = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
    Tarjeta {
        OutlinedTextField(ingreso, { ingreso = it }, Modifier.fillMaxWidth(), label = { Text("Mes en que entraste (MM/AAAA)") }, singleLine = true)
        Text("Con esto la app sabe tu fila de antigüedad en cada mes (por ejemplo, cuándo pasás a \"más de 20\").", fontSize = 12.sp, color = k.suave)
        CampoMonto(basico, { basico = it }, "Básico (solo si un mes no tiene escala)")
        OutlinedTextField(divisor, { divisor = it }, Modifier.fillMaxWidth(), label = { Text("Horas del mes (para el valor hora)") }, singleLine = true, keyboardOptions = dec)
        Text("Valor hora = básico de la escala ÷ estas horas. La hora extra al 100 % vale el doble.", fontSize = 12.sp, color = k.suave)
        OutlinedTextField(adic, { adic = it }, Modifier.fillMaxWidth(), label = { Text("Adic. art. 45 (% del básico)") }, singleLine = true, keyboardOptions = dec)
        CampoMonto(noRem, { noRem = it }, "Refrigerio (solo si un mes no tiene escala)")
        OutlinedTextField(desc, { desc = it }, Modifier.fillMaxWidth(), label = { Text("Descuentos (%)") }, singleLine = true, keyboardOptions = dec)
        OutlinedTextField(horas, { horas = it }, Modifier.fillMaxWidth(), label = { Text("Horas de cada domingo/feriado") }, singleLine = true, keyboardOptions = dec)
        Interruptor("Plus vacacional (÷ 25)", plus, { plus = it }, "Los días de vacaciones se pagan un poco más que un día común")
        Text("Refrigerio cuando estás de vacaciones", fontWeight = FontWeight.SemiBold, color = k.texto)
        listOf("nose" to "No sé (te muestro los dos casos)", "completo" to "Me lo pagan completo", "prop" to "Me lo descuentan por los días de vacaciones").forEach { (v, t) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { refriVac = v }) {
                RadioButton(refriVac == v, { refriVac = v }); Text(t, fontSize = 14.sp, color = k.texto) }
        }
        Button(onClick = { alGuardar(ConfigSueldo(aNumero(basico), d(divisor, 192.0), d(adic, 700.0 / 120).let { if (Math.abs(it - 5.83) < 0.006) 700.0 / 120 else it }, aNumero(noRem), d(desc, 18.88), d(horas, 4.0), plus, ingresoIso(), refriVac)) },
            Modifier.fillMaxWidth()) { Text("Guardar mis datos") }
    }
}

/* ---------- Escalas ---------- */

@Composable
private fun TarjetaEscalas(s: MiSueldo, mes: String, alEditar: (Escala) -> Unit, alNueva: () -> Unit, alVerFoto: (String) -> Unit) {
    val k = LocalColores.current
    var abierta by remember { mutableStateOf(false) }
    val fila = s.fila(mes)
    Tarjeta(Modifier.clickable { abierta = !abierta }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Titulo("📋 Escalas salariales"); Spacer(Modifier.weight(1f)); Text(if (abierta) "▲" else "▼", color = k.suave) }
        Text("${s.escalas.size} cargadas · 5ª categoría, tu fila: ${MiSueldo.FILAS[fila].lowercase()} años", fontSize = 13.sp, color = k.suave)
        if (abierta) {
            s.escalas.sortedByDescending { it.desde }.forEach { e ->
                HorizontalDivider(color = k.linea)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Desde ${nombreMes(e.desde)}", fontWeight = FontWeight.SemiBold, color = k.texto)
                        Text("Tu básico: ${dinero(e.filas.getOrElse(fila) { 0.0 })} · refrigerio ${dinero(e.refrigerio)}" +
                            (e.fijoMes?.let { " · fija ${dinero(e.fijo)} en ${nombreMes(it).substringBefore(' ')}" } ?: ""), fontSize = 12.sp, color = k.suave)
                    }
                    e.foto?.let { f -> TextButton(onClick = { alVerFoto(f) }) { Text("Foto") } }
                    TextButton(onClick = { alEditar(e) }) { Text("Editar") }
                }
            }
            HorizontalDivider(color = k.linea)
            FilledTonalButton(onClick = alNueva, Modifier.fillMaxWidth()) { Text("+ Cargar escala nueva") }
            Text("Cada escala rige desde su mes hasta que empieza la siguiente. Si todavía no salió la nueva, uso la última.", fontSize = 12.sp, color = k.suave)
        }
    }
}

@Composable
private fun DialogoEscala(e0: Escala, nueva: Boolean, carpeta: File, alCerrar: () -> Unit, alBorrar: () -> Unit, alGuardar: (Escala) -> Unit) {
    val k = LocalColores.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var desde by remember { mutableStateOf(e0.desde) }
    val filas = remember { mutableStateListOf(*e0.filas.let { it + List((6 - it.size).coerceAtLeast(0)) { 0.0 } }.map { textoMonto(it) }.toTypedArray()) }
    var refri by remember { mutableStateOf(textoMonto(e0.refrigerio)) }
    var conFijo by remember { mutableStateOf(e0.fijoMes != null) }
    var fijo by remember { mutableStateOf(textoMonto(e0.fijo)) }
    var fijoMes by remember { mutableStateOf(e0.fijoMes ?: e0.desde) }
    var foto by remember { mutableStateOf(e0.foto) }
    var borrar by remember { mutableStateOf(false) }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) alcance.launch {
            runCatching { withContext(Dispatchers.IO) { ConvertirJpg.aArchivo(ctx, u, File(carpeta, "escala_${e0.id}.jpg")).name } }.onSuccess { foto = it }
        }
    }
    @Composable fun selectorMes(t: String, v: String, al: (String) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
        Text(t, Modifier.weight(1f), fontSize = 14.sp, color = k.texto)
        TextButton(onClick = { al(mesMas(v, -1)) }) { Text("◀") }
        Text(nombreMes(v), fontWeight = FontWeight.SemiBold, color = k.texto)
        TextButton(onClick = { al(mesMas(v, 1)) }) { Text("▶") }
    }
    AlertDialog(onDismissRequest = alCerrar,
        title = { Text(if (nueva) "Escala nueva" else "Escala") },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            selectorMes("Rige desde", desde) { desde = it }
            Text("Básico de 5ª categoría (mantenimiento) por antigüedad:", fontSize = 13.sp, color = k.suave)
            MiSueldo.FILAS.forEachIndexed { i, n -> CampoMonto(filas[i], { filas[i] = it }, n) }
            CampoMonto(refri, { refri = it }, "Refrigerio (no remunerativo)")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { conFijo = !conFijo }) {
                Checkbox(conFijo, { conFijo = it }); Text("Tiene una suma fija extra de un solo mes", fontSize = 14.sp) }
            if (conFijo) {
                CampoMonto(fijo, { fijo = it }, "Suma fija (no remunerativa)")
                selectorMes("Se cobra con el sueldo de", fijoMes) { fijoMes = it }
            }
            TextButton(onClick = { galeria.launch("image/*") }) { Text(if (foto != null) "📷 Foto de la escala ✓ (cambiar)" else "📷 Guardar foto de la escala") }
            if (!nueva) TextButton(onClick = { borrar = true }) { Text("Borrar esta escala", color = k.rojo) }
            if (borrar) Text("¿Seguro? Tocá Borrar de nuevo.", color = k.rojo, fontSize = 13.sp)
            if (borrar) TextButton(onClick = alBorrar) { Text("Borrar", color = k.rojo, fontWeight = FontWeight.Bold) }
        } },
        confirmButton = { TextButton(enabled = filas.any { aNumero(it) > 0 }, onClick = {
            alGuardar(Escala(e0.id, desde, filas.map { aNumero(it) }, aNumero(refri),
                if (conFijo) aNumero(fijo) else 0.0, if (conFijo && aNumero(fijo) > 0) fijoMes else null, foto))
        }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } })
}
