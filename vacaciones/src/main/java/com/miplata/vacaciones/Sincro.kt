package com.miplata.vacaciones

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.miplata.kotlin.nucleo.ListaSalir
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.ViajeCompartido
import com.miplata.kotlin.nucleo.ViajeMarcado
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/* 👫 Viajar de a dos: Mis vacaciones compartido con otro teléfono, por Firebase (gratis, plan Spark).

   Qué se comparte: la Lista para salir (con quién tildó), lo que van gastando (con quién lo anotó), la plata en el bolsillo
   y el plan del viaje (lo arma el que compartió primero; al otro le llega solo). Las fotos de documentos NO: quedan en cada teléfono.

   Sin señal (la cordillera): todo se guarda igual en el teléfono y Firebase lo deja en cola; apenas hay señal lo manda solo.
   En Firebase queda así:  viajes/{código}/lista/{id}, /gastos/{id}, /estado/viaje, /estado/bolsillo y /gente/{usuario}.
   Cada registro guarda su contenido como texto JSON en "j" (el mismo formato que viajes.json).
   También se puede sumar alguien SIN la app, desde la página web docs/viaje (WEB_VIAJE + "#" + código): lee y escribe lo mismo. */

/** Los datos del proyecto de Firebase (de google-services.json). Vacíos = la app todavía no está conectada. */
object ConfigFirebase {
    const val CLAVE_API = "AIzaSyBoeZQ1niyZxlgQx3O4Kj_aNwQLEp_1QC8"   // la clave de Firebase va dentro de la app: lo que protege los datos son las reglas
    const val ID_APP = "1:363201645915:android:94447463f012fd2bf0de7e"
    const val PROYECTO = "mis-vacaciones-c570e"
    val listo: Boolean get() = CLAVE_API.isNotBlank() && ID_APP.isNotBlank() && PROYECTO.isNotBlank()
}

/** Espera una tarea de Firebase sin trabar la pantalla. */
private suspend fun <T> Task<T>.esperar(): T = suspendCancellableCoroutine { c ->
    addOnCompleteListener { t -> if (t.isSuccessful) c.resume(t.result) else c.resumeWithException(t.exception ?: Exception("Falló")) }
}

/** La página web para quien no tiene la app (Mariela abre el link y listo). El código va después del #. */
const val WEB_VIAJE = "https://bustosmartin181-dotcom.github.io/MiPlata-Kotlin/viaje/"

class Sincro private constructor(private val ctx: Context) {
    /** Los datos del teléfono (la pantalla los vuelve a crear al girar: siempre se usa el último). */
    lateinit var datos: Datos

    private val prefs = ctx.getSharedPreferences("compartir", Context.MODE_PRIVATE)
    /** El código del viaje compartido ("" = no se comparte). */
    var codigo by mutableStateOf(prefs.getString("codigo", "") ?: ""); private set
    /** Cómo se llama quien usa este teléfono (va en las tildes y los gastos). */
    var yo by mutableStateOf(prefs.getString("yo", "") ?: ""); private set
    /** true = este teléfono arma el plan del viaje (el que lo compartió); el otro lo recibe y no lo pisa. */
    var armaElPlan by mutableStateOf(prefs.getBoolean("plan", true)); private set
    /** Los nombres de los que viajan. */
    var gente by mutableStateOf<List<String>>(emptyList()); private set
    /** true = lo último que se vio salió del teléfono, no de internet (sin señal o recién abierta). */
    var sinSenal by mutableStateOf(true); private set
    /** Cuándo llegó el último cambio del otro teléfono (milisegundos). */
    var ultimoCambio by mutableLongStateOf(prefs.getLong("ultimo", 0L)); private set
    private val pendientesPor = mutableStateMapOf<String, Set<String>>()
    /** Los ids de lo que todavía no llegó a internet (gastos, renglones). */
    val pendientes: Set<String> get() = pendientesPor.values.flatten().toSet()

