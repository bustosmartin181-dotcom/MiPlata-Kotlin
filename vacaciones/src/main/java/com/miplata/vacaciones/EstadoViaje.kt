package com.miplata.vacaciones

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.miplata.kotlin.ia.Gemini
import com.miplata.kotlin.nucleo.Divisas
import com.miplata.kotlin.nucleo.Fechas
import com.miplata.kotlin.nucleo.GuiaGastos
import com.miplata.kotlin.nucleo.LinkAlojamiento
import com.miplata.kotlin.nucleo.NaftaRuta
import com.miplata.kotlin.nucleo.OpcionAlojamiento
import com.miplata.kotlin.nucleo.PaisesRuta
import com.miplata.kotlin.nucleo.PeajesArgentina
import com.miplata.kotlin.nucleo.PeajesChile
import com.miplata.kotlin.nucleo.PeajesRuta
import com.miplata.kotlin.nucleo.Rubro
import com.miplata.kotlin.nucleo.Ruta
import com.miplata.kotlin.nucleo.Vacaciones
import com.miplata.kotlin.nucleo.Viaje
import com.miplata.kotlin.nucleo.ViajeRuta
import com.miplata.kotlin.ui.aDecimal
import com.miplata.kotlin.ui.aNumero
import com.miplata.kotlin.ui.cotizacionesGuardadas
import com.miplata.kotlin.ui.dinero
import com.miplata.kotlin.ui.guardarCotizaciones
import com.miplata.kotlin.ui.jpegDeImagen
import com.miplata.kotlin.ui.pesosCentavos
import com.miplata.kotlin.ui.pesosEfectivo
import com.miplata.kotlin.ui.porDolarAlla
import com.miplata.kotlin.ui.soloEfectivo
import com.miplata.kotlin.ui.resumenDe
import com.miplata.kotlin.ui.textoMonto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/* 🧠 El viaje abierto, con todo lo que se puede cambiar y lo que la app hace sola (medir la ruta, leer el link o la captura,
   buscar precios). Las pantallas solo muestran y tocan esto: así cada dato vive en un solo lugar.
   Las cuentas son las de siempre (nucleo: Vacaciones, Divisas, peajes…): acá no se calcula nada nuevo. */

const val ALOJ = "Alojamiento (por noche)"
const val COMIDA = "Comida (por día)"
const val SALIDAS = "Salidas y paseos (por día)"

/** Un gasto extra que agregás vos. */
class Otro(n: String, m: String, d: Boolean) { var n by mutableStateOf(n); var m by mutableStateOf(m); var d by mutableStateOf(d) }

class EstadoViaje(crudo: JsonObject?, private val ctx: Context, private val alcance: CoroutineScope, private val alGuardar: (Vacaciones) -> Unit) {
    val g: Vacaciones = Vacaciones.desde(crudo)
    private fun montoDe(empieza: String) = g.rubros.firstOrNull { it.viaje == null && it.n.trim().startsWith(empieza, true) }?.monto ?: 0.0
    private val vjG = g.viaje ?: Viaje()
    /* 🌎 lo que hay en el medio: países, pasos y balsas (ver nucleo/PaisesRuta y Balsas) */
    var paises by mutableStateOf(g.paises)
    var pasos by mutableStateOf(g.pasos)
    var balsas by mutableStateOf(g.balsas)
    val otrosViajes = Vacaciones.otros(crudo)
    var hoy by mutableStateOf(Fechas.hoy())

