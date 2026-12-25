package com.miplata.kotlin.nucleo

/* 🧭 "Qué hace falta para este viaje": lo que hay que resolver antes de salir a un lugar lejos, sacado de la ruta medida.
   Sirve para cualquier destino: países que se cruzan, balsas, días de manejo y tramos sin estaciones. */
object ViajeLargo {
    data class Consejo(val icono: String, val titulo: String, val detalle: String, val ojo: Boolean = false)

    /** Con cuánto tanque se cuenta de verdad: se deja un 15% de reserva (y el viento en contra gasta más). */
    const val TANQUE_UTIL = 0.85

    /** Los km que se pueden hacer con un tanque lleno, dejando reserva. 0 = falta cargar el tanque. */
    fun autonomia(vj: Viaje): Double = if (vj.tanque > 0 && vj.kmPorLitro > 0) Math.floor(vj.tanque * TANQUE_UTIL * vj.kmPorLitro / 10) * 10 else 0.0

    private fun miles(n: Double) = "%,d".format(java.util.Locale.US, Math.round(n)).replace(',', '.')
    private fun lista(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " y " + l.last()

    /** Vacío = la ruta no está medida, o es un viaje corto sin nada especial. */
    fun hacenFalta(v: Vacaciones): List<Consejo> {
        val vj = v.viaje?.takeIf { it.medio == Viaje.AUTO && it.kmIda > 0 } ?: return emptyList()
        val r = mutableListOf<Consejo>()
        if (v.diasManejoIda > 1) r += Consejo("🛏️", "${v.diasManejoIda} días de manejo de ida",
            "Con ${v.horasMax} horas por día. " + (if (v.etapas.isNotEmpty()) "Duermen cerca de ${lista(v.etapas.map { it.substringBefore(',') })}. Reservá antes: hay pocos lugares." else "Reservá antes dónde dormir."))
        v.balsas.forEach { b ->
            r += Consejo("⛴️", "Balsa: ${b.nombre}", if (b.sinPrecio) "No tengo el precio: cargalo abajo, en Balsas." else b.nota.ifBlank { "Precio cargado a mano" }, ojo = b.sinPrecio || b.pesos <= 0)
        }
        v.paisesDePaso.forEach { p ->
            r += Consejo("🛂", "Se cruza por ${PaisesRuta.nombre(p)}", "${miles(PaisesRuta.kmEn(p, v.paises))} km de ida" +
                (if (v.pasos.isNotEmpty()) ", por ${lista(v.pasos)}" else "") + ". Fijate el horario de los pasos antes de salir.")
            r += Consejo("🪪", "Papeles para ${PaisesRuta.nombre(p)}", when (p) {
                "CL" -> "DNI tarjeta, licencia, cédula del auto, seguro con cobertura en Chile, SOAPEX y la declaración del SAG. No se pasa fruta, carne ni queso."
                else -> "DNI tarjeta, licencia, cédula del auto y seguro con cobertura en ese país (Carta Verde)."
            } + (if (v.conMascota) " Para la mascota: certificado del SENASA." else ""))
            r += Consejo("💱", "Algo de plata de ${PaisesRuta.nombre(p)}", "Para la balsa, el baño o un café en el camino: " +
                "llevá " + (when (p) { "CL" -> "pesos chilenos"; "UY" -> "pesos uruguayos"; "BR" -> "reales"; "PY" -> "guaraníes"; "BO" -> "bolivianos"; else -> "dólares" }) + " en efectivo.")
        }
        val aut = autonomia(vj)
        if (v.huecos.isNotEmpty()) {
            val peor = v.huecos.maxOf { it.km }
            r += Consejo("⛽", "${v.huecos.size} tramo${if (v.huecos.size > 1) "s" else ""} largo${if (v.huecos.size > 1) "s" else ""} sin estaciones",
                "Llená en " + lista(v.huecos.map { "${it.lugar.substringBefore(',')} (${miles(it.km)} km)" }) + "." +
                    (if (aut <= 0) "" else if (peor > aut) " ⚠️ Tu tanque hace unos ${miles(aut)} km: para el más largo llevá un bidón o buscá otra ruta."
                        else " Tu tanque hace unos ${miles(aut)} km: alcanza."), ojo = aut > 0 && peor > aut)
        }
        if (v.balsas.isNotEmpty() || v.diasManejoIda > 3) r += Consejo("📅", "Un día de margen", "Por el viento, la balsa o la frontera. Mirá el estado de las rutas antes de salir.")
        return r
    }
}
