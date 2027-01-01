package com.miplata.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miplata.kotlin.nucleo.*
import kotlinx.serialization.json.*

/* ---------- Resumen para compartir ---------- */
@Composable
fun HojaResumen(texto: String, alCerrar: () -> Unit, alCompartir: (String) -> Unit, alWhatsApp: (String) -> Unit, alCopiar: (String) -> Unit) {
    var t by remember { mutableStateOf(texto) }
    Hoja(alCerrar, "Resumen para compartir") {
        Subtitulo("Podés editar el texto antes de enviarlo.")
        OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), minLines = 8)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { alWhatsApp(t) }, Modifier.weight(1f)) { Text("WhatsApp") }
            OutlinedButton(onClick = { alCompartir(t) }, Modifier.weight(1f)) { Text("Compartir…") }
        }
        TextButton(onClick = { alCopiar(t) }) { Text("Copiar") }
    }
}

/* ---------- Aviso: hace días que no guardás una copia ---------- */
@Composable
fun TarjetaAvisoCopia(dias: Int?, alGuardar: () -> Unit, alAutomatica: () -> Unit, alMasTarde: () -> Unit) {
    val k = LocalColores.current
    Tarjeta(color = k.verdeClaro) {
        Text(if (dias == null) "💾 Todavía no guardaste ninguna copia" else "💾 Hace $dias días que no guardás una copia", fontWeight = FontWeight.Bold, color = k.texto)
        Subtitulo("Si se rompe o perdés el teléfono, con una copia recuperás todo. Lo más cómodo: activá la copia automática.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = alAutomatica, Modifier.weight(1f)) { Text("Automática") }
            OutlinedButton(onClick = alGuardar, Modifier.weight(1f)) { Text("Guardar ahora") }
        }
        TextButton(onClick = alMasTarde) { Text("Más tarde") }
    }
}

/* ---------- Cierre nocturno: copias internas de cada noche ---------- */
@Composable
fun TarjetaCierres(copias: List<String>, alRestaurar: (Int) -> Unit) {
    val k = LocalColores.current
    var confirmar by remember { mutableStateOf<Int?>(null) }
    Tarjeta {
        Titulo("Cierre nocturno")
        Subtitulo("Cada noche la app congela el día y guarda una copia interna (las últimas 14). Si algo salió mal, volvé a como estaba al cierre de un día.")
        if (copias.isEmpty()) Text("Todavía no hay cierres guardados.", color = k.suave, fontSize = 14.sp)
        copias.withIndex().reversed().take(7).forEach { (i, iso) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Cierre del ${Fechas.nombreDia(Fechas.dia(iso))} ${Fechas.diaYMes(iso)}", Modifier.weight(1f), color = k.texto)
                TextButton(onClick = { confirmar = i }) { Text("Restaurar") }
            }
        }
    }
    confirmar?.let { i -> AlertDialog(onDismissRequest = { confirmar = null }, title = { Text("¿Restaurar?") },
        text = { Text("Se vuelve al estado del cierre del ${Fechas.diaYMes(copias[i])}. Lo que anotaste después se pierde (salvo que tengas una copia).") },
        confirmButton = { TextButton(onClick = { confirmar = null; alRestaurar(i) }) { Text("Restaurar") } },
        dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } }) }
}

