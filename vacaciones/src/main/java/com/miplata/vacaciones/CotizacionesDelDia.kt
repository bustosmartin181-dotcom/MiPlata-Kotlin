package com.miplata.vacaciones

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.ui.guardarCotizaciones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** 🔄 Trae las cotizaciones una vez por día, en segundo plano, SOLO con wifi (y con batería): así en Chile,
    cuando volvés al depto, la cámara conversora queda con el cambio del día aunque no abras la app. */
class CotizacionesDelDia(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        runCatching { Divisas.bajar(Fechas.hoy()) }.fold(
            { c -> if (!c.aproximado) guardarCotizaciones(applicationContext, c); Result.success() },
            { Result.retry() })
    }

    companion object {
        fun programar(ctx: Context) = runCatching {
            val pedido = PeriodicWorkRequestBuilder<CotizacionesDelDia>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("cotizaciones", ExistingPeriodicWorkPolicy.KEEP, pedido)
        }
    }
}
