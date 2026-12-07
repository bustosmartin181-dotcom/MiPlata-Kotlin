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
    val unidad: String = "",        // cómo viene: "paquete", "botella", "sachet" (en singular; vacío = suelto)
    val tam: String = "",           // de cuánto es cada uno: "1 kg", "500 g", "1,5 L" (vacío = no importa)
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
        put("n", JsonPrimitive(n)); put("h", num(hay)); put("un", JsonPrimitive(unidad)); put("tm", JsonPrimitive(tam)); put("c", num(comprar))
        put("t", JsonPrimitive(tilde)); put("ul", num(ult)); put("pr", num(precio)); put("fp", JsonPrimitive(fechaPrecio))
        put("s", JsonPrimitive(siempre)); put("al", JsonArray(alias.map { JsonPrimitive(it) })); put("u", JsonPrimitive(u))
        if (borrado) put("x", JsonPrimitive(true))
    })

    /** "2 paquetes de 1 kg", "1 botella de 1,5 L", "2 × 1 kg", "3"; con 0: "No hay". */
    fun texto(n: Double): String = Super.textoCantidad(n, unidad, tam)

    companion object {
        fun desde(id: String, o: JsonObject): Producto {
            /* Datos de antes (una sola "unidad"): si era un tamaño ("1kg", "500 g") pasa a "de cuánto"; los envases quedan en singular */
            val (un, tm) = Super.acomodar(o["un"].texto() ?: "", o["tm"].texto() ?: "")
            return Producto(id = id, n = o["n"].texto() ?: "", hay = o["h"].num(), unidad = un, tam = tm, comprar = o["c"].num(),
                tilde = o["t"].verdadero(), ult = o["ul"].num(), precio = o["pr"].num(), fechaPrecio = o["fp"].texto() ?: "", siempre = o["s"].verdadero(),
                alias = (o["al"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }, u = o["u"].num().toLong(), borrado = o["x"].verdadero())
        }
    }
}

/** 📈 Un precio visto en un ticket: fecha (aaaa-mm-dd) y cuánto salía cada uno. */
data class PrecioVisto(val fecha: String, val precio: Double)

/** Cómo cambió un precio contra el último del mes anterior (o de antes). */
data class CambioPrecio(val antes: PrecioVisto, val ahora: PrecioVisto) {
    /** +8 = subió 8 %; −5 = bajó 5 %. */
    val porcentaje get() = if (antes.precio > 0) (ahora.precio - antes.precio) / antes.precio * 100 else 0.0
    val subio get() = porcentaje >= 0.5
    val bajo get() = porcentaje <= -0.5
}

