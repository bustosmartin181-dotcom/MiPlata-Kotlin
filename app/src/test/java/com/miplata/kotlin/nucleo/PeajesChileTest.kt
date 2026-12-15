package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class PeajesChileTest {
    private fun p(n: String) = PeajesChile.TRONCALES.first { it.nombre == n }.let { it.lat to it.lon }
    private val mendoza = -32.89 to -68.84
    private val cristo = -32.8226 to -70.0717
    private val losAndes = -32.833 to -70.598

    @Test fun mendozaLaSerenaEncuentraLosDeLaRuta5() {
        val ruta = listOf(mendoza, cristo, p("Guardia Vieja"), losAndes, PeajesChile.PANQUEHUE.lat to PeajesChile.PANQUEHUE.lon, p("Las Vegas"), p("El Melón"),
            p("Pichidangui"), p("Troncal Sur (Angostura de Gálvez)"), p("Troncal Norte (Cerrillos Bajos)"), -29.9027 to -71.2519)
        val n = PeajesChile.enRuta(ruta).map { it.nombre }
        assertEquals(listOf("Guardia Vieja", "Panquehue", "Las Vegas", "El Melón", "Pichidangui", "Troncal Sur (Angostura de Gálvez)", "Troncal Norte (Cerrillos Bajos)"), n)
        val l = PeajesRuta.para("Cristo Redentor", -29.9027, -71.2519, n)!!
        assertEquals(7 to 7, PeajesRuta.cantidad(l))
        assertEquals(19_350.0, PeajesRuta.suma(l, "CLP", false), 1e-9)
    }

    @Test fun aSantiagoPorLaRuta57SinPanquehue() {
        val ruta = listOf(mendoza, cristo, p("Guardia Vieja"), losAndes, p("Chacabuco"), p("San José"), -33.45 to -70.65)
        val n = PeajesChile.enRuta(ruta).map { it.nombre }
        assertEquals(listOf("Guardia Vieja", "Chacabuco", "San José"), n)
    }

    @Test fun unaPlazaLejosNoCuenta() {
        val ruta = listOf(-33.0 to -71.0, -33.0 to -71.1)   // pasa a ~7 km de Quillota
        assertTrue(PeajesChile.enRuta(ruta).isEmpty())
    }

    @Test fun plazaSinTarifaSeMuestraPeroNoSuma() {
        val l = PeajesRuta.deRuta(listOf("Lo Prado", "Troncal Sur (Ruta 68)"))
        assertTrue(l.last().sinPrecio)
        assertEquals(2_700.0, PeajesRuta.suma(l, "CLP", false), 1e-9)
    }
}