    val activo: Boolean get() = codigo.isNotBlank()
    /** El viaje que se comparte, esté abierto o guardado. Los demás viajes no se mandan ni se tocan. */
    val viaje: Vacaciones? get() = ViajeMarcado.viaje(datos.crudo, codigo)
    /** ¿El viaje que se ve es el compartido? */
    val esElAbierto: Boolean get() = activo && ViajeMarcado.abierto(datos.crudo, codigo)
    val configurado: Boolean get() = ConfigFirebase.listo
    /** "con Mariela" (vacío si todavía no se sumó nadie). */
    val conQuienes: String get() = ViajeCompartido.conQuienes(gente, yo)

    private val escuchas = mutableListOf<ListenerRegistration>()
    private var ultimosGastos: QuerySnapshot? = null
    private var ultimoEstado: QuerySnapshot? = null
    private val mano = Handler(Looper.getMainLooper())
    private var viajeEnEspera: String? = null
    private val mandarViaje = Runnable { viajeEnEspera?.let { mandarViajeYa(it) } }

    /* ---------------- Firebase ---------------- */

    private fun app(): FirebaseApp? {
        if (!configurado) return null
        return runCatching {
            FirebaseApp.getApps(ctx).firstOrNull { it.name == NOMBRE_APP } ?: FirebaseApp.initializeApp(ctx,
                FirebaseOptions.Builder().setApiKey(ConfigFirebase.CLAVE_API).setApplicationId(ConfigFirebase.ID_APP)
                    .setProjectId(ConfigFirebase.PROYECTO).build(), NOMBRE_APP)
        }.onFailure { Log.w(TAG, "Firebase no arrancó", it) }.getOrNull()
    }
    private fun db(): FirebaseFirestore? = app()?.let { FirebaseFirestore.getInstance(it) }
    private fun auth(): FirebaseAuth? = app()?.let { FirebaseAuth.getInstance(it) }
    private fun raiz(c: String = codigo): DocumentReference? = if (c.isBlank()) null else db()?.collection("viajes")?.document(c)

    /** Entra sin usuario ni clave (anónimo). La primera vez necesita internet; después queda guardado en el teléfono. */
    private suspend fun entrar(): String {
        val a = auth() ?: throw Exception("Falta conectar Firebase")
        a.currentUser?.let { return it.uid }
        return withTimeout(20_000) { a.signInAnonymously().esperar() }.user?.uid ?: throw Exception("No pude entrar")
    }

    /** Al abrir la app: si el viaje ya está compartido, se pone a escuchar los cambios del otro teléfono. */
    fun arrancar() {
        marcarElDeAntes()
        if (!activo || !configurado || escuchas.isNotEmpty()) return
        if (auth()?.currentUser != null) { escuchar(); subirCambio() }
        else MainScope().launch { runCatching { entrar(); escuchar() }.onFailure { Log.w(TAG, "No pude conectar", it) } }
    }

    /** Una sola vez: a lo que ya se compartía antes de separar los viajes, le pone la marca (si no, se dejaría de mandar). */
    private fun marcarElDeAntes() {
        if (!activo || prefs.getString("marcado", null) == codigo) return
        val mandado = leer(prefs.getString(if (armaElPlan) "viajeSubido" else "viajeAplicado", null))
        val nuevo = ViajeMarcado.marcarElDeAntes(datos.crudo, codigo, mandado)
        if (ViajeMarcado.viaje(nuevo, codigo) == null) return   // todavía no hay ningún viaje
        datos.cambiarYRecargar { nuevo }
        prefs.edit().putString("marcado", codigo).apply()
    }

    /* ---------------- empezar, sumarse, dejar ---------------- */

