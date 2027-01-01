package com.miplata.kotlin.aviso

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Nucleo
import com.miplata.kotlin.ui.pesos
import java.util.Calendar
import kotlinx.serialization.json.booleanOrNull
import kotlinx.coroutines.launch

/* Aviso de la reserva: cada noche, a la hora elegida, una notificación con lo que te sobró del día
   para que lo pases a tu reserva de Mercado Pago. A diferencia de la versión web, el monto se calcula
   EN EL MOMENTO del aviso, con tus datos de ese instante: siempre es el número real. */
object AvisoReserva {
    private const val ID_NOTI = 7100
    private const val ID_PRUEBA = 7199
    const val YA_PASE = "com.miplata.kotlin.YA_PASE"

    fun hayPermiso(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun pendiente(ctx: Context, accion: String) = PendingIntent.getBroadcast(ctx, 0,
        Intent(ctx, ReceptorAviso::class.java).setAction(accion), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Programa (o cancela) el próximo aviso según los datos guardados. */
    fun programar(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pendiente(ctx, "com.miplata.kotlin.AVISO_RESERVA")
        am.cancel(pi)
        val prefs = ctx.getSharedPreferences("aviso", Context.MODE_PRIVATE)
        prefs.edit().remove("proximo").apply()
        val S = Almacen(ctx).estado ?: return
        if (!S.modoFondo || !S.resAviso) return
        val (hh, mm) = S.resHora.split(":").map { it.toIntOrNull() ?: 0 }
        val cuando = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hh); set(Calendar.MINUTE, mm); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 5_000) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, pi)
        prefs.edit().putLong("proximo", cuando).apply()
    }

    /** Cuándo suena el próximo aviso (0 = ninguno). */
    fun proximo(ctx: Context): Long = ctx.getSharedPreferences("aviso", Context.MODE_PRIVATE).getLong("proximo", 0)

    fun alarmasExactas(ctx: Context) = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Texto del aviso con los números de este momento. null = hoy no hay nada para pasar. */
    fun texto(ctx: Context): String? = datos(ctx)?.first

    /** Texto del aviso y el monto total a pasar (lo de hoy + lo que quedó de días anteriores). */
    fun datos(ctx: Context): Pair<String, Double>? {
        val S = Almacen(ctx).estado ?: return null
        val c = Nucleo.calcular(S, Fechas.hoy())
        if (!c.fondo.activo || com.miplata.kotlin.nucleo.Dique.sinDatos(S, Fechas.hoy())) return null
        val sobra = c.fondo.hoySuma
        val total = Nucleo.faltaPasar(S, c) + sobra
        if (sobra < 1) return null
        return ("Hoy te sobraron ${pesos(sobra)}. Pasalos a tu reserva de Mercado Pago" +
            (if (total - sobra >= 1) " (en total, ${pesos(total)})." else ".") +
            " Tocá \"Abrir Mercado Pago\", reservalos en Ahorro y después \"Ya lo pasé\".") to total
    }

    /** Botón "Ya lo pasé" del aviso: lo anota en la app (y en Mis cuentas pasa de Mercado Pago a la Reserva) sin abrirla. */
    fun yaLoPase(ctx: Context, monto: Double) {
        if (monto < 1) return
        Almacen(ctx).sumarPasado(monto)
        if (!hayPermiso(ctx)) return
        val n = Avisos.base(ctx, Avisos.IMPORTANTE, 1, "Mi plata · ✅ Listo", "Anotado: lo pasaste a tu reserva.", "Anotado: pasaste ${pesos(monto)} a tu reserva. En Mis cuentas ya pasó de Mercado Pago a la Reserva.")
            .setOnlyAlertOnce(true).setTimeoutAfter(15_000).build()
        ctx.getSystemService(NotificationManager::class.java).notify(ID_NOTI, n)
    }

    /* ---- Recordatorio diario: "¿Anotaste tus gastos de hoy?" ---- */
    fun programarRecordatorio(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 3, Intent(ctx, ReceptorAviso::class.java).setAction("com.miplata.kotlin.RECORDATORIO"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        val S = Almacen(ctx).estado ?: return
        if (!S.crudo["recOn"].let { it is kotlinx.serialization.json.JsonPrimitive && it.booleanOrNull == true }) return
        val hora = (S.crudo["recHora"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { Regex("""\d{1,2}:\d{2}""").matches(it) } ?: "21:00"
        val (hh, mm) = hora.split(":").map { it.toInt() }
        val cuando = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hh); set(Calendar.MINUTE, mm); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 5_000) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, pi)
    }

    fun textoRecordatorio(ctx: Context): String? {
        val S = Almacen(ctx).estado ?: return null
        val c = Nucleo.calcular(S, Fechas.hoy())
        val dias = com.miplata.kotlin.nucleo.Preparar.diasSinAnotar(S, Fechas.hoy())
        if (dias >= com.miplata.kotlin.nucleo.Preparar.SIN_ANOTAR) return "Hace $dias días que no anotás. No hace falta cargar todo: poné cuánta plata tenés hoy y seguimos desde ahí."
        return if (c.gastoHoy == 0.0) "¿Anotaste tus gastos de hoy? Todavía no cargaste nada. ${com.miplata.kotlin.ui.textoQuedaHoy(c.quedaHoy)}."
        else "¿Anotaste todo lo de hoy? Llevás ${pesos(c.gastoHoy)} y ${com.miplata.kotlin.ui.textoQuedaHoy(c.quedaHoy, mayus = false)}."
    }

    fun mostrar(ctx: Context, cuerpo: String, prueba: Boolean = false, recordatorio: Boolean = false, monto: Double = 0.0) {
        if (!hayPermiso(ctx)) return
        val b = Avisos.base(ctx, Avisos.IMPORTANTE, 1, if (prueba) "Mi plata · Prueba de aviso" else if (recordatorio) "¿Anotaste lo de hoy?" else "Mi plata · A tu reserva",
            if (prueba) "Así te va a llegar cada noche." else if (recordatorio) "Dos toques y listo: así el número de mañana es real." else "Hoy te sobró plata: pasala a tu reserva antes de que se gaste.", cuerpo)
        /* El aviso de la reserva trae dos botones: abrir Mercado Pago y "Ya lo pasé" (anota sin abrir la app) */
        if (!recordatorio && (monto >= 1 || prueba)) {
            val mp = ctx.packageManager.getLaunchIntentForPackage(com.miplata.kotlin.ui.MercadoPago.PAQUETE)
                ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=${com.miplata.kotlin.ui.MercadoPago.PAQUETE}"))
            b.addAction(0, "Abrir Mercado Pago", PendingIntent.getActivity(ctx, 2, mp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
            if (!prueba) b.addAction(0, "✅ Ya lo pasé", PendingIntent.getBroadcast(ctx, 3,
                Intent(ctx, ReceptorAviso::class.java).setAction(YA_PASE).putExtra("monto", monto),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        val n = b.build()
        ctx.getSystemService(NotificationManager::class.java).notify(if (prueba) ID_PRUEBA else if (recordatorio) 7001 else ID_NOTI, n)
    }

    fun probar(ctx: Context) {
        val S = Almacen(ctx).estado
        val sobra = S?.let { val c = Nucleo.calcular(it, Fechas.hoy()); if (c.fondo.activo) c.fondo.hoySuma else c.quedaHoy } ?: 0.0
        mostrar(ctx, "Así te va a llegar cada noche. Hoy te sobran ${pesos(maxOf(0.0, sobra))}.", prueba = true)
    }
}

class ReceptorAviso : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            "com.miplata.kotlin.AVISO_RESERVA" -> AvisoReserva.datos(ctx)?.let { (t, m) -> AvisoReserva.mostrar(ctx, t, monto = m) }
            AvisoReserva.YA_PASE -> {
                AvisoReserva.yaLoPase(ctx, intent.getDoubleExtra("monto", 0.0))
                val fin = goAsync()
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    runCatching { com.miplata.kotlin.widget.Widget.actualizar(ctx) }; fin.finish()
                }
                return
            }
            "com.miplata.kotlin.RECORDATORIO" -> AvisoReserva.textoRecordatorio(ctx)?.let { AvisoReserva.mostrar(ctx, it, recordatorio = true) }
            else -> if (AvisoCobro.esAccion(intent.action)) runCatching { AvisoCobro.alRecibir(ctx, intent.action) }
                else if (AvisoTaller.esAccion(intent.action)) runCatching { AvisoTaller.alRecibir(ctx, intent.getStringExtra("tipo")) }
                else if (Avisos.esAccion(intent.action)) runCatching { Avisos.alRecibir(ctx, intent) }
        }
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) runCatching { Avisos.ponerseAlDia(ctx) }   // lo que se perdió con el teléfono apagado
        Avisos.programarTodo(ctx)                                                                      // los que siguen
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) com.miplata.kotlin.widget.Burbuja.reanudar(ctx)
    }
}
