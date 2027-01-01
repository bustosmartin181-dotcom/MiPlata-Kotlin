package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.*
import kotlinx.serialization.json.JsonObject
import java.time.YearMonth

/* 🌊 Las cuatro pantallas de "El dique" (Dique, Cobro, Gastos, El año) y "Todo lo demás".
   No hacen cuentas propias: muestran lo de Nucleo.calcular y Dique, y cada botón llama a una acción del almacén. */

/** Lo que pueden hacer estas pantallas. */
class AccionesDique(
    val ir: (String) -> Unit,                         // "cobro", "gastos", "anio", "todo", "plan", "dias", "hoy", "ajustes", "aguinaldo"
    val abrir: (String) -> Unit,                      // las hojas de siempre: "cuentas", "sueldo", "cobrar"…
    val porMes: (Double) -> Unit,
    val separarAhora: () -> Unit,
    val yaPase: (Double) -> Unit,
    val configurar: () -> Unit,
    val sacar: () -> Unit,
    val cuota: (Int?) -> Unit,                        // abrir la hoja de cuotas (null = una compra nueva)
    val cuotaAlDique: (Int, Boolean) -> Unit,
    val compra: (Int?) -> Unit,                       // una compra de GOcuotas (null = una nueva)
    val tope: (String) -> Unit,
    val unaVez: (List<Pair<String, Double>>) -> Unit, // gastos de una sola vez del próximo cobro
    val agregarUnaVez: () -> Unit,
    val tocar: (Movimiento) -> Unit,
    val abrirMP: () -> Unit,
    val abrirViaje: (() -> Unit)?,                    // null = Mis vacaciones no está instalada
    val persona: (GrupoTaller) -> Unit,
    val empezarPeriodo: () -> Unit,
    val mes: (preparar: Boolean) -> Unit,             // la lista de gastos: la del cobro que viene o la de ahora
    val avisos: () -> Unit,                           // "Que no se me pase"
    val avisosListos: Boolean,                        // el teléfono deja que los avisos lleguen
)

/** "Entran $X" según el objetivo: a dónde se llega con lo que se separa. */
private fun cuando(o: JsonObject, d: Dique, hoy: String, hay: Double): String {
    val anio = anioVista(o); val dic = Dique.anio(o, hoy, anio).last().total
    return when {
        d.meta > 0 && hay >= d.meta -> "¡Llegaste a los ${dinero(d.meta)}!"
        d.meta > 0 -> Dique.llega(o, hoy)?.let { "Llegás a ${dinero(d.meta)} en ${Dique.nombreMes(it, anio)}." } ?: "Poné cuánto separar por mes para saber cuándo llegás a ${dinero(d.meta)}."
        d.entra > 0 || dic > hay + 0.5 -> "A este ritmo, a fin de $anio tenés ${dinero(dic)}."
        else -> "Poné cuánto separar en cada cobro."
    }
}

/** El año que se está llenando: en el período que empezó en diciembre ya se mira el que viene. */
fun anioVista(o: JsonObject): Int = runCatching { YearMonth.parse((o["start"].texto() ?: Fechas.hoy()).take(7)).plusMonths(1).year }.getOrDefault(java.time.LocalDate.now().year)

@Composable
private fun Pantalla(fondo: Color, contenido: @Composable ColumnScope.() -> Unit) {
    val a = aguas()
    Column(Modifier.fillMaxSize().background(a.agua).verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(fondo), content = contenido)
        Spacer(Modifier.fillMaxWidth().navigationBarsPadding().height(104.dp))
    }
}

/* ---------- 1. El dique ---------- */

