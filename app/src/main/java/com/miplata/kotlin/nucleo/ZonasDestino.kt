package com.miplata.kotlin.nucleo

/* 🏘️ ¿Dónde conviene alojarse? Compara la zona de tu reserva con otra (Viña del Mar, Concón, Valparaíso, Reñaca):
   alojamiento (lo cargás vos: Airbnb y Booking no dejan leer sus precios), comida con los precios publicados EN esa zona
   y la micro para ir a Viña si te alojás afuera. Si una zona no tiene precios propios, la comida no entra en la cuenta:
   nunca se usan los de otra zona como si fueran suyos. Todo en pesos chilenos, para los dos. */
object ZonasDestino {
    val ZONAS = listOf("Viña del Mar", "Concón", "Valparaíso", "Reñaca")
    val ICONO = mapOf("Viña del Mar" to "🏖️", "Concón" to "🌊", "Valparaíso" to "🎨", "Reñaca" to "🏄")
    /** Con menos de estas cosas con precio propio, la zona se marca como "pocos datos". */
    const val POCOS = 3
    const val PASAJE_REFERENCIA = 800.0

    private fun normal(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /** La zona del destino del viaje ("Viña del Mar, Valparaíso, Chile" → Viña del Mar); null si no es ninguna. */
    fun zonaDe(destino: String): String? {
        val d = normal(destino)
        return ZONAS.map { it to d.indexOf(normal(it)) }.filter { it.second >= 0 }.minByOrNull { it.second }?.first
    }

    fun zona(l: PreciosDestino.Lista, nombre: String): PreciosDestino.Zona? = l.zonas.firstOrNull { it.nombre == nombre }

    /** Cuántas cosas de comer afuera tienen precio publicado en esa zona. */
    fun propios(l: PreciosDestino.Lista, nombre: String): Int = zona(l, nombre)?.items?.count { it.grupo == "afuera" } ?: 0

    /** Los precios para armar el día en esa zona: comer afuera de la zona (lo que no tenga, el general de Chile)
        y el súper y la micro generales. null si la zona no tiene su propio menú del día (sin eso no se puede comparar). */
    fun listaDeZona(l: PreciosDestino.Lista, nombre: String): PreciosDestino.Lista? {
        val z = zona(l, nombre) ?: return null
        if (z.precio("menu_dia") == null) return null
        val afuera = z.items.filter { it.grupo == "afuera" }
        val claves = afuera.map { it.clave }.toSet()
        return l.copy(items = l.items.filter { it.clave !in claves } + afuera)
    }

    data class Opcion(val zona: String, val nocheClp: Double?, val noches: Int, val comidaDia: Double?, val propios: Int,
                      val pasaje: Double, val diasAVina: Int) {
        val alojamiento: Double? get() = nocheClp?.takeIf { it > 0 }?.times(noches)
        /** 2 personas, ida y vuelta, los días que van a Viña. Alojándote en Viña es 0. */
        val micro: Double get() = if (zona == "Viña del Mar") 0.0 else pasaje * 4 * diasAVina
        val pocosDatos: Boolean get() = propios < POCOS
    }

    fun opcion(l: PreciosDestino.Lista, zona: String, nocheClp: Double?, noches: Int, diasAVina: Int): Opcion =
        Opcion(zona, nocheClp, noches.coerceAtLeast(1), listaDeZona(l, zona)?.let { PreciosDestino.dia(it).comida },
            propios(l, zona), l.precio("micro") ?: PASAJE_REFERENCIA, diasAVina.coerceAtLeast(0))

    /** Cuánto te ahorra [otra] contra [base] (negativo = sale más cara). La comida entra solo si las dos zonas tienen datos. */
    data class Ahorro(val total: Double, val alojamiento: Double, val micro: Double, val comida: Double, val conComida: Boolean)

    fun ahorro(base: Opcion, otra: Opcion): Ahorro? {
        val a1 = base.alojamiento ?: return null
        val a2 = otra.alojamiento ?: return null
        val dAloj = a1 - a2
        val dMicro = otra.micro - base.micro
        val conComida = base.comidaDia != null && otra.comidaDia != null
        val dComida = if (conComida) (base.comidaDia!! - otra.comidaDia!!) * base.noches else 0.0
        return Ahorro(dAloj - dMicro + dComida, dAloj, dMicro, dComida, conComida)
    }
}
