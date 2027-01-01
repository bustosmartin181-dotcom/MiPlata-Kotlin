package com.miplata.kotlin.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.*
import kotlinx.serialization.json.JsonObject
import java.time.YearMonth

/* Las ventanitas del dique: armarlo, sacar plata, poner algo en cuotas, el tope de un rubro y un gasto de una sola vez. */

private val PARA_QUE = listOf("El auto", "La casa", "Un viaje", "Emergencias")

@Composable
fun HojaArmarDique(S: Estado, o: JsonObject, c: Calculo, alCerrar: () -> Unit, alGuardar: (nombre: String, meta: Double, porMes: Double, sobras: Boolean, yaTengo: Double?) -> Unit) {
    val k = LocalColores.current; val d = Dique.desde(o)
    var nombre by remember { mutableStateOf(d.nombre.ifBlank { PARA_QUE[0] }) }
    var meta by remember { mutableStateOf(textoMonto(d.meta)) }
    var porMes by remember { mutableStateOf(textoMonto(if (d.on) d.porMes else 100_000.0)) }
    var sobras by remember { mutableStateOf(S.sobraReparteDia != Estado.REPARTE_TODO) }
    var tengo by remember { mutableStateOf("") }
    Hoja(alCerrar, if (d.on) "Mi objetivo" else "Armar mi dique") {
        Text("¿Para qué ahorrás?", color = k.texto, fontWeight = FontWeight.SemiBold)
        PARA_QUE.chunked(2).forEach { fila -> Opciones(fila, fila.indexOf(nombre)) { nombre = fila[it] } }
        OutlinedTextField(nombre, { nombre = it.take(26) }, Modifier.fillMaxWidth(), label = { Text("O escribilo") }, singleLine = true)
        CampoMonto(porMes, { porMes = it }, "¿Cuánto separo en cada cobro?")
        CampoMonto(meta, { meta = it }, "¿Cuánto hace falta? (si todavía no sabés, dejalo vacío)")
        if (!c.fondo.activo) CampoMonto(tengo, { tengo = it }, "¿Ya tenés algo ahorrado? (opcional)")
        Interruptor("Lo que no gasto en el día también va al dique", sobras, { sobras = it }, if (sobras) "Cada noche, lo que sobró se guarda" else "Lo que sobra se reparte en los días que quedan")
        if (!d.on) Text("Empieza con tu próximo cobro: lo de este mes no cambia.", fontSize = 14.sp, color = k.suave)
        BotonDique(if (d.on) "Guardar" else "Listo, armarlo", Tono.SOL, prendido = nombre.isNotBlank()) {
            alGuardar(nombre.trim(), aNumero(meta), aNumero(porMes), sobras, if (c.fondo.activo) null else aNumero(tengo)) }
    }
}

