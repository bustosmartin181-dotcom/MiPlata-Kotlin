package com.miplata.vacaciones

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.PreciosDestino
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda

/* 🔍 Ventanitas que se abren tocando "Comida" o "Salidas y paseos" en "En qué se va":
   en qué se piensa gastar esa plata, renglón por renglón, con los precios de Viña al día (o de referencia). */

/** Lo que tiene que saber la ventanita: el total del renglón en pesos, cuántos días y cómo pasar a la moneda de allá. */
private class Cuenta(v: Vacaciones, val totalPesos: Double, val dias: Int) {
    val conAlla = v.fuera && v.moneda == "CLP" && v.cambio > 0
    private val cambio = v.cambio
    val porDiaPesos = totalPesos / dias.coerceAtLeast(1)
    fun aAlla(pesos: Double) = if (conAlla) pesos / cambio else 0.0
    fun aPesos(clp: Double) = if (conAlla) clp * cambio else 0.0
    fun clp(n: Double) = montoMoneda(Math.round(n).toDouble(), "CLP")
}

@Composable
private fun Ventana(titulo: String, alCerrar: () -> Unit, contenido: @Composable ColumnScope.() -> Unit) {
    val k = LocalColores.current
    AlertDialog(onDismissRequest = alCerrar, containerColor = k.tarjeta,
        title = { Text(titulo, fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp), content = contenido) },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Entendido", fontWeight = FontWeight.Bold) } })
}

@Composable
private fun Renglon(titulo: String, monto: String, detalle: String?, abajo: String? = null) {
    val k = LocalColores.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = k.texto)
            detalle?.let { Text(it, fontSize = 12.sp, color = k.suave, lineHeight = 15.sp) }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
            Text(monto, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = k.texto)
            abajo?.let { Text(it, fontSize = 11.5.sp, color = k.suave) }
        }
    }
}

@Composable
private fun Nota(t: String, fuerte: Boolean = false) {
    val k = LocalColores.current
    Text(t, fontSize = 13.sp, color = if (fuerte) k.texto else k.suave, lineHeight = 17.sp,
        fontWeight = if (fuerte) FontWeight.SemiBold else FontWeight.Normal)
}

/** 🍽️ En qué se va la comida: un día normal (desayuno y cena en el depto, almuerzo afuera, merienda) con los precios de hoy. */
@Composable
fun DetalleComida(v: Vacaciones, totalPesos: Double, precios: PreciosDestino.Lista?, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val c = remember(v, totalPesos) { Cuenta(v, totalPesos, v.diasViaje) }
    Ventana("🍽️ En qué se va la comida", alCerrar) {
        Nota("Tenés ${dinero(c.porDiaPesos)} por día para los dos" + (if (c.conAlla) " (≈ ${c.clp(c.aAlla(c.porDiaPesos))})" else "") +
            ", ${c.dias} días" + (if (v.nochesPaso > 0) " contando los de ruta" else "") + ": ${dinero(totalPesos)} en total.", fuerte = true)
        if (!c.conAlla || !PreciosDestino.sirvePara(v.destino, v.moneda)) {
            Nota("Es el monto por día que cargaste en Gastos. Para este destino no tengo precios del lugar, así que no lo puedo detallar comida por comida.")
            return@Ventana
        }
        val lista = precios ?: PreciosDestino.SIN_PRECIOS
        val dia = remember(lista) { PreciosDestino.dia(lista) }
        Nota("Así lo pensé, un día normal en Viña" + (if (precios != null) " con los precios de hoy:" else " (todavía sin precios bajados, con valores de referencia):"))
        dia.renglones.filter { it.comida }.forEach { r ->
            Renglon("${r.icono} ${r.nombre}", c.clp(r.monto), r.detalle + if (r.todoReal) "" else " · estimado", "≈ ${dinero(c.aPesos(r.monto))}")
        }
        HorizontalLinea()
        Renglon("Un día así", c.clp(dia.comida), null, "≈ ${dinero(c.aPesos(dia.comida))}")
        val diferencia = c.aAlla(c.porDiaPesos) - dia.comida
        when {
            diferencia >= 500 -> Text("✓ Con lo que cargaste te sobran unos ${c.clp(diferencia)} por día para algún gustito.",
                fontSize = 13.5.sp, color = k.bien, fontWeight = FontWeight.Bold)
            diferencia <= -500 -> Text("⚠️ Con lo que cargaste te faltan unos ${c.clp(-diferencia)} por día para un día así. " +
                "Lo podés subir en Gastos o tocando \"Usar estos precios\" en Precios de Viña.",
                fontSize = 13.5.sp, color = k.naranja, fontWeight = FontWeight.Bold)
            else -> Text("✓ Lo que cargaste alcanza justo para un día así.", fontSize = 13.5.sp, color = k.bien, fontWeight = FontWeight.Bold)
        }
        Nota("La micro y las salidas van aparte (en Salidas y paseos).")
    }
}