/* ---------- Novedades por versión ---------- */
val NOVEDADES = listOf(
    "15.1" to listOf("🛍️ GOcuotas: todas las compras juntas, cada una con su nombre, su cuota y su vencimiento. Avisa dos días antes y el mismo día",
        "⚙️ Los Ajustes, a un toque desde el dique", "0️⃣ Si te quedaste sin plata, todo en $0 hasta que cobres, sin números inventados",
        "📥 Un link puede traer tus datos listos: se suman sin tocar lo que ya pusiste", "✏️ Lo de una sola vez también se cambia en la lista del mes"),
    "15.0" to listOf("🌊 Mi plata nueva, con El dique: en cada cobro el ahorro sale primero, antes de repartir el sueldo en los días. El dique es tu fondo de ahorro de siempre (la Reserva), ahora con un objetivo",
        "💧 Cobro: el sueldo como un río. Movés cuánto separar y ves al toque cuánto te queda por día. También lo que se paga una sola vez",
        "📋 Los gastos del mes ya vienen puestos: cambiás montos, sacás o agregás, antes y después de cobrar. Si no sabés un monto, lo marcás a confirmar",
        "🔔 Que no se me pase: avisos con el teléfono bloqueado y encima de cualquier app, para el cobro, el ahorro, lo que vence y lo que vos quieras",
        "⚡ Más liviana: guarda y calcula mucho menos en cada toque",
        "🧾 Gastos: poné cualquier gasto en cuotas sabiendo solo cuántas son y cuándo es la última. Cuando termina, esa plata puede ir sola al dique",
        "🚦 Topes por rubro: lo que se pasa queda en rojo", "📅 El año: cuánto vas a tener mes por mes",
        "🧩 Lo de antes (Hoy, Plan, Días, Ajustes, taller, súper, sueldo…) está en Todo lo demás, arriba a la derecha del dique"),
    "14.11" to listOf("💸 Mi aguinaldo → Pasar al dinero del mes: elegís cuánto pasás (ej.: \$60.000) y se suma a tus días hasta el cobro. El resto queda aparte",
        "🔄 Después de Empezar de hoy, la plata que sumás a tus días (como la del aguinaldo) ahora sí sube lo que podés gastar por día"),
    "14.10" to listOf("🔄 Empezar de hoy (Accesos rápidos): si dejaste de anotar, ponés cuánta plata tenés hoy y la app arranca de cero hasta el cobro: te dice si te alcanza y cuánto podés gastar por día. El historial no se borra"),
    "14.9" to listOf("🇨🇱 Peajes de todo Chile: al calcular la ruta, la app busca qué plazas de peaje cruza tu camino (ubicación del MOP, tarifas 2026) y las suma. Si alguna no tiene precio en la lista, te lo avisa"),
    "14.8" to listOf("🛣️ Peajes a Viña del Mar / Valparaíso: Las Cuevas, Panquehue, Las Vegas y Lateral Quillota (y Guardia Vieja a la vuelta). Si no hay lista para tu camino, te lo dice en vez de dejarlo vacío"),
    "14.7" to listOf("🏡 Links de HomeToGo (también los cortos home.tg): la app toma la fecha de llegada, las noches y los huéspedes"),
    "14.6" to listOf("🧮 En el resumen del viaje, cada gasto dice de dónde sale (km, litros y precio; noches × precio; por día × días…), y también va en el informe de WhatsApp", "🏡 Si tocás Compartir y falta el precio del alojamiento, te avisa y te deja leerlo de una captura o cargarlo antes de mandar"),
    "14.5" to listOf("🧾 Panel del viaje con plata en vez de porcentajes: cuánto sale el alojamiento, la comida y la nafta. Si falta el precio del alojamiento o de la nafta, te lo avisa", "⛽ Si no encuentra el precio de la súper, pone uno estimado de Mendoza para que la nafta nunca quede en \$0", "💰 Con pocos días para salir, te dice cuánto juntar por semana", "🏡 El alojamiento de Cozycozy ya no aparece como \"¡Hola! Mira lo que he encontrado…\""),
    "14.4" to listOf("📤 Compartir un viaje: dentro de cada viaje (en el panel y en El resumen) hay un botón para mandarlo por WhatsApp con todo: total, en qué se va la plata, combustible, peajes uno por uno, plata para allá, dólares a comprar y lo que es estimado"),
    "14.3" to listOf("🛣️ Vacaciones a Chile: la lista de peajes del camino uno por uno (Argentina y Chile), en pesos chilenos y en pesos, con la fecha de los precios",
        "⛽ La nafta se separa: la argentina hasta la frontera y la bencina chilena el resto, cada una con su precio",
        "💵 Cada gasto en pesos con impuestos y, entre paréntesis, los dólares que tenés que comprar",
        "📊 Resumen del viaje como en Mi sueldo: cada rubro con su porcentaje, el total, los dólares a comprar y el promedio por día"),
    "14.2" to listOf("💱 El botón flotante ¿Cuánto me sale? ahora viene prendido: la primera vez que abrís la app te pide el permiso de Android y listo. Si no lo querés, se apaga en Ajustes → Botón flotante o desde el aviso"),
    "14.1" to listOf("💱 Botón flotante ¿Cuánto me sale?: queda encima de cualquier app (Airbnb, Booking…), lo tocás y ves el precio en pesos. Se prende en Ajustes → Botón flotante",
        "🏡 En Vacaciones, el alojamiento se puede cargar en dólares, y si tenés el total (ej: 250 por 5 noches) la app saca cuánto es por noche",
        "💡 Guía de gastos para Chile: si no sabés cuánto se gasta en comida y salidas, elegís Cuidando, Normal o Dándose gustos"),
    "14.0" to listOf("💱 Conversor mejorado: compara llevar dólares y cambiarlos allá, la tarjeta pagada en dólares y la tarjeta en pesos (+30%), y te marca la que conviene",
        "✏️ Las cotizaciones quedan a la vista: el dólar del banco y cuánto te dan por dólar en la casa de cambio de allá. Las tocás y se recalcula todo",
        "⇅ También al revés: escribí tus pesos y mirá para cuántos pesos chilenos (o reales…) te alcanza"),
    "13.9" to listOf("🧳 Varios viajes posibles en Vacaciones: arriba del panel están tus viajes; con \"＋ Otro viaje\" armás uno nuevo sin perder el anterior, con \"Copiar\" comparás variantes del mismo y con un toque cambiás de uno a otro"),
    "13.8" to listOf("🏖️ Vacaciones con panel del viaje: al abrirla ves cuántos días faltan, el total y todo de un vistazo (ruta, gastos, frontera y cómo pagarlo)",
        "💱 Cambio de divisas: escribí un precio en pesos chilenos, reales, dólares o euros y mirá cuánto te sale en pesos con tarjeta (+30%), pagando con dólares y en dólares",
        "🇨🇱 Los gastos de allá se pueden cargar en la moneda del lugar: la app los pasa a pesos con el cambio de hoy"),
    "13.7" to listOf("📦 Ícono nuevo de Mis cosas: una caja violeta con tus cosas. Los widgets, el PIN y la bienvenida ya dicen Mis cosas",
        "💜 Color nuevo por defecto: violeta (lo cambiás cuando quieras en Ajustes → Apariencia)"),
    "13.6" to listOf("🏷️ La app ahora se llama \"Mis cosas\" en el teléfono. La parte de la plata sigue siendo Mi plata",
        "🗜️ Modo compacto (Ajustes → Apariencia): todo un poco más chico y con menos espacio, entra más en la pantalla",
        "🧩 Secciones de la app (Ajustes): apagá lo que no usás (Mi sueldo, Vacaciones, Taller, Mercado Pago…) y desaparece de Hoy, Plan y Accesos rápidos. No se borra nada",
        "📊 Resumen del período: al empezar el período nuevo te muestra cuánto gastaste, cuánto te quedó, en qué se fue y tus días sin gastar. Queda en Plan → Período anterior",
        "🛟 Si la app se cierra sola, al volver a abrirla te ofrece compartir el detalle del error"),
    "13.5" to listOf("🗂️ Copias diarias en el teléfono (Ajustes → Copias de seguridad): cada día se guarda cómo estaban tus datos, los últimos 7 días, y con \"Volver\" regresás a ese día",
        "🔎 Buscador en Gastos y entradas: tocá la lupa y buscá por nombre, categoría, persona o monto (nafta, Juan, 1500). Te muestra cuántos son y cuánto suman",
        "🔐 La clave de Gemini ahora se guarda cifrada y ya no viaja en la copia de Google del teléfono (si cambiás de teléfono, la volvés a pegar)"),
    "13.4" to listOf("📸 Reajustar con MP (Accesos rápidos): elegís hasta 10 capturas de Mercado Pago (saldo, reservas, actividad), te muestra lo que no anotaste, te pregunta si tenés efectivo y deja tus cuentas igual que MP",
        "🤒 Marca \"Enfermo (con certificado)\" en el calendario de Mi sueldo: el sueldo se cuenta igual y te muestra cuánto podría bajar el refrigerio",
        "🎯 Calibrado con tus recibos de julio y octubre: día 31 según las horas de ese día, refrigerio por 23,5 de 24 días y las escalas de marzo-abril y mayo-junio 2026",
        "🎯 Calibrado con tu recibo de octubre: Adic. art. 45 = 5,83 % del básico y \"Día 31 al 50 %\" en los meses de 31 días. La cuenta de octubre da igual al recibo",
        "🍽️ Refrigerio en vacaciones: si no sabés si te lo descuentan, Mi sueldo te muestra los dos casos y planea con el peor",
        "📋 Escalas salariales en Mi sueldo: vienen cargadas agosto-octubre y noviembre-diciembre 2026 (5ª categoría). Cada mes usa su escala y tu fila de antigüedad (en mayo 2027 pasás a \"más de 20\" solo)",
        "🟣 Mi sueldo también en Accesos rápidos (Hoy). Con ✏️ Ordenar movés los botones con ◀ ▶ y queda guardado",
        "📎 Arriba de Mi sueldo: subí la foto del diagrama, el recibo o solo la cifra que cobraste",
        "🧾 Mi sueldo (en Plan): un calendario donde marcás tu diagrama: domingos al 100 %, feriados trabajados, vacaciones y francos. Con \"Repetir domingo por medio\" se pintan solos",
        "🔵 Vacaciones de un día a otro (aunque pasen de mes): si pisan un domingo o feriado, te avisa cuántas horas extra se cayeron",
        "💵 Cuánto vas a cobrar ese mes y qué día (4º día hábil), con el plus vacacional, y el aguinaldo estimado",
        "📄 Escaneás el recibo de sueldo (foto o galería): lee el neto y el remunerativo, guarda la foto y compara con la cuenta",
        "🔁 Se lo debo al mes: anotás lo que sacaste de la plata del mes y lo devolvés con el aguinaldo, repartido en los días que quedan",
        "📸 Pasar fotos HEIF a JPG: elegís varias y quedan en Galería › Mi plata. Las fotos del recibo se pasan a JPG solas"),
    "13.3" to listOf("🛒 La Lista del súper se mudó a una app aparte: \"Súper de casa\" (página web que se instala desde un link, la misma para vos y Mariela)",
        "💰 Allá está la Caja del súper con la plata de los dos: las compras se descuentan de ahí, ya no de Mi plata",
        "📦 En Accesos rápidos, \"Súper de casa\" pasa tus productos y precios guardados a la app nueva y la abre"),
    "13.2" to listOf("📈 Mis precios (en la Lista del súper): cada vez que escaneás el ticket, se guarda el precio de cada producto con la fecha. Así ves cuánto salía cada cosa el mes pasado",
        "↑↓ Al lado de cada producto, una flechita: en rojo si subió y en verde si bajó, comparado con el último precio del mes anterior",
        "🪟 Después de escanear salta una ventanita con los precios guardados y lo que subió o bajó",
        "🧮 \"Esta lista ≈ $…\": cuánto te sale la lista Para comprar con los últimos precios (y cuántos no tienen precio todavía)"),
    "13.1" to listOf("📦 Lista del súper: cada producto dice cuántos hay y cómo viene: \"2 paquetes de 1 kg\", \"1 botella de 1,5 L\"; si no queda nada, \"No hay\"",
        "✍️ Se entiende cómo lo escribas: \"arroz 2 paquetes de 1 kg\", \"arroz 1kg\" o \"2 arroz 1 kg\". En ⋮ editás \"Cómo viene\" y \"De cuánto\" por separado"),
    "13.0" to listOf("🛒 Lista del súper (en Accesos rápidos de Hoy): \"Para comprar\" y \"Hay en casa\" con cantidades. Cuando algo se acaba, tocás \"Se acabó\" y pasa a la lista con lo que compraste la última vez (lo cambiás con − y +)",
        "👥 Compartida con Mariela: le mandás el link por WhatsApp, ella lo guarda como app y los dos ven la misma lista al momento",
        "📷 Escanear ticket: sacás foto a la hoja del súper, la app lee cada producto con su precio y lo une con tu lista (lo que corregís lo aprende)",
        "✅ Terminé la compra: lo tildado pasa a \"Hay en casa\" y se abre la ventanita para anotar el gasto del súper con el total del ticket"),
    "12.9" to listOf("💰 Mis planes: en Editar elegís dónde guardás la plata del plan (ej. una cuenta \"Radiador\"). Al pagarlo sale de esa cuenta, y si lo descartás te pregunta si la devolvés a Mercado Pago",
        "🧾 Mis cuentas: la plata de los planes activos que todavía no pagaste ya no aparece como \"entrada que faltaba\""),
    "12.8" to listOf("🤖 IA: si un modelo de Gemini llegó a su límite gratis, la app prueba con los otros antes de rendirse (cada uno tiene su propio cupo)",
        "🧮 \"Estimar con IA\": si se agotaron las búsquedas en internet del día, la IA estima igual con lo que sabe y te avisa que no buscó"),
    "12.7" to listOf("🏡 Vacaciones: \"Buscar el más barato en todos los sitios\" abre Booking, Airbnb, Trivago, Despegar, AlquilerArgentina y Turismo oficial ya filtrados: cabañas y deptos para 2, en pesos, del más barato",
        "🐶 \"Viajamos con mascota\": busca solo lugares que acepten mascotas",
        "📅 \"¿Qué día salís?\": con la fecha, los sitios muestran precios reales (la vuelta se calcula con los días)",
        "🤖 \"Que la IA busque las 6 más baratas\": lista de cabañas y deptos ordenada por precio, con \"Ver\" y \"Usar este precio\""),
    "12.6" to listOf("🔎 Vacaciones: al escribir el destino van apareciendo los lugares posibles y elegís el correcto (queda con ✓)",
        "📍 \"Salgo desde donde estoy ahora\": la app usa la ubicación del teléfono para saber de dónde salís",
        "🤖 \"Estimar con IA\": busca precios actuales en internet y estima comida y salidas por día, alojamiento por noche (para 2 personas, gastando normal), peajes y precio de la súper. Con \"Usar estos valores\" se cargan solos",
        "⛽ Los precios de la súper de la base oficial se usan si tienen menos de 60 días (igual que precionafta.com.ar)"),
    "12.5" to listOf("⛽ Precio de la súper en tu camino: al calcular los km, la app busca en la base oficial de la Secretaría de Energía las estaciones que quedan sobre tu ruta y pone el promedio de la súper (con de cuándo es el dato)",
        "⚠️ Si la base no responde o el dato tiene más de 30 días, te avisa y cargás el precio a mano (o tocás \"Usar igual\")"),
    "12.4" to listOf("📍 Vacaciones: escribís a dónde vas y en la calculadora de nafta tocás \"Calcular los km\": la app mide la ruta sola (con internet) y te muestra el lugar que encontró para que lo confirmes",
        "🚗 La calculadora ya viene con tu Fiat Duna: 18,1 km por litro (≈ 5,5 litros cada 100 km); lo podés cambiar",
        "🔎 Botones para buscar alojamiento en el destino: Turismo (los registrados en la dirección de turismo), Booking y Airbnb, siempre en pesos argentinos",
        "💰 Presupuesto: ponés cuánto querés gastar y te dice si te sobra o te falta, hasta cuánto puede costar la noche de alojamiento y cuántas noches te alcanzan"),
    "12.3" to listOf("💵 Período nuevo: lo que te sobró del período (saldo previo) lo calcula y lo pone la app sola; si querés, tocás Corregir",
        "📅 El botón manual de Período nuevo también pone la fecha del próximo cobro de verdad (con el cobro automático prendido)",
        "🧮 Para el próximo período: al pie, el Total de cuentas, los planes que dejaste para el mes que viene (uno por uno, en negrita) y el Total a pagar el mes que viene (cuentas + planes)"),
    "12.2" to listOf("🗓️ Fin de mes (Ajustes): elegís \"Los últimos N días antes de cobrar\" o \"Desde el día N del mes\" (en febrero arranca el último día)",
        "🪟 \"¿Lo repartís en los días que quedan?\": elegís si te pregunta En todos los gastos de esos días, Solo en los grandes (los que pasan lo que te queda del día) o Sin preguntar (se reparten todos)",
        "🔧 Arreglos: ahora reparte también sin el fondo de ahorro, y \"Mañana vas a tener\" ya resta la parte que le toca a mañana",
        "📅 En Días ves la parte que le toca a cada día: \"Compra (29/11): $1.200 de $6.000\""),
    "12.1" to listOf("🤝 Plata por adelantado: si un compañero del taller te pasa plata por Mercado Pago sin tener pedido, queda a su favor (no suma a tu día). Cuando anotás su pedido, se descuenta solo. En el aviso tenés \"No, es para mí\" por si era otra cosa",
        "🪟 Si tocás \"Me lo pagaron\" y esa persona ya te había pasado plata por Mercado Pago (anotada sola), te pregunta \"¿Es este pago?\" para no contarla dos veces"),
    "12.0" to listOf("💰 ¿Cuándo cobrás? (Ajustes): prendés \"Cobro automático\" y la app sabe sola qué día cobrás cada mes (4º día hábil, contando feriados)",
        "🪟 Ese día, a la hora del depósito (15:30), salta la ventanita \"¡Período nuevo! ¿Cuál es tu sueldo nuevo?\" y arranca el período con las fechas ya puestas. Con \"Todavía no depositaron\" te vuelve a preguntar en una hora",
        "🔔 Si tenés la app cerrada, te llega una notificación",
        "🎁 Aguinaldo: desde el 18/12 (y el 30/6), cada día hábil a la misma hora, \"¿Te depositaron el aguinaldo?\" hasta que lo cargues",
        "📅 Los feriados que se repiten (fijos, Carnaval y Semana Santa) se calculan solos para cualquier año"),
    "11.30" to listOf("🎯 Mis planes rediseñado: el tilde activa el plan. Arriba ves la suma de los tildados y abajo los grupos Este mes, Para el mes que viene, Sin tildar (ideados) y Ya pagados (plegado y en gris)",
        "🪟 Al tildar salta una ventanita que te dice cómo te queda la base del día. En los últimos días antes de cobrar te pregunta si lo dejás para el mes que viene: se activa solo cuando cobrás",
        "💸 \"Ya lo pagué\" en cada plan tildado (con la ventanita de Transferencia o Efectivo)",
        "🧹 Hoy más limpio: se sacaron las líneas \"Faltan N días · base del día\" y \"Con tus planes sin tildar\""),
    "11.27" to listOf("🚗✈️ Vacaciones: en el Viaje elegís Auto o Avión. Con avión ponés los pasajes; con auto se abre la calculadora de nafta (km, km por litro, precio del litro y peajes)",
        "🏖️ Vacaciones (en Plan): una ventanita para simular los gastos del viaje (días, viaje, alojamiento, comida, salidas, imprevistos)",
        "✅ Con \"Cargar\" entra como UN solo gasto importante del período. Si lo pagás con aguinaldo o ahorro, tu límite de cada día no cambia",
        "💰 Mi aguinaldo (en Plan, aparece en diciembre, enero, junio y julio): cargás lo que cobraste, lo repartís en partes y usás cada parte como gasto del mes o sumándola a tus días. Las vacaciones se descuentan de la parte \"Vacaciones\""),
    "11.18" to listOf("🍞 \"Repartir lo que me sobra\" ahora es una función aparte (Ajustes), ya no está dentro del Fondo de ahorro: anda con el fondo prendido o apagado",
        "📅 Elegís \"Todo el mes\" (desde el cobro) o \"Desde un día\" (por ejemplo, desde el 15 para llegar mejor a las fiestas)"),
    "11.17" to listOf("🎯 Mis planes: al empezar el período nuevo, los planes cumplidos se borran solos (te avisa cuáles se cumplieron)"),
    "11.16" to listOf("🔧 Arreglo: cuando Mercado Pago dice \"De Gustavo …\" (con D mayúscula), la app leía \"Mercado Pago\" como nombre",
        "🎂 Si te paga alguien que te debe (del taller o una deuda con su nombre en la nota, ej.: \"Tortas Gustavo Lemus\"), lo toma como pago de su pedido. Acepta una letra distinta (Lemus / Lemos)",
        "🧩 Pago a cuenta: si te paga menos de lo que debe, se descuenta y en \"Me deben\" queda lo que falta"),
    "11.15" to listOf("💚 Neobanco va siempre en verde menta, aunque tengas elegido otro color (antes con Argentina se veía celeste)",
        "🧾 \"Te quedan\" debajo de cada gasto ahora es tu plata en cuentas (Mis cuentas), no la del día",
        "💡 Idea de Mariela: en la tarjeta grande, en vez de \"Presupuesto\" dice \"En cuentas\" y baja con cada gasto"),
    "11.14" to listOf("🏦 Estilo nuevo \"Neobanco\" (Ajustes → Apariencia → Estilo visual): verde menta, letra Plus Jakarta Sans y tarjetas con borde finito; en oscuro, negro con verde neón",
        "🧾 Saldo corrido: debajo de cada gasto ves cuánto te queda del día (\"Te quedan \$19.700\"); si te pasaste, en rojo",
        "📅 En Días, cada día tiene su etiqueta de color: Te queda, Sobró o Te pasaste"),
    "11.13" to listOf("📈 Cuando cambia la tasa, vale desde ese día: los días que ya pasaron no se recalculan (como en Mercado Pago)"),
    "11.12" to listOf("💰 Plata que te entra: cuando Mercado Pago te avisa que te transfirieron, Mi plata la anota sola (Ajustes → Plata que te entra; hay que darle permiso una vez)",
        "🤝 Si es un compañero que te debe del taller, marca cobrado lo que te debía en \"Me deben\"",
        "📆 A los de \"Repartir siempre\" (ej.: Mariela) se les reparte la plata en los días que quedan; a los demás se les suma a tu día",
        "↩️ Te deja un aviso de lo que anotó, con \"Deshacer\"",
        "🛑 No anota solo lo tuyo (pasar plata del banco), lo de la empresa ni nada de más de \$150.000 (sueldo, aguinaldo)"),
    "11.11" to listOf("📈 Tasa de Mercado Pago automática: la app baja sola la TNA de Mercado Fondo (datos de la CNV) y actualiza el \"Rinde %\". Se apaga si escribís la tasa a mano (Ajustes → Rendimiento)"),
    "11.10" to listOf("🔧 Arreglo: al sacar del fondo o pagar algo, Mis cuentas sumaba otra vez todo el rendimiento estimado del mes (Mercado Pago y Reserva quedaban con plata de más)"),
    "11.9" to listOf("🐷 Sacar del fondo: nueva opción \"La reparto en los días que quedan del mes\". La plata se divide en partes iguales entre hoy y el resto del período, y te muestra cuánto más tenés por día"),
    "11.8" to listOf("🐷 Fondo + objetivo por día: si te toca $21.000 y tu objetivo es $15.000, los $6.000 de diferencia van al fondo todos los días, más lo que no gastes (antes quedaban sueltos)",
        "🧮 Calculadora en \"Mi objetivo por día\": escribí o mové la barrita con la cifra que quieras y ves cuánto ahorrarías antes de usarla"),
    "11.7" to listOf("👥 Taller por persona: en Gastos y entradas, una tarjeta por compañero con todo lo que pidió en el día (aunque hayas pagado en dos negocios)",
        "🧾 Cada tarjeta muestra cuánto pagó en efectivo 💵, por transferencia 📲, cuánto debe ⏳ y lo que tiene a favor 🤝",
        "👆 Tocándola se abre su ficha: el detalle, \"Me entregó plata\" y el cobro por WhatsApp"),
    "11.6" to listOf("💵+📲 Parte y parte: si te pagó una parte en efectivo y otra por transferencia, ponés cuánto de cada una",
        "✏️ Tocando algo ya cobrado podés corregir cómo te pagó (los que marcaste antes dicen \"tocá para decir cómo\")"),
    "11.5" to listOf("💵 \"Me entregó\": anotás con cuánto te pagó cada compañero y si fue en efectivo o transferencia",
        "🤝 Plata a favor: si te da $1000 por algo de $800 y no tenés vuelto, le quedan $200 a favor y se le descuentan solos en lo próximo que pida. Si no se los vas a devolver, tocá \"Me lo dejo yo\" y pasan a ser tuyos",
        "🥐 En el desayuno, cada compañero tiene \"Me entregó plata\" para cuando te da la plata antes de comprar",
        "👛 Mis cuentas trae siempre la cuenta Efectivo, para cargar lo que tenés en la billetera",
        "🧾 En los movimientos se ve cómo te pagaron: \"me pagó en efectivo 💵\", \"por transferencia 📲\" o \"queda a su favor 🤝\""),
    "11.4" to listOf("💵 Efectivo aparte de Mercado Pago: al anotar elegís \"Pagué con\" Mercado Pago o Efectivo, y en Mis cuentas aparece la cuenta Efectivo",
        "🤝 \"Me lo pagaron\" pregunta cómo te pagó (transferencia o efectivo) y cuánto te dio: si te dio de más te dice el vuelto; si te dio de menos, lo que falta sigue en Me deben"),
    "11.3" to listOf("💚 Sección Cobrar (en los accesos rápidos de Hoy): le compraste algo a un compañero, lo anotás y le sale el WhatsApp con el mensaje listo",
        "🏦 El mensaje de cobro va solo con tu alias: la transferencia no tiene comisión"),
    "11.2" to listOf("📲 Cobrar por WhatsApp: en \"Me deben\", un toque y sale el mensaje con cuánto te debe, de qué y tu alias","🛒 Taller: pagar por partes. Tildá lo de un negocio (las tortas, la fruta…) y pagás solo eso; a cada uno se le cobra lo suyo",
        "↩️ Taller: la lista sigue después de pagar, con \"Pagar lo que falta\" y \"Deshacer\""),
    "11.1" to listOf("💰 Los rendimientos de Mercado Pago se suman solos a Mis cuentas cada día (y una diferencia chica muestra \"Casi coincide\")",
        "🔁 Taller: \"Siempre lo mismo\" en cada muchacho, su pedido aparece solo todos los días (destildable)",
        "💳 Un solo botón: Anotar y pagar con Mercado Pago, con los botones fijos encima del teclado"),
    "11.0" to listOf("🎙️ Charlar en vivo con tu plata: en \"Preguntale a tu plata\" hablás con Gemini como en una llamada, te contesta con voz y lo podés interrumpir",
        "📶 Arreglado: la inteligencia artificial ya no dice \"sin internet\" cuando sí hay",
        "💳 Anotar y pagar con Mercado Pago: anota el gasto, copia el monto y te abre Mercado Pago para transferir o pagar",
        "🔔 El aviso de la reserva trae botones: \"Abrir Mercado Pago\" y \"✅ Ya lo pasé\" (lo anota sin abrir la app)",
        "🐷 Fondo y reserva: si cargás tu Reserva en Mis cuentas, la app se fija ahí cuánto falta pasar. Arreglada la \"Diferencia con la app\" cuando sacabas plata del fondo (se restaba dos veces)",
        "💬 La IA ahora sabe cuánta plata deberías tener en Mercado Pago, y si tarda podés cancelar la pregunta",
        "🛒 Taller: botón TOTAL PEDIDOS arriba del desayuno / merienda, abre la lista para el negocio de un toque"),
    "10.9" to listOf("🧩 Hoy en bloques, como el panel de tu Samsung: el grande con lo que te queda hoy, los chiquitos de a dos y accesos rápidos (Anotar, Dictar, Mercado Pago, Mis planes, Preguntale a tu plata y Compartir)",
        "Tocá ✏️ arriba para ordenarlos: flechitas para subir o bajar, ⊖ para ocultar y ⊕ para volver a agregar. La app recuerda cómo los dejaste",
        "Plan y Días también tienen ✏️ para ordenar sus tarjetas",
        "Cada bloque tiene una línea fina del color del tema en el borde, para ver bien sus límites (se apaga en Ajustes → Apariencia)"),
    "10.8" to listOf("🎯 Mis planes (en Plan): anotá los gastos que tenés en mente, como arreglar el auto o una compra grande",
        "Con ❌ no tocan tu plata. Con ✅ se descuentan como un gasto prioritario, repartidos entre los días que quedan desde hoy",
        "Se pueden pagar en varios meses: cada período se descuenta una cuota, hasta que el plan queda cumplido",
        "Marcá Pendiente o Pagado igual que en los gastos importantes",
        "Si todavía no sabés cuánto sale, guardalo con el monto vacío (\"Monto a definir\") y activalo cuando lo sepas",
        "En Plan, \"Pagar al cobrar\", \"Mis planes\" y \"Metas de ahorro\" se pliegan tocando el título, y la app recuerda cómo las dejaste"),
    "10.7" to listOf("✨ Bienvenida nueva en 6 pantallas, como la Mi plata original: Bienvenido, Así funciona, Tu plata tu decisión, ¿De dónde viene tu plata?, Gastos importantes y ¡Listo!",
        "Las pantallas entran deslizando y se van llenando de a poco; los números corren hasta su valor",
        "🎬 La demo automática recorre las 6 pantallas (ya no se queda quieta en la primera)",
        "💚 En Hoy queda siempre a mano el botón flotante \"Ayudá al creador\", con brillo y latido: al tocarlo se abre el cartel (también aparece en la demo)",
        "Dejándolo apretado lo movés a donde quieras de la pantalla, y la app se acuerda del lugar",
        "Al tocarlo, el cartel sale creciendo desde el corazón, como una ventana, y al cerrarlo vuelve a achicarse hacia él",
        "🎬 Y después muestra las buenas funciones: Mis cuentas con Mercado Pago, Me deben, fondo de ahorro con rendimiento, la reserva, pagar con Mercado Pago, los colores 🇦🇷 y una pantalla final con todo lo demás",
        "En Hoy, el número grande y la barra se mueven cuando anotás un gasto"),
    "10.6" to listOf("🎤 El widget \"Dictar gasto\" escucha ahí mismo, sin abrir ventanas: el aro del micrófono se ilumina con tu voz y abajo se escribe lo que decís",
        "Después de anotar, tocando el texto del widget lo deshacés",
        "El micrófono del widget de siempre (el del +) también escucha ahí mismo y se ilumina"),
    "10.5" to listOf("🎤 Micrófono propio, como el del teclado Samsung: un aro de luz que late con tu voz y lo que decís se va escribiendo. Ya no se abre la ventanita de Google",
        "La primera vez te pide permiso para usar el micrófono"),
    "10.4" to listOf("🎤 Widget nuevo \"Mi plata · Dictar gasto\": tocás el micrófono, decís \"2800 negocio Telma\" y se anota solo, con Deshacer y Editar",
        "El widget de siempre ahora muestra el micrófono también cuando es cuadrado (2×2)",
        "El dictado entiende mejor: \"2 mil 800\", \"2.800 pesos\" y deja el detalle prolijo (\"Negocio de la Telma\")"),
    "10.3" to listOf("🎬 Demo automática para grabar videos: se escribe sola, con cuenta regresiva y frases (Ajustes → Modo demo → Reproducir)",
        "La demo muestra el aviso de IPC del alquiler y calcula el aumento",
        "La app ahora se llama Mi plata: así figura en el cajón de aplicaciones, el widget y los archivos",
        "💚 Burbuja \"Ayudá al creador\": brilla un ratito (como mucho una vez por día) y al tocarla se convierte en el cartel para colaborar, con corazones y fondo borroso"),
    "10.2" to listOf("Mis cuentas: cada gasto que anotás baja solo el saldo de Mercado Pago (y cada entrada lo sube)",
        "\"Ya pasé a la reserva\" desde Ajustes también mueve la plata de Mercado Pago a la Reserva",
        "Si te olvidaste un gasto, lo anotás desde Mis cuentas sin descontarlo dos veces"),
    "10.1" to listOf("Temas de colores (incluido Argentina 🇦🇷) y modo claro/oscuro", "Copia automática en un solo archivo (también en Drive)",
        "Pagar al cobrar con botón de Mercado Pago y Detalles", "IPC para pagos que se actualizan cada 6 meses", "Exportar a Excel y PDF, resumen para compartir",
        "Recordatorio diario, ocultar montos, cierre nocturno y modo demo"),
    "10.0" to listOf("Mi plata hecha de nuevo, nativa de Android (Kotlin)", "Mismas cuentas que Mi plata, comprobadas con miles de casos",
        "Widget con ventanita para anotar sin abrir la app", "Fondo de ahorro, aviso nocturno de la reserva, cuentas, metas, objetivo, PIN"),
)

