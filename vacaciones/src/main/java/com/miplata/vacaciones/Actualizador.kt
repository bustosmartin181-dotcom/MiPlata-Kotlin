package com.miplata.vacaciones

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Versión nueva publicada en GitHub (cada mezcla a main publica un Release con el APK firmado). */
data class Novedad(val numero: Long, val nombre: String, val url: String, val bytes: Long)

/**
 * La app se actualiza sola: consulta el último Release de GitHub, baja el APK y abre el instalador de Android.
 * El APK está firmado con la misma clave fija que la app instalada, así se instala ENCIMA sin perder los datos.
 */
object Actualizador {
    /* Mis vacaciones y Mis vacaciones publican en el mismo repositorio: las de Mis vacaciones tienen la etiqueta "vac-v1.0.N" */
    private const val LISTA = "https://api.github.com/repos/bustosmartin181-dotcom/MiPlata-Kotlin/releases?per_page=30"
    const val PREFIJO = "vac-v"

    /** Número de la versión instalada (en GitHub Actions es el número de corrida: 10.0.212 → 212). */
    fun numeroInstalado(ctx: Context): Long = runCatching {
        val p: PackageInfo = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()
    }.getOrDefault(Long.MAX_VALUE)

    /** De la lista de versiones de GitHub, la más nueva de Mis vacaciones. */
    fun leerLista(json: String): Novedad? = runCatching {
        Json.parseToJsonElement(json).jsonArray.mapNotNull { e ->
            val o = e.jsonObject
            if (o["tag_name"]?.jsonPrimitive?.content?.startsWith(PREFIJO) != true) null else leer(o)
        }.maxByOrNull { it.numero }
    }.getOrNull()

    /** Lee una versión de GitHub. Devuelve null si no hay APK adjunto o el nombre no trae número. */
    fun leer(o: kotlinx.serialization.json.JsonObject): Novedad? = runCatching {
        val tag = o["tag_name"]?.jsonPrimitive?.content ?: return null
        val numero = Regex("(\\d+)\\s*$").find(tag)?.groupValues?.get(1)?.toLongOrNull() ?: return null
        val apk = o["assets"]?.jsonArray?.map { it.jsonObject }
            ?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk", ignoreCase = true) == true } ?: return null
        Novedad(numero, tag.removePrefix(PREFIJO),
            apk["browser_download_url"]?.jsonPrimitive?.content ?: return null,
            apk["size"]?.jsonPrimitive?.longOrNull ?: 0L)
    }.getOrNull()

    /** ¿Hay una versión más nueva que la instalada? (null = no hay, o no hay internet). Llamar fuera del hilo principal. */
    fun buscar(ctx: Context): Novedad? = runCatching {
        val c = (URL(LISTA).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "MisVacaciones-Android")
        }
        if (c.responseCode != 200) return null
        val n = leerLista(c.inputStream.bufferedReader().use { it.readText() }) ?: return null
        if (n.numero > numeroInstalado(ctx)) n else null
    }.getOrNull()

    private fun carpeta(ctx: Context) = File(ctx.cacheDir, "actualizacion").apply { mkdirs() }
    private fun archivo(ctx: Context, n: Novedad) = File(carpeta(ctx), "MisVacaciones-${n.numero}.apk")

    /** Baja el APK (si ya estaba bajado entero, lo reusa). [progreso] va de 0 a 1. Llamar fuera del hilo principal. */
    fun descargar(ctx: Context, n: Novedad, progreso: (Float) -> Unit): File {
        val destino = archivo(ctx, n)
        if (n.bytes > 0 && destino.length() == n.bytes) { progreso(1f); return destino }
        carpeta(ctx).listFiles()?.forEach { it.delete() }   // versiones viejas a medio bajar
        val parcial = File(carpeta(ctx), destino.name + ".parcial")
        val c = (URL(n.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MisVacaciones-Android")
        }
        if (c.responseCode != 200) error("GitHub respondió ${c.responseCode}")
        val total = c.contentLengthLong.takeIf { it > 0 } ?: n.bytes
        c.inputStream.use { entrada -> parcial.outputStream().use { salida ->
            val buf = ByteArray(64 * 1024); var leidos = 0L; var ultimo = -1
            while (true) {
                val r = entrada.read(buf); if (r < 0) break
                salida.write(buf, 0, r); leidos += r
                if (total > 0) { val pct = (leidos * 100 / total).toInt(); if (pct != ultimo) { ultimo = pct; progreso(leidos.toFloat() / total) } }
            }
        } }
        if (n.bytes > 0 && parcial.length() != n.bytes) { parcial.delete(); error("La descarga quedó cortada") }
        if (!parcial.renameTo(destino)) error("No pude guardar el archivo")
        return destino
    }

    /** Antes de instalar: que sea Mis vacaciones, más nueva y firmada con la MISMA clave (si no, Android no la deja instalar encima). */
    fun revisar(ctx: Context, apk: File): String? {
        val pm = ctx.packageManager
        val nueva = runCatching { pm.getPackageArchiveInfo(apk.path, firmas()) }.getOrNull()
            ?: return "El archivo bajado está dañado. Probá de nuevo."
        if (nueva.packageName != ctx.packageName) return "El archivo bajado no es Mis vacaciones."
        val actual = runCatching { pm.getPackageInfo(ctx.packageName, firmas()) }.getOrNull() ?: return null
        val a = huellas(actual); val b = huellas(nueva)
        // Solo se frena si se pudieron leer las dos firmas y son distintas (algunos teléfonos no las leen del archivo)
        if (a.isNotEmpty() && b.isNotEmpty() && a.intersect(b).isEmpty())
            return "Esta versión está firmada con otra clave: Android no la deja instalar encima sin desinstalar (y perderías los datos). No la instalé."
        return null
    }

    private fun firmas(): Int = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun huellas(p: PackageInfo): Set<String> = runCatching {
        val s = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures
        s.orEmpty().filterNotNull().map { it.toCharsString() }.toSet()
    }.getOrDefault(emptySet())

    /** ¿Android ya permite que Mis vacaciones instale apps? (la primera vez hay que darle permiso a mano) */
    fun puedeInstalar(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

    /** Pantalla de Android para dar el permiso "Instalar apps desconocidas" a Mis vacaciones. */
    fun intentPermiso(ctx: Context) = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        android.net.Uri.parse("package:${ctx.packageName}"))

    /** Abre el instalador de Android con el APK bajado. */
    fun instalar(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".archivos", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
