package com.miplata.kotlin.nucleo

import java.time.LocalDate

/* 📸 Reajuste con capturas de Mercado Pago: lee (en el teléfono, sin internet) las capturas de
   - Inicio / Pesos  → el saldo ("$ 318.520⁷⁷" + "Los últimos 12 meses rindió…")
   - Inicio / Reservas → cada reserva con su saldo ("Reserva Radiador $ 115.930,78")
   - Actividad → los movimientos: "Nombre  - $ 16.766,36" / "Compra  18:39" / "Dinero disponible", con los días ("4 de diciembre", "Hoy", "Ayer")
   y arma la lista para que vos elijas qué anotar. */

/** Un movimiento de la actividad. monto: negativo = salió plata, positivo = entró. */
data class MovMP(val nombre: String, val tipo: String, val monto: Double, val fecha: String?, val hora: String?, val medio: String = "") {
    val entrada get() = monto > 0
    val esReserva get() = LeerMP.normal(tipo).contains("reservad") || LeerMP.normal(tipo).contains("reserva")
    val clave get() = LeerMP.normal(nombre).take(18) + "|" + Math.round(Math.abs(monto) * 100) + "|" + (hora ?: "")
}

data class LecturaMP(
    val saldo: Double? = null,
    val reservas: List<Pair<String, Double>> = emptyList(),
    val movimientos: List<MovMP> = emptyList(),
    /** Movimientos que se ven pero el monto está tapado o cortado. */
    val sinLeer: Int = 0,
)

object LeerMP {
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val MONTO = Regex("""([+\-−–])?\s*\$\s*(\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d{1,6}(?:,\d{1,2})?)\s*$""")
    private val HORA = Regex("""^(.*?)\s*(\d{1,2}:\d{2})$""")
    private val SALDO = Regex("""^\$\s*(\d{1,3}(?:\.\d{3})+)\s*(\d{2})?$""")
    private val ENTRA = listOf("recibid", "ingres", "reintegro", "devoluc", "cobro", "rendimiento", "rescate", "retiraste de", "dinero retirado")
    private val SALE = listOf("enviad", "compra", "pago", "reservad", "debito", "cargo", "recarga", "extracc")

