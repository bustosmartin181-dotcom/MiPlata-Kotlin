package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.PeajesChile
import com.miplata.kotlin.nucleo.PeajesRuta
import com.miplata.kotlin.nucleo.Vacaciones

/* 🧮 Las cuentas del viaje a la vista: peajes uno por uno, nafta de acá y bencina de allá,
   y el resumen por rubro en pesos con los dólares a comprar al lado (como en Mi sueldo). */

/** "US$ 1.234": dólares enteros, con punto de miles. */
internal fun dolaresTxt(n: Double): String =
    if (Privacidad.oculto) "US$ ••••" else "US$ " + "%,d".format(Math.round(n)).replace(',', '.')

/** El nivel de la guía (Cuidando, Normal, Dándose gustos) que coincide con la comida y las salidas cargadas. null = ninguno. */
internal fun nivelDe(v: Vacaciones): com.miplata.kotlin.nucleo.GuiaGastos.Nivel? {
    val guia = com.miplata.kotlin.nucleo.GuiaGastos.para(v.moneda)
    if (guia.isEmpty()) return null
    val c = v.rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith("Comida", true) } ?: return null
    val s = v.rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith("Salidas", true) } ?: return null
    fun igual(r: com.miplata.kotlin.nucleo.Rubro, x: Double) =
        if (r.extranjera) Math.abs(r.monto - x) < 1 else v.factorMoneda > 1.0 && Math.abs(r.monto - Math.round(x * v.factorMoneda)) < 2
    return guia.firstOrNull { n -> igual(c, n.comida) && igual(s, n.salidas) }
}
