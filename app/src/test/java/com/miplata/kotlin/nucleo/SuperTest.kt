package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

/** 🛒 Lista del súper: agregar, se acabó, changuito, ticket y juntar con el teléfono de Mariela. */
class SuperTest {
    private var reloj = 1000L
    private fun t() = ++reloj

    private fun q(t: String) = Super.interpretar(t).let { listOf(it.nombre, it.cant, it.envase, it.tam) }

    @Test fun interpretaLoQueEscribis() {
        assertEquals(listOf("Arroz", 2.0, "paquete", "1 kg"), q("arroz 2 paquetes de 1 kg"))
        assertEquals(listOf("Arroz", null, null, "1 kg"), q("arroz 1kg"))
        assertEquals(listOf("Arroz", 2.0, null, "1 kg"), q("2 arroz 1 kg"))
        assertEquals(listOf("Leche", 3.0, null, null), q("3 leche"))
        assertEquals(listOf("Aceite", 1.0, "botella", "1,5 L"), q("aceite 1 botella de 1,5 L"))
        assertEquals(listOf("Fideos", 2.0, "paquete", null), q("2 paquetes de fideos"))
        assertEquals(listOf("Yerba", null, null, "500 g"), q("yerba 500gr"))
        assertEquals(listOf("Arroz tío Carlos", null, null, "1 kg"), q("Arroz tío Carlos 1kg"))
    }

    @Test fun seMuestraClaro() {
        assertEquals("2 paquetes de 1 kg", Super.textoCantidad(2.0, "paquete", "1 kg"))
        assertEquals("1 paquete de 1 kg", Super.textoCantidad(1.0, "paquete", "1 kg"))
        assertEquals("2 × 1 kg", Super.textoCantidad(2.0, "", "1 kg"))
        assertEquals("1 kg", Super.textoCantidad(1.0, "", "1 kg"))
        assertEquals("3 sachets de 1 L", Super.textoCantidad(3.0, "sachet", "1 L"))
        assertEquals("3", Super.textoCantidad(3.0, "", ""))
        assertEquals("No hay", Super.textoCantidad(0.0, "paquete", "1 kg"))
    }

    @Test fun loGuardadoAntesSeAcomoda() {
        assertEquals("" to "1 kg", Super.acomodar("1kg", ""))          // el "0 1kg" de la captura
        assertEquals("paquete" to "", Super.acomodar("paquetes", ""))
        assertEquals("paquete" to "1 kg", Super.acomodar("paquetes de 1kg", ""))
        val p = Producto.desde("a", kotlinx.serialization.json.buildJsonObject { put("n", kotlinx.serialization.json.JsonPrimitive("Arroz")); put("un", kotlinx.serialization.json.JsonPrimitive("1kg")) })
        assertEquals("No hay", p.texto(0.0)); assertEquals("2 × 1 kg", p.texto(2.0))
    }

    @Test fun seAcaboPideLoQueCompraste_ytuElegisCuanto() {
        var s = Super().agregar("azúcar 2", t(), "a")
        s = s.tildar("a", true, t()).terminarCompra(t())
        val a = s.productos["a"]!!
        assertEquals(2.0, a.hay, 0.0); assertEquals(0.0, a.comprar, 0.0); assertEquals(2.0, a.ult, 0.0)
        s = s.seAcabo("a", t())
        assertEquals(2.0, s.productos["a"]!!.comprar, 0.0)     // propone lo de la última vez
        s = s.ponerComprar("a", 1.0, t())                        // vos decidís: este mes, 1
        assertEquals(1.0, s.productos["a"]!!.comprar, 0.0)
        assertEquals(0.0, s.productos["a"]!!.hay, 0.0)
    }

    @Test fun loQueNoTildasteQuedaParaLaProxima() {
        var s = Super().agregar("yerba", t(), "y").agregar("leche 3", t(), "l")
        s = s.tildar("y", true, t()).terminarCompra(t())
        assertEquals(listOf("Leche"), s.paraComprar.map { it.n })
        assertEquals(1.0, s.productos["y"]!!.hay, 0.0)
    }

    @Test fun agregarAlgoQueYaExisteNoLoDuplica() {
        var s = Super().agregar("Azúcar", t(), "a").agregar("azucar 3", t(), "b")
        assertEquals(1, s.vivos.size); assertEquals(3.0, s.productos["a"]!!.comprar, 0.0)
    }

