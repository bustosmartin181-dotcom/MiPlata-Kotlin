package com.miplata.kotlin.datos

import android.content.Context
import com.miplata.kotlin.nucleo.Estado
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.num
import com.miplata.kotlin.nucleo.texto
import com.miplata.kotlin.nucleo.verdadero
import kotlinx.serialization.json.*
import java.io.File

/** Con qué se pagó o se cobró un movimiento (campos "med" y "cobMed"). Sin marca = Mercado Pago. */
const val MEDIO_EFECTIVO = "ef"
const val MEDIO_MP = "mp"
/** Pagado desde una cuenta propia del plan: "cta:Radiador" */
const val MEDIO_CUENTA = "cta:"

/* Guarda los datos en un archivo JSON con el MISMO formato que las copias de Mi plata.
   Los cambios se hacen sobre el JSON completo, así nunca se pierde ningún dato que
   esta versión todavía no use (cuotas, IPC, alias de MP, copias, cierres…). */
const val APARTE = "Sale de tu plata aparte"
const val PARTE_DEVUELTO = "Devuelto al mes"

class Almacen(private val carpeta: File, private val ctx: Context? = null) {
    constructor(context: Context) : this(context.filesDir, context.applicationContext)
    private val archivo = File(carpeta, "estado.json")
    private val respaldo = File(carpeta, "estado.anterior.json")
    /* Las 14 copias de cada noche pesan 15 veces más que todo lo demás: van en su archivo y se escriben solo cuando cambian.
       Hacia afuera no cambia nada: "crudo" y la copia que se exporta las siguen trayendo adentro. */
    private val noches = File(carpeta, "estado.copias.json")
    private val real = File(carpeta, "estado.real.json")   // datos reales guardados mientras está el modo demo

    var crudo: JsonObject? = leer()
        private set
    private var leidoEn = archivo.lastModified()

    /** Fin de mes: los gastos que ya estaban anotados antes de la ventanita de "¿Lo repartís?" se siguen repartiendo como antes.
        Se llama al abrir la app. */
    fun asegurarCorteFinMes() {
        val o = crudo ?: return
        if (o["reparteGastosDesde29"].verdadero() && o["finMesCorte"] == null) cambiarCampo("finMesCorte", JsonPrimitive(maxIdGastos(o)))
    }
    private fun maxIdGastos(o: JsonObject?): Long =
        (o?.get("spent") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull }?.maxOrNull() ?: 0L

    /** Prender/apagar "Fin de mes". Al prenderlo, desde ese momento rige la ventanita para los gastos nuevos. */
    fun finDeMes(on: Boolean) = cambiarTodo { o -> JsonObject(o + mapOf("reparteGastosDesde29" to JsonPrimitive(on)) +
        (if (on) mapOf("finMesCorte" to JsonPrimitive(maxIdGastos(o))) else emptyMap())) }
    /** "¿Lo repartís en los días que quedan?": Sí (true) o No, todo hoy (false). */
    fun marcarReparto(id: Long, rep: Boolean) = cambiar(moverCuenta = false) {
        this["spent"] = JsonArray(spent().map { e ->
            val o = e as? JsonObject ?: return@map e
            if (o["id"]?.jsonPrimitive?.longOrNull == id) JsonObject(o + ("rep" to JsonPrimitive(rep))) else o
        })
    }

    /** Si otra parte de la app (el aviso, el widget) cambió los datos, los vuelve a leer. true = hubo cambios. */
    fun recargarSiCambio(): Boolean {
        val m = archivo.lastModified()
        if (m == leidoEn) return false
        crudo = leer(); leidoEn = m
        return true
    }

    val estado: Estado? get() = crudo?.let { runCatching { Estado.desdeJson(it) }.getOrNull() }

    private fun leer(): JsonObject? {
        if (!archivo.exists()) return null
        val marca = Marca(archivo)
        /* los avisos, el widget y la pantalla leen todo el tiempo: si el archivo no cambió, sirve lo ya leído */
        synchronized(leidos) { leidos[archivo.path]?.let { (m, o) -> if (m == marca) return o } }
        val o = runCatching { Json.parseToJsonElement(archivo.readText()).jsonObject }.getOrNull() ?: return null
        val todo = if (o["copias"] != null || !noches.exists()) o
            else runCatching { JsonObject(o + ("copias" to Json.parseToJsonElement(noches.readText()).jsonArray)) }.getOrDefault(o)
        synchronized(leidos) { leidos[archivo.path] = marca to todo }
        return todo
    }
    private data class Marca(val cambio: Long, val largo: Long) { constructor(f: File) : this(f.lastModified(), f.length()) }
    private companion object { val leidos = HashMap<String, Pair<Marca, JsonObject>>() }

    private fun guardar(nuevo: JsonObject) {
        /* copia del día (aparte), salvo en el modo demo: ahí los datos reales ya están guardados aparte */
        if (!real.exists()) runCatching { Historial.anotar(carpeta, archivo) }
        if (archivo.exists()) archivo.copyTo(respaldo, overwrite = true)
        val copias = nuevo["copias"]
        if (copias == null) noches.delete()
        else if (copias !== crudo?.get("copias") || !noches.exists()) escribir(noches, copias.toString())
        escribir(archivo, (if (copias == null) nuevo else JsonObject(nuevo - "copias")).toString())
        crudo = nuevo
        synchronized(leidos) { leidos[archivo.path] = Marca(archivo) to nuevo }
        leidoEn = archivo.lastModified()
        /* cada cambio guardado actualiza la copia automática (si está activada), sin depender de la pantalla */
        ctx?.let { c -> runCatching { CopiaAutomatica.programar(c) } }
    }

    private fun escribir(f: File, texto: String) {
        val tmp = File(carpeta, "estado.tmp")
        tmp.writeText(texto)
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
    }