@Composable
fun PantallaDique(S: Estado, o: JsonObject, c: Calculo, a: AccionesDique, taller: Taller = Taller(), avisos: (@Composable () -> Unit)? = null) {
    val g = aguas(); val hoy = Fechas.hoy(); val d = Dique.desde(o)
    val hay = Dique.total(S, c)
    val anio = remember(o, hoy) { Dique.anio(o, hoy, anioVista(o)) }
    /* Con monto, el muro marca cuánto falta; sin monto, hasta dónde llega el agua en cada parte del año */
    val lleno = if (d.meta > 0) d.meta else maxOf(anio.last().total, hay, 1.0) * 1.08
    val marcas = if (d.meta > 0) listOf(.25f, .5f, .75f, 1f).map { it to "${(it * 100).toInt()}%" }
        else if (!d.on) emptyList() else listOf(2, 5, 8, 11).map { (anio[it].total / lleno).toFloat() to MES_CORTO[it] }.filter { it.first > 0.04f }
            .fold(emptyList()) { l, x -> if (l.isNotEmpty() && x.first - l.last().first < 0.07f) l else l + x }
    val presupuesto = c.quedaHoy + c.gastoHoy; val pasado = c.quedaHoy < 0

    Pantalla(g.papel) {
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(g.cieloAlto, g.cieloMedio, g.cieloBajo))).statusBarsPadding()) {
            Column(Modifier.padding(horizontal = 18.dp)) {
                Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Letra(if (d.on) d.nombre else "Mi plata", 17.sp, g.tinta, Modifier.weight(1f).then(if (d.on) Modifier.clickable(onClick = a.configurar) else Modifier), FontWeight.SemiBold, 1)
                    if (S.ocultar) TextButton(onClick = { a.abrir("ojo") }) { Letra(if (Privacidad.oculto) "Ver" else "Ocultar", 16.sp, g.tinta, peso = FontWeight.ExtraBold) }
                    TextButton(onClick = { a.ir("todo") }) { Letra("Todo lo demás", 16.sp, g.tinta, peso = FontWeight.ExtraBold) }
                    IconButton(onClick = { a.ir("ajustes") }) { Icon(Icons.Outlined.Settings, "Ajustes", Modifier.size(28.dp), tint = g.tinta) }
                }
                LetraJusta(dinero(hay), 46.sp, g.tinta, peso = FontWeight.ExtraBold)
                Letra(if (d.on) "guardados en el dique. " + cuando(o, d, hoy, hay) else "guardados. Elegí para qué ahorrás y la app lo separa antes de repartir el sueldo.", 18.sp, g.tinta, peso = FontWeight.SemiBold)
            }
            EscenaDique((hay / lleno).toFloat(), marcas, if (presupuesto > 0) (c.quedaHoy / presupuesto).toFloat() else 0f,
                "Un dique de montaña: " + if (d.meta > 0) "lleno al ${(hay / d.meta * 100).toInt().coerceIn(0, 100)} por ciento" else "con lo que llevás juntado")
        }
        PasosDeArranque(S, o, a)
        val dias = remember(o, hoy) { Preparar.diasSinAnotar(S, hoy) }
        if (EnCero.es(S, c) && hoy < S.end) Column(Modifier.fillMaxWidth().background(g.agua).padding(18.dp)) {
            Letra("Hasta que cobres", 24.sp, g.sobreAgua, peso = FontWeight.ExtraBold)
            LetraJusta(dinero(0.0), 56.sp, g.sobreAgua, peso = FontWeight.ExtraBold)
            Letra("Cobrás el ${diaLargo(S.end)}. Ese día arrancás limpio, con todo ya separado.", 16.sp, g.espuma, Modifier.padding(top = 4.dp, bottom = 14.dp))
            BotonDique("Me entró plata", Tono.ARENA) { a.abrir("empezar") }
        } else if (Dique.sinDatos(S, hoy)) { if (hoy < S.end) SinAnotar(S, o, dias, a) } else Column(Modifier.fillMaxWidth().background(g.agua).clickable(onClickLabel = "Ver día por día") { a.ir("dias") }.padding(horizontal = 18.dp, vertical = 18.dp)) {
            Letra(if (pasado) "Hoy te pasaste" else "Hoy podés gastar", 24.sp, g.sobreAgua, peso = FontWeight.ExtraBold)
            LetraJusta(dinero(Math.abs(c.quedaHoy)), 56.sp, if (pasado) Color(0xFFFFB9A3) else g.sobreAgua, Modifier.padding(bottom = 8.dp), FontWeight.ExtraBold)
            BarraAgua(if (presupuesto > 0) (c.quedaHoy / presupuesto).toFloat() else 0f, g.hondo, g.claro)
            val gasto = if (c.gastoHoy > 0.5) "Ya gastaste ${dinero(c.gastoHoy)}. " else ""
            Letra(gasto + when {
                pasado && c.manana != null -> "Se descuenta de mañana: vas a tener ${dinero(c.manana)}. El dique no se toca."
                pasado -> "El dique no se toca."
                c.reparteHoy && c.faltan > 1 -> "Lo que no uses se reparte en los ${c.faltan - 1} días que quedan."
                c.fondo.activo -> "Lo que no uses hoy cae al dique."
                else -> "Lo que no uses hoy pasa a mañana."
            }, 16.sp, g.espuma, Modifier.padding(top = 10.dp))
        }
        avisos?.invoke()
        val deHoy = S.spent.filter { it.date == hoy && !it.esMeta }.sortedByDescending { it.id }
        if (deHoy.isNotEmpty()) Papel("Lo de hoy") {
            deHoy.take(6).forEach { e -> Linea(e.note.ifBlank { if (e.amt < 0) "Entrada" else e.cat ?: "Gasto" }, if (e.dev == 1) "te lo deben" else e.cat,
                if (e.amt < 0) "+" + dinero(-e.amt) else dinero(e.amt), if (e.amt < 0) g.agua.takeIf { !g.noche } ?: g.claro else null) { a.tocar(e) } }
            if (deHoy.size > 6) Linea("Ver los ${deHoy.size} de hoy") { a.ir("gastos") }
        }
        Papel("Lo que viene") {
            val cobro = S.end
            val (viene, estimado) = remember(o) { Preparar.sueldoQueViene(o) }
            if (cobro >= hoy) Linea("Sueldo del ${diaLargo(cobro)}", if (estimado) "Estimado. Mirá cómo se reparte" else "Mirá cómo se reparte", dinero(viene)) { a.ir("cobro") }
            val falta = S.items.withIndex().filter { (_, i) -> !i.p && i.a > 0 && !Dique.esDelDique(i) }
            if (falta.isNotEmpty()) Linea("Falta pagar este mes", falta.take(3).joinToString(", ") { it.value.n.ifBlank { "Gasto" } } + if (falta.size > 3) " y ${falta.size - 3} más" else "", dinero(falta.sumOf { it.value.a })) { a.ir("plan") }
            if (Volvimos.sePuede(o, hoy) && Volvimos.cargado(o) == null && Volvimos.mariela(S) > 0)
                Linea("¿Volvió plata del viaje?", "Cubre primero lo que le devolvés a Mariela", "Cargar") { a.abrir("volvimos") }
            Preparar.dudas(S).let { l -> if (l.isNotEmpty()) Linea("Montos a confirmar", l.joinToString(", ") { it.n }, "Ver") { a.mes(false) } }
            val compras = Compras.de(S).filter { !it.terminada }
            compras.groupBy { it.grupo }.forEach { (n, l) -> val v = l.first().vence; val ya = l.filter { it.vence == v }
                Linea(n, "Vence el ${Fechas.diaYMes(v)}: " + ya.joinToString(", ") { it.nombre } + if (l.size > ya.size) ". Después, ${l[ya.size].nombre} el ${Fechas.diaYMes(l[ya.size].vence)}" else "", dinero(ya.sumOf { it.monto })) { a.ir("gastos") } }
            Dique.cuotas(S).filter { it.grupo == null }.sortedBy { it.ultimo }.take(3).forEach { q ->
                Linea(q.nombre, "Cuota ${q.actual} de ${q.total}, termina en ${Dique.nombreMes(q.ultimo, anioVista(o))}", dinero(q.monto)) { a.ir("gastos") } }
            LeDebo.pendientes(o).filter { it.monto > 0 }.let { l -> if (l.isNotEmpty()) Linea("Devolverle a Mariela", "vence el ${Fechas.diaYMes(l.first().vence.ifEmpty { cobro })}", dinero(l.sumOf { it.monto })) { a.ir("plan") } }
            deudas(S).filter { it.monto > 0 }.let { l -> if (l.isNotEmpty() && Secciones.prendida("medeben")) Linea("Te deben", if (l.size == 1) "una cosa anotada" else "${l.size} cosas anotadas", dinero(l.sumOf { it.monto })) { a.ir("hoy") } }
            if (a.abrirViaje != null && Secciones.prendida("vacaciones")) Linea("Mis vacaciones", "Se abre la app del viaje", "Abrir", alTocar = a.abrirViaje)
            BotonDique("Recordame algo", Tono.SOL, Modifier.fillMaxWidth().padding(top = 8.dp), alTocar = a.avisos)
            if (d.on && hay >= 1) BotonDique("Necesito sacar del dique", Tono.ARENA, Modifier.fillMaxWidth().padding(top = 8.dp), alTocar = a.sacar)
        }
    }
}

