package com.miplata.kotlin.datos

import com.miplata.kotlin.nucleo.Producto
import com.miplata.kotlin.nucleo.Super
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/* 🛒 La lista del súper compartida con Mariela, en Firebase (proyecto mi-plata-casa, Firestore).
   Un documento por casa: /listas/{código}, con un campo "p" que es el JSON de los productos.
   Se baja, se junta con lo del teléfono (de cada producto gana el cambio más nuevo) y se sube,
   pidiéndole a Firebase que no pise si alguien escribió en el medio (si pasa, se reintenta).
   Llamar fuera del hilo principal. */
object NubeSuper {
    private const val CLAVE_API = "AIzaSyDr7dxEhJq__3ehw6VhoD2ZmVl-Khhs4HY"
    private const val BASE = "https://firestore.googleapis.com/v1/projects/mi-plata-casa/databases/(default)/documents/listas/"
    /** La página de Mariela (GitHub Pages). El código va después del #. */
    const val PAGINA = "https://bustosmartin181-dotcom.github.io/Mi-plataweb/lista/"

    private val http = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS).build()
    private val JSONT = "application/json".toMediaType()

    class SinConexion(m: String) : Exception(m)

    private data class Remoto(val productos: Map<String, Producto>, val hora: String?)

    private fun bajar(codigo: String): Remoto {
        val r = http.newCall(Request.Builder().url("$BASE$codigo?key=$CLAVE_API").get().build()).execute()
        r.use {
            if (it.code == 404) return Remoto(emptyMap(), null)
            if (!it.isSuccessful) throw SinConexion("Firebase respondió ${it.code}")
            val o = Json.parseToJsonElement(it.body!!.string()).jsonObject
            val texto = o["fields"]?.jsonObject?.get("p")?.jsonObject?.get("stringValue")?.jsonPrimitive?.contentOrNull ?: "{}"
            val p = runCatching { Json.parseToJsonElement(texto).jsonObject }.getOrNull()
            return Remoto(Super.productosDe(p), o["updateTime"]?.jsonPrimitive?.contentOrNull)
        }
    }

    /** true = se subió; false = alguien escribió en el medio (hay que volver a juntar). */
    private fun subir(codigo: String, s: Super, hora: String?): Boolean {
        val condicion = if (hora == null) "currentDocument.exists=false" else "currentDocument.updateTime=$hora"
        val cuerpo = JsonObject(mapOf("fields" to JsonObject(mapOf("p" to JsonObject(mapOf("stringValue" to JsonPrimitive(s.productosJson().toString())))))))
        val r = http.newCall(Request.Builder().url("$BASE$codigo?key=$CLAVE_API&$condicion")
            .patch(cuerpo.toString().toRequestBody(JSONT)).build()).execute()
        r.use {
            if (it.isSuccessful) return true
            if (it.code == 400 || it.code == 409 || it.code == 412) return false   // la condición no se cumplió
            throw SinConexion("Firebase respondió ${it.code}")
        }
    }

    /** Junta la lista del teléfono con la de la nube y deja las dos iguales. Devuelve la lista juntada. */
    fun sincronizar(local: Super): Super {
        if (local.codigo.isBlank()) return local
        repeat(4) {
            val remoto = bajar(local.codigo)
            val junta = local.juntar(remoto.productos)
            if (junta.productos == remoto.productos && remoto.hora != null) return junta   // no hay nada nuevo para subir
            if (subir(local.codigo, junta, remoto.hora)) return junta
        }
        throw SinConexion("No pude guardar: la lista cambió muchas veces seguidas")
    }

    /** 📦 Mudanza a la app web "Súper de casa": sube los productos y todos los precios guardados en el teléfono
        (juntados con lo que ya hay en la nube) sin tocar la caja ni lo demás que anotaron en la web. Devuelve la lista con su código. */
    fun mudar(local0: Super): Super {
        val local = if (local0.codigo.isBlank()) local0.copy(codigo = Super.codigoNuevo()) else local0
        repeat(4) {
            val r = http.newCall(Request.Builder().url("$BASE${local.codigo}?key=$CLAVE_API").get().build()).execute()
            val (campos, hora) = r.use {
                if (it.code == 404) emptyMap<String, JsonElement>() to null
                else if (!it.isSuccessful) throw SinConexion("Firebase respondió ${it.code}")
                else Json.parseToJsonElement(it.body!!.string()).jsonObject.let { o -> (o["fields"]?.jsonObject ?: emptyMap()) to o["updateTime"]?.jsonPrimitive?.contentOrNull }
            }
            fun campo(k: String) = campos[k]?.jsonObject?.get("stringValue")?.jsonPrimitive?.contentOrNull?.let { t -> runCatching { Json.parseToJsonElement(t).jsonObject }.getOrNull() }
            val junta = local.juntar(Super.productosDe(campo("p")))
            val hp = junta.preciosParaWeb(campo("hp"))
            val cuerpo = JsonObject(mapOf("fields" to JsonObject(mapOf(
                "p" to JsonObject(mapOf("stringValue" to JsonPrimitive(junta.productosJson().toString()))),
                "hp" to JsonObject(mapOf("stringValue" to JsonPrimitive(hp.toString())))))))
            val condicion = if (hora == null) "currentDocument.exists=false" else "currentDocument.updateTime=$hora"
            val w = http.newCall(Request.Builder().url("$BASE${local.codigo}?key=$CLAVE_API&updateMask.fieldPaths=p&updateMask.fieldPaths=hp&$condicion")
                .patch(cuerpo.toString().toRequestBody(JSONT)).build()).execute()
            w.use {
                if (it.isSuccessful) return junta
                if (it.code != 400 && it.code != 409 && it.code != 412) throw SinConexion("Firebase respondió ${it.code}")
            }
        }
        throw SinConexion("No pude subir: la lista cambió muchas veces seguidas")
    }
}
