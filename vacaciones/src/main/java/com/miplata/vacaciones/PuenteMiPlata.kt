package com.miplata.vacaciones

import android.content.Context
import android.net.Uri
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/* 🔗 El puente con Mi plata (Mis cosas). Mis vacaciones LEE el aguinaldo cobrado, los viajes que había allá
   y las claves de la IA (para no cargarlas dos veces), y le MANDA una sola cosa: lo que hay que devolverle a Mariela. Mi plata sigue siendo la dueña de la plata.
   Funciona porque las dos apps están firmadas con la misma clave: ninguna otra app puede leer esto. */
object PuenteMiPlata {
    const val PAQUETE = "com.miplata.kotlin"
    private val URI = Uri.parse("content://com.miplata.kotlin.vacaciones")

    data class DeMiPlata(
        val viajes: JsonObject?,
        /** El aguinaldo cobrado (0 = no cargaste aguinaldo en Mi plata). */
        val aguinaldo: Double,
        val gemini: String,
        val poe: String,
    ) {
        val hayViajes: Boolean get() = viajes?.isNotEmpty() == true
    }

    fun instalada(ctx: Context): Boolean = ctx.packageManager.getLaunchIntentForPackage(PAQUETE) != null

    /** null = Mi plata no está instalada, es una versión vieja que todavía no comparte, o no respondió. Llamar fuera del hilo principal. */
    fun leer(ctx: Context): DeMiPlata? = runCatching {
        val b = ctx.contentResolver.call(URI, "datos", null, null) ?: return null
        DeMiPlata(
            viajes = b.getString("viajes")?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() },
            aguinaldo = b.getDouble("aguinaldo", 0.0),
            gemini = b.getString("gemini").orEmpty(),
            poe = b.getString("poe").orEmpty(),
        )
    }.getOrNull()

    enum class Envio { LISTO, VIEJA, NO_ESTA }
    /** 🤝 Manda lo que pagó Mariela con su tarjeta, viaje por viaje (la lista completa: lo que ya no está, allá se saca).
        VIEJA = Mis cosas está, pero todavía no sabe recibirlo (o no pudo). Llamar fuera del hilo principal. */
    fun mandarDeudas(ctx: Context, deudas: Map<String, List<com.miplata.kotlin.nucleo.DeudaMia>>): Envio {
        if (!instalada(ctx)) return Envio.NO_ESTA
        val todo = JsonObject(deudas.mapValues { com.miplata.kotlin.nucleo.LeDebo.aJson(it.value) }).toString()
        val b = runCatching { ctx.contentResolver.call(URI, "deudas", null, android.os.Bundle().apply { putString("deudas", todo) }) }.getOrNull()
        return if (b?.getBoolean("ok") == true) Envio.LISTO else Envio.VIEJA
    }

    /** Abre Mis cosas. */
    fun abrir(ctx: Context) {
        ctx.packageManager.getLaunchIntentForPackage(PAQUETE)?.let { runCatching { ctx.startActivity(it) } }
    }
}
