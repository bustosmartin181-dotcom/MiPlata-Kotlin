package com.miplata.kotlin.ia

import android.content.Context
import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL

/* Poe (poe.com) como respaldo de Gemini: si Gemini falla, la app le pregunta a Poe con la clave de la persona.
   La API de Poe es compatible con la de OpenAI (https://api.poe.com/v1/chat/completions) y acepta imágenes.
   Cada pedido gasta "puntos" de la cuenta de Poe. La clave queda solo en el teléfono, cifrada como la de Gemini. */
object Poe {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ia", Context.MODE_PRIVATE)
    private const val BASE = "https://api.poe.com/v1"

    fun clave(ctx: Context): String = prefs(ctx).getString("poe_c", null)?.let { ClaveSegura.descifrar(it)?.let(::limpiar) }
        ?: limpiar(prefs(ctx).getString("poe", "") ?: "")
    fun hayClave(ctx: Context) = clave(ctx).isNotEmpty()
    fun guardarClave(ctx: Context, c: String) {
        val limpia = limpiar(c)
        val e = prefs(ctx).edit().remove("poe_c").remove("poe")
        if (limpia.isNotEmpty()) {
            val cifrada = ClaveSegura.cifrar(limpia)
            if (cifrada != null) e.putString("poe_c", cifrada) else e.putString("poe", limpia)
        }
        e.apply()
    }
    private fun limpiar(c: String) = c.filter { !it.isWhitespace() && it != '"' && it != '\'' && it.code in 33..126 }

    /* Modelos rápidos y baratos (gastan pocos puntos) que leen imágenes. Si Poe cambia los nombres,
       la app le pide a Poe la lista de modelos y elige uno parecido. El que anduvo se recuerda. */
    internal val MODELOS = listOf("Gemini-3.5-Flash", "GPT-5.4-mini", "Gemini-3-Flash", "GPT-5-mini", "Claude-Haiku-4.5")

    internal fun ordenModelos(recordado: String?): List<String> = listOfNotNull(recordado) + MODELOS.filter { it != recordado }

    /** De la lista de modelos de Poe (GET /v1/models), los baratos que aceptan imágenes, primero los Flash. */
    internal fun elegirDeLaLista(respuesta: String): List<String> {
        val datos = runCatching { Json.parseToJsonElement(respuesta).jsonObject["data"]?.jsonArray }.getOrNull().orEmpty()
        val baratos = listOf("flash", "mini", "haiku", "lite")
        return datos.mapNotNull { m ->
            val o = m as? JsonObject ?: return@mapNotNull null
            val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val entradas = (o["architecture"] as? JsonObject)?.get("input_modalities") as? JsonArray
            val veImagenes = entradas?.any { it.jsonPrimitive.contentOrNull == "image" } ?: true
            if (veImagenes && baratos.any { id.contains(it, ignoreCase = true) } && !id.contains("image", true)) id else null
        }.distinct().sortedBy { id -> baratos.indexOfFirst { id.contains(it, ignoreCase = true) } }
    }

    private fun modelosDePoe(): List<String> = runCatching {
        val c = (URL("$BASE/models").openConnection() as HttpURLConnection).apply { connectTimeout = 12_000; readTimeout = 20_000 }
        try { if (c.responseCode in 200..299) elegirDeLaLista(c.inputStream.bufferedReader().use { it.readText() }) else emptyList() }
        finally { c.disconnect() }
    }.getOrDefault(emptyList())

