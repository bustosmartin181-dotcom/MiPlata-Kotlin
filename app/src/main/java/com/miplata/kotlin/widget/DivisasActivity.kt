package com.miplata.kotlin.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* La ventanita del botón flotante: el conversor "¿Cuánto me sale?" encima de la app donde estabas.
   No muestra ni cambia nada de tu plata, por eso no pide el PIN. */
class DivisasActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val e = runCatching { Almacen(applicationContext).estado }.getOrNull()
        val moneda = e?.let { Vacaciones.desde(it.crudo).moneda }?.takeIf { it != "ARS" } ?: "USD"
        setContent {
            TemaMiPlata(e?.color ?: "violeta", e?.tema ?: "auto") {
                var cot by remember { mutableStateOf(cotizacionesGuardadas(applicationContext)) }
                var buscando by remember { mutableStateOf(false) }
                var aviso by remember { mutableStateOf<String?>(null) }
                val alcance = rememberCoroutineScope()
                fun actualizar() {
                    buscando = true; aviso = null
                    alcance.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Divisas.bajar(Fechas.hoy()) } }
                        buscando = false
                        r.onSuccess { cot = it; guardarCotizaciones(applicationContext, it) }.onFailure { aviso = it.message }
                    }
                }
                LaunchedEffect(Unit) { if (cot?.fecha != Fechas.hoy()) actualizar() }
                Hoja({ finish() }, "Convertir un precio", accion = { TextButton(onClick = { finish() }) { Text("Cerrar") } }) {
                    ConversorDivisas(cot, moneda, buscando, aviso, alActualizar = { actualizar() },
                        alCargarAMano = { cot = it; guardarCotizaciones(applicationContext, it) })
                    if (Burbuja.prendida(applicationContext)) TextButton(onClick = { Burbuja.poner(applicationContext, false); finish() }, Modifier.fillMaxWidth()) { Text("Apagar el botón flotante") }
                }
            }
        }
    }
    override fun onStart() { super.onStart(); ServicioBurbuja.actual?.esconder(true) }
    override fun onStop() { super.onStop(); ServicioBurbuja.actual?.esconder(false); if (!isChangingConfigurations) finish() }
}