/** "jueves 7 de enero" */
fun diaLargo(iso: String) = Fechas.nombreDia(Fechas.dia(iso)) + " " + iso.substring(8, 10).trimStart('0') + " de " + Dique.nombreMes(iso)

/** Los pasos para arrancar, en orden y de a uno. Se va solo cuando están todos. */
@Composable
private fun PasosDeArranque(S: Estado, o: JsonObject, a: AccionesDique) {
    if (S.demo) return
    val g = aguas(); val hoy = Fechas.hoy(); val d = Dique.desde(o); val naranja = Dique.naranjaSinCuotas(S); val mes = Dique.nombreMes(S.end)
    class Paso(val titulo: String, val detalle: String, val listo: Boolean, val boton: String, val alTocar: () -> Unit)
    val pasos = buildList {
        add(Paso("Armá tu dique", "Para qué ahorrás y cuánto se separa en cada cobro.", d.on, "Armar mi dique", a.configurar))
        if (naranja != null) add(Paso("Poné la ${S.items[naranja].n} en cuotas", "Así la app sabe cuándo termina y qué hacer después con esa plata.", false, "Ponerla en cuotas") { a.cuota(naranja) })
        if (Dique.separado(S) <= 0 && hoy < S.end && Fechas.dia(S.end) - Fechas.dia(hoy) <= 10) add(Paso("Prepará $mes", "Tus gastos ya vienen puestos: confirmás y corregís lo que cambió.", Preparar.listo(o), "Preparar $mes") { a.mes(true) })
        add(Paso("Que los avisos te lleguen", "Con el teléfono bloqueado y encima de cualquier app.", a.avisosListos, "Activar los avisos", a.avisos))
    }
    val sigue = pasos.firstOrNull { !it.listo } ?: return
    Column(Modifier.fillMaxWidth().background(g.papel).padding(horizontal = 18.dp, vertical = 20.dp)) {
        Letra("Para arrancar", 24.sp, g.tinta, peso = FontWeight.ExtraBold)
        pasos.forEachIndexed { i, p ->
            val ahora = p === sigue
            Row(Modifier.fillMaxWidth().clickable(enabled = !ahora, role = Role.Button, onClick = p.alTocar).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(32.dp).background(if (p.listo) g.agua else if (ahora) g.sol else g.arena, CircleShape), contentAlignment = Alignment.Center) {
                    Letra(if (p.listo) "✓" else "${i + 1}", 16.sp, if (p.listo) Color.White else if (ahora) g.oscura else g.tinta, peso = FontWeight.ExtraBold) }
                Column(Modifier.weight(1f).padding(top = 4.dp)) {
                    Letra(p.titulo, 17.sp, if (p.listo) g.sub else g.tinta, peso = if (ahora) FontWeight.ExtraBold else FontWeight.SemiBold)
                    if (ahora) { Letra(p.detalle, 15.sp, g.sub, Modifier.padding(top = 2.dp, bottom = 10.dp)); BotonDique(p.boton, Tono.SOL, alTocar = p.alTocar) }
                }
            }
        }
    }
}

/** Hace días que no se anota nada: en vez de un número inventado, cómo seguir. */
@Composable
private fun SinAnotar(S: Estado, o: JsonObject, dias: Int, a: AccionesDique) {
    val g = aguas(); val mes = Dique.nombreMes(S.end); val cerca = Fechas.dia(S.end) - Fechas.dia(Fechas.hoy()) <= 10
    Column(Modifier.fillMaxWidth().background(g.agua).padding(18.dp)) {
        Letra("Hace $dias días que no anotás", 24.sp, g.sobreAgua, peso = FontWeight.ExtraBold)
        Letra("Por eso no te digo cuánto podés gastar hoy: sería inventado. " + when {
            !cerca -> "Poné cuánta plata tenés y seguimos desde ahí, sin cargar lo de atrás."
            Preparar.listo(o) -> "Lo de atrás ya fue. ${mes.replaceFirstChar { it.uppercase() }} está preparado: cobrás el ${diaLargo(S.end)} y arrancás limpio."
            else -> "Lo de atrás ya fue: prepará $mes y arrancás limpio cuando cobres, el ${diaLargo(S.end)}."
        }, 16.sp, g.espuma, Modifier.padding(top = 6.dp, bottom = 14.dp))
        BotonDique("Poner cuánto tengo hoy", Tono.ARENA) { a.abrir("empezar") }
    }
}