@Composable
fun HojaSacarDelDique(o: JsonObject, hay: Double, faltan: Int, alCerrar: () -> Unit, alSacar: (Double, String, String) -> Unit) {
    val k = LocalColores.current; val d = Dique.desde(o)
    var monto by remember { mutableStateOf("") }; var nota by remember { mutableStateOf("") }; var hoy by remember { mutableIntStateOf(0) }
    val m = aNumero(monto); val dias = Dique.atrasa(d, m)
    Hoja(alCerrar, "Sacar del dique") {
        Text("Tenés ${dinero(hay)} guardados para ${d.nombre.ifBlank { "tu objetivo" }.lowercase()}.", color = k.suave)
        CampoMonto(monto, { monto = it }, "¿Cuánto necesitás?")
        if (m > hay + 0.5) Text("Es más de lo que hay.", color = k.rojo, fontWeight = FontWeight.SemiBold)
        else if (dias > 0) Text("Sacar ${dinero(m)} te atrasa unos $dias días. Fijate si puede esperar hasta el próximo cobro.", color = k.texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(nota, { nota = it }, Modifier.fillMaxWidth(), label = { Text("¿Para qué? (opcional)") }, singleLine = true)
        Opciones(listOf("Lo gasto hoy", "Repartirlo en $faltan días"), hoy) { hoy = it }
        BotonDique("Lo dejo ahí", Tono.TINTA, alTocar = alCerrar)
        BotonDique("Lo saco igual", Tono.ARENA, prendido = m > 0 && m <= hay + 0.5) { alSacar(m, nota.trim(), if (hoy == 0) "hoy" else "reparte") }
    }
}

/** Poner un gasto en cuotas sabiendo solo cuántas son y cuándo es la última. */
@Composable
fun HojaCuotas(S: Estado, k: Int?, alCerrar: () -> Unit, alGuardar: (nombre: String, monto: Double, total: Int, ultimo: String, alDique: Boolean) -> Unit) {
    val col = LocalColores.current
    val item = k?.let { S.items.getOrNull(it) }; val q = item?.q?.takeIf { it.total > 1 }
    val mes = YearMonth.parse(S.start.take(7))
    var nombre by remember { mutableStateOf(item?.n ?: "") }
    var monto by remember { mutableStateOf(textoMonto((item?.extra?.get("prox").num()).takeIf { it > 0 } ?: item?.a ?: 0.0)) }
    var total by remember { mutableStateOf((q?.total ?: 12).toString()) }
    var ultimo by remember { mutableStateOf(when { q != null -> mes.plusMonths((q.total - q.actual).toLong())
        item != null && item.n.contains("naranja", true) -> YearMonth.of(mes.plusMonths(1).year, 6).let { if (it < mes) it.plusYears(1) else it }
        else -> mes.plusMonths(12) }) }
    var alDique by remember { mutableStateOf(if (q != null) item.extra[Dique.AL_DIQUE].verdadero() else true) }
    val n = total.toIntOrNull() ?: 0; val m = aNumero(monto)
    val actual = Dique.cuotaDe(mes.toString(), n, ultimo.toString())
    Hoja(alCerrar, if (item == null) "Compra en cuotas" else "${item.n.ifBlank { "Gasto" }} en cuotas") {
        if (item == null) OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("¿Qué compraste?") }, singleLine = true)
        CampoMonto(monto, { monto = it }, "¿Cuánto es cada cuota?")
        OutlinedTextField(total, { total = it.filter(Char::isDigit).take(2) }, Modifier.fillMaxWidth(), label = { Text("¿Cuántas cuotas son en total?") }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
        Text("¿En qué mes pagás la última?", color = col.texto, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonDique("−", Tono.ARENA, Modifier.width(56.dp), prendido = ultimo > mes) { ultimo = ultimo.minusMonths(1) }
            Box(Modifier.weight(1f).heightIn(min = 54.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { Text("${Dique.nombreMes(ultimo.toString())} ${ultimo.year}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = col.texto) }
            BotonDique("+", Tono.ARENA, Modifier.width(56.dp)) { ultimo = ultimo.plusMonths(1) }
        }
        val sigue = mes.plusMonths(1)
        Text(when {
            n < 2 -> "Poné cuántas cuotas son."
            actual == null -> "Con $n cuotas la última no puede ser en ${Dique.nombreMes(ultimo.toString(), mes.year)}: revisá el mes o la cantidad."
            actual == n -> "La de ${Dique.nombreMes(mes.toString())} es la última."
            else -> "Entonces en ${Dique.nombreMes(sigue.toString())} pagás la cuota ${actual + 1} de $n, y desde ahí te quedan ${n - actual}."
        }, color = if (actual == null) col.rojo else col.texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Interruptor("Cuando termine, esa plata va al dique", alDique, { alDique = it }, "Si no, se reparte en el día a día")
        BotonDique("Guardar", Tono.SOL, prendido = actual != null && n > 1 && m > 0 && nombre.isNotBlank()) { alGuardar(nombre.trim(), m, n, ultimo.toString(), alDique) }
    }
}

@Composable
fun HojaTope(rubro: Dique.Rubro, alCerrar: () -> Unit, alGuardar: (Double) -> Unit) {
    val k = LocalColores.current
    var monto by remember { mutableStateOf(textoMonto(rubro.tope)) }
    Hoja(alCerrar, "Tope para ${rubro.nombre}") {
        Text("En este período llevás ${dinero(rubro.gastado)}. El tope no te frena: te avisa en rojo cuando te pasás.", color = k.suave)
        CampoMonto(monto, { monto = it }, "Hasta cuánto por mes")
        BotonDique("Guardar", Tono.SOL, prendido = aNumero(monto) > 0) { alGuardar(aNumero(monto)) }
        if (rubro.tope > 0) BotonDique("Sacar el tope", Tono.ARENA) { alGuardar(0.0) }
    }
}

@Composable
fun HojaUnaVez(alCerrar: () -> Unit, alGuardar: (String, Double) -> Unit) {
    var nombre by remember { mutableStateOf("") }; var monto by remember { mutableStateOf("") }
    Hoja(alCerrar, "Una sola vez, al cobrar") {
        OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("¿Qué es?") }, placeholder = { Text("Nafta de la vuelta") }, singleLine = true)
        CampoMonto(monto, { monto = it }, "¿Cuánto?")
        BotonDique("Agregar", Tono.SOL, prendido = nombre.isNotBlank() && aNumero(monto) > 0) { alGuardar(nombre.trim(), aNumero(monto)) }
    }
}

/** Una compra de GOcuotas: dónde, qué fue, cuánto es la cuota, cuál es la próxima y cuándo vence. */
@Composable
fun HojaCompra(S: Estado, c: Compras.Compra?, grupo: String, alCerrar: () -> Unit, alQuitar: () -> Unit, alGuardar: (Compras.Compra) -> Unit) {
    val k = LocalColores.current; val num = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
    var nombre by remember { mutableStateOf(c?.nombre ?: "") }; var que by remember { mutableStateOf(c?.que ?: "") }
    var monto by remember { mutableStateOf(textoMonto(c?.monto ?: 0.0)) }
    var total by remember { mutableStateOf((c?.total ?: 3).toString()) }; var proxima by remember { mutableStateOf((c?.proxima?.coerceAtMost(c.total) ?: 1).toString()) }
    var vence by remember { mutableStateOf(c?.vence ?: S.end) }; var seguro by remember { mutableStateOf(false) }
    val t = total.toIntOrNull() ?: 0; val p = proxima.toIntOrNull() ?: 0; val m = aNumero(monto)
    var solo by remember { mutableIntStateOf(0) }
    val cambio = c != null && p == c.proxima && p < t && (Math.abs(m - c.monto) > 0.005 || vence != c.vence || c.distinta)
    val nueva = Compras.Compra(grupo, nombre.trim(), que.trim(), m, p, t, vence, c?.indice ?: -1).let { if (cambio && solo == 0) it.copy(montoDemas = c!!.comun, vence1 = c.vence1) else it }; val sirve = t in 2..60 && p in 1..t
    Hoja(alCerrar, if (c == null) "Compra nueva en $grupo" else c.nombre) {
        OutlinedTextField(nombre, { nombre = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("¿Dónde compraste?") }, singleLine = true)
        OutlinedTextField(que, { que = it.take(50) }, Modifier.fillMaxWidth(), label = { Text("¿Qué fue? (opcional)") }, singleLine = true)
        CampoMonto(monto, { monto = it }, "¿Cuánto es cada cuota?")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(proxima, { proxima = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f), label = { Text("Próxima cuota") }, singleLine = true, keyboardOptions = num)
            OutlinedTextField(total, { total = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f), label = { Text("De cuántas") }, singleLine = true, keyboardOptions = num)
        }
        CampoFecha("Vence", vence, { vence = it })
        if (cambio) { Text("¿El monto y la fecha cambian solo en esta cuota?", color = k.texto, fontWeight = FontWeight.SemiBold)
            Opciones(listOf("Solo esta", "Todas las que faltan"), solo) { solo = it } }
        Text(when {
            !sirve -> "Revisá el número de cuota: no puede ser más que el total."
            vence < S.end -> "Vence antes de que cobres: sale de la plata que tenés ahora."
            else -> "Sale del cobro del ${Fechas.diaYMes(S.end)} en adelante." + if (p < t) " La última vence el ${Fechas.diaYMes(nueva.venceCuota(t))}." else " Es la última."
        }, color = if (sirve) k.texto else k.rojo, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        BotonDique("Guardar", Tono.SOL, prendido = sirve && m > 0 && nombre.isNotBlank()) { alGuardar(nueva) }
        if (c != null) BotonDique(if (seguro) "Sí, sacarla" else "Sacar esta compra", Tono.ARENA) { if (seguro) alQuitar() else seguro = true }
    }
}

/** Llegaron datos listos en un link: qué se va a cargar, y se pregunta una sola vez. */
@Composable
fun HojaCarga(c: CargaCosas, o: JsonObject, alCerrar: () -> Unit, alCargar: () -> Unit) {
    val k = LocalColores.current; val d = Dique.desde(o)
    Hoja(alCerrar, "Tus datos listos") {
        if (c.yaEsta(o)) { Text("Ya los cargaste. No hace falta hacer nada más.", fontSize = 17.sp, color = k.texto); BotonDique("Listo", Tono.SOL, alTocar = alCerrar); return@Hoja }
        Text("Se carga solo esto. El resto de lo que pusiste en la app queda como está.", color = k.suave)
        if (c.dique != null && !d.on) { Raya(); Text("Dique para ${c.dique.first}: ${dinero(c.dique.second)} en cada cobro", color = k.texto, fontSize = 16.sp) }
        c.compras.forEach { n -> Linea("${n.compra.grupo}: ${n.compra.nombre}", listOfNotNull(n.compra.que.ifEmpty { null }, "cuota ${n.compra.proxima} de ${n.compra.total}, vence el ${Fechas.diaYMes(n.compra.vence)}").joinToString(". "), dinero(n.compra.monto)) }
        if (c.para == o["end"].texto()) {
            if (c.enCero) { Linea("Plata disponible, dique y aguinaldo", "en cero hasta que cobres, el ${Fechas.diaYMes(c.para)}", dinero(0.0))
                Linea("Rendimientos", "apagados. Se prenden de nuevo en Ajustes") }
            val mes = Dique.nombreMes(c.para.ifEmpty { Fechas.hoy() })
            c.noVan.forEach { Linea(it, "no va en $mes") }
            c.unaVez.forEach { (n, m) -> Linea(n, "solo en $mes", dinero(m)) }
        }
        if (c.alDia) Estado.desdeJson(o).favoresTaller().let { f -> if (f.isNotEmpty()) Linea("Taller: al día con todos", "se borra lo que ${if (f.size == 1) "uno tenía" else "${f.size} tenían"} a favor (${dinero(f.values.sum())}). Lo que te deben no se toca", dinero(0.0)) }
        if (c.alDia) { val t = Estado.desdeJson(unirRepetidos(o)).crudo["taller"]; val n = { x: kotlinx.serialization.json.JsonElement? -> ((x as? JsonObject)?.get("muchachos") as? kotlinx.serialization.json.JsonArray)?.size ?: 0 }
            val sobran = n(o["taller"]) - n(t); if (sobran > 0) Linea("Taller: compañero repetido", "queda una sola vez, con todo su historial") }
        c.recordar.forEach { Linea(it.n, "recordatorio del ${Fechas.diaYMes(it.dia)} a las ${it.hora}") }
        BotonDique("Cargar todo", Tono.SOL, alTocar = alCargar)
        BotonDique("Ahora no", Tono.ARENA, alTocar = alCerrar)
    }
}

/** Volvió plata del viaje: primero cubre lo que hay que devolverle a Mariela; lo que queda, al mes o al dique. */
@Composable
fun HojaVolvimos(S: Estado, o: JsonObject, alCerrar: () -> Unit, alEmpezarMes: () -> Unit, alDeshacer: () -> Unit, alGuardar: (total: Double, alDique: Double) -> Unit) {
    val k = LocalColores.current; val d = Dique.desde(o); val ya = Volvimos.cargado(o)
    var dolares by remember { mutableStateOf("") }; var cambio by remember { mutableStateOf("") }; var pesos by remember { mutableStateOf("") }; var donde by remember { mutableIntStateOf(0) }
    val total = redondear2(aNumero(dolares) * aNumero(cambio) + aNumero(pesos)); val r = Volvimos.repartir(S, total)
    val conDique = d.on && S.modoFondo; val parte = if (!conDique) 0.0 else when (donde) { 1 -> r.queda; 2 -> redondear2(r.queda / 2); else -> 0.0 }
    Hoja(alCerrar, "Volvimos del viaje con plata") {
        if (ya != null) {
            Text("Ya cargaste ${dinero(ya.total)}" + (if (ya.alDique > 0) ": ${dinero(ya.alDique)} fueron al dique y el resto al mes." else ", y están sumados a tu mes."), fontSize = 17.sp, color = k.texto)
            BotonDique("Dejarlo así", Tono.SOL, alTocar = alCerrar)
            BotonDique("Deshacer y cargarlo de nuevo", Tono.ARENA, alTocar = alDeshacer)
        } else if (!Volvimos.sePuede(o, Fechas.hoy())) {
            Text("Primero empezá el mes con tu sueldo. Después cargás acá lo que sobró, así cae en el mes correcto.", fontSize = 17.sp, color = k.texto)
            BotonDique("Ya cobré", Tono.SOL, alTocar = alEmpezarMes)
        } else {
            Text("Cargalo cuando ya estés de vuelta y tengas la plata. Hasta entonces no cuenta.", color = k.suave)
            CampoMonto(dolares, { dolares = it }, "¿Cuántos dólares sobraron?", prefijo = "US$ ")
            if (aNumero(dolares) > 0) CampoMonto(cambio, { cambio = it }, "¿A cuánto los vendiste? (pesos por dólar)")
            CampoMonto(pesos, { pesos = it }, "¿Sobraron pesos argentinos? (opcional)")
            if (total > 0) {
                @Composable fun Fila(que: String, m: Double, fuerte: Boolean = false) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(que, Modifier.weight(1f), color = k.texto, fontSize = 16.sp, fontWeight = if (fuerte) FontWeight.ExtraBold else FontWeight.Normal)
                    Text(dinero(m), color = k.texto, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
                Fila("Son en total", total, true)
                if (r.mariela > 0) Fila("Primero, para devolverle a Mariela", r.mariela)
                if (r.queda > 0) {
                    Fila(if (r.mariela > 0) "Te queda" else "Queda todo para vos", r.queda, true)
                    if (conDique) { Text("¿Dónde va lo que queda?", color = k.texto, fontWeight = FontWeight.SemiBold)
                        Opciones(listOf("Al mes", "Al dique", "Mitad y mitad"), donde) { donde = it } }
                }
                if (aNumero(dolares) > 0 && aNumero(cambio) <= 0) Text("Falta a cuánto los vendiste.", color = k.rojo, fontWeight = FontWeight.SemiBold)
            }
            BotonDique("Sumarlo", Tono.SOL, prendido = total > 0 && (aNumero(dolares) <= 0 || aNumero(cambio) > 0)) { alGuardar(total, parte) }
        }
    }
}
