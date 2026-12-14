package com.miplata.kotlin.foto

import android.content.Context
import android.net.Uri
import com.miplata.kotlin.datos.Almacen
import com.miplata.kotlin.nucleo.LeerPlanilla
import com.miplata.kotlin.nucleo.Taller
import java.time.LocalDate

/* Foto de la planilla del taller: la lee en el teléfono (sin internet) y carga el horario del mes. */
object HorarioDeFoto {
    /** Lo que salió de la foto: primer día del mes, turno de cada día ("M", "T", "F") y el texto crudo leído. */
    class Lectura(val primero: LocalDate, val horario: Map<String, String>, val crudo: String)

    /** Qué mostrar después: [dialogo] = true abre una ventanita (con "Compartir el detalle"); false, un aviso corto. [guardo]: si cambió el horario. */
    class Resultado(val mensaje: String, val dialogo: Boolean, val guardo: Boolean = true)

    /** Lee la foto. Tarda: llamar fuera del hilo principal. */
    fun leer(ctx: Context, uri: Uri): Lectura {
        val hoy = LocalDate.now()
        val piezas = LectorFoto.piezas(ctx, uri)
        val crudo = piezas.joinToString("\n") { "${it.texto}\t${it.x.toInt()}\t${it.y.toInt()}" }
        val mes = LeerPlanilla.leer(piezas).mes ?: hoy.monthValue
        val anio = if (mes < hoy.monthValue - 6) hoy.year + 1 else if (mes > hoy.monthValue + 6) hoy.year - 1 else hoy.year
        val primero = LocalDate.of(anio, mes, 1)
        val dias = LeerPlanilla.leer(piezas, primero.lengthOfMonth()).entradas
        return Lectura(primero, dias.mapKeys { primero.withDayOfMonth(it.key).toString() }.mapValues { Taller.turnoPorEntrada(it.value) }, crudo)
    }

    /** Guarda el horario leído (reemplaza lo que había de ese mes) y dice qué mostrar. */
    fun cargar(almacen: Almacen, l: Lectura): Resultado {
        val h = l.horario
        val m = h.values.count { it == "M" }; val t = h.values.count { it == "T" }; val f = h.values.count { it == "F" }
        if (m + t == 0) return Resultado("No pude leer las horas de la planilla, así que no cambié nada. Probá otra foto (derecha, con buena luz, que entre toda la tabla) o tocá cada día.", true, guardo = false)
        val tl = Taller.de(almacen.crudo); val delMes = l.primero.toString().take(7)
        almacen.guardarTaller(tl.copy(horario = tl.horario.filterKeys { !it.startsWith(delMes) } + h))
        val faltan = l.primero.lengthOfMonth() - h.size
        return if (faltan > 0) Resultado("Leí $m de mañana, $t de tarde y $f francos. No pude leer $faltan días: completalos tocando. Revisá toda la lista.", true)
        else Resultado("Horario cargado: $m mañana, $t tarde, $f francos. Revisalo.", false)
    }

    /** Detalle técnico de una falla del lector, para poder mandarlo y mejorarlo. */
    fun detalleError(e: Throwable): String =
        "ERROR: " + e.javaClass.name + ": " + (e.message ?: "") + "\n" + e.stackTraceToString().lines().take(14).joinToString("\n") + "\n" +
            android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + " Android " + android.os.Build.VERSION.RELEASE
}