/** Un aviso que pide algo: qué pasa y un botón. */
@Composable
fun AvisoDique(titulo: String, detalle: String, boton: String, otro: Pair<String, () -> Unit>? = null, alTocar: () -> Unit) {
    val g = aguas()
    Column(Modifier.fillMaxWidth().background(g.agua).padding(top = 7.dp).background(g.arena).padding(horizontal = 18.dp, vertical = 16.dp)) {
        Letra(titulo, 19.sp, g.tinta, peso = FontWeight.ExtraBold); Letra(detalle, 15.sp, g.sub, Modifier.padding(top = 2.dp, bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonDique(boton, Tono.SOL, Modifier.weight(1f), alTocar = alTocar)
            otro?.let { (t, f) -> BotonDique(t, Tono.TINTA, Modifier.weight(1f), alTocar = f) }
        }
    }
}

/* ---------- 2. El cobro ---------- */

@Composable
fun PantallaCobro(S: Estado, o: JsonObject, c: Calculo, a: AccionesDique) {
    val g = aguas(); val hoy = Fechas.hoy(); val d = Dique.desde(o)
    val separado = Dique.separado(S)
    var este by remember(S.start) { mutableStateOf(separado > 0 && Fechas.dia(S.end) - Fechas.dia(hoy) > 7) }
    var ah by remember(d.porMes) { mutableDoubleStateOf(d.porMes) }
    val r = remember(o, hoy, este, ah) { if (este) Dique.esteMes(o, hoy) else Dique.proximo(o, hoy, ah) }
    val tope = maxOf(50_000.0, Math.floor(S.sueldo * 0.4 / PASO) * PASO, d.porMes)
    fun poner(n: Double) { val v = n.coerceIn(0.0, tope); ah = v; if (v != d.porMes) a.porMes(v) }

    Pantalla(g.cieloMedio) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp).padding(top = 12.dp)) {
            Letra(if (este) "Cobraste. Primero, lo tuyo." else "Cuando cobres, primero lo tuyo.", 36.sp, g.tinta, peso = FontWeight.ExtraBold)
            Opciones(listOf("Este mes", "Próximo cobro"), if (este) 0 else 1, Modifier.padding(top = 14.dp)) { este = it == 0 }
            if (!d.on) { Spacer(Modifier.height(12.dp)); BotonDique("Armar mi dique", Tono.SOL, alTocar = a.configurar) }
            else Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(g.papel, RoundedCornerShape(20.dp)).padding(16.dp)) {
                Letra("Al dique en cada cobro", 15.sp, g.sub)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Redondo("−", "Separar menos") { poner(Math.ceil((ah - 10_000) / PASO) * PASO) }
                    LetraJusta(dinero(ah), 34.sp, g.tinta, Modifier.weight(1f).padding(horizontal = 6.dp), FontWeight.ExtraBold, centro = true)
                    Redondo("+", "Separar más") { poner(Math.floor((ah + 10_000) / PASO) * PASO) }
                }
                Slider(ah.toFloat(), { ah = Math.round(it / PASO) * PASO.toDouble() }, Modifier.semantics { contentDescription = "Cuánto va al dique en cada cobro" },
                    valueRange = 0f..tope.toFloat(), onValueChangeFinished = { poner(ah) },
                    colors = SliderDefaults.colors(thumbColor = g.agua, activeTrackColor = g.agua, inactiveTrackColor = g.raya))
                if (d.liberado > 0) Letra("Más ${dinero(d.liberado)} por las cuotas que ya terminaste.", 15.sp, g.tinta, Modifier.padding(bottom = 4.dp), FontWeight.SemiBold)
                Letra(cuando(Dique.poner(o, d.copy(porMes = ah)), d.copy(porMes = ah), hoy, Dique.total(S, c)), 15.sp, g.sub)
            }
            Spacer(Modifier.height(16.dp))
        }
        val salidas = buildList {
            add(Salida("Al dique, primero", r.dique, if (r.dique > 0) "esto no se reparte" else if (este) "este mes no separaste" else "todavía nada"))
            if (r.fijos.isNotEmpty()) add(Salida("Gastos fijos", r.fijos.sumOf { it.second }, if (r.fijos.size == 1) r.fijos[0].first else "son ${r.fijos.size}, tocá para editarlos") { a.mes(!este) })
            r.cuotas.take(4).forEach { (n, m) -> add(Salida(n, m, "en cuotas") { a.ir("gastos") }) }
            if (r.cuotas.size > 4) add(Salida("Otras cuotas", r.cuotas.drop(4).sumOf { it.second }) { a.ir("gastos") })
            r.unaVez.take(4).forEach { (n, m) -> add(Salida(n, m, "una sola vez")) }
            if (r.unaVez.size > 4) add(Salida("Otros de una vez", r.unaVez.drop(4).sumOf { it.second }))
            if (r.planes > 0) add(Salida("Mis planes", r.planes) { a.ir("plan") })
        }
        val estima = remember(o) { Preparar.sueldo(o) <= 0 && Preparar.estimado(o) > 0 }
        RioCobro(r.total, salidas, if (este) "Lo que entró" else if (estima) "Sueldo estimado" else "Sueldo")
        Column(Modifier.fillMaxWidth().background(g.agua).padding(horizontal = 18.dp).padding(top = 4.dp, bottom = 22.dp)) {
            Letra("Lo que baja por la acequia", 16.sp, g.espuma)
            LetraJusta("${dinero(r.porDia)} por día", 38.sp, if (r.libre < 0) Color(0xFFFFB9A3) else g.sobreAgua, peso = FontWeight.ExtraBold)
            Letra(when {
                r.libre < 0 -> "No alcanza: bajá lo que va al dique o revisá los gastos fijos."
                este -> "Repartido en los ${r.dias} días del período."
                else -> "Son ${r.dias} días, del ${Fechas.diaYMes(r.inicio)} al próximo cobro, " + (if (estima) "con lo que calcula Mi sueldo, vacaciones incluidas." else if (Preparar.sueldo(o) > 0) "con el sueldo que pusiste." else "con el mismo sueldo de ahora.") +
                    if (r.dique > 0) " Sin guardar nada serían ${dinero((r.libre + r.dique) / r.dias)}." else ""
            }, 16.sp, g.espuma, Modifier.padding(top = 4.dp))
        }
        val deQuien = Dique.nombreMes(if (este) S.start else S.end)
        Papel("Los gastos de $deQuien", if (este) "Cambiá un monto, sacá o agregá cuando quieras: lo del día se acomoda solo." else if (Preparar.listo(o)) "Ya están preparados. Los podés cambiar hasta que cobres, y después también." else "Ya vienen puestos con lo último que pagaste. Confirmalos antes de cobrar.") {
            BotonDique(if (este || Preparar.listo(o)) "Editar los gastos" else "Preparar $deQuien", if (este || Preparar.listo(o)) Tono.ARENA else Tono.SOL) { a.mes(!este) } }
        val pasar = Dique.paraPasar(S, c)
        when {
            este && d.on && separado <= 0 && d.entra > 0 -> Papel("Este mes todavía no separaste", "Si lo hacés ahora, salen ${dinero(d.entra)} de lo que te queda: unos ${dinero(d.entra / c.faltan.coerceAtLeast(1))} menos por día hasta el cobro.") {
                BotonDique("Separar ${dinero(d.entra)} ahora", Tono.SOL, alTocar = a.separarAhora) }
            c.fondo.activo && pasar >= 1 -> Papel("Ahora separala de verdad", "La app no puede mover plata por vos. Pasala a tu Reserva de Mercado Pago y marcala acá.") {
                BotonDique("Abrir Mercado Pago", Tono.ARENA, alTocar = a.abrirMP); Spacer(Modifier.height(8.dp))
                BotonDique("Ya pasé ${dinero(pasar)} a la Reserva", Tono.SOL) { a.yaPase(pasar) } }
            d.on && c.fondo.activo && c.fondo.total >= 1 -> Papel("Tu Reserva está al día", "Lo que dice el dique ya lo pasaste a la Reserva.")
        }
        Papel("Una sola vez, en el próximo cobro", "Algo que hay que pagar o reponer una vez y no se repite.") {
            S.proximos.forEachIndexed { i, x -> Linea(x.n.ifBlank { "Gasto" }, "tocá para sacarlo", dinero(x.a)) { a.unaVez(S.proximos.filterIndexed { j, _ -> j != i }.map { it.n to it.a }) } }
            BotonDique("Agregar algo", Tono.ARENA, Modifier.fillMaxWidth().padding(top = 8.dp), alTocar = a.agregarUnaVez)
        }
    }
}
private const val PASO = 5_000

