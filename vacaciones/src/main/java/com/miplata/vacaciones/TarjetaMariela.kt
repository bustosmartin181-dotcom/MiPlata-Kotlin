package com.miplata.vacaciones

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.LeDebo
import com.miplata.kotlin.nucleo.PlataLibre
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.CampoFecha
import com.miplata.kotlin.ui.LocalColores
import com.miplata.kotlin.ui.bien
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.montoMoneda

/* 💳 Lo que paga Mariela con su tarjeta (no sale de la plata del viaje y se le devuelve cuando llega el resumen)
   y 🏖️ la plata que queda para gastar allá. Las cuentas están en nucleo: PlataLibre y LeDebo. */

const val TARJETA_MARIELA = "Tarjeta de Mariela"

/** Lo que va a venir en el resumen, en pesos: lo de afuera, al oficial con el 30%. Es un estimado. 0 = falta la cotización. */
fun pesosConTarjeta(v: Vacaciones, monto: Double, moneda: String): Double = monto * v.copy(conTarjeta = true).factorDe(moneda)

/** "¿Quién pagó?": la plata del viaje o la tarjeta de Mariela (con el día para devolvérselo). [pesos] = lo que hay que devolver. */
@Composable
fun QuienPago(mariela: Boolean, alElegir: (Boolean) -> Unit, vence: String, alVence: (String) -> Unit, pesos: Double, moneda: String) {
    val k = LocalColores.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("¿Con qué se pagó?", fontSize = 13.sp, color = k.suave)
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Opcion("👛", "Plata del viaje", null, !mariela, Modifier.weight(1f).fillMaxHeight(), renglones = 2) { alElegir(false) }
            Opcion("💳", TARJETA_MARIELA, null, mariela, Modifier.weight(1f).fillMaxHeight(), renglones = 2) { alElegir(true) }
        }
        if (mariela) {
            CampoFecha("Devolvérselo el", vence, alVence)
            Text("No baja la plata del viaje. " + (if (pesos > 0) "Le debés ${if (moneda == "ARS") "" else "unos "}${dinero(pesos)}: queda" else "Queda") +
                " anotado en Mis cosas y te aviso antes de esa fecha." +
                (if (moneda != "ARS") " Es un estimado (dólar oficial + 30%): corregilo cuando llegue el resumen." else ""),
                fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
        }
    }
}

/** ⛽ En La plata: quién paga el primer tanque, cerca de casa. */
@Composable
fun TarjetaPrimerTanque(v: Vacaciones, elegida: Boolean, alElegir: (Boolean) -> Unit) {
    if (!v.enAuto) return
    val k = LocalColores.current
    Caja {
        Etiqueta("⛽ Primer tanque · lo paga")
        if (v.primerTanque <= 0) {
            Text("Para elegirlo falta saber cuánto sale: cargá en La ruta cuántos litros entran en el tanque y el precio de la nafta.",
                fontSize = 13.sp, color = k.suave)
            return@Caja
        }
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Opcion("👛", "Plata del viaje", dinero(v.primerTanque), !elegida, Modifier.weight(1f).fillMaxHeight(), renglones = 2) { alElegir(false) }
            Opcion("💳", TARJETA_MARIELA, "${dinero(v.primerTanque)}, se lo devolvés", elegida, Modifier.weight(1f).fillMaxHeight(), renglones = 2) { alElegir(true) }
        }
        Text(if (elegida) "No sale de la plata del viaje. Cuando carguen, anotalo en En el camino y pasa a Mis cosas para que se lo devuelvas" +
                (LeDebo.venceDe(v.fechaIda).takeIf { it.isNotEmpty() }?.let { " (el ${Fechas.diaYMes(it)})." } ?: ".")
            else "Si lo paga ella con su tarjeta, no sale de la plata del viaje. Lo podés cambiar cuando quieras.",
            fontSize = 12.5.sp, color = k.suave, lineHeight = 16.sp)
    }
}

/** 🏖️ La plata para gastar allá: lo primero que quieren saber. [corta] = la del panel, sin el detalle. */
@Composable
fun TarjetaDisponible(p: PlataLibre.Resultado, v: Vacaciones, corta: Boolean, alTocar: (() -> Unit)? = null) {
    if (p.disponible < 1) return
    val k = LocalColores.current
    fun alla(n: Double) = if (v.fuera && v.moneda != "ARS" && v.cambio > 0) montoMoneda(Math.round(n / v.cambio).toDouble(), v.moneda) else null
    Caja(fondo = Brush.linearGradient(listOf(k.bien.copy(alpha = if (k.oscuro) 0.24f else 0.17f), k.tarjeta)), alTocar = alTocar) {
        Etiqueta("🏖️ Plata para gastar allá", ayuda = if (corta) null else
            "Es la comida, las salidas y los otros gastos del plan, más la plata libre: la de los imprevistos si los sacaste con la ✕ y la del primer tanque si va con la tarjeta de Mariela.\n\n" +
            "El alojamiento, la nafta y los peajes van aparte: no están contados acá.\n\nSi al fondo todavía le falta para cubrir el viaje, lo que se libera primero tapa eso.")
        Text(alla(p.disponible) ?: dinero(p.disponible), fontSize = 30.sp, fontWeight = FontWeight.Black, color = k.texto)
        Text("${alla(p.porDia) ?: dinero(p.porDia)} por día para los dos, según el plan",
            fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = k.texto)
        if (corta) { if (p.libre >= 1) Text("Incluye ${alla(p.libre) ?: dinero(p.libre)} de plata libre.", fontSize = 12.5.sp, color = k.suave) }
        else {
            val filas = listOfNotNull(
                Triple("🍽️ Comida y súper", p.comida, null as String?).takeIf { p.comida >= 1 },
                Triple("🎡 Salidas", p.salidas, null as String?).takeIf { p.salidas >= 1 },
                Triple("🧾 Otros gastos", p.otros, null as String?).takeIf { p.otros >= 1 },
                Triple("🎉 Plata libre", p.libre, listOfNotNull(
                    if (p.imprevistos >= 1) "imprevistos ${dinero(p.imprevistos)}" else null,
                    if (p.tanque >= 1) "primer tanque ${dinero(p.tanque)}" else null).joinToString(" + ")).takeIf { p.liberado >= 1 })
            filas.forEachIndexed { i, (t, n, d) -> Fila(t, alla(n) ?: dinero(n), d, linea = i < filas.lastIndex, colorMonto = if (d != null) k.bien else k.texto) }
        }
        if (p.falta >= 1) Text("⚠️ Ojo: al fondo todavía le faltan ${dinero(p.falta)} para cubrir todo el viaje.", fontSize = 13.sp, color = k.rojo)
        else if (!corta && p.liberado - p.libre >= 1) Text("Se liberaron ${dinero(p.liberado)}, pero ${dinero(p.liberado - p.libre)} tapan lo que le faltaba al fondo.",
            fontSize = 12.5.sp, color = k.suave)
        else if (!corta && p.sobraAparte >= 1) Text("Aparte, en el fondo les sobran ${dinero(p.sobraAparte)}.", fontSize = 12.5.sp, color = k.suave)
    }
}

/** ↩ Los imprevistos se sacaron con la ✕: para volver a ponerlos. */
@Composable
fun VolverImprevistos(e: EstadoViaje) {
    if (e.imp > 0 || e.impQuitados <= 0) return
    BotonPunteado("↩ Volver a poner los imprevistos (${e.impQuitados}%)") { e.volverImprevistos() }
}
