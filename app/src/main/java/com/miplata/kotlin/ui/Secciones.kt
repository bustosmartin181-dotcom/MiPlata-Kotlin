package com.miplata.kotlin.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/* Secciones de la app que se pueden apagar desde Ajustes. Apagar una esconde sus bloques
   (en Hoy y en Plan), sus botones de Accesos rápidos y sus tarjetas. No borra ningún dato:
   al prenderla de nuevo vuelve todo como estaba.
   Para sumar una sección nueva alcanza con agregar una línea en TODAS. */
object Secciones {
    class Seccion(
        val id: String,
        val nombre: String,
        val detalle: String,
        val bloques: Set<String> = emptySet(),     // "hoy.medeben", "plan.sueldo"… (pantalla.bloque)
        val accesos: Set<String> = emptySet(),     // botones de Accesos rápidos
    )

    val TODAS = listOf(
        Seccion("sueldo", "Mi sueldo y aguinaldo", "Calendario del sueldo, recibos y aguinaldo",
            bloques = setOf("plan.sueldo", "plan.aguinaldo"), accesos = setOf("sueldo")),
        Seccion("planes", "Mis planes", "Compras grandes que pagás de a poco", bloques = setOf("plan.planes"), accesos = setOf("planes")),
        Seccion("metas", "Metas de ahorro", "Plata que juntás para algo", bloques = setOf("plan.metas")),
        Seccion("vacaciones", "Vacaciones", "El panel del viaje: ruta, nafta, gastos y cambio de divisas", bloques = setOf("plan.vacaciones")),
        Seccion("medeben", "Me deben y cobrar", "Lo que te tienen que devolver", bloques = setOf("hoy.medeben"), accesos = setOf("cobrar")),
        Seccion("taller", "Compras del taller", "Desayuno y merienda de los muchachos"),
        Seccion("mp", "Mercado Pago", "Abrir MP y reajustar con capturas", accesos = setOf("mp", "reajuste")),
        Seccion("super", "Súper de casa", "La lista del súper", accesos = setOf("super")),
        Seccion("ia", "Preguntale a tu plata (IA)", "Gemini", accesos = setOf("ia")),
    )

    var apagadas by mutableStateOf(emptySet<String>())
        private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("secciones", Context.MODE_PRIVATE)
    fun cargar(ctx: Context) { apagadas = prefs(ctx).getString("apagadas", "")!!.split(",").filter { it.isNotBlank() }.toSet() }
    fun poner(ctx: Context, id: String, prendida: Boolean) {
        apagadas = if (prendida) apagadas - id else apagadas + id
        prefs(ctx).edit().putString("apagadas", apagadas.joinToString(",")).apply()
    }

    fun prendida(id: String) = id !in apagadas
    /** ¿Este bloque de esta pantalla queda escondido porque su sección está apagada? */
    fun bloqueApagado(pantalla: String, bloque: String) = TODAS.any { it.id in apagadas && "$pantalla.$bloque" in it.bloques }
    fun accesoApagado(acceso: String) = TODAS.any { it.id in apagadas && acceso in it.accesos }
}