    /* 📍 destino y fechas */
    var destino: String by mutableStateOf(g.destino)
    var desde: String by mutableStateOf(g.desde)
    var lugarDestino by mutableStateOf(g.lugarDestino)
    var lugarDesde by mutableStateOf(g.lugarDesde)
    var fechaIda by mutableStateOf(g.fechaIda)
    var dias by mutableIntStateOf(g.dias)
    var conMascota by mutableStateOf(g.conMascota)
    var enAuto by mutableStateOf(vjG.medio != Viaje.AVION)
    /* 🗺️ la ruta */
    var kmIda by mutableStateOf(vjG.kmIda)
    var horasIda by mutableStateOf(g.horasIda)
    var horasMax by mutableIntStateOf(g.horasMax)
    var etapas by mutableStateOf(g.etapas)
    var huecos by mutableStateOf(g.huecos)
    var cadaHoras by mutableStateOf(g.cadaHoras)
    var descansos by mutableStateOf(g.paradas)
    private var kmEst: List<Double> = emptyList()
    var fuera by mutableStateOf(g.fuera)
    var tanque by mutableStateOf(if (vjG.tanque > 0) textoMonto(vjG.tanque) else "")
    var kml by mutableStateOf(textoMonto(if (vjG.kmPorLitro > 0) vjG.kmPorLitro else Viaje.KML_DUNA).replace('.', ','))
    var precioLitro by mutableStateOf(textoMonto(vjG.precioLitro.takeIf { it > 0 } ?: if (vjG.kmIda > 0) Viaje.SUPER_ESTIMADA else 0.0))
    var idaYVuelta by mutableStateOf(vjG.idaYVuelta)
    var pasajes by mutableStateOf(textoMonto(g.rubros.firstOrNull { it.viaje?.medio == Viaje.AVION }?.monto ?: 0.0))
    private var ruta: Ruta.Resultado? = null
    var calculando by mutableStateOf(false)
    /** Los km y el costo ya están; todavía busca las estaciones y los nombres de las paradas (no traba nada). */
    var buscandoParadas by mutableStateOf(false)
    private var medicion: Job? = null
    var avisoRuta by mutableStateOf<String?>(null)
    var buscoEstaciones by mutableStateOf(g.huecos.isNotEmpty())
    var avisoNafta by mutableStateOf(if (vjG.precioLitro <= 0 && vjG.kmIda > 0) Viaje.FUENTE_SUPER else null)
    var peajes by mutableStateOf(textoMonto(vjG.peajes))
    var peajesAuto by mutableStateOf(vjG.peajesAuto)
    var kmAr by mutableStateOf(vjG.kmAr)
    var frontera by mutableStateOf(vjG.frontera)
    var precioAfuera by mutableStateOf(textoMonto(vjG.precioAfuera.takeIf { it > 0 } ?: if (g.fuera && g.moneda == "CLP") PeajesRuta.BENCINA_CL else 0.0))
    private var midioFrontera = false
    var peajesRuta by mutableStateOf(vjG.peajesRuta)
    var nochePaso by mutableStateOf(textoMonto(g.nochePaso))
    /* 🧾 los gastos */
    var aloj by mutableStateOf(textoMonto(montoDe("Alojamiento")))
    var comida by mutableStateOf(textoMonto(montoDe("Comida")))
    var salidas by mutableStateOf(textoMonto(montoDe("Salidas")))
    var imp by mutableIntStateOf(g.imprevistos)
    /** El % que se sacó con la ✕ (0 = no se sacó nada, o se eligió otro a mano). */
    var impQuitados by mutableIntStateOf(g.impQuitados)
    /** 💳 El primer tanque lo paga Mariela con su tarjeta: esa plata queda para gastar allá. */
    var tanqueMariela by mutableStateOf(g.tanqueMariela)
    /** ✅ El alojamiento ya está pagado (manda lo anotado: ver MiViaje). */
    var alojPagado by mutableStateOf(g.alojPagado)
    val otros = mutableStateListOf(*g.rubros.filter { r -> r.viaje == null && listOf("Alojamiento", "Comida", "Salidas").none { r.n.trim().startsWith(it, true) } }
        .map { Otro(it.n, textoMonto(it.monto), it.porDia) }.toTypedArray())
    var estimando by mutableStateOf(false)
    var avisoIA by mutableStateOf<String?>(null)
    var notaIA by mutableStateOf<String?>(null)
    var buscandoAloj by mutableStateOf(false)
    var opciones by mutableStateOf<List<OpcionAlojamiento>>(emptyList())
    var avisoAloj by mutableStateOf<String?>(null)
    /* 💱 la plata de allá */
    var moneda by mutableStateOf(g.moneda)
    var gastosAlla by mutableStateOf(g.rubros.any { it.extranjera })
    var alojElegida by mutableStateOf(g.alojamiento?.let { a -> a.moneda.ifEmpty { if (a.extranjera) g.moneda else "ARS" } } ?: "ARS")
    var conTarjeta by mutableStateOf(g.conTarjeta)
    var cot by mutableStateOf<Divisas.Cotizaciones?>(null)
    var buscandoCot by mutableStateOf(false)
    var avisoCot by mutableStateOf<String?>(null)
    /* 🏡 el alojamiento elegido */
    var linkAloj by mutableStateOf(g.linkAloj)
    var nombreAloj by mutableStateOf(g.nombreAloj)
    var alojDir by mutableStateOf(g.alojDir)
    var alojLat by mutableStateOf(g.alojLat)
    var alojLon by mutableStateOf(g.alojLon)
    var alojBuscado by mutableStateOf(g.alojBuscado)
    var ubicando by mutableStateOf(false)
    var avisoLink by mutableStateOf<String?>(null)
    var resumenLectura by mutableStateOf<String?>(null)
    var leyendoCaptura by mutableStateOf(false)
    var avisoCaptura by mutableStateOf<String?>(null)

