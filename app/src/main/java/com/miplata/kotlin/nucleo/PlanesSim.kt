package com.miplata.kotlin.nucleo

/** "Mis planes" agrupados y el simulador: qué pasaría con tu límite del día si activás los planes que estás pensando.
    Usa el mismo cálculo de la app (Nucleo), así el número simulado es el mismo que vas a ver si los activás. */
object PlanesSim {
    /** Activos que todavía se están pagando este período */
    fun enCurso(S: Estado) = S.planes.filter { it.activo && !it.fin && !it.p }
    /** Ya pagados este período (o cumplidos): quedan abajo, en gris, y los cumplidos se borran al cobrar */
    fun pagados(S: Estado) = S.planes.filter { (it.activo && it.p) || it.fin }
    /** Ideados: anotados pero sin tocar tu plata */
    fun enEspera(S: Estado) = S.planes.filter { !it.activo && !it.fin && !it.prox }
    /** Reservados para el mes que viene: se activan solos al cobrar */
    fun paraProximo(S: Estado) = S.planes.filter { it.prox && !it.activo && !it.fin }
    /** "Para el próximo período": la suma de las cuentas anotadas para cuando cobres (sin los planes). */
    fun totalCuentasProximo(S: Estado): Double =
        S.proximos.sumOf { it.a } + S.items.filter { it.f != false && it.extra["prox"] != null }.sumOf { it.extra["prox"].num() }
    /** En los últimos días del período, al tildar se pregunta si lo dejás para el mes que viene */
    const val DIAS_FIN_DE_MES = 5

    /** Mismo "desde" que usa Almacen.activarPlan: si el período ya empezó, desde hoy; si no, desde el cobro. */
    fun desdeAlActivar(start: String, end: String, hoy: String): String? =
        if (Fechas.dia(hoy) > Fechas.dia(start)) Fechas.iso(minOf(Fechas.dia(hoy), Fechas.dia(end) - 1)) else null

    /** El estado como quedaría si activaras hoy esos planes (sin guardar nada). */
    fun conActivados(S: Estado, hoy: String, ids: Set<Long>): Estado {
        val desde = desdeAlActivar(S.start, S.end, hoy)
        return S.copy(planes = S.planes.map { p ->
            if (p.id in ids && !p.activo && !p.fin && p.total > 0) p.copy(activo = true, p = false, desde = desde, prox = false) else p
        })
    }

    /** Base del día de hoy si activaras esos planes. */
    fun baseHoySimulada(S: Estado, hoy: String, ids: Set<Long>): Double =
        Nucleo.calcular(conActivados(S, hoy, ids), hoy).baseHoy

    /** Base del día si hicieras todos los planes en espera que tienen monto (para el aviso de Hoy). */
    fun baseHoyConTodoEnEspera(S: Estado, hoy: String): Double? {
        val ids = enEspera(S).filter { it.total > 0 }.map { it.id }.toSet()
        return if (ids.isEmpty()) null else baseHoySimulada(S, hoy, ids)
    }
}
