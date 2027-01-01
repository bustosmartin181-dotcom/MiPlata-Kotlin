package com.miplata.kotlin.aviso

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.miplata.kotlin.MainActivity
import com.miplata.kotlin.R
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.datos.MEDIO_MP
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Recordatorios
import com.miplata.kotlin.ui.PasoAviso
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/* 🔔 Cómo salen todos los avisos: suenan, aparecen encima de cualquier app y se ven con el teléfono bloqueado.
   Y los recordatorios de lo que falta hacer (Recordatorios decide cuáles y cuándo), con "Ya lo hice" y "En 1 hora". */
object Avisos {
    /* la importancia de un canal no se puede subir después de creado: por eso son canales nuevos */
    const val IMPORTANTE = "importante_2"
    const val TALLER = "taller_2"
    private val VIEJOS = listOf("reserva", "cobro", "ledebo", "taller")
    const val EXTRA_IR = "irA"
    private const val SUENA = "com.miplata.kotlin.RECUERDA"
    private const val HECHO = "com.miplata.kotlin.RECUERDA_HECHO"
    private const val LUEGO = "com.miplata.kotlin.RECUERDA_LUEGO"
    private const val PRUEBA = "com.miplata.kotlin.RECUERDA_PRUEBA"
    fun esAccion(a: String?) = a == SUENA || a == HECHO || a == LUEGO || a == PRUEBA

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("recuerda", Context.MODE_PRIVATE)
    private fun fecha(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
    private fun ms(d: LocalDateTime) = d.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun canales(ctx: Context) {
        VIEJOS.forEach { runCatching { nm(ctx).deleteNotificationChannel(it) } }
        fun canal(id: String, nombre: String, que: String) = nm(ctx).createNotificationChannel(NotificationChannel(id, nombre, NotificationManager.IMPORTANCE_HIGH).apply {
            description = que; enableVibration(true); vibrationPattern = longArrayOf(0, 300, 150, 300); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
        canal(IMPORTANTE, "Lo que no se te puede pasar", "Cobro, ahorro, cuentas, cuotas, lo de Mariela y tus recordatorios")
        canal(TALLER, "Compras del taller", "A la hora del desayuno y la merienda del taller")
    }

    /** ¿Se pueden ver los montos en la pantalla bloqueada? */
    fun conMontos(ctx: Context) = Recordatorios.config(Almacen(ctx).crudo).montos

    /** El aviso base: urgente, público y con el texto sin montos si así se eligió. */
    fun base(ctx: Context, canal: String, id: Int, titulo: String, corto: String, conMontos: String, ir: String? = null): NotificationCompat.Builder {
        canales(ctx)
        val texto = if (conMontos(ctx)) conMontos else corto
        val abrir = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (ir != null) putExtra(EXTRA_IR, ir) }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(ctx, canal).setSmallIcon(R.drawable.ic_noti).setContentTitle(titulo).setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto)).setContentIntent(abrir).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
    }
    fun mostrar(ctx: Context, canal: String, id: Int, titulo: String, corto: String, conMontos: String = corto, ir: String? = null) {
        if (AvisoReserva.hayPermiso(ctx)) nm(ctx).notify(id, base(ctx, canal, id, titulo, corto, conMontos, ir).build())
    }