@Composable
private fun Redondo(t: String, que: String, alTocar: () -> Unit) {
    val g = aguas()
    Box(Modifier.size(50.dp).clip(CircleShape).background(g.sol).clickable(role = Role.Button, onClick = alTocar).semantics { contentDescription = que }, contentAlignment = Alignment.Center) {
        Letra(t, 28.sp, g.oscura, peso = FontWeight.ExtraBold) }
}

/* ---------- 3. Gastos y cuotas ---------- */

@Composable
fun PantallaGastos(S: Estado, o: JsonObject, a: AccionesDique, taller: Taller = Taller()) {
    val g = aguas(); val d = Dique.desde(o); val anio = anioVista(o)
    val cuotas = Dique.cuotas(S).filter { it.grupo == null }.sortedBy { it.ultimo }; val grupos = Compras.de(S).groupBy { it.grupo }
    Pantalla(g.papel) {
        Spacer(Modifier.fillMaxWidth().background(g.cieloMedio).statusBarsPadding())
        Dique.naranjaSinCuotas(S)?.let { k -> AvisoDique("${S.items[k].n} no dice cuántas cuotas le quedan", "Ponela en cuotas y la app sabe cuándo termina y qué hacer con esa plata después.", "Ponerla en cuotas") { a.cuota(k) } }
        grupos.forEach { (n, l) ->
            val vivas = l.filter { !it.terminada }; val faltan = vivas.sumOf { it.faltan }
            Papel("$n: " + when (faltan) { 0 -> "todo pagado"; 1 -> "te queda 1 cuota"; else -> "te quedan $faltan cuotas" },
                if (vivas.isEmpty()) "No debés nada." else "${if (vivas.size == 1) "En una compra" else "En ${vivas.size} compras"}. En total faltan ${dinero(vivas.sumOf { it.falta })}.") {
                l.forEach { c -> Linea(c.nombre + if (c.que.isNotEmpty()) " (${c.que})" else "", if (c.terminada) "Terminada" else "Cuota ${c.proxima} de ${c.total}, vence el ${Fechas.diaYMes(c.vence)}. Tocá para cambiarla", dinero(c.monto)) { a.compra(c.indice) } }
                vivas.maxOfOrNull { it.venceCuota(it.total) }?.let { u -> Letra("La última vence el ${Fechas.diaYMes(u)}.", 15.sp, g.sub, Modifier.padding(top = 12.dp)) }
                BotonDique("Agregar una compra", Tono.SOL, Modifier.fillMaxWidth().padding(top = 10.dp)) { a.compra(null) }
            }
        }
        cuotas.forEach { q ->
            Papel("${q.nombre}: " + when (q.faltan) { 0 -> "terminada"; 1 -> "te queda 1 cuota"; else -> "te quedan ${q.faltan} cuotas" },
                "Plan de ${q.total} cuotas. La última es en ${Dique.nombreMes(q.ultimo, anio)}.") {
                GrillaCuotas(q, S.start)
                Linea("Valor de la cuota", "Por mes. Tocá para corregirla", dinero(q.monto)) { a.cuota(q.indice) }
                if (q.faltan > 0) Linea("Falta pagar", if (q.pagada) "la de este mes ya está paga" else "contando la de este mes", dinero(q.monto * q.faltan))
                Letra("En ${Dique.nombreMes(q.libera, anio)} se liberan ${dinero(q.monto)} por mes", 20.sp, g.tinta, Modifier.padding(top = 14.dp), FontWeight.ExtraBold)
                Letra("Lo decidís ahora, así no se pierden en el día a día.", 15.sp, g.sub, Modifier.padding(bottom = 10.dp))
                Opciones(listOf("Van al dique", "Van al día a día"), if (q.alDique) 0 else 1) { a.cuotaAlDique(q.indice, it == 0) }
            }
        }
        val rubros = Dique.rubros(S, d.topes); val escapo = rubros.filter { it.pasado }.sumOf { it.gastado - it.tope }
        Papel(if (escapo > 0) "Por acá se te escaparon ${dinero(escapo)}" else "En qué se fue este mes",
            if (rubros.isEmpty()) "Todavía no anotaste gastos en este período." else "Tocá un rubro para ponerle un tope por mes. Lo que se pasa queda en rojo.") {
            val mayor = rubros.maxOfOrNull { it.gastado } ?: 1.0
            rubros.forEach { r ->
                Column(Modifier.fillMaxWidth().clickable(enabled = r.nombre != Dique.SIN_RUBRO || r.tope > 0, role = Role.Button) { a.tope(r.nombre) }) {
                    Raya()
                    Row(Modifier.padding(top = 11.dp, bottom = 6.dp)) {
                        Letra(r.nombre, 16.sp, g.tinta, Modifier.weight(1f), FontWeight.SemiBold)
                        Letra(dinero(r.gastado), 17.sp, if (r.pasado) g.ladrillo else g.tinta, peso = FontWeight.ExtraBold)
                    }
                    BarraAgua((r.gastado / (if (r.tope > 0) r.tope else mayor.coerceAtLeast(1.0))).toFloat(), if (g.noche) g.raya else Color(0xFFE9DCC0), if (r.pasado) g.ladrillo else if (g.noche) g.claro else g.agua)
                    Letra(when { r.pasado -> "Se pasó ${dinero(-r.queda)} del tope de ${dinero(r.tope)}"; r.tope > 0 -> "Quedan ${dinero(r.queda)} del tope de ${dinero(r.tope)}"
                        r.nombre == Dique.SIN_RUBRO -> "Elegiles un rubro tocándolos abajo"; else -> "Sin tope" }, 14.sp, g.sub, Modifier.padding(top = 4.dp, bottom = 11.dp))
                }
            }
            Linea("Gastos fijos del mes", "Cambiar montos, sacar o agregar", dinero(S.items.filter { !Dique.esDelDique(it) }.sumOf { it.a })) { a.mes(false) }
            if (Compras.GOCUOTAS !in grupos) BotonDique("Agregar una compra de ${Compras.GOCUOTAS}", Tono.ARENA, Modifier.fillMaxWidth().padding(top = 8.dp)) { a.compra(null) }
            BotonDique("Agregar otra compra en cuotas", Tono.ARENA, Modifier.fillMaxWidth().padding(top = 8.dp)) { a.cuota(null) }
        }
        Box(Modifier.fillMaxWidth().background(g.agua).padding(horizontal = 12.dp, vertical = 14.dp)) { TarjetaGastosYEntradas(S, a.tocar, taller, a.persona) }
    }
}

