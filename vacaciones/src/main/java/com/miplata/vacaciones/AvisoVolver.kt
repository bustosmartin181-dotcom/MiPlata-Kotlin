package com.miplata.vacaciones

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.ParaVolver
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.montoMoneda
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** 🛣️ La notificación de los últimos días: cuánto guardar para volver. Una por día, entre las 9 y las 21, hasta que toquen
    "Ya los tengo". Anda sin internet y con la app cerrada (mira cada 3 horas si ya toca). */
class AvisoVolver(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        runCatching { avisarSiToca(applicationContext, Fechas.hoy(), LocalTime.now().hour) }
        Result.success()
    }

    companion object {
        private const val CANAL = "volver"
        private const val ID = 71

        fun programar(ctx: Context) = runCatching {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("aviso_volver", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<AvisoVolver>(3, TimeUnit.HOURS).build())
        }

        fun tienePermiso(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        private fun gestor(ctx: Context) = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        /** Ya los tienen: se va la notificación que haya quedado. */
        fun apagar(ctx: Context) { runCatching { gestor(ctx).cancel(ID) } }

        private fun avisarSiToca(ctx: Context, hoy: String, hora: Int) {
            if (hora !in 9..20 || !tienePermiso(ctx)) return
            val prefs = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
            if (prefs.getString("aviso_volver", "") == hoy) return
            val datos = Datos(ctx)
            /* el viaje compartido manda, aunque en la pantalla esté abierto uno de prueba */
            val codigo = ctx.getSharedPreferences("compartir", Context.MODE_PRIVATE).getString("codigo", "") ?: ""
            val v = com.miplata.kotlin.nucleo.ViajeMarcado.viaje(datos.crudo, codigo) ?: Vacaciones.desde(datos.crudo)
            val a = ParaVolver.calcular(v, datos.anotados(v.destino, v.fechaIda).map { it.parada }.toSet(), hoy, datos.volverListo(v.fechaVuelta)) ?: return
            if (a.listo) return
            if (Build.VERSION.SDK_INT >= 26) gestor(ctx).createNotificationChannel(
                NotificationChannel(CANAL, "Plata para volver", NotificationManager.IMPORTANCE_HIGH).apply { description = "Los últimos días te recuerda guardar lo de los peajes y la bencina" })
            val abrir = PendingIntent.getActivity(ctx, 3, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val texto = "Vuelven ${ParaVolver.cuando(a.fechaVuelta, hoy)}. Es en efectivo, para ${a.para}."
            gestor(ctx).notify(ID, NotificationCompat.Builder(ctx, CANAL).setSmallIcon(R.drawable.ic_mono)
                .setContentTitle("🛣️ Para volver: guardá ${montoMoneda(a.monto, a.moneda)}")
                .setContentText(texto).setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(abrir).build())
            prefs.edit().putString("aviso_volver", hoy).apply()
        }
    }
}

/** 🔔 Android pide permiso para notificar: se pregunta una sola vez, cuando hay un viaje a otro país con fecha y todavía no volvieron. */
@Composable
fun PermisoParaAvisar(v: Vacaciones, hoy: String) {
    val ctx = LocalContext.current
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val hace = v.fuera && v.viaje != null && v.fechaVuelta.isNotEmpty() && hoy <= v.fechaVuelta
    LaunchedEffect(hace) {
        val prefs = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        if (!hace || AvisoVolver.tienePermiso(ctx) || prefs.getBoolean("pidio_avisos", false)) return@LaunchedEffect
        prefs.edit().putBoolean("pidio_avisos", true).apply()
        runCatching { pedir.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}
