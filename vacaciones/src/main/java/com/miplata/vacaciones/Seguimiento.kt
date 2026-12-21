package com.miplata.vacaciones

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.miplata.kotlin.nucleo.NaftaRuta

/* 📍 Seguir el viaje con el GPS: cuenta los km que hace el auto (el "cuentakilómetros" de la app) aunque la pantalla
   esté apagada, y guarda dónde está. Anda sin internet: el GPS del teléfono no necesita señal de datos.
   Queda una notificación fija mientras sigue (Android lo exige) con un botón para pararlo.
   Lo guardado va en prefs "gps": odo (km), lat, lon, t (hora del último punto), on. */
class Seguimiento : Service(), LocationListener {

    private var lm: LocationManager? = null
    private var ultimoAviso = 0.0
    /* 🔋 si el auto queda quieto un buen rato (llegaron, pararon a dormir), el GPS se apaga solo para no gastar batería */
    private val reloj = android.os.Handler(Looper.getMainLooper())
    private val revisarQuieto = object : Runnable {
        override fun run() {
            val mov = prefs(this@Seguimiento).getLong("mov", System.currentTimeMillis())
            if (System.currentTimeMillis() - mov > QUIETO_MS) { avisarApagado(this@Seguimiento); parar(this@Seguimiento); stopSelf(); return }
            reloj.postDelayed(this, 5 * 60_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == PARAR) { parar(this); return START_NOT_STICKY }
        canal(this)
        val n = aviso(this, odo(this))
        runCatching {
            ServiceCompat.startForeground(this, ID, n,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        }.onFailure { prefs(this).edit().putBoolean("on", false).apply(); stopSelf(); return START_NOT_STICKY }
        prefs(this).edit().putBoolean("on", true).putLong("mov", System.currentTimeMillis()).apply()
        escuchar()
        reloj.removeCallbacks(revisarQuieto); reloj.postDelayed(revisarQuieto, 5 * 60_000L)
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun escuchar() {
        if (!tienePermiso(this)) { stopSelf(); return }
        val l = getSystemService(LOCATION_SERVICE) as LocationManager
        lm = l
        runCatching { l.removeUpdates(this) }
        /* cada 4 segundos o cada 15 metros: alcanza para medir bien sin gastar mucha batería */
        runCatching { l.requestLocationUpdates(LocationManager.GPS_PROVIDER, 4_000L, 15f, this, Looper.getMainLooper()) }
    }

    override fun onLocationChanged(l: Location) {
        val p = prefs(this)
        /* los puntos dudosos (más de 40 m de error) no suman km: con la ruta en zigzag del GPS se inflaría la cuenta */
        if (l.hasAccuracy() && l.accuracy > 40f) return
        val la0 = p.getString("lat", null)?.toDoubleOrNull()
        val lo0 = p.getString("lon", null)?.toDoubleOrNull()
        val t0 = p.getLong("t", 0L)
        var odo = odo(this)
        if (la0 != null && lo0 != null && t0 > 0) {
            val d = NaftaRuta.km(la0, lo0, l.latitude, l.longitude)
            val horas = (l.time - t0).coerceAtLeast(1L) / 3_600_000.0
            /* se suma si se movió de verdad y a una velocidad posible para un auto */
            if (d < 0.015) return
            if (d / horas < 200) odo += d
            if (d / horas >= 10) p.edit().putLong("mov", System.currentTimeMillis()).apply()   // anda en auto, no es el GPS que tiembla
        }
        p.edit().putString("odo", odo.toString()).putString("lat", l.latitude.toString()).putString("lon", l.longitude.toString())
            .putLong("t", l.time).apply()
        if (odo - ultimoAviso >= 1) {
            ultimoAviso = odo
            runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(ID, aviso(this, odo)) }
        }
    }

    @Deprecated("Android viejo")
    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    override fun onDestroy() {
        reloj.removeCallbacks(revisarQuieto)
        runCatching { lm?.removeUpdates(this) }
        super.onDestroy()
    }

    companion object {
        private const val ID = 4207
        private const val CANAL = "seguimiento"
        private const val PARAR = "parar"
        private const val ID_APAGADO = 4208
        /** Cuánto tiempo quieto hasta que se apaga solo (40 minutos). */
        const val QUIETO_MS = 40 * 60_000L

        fun prefs(ctx: Context) = ctx.getSharedPreferences("gps", Context.MODE_PRIVATE)
        /** Los km que lleva contados el GPS desde que se instaló la app (solo crece). */
        fun odo(ctx: Context): Double = prefs(ctx).getString("odo", null)?.toDoubleOrNull() ?: 0.0
        fun prendido(ctx: Context): Boolean = prefs(ctx).getBoolean("on", false)
        /** El último lugar que marcó el GPS mientras seguía el viaje (lat, lon, hora). */
        fun ultimo(ctx: Context): Triple<Double, Double, Long>? {
            val p = prefs(ctx)
            val la = p.getString("lat", null)?.toDoubleOrNull() ?: return null
            val lo = p.getString("lon", null)?.toDoubleOrNull() ?: return null
            return Triple(la, lo, p.getLong("t", 0L))
        }
        fun tienePermiso(ctx: Context) =
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        fun arrancar(ctx: Context) {
            if (!tienePermiso(ctx)) return
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, Seguimiento::class.java)) }
        }

        fun parar(ctx: Context) {
            prefs(ctx).edit().putBoolean("on", false).apply()
            runCatching { ctx.stopService(Intent(ctx, Seguimiento::class.java)) }
            runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(ID) }
        }

        private fun canal(ctx: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(CANAL, "Seguir el viaje", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Cuenta los km del viaje con el GPS para saber cuánta nafta te queda"
            })
        }

        /** Avisa (una vez, sin sonar fuerte) que el GPS se apagó solo y cómo prenderlo de nuevo. */
        private fun avisarApagado(ctx: Context) {
            val abrir = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            runCatching {
                (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(ID_APAGADO,
                    NotificationCompat.Builder(ctx, CANAL).setSmallIcon(R.drawable.ic_mono)
                        .setContentTitle("📍 Apagué el GPS para cuidar la batería")
                        .setContentText("El auto está quieto hace 40 minutos. Al volver a salir, prendelo en Nafta → En la ruta.")
                        .setAutoCancel(true).setContentIntent(abrir).build())
            }
        }

        private fun aviso(ctx: Context, odo: Double): Notification {
            val abrir = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val parar = PendingIntent.getService(ctx, 1, Intent(ctx, Seguimiento::class.java).setAction(PARAR),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(R.drawable.ic_mono)
                .setContentTitle("📍 Siguiendo el viaje")
                .setContentText("Cuenta los km para saber cuánta nafta te queda · ${odo.toLong()} km contados")
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(abrir)
                .addAction(0, "Parar", parar)
                .build()
        }
    }
}