    /** Comparte el viaje abierto: crea el código y manda todo lo que hay. Devuelve un error para mostrar, o null si salió bien. */
    suspend fun crear(nombre: String): String? = runCatching {
        if (!configurado) return "Todavía falta conectar Firebase"
        val uid = entrar()
        val c = ViajeCompartido.nuevoCodigo()
        val r = raiz(c) ?: return "Todavía falta conectar Firebase"
        withTimeout(20_000) {
            r.set(mapOf("creado" to FieldValue.serverTimestamp(), "por" to nombre.trim())).esperar()
            r.collection("gente").document(uid).set(mapOf("n" to nombre.trim(), "u" to FieldValue.serverTimestamp())).esperar()
        }
        guardar(c, nombre, plan = true)
        datos.cambiarYRecargar { ViajeMarcado.marcarAbierto(it, c) }
        prefs.edit().putString("marcado", c).apply()
        /* le pone id a todo y lo manda */
        val v = Vacaciones.desde(datos.crudo)
        val lista = ViajeCompartido.conIds(datos.lista(v.fuera, v.enAuto, v.moneda))
        datos.ponerLista(lista)
        subirLista(ListaSalir(emptyList()), lista)
        if (v.destino.isNotBlank()) {
            val gastos = conIdsYQuien(emptyList(), datos.anotados(v.destino, v.fechaIda), yo)
            datos.ponerAnotados(v.destino, v.fechaIda, gastos)
            subirGastos(emptyList(), gastos)
            subirBolsillo(datos.bolsilloAJson(datos.bolsillo(v.destino, v.fechaIda)))
        }
        (datos.crudo[Vacaciones.CLAVE] as? JsonObject)?.let { mandarViajeYa(it.toString()) }
        prefs.edit().remove("cambioSubido").remove("resumenSubido").apply()
        subirCambio()
        escuchar()
        null
    }.getOrElse { errorEntendible(it) }

    /** Se suma a un viaje que compartió el otro: trae su plan, su lista y sus gastos (lo de este teléfono se reemplaza). */
    suspend fun unirse(texto: String, nombre: String): String? = runCatching {
        if (!configurado) return "Todavía falta conectar Firebase"
        val c = ViajeCompartido.normalizarCodigo(texto)
        if (c.isEmpty()) return "El código tiene 6 letras y números, como K7Q-4M2"
        val uid = entrar()
        val r = raiz(c) ?: return "Todavía falta conectar Firebase"
        val existe = withTimeout(20_000) { r.get(Source.SERVER).esperar() }.exists()
        if (!existe) return "No encontré ese código. Fijate que esté bien escrito."
        withTimeout(20_000) { r.collection("gente").document(uid).set(mapOf("n" to nombre.trim(), "u" to FieldValue.serverTimestamp())).esperar() }
        prefs.edit().remove("viajeAplicado").remove("marcado").apply()
        guardar(c, nombre, plan = false)
        escuchar()
        null
    }.getOrElse { errorEntendible(it) }

    /** Deja de compartir en este teléfono. Lo anotado queda acá, tal cual. */
    fun dejar() {
        quitarEscuchas()
        mano.removeCallbacks(mandarViaje); viajeEnEspera = null
        val uid = auth()?.currentUser?.uid
        if (uid != null) raiz()?.collection("gente")?.document(uid)?.delete()
        prefs.edit().remove("codigo").remove("viajeAplicado").remove("viajeSubido").remove("cambioSubido").remove("resumenSubido").remove("marcado").apply()
        codigo = ""; gente = emptyList(); pendientesPor.clear()
    }

    private fun guardar(c: String, nombre: String, plan: Boolean) {
        prefs.edit().putString("codigo", c).putString("yo", nombre.trim()).putBoolean("plan", plan).apply()
        codigo = c; yo = nombre.trim(); armaElPlan = plan
    }

    private fun errorEntendible(e: Throwable): String = when {
        e is kotlinx.coroutines.TimeoutCancellationException -> "No hay internet. Para empezar a compartir hace falta señal (después ya no)."
        else -> e.message ?: "No pude conectar"
    }

    /* ---------------- 📤 mandar ---------------- */

    fun subirLista(vieja: ListaSalir, nueva: ListaSalir) {
        val r = raiz() ?: return
        mandar(r.collection("lista"), ViajeCompartido.cambios(ViajeCompartido.registrosLista(vieja), ViajeCompartido.registrosLista(nueva)))
    }

    fun subirGastos(viejos: List<Anotado>, nuevos: List<Anotado>) {
        val r = raiz() ?: return
        fun regs(l: List<Anotado>) = l.filter { it.id.isNotEmpty() }.associate { it.id to it.aJson() }
        mandar(r.collection("gastos"), ViajeCompartido.cambios(regs(viejos), regs(nuevos)))
    }

