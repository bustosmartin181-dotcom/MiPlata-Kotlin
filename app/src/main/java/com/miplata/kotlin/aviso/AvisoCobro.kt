package com.miplata.kotlin.aviso

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.nucleo.Cobro
import com.miplata.kotlin.nucleo.Fechas
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/* 💰 Aviso del cobro: el día que cobrás, a la hora del depósito, "¡Período nuevo! ¿Cuánto cobraste?".
   Y en temporada de aguinaldo, "¿Te depositaron el aguinaldo?". Al tocarla se abre la app con la ventanita. */
object AvisoCobro {
    const val SUELDO = "com.miplata.kotlin.AVISO_COBRO"
    const val AGUI = "com.miplata.kotlin.AVISO_AGUI"
    fun esAccion(a: String?) = a == SUELDO || a == AGUI

    private fun pi(ctx: Context, accion: String) = PendingIntent.getBroadcast(ctx, if (accion == SUELDO) 41 else 42,
        Intent(ctx, ReceptorAviso::class.java).setAction(accion), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun ms(dia: String, hora: String): Long {
        val (h, m) = hora.split(":").map { it.toIntOrNull() ?: 0 }
        return LocalDate.parse(dia).atTime(h.coerceIn(0, 23), m.coerceIn(0, 59)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    private fun ahoraHora() = LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }

    private fun poner(am: AlarmManager, cuando: Long, p: PendingIntent) {
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, p)
    }

    /** Programa los dos avisos (o los cancela si el cobro automático está apagado). */
    fun programar(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pS = pi(ctx, SUELDO); val pA = pi(ctx, AGUI)
        am.cancel(pS); am.cancel(pA)
        val o = Almacen(ctx).crudo ?: return
        val cfg = Cobro.config(o); if (!cfg.on) return
        val ahora = System.currentTimeMillis()
        val hoy = Fechas.hoy()
        /* Sueldo: si está pendiente (dijiste "Todavía no depositaron"), cuando termine la espera; si no, el próximo cobro */
        val espera = (o["cobroNo"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
        val pendiente = Cobro.sueldoPendiente(o, hoy, ahoraHora(), Long.MAX_VALUE) != null
        val cuandoS = when {
            pendiente && espera > ahora -> espera
            pendiente -> null                                     // ya está pendiente y avisado: se ve al abrir la app
            else -> listOf(Cobro.cobroDelMes(hoy, cfg.dia), Cobro.siguienteCobro(hoy, cfg.dia))
                .map { ms(it, cfg.hora) }.firstOrNull { it > ahora + 5_000 }
        }
        cuandoS?.let { poner(am, it, pS) }
        Cobro.proximoAvisoAgui(o, hoy, ahoraHora())?.let { d -> ms(d, cfg.hora).takeIf { it > ahora + 5_000 }?.let { poner(am, it, pA) } }
    }

    /** Suena la alarma: avisa solo si de verdad corresponde en este momento. */
    fun alRecibir(ctx: Context, accion: String?) {
        val o = Almacen(ctx).crudo ?: return
        val hoy = Fechas.hoy(); val h = ahoraHora()
        if (accion == SUELDO && Cobro.sueldoPendiente(o, hoy, h, System.currentTimeMillis()) != null)
            mostrar(ctx, 7301, "💰 ¡Período nuevo!", if (com.miplata.kotlin.nucleo.Dique.desde(o).on) "Tocá, poné cuánto te depositaron y separá tu ahorro antes de gastar." else "Hoy cobrás. ¿Cuánto te depositaron? Tocá para empezar el período nuevo.")
        if (accion == AGUI && Cobro.aguinaldoPendiente(o, hoy, h) != null)
            mostrar(ctx, 7302, "💰 ¿Te depositaron el aguinaldo?", "Tocá para cargarlo y repartirlo. Queda aparte: no se suma a tu día.")
    }

    private fun mostrar(ctx: Context, id: Int, titulo: String, cuerpo: String) = Avisos.mostrar(ctx, Avisos.IMPORTANTE, id, titulo, cuerpo)
}
