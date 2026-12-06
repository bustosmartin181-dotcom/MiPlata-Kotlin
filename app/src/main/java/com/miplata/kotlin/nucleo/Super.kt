package com.miplata.kotlin.nucleo

import kotlinx.serialization.json.*

/* 🛒 Lista del súper: lo que hay en casa y lo que hay que comprar (la lista de papel, en el teléfono).
   No toca tus números hasta que terminás la compra y anotás el gasto.
   Se comparte con Mariela (su página web) por Firebase: cada producto lleva la hora de su último cambio
   y, al juntar las dos listas, gana el cambio más nuevo de cada producto. */

data class Producto(
    val id: String,
    val n: String,
    val hay: Double = 0.0,          // cuánto hay en casa
    val unidad: String = "",        // "paquetes", "kg", "sachets"...
    val comprar: Double = 0.0,      // > 0: está en "Para comprar" (cuántos)
    val tilde: Boolean = false,     // ya está en el changuito
    val ult: Double = 0.0,          // cuánto compraste la última vez (se propone cuando se acaba)
    val precio: Double = 0.0,       // último precio de cada uno (del ticket)
    val fechaPrecio: String = "",
    val siempre: Boolean = false,   // "De siempre": aparece como atajo para sumar rápido
    val alias: List<String> = emptyList(),   // cómo aparece en el ticket (lo que corregiste)
    val u: Long = 0,                // hora del último cambio (para juntar con el teléfono de Mariela)
    val borrado: Boolean = false,
) {
    val enLista get() = !borrado && comprar > 0
    fun aJson(): JsonObject = JsonObject(buildMap {
        put("n", JsonPrimitive(n)); put("h", num(hay)); put("un", JsonPrimitive(unidad)); put("c", num(comprar))
        put("t", JsonPrimitive(tilde)); put("ul", num(ult)); put("pr", num(precio)); put("fp", JsonPrimitive(fechaPrecio))
        put("s", JsonPrimitive(siempre)); put("al", JsonArray(alias.map { JsonPrimitive(it) })); put("u", JsonPrimitive(u))
        if (borrado) put("x", JsonPrimitive(true))
    })

    companion object {
        fun desde(id: String, o: JsonObject) = Producto(id, o["n"].texto() ?: "", o["h"].num(), o["un"].texto() ?: "", o["c"].num(),
            o["t"].verdadero(), o["ul"].num(), o["pr"].num(), o["fp"].texto() ?: "", o["s"].verdadero(),
            (o["al"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }, o["u"].num().toLong(), o["x"].verdadero())
    }
}

data class Super(
    val productos: Map<String, Producto> = emptyMap(),
    /** Código de la casa (el mismo en el teléfono de Mariela). Vacío = la lista no se comparte. */
    val codigo: String = "",
) {
    val vivos get() = productos.values.filter { !it.borrado }.sortedBy { Super.normal(it.n) }
    val paraComprar get() = vivos.filter { it.enLista }
    val enCasa get() = vivos.filter { !it.enLista || it.hay > 0 }
    val enChanguito get() = paraComprar.filter { it.tilde }

    fun aJson(): JsonObject = JsonObject(mapOf("p" to productosJson(), "cod" to JsonPrimitive(codigo)))
    fun productosJson() = JsonObject(productos.mapValues { it.value.aJson() })

    private fun poner(p: Producto, ahora: Long) = copy(productos = productos + (p.id to p.copy(u = ahora)))
    private fun cambiar(id: String, ahora: Long, f: (Producto) -> Producto) =
        productos[id]?.let { poner(f(it), ahora) } ?: this

    fun buscar(nombre: String): Producto? { val b = normal(nombre); return vivos.firstOrNull { normal(it.n) == b } }

    /** "azúcar 1 kg", "2 leche", "yerba" → a "Para comprar". Si ya existe, se le pone esa cantidad. */
    fun agregar(texto: String, ahora: Long, nuevoId: String): Super {
        val (nombre, cant, unidad) = Super.interpretar(texto)
        if (nombre.isBlank()) return this
        val ya = buscar(nombre)
        return if (ya != null) poner(ya.copy(comprar = cant ?: ya.ult.takeIf { it > 0 } ?: 1.0,
            unidad = unidad ?: ya.unidad, tilde = false), ahora)
        else poner(Producto(nuevoId, nombre, comprar = cant ?: 1.0, unidad = unidad ?: ""), ahora)
    }

    /** "arroz 2 paquetes" en "Hay en casa": cuánto hay (si no decís, 1). */
    fun agregarEnCasa(texto: String, ahora: Long, nuevoId: String): Super {
        val (nombre, cant, unidad) = Super.interpretar(texto)
        if (nombre.isBlank()) return this
        val ya = buscar(nombre)
        return if (ya != null) poner(ya.copy(hay = cant ?: 1.0, unidad = unidad ?: ya.unidad), ahora)
        else poner(Producto(nuevoId, nombre, hay = cant ?: 1.0, unidad = unidad ?: ""), ahora)
    }

    /** Se acabó en casa: pasa a "Para comprar" con lo que compraste la última vez (o 1). */
    fun seAcabo(id: String, ahora: Long) = cambiar(id, ahora) { it.copy(hay = 0.0, comprar = it.ult.takeIf { u -> u > 0 } ?: 1.0, tilde = false) }
    fun ponerHay(id: String, cant: Double, ahora: Long) = cambiar(id, ahora) { it.copy(hay = cant.coerceAtLeast(0.0)) }
    fun ponerComprar(id: String, cant: Double, ahora: Long) = cambiar(id, ahora) { it.copy(comprar = cant.coerceAtLeast(0.0), tilde = it.tilde && cant > 0) }
    fun tildar(id: String, si: Boolean, ahora: Long) = cambiar(id, ahora) { it.copy(tilde = si) }
    fun deSiempre(id: String, si: Boolean, ahora: Long) = cambiar(id, ahora) { it.copy(siempre = si) }
    fun renombrar(id: String, nombre: String, unidad: String, ahora: Long) = cambiar(id, ahora) { it.copy(n = nombre.trim().ifBlank { it.n }, unidad = unidad.trim()) }
    fun borrar(id: String, ahora: Long) = cambiar(id, ahora) { it.copy(borrado = true) }
    fun sacarDeLista(id: String, ahora: Long) = cambiar(id, ahora) { it.copy(comprar = 0.0, tilde = false) }

    /** Lo del ticket: precio de cada uno, cómo aparece en el ticket (para la próxima) y al changuito. */
    fun aplicarTicket(asignados: List<Pair<String, RenglonTicket>>, fecha: String, ahora: Long): Super =
        asignados.fold(this) { s, (id, r) -> s.cambiar(id, ahora) { p ->
            val clave = normal(r.texto)
            val cant = if (r.cant > 0) r.cant else 1.0
            p.copy(precio = Math.round(r.precio / cant).toDouble(), fechaPrecio = fecha,
                alias = if (clave.isBlank() || clave in p.alias) p.alias else (p.alias + clave).takeLast(5),
                tilde = true, comprar = if (p.comprar > 0) p.comprar else cant)
        } }

    /** Ticket: un renglón que no estaba en la lista entra como producto nuevo, ya comprado. */
    fun nuevoDelTicket(r: RenglonTicket, nombre: String, fecha: String, ahora: Long, nuevoId: String): Super {
        val cant = if (r.cant > 0) r.cant else 1.0
        return poner(Producto(nuevoId, nombre.trim().ifBlank { r.texto }, comprar = cant, tilde = true,
            precio = Math.round(r.precio / cant).toDouble(), fechaPrecio = fecha, alias = listOf(normal(r.texto))), ahora)
    }

    /** Terminé la compra: lo tildado se suma a "Hay en casa" y sale de la lista. Lo que no se tildó queda para la próxima. */
    fun terminarCompra(ahora: Long): Super = enChanguito.fold(this) { s, p ->
        s.poner(p.copy(hay = p.hay + p.comprar, ult = p.comprar, comprar = 0.0, tilde = false), ahora) }

    /** Lo que suma el changuito con los precios conocidos (estimado). */
    val totalEstimado get() = enChanguito.sumOf { it.precio * it.comprar }

    /** Junta esta lista con la otra (la de Mariela): de cada producto gana el cambio más nuevo. */
    fun juntar(otra: Map<String, Producto>): Super {
        val todo = productos.toMutableMap()
        otra.forEach { (id, p) -> val mio = todo[id]; if (mio == null || p.u > mio.u) todo[id] = p }
        return copy(productos = todo)
    }

    companion object {
        const val CLAVE = "super"
        fun desde(o: JsonObject?): Super {
            val v = o?.get(CLAVE) as? JsonObject ?: return Super()
            return Super(productosDe(v["p"] as? JsonObject), v["cod"].texto() ?: "")
        }
        fun productosDe(p: JsonObject?): Map<String, Producto> =
            p?.mapNotNull { (id, j) -> (j as? JsonObject)?.let { id to Producto.desde(id, it) } }?.toMap() ?: emptyMap()

        /** Código de la casa: 24 letras y números al azar. */
        fun codigoNuevo(r: java.util.Random = java.security.SecureRandom()): String {
            val l = "abcdefghjkmnpqrstuvwxyz23456789"
            return (1..24).map { l[r.nextInt(l.length)] }.joinToString("")
        }

        private val ACENTOS = mapOf('á' to 'a', 'é' to 'e', 'í' to 'i', 'ó' to 'o', 'ú' to 'u', 'ü' to 'u', 'ñ' to 'n')
        /** minúsculas, sin acentos, solo letras, números y un espacio entre palabras */
        fun normal(t: String): String {
            val sb = StringBuilder()
            t.lowercase().forEach { c0 -> val c = ACENTOS[c0] ?: c0
                if (c in 'a'..'z' || c in '0'..'9') sb.append(c) else if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ') }
            return sb.toString().trim()
        }

        private val UNIDADES = setOf("kg", "kilo", "kilos", "g", "gr", "gramos", "l", "lt", "litro", "litros", "ml", "cc",
            "paquete", "paquetes", "paq", "sachet", "sachets", "botella", "botellas", "lata", "latas", "caja", "cajas",
            "frasco", "frascos", "docena", "docenas", "unidad", "unidades", "u", "bolsa", "bolsas", "rollo", "rollos", "pack", "packs")

        /** "azúcar 1 kg" → (Azúcar, 1, kg); "2 leches" → (Leches, 2, null); "yerba" → (Yerba, null, null) */
        fun interpretar(texto: String): Triple<String, Double?, String?> {
            val pal = texto.trim().split(' ', '\t').filter { it.isNotBlank() }.toMutableList()
            var cant: Double? = null; var unidad: String? = null
            fun numero(t: String) = t.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 1000 }
            /* número al final ("azúcar 1 kg" / "azúcar 2") */
            if (pal.size >= 3 && numero(pal[pal.size - 2]) != null && Super.normal(pal.last()) in UNIDADES) {
                unidad = pal.removeAt(pal.size - 1); cant = numero(pal.removeAt(pal.size - 1))
            } else if (pal.size >= 2 && numero(pal.last()) != null) cant = numero(pal.removeAt(pal.size - 1))
            /* número al principio ("2 leche", "2 kg papa") */
            else if (pal.size >= 2 && numero(pal.first()) != null) {
                cant = numero(pal.removeAt(0))
                if (pal.size >= 2 && Super.normal(pal.first()) in UNIDADES) unidad = pal.removeAt(0)
            }
            val nombre = pal.joinToString(" ").replaceFirstChar { it.uppercase() }
            return Triple(nombre, cant, unidad)
        }

        /** 1 → "1", 1.5 → "1,5" */
        fun cantidad(n: Double): String = if (n % 1.0 == 0.0) n.toLong().toString() else ("%.2f".format(java.util.Locale.US, n)).trimEnd('0').trimEnd('.').replace('.', ',')
    }
}

/** Un renglón del ticket: lo que dice, cuántos y cuánto salió ese renglón. */
data class RenglonTicket(val texto: String, val precio: Double, val cant: Double = 1.0)
data class LecturaTicket(val renglones: List<RenglonTicket>, val total: Double?)

/* Lee el ticket del súper (hoja A4 o ticket chico): arma los renglones con las palabras que están a la misma altura,
   se queda con los que tienen nombre de producto y precio, y busca el TOTAL.
   Sin expresiones regulares (en algunos Android fallaban): se revisa letra por letra. */
object LeerTicket {
    /** Una palabra leída en la foto: texto, centro y alto. */
    data class Pieza(val texto: String, val x: Float, val y: Float, val alto: Float)

    private val NO_PRODUCTO = listOf("total", "subtotal", "sub total", "iva", "cuit", "factura", "fecha", "efectivo", "tarjeta", "vuelto",
        "cambio", "pago", "saldo", "debito", "credito", "mercado pago", "cajero", "caja", "ticket", "comprobante", "importe", "descuento",
        "bonif", "ahorro", "redondeo", "ingresos brutos", "percep", "neto", "domicilio", "cliente", "consumidor", "cae", "telefono", "tel ", "punto de venta")

    /** De las palabras de la foto a renglones de texto (las que están a la misma altura, de izquierda a derecha). */
    fun renglones(piezas: List<Pieza>): List<String> {
        if (piezas.isEmpty()) return emptyList()
        val altos = piezas.map { it.alto }.filter { it > 0 }.sorted()
        val tol = (if (altos.isEmpty()) 12f else altos[altos.size / 2]) * 0.55f
        val ordenadas = piezas.sortedBy { it.y }
        val grupos = mutableListOf<MutableList<Pieza>>()
        for (p in ordenadas) {
            val g = grupos.lastOrNull()
            if (g != null && Math.abs(p.y - g.map { it.y }.average().toFloat()) <= tol) g += p else grupos += mutableListOf(p)
        }
        return grupos.map { g -> g.sortedBy { it.x }.joinToString(" ") { it.texto } }
    }

    fun leer(piezas: List<Pieza>): LecturaTicket = leerTexto(renglones(piezas))

    /** También sirve con texto (por ejemplo un ticket que llega en PDF o copiado). */
    fun leerTexto(lineas: List<String>): LecturaTicket {
        val salida = mutableListOf<RenglonTicket>()
        var total: Double? = null
        for (linea in lineas) {
            val pal = linea.trim().split(' ', '\t').filter { it.isNotBlank() }
            if (pal.isEmpty()) continue
            val iPrecio = pal.indexOfLast { dinero(it) != null }
            if (iPrecio < 0) continue
            val precio = dinero(pal[iPrecio])!!
            val n = Super.normal(linea)
            val esSub = n.contains("subtotal") || n.contains("sub total")
            if (esSub) continue
            if (n.startsWith("total") || n.contains(" total")) { total = precio; continue }
            if (NO_PRODUCTO.any { (" $n ").contains(" $it") }) continue
            /* El nombre: las palabras con letras antes del primer número "de plata"; cantidad: "2 x" / "2 un" / "1,250 kg" */
            var cant = 1.0
            val nombre = mutableListOf<String>()
            var i = 0
            while (i < iPrecio) {
                val w = pal[i]
                val sig = pal.getOrNull(i + 1)?.lowercase()
                val numW = w.replace(',', '.').toDoubleOrNull()
                if (numW != null && (sig == "x" || sig == "un" || sig == "u" || sig == "uni" || sig == "kg")) { cant = numW; i += 2; continue }
                if (w.length > 1 && (w.endsWith("x") || w.endsWith("X")) && w.dropLast(1).replace(',', '.').toDoubleOrNull() != null) {
                    cant = w.dropLast(1).replace(',', '.').toDouble(); i++; continue }
                if (dinero(w) != null && nombre.isNotEmpty()) { i++; continue }   // precio unitario: no es parte del nombre
                if (w.any { it.isLetter() }) nombre += w
                i++
            }
            val txt = nombre.joinToString(" ")
            if (txt.count { it.isLetter() } < 3 || precio <= 0) continue
            salida += RenglonTicket(txt, precio, if (cant > 0 && cant < 100) cant else 1.0)
        }
        return LecturaTicket(salida, total)
    }

    /** "$4.500,00", "4500.00", "4.500", "1.234,5" → número. "500" sin separador también, si tiene $ adelante.
        Un número suelto sin decimales ni $ (código, cantidad) no cuenta como plata. */
    fun dinero(t0: String): Double? {
        var t = t0.trim()
        val conPeso = t.startsWith("$")
        t = t.trimStart('$').trimEnd('-', '*')
        if (t.isEmpty() || t.any { !(it.isDigit() || it == '.' || it == ',') } || !t.first().isDigit()) return null
        val ult = maxOf(t.lastIndexOf('.'), t.lastIndexOf(','))
        if (ult < 0) return if (conPeso) t.toDoubleOrNull() else null
        val dec = t.length - ult - 1
        return when (dec) {
            2 -> (t.substring(0, ult).filter { it.isDigit() } + "." + t.substring(ult + 1)).toDoubleOrNull()
            1 -> if (conPeso) (t.substring(0, ult).filter { it.isDigit() } + "." + t.substring(ult + 1)).toDoubleOrNull() else null
            3 -> if (conPeso || t.count { it == '.' || it == ',' } >= 1 && t.substring(0, ult).length <= 3 && t.first() != '0')
                t.filter { it.isDigit() }.toDoubleOrNull()?.takeIf { conPeso || it >= 1000 } else null
            else -> null
        }
    }

    private val SUELTAS = setOf("de", "la", "el", "con", "sin", "para", "x", "y", "en")

    /** Qué producto de la lista es cada renglón del ticket (o null si no se parece a ninguno).
        Primero lo que ya aprendió (cómo aparecía antes); después palabra por palabra, aceptando abreviaturas ("YERB" = yerba). */
    fun emparejar(renglones: List<RenglonTicket>, productos: List<Producto>): List<String?> {
        val usados = mutableSetOf<String>()
        return renglones.map { r ->
            val clave = Super.normal(r.texto)
            val porAlias = productos.firstOrNull { it.id !in usados && clave in it.alias }
            val elegido = porAlias ?: productos.filter { it.id !in usados }
                .map { it to parecido(clave, Super.normal(it.n)) }
                .filter { it.second >= 0.5 }.maxByOrNull { it.second }?.first
            elegido?.also { usados += it.id }?.id
        }
    }

    /** De 0 a 1: cuántas palabras del producto aparecen en el renglón del ticket (enteras o abreviadas). */
    fun parecido(ticket: String, producto: String): Double {
        val pp = producto.split(' ').filter { it.length >= 3 && it !in SUELTAS && it.any { c -> c.isLetter() } }
        if (pp.isEmpty()) return 0.0
        val tt = ticket.split(' ').filter { it.length >= 3 && it.any { c -> c.isLetter() } }
        val ok = pp.count { w -> tt.any { t -> t == w || (t.length >= 3 && w.startsWith(t)) || (w.length >= 4 && t.startsWith(w.take(4))) || singular(t) == singular(w) } }
        return ok.toDouble() / pp.size
    }

    private fun singular(w: String) = if (w.endsWith("es") && w.length > 4) w.dropLast(2) else if (w.endsWith("s") && w.length > 3) w.dropLast(1) else w
}
