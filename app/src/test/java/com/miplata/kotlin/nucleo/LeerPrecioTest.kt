package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class LeerPrecioTest {
    private fun montos(t: String) = LeerPrecio.precios(t).map { it.monto }

    @Test fun preciosChilenos() {
        assertEquals(listOf(39_990.0), montos("$39.990"))
        assertEquals(listOf(1_290.0), montos("$ 1.290"))
        assertEquals(listOf(12_990.0), montos("CLP 12.990"))
        assertEquals(listOf(45_990.0, 39_990.0), montos("Normal $45.990 Oferta $39.990"))
        assertEquals(listOf(5_000.0), montos("2x $5.000"))
        assertEquals(listOf(1_990.0), montos("Precio x kg $1.990"))
    }

    @Test fun ignoraLoQueNoEsPrecio() {
        assertTrue(montos("500 g").isEmpty())
        assertTrue(montos("1,5 lt").isEmpty())
        assertTrue(montos("30% dto").isEmpty())
        assertTrue(montos("2026").isEmpty())
        assertTrue(montos("Talle 42").isEmpty())
        assertTrue(montos("Cafetera Oster").isEmpty())
    }

    @Test fun eligeElDelMedio() {
        val v = listOf(
            LeerPrecio.Visto("$12.990", 0.2f, 0.45f, 0.03f),
            LeerPrecio.Visto("$39.990", 0.5f, 0.46f, 0.05f),
            LeerPrecio.Visto("$7.490", 0.85f, 0.45f, 0.03f))
        assertEquals(39_990.0, LeerPrecio.elegir(v)!!, 0.0)
        assertNull(LeerPrecio.elegir(listOf(LeerPrecio.Visto("$7.490", 0.95f, 0.95f, 0.03f))))
    }

    @Test fun estableEsperaDosCuadros() {
        val e = LeerPrecio.Estable()
        assertNull(e.ver(39_990.0)); assertEquals(39_990.0, e.ver(39_990.0)!!, 0.0)
        assertEquals(39_990.0, e.ver(12_990.0)!!, 0.0); assertEquals(12_990.0, e.ver(12_990.0)!!, 0.0)
    }
}