data class Super(
    val productos: Map<String, Producto> = emptyMap(),
    /** Código de la casa (el mismo en el teléfono de Mariela). Vacío = la lista no se comparte. */
    val codigo: String = "",
    /** 📈 Mis precios: todos los precios de cada producto que fueron saliendo en los tickets.
        Queda solo en tu teléfono (no viaja a la lista de Mariela, así ella no lo pisa). */
    val historial: Map<String, List<PrecioVisto>> = emptyMap(),
) {
    val vivos get() = productos.values.filter { !it.borrado }.sortedBy { Super.normal(it.n) }
    val paraComprar get() = vivos.filter { it.enLista }
    val enCasa get() = vivos.filter { !it.enLista || it.hay > 0 }
    val enChanguito get() = paraComprar.filter { it.tilde }

    fun aJson(): JsonObject = JsonObject(mapOf("p" to productosJson(), "cod" to JsonPrimitive(codigo),
        "hp" to JsonObject(historial.mapValues { (_, l) -> JsonArray(l.map { JsonArray(listOf(JsonPrimitive(it.fecha), num(it.precio))) }) })))

    /** Los precios de un producto, del más viejo al más nuevo (con el "último precio" de antes si todavía no tenía historial). */
    fun preciosDe(id: String): List<PrecioVisto> {
        val h = historial[id].orEmpty()
        if (h.isNotEmpty()) return h
        val p = productos[id] ?: return emptyList()
        return if (p.precio > 0 && p.fechaPrecio.length >= 10) listOf(PrecioVisto(p.fechaPrecio, p.precio)) else emptyList()
    }

    /** El último precio contra el último del mes anterior (si no hay de otro mes, contra el anterior). null si hay uno solo. */
    fun cambio(id: String): CambioPrecio? {
        val h = preciosDe(id)
        if (h.size < 2) return null
        val ult = h.last()
        val antes = h.dropLast(1).lastOrNull { it.fecha.take(7) < ult.fecha.take(7) } ?: h[h.size - 2]
        return CambioPrecio(antes, ult)
    }

    /** Guarda un precio en el historial: si ya había uno de ese mismo día, lo reemplaza. Se guardan los últimos 40. */
    private fun anotarPrecio(id: String, fecha: String, precio: Double): Super {
        if (precio <= 0) return this
        val previo = preciosDe(id).filter { it.fecha != fecha }
        val nuevo = (previo + PrecioVisto(fecha, precio)).sortedBy { it.fecha }.takeLast(40)
        return copy(historial = historial + (id to nuevo))
    }

    /** 📦 Para la mudanza a la app web "Súper de casa": todos los precios de cada producto (con el "último precio" de antes),
        juntados con los que ya están en la nube (mismo día: queda el de la nube). Formato de la web: id → [[fecha, precio, u], ...] */
    fun preciosParaWeb(remoto: JsonObject?): JsonObject {
        val todo = linkedMapOf<String, MutableMap<String, JsonArray>>()
        remoto?.forEach { (id, l) -> (l as? JsonArray)?.forEach { e -> (e as? JsonArray)?.getOrNull(0).texto()?.let { f -> todo.getOrPut(id) { linkedMapOf() }[f] = e as JsonArray } } }
        productos.keys.forEach { id -> preciosDe(id).forEach { v ->
            val m = todo.getOrPut(id) { linkedMapOf() }
            if (v.fecha !in m) m[v.fecha] = JsonArray(listOf(JsonPrimitive(v.fecha), num(v.precio), JsonPrimitive(0)))
        } }
        return JsonObject(todo.filterValues { it.isNotEmpty() }.mapValues { (_, m) -> JsonArray(m.toSortedMap().values.toList().takeLast(40)) })
    }

    /** Productos con precio conocido, para la pantalla "Mis precios". */
    val conPrecio get() = vivos.filter { preciosDe(it.id).isNotEmpty() }

    /** 🧮 Cuánto sale la lista "Para comprar" con los últimos precios, y cuántos no tienen precio todavía. */
    val costoLista get() = paraComprar.sumOf { it.precio * it.comprar }
    val sinPrecioEnLista get() = paraComprar.count { it.precio <= 0 }
    fun productosJson() = JsonObject(productos.mapValues { it.value.aJson() })

    private fun poner(p: Producto, ahora: Long) = copy(productos = productos + (p.id to p.copy(u = ahora)))
    private fun cambiar(id: String, ahora: Long, f: (Producto) -> Producto) =
        productos[id]?.let { poner(f(it), ahora) } ?: this

    fun buscar(nombre: String): Producto? { val b = normal(nombre); return vivos.firstOrNull { normal(it.n) == b } }

    /** "azúcar 1 kg", "2 leche", "yerba" → a "Para comprar". Si ya existe, se le pone esa cantidad. */
    fun agregar(texto: String, ahora: Long, nuevoId: String): Super {
        val q = Super.interpretar(texto)
        if (q.nombre.isBlank()) return this
        val ya = buscar(q.nombre)
        return if (ya != null) poner(ya.copy(comprar = q.cant ?: ya.ult.takeIf { it > 0 } ?: 1.0,
            unidad = q.envase ?: ya.unidad, tam = q.tam ?: ya.tam, tilde = false), ahora)
        else poner(Producto(nuevoId, q.nombre, comprar = q.cant ?: 1.0, unidad = q.envase ?: "", tam = q.tam ?: ""), ahora)
    }

    /** "arroz 2 paquetes" en "Hay en casa": cuánto hay (si no decís, 1). */
    fun agregarEnCasa(texto: String, ahora: Long, nuevoId: String): Super {
        val q = Super.interpretar(texto)
        if (q.nombre.isBlank()) return this
        val ya = buscar(q.nombre)
        return if (ya != null) poner(ya.copy(hay = q.cant ?: 1.0, unidad = q.envase ?: ya.unidad, tam = q.tam ?: ya.tam), ahora)
        else poner(Producto(nuevoId, q.nombre, hay = q.cant ?: 1.0, unidad = q.envase ?: "", tam = q.tam ?: ""), ahora)
    }

    /** Se acabó en casa: pasa a "Para comprar" con lo que compraste la última vez (o 1). */
    fun seAcabo(id: String, ahora: Long) = cambiar(id, ahora) { it.copy(hay = 0.0, comprar = it.ult.takeIf { u -> u > 0 } ?: 1.0, tilde = false) }
    fun ponerHay(id: String, cant: Double, ahora: Long) = cambiar(id, ahora) { it.copy(hay = cant.coerceAtLeast(0.0)) }
    fun ponerComprar(id: String, cant: Double, ahora: Long) = cambiar(id, ahora) { it.copy(comprar = cant.coerceAtLeast(0.0), tilde = it.tilde && cant > 0) }
    fun tildar(id: String, si: Boolean, ahora: Long) = cambiar(id, ahora) { it.copy(tilde = si) }
    fun deSiempre(id: String, si: Boolean, ahora: Long) = cambiar(id, ahora) { it.copy(siempre = si) }
    fun renombrar(id: String, nombre: String, envase: String, tam: String, ahora: Long) = cambiar(id, ahora) {
        it.copy(n = nombre.trim().ifBlank { it.n }, unidad = Super.singular(envase.trim()), tam = Super.tamano(tam) ?: tam.trim()) }
    fun borrar(id: String, ahora: Long) = cambiar(id, ahora) { it.copy(borrado = true) }
    fun sacarDeLista(id: String, ahora: Long) = cambiar(id, ahora) { it.copy(comprar = 0.0, tilde = false) }

    /** Lo del ticket: precio de cada uno, cómo aparece en el ticket (para la próxima) y al changuito. */
    fun aplicarTicket(asignados: List<Pair<String, RenglonTicket>>, fecha: String, ahora: Long): Super =
        asignados.fold(this) { s, (id, r) -> s.anotarPrecio(id, fecha, Math.round(r.precio / (if (r.cant > 0) r.cant else 1.0)).toDouble()).cambiar(id, ahora) { p ->
            val clave = normal(r.texto)
            val cant = if (r.cant > 0) r.cant else 1.0
            p.copy(precio = Math.round(r.precio / cant).toDouble(), fechaPrecio = fecha,
                alias = if (clave.isBlank() || clave in p.alias) p.alias else (p.alias + clave).takeLast(5),
                tilde = true, comprar = if (p.comprar > 0) p.comprar else cant)
        } }

    /** Ticket: un renglón que no estaba en la lista entra como producto nuevo, ya comprado. */
    fun nuevoDelTicket(r: RenglonTicket, nombre: String, fecha: String, ahora: Long, nuevoId: String): Super {
        val cant = if (r.cant > 0) r.cant else 1.0
        val precio = Math.round(r.precio / cant).toDouble()
        return poner(Producto(nuevoId, nombre.trim().ifBlank { r.texto }, comprar = cant, tilde = true,
            precio = precio, fechaPrecio = fecha, alias = listOf(normal(r.texto))), ahora).anotarPrecio(nuevoId, fecha, precio)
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
            val hp = (v["hp"] as? JsonObject)?.mapValues { (_, l) -> (l as? JsonArray).orEmpty().mapNotNull { e ->
                val a = e as? JsonArray ?: return@mapNotNull null
                val f = a.getOrNull(0).texto() ?: return@mapNotNull null
                PrecioVisto(f, a.getOrNull(1).num())
            } }?.filterValues { it.isNotEmpty() } ?: emptyMap()
            return Super(productosDe(v["p"] as? JsonObject), v["cod"].texto() ?: "", hp)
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

        /** Cómo viene (singular → plural). */
        val ENVASES = linkedMapOf("paquete" to "paquetes", "botella" to "botellas", "sachet" to "sachets", "lata" to "latas", "caja" to "cajas",
            "frasco" to "frascos", "bolsa" to "bolsas", "docena" to "docenas", "rollo" to "rollos", "pack" to "packs", "unidad" to "unidades",
            "sobre" to "sobres", "pote" to "potes", "bidon" to "bidones", "maple" to "maples", "atado" to "atados", "tubo" to "tubos", "barra" to "barras")
        private val ABREV_ENVASE = mapOf("paq" to "paquete", "u" to "unidad", "un" to "unidad", "uni" to "unidad", "bot" to "botella")
        /** Medidas: lo que se escribe → cómo se muestra. */
        private val MEDIDAS = mapOf("kg" to "kg", "kgs" to "kg", "kilo" to "kg", "kilos" to "kg", "k" to "kg",
            "g" to "g", "gr" to "g", "grs" to "g", "gramo" to "g", "gramos" to "g",
            "l" to "L", "lt" to "L", "lts" to "L", "litro" to "L", "litros" to "L", "ml" to "ml", "cc" to "ml", "cm3" to "ml")

        data class Pedido(val nombre: String, val cant: Double?, val envase: String?, val tam: String?)

        /** "paquetes" → "paquete", "paq" → "paquete"; lo que no conoce queda como está. */
        fun singular(t: String): String {
            val n = normal(t); if (n.isEmpty()) return ""
            ABREV_ENVASE[n]?.let { return it }
            if (n in ENVASES) return n
            ENVASES.entries.firstOrNull { it.value == n }?.let { return it.key }
            return t.trim().lowercase()
        }
        private fun esEnvase(t: String) = normal(t).let { it in ENVASES || it in ENVASES.values || it in ABREV_ENVASE }
        private fun numero(t: String) = t.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 10000 }

        /** "1kg", "1 kg", "500gr", "1,5 L" → "1 kg", "500 g", "1,5 L". null si no es un tamaño. */
        fun tamano(t: String): String? {
            val x = t.trim().lowercase().replace(" ", "")
            if (x.isEmpty()) return null
            val corte = x.indexOfFirst { !(it.isDigit() || it == ',' || it == '.') }
            if (corte <= 0) return null
            val v = numero(x.substring(0, corte)) ?: return null
            val m = MEDIDAS[x.substring(corte)] ?: return null
            return cantidad(v) + " " + m
        }

        /** Para datos guardados antes: separa envase y tamaño. */
        fun acomodar(un: String, tm: String): Pair<String, String> {
            if (tm.isNotBlank()) return singular(un) to tm
            tamano(un)?.let { return "" to it }
            /* "paquetes de 1kg" */
            val pal = un.trim().split(' ').filter { it.isNotBlank() }
            if (pal.isNotEmpty() && esEnvase(pal[0])) { val resto = pal.drop(1).filter { normal(it) != "de" }.joinToString(" "); tamano(resto)?.let { return singular(pal[0]) to it } }
            return singular(un) to ""
        }

        /** Lo que escribís (o dictás) → nombre, cuántos, cómo viene y de cuánto.
            "arroz 2 paquetes de 1 kg", "arroz 1kg", "2 arroz 1 kg", "3 leche", "aceite botella 1,5 L" */
        fun interpretar(texto: String): Pedido {
            val pal = texto.trim().split(' ', '\t').filter { it.isNotBlank() }.toMutableList()
            var tam: String? = null; var envase: String? = null; var cant: Double? = null
            /* 1) el tamaño: "1kg" junto, o "1 kg" separado (y el "de" de antes, si hay) */
            var i = 0
            while (i < pal.size && tam == null) {
                val junto = tamano(pal[i])
                val separado = if (i + 1 < pal.size && numero(pal[i]) != null && normal(pal[i + 1]) in MEDIDAS) tamano(pal[i] + pal[i + 1]) else null
                when {
                    junto != null -> { tam = junto; pal.removeAt(i) }
                    separado != null -> { tam = separado; pal.removeAt(i); pal.removeAt(i) }
                    else -> i++
                }
                if (tam != null && i > 0 && normal(pal.getOrNull(i - 1) ?: "") == "de") { pal.removeAt(i - 1) }
            }
            /* 2) cómo viene: "paquete(s)", "botella"... */
            val iEnv = pal.indexOfFirst { esEnvase(it) }
            if (iEnv >= 0 && pal.size > 1) {
                envase = singular(pal.removeAt(iEnv))
                if (iEnv < pal.size && normal(pal[iEnv]) == "de" && iEnv > 0) pal.removeAt(iEnv)   // "2 paquetes de arroz"
            }
            /* 3) cuántos: un número suelto al principio o al final */
            if (pal.size >= 2 && numero(pal.first()) != null) cant = numero(pal.removeAt(0))
            else if (pal.size >= 2 && numero(pal.last()) != null) cant = numero(pal.removeAt(pal.size - 1))
            val nombre = pal.joinToString(" ").replaceFirstChar { it.uppercase() }
            return Pedido(nombre, cant, envase, tam)
        }

        /** "2 paquetes de 1 kg", "1 botella de 1,5 L", "2 × 1 kg", "1 kg", "3"; con 0: "No hay". */
        fun textoCantidad(n: Double, envase: String, tam: String): String {
            if (n <= 0) return "No hay"
            val c = cantidad(n)
            return when {
                envase.isNotBlank() -> "$c " + (if (n == 1.0) envase else ENVASES[envase] ?: (envase + "s")) + (if (tam.isNotBlank()) " de $tam" else "")
                tam.isNotBlank() -> if (n == 1.0) tam else "$c × $tam"
                else -> c
            }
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
