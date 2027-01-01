package com.miplata.kotlin.nucleo

/* 🚗🏠 Lo que sale la ruta, separado en IDA y VUELTA: cada tramo con sus pasos en orden (dónde cargar, qué peajes)
   y su subtotal. Con plan de carga sale de las paradas de "En el camino" (las mismas que se tildan en la ruta);
   sin plan, la nafta y los peajes se reparten entre los dos tramos. Los peajes del mismo país van en un solo renglón. */
object RutaPorTramo {

    /**
     * Un paso del tramo.
     * @param monto en [moneda]. @param pesos lo mismo en pesos argentinos (efectivo, sin el 30%).
     * @param litros para la nafta (0 = no es nafta). @param pasadas para los peajes juntos (0 = no es peaje).
     */
    data class Paso(val icono: String, val titulo: String, val detalle: String, val monto: Double, val moneda: String,
                    val pesos: Double, val litros: Double = 0.0, val pasadas: Int = 0,
                    /** true = solo avisa los litros (el tanque lleno con el que salís): no es plata del viaje. */
                    val lleno: Boolean = false)

    data class Tramo(val vuelta: Boolean, val pasos: List<Paso>) {
        val subtotal: Double get() = pasos.sumOf { it.pesos }
        /** Lo que se paga en pesos argentinos. */
        val enPesos: Double get() = pasos.filter { it.moneda == "ARS" }.sumOf { it.monto }
        /** Lo que se paga en la moneda de allá (por moneda). */
        val enOtras: Map<String, Double> get() = pasos.filter { it.moneda != "ARS" }.groupBy { it.moneda }.mapValues { e -> e.value.sumOf { it.monto } }
    }

