package com.miplata.kotlin.ia

import android.content.Context
import com.miplata.kotlin.nucleo.*
import com.miplata.kotlin.ui.pesos
import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL

/* Preguntale a tu plata: Gemini (Google) con la clave gratis de la persona.
   La clave queda solo en el teléfono. Se manda un resumen de los datos del período como contexto. */
object Gemini {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ia", Context.MODE_PRIVATE)
    /* La clave se guarda cifrada ("clave_c"). Si quedó una vieja sin cifrar ("clave"), se cifra la primera vez que se lee. */
    fun clave(ctx: Context): String {
        val p = prefs(ctx)
        p.getString("clave_c", null)?.let { return ClaveSegura.descifrar(it)?.let(::limpiar) ?: "" }
        val vieja = limpiar(p.getString("clave", "") ?: "")
        if (vieja.isNotEmpty()) guardarClave(ctx, vieja)
        return vieja
    }
    fun guardarClave(ctx: Context, c: String) {
        val limpia = limpiar(c)
        val e = prefs(ctx).edit().remove("clave_c")
        if (limpia.isNotEmpty()) {
            val cifrada = ClaveSegura.cifrar(limpia)
            if (cifrada != null) e.putString("clave_c", cifrada).remove("clave")
            else e.putString("clave", limpia)   // teléfono sin Keystore que funcione: queda como antes
        } else e.remove("clave")
        e.apply()
    }
    /* Al copiar y pegar a veces se cuelan espacios, saltos de línea o comillas: se sacan. */
    private fun limpiar(c: String) = c.filter { !it.isWhitespace() && it != '"' && it != '\'' && it.code in 33..126 }

    /** ¿El teléfono tiene internet de verdad según Android? */
    private fun hayInternet(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(true)

    /** Mensaje cuando el teléfono tiene internet pero Android no se lo da a Mi plata (pasa mucho en Samsung). */
    private const val SIN_RED_APP = "Android no le está dando internet a Mi plata. Si en otras apps tenés internet, revisá en Ajustes del teléfono → " +
        "Aplicaciones → Mi plata → Datos móviles: que estén permitidos \"Datos en segundo plano\" y \"Usar datos con Ahorro de datos\". " +
        "Y en Batería, que Mi plata no esté \"en suspensión\" ni \"en suspensión profunda\"."

    /** Traduce el error técnico a algo entendible, con el detalle real al final para poder diagnosticar. */
    private fun explicar(ctx: Context, e: Throwable): String {
        val detalle = "(${e.javaClass.simpleName}${e.message?.let { ": " + it.take(120) } ?: ""})"
        return when (e) {
            is java.net.UnknownHostException -> if (!hayInternet(ctx)) "$SIN_RED_APP $detalle"
                else "El teléfono tiene internet pero no encuentra el servidor de Google. Puede ser el DNS privado o un bloqueador de anuncios/VPN. $detalle"
            is java.net.SocketTimeoutException -> "Google tardó demasiado en contestar. Probá de nuevo. $detalle"
            is javax.net.ssl.SSLException -> "Falló la conexión segura con Google. Revisá que la fecha y hora del teléfono estén en automático. $detalle"
            is java.net.ConnectException -> if (!hayInternet(ctx)) "$SIN_RED_APP $detalle"
                else "No se pudo conectar con Google. $detalle"
            else -> "No se pudo hablar con Gemini. $detalle"
        }
    }

    /* Modelos Flash del plan gratis; si uno no existe más, se prueba el siguiente y se recuerda el que anduvo. */
    private val MODELOS = listOf("gemini-flash-latest", "gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-2.5-flash")

    /* 🔎 Para buscar en Google con la clave gratis solo sirven los Gemini 2.5: en el plan gratis de la API
       la búsqueda en Google NO está habilitada para Gemini 3 (contesta 429 aunque no hayas usado nada).
       Primero el 2.5 Flash (busca y razona mejor) y, si se le acabó el cupo, el 2.5 Flash-Lite. */
    /* Desde el 1/12/2026 Google apagó Gemini 2.5 Flash y dejó el 2.5 Flash-Lite solo para cuentas viejas:
       si no responden, se prueban los Gemini 3 (por si Google ya les habilitó la búsqueda gratis) y,
       si ninguno busca, la IA estima sin internet y lo avisa. */
    internal val MODELOS_BUSQUEDA = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite",
        "gemini-3.5-flash-lite", "gemini-flash-lite-latest", "gemini-3.8-flash", "gemini-flash-latest")