    /** Arma el cuerpo del pedido (formato OpenAI). La imagen va junto al último mensaje. */
    internal fun cuerpo(modelo: String, sistema: String?, mensajes: List<Gemini.Mensaje>, imagen: ByteArray?, mime: String,
                        temperatura: Double, maxTokens: Int): String {
        val lista = buildList {
            if (sistema != null) add(JsonObject(mapOf("role" to JsonPrimitive("system"), "content" to JsonPrimitive(sistema))))
            mensajes.forEachIndexed { i, m ->
                val rol = JsonPrimitive(if (m.deVos) "user" else "assistant")
                if (imagen != null && i == mensajes.lastIndex) {
                    val url = "data:$mime;base64," + java.util.Base64.getEncoder().encodeToString(imagen)
                    add(JsonObject(mapOf("role" to rol, "content" to JsonArray(listOf(
                        JsonObject(mapOf("type" to JsonPrimitive("text"), "text" to JsonPrimitive(m.texto))),
                        JsonObject(mapOf("type" to JsonPrimitive("image_url"), "image_url" to JsonObject(mapOf("url" to JsonPrimitive(url))))))))))
                } else add(JsonObject(mapOf("role" to rol, "content" to JsonPrimitive(m.texto))))
            }
        }
        return JsonObject(mapOf("model" to JsonPrimitive(modelo), "messages" to JsonArray(lista),
            "temperature" to JsonPrimitive(temperatura), "max_tokens" to JsonPrimitive(maxTokens), "stream" to JsonPrimitive(false))).toString()
    }

    /** Saca el texto de la respuesta (choices[0].message.content). */
    internal fun leerTexto(respuesta: String): String = runCatching {
        val msg = Json.parseToJsonElement(respuesta).jsonObject["choices"]!!.jsonArray.first().jsonObject["message"]!!.jsonObject
        when (val c = msg["content"]) {
            is JsonPrimitive -> c.contentOrNull ?: ""
            is JsonArray -> c.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }.joinToString("")
            else -> ""
        }.trim()
    }.getOrDefault("")

    /** Pedido genérico a Poe (igual que Gemini.generar). Llamar fuera del hilo principal. */
    fun generar(ctx: Context, sistema: String?, mensajes: List<Gemini.Mensaje>, imagen: ByteArray? = null, mime: String = "image/jpeg",
                temperatura: Double = 0.4, maxTokens: Int = 2048): String {
        val clave = clave(ctx).ifEmpty { throw Gemini.ErrorIA("Falta tu clave de Poe: cargala en Ajustes → Inteligencia artificial.") }
        val recordado = prefs(ctx).getString("modeloPoe", null)
        var ultimoError = "No pude conectarme con Poe."
        var noExiste = false
        val probados = mutableSetOf<String>()
        val limite = System.currentTimeMillis() + 120_000
        for (ronda in 0..1) {
            val pendientes = if (ronda == 0) ordenModelos(recordado)
                else if (noExiste) modelosDePoe().filter { m -> probados.none { it.equals(m, true) } }.take(4) else emptyList()
            for (modelo in pendientes) {
                probados += modelo
                if (System.currentTimeMillis() > limite) throw Gemini.ErrorIA("Poe está tardando mucho en contestar. Probá de nuevo en un ratito.")
                val c = (URL("$BASE/chat/completions").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; doOutput = true; connectTimeout = 12_000; readTimeout = 60_000
                    setRequestProperty("Content-Type", "application/json"); setRequestProperty("Authorization", "Bearer $clave")
                }
                try {
                    c.outputStream.use { it.write(cuerpo(modelo, sistema, mensajes, imagen, mime, temperatura, maxTokens).toByteArray()) }
                    val codigo = c.responseCode
                    val texto = (if (codigo in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                    when (codigo) {
                        in 200..299 -> {
                            prefs(ctx).edit().putString("modeloPoe", modelo).apply()
                            return leerTexto(texto)
                        }
                        401 -> throw Gemini.ErrorIA("La clave de Poe no es válida. Revisala en Ajustes → Inteligencia artificial.")
                        402 -> throw Gemini.ErrorIA("Se te terminaron los puntos de Poe por ahora.")
                        404 -> { noExiste = true; ultimoError = "Poe no tiene el modelo $modelo."; continue }
                        429 -> { ultimoError = "Poe recibió demasiados pedidos seguidos. Probá en un minuto."; continue }
                        else -> { ultimoError = "Poe respondió con un error ($codigo)."; continue }
                    }
                } catch (e: Gemini.ErrorIA) { throw e }
                catch (e: Exception) {
                    ultimoError = "No se pudo hablar con Poe (${e.javaClass.simpleName}${e.message?.let { ": " + it.take(100) } ?: ""})."
                    if (e !is java.io.IOException) throw Gemini.ErrorIA(ultimoError)
                }
                finally { c.disconnect() }
            }
        }
        throw Gemini.ErrorIA(ultimoError)
    }
}