    @Test fun plata() {
        assertEquals(4500.0, LeerTicket.dinero("4.500,00")!!, 0.0)
        assertEquals(4500.0, LeerTicket.dinero("$4.500,00")!!, 0.0)
        assertEquals(4500.0, LeerTicket.dinero("4500.00")!!, 0.0)
        assertEquals(1234.5, LeerTicket.dinero("1.234,50")!!, 0.0)
        assertEquals(12500.0, LeerTicket.dinero("12.500")!!, 0.0)
        assertNull(LeerTicket.dinero("7790001234567"))   // código de barras
        assertNull(LeerTicket.dinero("2"))
        assertNull(LeerTicket.dinero("YERBA"))
    }

    private val ticketA4 = listOf(
        "SUPERMERCADO EJEMPLO S.A.   CUIT 30-12345678-9",
        "Fecha 06/12/2026  Factura B 0003-00012345",
        "7790387000123 YERBA PLAYADITO 1KG        1 x 4.500,00      4.500,00",
        "7790001000456 LECHE LS ENT SACHET 1L     3 x 1.200,00      3.600,00",
        "7790070000789 AZUCAR LEDESMA 1KG         1 x 1.350,00      1.350,00",
        "7791234000111 GALLETITAS CRIOLLITAS 3U   2 x 1.100,00      2.200,00",
        "SUBTOTAL                                                  11.650,00",
        "TOTAL                                                  $  11.650,00",
        "Pago con Mercado Pago                                     11.650,00",
    )

    @Test fun leeElTicketA4() {
        val l = LeerTicket.leerTexto(ticketA4)
        assertEquals(11650.0, l.total!!, 0.0)
        assertEquals(4, l.renglones.size)
        assertEquals("YERBA PLAYADITO 1KG", l.renglones[0].texto)
        assertEquals(4500.0, l.renglones[0].precio, 0.0)
        assertEquals(3.0, l.renglones[1].cant, 0.0)
        assertEquals(3600.0, l.renglones[1].precio, 0.0)
        assertEquals(l.total!!, l.renglones.sumOf { it.precio }, 0.0)
    }

    @Test fun emparejaConTuListaAunqueEsteAbreviado() {
        var s = Super().agregar("Yerba 1 kg", t(), "y").agregar("Leche 3", t(), "l").agregar("Azúcar", t(), "a").agregar("Fideos", t(), "f")
        val l = LeerTicket.leerTexto(ticketA4 + "FIDEOS MATARAZZO TIRABUZ 500G   1.050,00")
        val m = LeerTicket.emparejar(l.renglones, s.vivos)
        assertEquals(listOf("y", "l", "a", null, "f"), m)
        // aplicar: precio por unidad, al changuito y aprende cómo aparece
        s = s.aplicarTicket(l.renglones.zip(m).mapNotNull { (r, id) -> id?.let { it to r } }, "2026-12-06", t())
        assertEquals(1200.0, s.productos["l"]!!.precio, 0.0)
        assertTrue(s.productos["l"]!!.tilde)
        assertTrue("leche ls ent sachet 1l" in s.productos["l"]!!.alias)
        // la próxima vez lo reconoce por lo aprendido aunque el nombre no se parezca
        val r2 = RenglonTicket("LECHE LS ENT SACHET 1L", 3900.0, 3.0)
        val s2 = s.renombrar("l", "La Serenísima", "", "", t())
        assertEquals(listOf("l"), LeerTicket.emparejar(listOf(r2), s2.vivos))
    }

    @Test fun renglonesDesdeLaFoto_columnasSeparadas() {
        // en la foto el nombre y el precio son bloques distintos, pero a la misma altura
        val p = listOf(
            LeerTicket.Pieza("4.500,00", 900f, 101f, 20f), LeerTicket.Pieza("YERBA", 100f, 100f, 20f), LeerTicket.Pieza("PLAYADITO", 220f, 99f, 20f),
            LeerTicket.Pieza("AZUCAR", 100f, 140f, 20f), LeerTicket.Pieza("1.350,00", 900f, 141f, 20f),
        )
        assertEquals(listOf("YERBA PLAYADITO 4.500,00", "AZUCAR 1.350,00"), LeerTicket.renglones(p))
        assertEquals(2, LeerTicket.leer(p).renglones.size)
    }

    @Test fun juntarConMariela_ganaElCambioMasNuevo() {
        val yo = Super().agregar("yerba", 10, "y").agregar("pan", 20, "p")
        val ella = Super().agregar("yerba 2", 15, "y").agregar("azúcar", 12, "a").productos +
            ("p" to yo.productos["p"]!!.copy(borrado = true, u = 5))   // un cambio viejo de ella no pisa el mío
        val j = yo.juntar(ella)
        assertEquals(2.0, j.productos["y"]!!.comprar, 0.0)
        assertFalse(j.productos["p"]!!.borrado)
        assertNotNull(j.productos["a"])
        // ida y vuelta por JSON
        val de = Super.desde(kotlinx.serialization.json.JsonObject(mapOf(Super.CLAVE to j.aJson())))
        assertEquals(j.productos, de.productos)
    }