    /** Lo de allá (comida, salidas) se carga en la moneda de allá. */
    val alla: Boolean get() = gastosAlla && moneda != "ARS"
    val monedasAloj: List<String> get() = listOf("ARS", "USD", moneda).distinct()
    val alojMon: String get() = alojElegida.takeIf { it in monedasAloj } ?: "ARS"

    /** 💵 Solo efectivo (Cambio → interruptor): sin tarjeta y la moneda de allá con dólares comprados acá y cambiados allá. */
    val efectivo: Boolean get() = soloEfectivo(ctx)

    /** El viaje tal como está ahora (se guarda solo cada vez que cambia). */
    fun armar(): Vacaciones {
        val viaje = if (enAuto) Viaje(Viaje.AUTO, kmIda, aDecimal(kml), aNumero(precioLitro), idaYVuelta, aNumero(peajes),
            kmAr.takeIf { fuera } ?: 0.0, frontera.takeIf { fuera } ?: "", aNumero(precioAfuera), peajesAuto, peajesRuta, aDecimal(tanque)) else Viaje(Viaje.AVION)
        val rubros = listOf(Rubro("Viaje", if (enAuto) 0.0 else aNumero(pasajes), false, viaje),
            Rubro(ALOJ, aNumero(aloj), true, moneda = alojMon), Rubro(COMIDA, aNumero(comida), true, extranjera = alla),
            Rubro(SALIDAS, aNumero(salidas), true, extranjera = alla)) +
            otros.filter { it.n.isNotBlank() || aNumero(it.m) > 0 }.map { Rubro(it.n.trim(), aNumero(it.m), it.d, extranjera = alla) }
        return Vacaciones(dias, rubros, imp, g.aparte, destino.trim(), desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, g.presupuesto,
            lugarDestino?.lat ?: 0.0, lugarDestino?.lon ?: 0.0, lugarDesde?.lat ?: 0.0, lugarDesde?.lon ?: 0.0, fechaIda, conMascota,
            horasMax, if (enAuto) horasIda else 0.0, etapas, huecos, aNumero(nochePaso), fuera,
            cadaHoras = cadaHoras, paradas = if (enAuto) descansos else emptyList(),
            moneda = moneda, cambio = (if (efectivo) pesosEfectivo(ctx, moneda, cot).takeIf { it > 0 } else null)
                ?: cot?.pesos(moneda)?.takeIf { it > 0 } ?: g.cambio.takeIf { moneda == g.moneda } ?: 0.0,
            dolar = cot?.oficial ?: g.dolar, conTarjeta = conTarjeta && !efectivo,
            linkAloj = linkAloj, nombreAloj = nombreAloj, alojLat = alojLat, alojLon = alojLon, alojBuscado = alojBuscado, tarifas = g.tarifas, guia = g.guia, guiaMoneda = g.guiaMoneda,
            tanqueMariela = tanqueMariela, impQuitados = if (imp > 0) 0 else impQuitados,
            alojPagado = alojPagado, alojDir = alojDir.trim(), compartido = g.compartido,
            paises = if (enAuto) paises else emptyList(), pasos = if (enAuto) pasos else emptyList(),
            balsas = if (enAuto) balsas.map { b -> b.copy(porUnidad = enPesosHoy(b.moneda).takeIf { it > 0 } ?: b.porUnidad) } else emptyList())
    }