    fun alarma(ctx: Context, cuando: Long, p: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, p)
    }

    /** Vuelve a programar todos los avisos de la app. No usar en el hilo de la pantalla. */
    @Synchronized fun programarTodo(ctx: Context) {
        runCatching { AvisoReserva.programar(ctx) }
        runCatching { AvisoReserva.programarRecordatorio(ctx) }
        runCatching { AvisoCobro.programar(ctx) }
        runCatching { AvisoTaller.programar(ctx) }
        runCatching { programar(ctx) }
    }

    /* ---------- Lo que falta hacer ---------- */

    private fun idDe(clave: String) = 7400 + (clave.hashCode() and 0x3ff)
    private fun suena(ctx: Context) = PendingIntent.getBroadcast(ctx, 51, Intent(ctx, ReceptorAviso::class.java).setAction(SUENA), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun pospuestos(ctx: Context): Map<String, LocalDateTime> = prefs(ctx).all.mapNotNull { (k, v) -> if (k.startsWith("p:") && v is Long) k.drop(2) to fecha(v) else null }.toMap()

    fun programar(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java); val p = suena(ctx); am.cancel(p)
        val pr = prefs(ctx); val ahora = System.currentTimeMillis()
        if (!pr.contains("hasta")) pr.edit().putLong("hasta", ahora).apply()
        val l = Almacen(ctx).crudo?.let { Recordatorios.lista(it, fecha(ahora)) }.orEmpty()
        /* lo que ya se hizo desde la app deja de estar a la vista */
        val viejos = pr.getStringSet("a_la_vista", emptySet()).orEmpty(); val sigue = viejos.filter { v -> l.any { it.clave == v } }.toSet()
        if (sigue.size != viejos.size) { (viejos - sigue).forEach { nm(ctx).cancel(idDe(it)) }; pr.edit().putStringSet("a_la_vista", sigue).apply() }
        val cuando = Recordatorios.proximo(l, fecha(ahora), pospuestos(ctx)) ?: return
        alarma(ctx, ms(cuando), p)
    }

    /** Muestra lo que tocaba desde la última vez (si el teléfono estuvo apagado, también lo que se perdió). */
    fun ponerseAlDia(ctx: Context) {
        val pr = prefs(ctx); val ahora = System.currentTimeMillis(); val desde = maxOf(pr.getLong("hasta", ahora), ahora - 2 * 86_400_000L)
        val l = Almacen(ctx).crudo?.let { Recordatorios.lista(it, fecha(ahora)) }.orEmpty()
        val tocan = Recordatorios.tocan(l, fecha(desde), fecha(ahora), pospuestos(ctx))
        val ed = pr.edit().putLong("hasta", ahora)
        pospuestos(ctx).filter { ms(it.value) <= ahora }.keys.forEach { ed.remove("p:$it") }
        if (!AvisoReserva.hayPermiso(ctx)) { ed.apply(); return }
        tocan.forEach { a ->
            fun boton(accion: String, n: Int) = PendingIntent.getBroadcast(ctx, idDe(a.clave) * 2 + n, Intent(ctx, ReceptorAviso::class.java).setAction(accion)
                .putExtra("clave", a.clave).putExtra("hecho", a.hecho), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val b = base(ctx, IMPORTANTE, idDe(a.clave), a.titulo, a.corto, a.conMontos, when { a.clave == "cuentas" || a.clave == "dudas" || a.clave.startsWith("item") -> "mes"; a.clave.startsWith("propio") -> "avisos"; else -> null })
            if (a.hecho.isNotEmpty()) b.addAction(0, when { a.hecho.startsWith("item") -> "Ya lo pagué"; a.hecho.startsWith("pase") -> "Ya lo pasé"; else -> "Ya lo hice" }, boton(HECHO, 0))
            b.addAction(0, "En 1 hora", boton(LUEGO, 1))
            nm(ctx).notify(idDe(a.clave), b.build())
        }
        if (tocan.isNotEmpty()) ed.putStringSet("a_la_vista", pr.getStringSet("a_la_vista", emptySet()).orEmpty() + tocan.map { it.clave })
        ed.apply()
    }

    fun alRecibir(ctx: Context, i: Intent) {
        val clave = i.getStringExtra("clave") ?: ""
        when (i.action) {
            SUENA -> ponerseAlDia(ctx)
            LUEGO -> { prefs(ctx).edit().putLong("p:$clave", System.currentTimeMillis() + 3_600_000L).apply(); nm(ctx).cancel(idDe(clave)) }
            HECHO -> { hacer(Almacen(ctx), clave, i.getStringExtra("hecho") ?: ""); nm(ctx).cancel(idDe(clave)) }
            PRUEBA -> mostrar(ctx, IMPORTANTE, 7198, "Así te voy a avisar", "Si lo ves con el teléfono bloqueado, quedó perfecto.")
        }
    }
    /** "Ya lo hice" desde el aviso, sin abrir la app. Si el gasto cambió de lugar en la lista, no toca nada. */
    private fun hacer(a: Almacen, clave: String, hecho: String) {
        val que = hecho.substringBefore(':'); val n = hecho.substringAfter(':')
        when (que) {
            "pase" -> n.toDoubleOrNull()?.let { a.sumarPasado(it) }
            "item" -> { val k = n.toIntOrNull() ?: return; val x = a.estado?.items?.getOrNull(k) ?: return
                if (!x.p && clave == "item:$k:${x.n}") a.marcarPagado(k, true, MEDIO_MP, x.a) }
            "propio" -> n.toLongOrNull()?.let { id -> a.cambiarTodo { Recordatorios.hecho(it, id, Fechas.hoy()) } }
        }
    }

    fun probar(ctx: Context) = alarma(ctx, System.currentTimeMillis() + 10_000, PendingIntent.getBroadcast(ctx, 52,
        Intent(ctx, ReceptorAviso::class.java).setAction(PRUEBA), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))

    /* ---------- Los permisos del teléfono ---------- */

    private fun abrir(ctx: Context, vararg l: Intent) { l.firstOrNull { runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false) } }
    private fun sinAhorro(ctx: Context) = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    /** Lo que tiene que estar prendido en el teléfono para que un aviso llegue siempre. */
    @SuppressLint("BatteryLife")
    fun pasos(ctx: Context, pedirPermiso: () -> Unit): List<PasoAviso> {
        canales(ctx)
        val app = Uri.parse("package:" + ctx.packageName)
        val detalles = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
        val deApp = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        val permiso = AvisoReserva.hayPermiso(ctx) && nm(ctx).areNotificationsEnabled()
        val canal = nm(ctx).getNotificationChannel(IMPORTANTE)
        val visible = canal != null && canal.importance >= NotificationManager.IMPORTANCE_HIGH && canal.lockscreenVisibility != Notification.VISIBILITY_SECRET
        return listOfNotNull(
            PasoAviso("Dejar que te avise", "Tocá el botón y después \"Permitir\".", permiso, "Permitir avisos") { if (AvisoReserva.hayPermiso(ctx)) abrir(ctx, deApp, detalles) else pedirPermiso() },
            PasoAviso("Que se vea encima de todo", "Se abre el ajuste del teléfono: dejá prendido el sonido, \"Mostrar como emergente\" y \"Pantalla de bloqueo\".", visible, "Abrir el ajuste") {
                abrir(ctx, Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, IMPORTANTE), deApp) },
            if (Build.VERSION.SDK_INT < 31) null else PasoAviso("Que llegue a la hora justa", "Prendé \"Permitir alarmas y recordatorios\".", AvisoReserva.alarmasExactas(ctx), "Abrir el ajuste") {
                abrir(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app), detalles) },
            PasoAviso("Que Samsung no la duerma", "El teléfono apaga las apps que usás poco, y ahí se pierden los avisos. Tocá el botón y después \"Permitir\".", sinAhorro(ctx), "No dormir la app") {
                abrir(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), detalles) },
        )
    }
}
