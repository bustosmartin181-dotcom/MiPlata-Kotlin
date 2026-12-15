package com.miplata.kotlin

import android.app.Application
import android.content.Context
import android.content.Intent
import java.io.File

/* Si la app se cierra sola por un error, guarda el detalle en un archivo.
   La próxima vez que se abre, ofrece compartirlo para poder arreglarlo. No toca tus datos. */
object RegistroErrores {
    private fun archivo(ctx: Context) = File(ctx.filesDir, "ultimo-error.txt")

    fun instalar(ctx: Context) {
        val app = ctx.applicationContext
        val previo = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, e ->
            runCatching {
                val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
                archivo(app).writeText("Mis cosas $version · " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL +
                    " · Android " + android.os.Build.VERSION.RELEASE + "\n" + java.util.Date() + " · hilo " + hilo.name + "\n\n" +
                    e.stackTraceToString().lines().take(60).joinToString("\n"))
            }
            previo?.uncaughtException(hilo, e)
        }
    }

    /** El detalle del último cierre inesperado, si hubo. */
    fun pendiente(ctx: Context): String? = runCatching { archivo(ctx).takeIf { it.exists() }?.readText() }.getOrNull()
    fun borrar(ctx: Context) { runCatching { archivo(ctx).delete() } }

    /** Ventanita: "La app se cerró la vez pasada" con botón para compartir el detalle. */
    fun ofrecer(act: android.app.Activity) {
        val texto = pendiente(act) ?: return
        borrar(act)
        runCatching {
            android.app.AlertDialog.Builder(act)
                .setTitle("La app se cerró la vez pasada")
                .setMessage("Tus datos están bien. Si me mandás el detalle del error, lo puedo arreglar.")
                .setPositiveButton("Compartir detalle") { _, _ ->
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Error de Mis cosas:\n$texto")
                    runCatching { act.startActivity(Intent.createChooser(i, "Compartir detalle")) }
                }
                .setNegativeButton("Cerrar", null)
                .show()
        }
    }
}

/** Arranca antes que todo lo demás, así el registro de errores ve incluso un cierre al abrir. */
class MiPlataApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RegistroErrores.instalar(this)
    }
}