    /** Importa una copia .json. Devuelve un mensaje de error o null si salió bien. */
    fun importar(texto: String): String? {
        val o = runCatching { Json.parseToJsonElement(texto).jsonObject }.getOrNull()
            ?: return "Ese archivo no es una copia válida de Mi plata."
        if (o["items"] !is JsonArray || o["spent"] !is JsonArray) return "Ese archivo no es una copia válida de Mi plata."
        val migrado = runCatching { com.miplata.kotlin.nucleo.Periodo.migrarEstado(o) }.getOrElse { return "No pude leer la copia: ${it.message}" }
        runCatching { Estado.desdeJson(migrado) }.onFailure { return "No pude leer la copia: ${it.message}" }
        guardar(migrado)
        return null
    }

    fun exportar(): String = crudo?.toString() ?: "{}"

    /** El resumen del último período cerrado (null si todavía no cerraste ninguno con esta versión). */
    fun resumenAnterior(): com.miplata.kotlin.nucleo.ResumenPeriodo? =
        com.miplata.kotlin.nucleo.ResumenPeriodo.desdeJson(crudo?.get(com.miplata.kotlin.nucleo.ResumenPeriodo.CLAVE))
    fun marcarResumenVisto() {
        val r = resumenAnterior() ?: return
        if (!r.visto) cambiarCampo(com.miplata.kotlin.nucleo.ResumenPeriodo.CLAVE, r.copy(visto = true).aJson())
    }

    /** Días con copia diaria guardada en el teléfono (del más nuevo al más viejo). */
    fun diasHistorial(): List<String> = Historial.dias(carpeta)

    /** Vuelve a cómo estaban los datos ese día. Devuelve un mensaje de error o null si salió bien. */
    fun restaurarDia(dia: String): String? {
        val texto = Historial.leer(carpeta, dia) ?: return "No encontré la copia de ese día."
        /* la copia del día no trae las de cada noche (van aparte): se conservan las que hay */
        val noche = crudo?.get("copias")
        return importar(if (noche == null) texto else runCatching { val o = Json.parseToJsonElement(texto).jsonObject
            if (o["copias"] != null) texto else JsonObject(o + ("copias" to noche)).toString() }.getOrDefault(texto))
    }