    fun subirBolsillo(j: JsonObject) {
        raiz()?.collection("estado")?.document("bolsillo")?.set(registro(j))?.addOnFailureListener { Log.w(TAG, "bolsillo", it) }
    }

    /** 🛣️ "Ya los tengo" (la plata para volver): lo puede tocar cualquiera de los dos, acá o en la página. */
    fun subirVolver(j: JsonObject) {
        raiz()?.collection("estado")?.document("volver")?.set(registro(j))?.addOnFailureListener { Log.w(TAG, "volver", it) }
    }

    /** ✕ Lo que sacaron del plan: lo puede tocar cualquiera de los dos, acá o en la página. */
    fun subirSacados(j: JsonObject) {
        raiz()?.collection("estado")?.document("sacados")?.set(registro(j))?.addOnFailureListener { Log.w(TAG, "sacados", it) }
    }

    /** Se eligió compartir otro viaje: manda enseguida su plan, sus gastos y su plata en lugar de lo que había. */
    fun compartirOtro(plan: JsonObject, gastosDeAntes: List<Anotado>, gastos: List<Anotado>, plata: JsonObject) {
        mano.removeCallbacks(mandarViaje)
        mandarViajeYa(plan.toString())
        val enLaNube = ultimosGastos?.let { s -> registros(s).map { (id, o) -> Anotado.desde(o).copy(id = id) } }.orEmpty()
        val viejos = (gastosDeAntes + enLaNube).distinctBy { it.id }
        val r = raiz() ?: return
        /* se manda todo (no solo lo que cambió) y se saca lo que no es de este viaje */
        mandar(r.collection("gastos"), ViajeCompartido.Cambios(gastos.filter { it.id.isNotEmpty() }.associate { it.id to it.aJson() },
            viejos.map { it.id }.filter { id -> id.isNotEmpty() && gastos.none { it.id == id } }.toSet()))
        subirBolsillo(plata)
        prefs.edit().remove("cambioSubido").remove("resumenSubido").remove("subido_mapa").remove("subido_tanque").apply()
        subirCambio()
    }

    /** El plan del viaje: solo lo manda el que lo arma, y espera 2 segundos sin cambios (para no mandar cada letra). */
    fun subirViaje(j: JsonObject) {
        if (!armaElPlan || !activo) return
        val t = j.toString()
        if (t == prefs.getString("viajeSubido", null)) return
        viajeEnEspera = t
        mano.removeCallbacks(mandarViaje)
        mano.postDelayed(mandarViaje, 2_000)
    }

    private fun mandarViajeYa(t: String) {
        val r = raiz() ?: return
        r.collection("estado").document("viaje").set(mapOf("j" to t, "u" to FieldValue.serverTimestamp(), "q" to yo))
        prefs.edit().putString("viajeSubido", t).apply()
        viajeEnEspera = null
    }

    /** 💱 Las cotizaciones de este teléfono, para la pestaña Cambio de la página web (solo efectivo).
        Las manda el que arma el plan, al abrir la app y al volver a ella, si cambiaron. */
    /** 💰 El resumen del presupuesto (los mismos números del panel), para que la página web lo muestre igual.
        Lo arma PantallaPanel y lo manda solo el que arma el plan, si cambió. */
    fun subirResumen(t: String) {
        if (!activo || !armaElPlan) return
        val r = raiz() ?: return
        if (t == prefs.getString("resumenSubido", null)) return
        r.collection("estado").document("resumen").set(mapOf("j" to t, "u" to FieldValue.serverTimestamp(), "q" to yo))
        prefs.edit().putString("resumenSubido", t).apply()
    }