/** Una cajita por cuota: llenas las pagas, amarilla la de este período. */
@Composable
private fun GrillaCuotas(q: Dique.Cuota, inicio: String) {
    val g = aguas(); val mes0 = YearMonth.parse(inicio.take(7)).minusMonths((q.actual - 1).toLong()); val borde = if (g.noche) g.claro else g.agua
    val ver = if (q.total <= 24) 1..q.total else q.actual..minOf(q.total, q.actual + 11)
    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        ver.chunked(6).forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                fila.forEach { n ->
                    val paga = n < q.actual || (n == q.actual && q.pagada); val esta = n == q.actual && !q.pagada
                    Column(Modifier.weight(1f).background(if (paga) g.agua else if (esta) g.sol else Color.Transparent, RoundedCornerShape(12.dp))
                        .border(2.dp, if (esta) g.oscura else if (paga) g.agua else borde, RoundedCornerShape(12.dp)).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val color = if (paga) Color.White else if (esta) g.oscura else borde
                        Letra("$n", 18.sp, color, peso = FontWeight.ExtraBold); Letra(MES_CORTO[mes0.plusMonths((n - 1).toLong()).monthValue - 1], 13.sp, color, peso = FontWeight.SemiBold)
                    }
                }
                repeat(6 - fila.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/* ---------- 4. El año ---------- */

@Composable
fun PantallaAnio(S: Estado, o: JsonObject, c: Calculo, a: AccionesDique) {
    val g = aguas(); val hoy = Fechas.hoy(); val d = Dique.desde(o); val anio = anioVista(o)
    val l = remember(o, hoy) { Dique.anio(if (d.on) o else Dique.poner(o, d.copy(on = true, porMes = 100_000.0)), hoy, anio) }   // sin armar: un ejemplo
    val ahora = S.start.take(7)
    var i by remember(anio) { mutableIntStateOf(l.indexOfFirst { it.mes == ahora }.let { if (it < 0) 0 else it }) }
    val llega = remember(o, hoy) { Dique.llega(o, hoy) }; val fin = l.last().total; val hay = Dique.total(S, c)
    Pantalla(g.cieloMedio) {
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(g.cieloAlto, g.cieloMedio))).statusBarsPadding().padding(top = 12.dp)) {
            Column(Modifier.padding(horizontal = 18.dp)) {
                Letra(when { !d.on -> "Así puede ser tu $anio"; d.meta > 0 && hay >= d.meta -> "¡Lo lograste!"
                    llega != null && llega <= "$anio-12" -> "Lo lográs en ${Dique.nombreMes(llega)}"; else -> "Diciembre: ${dinero(fin)}" }, 36.sp, g.tinta, peso = FontWeight.ExtraBold)
                Letra(when {
                    !d.on -> "Un ejemplo, separando ${dinero(100_000.0)} en cada cobro. Armá tu dique y es el tuyo."
                    d.meta > 0 && llega != null && llega <= "$anio-12" -> "Terminás el año con ${dinero(fin)}."
                    d.meta > 0 && hay < d.meta -> { val meses = l.count { it.tipo == Dique.Tipo.FUTURO }.coerceAtLeast(1)
                        "Para llegar a ${dinero(d.meta)} en $anio harían falta unos ${dinero(Math.ceil((d.porMes + (d.meta - fin) / meses) / 5000) * 5000)} por mes." }
                    d.meta > 0 -> "Tenés ${dinero(hay)} y el objetivo era ${dinero(d.meta)}."
                    else -> "Con lo que separás en cada cobro${if (d.nombre.isNotBlank()) ", para ${enFrase(d.nombre)}" else ""}."
                }, 17.sp, g.tinta, Modifier.padding(top = 6.dp), FontWeight.SemiBold)
                if (!d.on) { Spacer(Modifier.height(12.dp)); BotonDique("Armar mi dique", Tono.SOL, alTocar = a.configurar) }
            }
            EscenaAnio(l, d.meta, i) { i = it }
        }
        val m = l[i]
        Column(Modifier.fillMaxWidth().background(g.agua).padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 22.dp)) {
            Letra(when (m.tipo) { Dique.Tipo.PASADO -> "${nombreMayus(m.mes)} cerró con"; Dique.Tipo.AHORA -> "${nombreMayus(m.mes)}, hasta hoy"; else -> "En ${Dique.nombreMes(m.mes)} tendrías" }, 16.sp, g.espuma)
            LetraJusta(dinero(m.total), 40.sp, g.sobreAgua, peso = FontWeight.ExtraBold)
            Letra(when {
                m.tipo == Dique.Tipo.PASADO && m.total <= 0 -> "De ese mes no hay datos del dique."
                m.tipo == Dique.Tipo.FUTURO && m.libera != null -> "Ese mes entran ${dinero(m.entra)}: terminó ${m.libera}."
                m.tipo == Dique.Tipo.FUTURO -> "Ese mes entran ${dinero(m.entra)} al dique."
                m.tipo == Dique.Tipo.AHORA && m.entra > 0 -> "Este mes separaste ${dinero(m.entra)}, más lo que te sobró cada día."
                else -> "Tocá otro mes para verlo."
            }, 16.sp, g.espuma, Modifier.padding(top = 4.dp))
        }
        val agui = remember(o, hoy) { if (o["miSueldo"] is JsonObject) runCatching { MiSueldo.desde(o).aguinaldo(hoy).neto }.getOrDefault(0.0) else 0.0 }
        Papel("No está contado", (if (agui > 0) "El próximo aguinaldo (unos ${dinero(agui)}, estimado por Mi sueldo)" else "El aguinaldo de junio y de diciembre") + " y lo que te sobre cada día. Todo eso suma más rápido.") {
            BotonDique(if (d.on) "Cambiar el objetivo" else "Armar mi dique", Tono.ARENA, alTocar = a.configurar)
        }
    }
}
private fun nombreMayus(m: String) = Dique.nombreMes(m).replaceFirstChar { it.uppercase() }
/** "El auto" → "el auto" en medio de una frase. */
private fun enFrase(n: String) = if (n.length > 1 && n[1].isLowerCase() || n.startsWith("El ") || n.startsWith("La ") || n.startsWith("Un ")) n.replaceFirstChar { it.lowercase() } else n

