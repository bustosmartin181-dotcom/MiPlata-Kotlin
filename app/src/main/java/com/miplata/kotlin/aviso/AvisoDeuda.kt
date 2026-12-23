package com.miplata.kotlin.aviso

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.miplata.kotlin.MainActivity
import com.miplata.kotlin.R
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.LeDebo
import com.miplata.kotlin.ui.pesos
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/* 🤝 Aviso de lo que hay que devolverle a Mariela (lo que pagó con su tarjeta en el viaje):
   unos días antes y el mismo día, a las 10 de la mañana. */
object AvisoDeuda {
    private const val CANAL = "ledebo"
    const val ACCION = "com.miplata.kotlin.AVISO_LE_DEBO"
    private const val HORA = 10
    fun esAccion(a: String?) = a == ACCION

    private fun pi(ctx: Context) = PendingIntent.getBroadcast(ctx, 43,
        Intent(ctx, ReceptorAviso::class.java).setAction(ACCION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Programa el próximo aviso (o lo cancela si no se debe nada). */
    fun programar(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val p = pi(ctx)
        am.cancel(p)
        val dia = LeDebo.proximoAviso(Almacen(ctx).crudo, Fechas.hoy(), LocalTime.now().hour >= HORA) ?: return
        val cuando = LocalDate.parse(dia).atTime(HORA, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, p)
    }

    /** Suena la alarma: avisa solo si hoy de verdad corresponde. */
    fun alRecibir(ctx: Context) {
        val hoy = Fechas.hoy()
        val l = LeDebo.paraAvisar(Almacen(ctx).crudo, hoy)
        if (l.isEmpty() || !AvisoReserva.hayPermiso(ctx)) return
        val total = l.sumOf { it.monto }
        val esHoy = l.any { it.vence == hoy }
        val titulo = if (esHoy) "🤝 Hoy: devolverle a Mariela" else "🤝 Se viene la tarjeta de Mariela"
        val cuerpo = (if (esHoy) "Le debés ${pesos(total)}" else "El ${Fechas.diaYMes(l.first().vence)} le tenés que devolver ${pesos(total)}") +
            " de lo que pagó con su tarjeta en el viaje. Está en Plan."
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Le debo a Mariela", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "Cuando hay que devolverle lo que pagó con su tarjeta" })
        val abrir = PendingIntent.getActivity(ctx, 7303, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        nm.notify(7303, NotificationCompat.Builder(ctx, CANAL).setSmallIcon(R.drawable.ic_noti)
            .setContentTitle(titulo).setContentText(cuerpo).setStyle(NotificationCompat.BigTextStyle().bigText(cuerpo))
            .setContentIntent(abrir).setAutoCancel(true).build())
    }
}