    fun subirCambio() {
        if (!activo || !armaElPlan) return
        val r = raiz() ?: return
        val v = viaje ?: return
        val mon = v.moneda.ifBlank { "ARS" }
        val c = cuentasEfectivo(ctx, mon)
        if (c.dolar <= 0) return
        val j = JsonObject(mapOf("mon" to JsonPrimitive(mon), "oficial" to JsonPrimitive(c.dolar),
            "porDolarAlla" to JsonPrimitive(c.porDolarAlla), "pesosAca" to JsonPrimitive(c.pesosAca),
            "acaEstimado" to JsonPrimitive(c.acaEstimado), "hora" to JsonPrimitive(com.miplata.kotlin.ui.horaCotizacion(ctx))))
        val t = j.toString()
        if (t == prefs.getString("cambioSubido", null)) return
        r.collection("estado").document("cambio").set(mapOf("j" to t, "u" to FieldValue.serverTimestamp(), "q" to yo))
        prefs.edit().putString("cambioSubido", t).apply()
    }

    /** 🗺️ Para la página: el mapa del viaje ("mapa") y cómo está el tanque ("tanque"). Se manda solo si cambió. */
    fun subirEstado(nombre: String, j: JsonObject) {
        if (!activo) return
        val r = raiz() ?: return
        val t = j.toString()
        if (t == prefs.getString("subido_$nombre", null)) return
        r.collection("estado").document(nombre).set(registro(j)).addOnFailureListener { Log.w(TAG, nombre, it) }
        prefs.edit().putString("subido_$nombre", t).apply()
    }

    private fun registro(j: JsonObject) = mapOf("j" to j.toString(), "u" to FieldValue.serverTimestamp(), "q" to yo)

    /** Manda lo cambiado de una vez (sin señal queda en cola y sale solo después). */
    private fun mandar(col: CollectionReference, c: ViajeCompartido.Cambios) {
        if (c.vacio) return
        val db = db() ?: return
        /* (id, contenido); contenido null = borrar. De a 400 por tanda (Firebase acepta hasta 500). */
        val ops: List<Pair<String, JsonObject?>> = c.poner.map { it.key to it.value } + c.sacar.map { it to null }
        ops.chunked(400).forEach { parte ->
            val b = db.batch()
            parte.forEach { (id, o) -> if (o != null) b.set(col.document(id), registro(o)) else b.delete(col.document(id)) }
            b.commit().addOnFailureListener { Log.w(TAG, "No se pudo mandar", it) }
        }
    }

    /* ---------------- 📥 escuchar al otro teléfono ---------------- */

    private fun quitarEscuchas() { escuchas.forEach { it.remove() }; escuchas.clear() }

    private fun escuchar() {
        val r = raiz() ?: return
        quitarEscuchas()
        escuchas += r.collection("estado").addSnapshotListener(MetadataChanges.INCLUDE) { s, e -> if (s != null) llegoEstado(s) else e?.let { Log.w(TAG, "estado", it) } }
        escuchas += r.collection("lista").addSnapshotListener(MetadataChanges.INCLUDE) { s, e -> if (s != null) llegoLista(s) else e?.let { Log.w(TAG, "lista", it) } }
        escuchas += r.collection("gastos").addSnapshotListener(MetadataChanges.INCLUDE) { s, e -> if (s != null) llegoGastos(s) else e?.let { Log.w(TAG, "gastos", it) } }
        escuchas += r.collection("gente").addSnapshotListener { s, _ ->
            if (s != null) gente = s.documents.mapNotNull { it.getString("n")?.takeIf { n -> n.isNotBlank() } }
        }
    }

    private fun anotarEstado(clave: String, s: QuerySnapshot) {
        pendientesPor[clave] = s.documents.filter { it.metadata.hasPendingWrites() }.map { it.id }.toSet()
        sinSenal = s.metadata.isFromCache
    }

    private fun huboCambio() {
        ultimoCambio = System.currentTimeMillis()
        prefs.edit().putLong("ultimo", ultimoCambio).apply()
    }