/* ---------- Todo lo demás ---------- */

@Composable
fun PantallaTodo(S: Estado, a: AccionesDique) {
    val g = aguas()
    @Composable fun Grupo(titulo: String, cosas: List<Triple<String, String, () -> Unit>?>) {
        val l = cosas.filterNotNull(); if (l.isEmpty()) return
        Letra(titulo, 20.sp, g.tinta, Modifier.padding(top = 18.dp, bottom = 8.dp), FontWeight.ExtraBold)
        val porFila = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) 1 else 2   // con letra grande, de a uno: así no se corta ninguna palabra
        l.chunked(porFila).forEach { fila ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                fila.forEach { (t, det, f) ->
                    Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 76.dp).clip(RoundedCornerShape(18.dp)).background(g.papel).clickable(role = Role.Button, onClick = f).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
                        Letra(t, 17.sp, g.tinta, peso = FontWeight.ExtraBold); Letra(det, 14.sp, g.sub) }
                }
                if (fila.size < porFila) Spacer(Modifier.weight(1f))
            }
        }
    }
    fun si(seccion: String, t: String, det: String, f: () -> Unit) = if (Secciones.prendida(seccion)) Triple(t, det, f) else null
    Pantalla(g.cieloMedio) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp).padding(top = 12.dp, bottom = 20.dp)) {
            Letra("Todo lo demás", 36.sp, g.tinta, peso = FontWeight.ExtraBold)
            Letra("Lo que ya usabas sigue acá, con tus datos.", 17.sp, g.tinta, peso = FontWeight.SemiBold)
            Grupo("El mes", listOf(Triple("Recordatorios", "que no se te pase") { a.avisos() }, Triple("Volvimos del viaje", "si sobró plata, cargala acá") { a.abrir("volvimos") }, Triple("Gastos del mes", "montos, sacar y agregar") { a.mes(false) }, Triple("Plan del mes", "pagar, ingresos y planes") { a.ir("plan") }, Triple("Día por día", "cuánto te toca y objetivo") { a.ir("dias") },
                Triple("Pantalla Hoy", "como era antes") { a.ir("hoy") }, Triple("Mis cuentas", "¿coincide con el banco?") { a.abrir("cuentas") }))
            Grupo("Lo que entra", listOf(si("sueldo", "Mi sueldo", "calendario y recibos") { a.abrir("sueldo") }, si("sueldo", "Aguinaldo", "repartirlo") { a.ir("aguinaldo") },
                si("medeben", "Me deben", "ver y cobrar") { a.ir("hoy") }, si("medeben", "Cobrar", "mandar por WhatsApp") { a.abrir("cobrar") }))
            Grupo("Las compras", listOf(si("super", "Súper de casa", "la lista") { a.abrir("super") }, si("taller", "Taller", "desayuno y merienda") { a.abrir("pedidos") },
                if (a.abrirViaje != null) si("vacaciones", "Mis vacaciones", "la app del viaje", a.abrirViaje) else si("vacaciones", "Vacaciones", "el panel del viaje") { a.ir("vacaciones") }))
            Grupo("Mercado Pago y ayuda", listOf(si("mp", "Mercado Pago", "abrir la app", a.abrirMP), si("mp", "Reajustar", "con capturas de MP") { a.abrir("reajuste") },
                si("ia", "Preguntale a tu plata", "con inteligencia artificial") { a.abrir("ia") }, Triple("Compartir", "el resumen") { a.abrir("resumen") },
                Triple("Empezar de hoy", "si dejaste de anotar") { a.abrir("empezar") }, Triple("Ajustes", "copias, PIN y avisos") { a.ir("ajustes") }))
        }
    }
}

