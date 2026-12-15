package com.miplata.kotlin.ia

import android.content.Context

/* Capa común de inteligencia artificial: primero Gemini (gratis) y, si falla y cargaste la clave de Poe, Poe.
   Todo lo nuevo que use IA (charla, leer capturas, etc.) debería pasar por acá.
   La charla por voz (CharlaVivo) y las búsquedas en Google siguen siendo solo de Gemini. */
object IA {
    /** Qué IA contestó la última vez ("Gemini" o "Poe"), para mostrarlo si hace falta. */
    @Volatile var ultima: String = "Gemini"
        private set

    /** Prueba Gemini y, si falla, Poe. Si los dos fallan, explica los dos errores. */
    internal fun <T> conRespaldo(hayPoe: Boolean, gemini: () -> T, poe: () -> T): T {
        val errorGemini = try { return gemini().also { ultima = "Gemini" } } catch (e: Gemini.ErrorIA) { e }
        if (!hayPoe) throw errorGemini
        try { return poe().also { ultima = "Poe" } } catch (e: Gemini.ErrorIA) {
            throw Gemini.ErrorIA("Gemini: ${errorGemini.message}\nPoe (respaldo): ${e.message}")
        }
    }

    /** ¿Hay alguna IA configurada? */
    fun hayClave(ctx: Context) = Gemini.clave(ctx).isNotEmpty() || Poe.hayClave(ctx)

    /** Pedido genérico (texto y, si querés, una imagen). Llamar fuera del hilo principal. */
    fun generar(ctx: Context, sistema: String?, mensajes: List<Gemini.Mensaje>, imagen: ByteArray? = null, mime: String = "image/jpeg",
                temperatura: Double = 0.4, maxTokens: Int = 2048): String = conRespaldo(Poe.hayClave(ctx),
        { Gemini.generar(ctx, sistema, mensajes, imagen, mime, temperatura, maxTokens) },
        { Poe.generar(ctx, sistema, mensajes, imagen, mime, temperatura, maxTokens) })

    /** "Preguntale a tu plata": charla sobre tus datos. */
    fun preguntar(ctx: Context, contexto: String, historial: List<Gemini.Mensaje>, pregunta: String): String =
        generar(ctx, Gemini.instrucciones(contexto, porVoz = false), historial.takeLast(10) + Gemini.Mensaje(true, pregunta))
            .ifEmpty { "No tengo una respuesta para eso. Probá preguntarlo de otra forma." }

    /** Lee una imagen (por ejemplo, una captura de Booking o Airbnb) siguiendo la instrucción. Devuelve el texto de la IA. */
    fun leerImagen(ctx: Context, instruccion: String, imagen: ByteArray, mime: String = "image/jpeg"): String =
        generar(ctx, null, listOf(Gemini.Mensaje(true, instruccion)), imagen, mime, temperatura = 0.1, maxTokens = 4096)
}
