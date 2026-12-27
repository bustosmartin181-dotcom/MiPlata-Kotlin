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
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.NaftaRuta
import com.miplata.kotlin.nucleo.Viaje

/* 📍 Seguir el viaje con el GPS: cuenta los km que hace el auto (el "cuentakilómetros" de la app) aunque la pantalla
   esté apagada, y guarda dónde está. Anda sin internet: el GPS del teléfono no necesita señal de datos.
   Queda una notificación fija mientras sigue (Android lo exige) con cuánta nafta queda y dónde conviene cargar,
   y otra que suena un rato antes de esa estación: el que maneja no tiene que tocar nada.
   Lo guardado va en prefs "gps": odo (km), lat, lon, t (hora del último punto), on. */
class Seguimiento : Service(), LocationListener {

    private var lm: LocationManager? = null
    private var ultimoAviso = -1.0
    private var lento = false
    /* 🔋 si el auto queda quieto un buen rato (llegaron, pararon a dormir), el GPS se apaga solo para no gastar batería */
    private val reloj = android.os.Handler(Looper.getMainLooper())
    private val revisarQuieto = object : Runnable {
        override fun run() {
            val mov = prefs(this@Seguimiento).getLong("mov", System.currentTimeMillis())
            val quieto = System.currentTimeMillis() - mov
            /* la cola de la aduana puede durar horas: si les falta viaje no se apaga, solo mira el GPS más espaciado */
            if (quieto > QUIETO_MS && quieto < QUIETO_EN_RUTA_MS && faltaViaje(this@Seguimiento)) {
                if (!lento) { lento = true; escuchar() }
            } else if (quieto > QUIETO_MS) { avisarApagado(this@Seguimiento); parar(this@Seguimiento); stopSelf(); return }
            reloj.postDelayed(this, 5 * 60_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == PARAR) { parar(this, aMano = true); return START_NOT_STICKY }
        canal(this)
        val n = aviso(this, odo(this))
        runCatching {
            ServiceCompat.startForeground(this, ID, n,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        }.onFailure { prefs(this).edit().putBoolean("on", false).apply(); stopSelf(); return START_NOT_STICKY }
        vivo = true; lento = false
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
        runCatching { l.requestLocationUpdates(LocationManager.GPS_PROVIDER, if (lento) 30_000L else 4_000L, if (lento) 30f else 15f, this, Looper.getMainLooper()) }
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
            if (d / horas >= 10) {   // anda en auto, no es el GPS que tiembla
                p.edit().putLong("mov", System.currentTimeMillis()).apply()
                if (lento) { lento = false; escuchar() }
            }
        }
        p.edit().putString("odo", odo.toString()).putString("lat", l.latitude.toString()).putString("lon", l.longitude.toString())
            .putLong("t", l.time).apply()
        if (ultimoAviso < 0 || odo - ultimoAviso >= 1) {
            ultimoAviso = odo
            runCatching { avisarEstacion(this) }
            runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(ID, aviso(this, odo)) }
        }
    }

