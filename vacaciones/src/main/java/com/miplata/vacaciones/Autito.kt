package com.miplata.vacaciones

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

/* 📍 El GPS para el autito de la ruta: dónde está el teléfono y a qué hora lo dijo. No necesita señal de internet. */

class Fijo(val lat: Double, val lon: Double, /** La hora del GPS (ms). */ val t: Long)

/** Dónde están, en vivo mientras la pantalla está abierta. Arranca con lo último que marcó el seguimiento. null = todavía no se sabe. */
@SuppressLint("MissingPermission")
@Composable
fun rememberFijo(permiso: Boolean): State<Fijo?> {
    val ctx = LocalContext.current
    val estado = remember { mutableStateOf(Seguimiento.ultimo(ctx)?.let { Fijo(it.first, it.second, it.third) }) }
    DisposableEffect(permiso) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        fun tomar(l: Location) {
            /* los puntos muy dudosos (de las antenas, a más de 300 m) harían saltar el autito */
            if (l.hasAccuracy() && l.accuracy > 300f || l.time < (estado.value?.t ?: 0L)) return
            estado.value = Fijo(l.latitude, l.longitude, l.time)
        }
        val oyente = LocationListener { tomar(it) }
        if (permiso && lm != null) listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { p ->
            runCatching { lm.getLastKnownLocation(p)?.let(::tomar) }
            runCatching { if (lm.isProviderEnabled(p)) lm.requestLocationUpdates(p, 3_000L, 5f, oyente, Looper.getMainLooper()) }
        }
        onDispose { runCatching { lm?.removeUpdates(oyente) } }
    }
    return estado
}