    /** Cuántos pesos vale hoy 1 de esa moneda (en efectivo si se eligió así; 0 = no hay cotización). */
    private fun enPesosHoy(m: String): Double = if (m == "ARS") 1.0
        else (if (efectivo) pesosEfectivo(ctx, m, cot).takeIf { it > 0 } else null) ?: cot?.pesos(m) ?: 0.0

    /** ⛴️ Corregir a mano lo que sale una balsa (en su moneda, un cruce). */
    fun ponerBalsa(i: Int, monto: Double) { balsas = balsas.mapIndexed { j, b -> if (j == i) b.copy(monto = monto) else b } }

    /** 🛏️ Si hay noches en el camino y no se cargó cuánto salen, arranca con un estimado (se puede corregir). */
    private fun completarNoche() {
        val dolar = cot?.oficial ?: return
        if (ViajeRuta.diasManejo(horasIda, horasMax) > 1 && aNumero(nochePaso) <= 0 && dolar > 0)
            nochePaso = textoMonto(Math.round(ViajeRuta.NOCHE_USD * dolar / 1000) * 1000.0)
    }

    /** Cuánto te dan por dólar allá (para decir cuántos dólares llevar). */
    fun dolarAlla(codigo: String): Double = porDolarAlla(ctx, codigo, cot)

    /** Un monto de los gastos de allá pasado a pesos (con el 30% si va con tarjeta). */
    fun enPesos(v: Vacaciones, x: Double) = if (alla) x * v.factorMoneda else x

    /* ---------------- 💱 cotizaciones ---------------- */