    /** En qué orden se prueban los modelos: para buscar en Google, solo los que buscan gratis. */
    internal fun ordenModelos(recordado: String?, buscar: Boolean): List<String> =
        if (buscar) listOfNotNull(recordado?.takeIf { it in MODELOS_BUSQUEDA }) + MODELOS_BUSQUEDA.filter { it != recordado }
        else listOfNotNull(recordado) + MODELOS.filter { it != recordado }

    /** 🔄 Si Google apaga todos los modelos de la lista, la app le pregunta a Google cuáles hay (con tu clave)
        y elige los Flash que sirven para escribir. Así no hace falta sacar una versión nueva cada vez que cambian los nombres.
        Orden: primero los estables, después los "preview"; los más nuevos antes; los "lite" después de los comunes. */
    internal fun elegirDeLaLista(respuesta: String, vivo: Boolean = false): List<String> {
        val modelos = runCatching { Json.parseToJsonElement(respuesta).jsonObject["models"]?.jsonArray }.getOrNull().orEmpty()
        /* Para la charla por voz (vivo) sirven los que hablan en tiempo real (bidiGenerateContent) */
        if (vivo) return modelos.mapNotNull { m ->
            val o = m as? JsonObject ?: return@mapNotNull null
            val id = o["name"]?.jsonPrimitive?.contentOrNull?.removePrefix("models/") ?: return@mapNotNull null
            val metodos = ((o["supportedGenerationMethods"] ?: o["supportedActions"]) as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            val habla = metodos?.contains("bidiGenerateContent") ?: (id.contains("live") || id.contains("native-audio"))
            if (id.startsWith("gemini") && id.contains("flash") && habla && listOf("tts", "image", "embedding").none { id.contains(it) }) id else null
        }.distinct().sortedWith(compareBy<String>({ -version(it) }, { it.contains("lite") }))
        val raros = listOf("tts", "image", "audio", "live", "embedding", "vision", "robotics", "computer-use", "8b")
        return modelos.mapNotNull { m ->
            val o = m as? JsonObject ?: return@mapNotNull null
            val id = o["name"]?.jsonPrimitive?.contentOrNull?.removePrefix("models/") ?: return@mapNotNull null
            /* Google lo llama supportedGenerationMethods (y en algunas versiones supportedActions) */
            val metodos = ((o["supportedGenerationMethods"] ?: o["supportedActions"]) as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            if (!id.startsWith("gemini") || !id.contains("flash") || raros.any { id.contains(it) }) null
            else if (metodos != null && "generateContent" !in metodos) null
            else id
        }.distinct().sortedWith(compareBy<String>({ it.contains("preview") || it.contains("exp") }, { -version(it) }, { it.contains("lite") }))
    }

    /** "gemini-3.8-flash" → 3.8; "gemini-flash-latest" → muy alto (siempre apunta al último). */
    private fun version(id: String): Double =
        if (id.contains("latest")) 99.0 else Regex("""gemini-(\d+(?:\.\d+)?)""").find(id)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0

    /** Pide a Google la lista de modelos que tu clave puede usar. Si falla, devuelve vacía (y se avisa como antes). */
    internal fun modelosDeGoogle(clave: String, vivo: Boolean = false): List<String> = runCatching {
        val c = (URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000").openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 20_000; setRequestProperty("x-goog-api-key", clave)
        }
        try { if (c.responseCode in 200..299) elegirDeLaLista(c.inputStream.bufferedReader().use { it.readText() }, vivo) else emptyList() }
        finally { c.disconnect() }
    }.getOrDefault(emptyList())

    data class Mensaje(val deVos: Boolean, val texto: String)

    /** Lo que se le explica a Gemini antes de cada charla (por escrito o en voz). */
    fun instrucciones(contexto: String, porVoz: Boolean): String = """Sos el asistente de "Mi plata", una app argentina para administrar la plata día a día.
Hablás en español rioplatense (vos), claro, cálido y corto: 2 a 6 oraciones o una lista breve. Plata en pesos con punto de miles, por ejemplo $20.859.
Respondé SOLO con los datos de abajo; si algo no está, decilo. Si pregunta cuánta plata debería tener (en Mercado Pago, en el banco o en total), usá "PLATA QUE DEBERÍA TENER HOY EN TOTAL". No inventes gastos ni números. Si hacés cuentas, mostralas simples.
No podés cambiar datos de la app: si te piden anotar algo, explicá que se hace con el botón +.
Cómo funciona la app: lo que queda después de los gastos importantes se reparte por día hasta el próximo cobro; lo que sobra un día pasa al siguiente (o al fondo de ahorro si está activo); si te pasás, se descuenta del día siguiente.
""" + (if (porVoz) """ESTÁS HABLANDO EN VOZ ALTA, como en una charla por teléfono con un amigo: frases cortas y naturales, nada de listas, viñetas, emojis ni símbolos.
Decí los montos como se dicen en Argentina ("veinte mil ochocientos pesos", "casi treinta lucas" si viene al caso). Si te interrumpen, cortá y escuchá.
Hablá siempre en español con acento y modismos argentinos (rioplatense), con voseo.
""" else "") + """
DATOS DE LA PERSONA (hoy ${Fechas.hoy()}):
$contexto"""

    /** Lo mismo que se le explica al usuario cuando falla la conexión (para la charla en vivo también). */
    fun explicarError(ctx: Context, e: Throwable): String = explicar(ctx, e)
    open class ErrorIA(mensaje: String) : Exception(mensaje)
    /** Todos los modelos dijeron "límite" (cupo gratis agotado por ahora). */
    class ErrorLimite : ErrorIA(LIMITE)
    /** Ningún modelo de la lista existe más para tu clave. */
    class ErrorModelo : ErrorIA("Google cambió los modelos de Gemini y ninguno de los que usa la app responde con tu clave. Avisale a Claude para actualizar la app.")
    private const val LIMITE = "Llegaste al límite gratis de Gemini por ahora. Probá de nuevo en un rato."
    internal const val LIMITE_BUSQUEDA = "Se usaron las búsquedas gratis en Google de Gemini. Si hiciste varias seguidas, probá en un minuto; " +
        "si no, se renuevan todos los días a las 5 de la mañana. Mientras tanto, usá \"Buscar el más barato en todos los sitios\"."

    /** Hace la pregunta. Llamar fuera del hilo principal. (La app usa IA.preguntar, que si Gemini falla prueba Poe.) */
    fun preguntar(ctx: Context, contexto: String, historial: List<Mensaje>, pregunta: String): String =
        generar(ctx, instrucciones(contexto, porVoz = false), historial.takeLast(10) + Mensaje(true, pregunta))
            .ifEmpty { "No tengo una respuesta para eso. Probá preguntarlo de otra forma." }

    /** Pedido genérico a Gemini: instrucciones, charla y (opcional) una imagen junto al último mensaje.
        Devuelve el texto (vacío si no contestó nada). Llamar fuera del hilo principal. */
    fun generar(ctx: Context, sistema: String?, mensajes: List<Mensaje>, imagen: ByteArray? = null, mime: String = "image/jpeg",
                temperatura: Double = 0.4, maxTokens: Int = 2048): String {
        val clave = clave(ctx).ifEmpty { throw ErrorIA(FALTA_CLAVE) }
        val contenidos = mensajes.mapIndexed { i, m ->
            val partes = buildList {
                if (imagen != null && i == mensajes.lastIndex) add(JsonObject(mapOf("inline_data" to JsonObject(mapOf(
                    "mime_type" to JsonPrimitive(mime),
                    "data" to JsonPrimitive(java.util.Base64.getEncoder().encodeToString(imagen)))))))
                add(JsonObject(mapOf("text" to JsonPrimitive(m.texto))))
            }
            JsonObject(mapOf("role" to JsonPrimitive(if (m.deVos) "user" else "model"), "parts" to JsonArray(partes)))
        }
        val cuerpo = JsonObject(buildMap {
            if (sistema != null) put("systemInstruction", JsonObject(mapOf("parts" to JsonArray(listOf(JsonObject(mapOf("text" to JsonPrimitive(sistema))))))))
            put("contents", JsonArray(contenidos))
            put("generationConfig", JsonObject(mapOf("temperature" to JsonPrimitive(temperatura), "maxOutputTokens" to JsonPrimitive(maxTokens))))
        }).toString()
        val r = enviar(ctx, clave, cuerpo)
        val partes = r["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
        return partes?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }?.joinToString("")?.trim() ?: ""
    }
    internal const val FALTA_CLAVE = "Falta tu clave de Gemini: cargala en Ajustes → Inteligencia artificial."

    /** 🤖 Vacaciones: estima comida, salidas, alojamiento, peajes y nafta buscando en Google. Llamar fuera del hilo principal. */
    fun estimarViaje(ctx: Context, desde: String, destino: String, dias: Int, kmIda: Double): EstimacionViaje {
        val pregunta = EstimacionViaje.pregunta(desde, destino, dias, kmIda)
        val (respuesta, fuentes) = try { conGoogle(ctx, pregunta) } catch (e: ErrorIA) {
            val estimaPoe = { Poe.generar(ctx, null, listOf(Mensaje(true, pregunta)), temperatura = 0.2, maxTokens = 4096) }
            if (e !is ErrorLimite && e !is ErrorModelo) {
                /* Gemini no anda (clave mala, sin conexión con Google, etc.): si hay clave de Poe, estima Poe sin buscar en internet */
                if (!Poe.hayClave(ctx)) throw e
                estimaPoe() to listOf(SIN_BUSQUEDA_POE)
            } else {
                /* Se agotó el cupo de búsquedas en Google: la IA estima con lo que sabe (se avisa que no buscó en internet) */
                val sinBuscar = try { conGoogle(ctx, pregunta, buscar = false).first } catch (e2: ErrorIA) {
                    if (!Poe.hayClave(ctx)) throw e2
                    estimaPoe()
                }
                sinBuscar to listOf(if (e is ErrorLimite) SIN_BUSQUEDA else SIN_BUSQUEDA_GRATIS)
            }
        }
        return EstimacionViaje.leer(respuesta, fuentes) ?: throw ErrorIA("La IA no devolvió números que se puedan usar. Probá de nuevo.")
    }

    /** 🔎 Vacaciones: las cabañas/deptos más baratos que encuentra en varios sitios. Llamar fuera del hilo principal. */
    fun buscarAlojamientos(ctx: Context, destino: String, ida: String, vuelta: String, dias: Int, mascota: Boolean): List<OpcionAlojamiento> {
        /* Acá NO se estima sin internet: sin buscar, la IA inventaría lugares que no existen */
        val (respuesta, _) = try { conGoogle(ctx, OpcionAlojamiento.pregunta(destino, ida, vuelta, dias, mascota)) } catch (e: ErrorLimite) {
            throw ErrorIA(LIMITE_BUSQUEDA)
        } catch (e: ErrorModelo) {
            throw ErrorIA("Hoy Google no deja buscar en internet gratis con tu clave. Tocá \"Ver sitios\" y buscalo vos en Booking o Airbnb.")
        }
        return OpcionAlojamiento.leer(respuesta).ifEmpty { throw ErrorIA("La IA no encontró opciones con precio. Probá de nuevo o buscá en los sitios.") }
    }

    /** 📷 Vacaciones: lee una captura de Airbnb, Booking… (fechas, noches, precio y moneda). jpeg = la imagen ya achicada.
        Llamar fuera del hilo principal. */
    fun leerCaptura(ctx: Context, jpeg: ByteArray, hoy: String): com.miplata.kotlin.nucleo.LinkAlojamiento.Lectura {
        val clave = clave(ctx).ifEmpty { throw ErrorIA("Para leer capturas hace falta tu clave de Gemini (es gratis): cargala en Ajustes → Inteligencia artificial.") }
        val partes = JsonArray(listOf(
            JsonObject(mapOf("text" to JsonPrimitive(com.miplata.kotlin.nucleo.LinkAlojamiento.preguntaCaptura(hoy)))),
            JsonObject(mapOf("inline_data" to JsonObject(mapOf("mime_type" to JsonPrimitive("image/jpeg"),
                "data" to JsonPrimitive(java.util.Base64.getEncoder().encodeToString(jpeg))))))))
        val cuerpo = JsonObject(mapOf(
            "contents" to JsonArray(listOf(JsonObject(mapOf("role" to JsonPrimitive("user"), "parts" to partes)))),
            "generationConfig" to JsonObject(mapOf("temperature" to JsonPrimitive(0.1), "maxOutputTokens" to JsonPrimitive(1024))),
        )).toString()
        val r = enviar(ctx, clave, cuerpo)
        val texto = r["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }?.joinToString("") ?: ""
        return com.miplata.kotlin.nucleo.LinkAlojamiento.desdeIA(texto)
            ?: throw ErrorIA("No pude leer la captura. Sacala de la pantalla donde se ve el precio y las fechas, y probá de nuevo.")
    }

    /** Pregunta a Gemini dejándolo buscar en Google. Devuelve el texto y los títulos de las páginas que usó. */
    const val SIN_BUSQUEDA = "estimado de la IA sin buscar en internet (se agotó el cupo de búsquedas por hoy)"
    const val SIN_BUSQUEDA_POE = "estimado de Poe sin buscar en internet (Gemini no respondió): revisá los precios"
    const val SIN_BUSQUEDA_GRATIS = "estimado de la IA sin buscar en internet (Google no deja buscar gratis con tu clave): revisá los precios"
    private fun conGoogle(ctx: Context, pregunta: String, buscar: Boolean = true): Pair<String, List<String>> {
        val clave = clave(ctx).ifEmpty { throw ErrorIA(FALTA_CLAVE) }
        val pedido = JsonObject(mapOf("text" to JsonPrimitive(pregunta)))
        val mensaje = JsonObject(mapOf("role" to JsonPrimitive("user"), "parts" to JsonArray(listOf(pedido))))
        val google = JsonObject(mapOf("google_search" to JsonObject(emptyMap())))   // que busque en Google
        val cuerpo = JsonObject(buildMap {
            put("contents", JsonArray(listOf(mensaje)))
            if (buscar) put("tools", JsonArray(listOf(google)))
            put("generationConfig", JsonObject(mapOf("temperature" to JsonPrimitive(0.2), "maxOutputTokens" to JsonPrimitive(4096))))
        }).toString()
        val r = enviar(ctx, clave, cuerpo, buscar)
        val cand = r["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
        val respuesta = cand?.get("content")?.jsonObject?.get("parts")?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }?.joinToString("") ?: ""
        val fuentes = (cand?.get("groundingMetadata")?.jsonObject?.get("groundingChunks") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.get("web")?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull }.distinct().take(5)
        return respuesta to fuentes
    }

    /** Manda el pedido a Gemini probando los modelos en orden. Devuelve la respuesta completa. */
    private fun enviar(ctx: Context, clave: String, cuerpo: String, buscar: Boolean = false): JsonObject {
        /* El modelo que anduvo se recuerda por separado para charlar y para buscar en Google */
        val claveModelo = if (buscar) "modeloBusqueda" else "modelo"
        val recordado = prefs(ctx).getString(claveModelo, null)
        val orden = ordenModelos(recordado, buscar)
        var ultimoError = "No pude conectarme con Gemini."
        var huboLimite = false
        /* No se pregunta antes si "hay internet": en algunos Samsung Android contesta que no aunque sí haya.
           Se intenta directamente y, si falla, se explica la causa. */
        var reintento = true
        /* Buscando en Google tarda más: hasta 90 s por modelo y 3 minutos en total; charlando, 45 s y un minuto y medio */
        val limite = System.currentTimeMillis() + (if (buscar) 180_000 else 90_000)
        val probados = mutableSetOf<String>()
        var pendientes = orden
        for (ronda in 0..1) {
            if (ronda == 1) {
                /* Ninguno de la lista existe más: se le pregunta a Google qué modelos hay y se prueban esos */
                if (huboLimite || ultimoError != "Modelo no disponible" || System.currentTimeMillis() > limite) break
                pendientes = modelosDeGoogle(clave).filter { it !in probados }
                if (pendientes.isEmpty()) break
            }
            for (modelo in pendientes) {
                probados += modelo
                if (System.currentTimeMillis() > limite) throw ErrorIA("Google está tardando mucho en contestar. Probá de nuevo en un ratito. ($ultimoError)")
                val c = (URL("https://generativelanguage.googleapis.com/v1beta/models/$modelo:generateContent").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; doOutput = true; connectTimeout = 12_000; readTimeout = if (buscar) 90_000 else 45_000
                    setRequestProperty("Content-Type", "application/json"); setRequestProperty("x-goog-api-key", clave)
                }
                try {
                    c.outputStream.use { it.write(cuerpo.toByteArray()) }
                    val codigo = c.responseCode
                    val texto = (if (codigo in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                    when {
                        codigo in 200..299 -> {
                            prefs(ctx).edit().putString(claveModelo, modelo).apply()
                            return Json.parseToJsonElement(texto).jsonObject
                        }
                        codigo == 404 || (codigo == 400 && texto.contains("not found", true)) -> { ultimoError = "Modelo no disponible"; continue }
                        /* Cada modelo tiene su propio cupo gratis: si uno se agotó, se prueba el siguiente */
                        codigo == 429 -> { huboLimite = true; ultimoError = LIMITE; continue }
                        codigo == 400 && texto.contains("API key", true) || codigo == 401 || codigo == 403 ->
                            throw ErrorIA("La clave de Gemini no es válida. Revisala en Ajustes → Inteligencia artificial.")
                        else -> { ultimoError = "Gemini respondió con un error ($codigo)."; continue }
                    }
                } catch (e: ErrorIA) { throw e }
                catch (e: Exception) {
                    /* Un corte pasajero: se reintenta una vez con el modelo siguiente antes de rendirse */
                    if (reintento && e is java.io.IOException) { reintento = false; ultimoError = explicar(ctx, e); continue }
                    throw ErrorIA(explicar(ctx, e))
                }
                finally { c.disconnect() }
            }
        }
        if (huboLimite) throw ErrorLimite()
        if (ultimoError == "Modelo no disponible") throw ErrorModelo()
        throw ErrorIA(ultimoError)
    }

    /** Resumen de tus datos para que la IA pueda responder. */
    fun contexto(S: Estado): String {
        val hoy = Fechas.hoy(); val c = Nucleo.calcular(S, hoy)
        val b = StringBuilder()
        b.appendLine("Nombre: ${S.nombre.ifBlank { "-" }}")
        b.appendLine("Período: del ${S.start} al ${S.end} (cobra de nuevo el ${S.end}). Días que faltan contando hoy: ${c.faltan}.")
        b.appendLine("Ingresos: " + S.ingresos.joinToString { "${it.cat} ${pesos(it.a)}" } + (if (S.previo != 0.0) "; saldo previo ${pesos(S.previo)}" else ""))
        b.appendLine("Gastos importantes (total ${pesos(c.total)}, falta pagar ${pesos(c.porPagar)}): " +
            S.items.filter { it.n.isNotBlank() || it.a > 0 }.joinToString { "${it.n} ${pesos(it.a)}${if (it.p) " (pagado)" else " (pendiente)"}" })
        b.appendLine("Hoy: presupuesto ${pesos(c.quedaHoy + c.gastoHoy)}, gastó ${pesos(c.gastoHoy)}, ${if (c.quedaHoy < 0) "se pasó ${pesos(-c.quedaHoy)}" else "le queda ${pesos(c.quedaHoy)}"}. Mañana tendría ${c.manana?.let(::pesos) ?: "-"}.")
        b.appendLine("Base por día: ${pesos(c.baseHoy)}. Saldo del período: ${pesos(c.saldo)}.")
        /* Cuánta plata debería tener en total (Mercado Pago + banco + efectivo), igual que "Mis cuentas" */
        val f = c.fondo
        val enMetas = S.spent.filter { it.esMeta }.sumOf { it.amt }
        val deberia = Nucleo.deberiaTener(S, c)
        b.appendLine("PLATA QUE DEBERÍA TENER HOY EN TOTAL sumando todas sus cuentas (Mercado Pago, reserva, banco y efectivo): ${pesos(deberia)}" +
            (if (f.activo) " (disponible para gastar ${pesos(f.disponible)} + fondo de ahorro ${pesos(f.total + if (f.rendEnMP) f.rend else 0.0)}" else " (saldo del período ${pesos(c.saldo)}") +
            (if (enMetas > 0) " + apartado en metas ${pesos(enMetas)}" else "") + ").")
        if (f.activo) {
            val res = Nucleo.saldoReserva(S); val falta = Nucleo.faltaPasar(S, c)
            b.appendLine("FONDO DE AHORRO Y RESERVA: el fondo de ahorro se guarda en la cuenta \"Reserva\" de Mercado Pago, pero la persona lo pasa a mano." +
                (if (res != null) " En la Reserva tiene ${pesos(res)}." else "") +
                (if (falta >= 1) " Le faltan pasar ${pesos(falta)} a la reserva (siguen en Mercado Pago, así que en Mercado Pago debería tener ${pesos(f.disponible + falta)})."
                 else if (falta <= -1) " En la reserva hay ${pesos(-falta)} más que el fondo: es plata para gastar (en Mercado Pago debería tener ${pesos(f.disponible + falta)})."
                 else " Coinciden: en Mercado Pago debería tener ${pesos(f.disponible)}.") +
                " Si no coinciden, NO es un error de la app: es plata que todavía no movió entre cuentas.")
        }
        val meDeben = S.spent.filter { it.dev == 1 }
        if (meDeben.isNotEmpty()) b.appendLine("Le deben ${pesos(meDeben.sumOf { it.amt })} (ya salió de su cuenta; cuando se lo devuelvan y lo marque, el saldo sube): " +
            meDeben.joinToString { "${it.note} ${pesos(it.amt)}" })
        val cuentas = S.cuentas.filter { it.n.isNotBlank() || it.m != 0.0 }
        if (cuentas.isNotEmpty()) {
            val cc = Nucleo.conciliar(S, c)
            b.appendLine("Saldos que cargó en Mis cuentas: " + cuentas.joinToString { "${it.n.ifBlank { "Cuenta" }} ${pesos(it.m)}${if (it.excluida) " (no cuenta)" else ""}" } +
                ". Total ${pesos(cc.total)}; diferencia con la app ${pesos(cc.diferencia)}" +
                (if (Math.abs(cc.diferencia) < 1) " (coincide)." else if (cc.diferencia < 0) " (tiene menos: puede haber gastos sin anotar)." else " (tiene más: puede faltar anotar una entrada)."))
        } else b.appendLine("No cargó saldos en Mis cuentas (se cargan tocando el Saldo del período en Hoy).")
        if (c.fondo.activo) b.appendLine("Fondo de ahorro: ${pesos(c.fondo.totalConRend)} (este período ${pesos(c.fondo.ahorroPeriodo)}). Disponible para gastar: ${pesos(c.fondo.disponible)}.")
        if (S.objetivo > 0) b.appendLine("Objetivo por día: ${pesos(S.objetivo)}.")
        S.metas.filter { it.t > 0 }.forEach { b.appendLine("Meta ${it.n}: juntó ${pesos(Nucleo.juntadoEnMeta(S, it))} de ${pesos(it.t)}${if (it.f.isNotEmpty()) " para el ${it.f}" else ""}.") }
        val r = Nucleo.rachaEnVerde(S, hoy); b.appendLine("Racha de días sin pasarse: ${r.racha}.")
        b.appendLine("Día por día (fecha: tenía / gastó / sobró):")
        Nucleo.diasDelPeriodo(S, hoy, c).filter { it.i <= c.hoyIdx }.forEach { d ->
            b.appendLine("${d.iso} ${d.dia}: ${pesos(d.presupuesto)} / ${pesos(d.gasto)} / ${pesos(d.sobra)}") }
        b.appendLine("Movimientos del período (fecha, monto, categoría, detalle; negativo = entrada):")
        S.spent.sortedBy { it.date }.forEach { e ->
            b.appendLine("${e.date} ${pesos(e.amt)} ${e.cat ?: "-"} ${e.note}${when { e.esMeta -> " [aporte a meta]"; e.dev == 1 -> " [me lo deben]"; e.dev == 2 -> " [me lo devolvieron]"; else -> "" }}") }
        return b.toString()
    }
}