    fun normal(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").trim()

    /** "$ 16.766,36" → 16766.36 */
    fun plata(t: String): Double? {
        val m = MONTO.find(t.trim()) ?: return null
        return m.groupValues[2].replace(".", "").replace(',', '.').toDoubleOrNull()
    }

    /** "4 de diciembre" / "Hoy" / "Ayer" → fecha ISO (si queda en el futuro, es del año pasado). */
    fun fecha(t: String, hoy: String): String? {
        val n = normal(t)
        if (n == "hoy") return hoy
        if (n == "ayer") return Fechas.iso(Fechas.dia(hoy) - 1)
        val m = Regex("""^(\d{1,2}) de ([a-z]+)(?: de (\d{4}))?$""").find(n) ?: return null
        val mes = MESES.indexOf(m.groupValues[2]) + 1
        if (mes == 0) return null
        val h = LocalDate.parse(hoy)
        var anio = m.groupValues[3].toIntOrNull() ?: h.year
        val d = runCatching { LocalDate.of(anio, mes, m.groupValues[1].toInt()) }.getOrNull() ?: return null
        if (m.groupValues[3].isEmpty() && d.isAfter(h)) anio -= 1
        return runCatching { LocalDate.of(anio, mes, m.groupValues[1].toInt()).toString() }.getOrNull()
    }

    /** Lee una captura (sus renglones de texto, de arriba hacia abajo). */
    fun leer(renglones: List<String>, hoy: String): LecturaMP {
        val ls = renglones.map { it.trim() }.filter { it.isNotEmpty() }
        val todo = normal(ls.joinToString(" "))
        return when {
            todo.contains("actividad") || ls.count { HORA.matches(it) } >= 2 -> leerActividad(ls, hoy)
            todo.contains("rindio") || (todo.contains("ingresar") && todo.contains("transferir") && !todo.contains("rinde ")) ->
                LecturaMP(saldo = saldoGrande(ls))
            todo.contains("reserva") || todo.contains("rinde") -> leerReservas(ls)
            else -> LecturaMP(saldo = saldoGrande(ls))
        }
    }

    /** El número grande de arriba: "$ 318.520" con los centavos chiquitos "77" al lado (o pegados: "318.52077"). */
    private fun saldoGrande(ls: List<String>): Double? {
        for (l in ls) {
            val t = l.replace(" ", " ").replace("$ ", "$").trim()
            SALDO.find(t)?.let { m ->
                val entero = m.groupValues[1].replace(".", "").toDouble()
                return entero + (m.groupValues[2].toIntOrNull() ?: 0) / 100.0
            }
            /* centavos pegados: "$318.52077" */
            Regex("""^\$(\d{1,3}(?:\.\d{3})*\.\d{3})(\d{2})$""").find(t)?.let { m ->
                return m.groupValues[1].replace(".", "").toDouble() + m.groupValues[2].toInt() / 100.0
            }
        }
        return null
    }

    private fun leerReservas(ls: List<String>): LecturaMP {
        val res = mutableListOf<Pair<String, Double>>()
        for (l in ls) {
            val m = MONTO.find(l) ?: continue
            if (!m.groupValues[1].isEmpty()) continue
            val nombre = l.substring(0, m.range.first).trim()
            if (nombre.isEmpty() || nombre.length < 3) continue
            res += nombre to (m.groupValues[2].replace(".", "").replace(',', '.').toDoubleOrNull() ?: continue)
        }
        return LecturaMP(saldo = null, reservas = res)
    }

    private fun leerActividad(ls: List<String>, hoy: String): LecturaMP {
        val movs = mutableListOf<MovMP>()
        var sinLeer = 0
        var fechaActual: String? = null
        var i = 0
        while (i < ls.size) {
            val l = ls[i]
            val f = fecha(l, hoy)
            if (f != null) { fechaActual = f; i++; continue }
            val h = HORA.find(l)
            if (h != null && i > 0) {
                val tipo = h.groupValues[1].trim()
                val hora = h.groupValues[2]
                val previo = ls[i - 1]
                val medio = ls.getOrNull(i + 1)?.takeIf { n -> normal(n).let { it.contains("disponible") || it.contains("mastercard") || it.contains("tarjeta") || it.contains("visa") } } ?: ""
                val m = MONTO.find(previo)
                val esEncabezado = normal(previo).let { it.contains("filtros") || it.contains("buscar") || it.contains("actividad") }
                if (m == null || tipo.isEmpty()) { if (!esEncabezado && tipo.isNotEmpty()) sinLeer++ }
                else {
                    val nombre = previo.substring(0, m.range.first).trim().trimEnd('.', '…').trim()
                    val valor = m.groupValues[2].replace(".", "").replace(',', '.').toDouble()
                    val nt = normal(tipo)
                    val sale = when {
                        SALE.any { nt.contains(it) } -> true
                        ENTRA.any { nt.contains(it) } -> false
                        else -> m.groupValues[1].isNotEmpty()      // sin pista: si tiene "-", salió
                    }
                    if (nombre.isNotEmpty()) movs += MovMP(nombre, tipo, if (sale) -valor else valor, fechaActual, hora, medio)
                }
            }
            i++
        }
        return LecturaMP(movimientos = movs, sinLeer = sinLeer)
    }

    /** Junta varias capturas: el saldo de la última que lo tenga, las reservas sin repetir y los movimientos sin repetir
        (las capturas se pisan entre sí). Si un movimiento quedó sin día en una captura y con día en otra, se queda el día. */
    fun juntar(ls: List<LecturaMP>): LecturaMP {
        val porClave = LinkedHashMap<String, MovMP>()
        ls.flatMap { it.movimientos }.forEach { m ->
            val ya = porClave[m.clave]
            if (ya == null || (ya.fecha == null && m.fecha != null)) porClave[m.clave] = m
        }
        val reservas = LinkedHashMap<String, Double>()
        ls.flatMap { it.reservas }.forEach { (n, v) -> reservas[n] = v }
        val sinLeer = ls.sumOf { it.sinLeer }
        return LecturaMP(ls.mapNotNull { it.saldo }.lastOrNull(), reservas.toList(), porClave.values.toList(), sinLeer)
    }

    /** ¿Ya está anotado en Mi plata? Mismo monto (±$1) y día cercano (±2; si la captura no mostró el día, cualquiera). Cada gasto de la app se usa una sola vez. */
    fun nuevos(movs: List<MovMP>, anotados: List<Movimiento>, hoy: String): Pair<List<MovMP>, List<MovMP>> {
        val libres = anotados.toMutableList()
        val nuevos = mutableListOf<MovMP>(); val ya = mutableListOf<MovMP>()
        for (m in movs) {
            val dia = Fechas.dia(m.fecha ?: hoy)
            val j = libres.indexOfFirst { a ->
                Math.abs(Math.abs(a.amt) - Math.abs(m.monto)) < 1.0 && (a.amt < 0) == m.entrada &&
                    (m.fecha == null || Math.abs(runCatching { Fechas.dia(a.date) }.getOrDefault(dia) - dia) <= 2)
            }
            if (j >= 0) { libres.removeAt(j); ya += m } else nuevos += m
        }
        return nuevos to ya
    }

    /** Lo ya anotado en Mi plata para comparar con la captura: los gastos y entradas, y también
        las entradas repartidas (ej.: lo que te pasó Mariela), que se guardan como ajustes. */
    fun anotados(S: Estado): List<Movimiento> = S.spent + S.ajustes.filter { it.amt > 0 }.map {
        Movimiento(it.id, it.date ?: it.desde ?: S.start, -it.amt, it.note)
    }

    /** ¿El nombre de la captura es de alguna de estas personas? ("Mariela Villegas" → "Mariela Carina Villegas") */
    fun esDeAlguno(nombre: String, personas: List<String>): Boolean {
        val quien = normal(nombre).split(Regex("\\s+"))
        return personas.any { p ->
            val partes = normal(p).split(Regex("\\s+")).filter { it.length > 2 }
            partes.isNotEmpty() && partes.all { it in quien }
        }
    }

    /** Si conviene tildarlo de entrada: los pasos a reserva y lo que te mandás a vos mismo no son gastos. */
    fun tildarDeEntrada(m: MovMP, tuNombre: String): Boolean {
        if (m.esReserva) return false
        val yo = normal(tuNombre).split(' ').filter { it.length > 2 }
        if (yo.isNotEmpty() && yo.all { normal(m.nombre).contains(it) } && normal(m.tipo).contains("transferencia")) return false
        return true
    }
}
