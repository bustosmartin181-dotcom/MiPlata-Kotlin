package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.*

/* ---------- PIN ---------- */
@Composable
fun CampoPin(valor: String, alCambiar: (String) -> Unit, etiqueta: String) {
    OutlinedTextField(valor, { alCambiar(it.filter(Char::isDigit).take(8)) }, Modifier.fillMaxWidth(), label = { Text(etiqueta) },
        singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        textStyle = LocalTextStyle.current.copy(fontSize = 22.sp, textAlign = TextAlign.Center, letterSpacing = 6.sp))
}

@Composable
fun PantallaBloqueo(error: String?, alProbar: (String) -> Unit) {
    val k = LocalColores.current
    var pin by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(k.fondo).padding(32.dp), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Mis cosas", fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = k.verde)
        Spacer(Modifier.height(20.dp))
        CampoPin(pin, { pin = it }, "Ingresá tu PIN")
        error?.let { Text(it, color = k.rojo, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { alProbar(pin); pin = "" }, Modifier.fillMaxWidth().height(52.dp)) { Text("Entrar") }
    }
}

@Composable
fun HojaPin(hayPin: Boolean, alCerrar: () -> Unit, alGuardar: (actual: String, nuevo: String) -> String?, alQuitar: (actual: String) -> String?) {
    val k = LocalColores.current
    var actual by remember { mutableStateOf("") }
    var nuevo by remember { mutableStateOf("") }
    var repetir by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Hoja(alCerrar, if (hayPin) "Cambiar PIN" else "Poner PIN") {
        if (hayPin) CampoPin(actual, { actual = it }, "PIN actual")
        CampoPin(nuevo, { nuevo = it }, "PIN nuevo (4 a 8 números)")
        CampoPin(repetir, { repetir = it }, "Repetilo")
        error?.let { Text(it, color = k.rojo, fontSize = 14.sp) }
        Button(onClick = {
            error = when { nuevo.length < 4 -> "El PIN tiene que tener al menos 4 números."; nuevo != repetir -> "Los PIN no coinciden."
                else -> alGuardar(actual, nuevo) }
        }, Modifier.fillMaxWidth().height(52.dp)) { Text("Guardar PIN") }
        if (hayPin) TextButton(onClick = { error = alQuitar(actual) }, Modifier.fillMaxWidth(),
            colors = ButtonDefaults.textButtonColors(contentColor = k.rojo)) { Text("Quitar PIN (escribí el actual arriba)") }
        Text("Si te olvidás el PIN, la única forma de entrar es desinstalar y recuperar una copia. Guardá copias seguido.", fontSize = 12.sp, color = k.suave)
    }
}


/** ✅ Pagado (gasto importante o plan): ¿con qué lo pagaste? Baja esa cuenta en Mis cuentas.
    `alElegir(medio, monto)`: medio = "mp", "ef" o null (solo marcar, sin tocar las cuentas). */