/** 🎡 En qué se van las salidas: ideas con los precios de Viña y un ejemplo de cómo repartirlo en el viaje. */
@Composable
fun DetalleSalidas(v: Vacaciones, totalPesos: Double, precios: PreciosDestino.Lista?, alCerrar: () -> Unit) {
    val k = LocalColores.current
    val c = remember(v, totalPesos) { Cuenta(v, totalPesos, v.dias) }
    Ventana("🎡 En qué se van las salidas", alCerrar) {
        Nota("Tenés ${dinero(c.porDiaPesos)} por día" + (if (c.conAlla) " (≈ ${c.clp(c.aAlla(c.porDiaPesos))})" else "") +
            " × ${c.dias} días allá: ${dinero(totalPesos)}" + (if (c.conAlla) " (≈ ${c.clp(c.aAlla(totalPesos))})" else "") + " en todo el viaje.", fuerte = true)
        Nota("Es plata extra para pasear, aparte de la comida de todos los días (desayuno, almuerzo, merienda y cena ya están en Comida).")
        if (!c.conAlla || !PreciosDestino.sirvePara(v.destino, v.moneda)) {
            Nota("Para este destino no tengo precios del lugar, así que no puedo darte ideas con precio.")
            return@Ventana
        }
        val lista = precios ?: PreciosDestino.SIN_PRECIOS
        val ideas = remember(lista) { PreciosDestino.ideasSalidas(lista) }
        val porDia = c.aAlla(c.porDiaPesos)
        val total = c.aAlla(totalPesos)
        Text("IDEAS, PARA LOS DOS", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = k.suave, modifier = Modifier.padding(top = 4.dp))
        ideas.forEach { i ->
            val cuando = when {
                i.monto <= porDia -> "✓ entra en un día"
                i.monto <= total -> "juntando ${Math.ceil(i.monto / porDia.coerceAtLeast(1.0)).toInt()} días"
                else -> "no entra en lo que tenés"
            }
            Renglon("${i.icono} ${i.nombre}", c.clp(i.monto), cuando + if (i.todoReal) "" else " · precio estimado", "≈ ${dinero(c.aPesos(i.monto))}")
        }
        val (plan, sobra) = remember(ideas, total) { PreciosDestino.ejemploSalidas(ideas, total) }
        if (plan.isNotEmpty()) {
            HorizontalLinea()
            Text("UN EJEMPLO PARA LOS ${c.dias} DÍAS", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = k.suave)
            plan.forEach { (i, n) -> Renglon("${i.icono} " + (if (n > 1) "$n × " else "") + i.nombre, c.clp(i.monto * n), null) }
            Renglon("Sobran", c.clp(sobra), null)
        }
        Nota("Si piensan hacer algo más grande (una excursión, ir a Santiago), subí Salidas y paseos en Gastos.")
    }
}

@Composable
private fun HorizontalLinea() {
    androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp), color = LocalColores.current.linea)
}
