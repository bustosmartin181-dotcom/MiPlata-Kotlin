package com.miplata.vacaciones

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Guia
import com.miplata.kotlin.nucleo.Paseos
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.ViajeMarcado
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/* 🎡 La guía de paseos con GPS. Mientras está prendida, mira dónde están una vez por minuto (con la pantalla apagada también),
   se da cuenta de en qué paseo están y avisa a dónde podrían ir después. Lo que decide qué decir está en nucleo/Guia.kt.
   Los avisos salen en la pantalla bloqueada y como cartel arriba de cualquier app. Todo anda sin internet, menos el mapa de "Cómo llegar".
   Guardado en prefs "guia": avisos (prendió la guía), on (GPS andando), e (estado de la guía), lat, lon, t, pie (texto fijo). */
class GuiaPaseos : Service(), LocationListener {
    private var lm: LocationManager? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        canales(this)
        /* si Android la cortó y la quiere revivir solo, no la deja usar el GPS: se avisa para que la prendan con un toque */
        val pudo = runCatching {
            ServiceCompat.startForeground(this, ID_FIJO, fija(this), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        }.isSuccess && Seguimiento.tienePermiso(this)
        if (!pudo) {
            prefs(this).edit().putBoolean("on", false).apply()
            avisar(this, Guia.Aviso("📍 Se cortó la guía con GPS", "Toquen acá para prenderla de nuevo."), prende = true)
            stopSelf(); return START_NOT_STICKY
        }
        prefs(this).edit().putBoolean("on", true).apply()
        escuchar()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun escuchar() {
        val l = getSystemService(LOCATION_SERVICE) as LocationManager
        lm = l
        runCatching { l.removeUpdates(this) }
        /* una vez por minuto, aunque estén quietos: así también cuenta cuánto hace que están. "fused" además ubica adentro de un museo */
        val fuentes = if (Build.VERSION.SDK_INT >= 31 && l.hasProvider(LocationManager.FUSED_PROVIDER)) listOf(LocationManager.FUSED_PROVIDER)
            else listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        fuentes.forEach { f -> runCatching { l.requestLocationUpdates(f, 60_000L, 0f, this, Looper.getMainLooper()) } }
        fuentes.firstNotNullOfOrNull { f -> runCatching { l.getLastKnownLocation(f) }.getOrNull() }
            ?.takeIf { System.currentTimeMillis() - it.time < 3 * 60_000 }?.let { onLocationChanged(it) }
    }

    override fun onLocationChanged(l: Location) {
        if (l.hasAccuracy() && l.accuracy > 120f) return
        if (LocalTime.now().hour !in HORAS) { apagar(this); return }
        val p = prefs(this)
        val antes = ultimo(this)
        val kmh = if (l.hasSpeed() && l.speed > 0) l.speed * 3.6 else antes?.takeIf { l.time - it.third in 1_000..10 * 60_000 }
            ?.let { com.miplata.kotlin.nucleo.NaftaRuta.km(it.first, it.second, l.latitude, l.longitude) / ((l.time - it.third) / 3_600_000.0) } ?: 0.0
        p.edit().putString("lat", l.latitude.toString()).putString("lon", l.longitude.toString()).putLong("t", l.time).apply()
        mirar(this, kmh)
    }

    @Deprecated("Android viejo")
    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    override fun onDestroy() { runCatching { lm?.removeUpdates(this) }; super.onDestroy() }

    /** El viaje que se está haciendo y su plan. */
    class Plan(val v: Vacaciones, val lista: List<Paseos.Paseo>, val dias: List<Paseos.Dia>) {
        fun turnos(hoy: LocalDate): List<Paseos.Turno> = runCatching {
            val n = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(v.fechaIda), hoy).toInt() + 1
            dias.firstOrNull { it.dia == n }?.turnos }.getOrNull().orEmpty()
        val dirAloj: String get() { val c = v.destino.substringBefore(',').trim(); val a = v.alojDir.trim(); return if (a.isEmpty() || a.contains(c, true)) a else "$a, $c" }
        /** Solo el día que llegan y antes del check-in. Si el alojamiento no tiene ubicación guardada, se mide desde el centro. */
        fun espera(ahora: LocalDateTime): Guia.Espera? {
            val tope = Paseos.minutos(Paseos.CHECK_IN)
            if (ahora.toLocalDate().toString() != v.fechaIda || ahora.hour * 60 + ahora.minute >= tope) return null
            val c = lista.first { it.nombre == Paseos.HASTA_EL_CHECK_IN.first() }.punto!!
            return if (v.alojLat != 0.0) Guia.Espera(tope, v.alojLat, v.alojLon, dirAloj) else Guia.Espera(tope, c.lat, c.lon, dirAloj)
        }
        val eventos by lazy { Guia.eventos(dias, v.fechaIda, v.dias) }
        fun esAhora(hoy: String) = v.fechaIda.isNotEmpty() && hoy >= v.fechaIda && (v.fechaVuelta.isEmpty() || hoy <= v.fechaVuelta)
    }

