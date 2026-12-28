package com.miplata.vacaciones

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import com.miplata.kotlin.ui.CAPTURA
import com.miplata.kotlin.ui.ModoPantalla
import com.miplata.kotlin.ui.TemaVacaciones

/** 🏖️ Mis vacaciones: una app aparte, solo para las vacaciones. */
class MainActivity : ComponentActivity() {
    private lateinit var datos: Datos
    /** 🏡 Lo que llega por Compartir → Mis vacaciones desde Airbnb, Booking… (un link o una captura) */
    private val compartido = mutableStateOf<String?>(null)

    private fun leerCompartido(i: Intent?) {
        if (i?.action == Intent.ACTION_VIEW) { i.dataString?.let { compartido.value = it }; return }
        if (i?.action != Intent.ACTION_SEND) return
        if (i.type?.startsWith("image/") == true) {
            @Suppress("DEPRECATION") val u = i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            if (u != null) { compartido.value = CAPTURA + u; return }
        }
        val t = listOfNotNull(i.getStringExtra(Intent.EXTRA_SUBJECT), i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
            .filter { it.isNotBlank() }.distinct().joinToString("\n")
        if (t.isNotBlank()) compartido.value = t
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        datos = Datos(applicationContext)
        /* 👫 Viajar de a dos: si el viaje está compartido, escucha los cambios del otro teléfono */
        Sincro.de(applicationContext, datos).arrancar()
        leerCompartido(intent)
        Pantalla.cargar(applicationContext)
        CotizacionesDelDia.programar(applicationContext)
        PreciosDelDia.programar(applicationContext)
        AvisoVolver.programar(applicationContext)
        AvisosGuia.programar(applicationContext)
        tocaronGuia(intent)
        setContent {
            val modo = Pantalla.modo
            val oscuro = when (modo) { ModoPantalla.CLARO -> false; ModoPantalla.OSCURO -> true; ModoPantalla.AUTO -> isSystemInDarkTheme() }
            /* los íconos de arriba (hora, batería) en blanco o en negro según el modo elegido */
            LaunchedEffect(oscuro, Pantalla.enElInicio) {
                val estilo = if (oscuro) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                if (Pantalla.enElInicio) enableEdgeToEdge(SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
                else enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
            }
            TemaVacaciones(modo) { App(datos, compartido) }
        }
    }

    /** 💱 Al volver a la app (por ejemplo, después de cambiar una cotización): la página de Mariela recibe las nuevas. */
    override fun onResume() {
        super.onResume()
        runCatching { datos.sincro?.subirCambio() }
        /* ⛽ el día que salen y el que vuelven, el GPS del auto se prende solo: manejando no se toca el teléfono */
        Seguimiento.arrancarSiViajan(applicationContext)
        /* 📍 la guía con GPS solo se puede prender con la app a la vista: la prende el aviso de la mañana, o vuelve si Android la cortó */
        if (prenderGuia) { prenderGuia = false; GuiaPaseos.arrancar(applicationContext) }
    }

    private var prenderGuia = false
    private fun tocaronGuia(i: Intent?) {
        if (i?.getBooleanExtra(GuiaPaseos.ABRIR, false) != true) return
        i.removeExtra(GuiaPaseos.ABRIR)
        GuiaPaseos.abrirPaseos.value = true
        prenderGuia = GuiaPaseos.avisos(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tocaronGuia(intent)
        leerCompartido(intent)
    }
}