    fun actualizarCotizaciones() {
        buscandoCot = true; avisoCot = null
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Divisas.bajar(hoy) } }
            buscandoCot = false
            r.onSuccess { cot = it; guardarCotizaciones(ctx, it) }.onFailure { avisoCot = it.message }
        }
    }

    /** Al abrir: las cotizaciones guardadas (o las del viaje) y, si no son de hoy, las de internet. Después revisa el país. */
    fun arrancar() {
        cot = cotizacionesGuardadas(ctx) ?: g.takeIf { it.dolar > 0 }?.let { gg ->
            Divisas.Cotizaciones(buildMap { put("USD", gg.dolar); if (gg.cambio > 0 && gg.moneda != "ARS") put(gg.moneda, gg.cambio) }, "") }
        if (com.miplata.kotlin.ui.cotizacionVieja(ctx, hoy)) actualizarCotizaciones()
        /* 🇨🇱 destino chileno conocido (La Serena, Viña...): país, moneda y punto al instante, sin esperar internet,
           así los peajes de la lista fija salen enseguida. Si el punto guardado era otro lugar con el mismo nombre, se corrige. */
        Ruta.destinoChileno(destino)?.let { cl ->
            val lejos = lugarDestino?.let { NaftaRuta.km(it.lat, it.lon, cl.lat, cl.lon) > 100 } ?: true
            if (lejos) { lugarDestino = cl; if (enAuto) olvidarRuta() }
            if (!fuera || moneda != "CLP") { fuera = true; moneda = "CLP"; if (aNumero(precioAfuera) <= 0) precioAfuera = textoMonto(PeajesRuta.BENCINA_CL) }
            if (lejos && enAuto) { RevisionPais.hechos += destino; calcularRuta() }
        }
        /* 🌎 viajes guardados sin país (traídos de Mis cosas antes de medir la frontera): se mide una vez y sale la moneda, los km y los peajes */
        if (destino.isNotBlank() && !fuera && destino !in RevisionPais.hechos) {
            RevisionPais.hechos += destino
            if (enAuto) calcularRuta() else lugarDestino?.let { monedaDelDestino(it) }
        }
        /* un link compartido que todavía no se ubicó */
        if (linkAloj.isNotBlank() && !alojBuscado) ubicarAlojamiento()
    }

    /** Con el destino elegido de la lista, la moneda de allá sale sola (Chile → pesos chilenos). */
    fun monedaDelDestino(l: Ruta.Lugar) {
        alcance.launch {
            val pais = withContext(Dispatchers.IO) { Ruta.pais(l.lat, l.lon) } ?: return@launch
            moneda = Divisas.dePais(pais); fuera = pais != "AR"
        }
    }

    /* ---------------- 🗺️ la ruta ---------------- */

    /** Cambió a dónde o desde dónde van: la ruta hay que medirla de nuevo. */
    fun olvidarRuta() { kmIda = 0.0; horasIda = 0.0; etapas = emptyList(); huecos = emptyList(); descansos = emptyList(); ruta = null
        paises = emptyList(); pasos = emptyList(); balsas = emptyList(); kmAr = 0.0; frontera = "" }

    /** ¿Hace falta medir la ruta al entrar a "La ruta"? */
    val faltaMedir: Boolean get() = enAuto && destino.isNotBlank() && !calculando &&
        (kmIda <= 0 || (fuera && (kmAr <= 0 || peajesRuta.isEmpty()) && !midioFrontera))

    /** Mide la ruta, arma los días de manejo y busca estaciones, la frontera, los peajes de Chile y el precio de la súper. */
    fun calcularRuta(): Job? {
        if (destino.isBlank()) return null
        medicion?.cancel()   // si todavía buscaba paradas de la medición de antes, esa ya no sirve
        calculando = true; buscandoParadas = false; avisoRuta = null; avisoNafta = null
        val lista = Job()    // lista = ya están los km, el país y los peajes
        medicion = alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Ruta.calcular(desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, destino.trim(), lugarDesde, lugarDestino) } }
            r.onFailure { calculando = false; avisoRuta = (it.message ?: "No se pudo calcular la ruta") + ". Podés poner los km a mano."; lista.complete(); return@launch }
            val res = r.getOrThrow()
            ruta = res; kmIda = res.kmIda; horasIda = res.horasIda
            lugarDestino = res.hasta   // queda guardado el punto medido (antes, con el nombre solo, podía caer en otro lugar)
            midioFrontera = true
            val fr = withContext(Dispatchers.Default) { runCatching { PeajesRuta.frontera(NaftaRuta.adelgazar(res.puntos, 1.0), res.kmIda) }.getOrNull() }
            val cruces = withContext(Dispatchers.Default) { runCatching { PaisesRuta.tramos(res.puntos, res.kmIda) to PaisesRuta.fronteras(res.puntos, res.kmIda) }.getOrNull() }
            paises = cruces?.first.orEmpty(); pasos = cruces?.second.orEmpty()
            /* el precio que se corrigió a mano se queda si la balsa es la misma */
            balsas = res.balsas.map { b -> balsas.firstOrNull { it.nombre == b.nombre && it.monto > 0 }?.let { b.copy(monto = it.monto) } ?: b }
            /* a Chile por el Cristo Redentor, como siempre; por otro lado (o a otro país) lo dice el mapa de países */
            kmAr = fr?.second ?: if (paises.size > 1) PaisesRuta.kmEn("AR", paises) else 0.0
            frontera = fr?.first?.nombre ?: pasos.lastOrNull() ?: ""
            /* los peajes por los que pasa la ruta: los de Argentina (hoja fija, ubicación aproximada) y los de Chile (MOP) */
            peajesRuta = withContext(Dispatchers.Default) {
                val ar = runCatching { PeajesArgentina.enRuta(res.puntos).map { it.nombre } }.getOrDefault(emptyList())
                val cl = runCatching { PeajesChile.enRuta(res.puntos).map { it.nombre } }.getOrDefault(emptyList())
                ar + cl
            }
            etapas = ViajeRuta.etapasSinNombre(res, horasMax); huecos = emptyList(); descansos = emptyList(); kmEst = emptyList(); buscoEstaciones = false
            /* el país del destino: primero el mapa; si no contesta, lo dice la ruta misma (cruza a Chile por un
               paso de la cordillera o pasa por peajes chilenos). Si no se sabe, se deja lo que ya estaba. */
            val pais = withContext(Dispatchers.IO) { ViajeRuta.enParalelo(listOf(res.hasta), 1, 6_000L) { Ruta.pais(it.lat, it.lon) }.first() }   // hasta 6 segundos
                ?: if (fr != null || peajesRuta.any { PeajesChile.buscar(it) != null } || destino.contains("Chile", true) || Ruta.destinoChileno(destino) != null) "CL" else paises.lastOrNull()?.pais
            if (pais != null) { fuera = pais != "AR"; moneda = Divisas.dePais(pais) }
            if (fuera && moneda == "CLP" && aNumero(precioAfuera) <= 0) precioAfuera = textoMonto(PeajesRuta.BENCINA_CL)
            completarNoche()
            /* ya se puede ver y usar todo; las estaciones y los nombres de las paradas llegan después, con un tope de tiempo */
            calculando = false; buscandoParadas = true; lista.complete()
            launch {
                val h = horasMax; val c = cadaHoras
                val plan = withContext(Dispatchers.IO) { runCatching { ViajeRuta.planificar(res, h, c) }.getOrNull() }
                etapas = plan?.etapas ?: etapas; huecos = plan?.huecos.orEmpty(); buscoEstaciones = plan?.buscoEstaciones == true
                descansos = plan?.paradas.orEmpty(); kmEst = plan?.kmEstaciones.orEmpty()
                buscandoParadas = false
                if (h != horasMax || c != cadaHoras) cambiarHoras(horasMax)   // lo cambió mientras se buscaba
            }
            if (aNumero(precioLitro) <= 0 && res.puntos.isNotEmpty()) {
                avisoNafta = "Buscando el precio de la súper en el camino…"
                val p = withContext(Dispatchers.IO) { runCatching { NaftaRuta.buscar(res.puntos) } }
                avisoNafta = p.fold({ x ->
                    if (!x.viejo) { precioLitro = textoMonto(x.promedio); "Súper en tu ruta (Argentina): ${dinero(x.promedio)} el litro, promedio de ${x.estaciones} estaciones." }
                    else { precioLitro = textoMonto(Viaje.SUPER_ESTIMADA); "El precio oficial de la súper está atrasado. " + Viaje.FUENTE_SUPER }
                }, { precioLitro = textoMonto(Viaje.SUPER_ESTIMADA); "No encontré el precio de la súper en el camino. " + Viaje.FUENTE_SUPER })
            }
        }
        medicion?.invokeOnCompletion { lista.complete() }
        return lista
    }

    /** Con otras horas al volante cambian los días y dónde dormís (los km son los mismos). */
    fun cambiarHoras(h: Int) {
        horasMax = h; completarNoche()
        val res = ruta ?: return
        alcance.launch {
            etapas = ViajeRuta.etapasSinNombre(res, h)
            etapas = withContext(Dispatchers.IO) { ViajeRuta.etapas(res, h) }
            descansos = withContext(Dispatchers.IO) { runCatching { ViajeRuta.paradas(res, h, cadaHoras, kmEst, huecos) }.getOrDefault(emptyList()) }
        }
    }

    /** Con otro rato entre descansos cambian solo las paradas. */
    fun cambiarDescanso(c: Double) {
        cadaHoras = c
        val res = ruta ?: return
        alcance.launch { descansos = withContext(Dispatchers.IO) { runCatching { ViajeRuta.paradas(res, horasMax, c, kmEst, huecos) }.getOrDefault(emptyList()) } }
    }

    /* ---------------- 🏡 el alojamiento ---------------- */

    /** ✨ Pasa al viaje lo que se leyó del link o de una captura: fechas, noches, nombre y precio. Lo que no vino queda igual. */
    fun aplicarLectura(l: LinkAlojamiento.Lectura) {
        l.entrada?.let { fechaIda = it }
        l.noches?.let { dias = it }
        if (LinkAlojamiento.partes(nombreAloj).first.isBlank() && l.titulo.isNotBlank()) nombreAloj = l.titulo
        val nombreLugar = l.lugar?.takeIf { it.lat == 0.0 && it.lon == 0.0 }?.nombre
        if (destino.isBlank() && !nombreLugar.isNullOrBlank()) { destino = nombreLugar; lugarDestino = null }
        l.precioNoche?.let { p ->
            val mon = l.moneda ?: "ARS"
            if (mon != "ARS" && mon != "USD" && moneda != mon) moneda = mon
            aloj = textoMonto(Math.round(p * 100) / 100.0); alojElegida = mon
        }
        resumenLectura = resumenDe(l).ifBlank { null }
    }

    /** 📷 Lee una captura de la app del alojamiento con la IA y la pasa al viaje. */
    fun leerCaptura(uri: android.net.Uri) {
        leyendoCaptura = true; avisoCaptura = null
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                val jpeg = jpegDeImagen(ctx, uri) ?: throw Exception("No pude abrir la imagen")
                Gemini.leerCaptura(ctx, jpeg, hoy) } }
            leyendoCaptura = false
            r.onSuccess { aplicarLectura(it); alGuardar(armar()) }.onFailure { avisoCaptura = it.message ?: "No pude leer la captura" }
        }
    }

    /** 🔎 Busca en la página del alojamiento dónde queda: si lo dice, la ruta va hasta la puerta. */
    fun ubicarAlojamiento() {
        if (linkAloj.isBlank() || ubicando) return
        ubicando = true
        alcance.launch {
            val lec = withContext(Dispatchers.IO) { LinkAlojamiento.leer(linkAloj) }
            aplicarLectura(lec)
            val l = lec.lugar?.takeIf { it.lat != 0.0 || it.lon != 0.0 }
            alojBuscado = true
            if (l != null) {
                alojLat = l.lat; alojLon = l.lon
                val nombre = destino.trim().ifBlank { LinkAlojamiento.partes(nombreAloj).first.ifBlank { "Tu alojamiento" } }
                destino = nombre
                lugarDestino = Ruta.Lugar(l.lat, l.lon, nombre)
                olvidarRuta()
                if (enAuto) calcularRuta()?.join() else monedaDelDestino(lugarDestino!!)
            }
            ubicando = false
            alGuardar(armar())
        }
    }

    /** 📋 Pega el link copiado (Airbnb, Booking…). Se guarda enseguida y después se busca dónde queda. */
    fun pegarLink(copiado: String) {
        val c = LinkAlojamiento.extraer(copiado)
        if (c == null) { avisoLink = "No hay ningún link copiado. En Airbnb o Booking tocá Compartir → Copiar link y volvé a tocar Pegar."; return }
        avisoLink = null
        linkAloj = c.link; nombreAloj = c.nombre; alojLat = 0.0; alojLon = 0.0; alojBuscado = false
        alGuardar(armar())
        ubicarAlojamiento()
    }

    fun quitarAlojamiento() { linkAloj = ""; nombreAloj = ""; alojDir = ""; alojLat = 0.0; alojLon = 0.0; alojBuscado = false; resumenLectura = null }

    /** 🤖 Las 6 opciones más baratas según la IA. */
    fun buscarAlojamientos(llegada: String, fechaVuelta: String) {
        buscandoAloj = true; avisoAloj = null; opciones = emptyList()
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Gemini.buscarAlojamientos(ctx, destino.trim(), llegada, fechaVuelta, dias, conMascota) } }
            buscandoAloj = false
            r.onSuccess { opciones = it }.onFailure { avisoAloj = it.message ?: "No se pudo buscar" }
        }
    }

    fun usarOpcion(o: OpcionAlojamiento) {
        aloj = textoMonto(o.precioNoche); alojElegida = "ARS"; opciones = emptyList()
        if (o.link.isNotBlank()) { linkAloj = o.link; nombreAloj = o.nombre; alojLat = 0.0; alojLon = 0.0; alojBuscado = false }
    }

    /* ---------------- 🧾 los gastos ---------------- */

    /** ✕ Saca los imprevistos: esa plata pasa a ser libre para gastar allá. Se acuerda del % para poder volver atrás. */
    fun sacarImprevistos() { if (imp > 0) { impQuitados = imp; imp = 0 } }
    fun volverImprevistos() { if (impQuitados > 0) { imp = impQuitados; impQuitados = 0 } }
    /** Elegir el % a mano: 0% es lo mismo que la ✕. */
    fun ponerImprevistos(p: Int) { if (p == 0) sacarImprevistos() else { imp = p; impQuitados = 0 } }

    /** Toca un nivel de la guía (Cuidando, Normal, Dándose gustos): completa comida y salidas por día. */
    fun ponerNivel(n: GuiaGastos.Nivel, v: Vacaciones) {
        /* sin el cambio de hoy, lo de allá se carga en su moneda (así no hace falta convertir) */
        if (!alla && v.factorMoneda <= 1.0) gastosAlla = true
        val enAlla = gastosAlla && moneda != "ARS"
        fun poner(x: Double) = textoMonto(if (enAlla) x else Math.round(x * v.factorMoneda).toDouble())
        comida = poner(n.comida); salidas = poner(n.salidas)
    }

    /** 🔎 Pone la comida por día con los precios de Viña al día (en la moneda de allá). Las salidas quedan como están. */
    fun ponerComida(porDiaAlla: Double, v: Vacaciones) {
        if (!alla && v.factorMoneda <= 1.0) gastosAlla = true
        val enAlla = gastosAlla && moneda != "ARS"
        comida = textoMonto(if (enAlla) porDiaAlla else Math.round(porDiaAlla * v.factorMoneda).toDouble())
    }

    /** La comida por día cargada, pasada a la moneda de allá (para saber si ya es la de los precios de Viña). */
    fun comidaEnAlla(v: Vacaciones): Double =
        if (gastosAlla && moneda != "ARS") aNumero(comida) else if (v.factorMoneda > 0) aNumero(comida) / v.factorMoneda else 0.0

    /** Pone los precios que buscó la IA (todo se puede cambiar a mano). Le pasa la fecha de hoy y el cambio real. */
    fun completarConIA() {
        estimando = true; avisoIA = null; notaIA = null
        val v = armar()
        alcance.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                val cambioTxt = listOfNotNull(
                    if (moneda != "ARS" && moneda != "USD" && v.cambio > 0) "1 $moneda = ${pesosCentavos(v.cambio).replace("$", "$ ")}" else null,
                    if (v.dolar > 0) "1 US$ = ${pesosCentavos(v.dolar).replace("$", "$ ")}" else null).joinToString(" y ")
                    .let { if (it.isBlank()) "" else "$it (dólar oficial del banco, sin impuestos)" }
                Gemini.estimarViaje(ctx, desde.trim().ifEmpty { Vacaciones.DESDE_FABRICA }, destino.trim(), dias, kmIda, hoy, cambioTxt) } }
            estimando = false
            r.onSuccess { e ->
                val porUnidad = if (alla) v.factorMoneda else 1.0
                fun aAlla(x: Double) = textoMonto(Math.round(x / porUnidad).toDouble())
                if (e.alojamientoNoche > 0) { aloj = textoMonto(e.alojamientoNoche); alojElegida = "ARS"; if (aNumero(nochePaso) <= 0) nochePaso = textoMonto(e.alojamientoNoche) }
                if (e.comidaDia > 0) comida = aAlla(e.comidaDia)
                if (e.salidasDia > 0) salidas = aAlla(e.salidasDia)
                if (enAuto && e.peajesIda > 0 && !v.peajesDeLista) peajes = textoMonto(e.peajesIda * if (idaYVuelta) 2 else 1)
                if (enAuto && aNumero(precioLitro) <= 0 && e.naftaSuper > 0) precioLitro = textoMonto(e.naftaSuper)
                notaIA = (if (Gemini.SIN_BUSQUEDA in e.fuentes) "⚠️ Hoy se agotaron las búsquedas gratis: la IA estimó sin buscar en internet. Tomalo como referencia. "
                    else if (Gemini.SIN_BUSQUEDA_GRATIS in e.fuentes) "⚠️ Google hoy no deja buscar en internet gratis: la IA estimó con lo que sabe. Revisá los precios. "
                    else if (e.fuentes.isNotEmpty()) "Fuentes: ${e.fuentes.joinToString(", ")}. " else "") + e.explicacion.trim() + " Es un estimado: revisalo."
            }.onFailure { avisoIA = it.message ?: "No se pudo estimar" }
        }
    }
}

/** Los destinos a los que ya se les averiguó el país en esta apertura de la app (para no medir la ruta cada vez). */
object RevisionPais { val hechos = mutableSetOf<String>() }