    @Test fun codigoDeLaCasa() {
        val c = Super.codigoNuevo(java.util.Random(1))
        assertEquals(24, c.length)
    }

    @Test fun misPrecios_seGuardanConCadaTicketYSeComparan() {
        var s = Super().agregar("Leche", t(), "l").agregar("Yerba", t(), "y")
        // noviembre: 3 leches a $3.600 (=$1.200 c/u)
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE LS", 3600.0, 3.0)), "2026-11-05", t())
        assertNull(s.cambio("l"))                                   // con un solo precio no hay comparación
        // otro ticket en noviembre y uno en diciembre
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE LS", 1250.0)), "2026-11-20", t())
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE LS", 1350.0), "y" to RenglonTicket("YERBA", 4500.0)), "2026-12-06", t())
        assertEquals(listOf(1200.0, 1250.0, 1350.0), s.preciosDe("l").map { it.precio })
        val c = s.cambio("l")!!
        assertEquals("2026-11-20", c.antes.fecha)                   // contra el último del mes anterior
        assertEquals(8.0, c.porcentaje, 0.01); assertTrue(c.subio)
        assertEquals(1350.0, s.productos["l"]!!.precio, 0.0)        // el último precio de siempre sigue andando
        // el mismo día dos veces: se reemplaza, no se duplica
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE LS", 1300.0)), "2026-12-06", t())
        assertEquals(3, s.preciosDe("l").size); assertEquals(1300.0, s.preciosDe("l").last().precio, 0.0)
        // bajó
        s = s.aplicarTicket(listOf("y" to RenglonTicket("YERBA", 4200.0)), "2027-01-04", t())
        assertTrue(s.cambio("y")!!.bajo)
        // producto nuevo desde el ticket también entra al historial
        s = s.nuevoDelTicket(RenglonTicket("ARROZ GALLO 1KG", 2400.0, 2.0), "Arroz", "2026-12-06", t(), "a")
        assertEquals(listOf(PrecioVisto("2026-12-06", 1200.0)), s.preciosDe("a"))
    }

    @Test fun misPrecios_seGuardanEnElTelefonoYNoSePierdenConMariela() {
        var s = Super(codigo = "abc").agregar("Leche", t(), "l")
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE", 1200.0)), "2026-11-05", t())
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE", 1300.0)), "2026-12-05", t())
        val leida = Super.desde(kotlinx.serialization.json.buildJsonObject { put(Super.CLAVE, s.aJson()) })
        assertEquals(s.historial, leida.historial)
        // Mariela cambia la leche (su página no conoce el historial): el historial queda
        val deElla = mapOf("l" to s.productos["l"]!!.copy(comprar = 2.0, u = reloj + 100))
        assertEquals(2, s.juntar(deElla).preciosDe("l").size)
        assertFalse(s.productosJson().toString().contains("2026-11-05"))   // no viaja a la nube
    }

    @Test fun misPrecios_datosDeAntesSinHistorial() {
        // antes solo se guardaba el último precio: cuenta como el primero del historial
        var s = Super(productos = mapOf("l" to Producto("l", "Leche", precio = 1100.0, fechaPrecio = "2026-10-10")))
        assertEquals(1, s.preciosDe("l").size)
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE", 1210.0)), "2026-12-01", t())
        assertEquals(10.0, s.cambio("l")!!.porcentaje, 0.01)
    }

    @Test fun cuantoSaleLaLista() {
        var s = Super().agregar("Leche 3", t(), "l").agregar("Pan", t(), "p")
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE", 1200.0)), "2026-12-01", t())
        assertEquals(3600.0, s.costoLista, 0.0)
        assertEquals(1, s.sinPrecioEnLista)
    }

    @Test fun mudanzaALaWeb_preciosEnElFormatoDeLaApp() {
        var s = Super(productos = mapOf("v" to Producto("v", "Vino", precio = 3000.0, fechaPrecio = "2026-10-01"))).agregar("Leche", t(), "l")
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE", 1200.0)), "2026-11-05", t())
        s = s.aplicarTicket(listOf("l" to RenglonTicket("LECHE", 1300.0)), "2026-12-05", t())
        val remoto = kotlinx.serialization.json.Json.parseToJsonElement("""{"l":[["2026-12-05",1350,99],["2026-12-20",1400,100]]}""") as kotlinx.serialization.json.JsonObject
        val w = s.preciosParaWeb(remoto).toString()
        assertEquals("""{"l":[["2026-11-05",1200,0],["2026-12-05",1350,99],["2026-12-20",1400,100]],"v":[["2026-10-01",3000,0]]}""", w)
    }
}
