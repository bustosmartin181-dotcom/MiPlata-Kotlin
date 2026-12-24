package com.miplata.kotlin.nucleo

/**
 * 👛 Lo que les va quedando de la plata del viaje, por moneda y todo pasado a pesos.
 *
 * Los dólares (o los de allá) se compran CON la plata del fondo: comprarlos no es un gasto, es la misma plata
 * en otra moneda. Por eso cada moneda se pasa a pesos al precio al que la compraron (el promedio de sus cambios);
 * si no hay cambios de esa moneda, a la cotización de hoy ([dolarHoy] para dólares, [porUnidadHoy] para las demás).
 */
object LoQueQueda {
    data class Moneda(val codigo: String, val compraron: Double, val pagaron: Double, val queda: Double, val enPesos: Double, val aPrecioDe: Double)
    data class Resultado(val monedas: List<Moneda>, val totalPesos: Double)

    /** Cuántos pesos cuesta 1 unidad de [m] según los cambios que hicieron (0 = no hay). */
    fun precioDeCompra(m: String, cambios: List<EnElCamino.Cambio>, dolarHoy: Double): Double {
        if (m == "ARS") return 1.0
        val conPesos = cambios.filter { it.a == m && it.de == "ARS" && it.montoA > 0 }
        if (conPesos.isNotEmpty()) return conPesos.sumOf { it.montoDe } / conPesos.sumOf { it.montoA }
        if (m != "USD") {
            val conDolares = cambios.filter { it.a == m && it.de == "USD" && it.montoA > 0 }
            if (conDolares.isNotEmpty()) {
                val usd = precioDeCompra("USD", cambios, dolarHoy).takeIf { it > 0 } ?: dolarHoy
                return conDolares.sumOf { it.montoDe } / conDolares.sumOf { it.montoA } * usd
            }
        }
        return 0.0
    }

    /** ¿El alojamiento ya pagado se descuenta del bolsillo? No, si cargaron a mano con cuánta plata de esa moneda salen:
        lo que llevan al salir ya no tiene lo que pagaron antes. */
    fun descuentaAlojamiento(inicio: Map<String, Double>, moneda: String): Boolean = moneda == "ARS" || (inicio[moneda] ?: 0.0) <= 0

    /** ✏️ "Corregir lo que tenemos": con qué tendrían que haber arrancado para que, después de los [cambios] y los [gastos],
        les quede justo lo que contaron en [tienen]. Así lo corregido nunca cuenta dos veces una compra de dólares. */
    fun inicioPara(tienen: Map<String, Double>, gastos: List<Pair<String, Double>>, cambios: List<EnElCamino.Cambio>): Map<String, Double> {
        val movido = EnElCamino.bolsillo(emptyMap(), gastos, cambios)
        return (tienen.keys + movido.keys).associateWith { (tienen[it] ?: 0.0) - (movido[it] ?: 0.0) }
    }

    fun calcular(inicio: Map<String, Double>, gastos: List<Pair<String, Double>>, cambios: List<EnElCamino.Cambio>,
                 dolarHoy: Double, porUnidadHoy: Map<String, Double> = emptyMap()): Resultado {
        val queda = EnElCamino.bolsillo(inicio, gastos, cambios)
        val codigos = (listOf("ARS") + queda.keys + cambios.map { it.a }).distinct().filter { it == "ARS" || it in queda }
        val monedas = codigos.map { m ->
            val precio = precioDeCompra(m, cambios, dolarHoy).takeIf { it > 0 }
                ?: if (m == "USD") dolarHoy else porUnidadHoy[m] ?: 0.0
            val compraron = cambios.filter { it.a == m }.sumOf { it.montoA }
            val pagaron = cambios.filter { it.a == m && it.de == "ARS" }.sumOf { it.montoDe }
            val q = queda[m] ?: 0.0
            Moneda(m, compraron, pagaron, q, q * precio, precio)
        }
        return Resultado(monedas, monedas.sumOf { it.enPesos })
    }
}
