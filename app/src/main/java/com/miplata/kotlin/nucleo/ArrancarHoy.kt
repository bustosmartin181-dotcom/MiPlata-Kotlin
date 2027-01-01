package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🔄 "Empezar de hoy": cuando dejaste de anotar y no querés cargar todo lo atrasado.
   Ponés cuánta plata tenés HOY en tus cuentas (las tildadas) y la app:
   1) separa lo que ya tiene dueño: gastos importantes sin pagar, Mis planes sin pagar, el fondo de ahorro y las metas;
   2) lo que queda es lo libre para el día a día hasta el cobro;
   3) agrega un ajuste ("Arranque de hoy") para que el saldo del período sea justo eso, sin borrar nada del historial;
   4) recalibra desde hoy: lo libre se reparte en partes iguales entre los días que faltan y lo de los días pasados se olvida.
   Lo apartado (aguinaldo, vacaciones, "Se lo debo al mes") no se toca. */
object ArrancarHoy {

    const val NOTA = "Arranque de hoy"

    data class Vista(
        val tengo: Double,           // lo que hay en tus cuentas tildadas
        val fijosSinPagar: Double,   // gastos importantes que todavía no pagaste
        val planesSinPagar: Double,  // Mis planes activos sin pagar
        val fondo: Double,           // fondo de ahorro (con modo fondo) + lo apartado en metas
        val libre: Double,           // lo que queda para el día a día hasta el cobro
        val faltan: Int,             // días que faltan, contando hoy
        val porDia: Double,          // lo que te toca por día desde hoy
        val gastoHoy: Double,        // lo que ya anotaste hoy
        val ajuste: Double,          // cuánto cambia el saldo del período
        val cobro: String,           // día de cobro (fin del período)
        val enPeriodo: Boolean,      // hoy está dentro del período (si no, primero hay que empezar el período nuevo)
        val corrigeFondo: Double = 0.0, // con modo fondo y cuenta Reserva: lo que hay que sumarle al fondo para que sea lo de la reserva
    ) {
        val alcanza get() = libre >= 0
    }

    fun vista(S: Estado, c: Calculo, hoy: String, cuentas: List<Cuenta> = S.cuentas): Vista {
        val tengo = cuentas.filter { !it.excluida }.sumOf { it.m }
        val fijos = S.items.filter { !it.p }.sumOf { it.a }
        val planes = Nucleo.planesSinPagar(S.copy(cuentas = cuentas))
        val metas = S.spent.filter { it.esMeta }.sumOf { it.amt }
        val f = c.fondo
        /* Con modo fondo, si no anotabas, la app creyó que te sobraba todos los días y el fondo quedó inflado.
           Si tenés la cuenta Reserva cargada, manda lo que hay de verdad en la reserva. */
        val fondoApp = if (f.activo) f.total + (if (f.rendEnMP) f.rend else 0.0) else 0.0
        val reserva = cuentas.firstOrNull { !it.excluida && it.n.lowercase().contains("reserva") }
        val fondoReal = if (f.activo && reserva != null) reserva.m else fondoApp
        val fondo = metas + fondoReal
        val libre = tengo - fijos - planes - fondo
        val actual = if (f.activo) f.disponible else c.saldo
        val porDia = (libre + c.gastoHoy) / c.faltan.coerceAtLeast(1)
        val enPeriodo = hoy >= S.start && hoy < S.end
        return Vista(tengo, fijos, planes, fondo, libre, c.faltan, porDia, c.gastoHoy, redondear2(libre - actual), S.end, enPeriodo,
            redondear2(fondoReal - fondoApp))
    }

    /** Aplica el arranque sobre el JSON (las cuentas ya tienen que estar guardadas con lo que tenés hoy). */
    fun aplicar(o: JsonObject, hoy: String, idNuevo: Long): JsonObject {
        val S = Estado.desdeJson(o)
        val c = Nucleo.calcular(S, hoy)
        val v = vista(S, c, hoy)
        if (!v.enPeriodo) return o
        var r = o
        if (Math.abs(v.corrigeFondo) >= 1)
            r = JsonObject(r + ("fondoPrev" to num(redondear2(S.fondoPrev + v.corrigeFondo))))
        if (Math.abs(v.ajuste) >= 1) {
            val l = (o["ajustes"] as? JsonArray)?.toMutableList() ?: mutableListOf()
            l += JsonObject(mapOf("id" to JsonPrimitive(idNuevo), "date" to JsonPrimitive(hoy), "desde" to JsonPrimitive(hoy),
                "amt" to num(v.ajuste), "note" to JsonPrimitive(NOTA), "arr" to JsonPrimitive(true)))
            r = JsonObject(r + ("ajustes" to JsonArray(l)))
        }
        /* como "Recalibrar desde hoy": lo libre (más lo que ya gastaste hoy) en partes iguales.
           Se usa lo libre y no la cuenta de la app porque, con modo fondo, la app suma un fondo que quizás no existe. */
        /* ext: lo que entre después (aguinaldo "a mis días", recomposiciones) sube el día en vez de perderse */
        val ext = Nucleo.calcular(Estado.desdeJson(r), hoy).extra(c.hoyIdx)
        return JsonObject(r - EnCero.CLAVE + mapOf("objetivo" to JsonPrimitive(0), "objetivoDesde" to JsonPrimitive(""),
            "recal" to JsonObject(mapOf("day" to JsonPrimitive(c.hoyIdx), "base" to num(v.porDia), "ext" to JsonPrimitive(ext))),
            "arranque" to JsonPrimitive(hoy)))
    }
}