    /** Ida y (si es ida y vuelta) vuelta. Vacío si no es en auto o falta medir. */
    fun tramos(v: Vacaciones): List<Tramo> {
        val vj = v.viaje?.takeIf { it.medio == Viaje.AUTO && it.kmIda > 0 } ?: return emptyList()
        val lista = if (v.peajesDeLista) v.peajesDelCamino.orEmpty().filter { !it.sinPrecio } else emptyList()
        fun enPesos(monto: Double, moneda: String) = if (moneda == "ARS") monto else Math.round(monto * v.cambio).toDouble()
        fun peajes(vuelta: Boolean): List<Paso> {
            val de = lista.filter { if (vuelta) it.vaDeVuelta else it.vaDeIda }
            return de.groupBy { it.moneda }.map { (moneda, ps) ->
                val monto = ps.sumOf { it.monto }
                val ar = moneda == "ARS"
                Paso("🚧", if (ar) "Peaje${if (ps.size > 1) "s" else ""} en Argentina" else "Peajes en ${pais(moneda)}",
                    "${ps.size} pasada${if (ps.size > 1) "s" else ""} · ${if (ar) "con TelePASE" else "en efectivo"}",
                    monto, moneda, enPesos(monto, moneda), pasadas = ps.size)
            }.sortedBy { if (it.moneda == "ARS") (if (vuelta) 1 else 0) else (if (vuelta) 0 else 1) }   // en el orden en que se cruzan
        }
        /* peajes cargados a mano (o de la IA): mitad y mitad */
        val manual = if (!v.peajesDeLista && vj.peajes > 0) vj.peajes / (if (vj.idaYVuelta) 2.0 else 1.0) else 0.0
        fun pasoManual() = Paso("🚧", "Peajes", "cargados a mano o estimados por la IA", manual, "ARS", Math.round(manual).toDouble())

        val plan = v.planCarga
        val ida = mutableListOf<Paso>(); val vuelta = mutableListOf<Paso>()
        var alFinal: Paso? = null
        val desde = Ruta.corto(v.desde).substringBefore(',').ifBlank { "casa" }
        if (plan != null) {
            EnElCamino.paradas(v).forEach { p ->
                if (p.tipo != EnElCamino.Tipo.NAFTA) return@forEach
                val alla = p.moneda != "ARS"
                val usp = v.planCarga?.ultimaEstacion ?: "Uspallata"
                val titulo = when (p.id) { "salida" -> "Salís con el tanque lleno"; "usp-ida" -> "Llenás en $usp"
                    "usp-vuelta" -> "Cargás lo justo en $usp"; "alla" -> "Cargás bencina en Los Andes"; else -> p.titulo }
                val paso = Paso("⛽", titulo,
                    when (p.id) { "alla" -> "antes de subir la cordillera, en efectivo"; "usp-ida" -> "última estación antes de la frontera"; else -> p.detalle },
                    p.monto, p.moneda, if (alla) v.naftaAfuera else p.monto, p.litros)
                if (p.id == EnElCamino.SALIDA && v.pagaMariela) {
                    /* 💳 lo paga Mariela con su tarjeta: no es plata del viaje */
                    ida += Paso("⛽", "Salís con el tanque lleno", "en $desde · tarjeta de Mariela", 0.0, "ARS", 0.0, vj.tanque, lleno = true)
                } else if (p.id == "salida" && vj.idaYVuelta) {
                    /* salís con el tanque lleno (eso ya lo tenés): lo que usás de ese tanque lo reponés al volver a casa */
                    ida += Paso("⛽", "Salís con el tanque lleno", "en $desde · ${Math.round(vj.tanque)} L de tanque", 0.0, "ARS", 0.0, vj.tanque, lleno = true)
                    /* en Uspallata a la vuelta se carga solo lo justo: el resto del plan se repone en casa */
                    val faltan = (plan.litrosAca - EnElCamino.paradas(v).filter { it.tipo == EnElCamino.Tipo.NAFTA && it.moneda == "ARS" && it.id != EnElCamino.SALIDA }.sumOf { it.litros }).coerceAtLeast(0.0)
                    val repone = Math.round(faltan * vj.precioLitro).toDouble()
                    alFinal = Paso("⛽", "Al llegar, reponés lo que usaste", "para dejar el tanque lleno, como saliste", repone, "ARS", repone, faltan)
                } else if (p.vuelta) vuelta += paso else ida += paso
            }
            /* ida: cargas y después los peajes; vuelta: bencina allá, peajes y Uspallata al final */
            ida += peajes(false)
            if (vj.idaYVuelta) {
                val usp = vuelta.filter { it.moneda == "ARS" }
                vuelta.removeAll(usp); vuelta += peajes(true); vuelta += usp
                alFinal?.let { vuelta += it }
            }
        } else {
            val partes = if (vj.idaYVuelta) 2.0 else 1.0
            fun nafta(): List<Paso> = buildList {
                val la = v.litrosAca / partes; val pa = Math.round(v.naftaAca / partes).toDouble()
                if (pa > 0 || la > 0) add(Paso("⛽", if (v.naftaPartida) "Nafta en Argentina" else "Nafta",
                    "${Math.round(v.kmAca / partes)} km", pa, "ARS", pa, la))
                if (v.naftaPartida) {
                    val lf = v.litrosAfuera / partes; val pf = Math.round(v.naftaAfuera / partes).toDouble()
                    add(Paso("⛽", "Bencina en ${pais(v.moneda)}", "${Math.round(v.kmAfuera / partes)} km", pf, "ARS", pf, lf))
                }
            }
            ida += nafta(); ida += peajes(false)
            if (vj.idaYVuelta) { vuelta += peajes(true); vuelta += nafta() }
        }
        if (manual > 0) { ida += pasoManual(); if (vj.idaYVuelta) vuelta += pasoManual() }
        v.balsas.filter { !it.sinPrecio }.forEach { b ->
            val paso = Paso("⛴️", "Balsa", b.nombre, b.monto, b.moneda, b.pesos)
            ida += paso; if (vj.idaYVuelta) vuelta.add(0, paso)
        }
        return listOfNotNull(Tramo(false, ida), if (vj.idaYVuelta) Tramo(true, vuelta) else null)
    }

    fun pais(moneda: String): String = when (moneda) {
        "CLP" -> "Chile"; "UYU" -> "Uruguay"; "BRL" -> "Brasil"; "PYG" -> "Paraguay"; "BOB" -> "Bolivia"; else -> "allá"
    }
}