/* ---------- Avisos del inicio: solo lo que pide algo hoy ---------- */

/** ¿Es la hora de la compra del taller? (del principio del desayuno o la merienda hasta que se cobra). */
fun tocaTaller(t: Taller, S: Estado, hoy: String, hora: String): Boolean {
    val desde = t.ventana(hoy)?.first ?: return false; val hasta = t.horaCobro(hoy) ?: return false
    return t.turno(hoy) != null && t.activos.isNotEmpty() && !S.demo && Secciones.prendida("taller") &&
        Taller.minutos(hora) >= Taller.minutos(desde) && Taller.minutos(hora) <= Taller.minutos(hasta)
}

@Composable
fun AvisosDique(S: Estado, c: Calculo, a: AccionesDique, taller: Taller, avisoCopia: (@Composable () -> Unit)?, alSalirDemo: () -> Unit) {
    val g = aguas(); val hoy = Fechas.hoy()
    var hora by remember { mutableStateOf(horaAhora()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); hora = horaAhora() } }
    @Composable fun Marco(x: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().background(g.agua).padding(horizontal = 12.dp).padding(bottom = 14.dp)) { x() }
    if (S.demo) AvisoDique("Modo demo", "Estos son datos de ejemplo. Los tuyos están guardados aparte.", "Volver a mis datos", alTocar = alSalirDemo)
    if (hoy >= S.end) AvisoDique("Llegó el día de cobro", "Cuando tengas el sueldo, empezá el período nuevo.", "Empezar", alTocar = a.empezarPeriodo)
    if (tocaTaller(taller, S, hoy, hora)) Marco { CartelTaller(taller.turno(hoy)!!, taller, hoy, { a.abrir("pedidos") }, hayCompra = taller.hayCompraDe(hoy, S.hayCompraTaller(hoy))) }
    val ipc = Ipc.conocidos(LocalContext.current)
    S.items.filter { Ipc.de(it)?.let { d -> Ipc.toca(d, hoy, ipc) } == true }.forEach { AvisoDique("Toca actualizar: ${it.n}", "Ya salió la inflación que se usa para calcular el monto nuevo.", "Ver") { a.ir("plan") } }
    val pasar = Dique.paraPasar(S, c)
    if (c.fondo.activo && pasar >= 1) AvisoDique("Pasá ${dinero(pasar)} a tu Reserva", "Ya están en el dique, pero todavía en tu cuenta. Pasalos en Mercado Pago y marcalo.", "Abrir MP", "Ya los pasé" to { a.yaPase(pasar) }, alTocar = a.abrirMP)
    avisoCopia?.let { Marco(it) }
}
