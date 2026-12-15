package com.miplata.kotlin.nucleo

import com.miplata.kotlin.datos.Almacen
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class VacacionesTest {
    private fun nuevo(): Almacen {
        val hoy = Fechas.hoy()
        val copia = """{"sueldo":900000,"previo":0,"start":"${Fechas.iso(Fechas.dia(hoy) - 5)}","end":"${Fechas.iso(Fechas.dia(hoy) + 25)}",
          "items":[{"n":"Alquiler","a":60000,"p":false}],"spent":[],"recal":null,"nombre":"Martín"}"""
        val a = Almacen(Files.createTempDirectory("vac").toFile())
        assertNull(a.importar(copia))
        return a
    }
    private val sim = Vacaciones(7, listOf(Rubro("Viaje", 120000.0, false), Rubro("Alojamiento", 45000.0, true),
        Rubro("Comida", 25000.0, true), Rubro("Salidas", 15000.0, true)), 10, true)
    private fun hoyDe(a: Almacen) = Nucleo.calcular(a.estado!!, Fechas.hoy())

    @Test fun cuentaElTotal() {
        assertEquals(715000.0, sim.subtotal, 1e-9)
        assertEquals(71500.0, sim.montoImprevistos, 1e-9)
        assertEquals(786500.0, sim.total, 1e-9)
    }

    @Test fun guardarNoTocaLosNumeros() {
        val a = nuevo(); val antes = hoyDe(a).quedaHoy
        a.guardarVacaciones(sim)
        assertEquals(antes, hoyDe(a).quedaHoy, 1e-6)
        assertEquals(sim, Vacaciones.desde(a.estado!!.crudo))
    }

    @Test fun conPlataAparteElDiaNoCambia() {
        val a = nuevo(); val antes = hoyDe(a)
        a.cargarVacaciones(sim)
        val s = a.estado!!; val d = hoyDe(a)
        val g = s.items.single { it.n == Vacaciones.NOMBRE_GASTO }
        assertEquals(786500.0, g.a, 1e-9); assertEquals(false, g.f)
        assertEquals(antes.quedaHoy, d.quedaHoy, 1e-6)
        assertEquals(antes.saldo, d.saldo, 1e-6)
        assertEquals(antes.total + 786500.0, d.total, 1e-6)
        // cambiar el monto: la plata aparte lo sigue y el día sigue igual
        val k = s.items.indexOf(g)
        a.cambiarMontoItem(k, 900000.0); assertEquals(antes.quedaHoy, hoyDe(a).quedaHoy, 1e-6)
        a.cambiarMontoItem(k, 500000.0); assertEquals(antes.quedaHoy, hoyDe(a).quedaHoy, 1e-6)
        // borrar el gasto: también se va la plata aparte
        a.quitarItem(k)
        assertTrue(a.estado!!.ajustes.isEmpty())
        assertEquals(antes.quedaHoy, hoyDe(a).quedaHoy, 1e-6)
    }

    @Test fun delSueldoBajaElDia() {
        val a = nuevo(); val antes = hoyDe(a).quedaHoy
        a.cargarVacaciones(sim.copy(aparte = false))
        assertTrue(a.estado!!.ajustes.isEmpty())
        assertTrue(hoyDe(a).quedaHoy < antes - 1000)
    }

    @Test fun calculadoraDeNafta() {
        val auto = Viaje(Viaje.AUTO, kmIda = 350.0, kmPorLitro = 12.5, precioLitro = 1500.0, idaYVuelta = true, peajes = 4000.0)
        assertEquals(700.0, auto.km, 1e-9); assertEquals(56.0, auto.litros, 1e-9)
        assertEquals(88000.0, auto.costoAuto, 1e-9)                 // 56 L × $1.500 + $4.000
        val v = Vacaciones(4, listOf(Rubro("Viaje", 0.0, false, auto), Rubro("Comida", 10000.0, true)), 0, true)
        assertEquals(128000.0, v.total, 1e-9)
        // en avión vale el monto de los pasajes
        val avion = v.copy(rubros = listOf(Rubro("Viaje", 300000.0, false, Viaje(Viaje.AVION)), Rubro("Comida", 10000.0, true)))
        assertEquals(340000.0, avion.total, 1e-9)
        // solo ida
        assertEquals(44000.0, auto.copy(idaYVuelta = false, peajes = 2000.0).costoAuto, 1e-9)
        // se guarda y se lee igual
        val a = nuevo(); a.guardarVacaciones(v)
        assertEquals(v, Vacaciones.desde(a.estado!!.crudo))
    }

    @Test fun kmPorLitroConComaOPunto() {
        assertEquals(12.5, com.miplata.kotlin.ui.aDecimal("12,5"), 1e-9)
        assertEquals(12.5, com.miplata.kotlin.ui.aDecimal("12.5"), 1e-9)
        assertEquals(14.0, com.miplata.kotlin.ui.aDecimal("14"), 1e-9)
    }

    @Test fun simulacionViejaReconoceElViaje() {
        val a = nuevo()
        a.cambiarCampo("vacaciones", kotlinx.serialization.json.Json.parseToJsonElement(
            """{"dias":4,"imp":10,"aparte":true,"rubros":[{"n":"Viaje (ida y vuelta)","m":50000,"d":false},{"n":"Comida","m":1000,"d":true}]}""") as kotlinx.serialization.json.JsonObject)
        val v = Vacaciones.desde(a.estado!!.crudo)
        assertEquals(Viaje.AVION, v.rubros[0].viaje?.medio); assertNull(v.rubros[1].viaje)
        assertEquals(50000.0, v.totalRubro(v.rubros[0]), 1e-9)
    }

    @Test fun presupuestoYAlojamiento() {
        val v = sim.copy(presupuesto = 1_000_000.0)
        assertEquals(213500.0, v.sobraDelPresupuesto!!, 1e-9)
        assertEquals(72727.0, v.maximoPorNoche!!, 1e-9)       // (1.000.000 / 1,10 − 400.000) / 7
        assertEquals(11, v.nochesQueAlcanzan)                  // a $45.000 la noche
        assertEquals(-86500.0, sim.copy(presupuesto = 700000.0).sobraDelPresupuesto!!, 1e-9)
        assertNull(sim.sobraDelPresupuesto); assertNull(sim.maximoPorNoche)
    }

    @Test fun destinoYPresupuestoSeGuardan() {
        val v = sim.copy(destino = "Las Grutas, Río Negro", desde = "Godoy Cruz", presupuesto = 900000.0)
        val crudo = kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to v.aJson()))
        assertEquals(v, Vacaciones.desde(crudo))
        val viejo = kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to kotlinx.serialization.json.Json.parseToJsonElement("""{"dias":5,"rubros":[]}""")))
        val l = Vacaciones.desde(viejo)
        assertEquals("", l.destino); assertEquals(Vacaciones.DESDE_FABRICA, l.desde); assertEquals(0.0, l.presupuesto, 0.0)
    }

    @Test fun naftaConElDuna() {
        val vj = Viaje(Viaje.AUTO, 1121.0, Viaje.KML_DUNA, 1500.0, true, 0.0)
        assertEquals(2242.0, vj.km, 1e-9)
        assertEquals(123.87, vj.litros, 0.01)                  // ≈ 5,5 litros cada 100 km
        assertEquals(185801.0, vj.costoAuto, 1e-9)
    }

    @Test fun leeLasRespuestasDeLosMapas() {
        val lugar = Ruta.leerLugar("""[{"lat":"-40.9938214","lon":"-65.4763360","display_name":"Las Grutas, Departamento San Antonio, Río Negro, Argentina"}]""")!!
        assertEquals(-40.9938214, lugar.lat, 1e-9); assertEquals(-65.476336, lugar.lon, 1e-9)
        assertEquals("Las Grutas, Río Negro", Ruta.corto(lugar.nombre))
        assertNull(Ruta.leerLugar("[]")); assertNull(Ruta.leerLugar("basura"))
        assertEquals(1121.0, Ruta.leerKm("""{"code":"Ok","routes":[{"distance":1120574.5}]}""")!!, 1e-9)
        assertNull(Ruta.leerKm("""{"code":"NoRoute","routes":[]}"""))
        assertEquals("Ciudad de Mendoza, Mendoza", Ruta.corto("Ciudad de Mendoza, Sección 2ª Barrio Cívico, Departamento Capital, Mendoza, Argentina"))
    }

    @Test fun losLinksPidenPesos() {
        assertTrue(Ruta.linkAirbnb("Las Grutas").contains("currency=ARS"))
        assertTrue(Ruta.linkBooking("Las Grutas").contains("selected_currency=ARS"))
        val b = Ruta.linkBooking("Las Grutas", "2027-01-10", "2027-01-15", true)
        assertTrue(b.contains("checkin=2027-01-10") && b.contains("checkout=2027-01-15") && b.contains("order=price") && b.contains("hotelfacility%3D4"))
        assertTrue(Ruta.linkAirbnb("Las Grutas", "2027-01-10", "2027-01-15", true).contains("pets=1"))
        assertFalse(Ruta.linkAirbnb("Las Grutas", mascota = false).contains("pets=1"))
        assertEquals(6, Ruta.sitios("Las Grutas", "", "", true).size)
        val v = Vacaciones(dias = 5, fechaIda = "2027-01-10")
        assertEquals("2027-01-15", v.fechaVuelta); assertEquals("", Vacaciones().fechaVuelta)
    }

    @Test fun naftaEnLaRuta() {
        val csv = "\uFEFFindice_tiempo,empresa,localidad,provincia,producto,tipohorario,precio,fecha_vigencia,latitud,longitud,geojson\n" +
            "2026-12,YPF,GODOY CRUZ,MENDOZA,Nafta (súper) entre 92 y 95 Ron,Diurno,1500,2026-12-01 10:00:00,-32.93,-68.85,\"{\"\"type\"\": \"\"Point\"\", \"\"coordinates\"\": [-68.85, -32.93]}\"\n" +
            "2026-12,YPF,GODOY CRUZ,MENDOZA,Nafta (súper) entre 92 y 95 Ron,Nocturno,1600,2026-12-01 10:00:00,-32.93,-68.85,x\n" +
            "2026-12,SHELL,LUJAN,MENDOZA,Nafta (premium) de más de 95 Ron,Diurno,1800,2026-12-01 10:00:00,-32.95,-68.85,x\n" +
            "2026-12,AXION,SAN RAFAEL,MENDOZA,Nafta (súper) entre 92 y 95 Ron,Diurno,1540,2026-11-28 10:00:00,-33.00,-68.85,x\n" +
            "2026-12,PUMA,LEJOS,CHUBUT,Nafta (súper) entre 92 y 95 Ron,Diurno,1700,2026-12-02 10:00:00,-45.0,-68.85,x\n" +
            "2026-12,MAL,GODOY CRUZ,MENDOZA,Nafta (súper) entre 92 y 95 Ron,Diurno,15,2026-12-01 10:00:00,-32.94,-68.85,x\n"
        val est = NaftaRuta.leer(csv.reader().buffered())
        assertEquals(4, est.size)                              // sin la nocturna ni la premium
        val ruta = listOf(-32.90 to -68.85, -33.10 to -68.85)  // camino recto hacia el sur
        val r = NaftaRuta.enRuta(est, ruta, java.time.LocalDate.of(2026, 12, 3))!!
        assertEquals(2, r.estaciones)                          // la de Chubut queda lejos y la de $15 es un error de carga
        assertEquals(1520.0, r.promedio, 1e-9)
        assertEquals("2026-12-01", r.fechaMasNueva); assertFalse(r.viejo)
        assertTrue(NaftaRuta.enRuta(est, ruta, java.time.LocalDate.of(2027, 2, 1))!!.viejo)
        assertNull(NaftaRuta.enRuta(est, listOf(-20.0 to -60.0, -20.1 to -60.0)))
    }

    @Test fun leeElCaminoDeLaRuta() {
        val p = Ruta.leerPuntos("""{"code":"Ok","routes":[{"distance":1000,"geometry":{"type":"LineString","coordinates":[[-68.84,-32.88],[-68.0,-33.2]]}}]}""")
        assertEquals(listOf(-32.88 to -68.84, -33.2 to -68.0), p)
        assertTrue(NaftaRuta.esSuper("Nafta (súper) entre 92 y 95 Ron")); assertFalse(NaftaRuta.esSuper("Nafta (premium) de más de 95 Ron"))
    }

    @Test fun sugerenciasDeLugares() {
        val js = """{"features":[
          {"geometry":{"coordinates":[0.27,43.5]},"properties":{"name":"Las Grue","state":"Occitanie","country":"Francia","countrycode":"FR","osm_value":"village"}},
          {"geometry":{"coordinates":[-65.08,-40.80]},"properties":{"name":"Las Grutas","state":"Río Negro","countrycode":"AR","osm_value":"village"}},
          {"geometry":{"coordinates":[-68.13,-26.91]},"properties":{"name":"Las Grutas","state":"Catamarca","countrycode":"AR","osm_value":"isolated_dwelling"}}]}"""
        val l = Ruta.leerSugerencias(js)
        assertEquals(2, l.size)                                // Argentina primero, después las de afuera; sin casas sueltas
        assertEquals("Las Grutas, Río Negro", l[0].nombre); assertEquals(-40.80, l[0].lat, 1e-9)
        assertEquals("Las Grue, Occitanie, Francia", l[1].nombre)
        val soloAfuera = Ruta.leerSugerencias("""{"features":[{"geometry":{"coordinates":[-70.6,-33.4]},"properties":{"name":"Santiago","state":"Región Metropolitana","country":"Chile","countrycode":"CL","osm_value":"city"}}]}""")
        assertEquals("Santiago, Región Metropolitana, Chile", soloAfuera.single().nombre)
    }

    @Test fun laSerenaEsLaDeChile() {
        val l = Ruta.destinoChileno("La Serena")!!
        assertEquals(-29.9045, l.lat, 1e-4)
        assertNotNull(Ruta.destinoChileno("la serena, Chile")); assertNotNull(Ruta.destinoChileno("Viña del Mar, Valparaíso"))
        assertNotNull(Ruta.destinoChileno("La Serena, Coquimbo, Chile"))
        assertNull(Ruta.destinoChileno("La Serena, Mendoza")); assertNull(Ruta.destinoChileno("Las Grutas"))
        /* con esas coordenadas, la lista fija de peajes del Cristo Redentor → Ruta 5 Norte */
        val lista = PeajesRuta.para("", l.lat, l.lon)
        assertNotNull(lista); assertTrue(lista!!.any { it.moneda == "CLP" })
    }

    @Test fun lugaresElegidosSeGuardan() {
        val v = sim.copy(destino = "Las Grutas, Río Negro", destLat = -40.8, destLon = -65.08, desde = "Godoy Cruz, Mendoza", desdeLat = -32.93, desdeLon = -68.85)
        val crudo = kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to v.aJson()))
        val l = Vacaciones.desde(crudo)
        assertEquals(v, l); assertEquals(-40.8, l.lugarDestino!!.lat, 1e-9); assertNull(sim.lugarDestino)
    }

    @Test fun leeLaEstimacionDeLaIA() {
        val t = "Acá va:\n```json\n{\"comida_dia\":45000,\"salidas_dia\":\"20.000\",\"alojamiento_noche\":80000,\"peajes_ida\":0,\"nafta_super\":1520,\"explicacion\":\"Precios de diciembre.\"}\n```"
        val e = EstimacionViaje.leer(t, listOf("ejemplo.com"))!!
        assertEquals(45000.0, e.comidaDia, 0.0); assertEquals(20000.0, e.salidasDia, 0.0); assertEquals(80000.0, e.alojamientoNoche, 0.0)
        assertEquals(1520.0, e.naftaSuper, 0.0); assertEquals("Precios de diciembre.", e.explicacion)
        assertNull(EstimacionViaje.leer("no sé")); assertNull(EstimacionViaje.leer("{\"comida_dia\":0}"))
        assertTrue(EstimacionViaje.pregunta("Godoy Cruz", "Las Grutas", 5, 1121.0).contains("2 personas"))
    }

    @Test fun opcionesDeAlojamientoOrdenadas() {
        val t = """{"opciones":[{"nombre":"Cabañas Mar","tipo":"cabaña","precio_noche":"95.000","mascotas":true,"sitio":"Booking","link":"https://booking.com/x"},
            {"nombre":"Depto Centro","tipo":"departamento","precio_noche":70000,"mascotas":null,"sitio":"Airbnb","link":"no es link"},
            {"nombre":"Sin precio","precio_noche":0}]}"""
        val o = OpcionAlojamiento.leer(t)
        assertEquals(listOf("Depto Centro", "Cabañas Mar"), o.map { it.nombre })
        assertEquals(95000.0, o[1].precioNoche, 0.0); assertEquals(true, o[1].mascotas); assertNull(o[0].mascotas)
        assertEquals("", o[0].link); assertTrue(OpcionAlojamiento.pregunta("Las Grutas", "", "", 5, true).contains("MASCOTAS"))
    }

    @Test fun fechaYMascotaSeGuardan() {
        val v = sim.copy(fechaIda = "2027-01-10", conMascota = false)
        assertEquals(v, Vacaciones.desde(kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to v.aJson()))))
        assertTrue(Vacaciones().conMascota)
    }

    @Test fun alojamientoEnDolares() {
        assertEquals(50.0, Vacaciones.porNoche(250.0, 5), 0.0); assertEquals(41.67, Vacaciones.porNoche(250.0, 6), 0.0); assertEquals(0.0, Vacaciones.porNoche(250.0, 0), 0.0)
        val v = Vacaciones(dias = 5, rubros = listOf(Rubro("Alojamiento (por noche)", 50.0, true, moneda = "USD")), imprevistos = 0,
            moneda = "CLP", cambio = 1.6, dolar = 1655.0, conTarjeta = true)
        assertEquals(537_875.0, v.total, 0.5)                                   // US$ 250 con el 30%
        assertEquals(413_750.0, v.copy(conTarjeta = false).total, 0.5)          // pagando con dólares
        assertEquals(0.0, v.copy(dolar = 0.0).total, 0.0)                       // sin cotización no inventa
        assertEquals(5, v.copy(presupuesto = 540_000.0).nochesQueAlcanzan)
        assertEquals(v, Vacaciones.desde(kotlinx.serialization.json.JsonObject(mapOf(Vacaciones.CLAVE to v.aJson()))))
        /* los viajes guardados antes siguen dando lo mismo */
        assertEquals(5 * 1000 * 1.6 * 1.3, v.copy(rubros = listOf(Rubro("Comida", 1000.0, true, extranjera = true))).total, 0.5)
        assertEquals(5000.0, v.copy(rubros = listOf(Rubro("Comida", 1000.0, true))).total, 0.0)
    }

    @Test fun guiaDeGastosSoloChile() {
        assertEquals(3, GuiaGastos.para("CLP").size); assertTrue(GuiaGastos.para("BRL").isEmpty())
        assertEquals(GuiaGastos.CHILE, GuiaGastos.CHILE.sortedBy { it.comida + it.salidas })
    }
}