@Composable
fun TarjetaNovedades() {
    val k = LocalColores.current
    var abierta by remember { mutableStateOf(false) }
    Tarjeta {
        Row(verticalAlignment = Alignment.CenterVertically) { Titulo("✨ Novedades"); Spacer(Modifier.weight(1f))
            TextButton(onClick = { abierta = !abierta }) { Text(if (abierta) "Cerrar" else "Ver") } }
        if (abierta) NOVEDADES.forEach { (v, l) ->
            Text("Versión $v", fontWeight = FontWeight.SemiBold, color = k.texto)
            l.forEach { Text("• $it", fontSize = 14.sp, color = k.suave) }
        }
    }
}

/* ---------- Modo demo (datos de ejemplo para videos o capturas) ---------- */
fun estadoDemo(real: JsonObject?): JsonObject {
    val hoy = Fechas.hoy(); val n = Fechas.dia(hoy); val start = Fechas.iso(n - 11)
    val gastos = listOf(
        Triple(-11, 12500.0, "Supermercado" to "Súper"), Triple(-10, 13500.0, "Cena con amigos" to "Salidas"), Triple(-9, 2500.0, "SUBE" to "Transporte"),
        Triple(-9, 9300.0, "Almuerzo" to "Comida"), Triple(-8, 15200.0, "Supermercado" to "Súper"), Triple(-7, 8400.0, "Delivery" to "Comida"),
        Triple(-7, 3100.0, "Kiosco" to "Otro"), Triple(-6, 7100.0, "Farmacia" to "Salud"), Triple(-6, 6000.0, "Nafta" to "Transporte"),
        Triple(-5, 8800.0, "Almuerzo" to "Comida"), Triple(-5, 2900.0, "Café" to "Comida"), Triple(-4, 14400.0, "Supermercado" to "Súper"),
        Triple(-3, 3000.0, "SUBE" to "Transporte"), Triple(-3, 8900.0, "Panadería y almuerzo" to "Comida"), Triple(-2, 11200.0, "Cine" to "Salidas"),
        Triple(-1, 9400.0, "Almuerzo y café" to "Comida"))
    val ahora = System.currentTimeMillis()
    val m = mutableMapOf<String, JsonElement>(
        "demo" to JsonPrimitive(true), "bienvenida" to JsonPrimitive(true), "nombre" to JsonPrimitive("Martín"),
        "sueldo" to JsonPrimitive(620000), "previo" to JsonPrimitive(0),
        "ingresos" to JsonArray(listOf(JsonObject(mapOf("cat" to JsonPrimitive("Sueldo"), "a" to JsonPrimitive(620000))))),
        "start" to JsonPrimitive(start), "end" to JsonPrimitive(Fechas.mesSiguiente(start)),
        "items" to JsonArray(listOf("Alquiler" to 180000, "Luz" to 25000, "Internet" to 20000).map { (nn, a) ->
            val base = mutableMapOf<String, JsonElement>("n" to JsonPrimitive(nn), "a" to JsonPrimitive(a), "p" to JsonPrimitive(nn != "Internet"))
            if (nn == "Internet") base["mp"] = JsonPrimitive("mi.internet.mp")        // así se ve el botón de Mercado Pago
            if (nn == "Alquiler") base["ipc"] = JsonObject(mapOf("prox" to JsonPrimitive(hoy.take(7)), "cada" to JsonPrimitive(6), "partes" to JsonPrimitive(1)))
            JsonObject(base) }),
        "spent" to JsonArray(gastos.mapIndexed { i, (d, amt, nc) -> JsonObject(mapOf("id" to JsonPrimitive(ahora + i),
            "date" to JsonPrimitive(Fechas.iso(n + d)), "amt" to num(amt), "note" to JsonPrimitive(nc.first), "cat" to JsonPrimitive(nc.second))) }),
        "recal" to JsonNull, "ipcMig" to JsonPrimitive(1),
        "metas" to JsonArray(listOf(JsonObject(mapOf("id" to JsonPrimitive(1), "n" to JsonPrimitive("Vacaciones"), "t" to JsonPrimitive(300000), "g0" to JsonPrimitive(60000), "f" to JsonPrimitive(""))))),
    )
    listOf("tema", "color").forEach { k -> real?.get(k)?.let { m[k] = it } }
    /* Mis cuentas: el saldo de Mercado Pago coincide con la app (después cada gasto lo baja solo) */
    runCatching {
        val S = com.miplata.kotlin.nucleo.Estado.desdeJson(JsonObject(m))
        val saldo = com.miplata.kotlin.nucleo.Nucleo.calcular(S, hoy).saldo
        m["cuentas"] = JsonArray(listOf(JsonObject(mapOf("n" to JsonPrimitive("Mercado Pago"), "m" to num(Math.round(saldo * 100) / 100.0)))))
    }
    return JsonObject(m)
}
