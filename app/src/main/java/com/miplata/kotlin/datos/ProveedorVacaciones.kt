package com.miplata.kotlin.datos

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.miplata.kotlin.nucleo.Aguinaldo
import com.miplata.kotlin.nucleo.LeDebo
import com.miplata.kotlin.nucleo.Vacaciones
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * 🔗 El puente para la app Mis vacaciones: le deja LEER el aguinaldo cobrado, los viajes guardados acá
 * y las claves de la IA. Lo único que RECIBE es lo que hay que devolverle a Mariela (lo que pagó con su tarjeta en el viaje).
 * Solo responde a apps firmadas con la misma clave (permiso "signature"), o sea, solo a Mis vacaciones.
 */
class ProveedorVacaciones : ContentProvider() {
    companion object { const val PERMISO = "com.miplata.permiso.VACACIONES" }

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        if (ctx.checkCallingOrSelfPermission(PERMISO) != PackageManager.PERMISSION_GRANTED) throw SecurityException("Solo para Mis vacaciones")
        if (method == "deudas") return Bundle().apply { putBoolean("ok", recibirDeudas(ctx, extras?.getString("deudas").orEmpty())) }
        if (method != "datos") return null
        val crudo = Almacen(ctx).crudo
        val viajes = JsonObject(listOfNotNull(
            crudo?.get(Vacaciones.CLAVE)?.let { Vacaciones.CLAVE to it },
            crudo?.get(Vacaciones.CLAVE_OTROS)?.let { Vacaciones.CLAVE_OTROS to it }).toMap())
        return Bundle().apply {
            putString("viajes", viajes.toString())
            putDouble("aguinaldo", Aguinaldo.desde(crudo).cobrado)
            putString("gemini", runCatching { com.miplata.kotlin.ia.Gemini.clave(ctx) }.getOrDefault(""))
            putString("poe", runCatching { com.miplata.kotlin.ia.Poe.clave(ctx) }.getOrDefault(""))
        }
    }

    /** 🤝 La lista completa de cada viaje. false = no se pudo guardar (todavía no hay datos, o está el modo demo). */
    @Synchronized
    private fun recibirDeudas(ctx: android.content.Context, texto: String): Boolean {
        val viajes = runCatching { Json.parseToJsonElement(texto) as? JsonObject }.getOrNull() ?: return false
        val almacen = Almacen(ctx)
        if (almacen.crudo == null || almacen.enDemo) return false
        var cambio = false
        viajes.forEach { (viaje, l) -> if (almacen.recibirDeudas(viaje, LeDebo.deJson(l.toString()))) cambio = true }
        if (cambio) {
            runCatching { com.miplata.kotlin.aviso.AvisoDeuda.programar(ctx) }
            runCatching { runBlocking { com.miplata.kotlin.widget.Widget.actualizar(ctx) } }
        }
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