    private fun leer(t: String?): JsonObject? = t?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }

    private fun registros(s: QuerySnapshot): Map<String, JsonObject> =
        s.documents.mapNotNull { d -> leer(d.getString("j"))?.let { d.id to it } }.toMap()

    private fun llegoLista(s: QuerySnapshot) {
        anotarEstado("lista", s)
        /* recién abierta y sin nada guardado todavía: no borrar la lista del teléfono por eso */
        if (s.metadata.isFromCache && s.isEmpty) return
        val nueva = ViajeCompartido.listaDe(registros(s))
        val actual = ListaSalir.leer(datos.crudo[ListaSalir.CLAVE] as? JsonObject)
        if (nueva != actual) { datos.ponerLista(nueva); huboCambio() }
    }

    private fun llegoGastos(s: QuerySnapshot) {
        ultimosGastos = s
        anotarEstado("gastos", s)
        if (s.metadata.isFromCache && s.isEmpty) return
        val v = viaje ?: return
        if (v.destino.isBlank()) return
        val aPesos by lazy { aPesosDe(ctx, v) }
        val lista = registros(s).map { (id, o) -> Anotado.desde(o).copy(id = id) }.sortedBy { it.id }
            /* lo anotado en la página web sin cotización: se pasa a pesos acá, con las cotizaciones de este teléfono */
            .map { a -> if (a.pesos <= 0 && a.monto > 0 && a.moneda != "ARS") a.copy(pesos = if (a.mariela) pesosConTarjeta(v, a.monto, a.moneda) else aPesos.de(a.monto, a.moneda)) else a }
            /* 📍 una parada marcada dos veces (de antes del id fijo): queda una sola, la del id fijo si está */
            .let { l -> l.filter { it.parada.isEmpty() } + l.filter { it.parada.isNotEmpty() }.groupBy { it.parada }.values.map { g ->
                g.firstOrNull { it.id == com.miplata.kotlin.nucleo.ViajeCompartido.idDeParada(it.parada) } ?: g.last() } }
            .sortedBy { it.id }
        if (lista != datos.anotados(v.destino, v.fechaIda)) { datos.ponerAnotados(v.destino, v.fechaIda, lista); huboCambio() }
    }

    private fun llegoEstado(s: QuerySnapshot) {
        ultimoEstado = s
        anotarEstado("estado", s)
        /* primero el plan (de él sale a qué viaje van los gastos), después la plata en el bolsillo */
        s.documents.firstOrNull { it.id == "viaje" }?.let { d ->
            val t = d.getString("j") ?: return@let
            if (armaElPlan || d.metadata.hasPendingWrites() || t == prefs.getString("viajeAplicado", null)) return@let
            val j = leer(t) ?: return@let
            val primera = prefs.getString("marcado", null) != codigo
            datos.cambiarYRecargar { ViajeMarcado.conPlan(it, codigo, j, primera) }
            prefs.edit().putString("viajeAplicado", t).putString("marcado", codigo).apply()
            huboCambio()
            ultimosGastos?.let { g -> llegoGastos(g) }
        }
        s.documents.firstOrNull { it.id == "volver" }?.let { d ->
            if (d.metadata.hasPendingWrites()) return@let
            val j = leer(d.getString("j")) ?: return@let
            if (j != datos.crudo["volver"]) { datos.ponerVolver(j); huboCambio() }
        }
        s.documents.firstOrNull { it.id == "sacados" }?.let { d ->
            if (d.metadata.hasPendingWrites()) return@let
            val j = leer(d.getString("j")) ?: return@let
            if (j != datos.crudo["sacados"]) { datos.ponerSacados(j); huboCambio() }
        }
        s.documents.firstOrNull { it.id == "bolsillo" }?.let { d ->
            if (d.metadata.hasPendingWrites()) return@let
            val j = leer(d.getString("j")) ?: return@let
            val v = viaje ?: return@let
            if (v.destino.isBlank()) return@let
            if (j != datos.bolsilloAJson(datos.bolsillo(v.destino, v.fechaIda))) {
                datos.ponerBolsillo(v.destino, v.fechaIda, datos.bolsilloDe(j)); huboCambio()
            }
        }
    }

    companion object {
        private const val TAG = "Sincro"
        private const val NOMBRE_APP = "viajar-de-a-dos"
        @Volatile private var unica: Sincro? = null

        /** La única conexión de la app (sobrevive a girar la pantalla), atada a los datos de ahora. */
        fun de(ctx: Context, datos: Datos): Sincro {
            val s = unica ?: synchronized(this) { unica ?: Sincro(ctx.applicationContext).also { unica = it } }
            s.datos = datos
            datos.sincro = s
            return s
        }
    }
}