    @Deprecated("Android viejo")
    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    override fun onDestroy() {
        vivo = false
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
        /** Lo mismo si les falta viaje (aduana, un corte, todavía no salieron): 6 horas. */
        const val QUIETO_EN_RUTA_MS = 6 * 3_600_000L
        private const val CANAL_CARGA = "donde_cargar"
        private const val ID_CARGA = 4209
        /** A cuántos km de la estación avisa. */
        private const val AVISAR_KM = 12.0
        @Volatile private var vivo = false

        /** Cómo está el tanque, con el último lugar que marcó el GPS. null = no hay viaje en auto con las estaciones guardadas. */
        private fun ahora(ctx: Context): Situacion? = runCatching {
            val v = Tanqueo.viaje(ctx)
            situacion(ctx, v, ultimo(ctx)?.let { it.first to it.second }, Fechas.hoy()).takeIf { it.mapa != null }
        }.getOrNull()

        /** Le falta viaje: está en medio de la ruta, o es el día de salir y todavía no arrancaron. */
        private fun faltaViaje(ctx: Context): Boolean {
            val v = runCatching { Tanqueo.viaje(ctx) }.getOrNull() ?: return false
            val s = ahora(ctx) ?: return false
            val km = s.km ?: return false
            val hoy = Fechas.hoy(); val total = s.mapa!!.total
            return s.lejos < 30 && when {
                km < 15 -> s.ida && hoy == v.fechaIda
                km > total - 15 -> !s.ida && hoy == v.fechaVuelta
                else -> true
            }
        }

        /** El día de la ida y el de la vuelta, al abrir la app, el seguimiento se prende solo (si no lo pararon a mano ese día ni llegaron ya). */
        fun arrancarSiViajan(ctx: Context) = runCatching {
            val hoy = Fechas.hoy()
            if (vivo || !tienePermiso(ctx) || prefs(ctx).getString("parado", null) == hoy) return@runCatching
            val v = Tanqueo.viaje(ctx)
            if (v.viaje?.medio != Viaje.AUTO || (hoy != v.fechaIda && hoy != v.fechaVuelta)) return@runCatching
            val s = ahora(ctx) ?: return@runCatching
            val km = s.km
            /* el último lugar marcado hoy dice si ya llegaron */
            val deHoy = ultimo(ctx)?.let { System.currentTimeMillis() - it.third < 16 * 3_600_000L } == true
            val llegaron = deHoy && km != null && s.lejos < 30 && (if (s.ida) km > s.mapa!!.total - 15 else km < 15)
            if (!llegaron) arrancar(ctx)
        }

        /** 🔔 Un rato antes de la estación donde conviene cargar: suena una sola vez, con lo que hay que hacer. */
        private fun avisarEstacion(ctx: Context) {
            val s = ahora(ctx) ?: return
            val c = s.consejo ?: return
            val e = c.estacion ?: return
            if (c.deVuelta || s.lejos > 30 || c.kmHasta > AVISAR_KM) return
            val clave = "${e.titulo}|${e.km}|${s.ida}|${Fechas.hoy()}"
            if (prefs(ctx).getString("avisada", null) == clave) return
            prefs(ctx).edit().putString("avisada", clave).apply()
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(CANAL_CARGA, "Dónde cargar nafta", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Suena unos km antes de la estación donde conviene cargar"; enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
            val texto = (if (c.lleno) "Llenen el tanque" else "Carguen ${Math.round(c.litros)} L") + ". Quedan ≈ ${Math.round(s.litros ?: 0.0)} L. " +
                "Con el auto parado, anotalo en \"Ya cargué\"."
            nm.notify(ID_CARGA, NotificationCompat.Builder(ctx, CANAL_CARGA).setSmallIcon(R.drawable.ic_mono)
                .setContentTitle("⛽ En ${kmTxt(c.kmHasta)} km: ${e.titulo}").setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto)).setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true).setContentIntent(PendingIntent.getActivity(ctx, 3, Intent(ctx, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
        }

        /** Lo que dice la notificación fija: (título, texto). */
        private fun textoFijo(ctx: Context, odo: Double): Pair<String, String> {
            val s = ahora(ctx) ?: return "📍 Siguiendo el viaje" to "${odo.toLong()} km contados"
            val l = s.litros ?: return "📍 Siguiendo el viaje" to "Con el auto parado, abrí la app y marcá qué dice la aguja de la nafta."
            val c = s.consejo
            val e = c?.estacion
            return "⛽ Quedan ≈ ${Math.round(l)} L" to when {
                c == null -> "Buscando el GPS…"
                e == null -> "Por ahora no hace falta cargar."
                c.deVuelta -> "No hace falta cargar hasta la vuelta (${e.titulo})."
                else -> (if (c.apurado) "⚠️ Cargá ya: " else "Próxima carga: ") + "${e.titulo}, a ${kmTxt(c.kmHasta)} km" +
                    (if (c.lleno) " (lleno)" else " (${Math.round(c.litros)} L)")
            }
        }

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

        /** [aMano] = lo apagó la persona: ese día no se vuelve a prender solo. */
        fun parar(ctx: Context, aMano: Boolean = false) {
            prefs(ctx).edit().putBoolean("on", false).apply { if (aMano) putString("parado", Fechas.hoy()) }.apply()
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
                        .setContentText("El auto está quieto hace rato. El día que vuelven se prende solo al abrir la app; si salen antes, prendelo en Nafta.")
                        .setAutoCancel(true).setContentIntent(abrir).build())
            }
        }

        private fun aviso(ctx: Context, odo: Double): Notification {
            val abrir = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val parar = PendingIntent.getService(ctx, 1, Intent(ctx, Seguimiento::class.java).setAction(PARAR),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val (titulo, texto) = textoFijo(ctx, odo)
            return NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(R.drawable.ic_mono)
                .setContentTitle(titulo).setContentText(texto).setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(abrir)
                .addAction(0, "Parar", parar)
                .build()
        }
    }
}