    /** Id nuevo y único: la hora en milisegundos, o uno más que el mayor que ya exista (si dos se guardan en el mismo milisegundo). */
    internal fun nuevoId(o: JsonObject?): Long {
        var max = 0L
        listOf("spent", "fondoUsos", "ajustes", "metas", "meDeben").forEach { k ->
            (o?.get(k) as? JsonArray)?.forEach { e -> (e as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull?.let { if (it > max) max = it } } }
        return maxOf(System.currentTimeMillis(), max + 1)
    }

    /** Cambia los datos. Si cambiaron los gastos/entradas, el saldo de "Mis cuentas" se mueve igual:
        un gasto lo baja, una entrada lo sube (moverCuenta = false para no tocarlo).
        Lo pagado o cobrado en efectivo mueve la cuenta "Efectivo"; lo demás, Mercado Pago. */
    internal fun cambiar(moverCuenta: Boolean = true, f: MutableMap<String, JsonElement>.() -> Unit) {
        val antes = crudo ?: return
        val m = antes.toMutableMap()
        m.f()
        m["upd"] = JsonPrimitive(System.currentTimeMillis())
        var nuevo = JsonObject(m)
        if (moverCuenta) {
            val (mpAhora, efAhora) = efectoEnCuentas(nuevo)
            val (mpAntes, efAntes) = efectoEnCuentas(antes)
            val dMp = mpAhora - mpAntes
            val dEf = efAhora - efAntes
            if (Math.abs(dMp) >= 0.005) nuevo = sumarAMercadoPago(nuevo, dMp)
            if (Math.abs(dEf) >= 0.005) nuevo = sumarAEfectivo(nuevo, dEf)
        }
        guardar(nuevo)
    }

    internal fun MutableMap<String, JsonElement>.spent(): MutableList<JsonElement> =
        ((this["spent"] as? JsonArray)?.toMutableList() ?: mutableListOf())

    /** Anota un gasto (o una entrada si `entrada`). Igual que la app original. */
    /** Anota un gasto o entrada. Devuelve el id (el nuevo, o el que se editó). */
    fun anotar(monto: Double, nota: String, categoria: String?, entrada: Boolean, meLoDevuelven: Boolean,
               fecha: String = Fechas.hoy(), editarId: Long? = null, moverCuenta: Boolean = true, efectivo: Boolean = false): Long = AccionesMovimientos.anotar(this, monto, nota, categoria, entrada, meLoDevuelven, fecha, editarId, moverCuenta, efectivo)

    fun borrarMovimiento(id: Long) = AccionesMovimientos.borrarMovimiento(this, id)

    /** "Me lo devolvieron": el gasto deja de contar en el saldo (dev = 2). */
    fun marcarDevuelto(id: Long) = AccionesMovimientos.marcarDevuelto(this, id)

    /* ---------- Compras del taller ---------- */
    fun guardarTaller(t: com.miplata.kotlin.nucleo.Taller) = AccionesTaller.guardarTaller(this, t)

    /** Una compra para los muchachos: tu parte como gasto común y la de cada uno en "Me deben".
        En total baja de Mercado Pago lo que pagaste (miParte + la de todos). */
    fun anotarTaller(fecha: String, miParte: Double, detalle: String, partes: List<Pair<com.miplata.kotlin.nucleo.Muchacho, Double>>,
                     queLlevo: Map<String, String> = emptyMap(), suelto: Boolean = false, efectivo: Boolean = false) = AccionesTaller.anotarTaller(this, fecha, miParte, detalle, partes, queLlevo, suelto, efectivo)

    /* ---------- Plata a favor de un compañero ----------
       Cuando un compañero te da plata (antes de comprar, o más de lo que debía y no tenías vuelto),
       se anota como un "Me deben" negativo con su nombre: la plata entra a tu cuenta (Efectivo o Mercado Pago)
       pero no es tuya, así que no te sube el límite del día. Con eso se van pagando sus deudas, de la más vieja a la más nueva. */

    /** Te dio `dado` (en efectivo o por transferencia). Paga sus deudas (primero `primero`, si se indica) y lo que sobra:
        si `dejarAFavor`, queda a su favor para la próxima; si no, es porque le diste el vuelto. */
    fun cobrarPersona(tp: String, nombre: String, dado: Double, efectivo: Boolean, dejarAFavor: Boolean, primero: Long? = null,
                      medioVuelto: String? = null) = AccionesMovimientos.cobrarPersona(this, tp, nombre, dado, efectivo, dejarAFavor, primero, medioVuelto)

    /** Plata que te pasó un compañero por Mercado Pago SIN tener pedido anotado: es un adelanto.
        Queda a su favor (no suma a tu día) y cuando anotes su pedido se descuenta solo. Devuelve el id. */
    fun favorPorMP(tp: String, nombre: String, monto: Double): Long = AccionesMovimientos.favorPorMP(this, tp, nombre, monto)
    /** "No, es para mí": el adelanto pasa a ser una entrada común (suma a tu día). false = ya se usó para un pedido. */
    fun favorAEntrada(id: Long, nombre: String): Boolean = AccionesMovimientos.favorAEntrada(this, id, nombre)

    /** Una entrada de Mercado Pago que la app anotó sola (de los últimos 3 días) y que todavía no se usó como pago.
        `esDe` decide si el nombre de quien la mandó es la persona que buscás. */
    data class EntradaSuelta(val id: Long, val nombre: String, val monto: Double, val fecha: String)
    fun entradaMPSuelta(esDe: (String) -> Boolean): EntradaSuelta? = AccionesMovimientos.entradaMPSuelta(this, esDe)
    /** "Sí, es este pago" de un compañero del taller: la entrada pasa a ser plata a su favor y paga sus deudas (`primero` antes). */
    fun entradaAFavor(id: Long, tp: String, nombre: String, primero: Long? = null) = AccionesMovimientos.entradaAFavor(this, id, tp, nombre, primero)
    /** "Sí, es este pago" de una deuda anotada a mano: la entrada paga la deuda (entera o a cuenta) y deja de sumar a tu día.
        Lo que sobre de la entrada sigue como entrada. */
    fun entradaPagaDeuda(entrada: Long, deuda: Long) = AccionesMovimientos.entradaPagaDeuda(this, entrada, deuda)

    /** El vuelto salió por otro lado del que la app lo descontó: la app sacó `monto` del vuelto de un medio
        y en realidad lo diste con el otro. Se anota un movimiento interno (no cuenta en el límite del día)
        que pasa esa plata de una cuenta a la otra. `vueltoEnEfectivo` = cómo diste el vuelto de verdad. */
    fun corregirVuelto(tp: String?, nombre: String, monto: Double, vueltoEnEfectivo: Boolean) = AccionesMovimientos.corregirVuelto(this, tp, nombre, monto, vueltoEnEfectivo)

    /** Corrige cómo te pagaron algo ya cobrado. `total` = lo que te entregó para esto; `enEfectivo` = cuánto de eso fue en efectivo
        (el resto, por transferencia; se cuenta primero la transferencia). Si te dio menos, lo que falta vuelve a "Me deben".
        Devuelve lo que sobró (transferencia, efectivo) para dejarlo a su favor si corresponde. Las cuentas se acomodan solas. */
    fun cambiarCobro(id: Long, total: Double, enEfectivo: Double): Pair<Double, Double> = AccionesMovimientos.cambiarCobro(this, id, total, enEfectivo)

    /** Usa la plata a favor de `tp` para pagar sus deudas. Lo que se usa queda cobrado; lo que sobra sigue a favor
        (o la deuda que no alcanza, sigue debiéndose). Trabaja sobre la lista de movimientos que recibe. */
    internal fun saldarConFavor(lista: MutableList<JsonElement>, tp: String, primero: Long? = null) {
        fun obj(i: Int) = lista[i] as JsonObject
        fun idDe(i: Int) = obj(i)["id"].num().toLong()
        fun suyos(neg: Boolean) = lista.indices.filter { i ->
            val x = lista[i] as? JsonObject ?: return@filter false
            x["tp"].texto() == tp && x["dev"].num().toInt() == 1 && !x["meta"].verdadero() && (x["amt"].num() < 0) == neg && x["amt"].num() != 0.0
        }.sortedWith(compareBy({ if (idDe(it) == primero) 0 else 1 }, { obj(it)["date"].texto() ?: "" }, { idDe(it) })).toMutableList()
        val creditos = suyos(true)
        val deudas = suyos(false)
        val hoy = Fechas.hoy()
        var proximoId = nuevoId(JsonObject(mapOf("spent" to JsonArray(lista))))
        /* parte un movimiento: el original queda con `resto`; uno nuevo, igual, con `usado` y ya cobrado */
        fun cobrar(i: Int, usado: Double, resto: Double, medio: String) {
            val x = obj(i); val signo = if (x["amt"].num() < 0) -1 else 1
            val marcas = mapOf("dev" to JsonPrimitive(2), "cob" to JsonPrimitive(hoy), "cobMed" to JsonPrimitive(medio))
            if (resto < 0.005) lista[i] = JsonObject(x + marcas)
            else {
                lista[i] = JsonObject(x + ("amt" to num(signo * com.miplata.kotlin.nucleo.redondear2(resto))))
                lista += JsonObject(x + mapOf("id" to JsonPrimitive(proximoId++), "amt" to num(signo * com.miplata.kotlin.nucleo.redondear2(usado))) + marcas)
            }
        }
        while (creditos.isNotEmpty() && deudas.isNotEmpty()) {
            val c = creditos.first(); val d = deudas.first()
            val tengo = -obj(c)["amt"].num(); val debe = obj(d)["amt"].num()
            val medio = obj(c)["med"].texto() ?: MEDIO_MP
            val usa = Math.min(tengo, debe)
            /* la deuda se paga con la plata que te dio (por donde te la dio); esa plata a favor se gasta (se anula) */
            cobrar(d, usa, debe - usa, medio)
            cobrar(c, usa, tengo - usa, medio)
            if (debe - usa < 0.005) deudas.removeAt(0)
            if (tengo - usa < 0.005) creditos.removeAt(0)
        }
    }

    /** Marca o desmarca un gasto importante como pagado. */
    /** Gasto importante pagado / pendiente. Con `medio` ("mp" o "ef") baja `monto` de esa cuenta;
        al volverlo a pendiente, esa plata vuelve a la misma cuenta. Sin medio: solo la marca. */
    fun marcarPagado(indice: Int, pagado: Boolean, medio: String? = null, monto: Double = 0.0) = AccionesGastosFijos.marcarPagado(this, indice, pagado, medio, monto)

    /** Pone la marca de pagado/pendiente y devuelve (medio, monto) a mover en las cuentas (monto negativo = sale). */
    internal fun marcaDePago(m: MutableMap<String, JsonElement>, pagado: Boolean, medio: String?, monto: Double): Pair<String, Double>? {
        if (pagado) {
            if (m["p"].verdadero()) return null                 // ya estaba pagado: no se descuenta dos veces
            m["p"] = JsonPrimitive(true)
            if (medio == null || monto < 0.005) return null
            val r = com.miplata.kotlin.nucleo.redondear2(monto)
            m["pMed"] = JsonPrimitive(medio); m["pMonto"] = num(r)
            return medio to -r
        }
        m["p"] = JsonPrimitive(false)
        val antes = m["pMed"].texto(); val cuanto = m["pMonto"].num()
        m.remove("pMed"); m.remove("pMonto")
        return if (antes != null && cuanto > 0.005) antes to cuanto else null
    }
    internal fun moverPago(datos: MutableMap<String, JsonElement>, mover: Pair<String, Double>?) {
        val (medio, monto) = mover ?: return
        val o = when {
            medio == MEDIO_EFECTIVO -> sumarAEfectivo(JsonObject(datos), monto)
            medio.startsWith(MEDIO_CUENTA) -> sumarACuenta(JsonObject(datos), medio.removePrefix(MEDIO_CUENTA), monto)
            else -> sumarAMercadoPago(JsonObject(datos), monto)
        }
        o["cuentas"]?.let { datos["cuentas"] = it }
    }

    /** Cambio general sobre el JSON completo. */
    fun cambiarTodo(f: (JsonObject) -> JsonObject) {
        val actual = crudo ?: return
        val nuevo = f(actual).toMutableMap()
        nuevo["upd"] = JsonPrimitive(System.currentTimeMillis())
        guardar(JsonObject(nuevo))
    }

    /** Cambia campos de un gasto importante (null = borrar el campo). */
    fun cambiarItem(k: Int, campos: Map<String, JsonElement?>) = AccionesGastosFijos.cambiarItem(this, k, campos)

    fun cambiarMontoItem(k: Int, monto: Double) = AccionesGastosFijos.cambiarMontoItem(this, k, monto)

    /** Gasto importante nuevo: con el período empezado se descuenta desde hoy (como la app original). */
    /* ---------- Mis planes ---------- */
    internal fun cambiarPlanes(f: (MutableList<JsonObject>) -> Unit) = cambiar(moverCuenta = false) {
        val l = (this["planes"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.toMutableList() ?: mutableListOf()
        f(l); this["planes"] = JsonArray(l)
    }
    internal fun cambiarPlan(id: Long, f: (MutableMap<String, JsonElement>) -> Unit) = cambiarPlanes { l ->
        val i = l.indexOfFirst { it["id"].num().toLong() == id }
        if (i >= 0) { val m = l[i].toMutableMap(); f(m); l[i] = JsonObject(m) }
    }
    fun guardarPlan(id: Long?, nombre: String, total: Double, meses: Int) = AccionesGastosFijos.guardarPlan(this, id, nombre, total, meses)

    /** 💰 Dónde guardás la plata del plan: `cuenta` (ej. "Radiador") o null = Mercado Pago.
        Con `mover`, la cuota pasa en Mis cuentas del lugar viejo al nuevo (la cuenta nueva se crea destildada:
        no es plata del día a día). La transferencia de verdad la hacés vos en Mercado Pago. */
    fun apartarPlan(id: Long, cuenta: String?, mover: Boolean) = AccionesGastosFijos.apartarPlan(this, id, cuenta, mover)

    /** Devolver (o volver a apartar) la plata de un plan con cuenta propia: `aMercadoPago` = de la cuenta a Mercado Pago. */
    fun moverPlataPlan(id: Long, aMercadoPago: Boolean) = AccionesGastosFijos.moverPlataPlan(this, id, aMercadoPago)
    fun borrarPlan(id: Long) = AccionesGastosFijos.borrarPlan(this, id)
    /** Activar: se descuenta desde hoy (o desde el cobro si el período todavía no empezó). Desactivar: la plata vuelve. */
    fun activarPlan(id: Long, on: Boolean) = AccionesGastosFijos.activarPlan(this, id, on)
    /** Dejar un plan para el mes que viene: no toca este período; al cobrar se activa solo. */
    fun planParaProximo(id: Long, on: Boolean) = AccionesGastosFijos.planParaProximo(this, id, on)
    /** Pagado / pendiente. Si decís con qué lo pagaste (`medio`), baja `monto` de esa cuenta;
        al volverlo a pendiente, esa plata vuelve a la misma cuenta. */
    fun marcarPlanPagado(id: Long, pagado: Boolean, medio: String? = null, monto: Double = 0.0) = AccionesGastosFijos.marcarPlanPagado(this, id, pagado, medio, monto)

    fun agregarItem(): Int = AccionesGastosFijos.agregarItem(this)

    fun quitarItem(k: Int) = AccionesGastosFijos.quitarItem(this, k)

    /* ---------- 🤝 Le debo a Mariela (lo manda Mis vacaciones) ---------- */
    fun recibirDeudas(viaje: String, llegan: List<com.miplata.kotlin.nucleo.DeudaMia>): Boolean = AccionesGastosFijos.recibirDeudas(this, viaje, llegan)
    fun devolverDeudas(medio: String?, monto: Double) = AccionesGastosFijos.devolverDeudas(this, medio, monto)
    fun corregirDeuda(id: String, monto: Double, vence: String) = cambiarTodo { com.miplata.kotlin.nucleo.LeDebo.corregir(it, id, monto, vence) }
    fun quitarDeudas(ids: Collection<String>) = cambiarTodo { com.miplata.kotlin.nucleo.LeDebo.quitar(it, ids) }

    /* ---------- Vacaciones y Mi aguinaldo (ventanitas dentro de Mi plata) ---------- */

    /** Guarda la simulación tal cual: no toca ningún número. */
    /** 🛒 Lista del súper (no toca tus números: se guarda aparte dentro de la copia). */
    fun guardarSuper(s: com.miplata.kotlin.nucleo.Super) = AccionesSueldo.guardarSuper(this, s)
    fun guardarVacaciones(v: com.miplata.kotlin.nucleo.Vacaciones) = cambiarCampo(com.miplata.kotlin.nucleo.Vacaciones.CLAVE, v.aJson())
    /** Varios viajes posibles: guarda el abierto y abre otro (null = uno nuevo, Vacaciones.COPIAR = copia del abierto). */
    fun cambiarDeViaje(actual: com.miplata.kotlin.nucleo.Vacaciones, elegido: Int?) =
        cambiarTodo { JsonObject(it + com.miplata.kotlin.nucleo.Vacaciones.cambiar(it, actual, elegido)) }
    /** Borra el viaje abierto (abre el siguiente guardado). */
    fun borrarViaje() = cambiarTodo { JsonObject(it + com.miplata.kotlin.nucleo.Vacaciones.borrar(it)) }

    /** Carga las vacaciones como UN gasto importante del período (no se repite el mes que viene).
        Si se pagan con plata aparte (aguinaldo/ahorro), esa plata entra junto con el gasto y el límite
        de cada día queda igual; si hay aguinaldo cargado con una parte "Vacaciones", se descuenta de ahí. */
    fun cargarVacaciones(v: com.miplata.kotlin.nucleo.Vacaciones): Int = AccionesSueldo.cargarVacaciones(this, v)

    /** Un gasto importante que no se repite. aparte = entra también la plata aparte (el día no cambia).
        parteAgui = de qué parte del aguinaldo sale (queda anotado como uso). */
    internal fun gastoAparte(nombre: String, monto: Double, aparte: Boolean, parteAgui: String?, mas: Map<String, JsonElement> = emptyMap()): Int {
        val k = agregarItem()
        cambiarTodo { o ->
            val items = (o["items"] as? JsonArray)?.toMutableList() ?: return@cambiarTodo o
            val it = (items.getOrNull(k) as? JsonObject)?.toMutableMap() ?: return@cambiarTodo o
            it["n"] = JsonPrimitive(nombre); it["a"] = com.miplata.kotlin.nucleo.num(monto); it["f"] = JsonPrimitive(false)
            it.putAll(mas)
            var o2 = o
            if (aparte) {
                val id = nuevoId(o); it["vac"] = JsonPrimitive(id)
                if (parteAgui != null) o2 = conUsoAgui(o, com.miplata.kotlin.nucleo.UsoAgui(id, parteAgui, nombre, monto, Fechas.hoy(), "gasto", id))
            }
            items[k] = JsonObject(it)
            sincronizarAparte(JsonObject(o2 + ("items" to JsonArray(items))))
        }
        return k
    }

    internal fun conUsoAgui(o: JsonObject, u: com.miplata.kotlin.nucleo.UsoAgui): JsonObject {
        val a = com.miplata.kotlin.nucleo.Aguinaldo.desde(o)
        return JsonObject(o + (com.miplata.kotlin.nucleo.Aguinaldo.CLAVE to a.copy(usos = a.usos + u).aJson()))
    }

    /** Mi aguinaldo: cuánto cobraste y cómo lo repartís. No toca tu día. */
    fun guardarAguinaldo(cobrado: Double, partes: List<com.miplata.kotlin.nucleo.ParteAgui>) = AccionesSueldo.guardarAguinaldo(this, cobrado, partes)

    /** Usar plata de una parte del aguinaldo: como = "gasto" (gasto importante del mes, tu día no cambia)
        o "dias" (se suma y se reparte entre hoy y los días que quedan). */
    fun usarAguinaldo(parte: String, nombre: String, monto: Double, como: String) = AccionesSueldo.usarAguinaldo(this, parte, nombre, monto, como)
    fun pasarAguinaldoAMP(monto: Double) = AccionesSueldo.pasarAguinaldoAMP(this, monto)
    fun cuentaAguinaldo(): String? = crudo?.let { AccionesSueldo.cuentaAguinaldo(it) }

    /** Deshacer un uso del aguinaldo: la plata vuelve a su parte y se va el gasto o lo repartido. */
    fun deshacerUsoAguinaldo(id: Long) = AccionesSueldo.deshacerUsoAguinaldo(this, id)

    /** La plata aparte sigue siempre a su gasto, pedazo por pedazo (mismo monto y mismo día desde el que cuenta):
        si cambia el monto, cambia igual; si se borra el gasto, se va (y vuelve a su parte del aguinaldo). Así tu día no se mueve. */
    internal fun sincronizarAparte(o: JsonObject): JsonObject {
        val sinVac = lista(o, "ajustes").filter { (it as? JsonObject)?.get("vac") == null }.toMutableList()
        val conVac = (o["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.filter { it["vac"] != null }
        conVac.forEach { item ->
            val id = item["vac"].num().toLong()
            val d = item["d"]?.takeIf { (it as? JsonPrimitive)?.content?.isNotEmpty() == true } ?: JsonNull
            val x = item["x"].let { (it as? JsonArray).orEmpty().mapNotNull { e -> e as? JsonObject } }
            val base = item["a"].num() - x.sumOf { it["amt"].num() }
            fun pedazo(n: Int, amt: Double, desde: JsonElement) = JsonObject(mapOf("id" to JsonPrimitive(id + n),
                "date" to JsonPrimitive(Fechas.hoy()), "desde" to desde, "amt" to com.miplata.kotlin.nucleo.num(com.miplata.kotlin.nucleo.redondear2(amt)),
                "note" to JsonPrimitive("$APARTE: ${item["n"].texto() ?: ""}"), "vac" to JsonPrimitive(id)))
            sinVac += pedazo(0, base, d)
            x.forEachIndexed { i, e -> sinVac += pedazo(i + 1, e["amt"].num(), e["desde"] ?: JsonNull) }
        }
        var r = JsonObject(o + ("ajustes" to JsonArray(sinVac)))
        if (o[com.miplata.kotlin.nucleo.Aguinaldo.CLAVE] != null) {
            val montos = conVac.associate { it["vac"].num().toLong() to it["a"].num() }
            val a = com.miplata.kotlin.nucleo.Aguinaldo.desde(o)
            /* solo actualiza el monto: si el gasto ya no está porque empezó otro período, la plata ya se usó y no vuelve */
            val usos = a.usos.map { u -> u.vac?.let { montos[it] }?.let { u.copy(amt = it) } ?: u }
            r = JsonObject(r + (com.miplata.kotlin.nucleo.Aguinaldo.CLAVE to a.copy(usos = usos).aJson()))
        }
        return r
    }

    /** Ingresos: cambia la lista y el sueldo pasa a ser la suma (como la app original). */
    fun guardarIngresos(lista: List<Pair<String, Double>>) = AccionesSueldo.guardarIngresos(this, lista)

    fun cambiarCampo(clave: String, valor: JsonElement) = cambiarTodo { JsonObject(it + (clave to valor)) }

    fun guardarProximos(lista: List<Pair<String, Double>>) = AccionesSueldo.guardarProximos(this, lista)

    /** Empieza el período nuevo. Devuelve los gastos en cuotas que se terminaron de pagar. */
    fun periodoNuevo(previo: Double, inicio: String, fin: String): List<String> = AccionesSueldo.periodoNuevo(this, previo, inicio, fin)

    /** Período nuevo desde la ventanita del cobro: el sueldo nuevo va a la categoría "Sueldo" (los otros ingresos quedan). */
    fun periodoNuevoConSueldo(sueldo: Double, previo: Double, inicio: String, fin: String): List<String> = AccionesSueldo.periodoNuevoConSueldo(this, sueldo, previo, inicio, fin)
    /** "Todavía no depositaron": vuelve a preguntar en una hora. */
    fun cobroTodaviaNo() = cambiarCampo("cobroNo", JsonPrimitive(System.currentTimeMillis() + com.miplata.kotlin.nucleo.Cobro.ESPERA_MS))
    /** Aguinaldo de una temporada nueva (desde la ventanita): empieza de cero con lo cobrado; las partes quedan con sus nombres. */
    fun cargarAguinaldoNuevo(cobrado: Double) = AccionesSueldo.cargarAguinaldoNuevo(this, cobrado)
    /* ---------- 🧾 Mi sueldo (diagrama, recibos, "Se lo debo al mes"): no toca tu día ---------- */
    fun guardarMiSueldo(s: com.miplata.kotlin.nucleo.MiSueldo) = cambiarCampo(com.miplata.kotlin.nucleo.MiSueldo.CLAVE, s.aJson())

    /** Devuelve al mes, con plata del aguinaldo, todo lo que sacaste: se reparte entre hoy y los días que quedan.
        Usa lo que tengas sin repartir del aguinaldo (queda anotado en la parte "Devuelto al mes"). Devuelve el monto, o 0 si no alcanza. */
    fun devolverDeudasConAguinaldo(): Double = AccionesSueldo.devolverDeudasConAguinaldo(this)

    /* ---------- 📸 Reajuste con capturas de Mercado Pago ---------- */

    /** Anota los movimientos que elegiste y deja Mis cuentas igual que Mercado Pago:
        Mercado Pago = el saldo de la captura, Efectivo = lo que tenés en la mano (null = no tocar),
        y las reservas leídas en las cuentas que se llamen igual.
        - Lo que te mandó alguien de "Repartir siempre" (ej.: Mariela) se reparte en los días que quedan, como el aviso de MP.
        - Los gastos con su clave en `aguinaldo` van también a "Se lo debo al mes" (se devuelven con el aguinaldo).
        - Si después de anotar todo las cuentas no cierran con lo que pusiste, la diferencia se anota como
          "Sin anotar" (gasto si falta plata, entrada si sobra), así el día queda igual que tu plata real.
        Devuelve cuántas cosas anotó. */
    fun reajustarConMP(movs: List<com.miplata.kotlin.nucleo.MovMP>, saldoMP: Double?, efectivo: Double?,
                       reservas: List<Pair<String, Double>>, repartirA: List<String> = emptyList(),
                       anotarDiferencia: Boolean = true, aguinaldo: Set<String> = emptySet(), diferenciaAlAguinaldo: Boolean = false): Int = AccionesMercadoPago.reajustarConMP(this, movs, saldoMP, efectivo, reservas, repartirA, anotarDiferencia, aguinaldo, diferenciaAlAguinaldo)

    /** Aguinaldo "Todavía no depositaron": mañana vuelve a preguntar. */
    fun aguiTodaviaNo() = cambiarCampo("aguiNo", JsonPrimitive(Fechas.hoy()))

    internal fun lista(o: JsonObject, clave: String) = (o[clave] as? JsonArray)?.toMutableList() ?: mutableListOf()

    /* ---- Fondo de ahorro: el código está en AlmacenFondo.kt ---- */
    /** Sacar plata del fondo. para = "hoy" (suma al límite de hoy), "reparte" (se reparte entre los días que quedan) o "cubre" (cubre gastos ya hechos). */
    fun usarFondo(monto: Double, nota: String, para: String) = AccionesFondo.usarFondo(this, monto, nota, para)
    fun quitarUsoFondo(i: Int) = AccionesFondo.quitarUsoFondo(this, i)
    /** "Lo dejo en disponible de Mercado Pago": el colchón que no se pasó a la reserva se usa y se reparte en los días que quedan.
        A diferencia de usarFondo, la plata nunca estuvo en la Reserva: no toca Mis cuentas ni "ya pasado". */
    fun dejarEnDisponible(monto: Double) = AccionesFondo.dejarEnDisponible(this, monto)
    /** "Ya lo pasé a la reserva": además, en Mis cuentas, la plata pasa de Mercado Pago a la Reserva. */
    fun sumarPasado(monto: Double) = AccionesFondo.sumarPasado(this, monto)

    /* ---- Mis cuentas: el código está en AlmacenCuentas.kt ---- */
    /** Desde Ajustes: "Ya pasé a la reserva (en total)". Lo que cambió también pasa de Mercado Pago a la Reserva. */
    fun fijarPasado(total: Double) = AccionesCuentas.fijarPasado(this, total)

    data class CuentaEditable(val n: String, val m: Double, val cuenta: Boolean)
    fun guardarCuentas(l: List<CuentaEditable>) = AccionesCuentas.guardarCuentas(this, l)

    /** Mercado Pago te paga rendimientos todos los días: los que calcula la app se suman solos a Mis cuentas
        (lo de la plata disponible a Mercado Pago, lo del fondo a la Reserva). true = cambió algo. */
    fun aplicarRendimientos(hoy: String = Fechas.hoy()): Boolean = AccionesCuentas.aplicarRendimientos(this, hoy)

    /** Recomposición: la diferencia con las cuentas se reparte desde mañana (como "Ajustar con las cuentas"). */
    fun agregarRecomposicion(monto: Double) = AccionesFondo.agregarRecomposicion(this, monto)
    fun quitarRecomposicion(i: Int) = AccionesFondo.quitarRecomposicion(this, i)

    /** Plata que te entró a Mercado Pago y se reparte en partes iguales entre hoy y los días que quedan del período
        (no sube solo el límite de hoy). Sube el saldo de Mercado Pago en Mis cuentas. */
    fun entradaRepartida(monto: Double, nota: String, fecha: String = Fechas.hoy()): Long = AccionesFondo.entradaRepartida(this, monto, nota, fecha)

    /** Cambia la tasa desde HOY: los días que ya pasaron siguen con la tasa de antes (como Mercado Pago). */
    fun cambiarTasa(nueva: Double, auto: Boolean? = null) = AccionesFondo.cambiarTasa(this, nueva, auto)

    /* ---------- Plata que entra por Mercado Pago (se anota sola desde la notificación) ---------- */

    /** Entrada común a Mercado Pago (suma a tu día). Devuelve el id, para poder deshacerla. */
    fun anotarEntradaMP(monto: Double, nota: String): Long = AccionesMercadoPago.anotarEntradaMP(this, monto, nota)

    /** Marca como cobradas por Mercado Pago esas deudas de "Me deben" (la plata entra sola a Mercado Pago). */
    fun cobrarPorMP(ids: List<Long>) = AccionesMercadoPago.cobrarPorMP(this, ids)

    /** Pago parcial por Mercado Pago de una deuda de "Me deben": la deuda se parte en dos, lo pagado queda cobrado
        (dev = 2) y lo que falta sigue debiendo. El gasto total no cambia; Mercado Pago sube lo que te pagaron.
        Devuelve el id de la parte cobrada (para poder deshacerlo). */
    fun cobrarParcialMP(id: Long, monto: Double): Long = AccionesMercadoPago.cobrarParcialMP(this, id, monto)

    /** Deshacer lo que se anotó solo: borra la entrada / el reparto, o vuelve las deudas a "Me deben". */
    fun deshacerEntradaMP(entrada: Long, repartida: Long, cobradas: List<Long>,
                          parcialNuevo: Long = 0L, parcialDe: Long = 0L, parcialMonto: Double = 0.0) = AccionesMercadoPago.deshacerEntradaMP(this, entrada, repartida, cobradas, parcialNuevo, parcialDe, parcialMonto)

    /** Activar o apagar el fondo de ahorro (cuenta desde hoy: no toca lo que ya tenías). */
    fun activarFondo(on: Boolean) = AccionesFondo.activarFondo(this, on)
    /** Desde el día [dia] de cada mes, lo que sobra se reparte en los días que quedan en vez de ir al fondo (0 = nunca). */
    fun sobraSeReparte(dia: Int) = AccionesFondo.sobraSeReparte(this, dia)
    fun activarRendFondo(on: Boolean) = AccionesFondo.activarRendFondo(this, on)
    fun activarRendDisp(on: Boolean) = AccionesFondo.activarRendDisp(this, on)

    /* ---- Objetivo por día y recalibrar (igual que aplicarObjetivo / recalibrar) ---- */
    fun aplicarObjetivo(valor: Double) = AccionesFondo.aplicarObjetivo(this, valor)
    fun recalibrar() = AccionesFondo.recalibrar(this)
    fun quitarRecalibracion() = AccionesFondo.quitarRecalibracion(this)
    /** 🔄 Empezar de hoy: con las cuentas ya guardadas, el saldo pasa a ser lo que tenés y se recalibra desde hoy. */
    fun arrancarDeHoy() = cambiarTodo { com.miplata.kotlin.nucleo.ArrancarHoy.aplicar(it, Fechas.hoy(), nuevoId(it)) }

    /* ---- Metas ---- */
    fun guardarMeta(id: Long?, n: String, t: Double, g0: Double, f: String) = AccionesFondo.guardarMeta(this, id, n, t, g0, f)
    fun quitarMeta(id: Long) = AccionesFondo.quitarMeta(this, id)
    fun aportar(id: Long, nombre: String, monto: Double) = AccionesFondo.aportar(this, id, nombre, monto)

    /* ---- Me deben ---- */
    /** Cobrado. `previo` = viene del período anterior: la plata entra hoy como una entrada.
        `efectivo` = te pagó en mano: la plata va a la cuenta Efectivo, no a Mercado Pago.
        `monto` = lo que te dio, si es menos que la deuda (pagó una parte): lo demás sigue en "Me deben". null = todo. */
    fun cobrado(id: Long, previo: Boolean, efectivo: Boolean = false, monto: Double? = null) = AccionesMovimientos.cobrado(this, id, previo, efectivo, monto)
    /** "Me lo dejo yo": la plata que un compañero tenía a su favor pasa a ser tuya.
        Las cuentas no se mueven (esa plata ya estaba en tu efectivo o en Mercado Pago);
        queda como una entrada de hoy, así te suma a lo que tenés para gastar. */
    fun meLoDejo(ids: Collection<Long>) = AccionesMovimientos.meLoDejo(this, ids)
    /** No me lo van a pagar: pasa a ser un gasto propio. */
    fun noPagaron(id: Long, previo: Boolean) = AccionesMovimientos.noPagaron(this, id, previo)

    /* ---- PIN ---- */
    fun pinCorrecto(pin: String): Boolean { val e = estado ?: return false; return e.pin.isNotEmpty() && Seguridad.hashPin(pin, e.salt) == e.pin }
    fun ponerPin(pin: String) = cambiarTodo { o -> val sal = Seguridad.nuevaSal()
        JsonObject(o + mapOf("salt" to JsonPrimitive(sal), "pin" to JsonPrimitive(Seguridad.hashPin(pin, sal)))) }
    fun quitarPin() = cambiarTodo { o -> JsonObject(o - "pin" - "salt") }

    /** Borra todos los datos de la app (deja una copia de respaldo interna por si fue sin querer). */
    fun borrarTodo() {
        if (!real.exists()) runCatching { Historial.anotar(carpeta, archivo) }
        if (archivo.exists()) archivo.copyTo(respaldo, overwrite = true)
        archivo.delete(); noches.delete(); crudo = null
    }

    /** Empezar de cero sin copia (como la introducción de Mi plata). */
    fun empezarDeCero(nombre: String, sueldo: Double, inicio: String, fin: String, gastos: List<Pair<String, Double>>) {
        val items = gastos.filter { it.first.isNotBlank() || it.second > 0 }.map { (n, a) ->
            JsonObject(mapOf("n" to JsonPrimitive(n), "a" to num(a), "p" to JsonPrimitive(false), "f" to JsonPrimitive(true), "v" to JsonPrimitive(false))) }
        guardar(JsonObject(mapOf(
            "sueldo" to num(sueldo), "previo" to JsonPrimitive(0), "bienvenida" to JsonPrimitive(true),
            "ingresos" to JsonArray(listOf(JsonObject(mapOf("cat" to JsonPrimitive("Sueldo"), "a" to num(sueldo))))),
            "start" to JsonPrimitive(inicio), "end" to JsonPrimitive(fin), "items" to JsonArray(items), "spent" to JsonArray(emptyList()),
            "recal" to JsonNull, "nombre" to JsonPrimitive(nombre), "ipcMig" to JsonPrimitive(1), "tema" to JsonPrimitive("auto"), "color" to JsonPrimitive("violeta"),
        )))
    }

    /** Aplica un cambio solo si devuelve algo (no toca la fecha de actualización). */
    fun cambiarSiHace(f: (JsonObject) -> JsonObject?): Boolean {
        val nuevo = f(crudo ?: return false) ?: return false
        guardar(nuevo); return true
    }

    /* ---- Modo demo: los datos reales se guardan aparte y vuelven al salir ---- */
    val enDemo: Boolean get() = real.exists()
    fun entrarDemo(demo: JsonObject) { if (!enDemo && archivo.exists()) { val o = crudo; if (o != null) escribir(real, o.toString()) else archivo.copyTo(real, overwrite = true) }; guardar(demo) }
    fun salirDemo() { if (real.exists()) { val o = Json.parseToJsonElement(real.readText()).jsonObject; guardar(o); real.delete() } }
}
