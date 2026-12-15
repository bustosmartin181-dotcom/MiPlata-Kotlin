package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL

/* 💱 Cambio de divisas para el viaje: cuánto te sale en pesos argentinos algo que cuesta
   25.000 pesos chilenos (o reales, o dólares), con los impuestos de hoy.

   Cómo cobra la tarjeta una compra afuera: la moneda de allá pasa a dólares (al cambio del
   mercado, el que usan Visa y Mastercard) y esos dólares pasan a pesos al dólar OFICIAL del
   banco. Si el resumen lo pagás en pesos, ARCA suma una percepción del 30% (a cuenta de
   Ganancias o Bienes Personales). Si lo pagás con dólares que ya tenés (comprados en el banco,
   que desde abril de 2025 no tienen percepción), no se cobra ese 30%. */
object Divisas {
    /** Percepción de ARCA sobre consumos con tarjeta en el exterior pagados en pesos (RG 5617, vigente a dic 2026). */
    const val PERCEPCION = 0.30

    data class Moneda(val codigo: String, val nombre: String, val bandera: String, val simbolo: String)

    val ARS = Moneda("ARS", "Peso argentino", "🇦🇷", "$")
    val USD = Moneda("USD", "Dólar", "🇺🇸", "US$")
    val MONEDAS = listOf(
        ARS, USD,
        Moneda("CLP", "Peso chileno", "🇨🇱", "CLP"),
        Moneda("BRL", "Real", "🇧🇷", "R$"),
        Moneda("UYU", "Peso uruguayo", "🇺🇾", "UYU"),
        Moneda("EUR", "Euro", "🇪🇺", "€"),
        Moneda("PYG", "Guaraní", "🇵🇾", "₲"),
        Moneda("BOB", "Boliviano", "🇧🇴", "Bs"),
    )
    fun moneda(codigo: String): Moneda = MONEDAS.firstOrNull { it.codigo == codigo } ?: USD

    /** La moneda que se usa en un país (código de 2 letras del mapa). Fuera de la lista: dólares. */
    fun dePais(pais: String?): String = when (pais?.uppercase()) {
        null, "", "AR" -> "ARS"
        "CL" -> "CLP"; "BR" -> "BRL"; "UY" -> "UYU"; "PY" -> "PYG"; "BO" -> "BOB"
        "ES", "IT", "FR", "DE", "PT", "NL", "BE", "AT", "IE", "GR", "FI" -> "EUR"
        else -> "USD"
    }

    /** Las cotizaciones de hoy: cuántos pesos argentinos (al dólar oficial, sin impuestos) vale 1 unidad de cada moneda. */
    data class Cotizaciones(val pesosPor: Map<String, Double>, val fecha: String, val aproximado: Boolean = false) {
        val oficial: Double get() = pesosPor["USD"] ?: 0.0
        fun tiene(codigo: String) = codigo == "ARS" || (pesosPor[codigo] ?: 0.0) > 0
        /** 1 unidad de esa moneda en pesos argentinos (oficial, sin el 30%). */
        fun pesos(codigo: String): Double = if (codigo == "ARS") 1.0 else pesosPor[codigo] ?: 0.0

        fun aJson(): JsonObject = JsonObject(mapOf("p" to JsonObject(pesosPor.mapValues { num(it.value) }),
            "f" to JsonPrimitive(fecha), "a" to JsonPrimitive(aproximado)))

        companion object {
            fun desde(o: JsonObject?): Cotizaciones? = runCatching {
                val p = (o?.get("p") as? JsonObject) ?: return null
                val m = p.mapValues { (it.value as JsonPrimitive).double }.filterValues { it > 0 }
                if (m["USD"] == null) null else Cotizaciones(m, (o["f"] as? JsonPrimitive)?.contentOrNull ?: "",
                    (o["a"] as? JsonPrimitive)?.booleanOrNull == true)
            }.getOrNull()
        }
    }

    /** Lo que sale un monto de afuera, de las tres formas. */
    data class Cuanto(
        val tarjetaEnPesos: Double,   // pagando el resumen en pesos: oficial + 30%
        val tarjetaEnDolares: Double, // pagando el resumen con dólares propios: oficial, sin el 30%
        val dolares: Double,          // cuántos dólares son
        val pesosOficial: Double,     // en pesos al oficial, sin nada (lo mismo que tarjetaEnDolares)
    )

    /** Cuánto sale [monto] en la moneda [codigo]. null si no hay cotización para esa moneda. */
    fun cuanto(monto: Double, codigo: String, c: Cotizaciones): Cuanto? {
        if (!c.tiene(codigo) || c.oficial <= 0) return null
        val pesos = monto * c.pesos(codigo)
        return Cuanto(pesos * (1 + PERCEPCION), pesos, pesos / c.oficial, pesos)
    }

    /** Pasa un monto de una moneda a otra (al oficial, sin impuestos). null si falta alguna cotización. */
    fun convertir(monto: Double, de: String, a: String, c: Cotizaciones): Double? {
        if (!c.tiene(de) || !c.tiene(a)) return null
        return monto * c.pesos(de) / c.pesos(a)
    }

    /* ---------- Leer las respuestas de internet (separado para poder probarlo) ---------- */

    /** dolarapi.com/v1/dolares/oficial → el dólar oficial vendedor (el que usa la tarjeta). */
    fun leerOficial(json: String): Double? = runCatching {
        val o = Json.parseToJsonElement(json).jsonObject
        (o["venta"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it > 0 }
    }.getOrNull()

    /** open.er-api.com/v6/latest/USD → cuántas unidades de cada moneda hay en 1 dólar (cambio de mercado). */
    fun leerPorDolar(json: String): Map<String, Double> = runCatching {
        val r = Json.parseToJsonElement(json).jsonObject["rates"]?.jsonObject ?: return emptyMap()
        r.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.doubleOrNull?.takeIf { it > 0 }?.let { k to it } }.toMap()
    }.getOrDefault(emptyMap())

    /** Arma las cotizaciones: cada moneda pasa a dólares al cambio del mercado y los dólares a pesos al oficial
        (igual que hace la tarjeta). Sin el oficial, usa el dólar de la tabla de mercado y lo marca como aproximado. */
    fun armar(oficial: Double?, porDolar: Map<String, Double>, fecha: String): Cotizaciones? {
        val usd = oficial ?: porDolar["ARS"] ?: return null
        if (usd <= 0) return null
        val m = mutableMapOf("USD" to usd)
        MONEDAS.forEach { mo -> if (mo.codigo != "ARS" && mo.codigo != "USD") porDolar[mo.codigo]?.let { m[mo.codigo] = usd / it } }
        return Cotizaciones(m, fecha, aproximado = oficial == null)
    }

    /** Busca las cotizaciones de hoy en internet. Llamar fuera del hilo principal. */
    fun bajar(fecha: String): Cotizaciones {
        val oficial = runCatching { leerOficial(pedir("https://dolarapi.com/v1/dolares/oficial")) }.getOrNull()
        val porDolar = runCatching { leerPorDolar(pedir("https://open.er-api.com/v6/latest/USD")) }.getOrDefault(emptyMap())
        return armar(oficial, porDolar, fecha) ?: throw Exception("No pude traer las cotizaciones. Revisá internet o cargá el cambio a mano.")
    }

    private fun pedir(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MiPlata-Android/1.0 (app personal de finanzas)")
        }
        return c.inputStream.bufferedReader().use { it.readText() }
    }
}