    companion object {
        const val ABRIR = "guia"
        private const val ID_FIJO = 4210
        private const val ID_AVISO = 4211
        private const val FIJO = "guia_fija"
        private const val AVISO = "guia_avisos"
        private val HORAS = 5..22   // de 5 a 23: el día que viajan se puede prender al salir
        /** Tocaron una notificación: la pantalla va a Paseos. */
        val abrirPaseos = mutableStateOf(false)

        fun prefs(ctx: Context) = ctx.getSharedPreferences("guia", Context.MODE_PRIVATE)
        fun avisos(ctx: Context) = prefs(ctx).getBoolean("avisos", false)
        fun prendida(ctx: Context) = prefs(ctx).getBoolean("on", false)
        fun estado(ctx: Context) = Guia.Estado.desde(prefs(ctx).getString("e", null)).en(Fechas.hoy())
        private fun guardar(ctx: Context, e: Guia.Estado) = prefs(ctx).edit().putString("e", e.aJson().toString()).apply()
        private fun ultimo(ctx: Context): Triple<Double, Double, Long>? = prefs(ctx).let { p ->
            val la = p.getString("lat", null)?.toDoubleOrNull(); val lo = p.getString("lon", null)?.toDoubleOrNull()
            if (la == null || lo == null) null else Triple(la, lo, p.getLong("t", 0L)) }

        /** El viaje compartido manda, aunque en la pantalla esté abierto uno de prueba. null = para ese destino no hay paseos. */
        fun plan(ctx: Context): Plan? = runCatching {
            val o = Datos(ctx).crudo
            val codigo = ctx.getSharedPreferences("compartir", Context.MODE_PRIVATE).getString("codigo", "") ?: ""
            val v = ViajeMarcado.viaje(o, codigo) ?: Vacaciones.desde(o)
            Paseos.para(v.destino).takeIf { it.isNotEmpty() }?.let { l ->
                val dias = Paseos.itinerario(v, Datos(ctx).sacados(v.fechaIda))
                /* si un día van en auto, los lugares de ese día se buscan y se indican en auto */
                val delPlan = dias.flatMap { it.paseos }.associateBy { it.nombre }
                Plan(v, l.map { delPlan[it.nombre] ?: it }, dias) }
        }.getOrNull()

        /** Prende la guía: los avisos por hora quedan para todo el viaje; el GPS, solo en los días del viaje. */
        fun prender(ctx: Context) {
            prefs(ctx).edit().putBoolean("avisos", true).apply()
            canales(ctx); AvisosGuia.programar(ctx); arrancar(ctx)
        }
        fun apagarTodo(ctx: Context) { prefs(ctx).edit().putBoolean("avisos", false).apply(); AvisosGuia.programar(ctx); apagar(ctx) }

        /** Prende el GPS. Tiene que haber una pantalla de la app a la vista (lo pide Android). */
        fun arrancar(ctx: Context) {
            if (!Seguimiento.tienePermiso(ctx) || LocalTime.now().hour !in HORAS || plan(ctx)?.esAhora(Fechas.hoy()) != true) return
            runCatching { androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, GuiaPaseos::class.java)) }
        }
        fun apagar(ctx: Context) {
            prefs(ctx).edit().putBoolean("on", false).apply()
            AvisosGuia.cancelarEstadia(ctx)
            runCatching { ctx.stopService(Intent(ctx, GuiaPaseos::class.java)) }
            runCatching { gestor(ctx).cancel(ID_FIJO) }
        }

        /** Con el último lugar conocido, ve si hay algo para avisar. */
        fun mirar(ctx: Context, kmh: Double) {
            val pl = plan(ctx) ?: return
            val (la, lo, _) = ultimo(ctx) ?: return
            val ahora = LocalDateTime.now(); val minuto = ahora.hour * 60 + ahora.minute
            val antes = estado(ctx)
            val (e, a) = if (!Guia.enLaZona(pl.lista, la, lo)) antes to null
                else Guia.paso(antes, pl.lista, pl.turnos(ahora.toLocalDate()), la, lo, ahora.dayOfWeek.value, minuto, kmh, pl.espera(ahora))
            guardar(ctx, e)
            if (a != null) avisar(ctx, a)
            /* por si el teléfono se duerme quieto: una alarma para cuando se cumpla el rato en ese lugar */
            val aca = pl.lista.firstOrNull { it.nombre == e.lugar }?.punto
            if (aca != null && e.sugerido.isEmpty()) {
                val falta = e.desde + (if (e.llego) aca.minutos else Guia.PARA_LLEGAR) - minuto
                AvisosGuia.estadia(ctx, falta.coerceAtLeast(1))
            } else AvisosGuia.cancelarEstadia(ctx)
            refrescar(ctx)
        }

        /** "¿Y ahora?" / "Otra idea": lo pide la persona, contesta ya mismo. */
        fun otraIdea(ctx: Context) {
            val pl = plan(ctx) ?: return
            val u = ultimo(ctx)?.takeIf { System.currentTimeMillis() - it.third < 20 * 60_000 }
            if (u == null) { avisar(ctx, Guia.Aviso("📍 Todavía no sé dónde están", "Esperen un minuto al aire libre y prueben de nuevo.")); return }
            if (!Guia.enLaZona(pl.lista, u.first, u.second)) { avisar(ctx, Guia.Aviso("📍 Todavía no están por Viña", "Cuando lleguen a la zona les digo a dónde ir.")); return }
            val ahora = LocalDateTime.now()
            val (e, a) = Guia.otra(estado(ctx), pl.lista, pl.turnos(ahora.toLocalDate()), u.first, u.second, ahora.dayOfWeek.value, ahora.hour * 60 + ahora.minute, pl.espera(ahora))
            guardar(ctx, e); AvisosGuia.cancelarEstadia(ctx); avisar(ctx, a); refrescar(ctx)
        }

        /** Marcar o desmarcar a mano que ya fueron. */
        fun marcar(ctx: Context, nombre: String, fui: Boolean) { val e = estado(ctx); 
            val ahora = LocalTime.now()
            /* si dicen que no fueron y siguen ahí, el rato vuelve a contar desde cero */
            guardar(ctx, if (fui) e.copy(hechos = e.hechos + nombre) else e.copy(hechos = e.hechos - nombre, descartados = e.descartados - nombre,
                desde = if (e.lugar == nombre) ahora.hour * 60 + ahora.minute else e.desde)); refrescar(ctx) }

        /** Un aviso de prueba, igual a los de verdad: "están en el Muelle Vergara, un viernes a las 16:30". */
        fun probar(ctx: Context) {
            val l = Paseos.para("Viña del Mar"); val muelle = l.first { it.nombre == "Muelle Vergara" }
            val (_, a) = Guia.siguiente(Guia.Estado(lugar = muelle.nombre), l, Paseos.itinerario("Viña del Mar", 5).first { it.dia == 5 }.turnos, muelle.punto!!.lat, muelle.punto!!.lon, 5, 16 * 60 + 30)
            avisar(ctx, a.copy(texto = "PRUEBA, como si estuvieran en el Muelle Vergara. ${a.texto}"))
        }

        private fun gestor(ctx: Context) = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        fun canales(ctx: Context) {
            /* el fijo va sin sonido pero con importancia normal: los "silenciosos" se pueden esconder en la pantalla bloqueada */
            gestor(ctx).createNotificationChannel(NotificationChannel(FIJO, "Guía de paseos prendida", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Dónde están y a dónde ir después"; setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
            gestor(ctx).createNotificationChannel(NotificationChannel(AVISO, "A dónde ir ahora", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Los avisos de la guía: suenan y salen arriba de cualquier app"; enableVibration(true); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
        }

        private fun abrir(ctx: Context, prende: Boolean) = PendingIntent.getActivity(ctx, if (prende) 21 else 20,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(ABRIR, true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        private fun mapa(ctx: Context, p: Paseos.Paseo, aPie: Boolean, codigo: Int, enAuto: Boolean = false) = PendingIntent.getActivity(ctx, codigo,
            Intent(Intent.ACTION_VIEW, Uri.parse(Guia.camino(p, aPie, enAuto))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun avisar(ctx: Context, a: Guia.Aviso, prende: Boolean = false) {
            if (!AvisoVolver.tienePermiso(ctx)) return
            canales(ctx)
            val n = NotificationCompat.Builder(ctx, AVISO).setSmallIcon(R.drawable.ic_mono)
                .setContentTitle(a.titulo).setContentText(a.texto).setStyle(NotificationCompat.BigTextStyle().bigText(a.texto))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true).setContentIntent(abrir(ctx, prende))
            a.destino?.let { n.addAction(0, "🗺️ Cómo llegar", mapa(ctx, it, a.aPie, 22, a.enAuto)) }
            if (a.destino != null && prendida(ctx)) n.addAction(0, "Otra idea", AvisosGuia.pi(ctx, AvisosGuia.OTRA))
            runCatching { gestor(ctx).notify(ID_AVISO, n.build()) }
        }

        fun refrescar(ctx: Context) { if (prendida(ctx)) runCatching { gestor(ctx).notify(ID_FIJO, fija(ctx)) } }

        private fun fija(ctx: Context): Notification {
            val e = estado(ctx); val l = plan(ctx)?.lista.orEmpty()
            val aca = l.firstOrNull { it.nombre == e.lugar }; val sigue = l.firstOrNull { it.nombre == e.sugerido }
            val n = NotificationCompat.Builder(ctx, FIJO).setSmallIcon(R.drawable.ic_mono)
                .setContentTitle(if (aca != null) "📍 Están en: ${aca.nombre}" else "📍 Guía de paseos prendida")
                .setContentText(if (e.sugerido == Guia.ALOJAMIENTO) "Ahora: 🏠 al alojamiento" else if (sigue != null) "Después: ${sigue.icono} ${sigue.nombre}" else if (aca != null) "En un rato les digo cómo seguir." else "Les aviso cuando estén cerca de algo lindo.")
                .setOngoing(true).setOnlyAlertOnce(true).setSilent(false).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).setContentIntent(abrir(ctx, false))
                .addAction(0, "¿A dónde vamos?", AvisosGuia.pi(ctx, AvisosGuia.OTRA))
            sigue?.punto?.let { p -> val u = ultimo(ctx); n.addAction(0, "🗺️ Cómo llegar", mapa(ctx, sigue, u == null || Guia.viaje(p, u.first, u.second).second, 23)) }
            return n.addAction(0, "Apagar", AvisosGuia.pi(ctx, AvisosGuia.APAGAR)).build()
        }
    }
}

/** ⏰ Los avisos por hora (andan con el GPS apagado y la app cerrada) y los botones de las notificaciones. Siempre queda programado solo el próximo. */
class AvisosGuia : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val app = ctx.applicationContext
        runCatching {
            when (i.action) {
                OTRA -> GuiaPaseos.otraIdea(app)
                APAGAR -> GuiaPaseos.apagar(app)
                PRUEBA -> GuiaPaseos.probar(app)
                ESTADIA -> if (GuiaPaseos.prendida(app)) GuiaPaseos.mirar(app, 0.0)
                HORA -> { alaHora(app, i.getLongExtra("t", 0L)); programar(app) }
                else -> {   // reinició el teléfono, se actualizó la app o cambió la hora
                    if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) GuiaPaseos.prefs(app).edit().putBoolean("on", false).apply()
                    programar(app)
                }
            }
        }
    }

    private fun alaHora(ctx: Context, t: Long) {
        if (!GuiaPaseos.avisos(ctx) || System.currentTimeMillis() - t > 30 * 60_000) return   // llegó tarde: ya no sirve
        val pl = GuiaPaseos.plan(ctx) ?: return
        val con = GuiaPaseos.prendida(ctx)
        pl.eventos.filter { milis(it.cuando) == t && Guia.avisarPorHora(it, GuiaPaseos.estado(ctx), con) }
            .forEach { ev -> if (ev.turno != null || ev.checkIn || !con) GuiaPaseos.avisar(ctx, Guia.avisoDe(ev, GuiaPaseos.estado(ctx).hechos, pl.dirAloj), prende = !con && !ev.checkIn) }
    }

    companion object {
        const val OTRA = "guia.OTRA"; const val APAGAR = "guia.APAGAR"; const val PRUEBA = "guia.PRUEBA"
        private const val HORA = "guia.HORA"; private const val ESTADIA = "guia.ESTADIA"
        private fun milis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        fun pi(ctx: Context, accion: String, t: Long = 0L): PendingIntent = PendingIntent.getBroadcast(ctx, 30, Intent(ctx, AvisosGuia::class.java).setAction(accion).putExtra("t", t),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun poner(ctx: Context, cuando: Long, que: PendingIntent) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val justa = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            runCatching { if (justa) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, que) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, que) }
        }

        /** Deja puesta la alarma del próximo aviso del plan (o ninguna, si la guía está apagada o el viaje terminó). */
        fun programar(ctx: Context) { runCatching {
            val ahora = LocalDateTime.now()
            val ev = if (GuiaPaseos.avisos(ctx)) GuiaPaseos.plan(ctx)?.eventos?.firstOrNull { it.cuando.isAfter(ahora) } else null
            if (ev == null) (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(ctx, HORA))
            else milis(ev.cuando).let { poner(ctx, it, pi(ctx, HORA, it)) }
        } }
        fun estadia(ctx: Context, minutos: Int) = poner(ctx, System.currentTimeMillis() + minutos * 60_000L + 5_000, pi(ctx, ESTADIA))
        fun cancelarEstadia(ctx: Context) { runCatching { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(ctx, ESTADIA)) } }
        /** Un aviso de prueba en 10 segundos: da tiempo a bloquear el teléfono. */
        fun probarEnUnRato(ctx: Context) = poner(ctx, System.currentTimeMillis() + 10_000, pi(ctx, PRUEBA))
    }
}
