package com.miplata.kotlin.datos

import java.io.File

/* Copias diarias: la primera vez que algo cambia en el día, se guarda cómo estaban los datos
   justo antes, en un archivo aparte (carpeta "historial"). Se guardan los últimos 7 días.
   Al ser archivos aparte, sirven aunque estado.json se dañe o se borre todo. */
object Historial {
    const val DIAS = 7
    private val nombre = Regex("""estado-(\d{4}-\d{2}-\d{2})\.json""")

    fun carpeta(base: File) = File(base, "historial")

    /** Si hoy todavía no hay copia, guarda [actual] (los datos antes del cambio) y borra las más viejas. */
    fun anotar(base: File, actual: File, hoy: String = java.time.LocalDate.now().toString()) {
        if (!actual.exists() || actual.length() == 0L) return
        val dir = carpeta(base)
        val destino = File(dir, "estado-$hoy.json")
        if (destino.exists()) return
        dir.mkdirs()
        val tmp = File(dir, "copia.tmp")
        actual.copyTo(tmp, overwrite = true)
        tmp.renameTo(destino)
        dias(base).drop(DIAS).forEach { File(dir, "estado-$it.json").delete() }
    }

    /** Días con copia, del más nuevo al más viejo (formato 2026-12-14). */
    fun dias(base: File): List<String> =
        carpeta(base).listFiles()?.mapNotNull { nombre.matchEntire(it.name)?.groupValues?.get(1) }?.sortedDescending() ?: emptyList()

    fun leer(base: File, dia: String): String? =
        File(carpeta(base), "estado-$dia.json").takeIf { it.exists() }?.readText()
}
