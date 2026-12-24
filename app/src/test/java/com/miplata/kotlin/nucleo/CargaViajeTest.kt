package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class CargaViajeTest {
    private val c = CargaViaje("La Serena", "2028-02-10", 4, 300.0, 450_000.0, 200.0, true, "Calle Falsa 123", "2028-01-05", 900_000.0, "el banco", mapOf("USD" to 70.0), 40.0)
    private val v = Vacaciones(dias = 7, destino = "La Serena, Coquimbo, Chile", fechaIda = "2028-02-09", moneda = "CLP", cambio = 1.6, dolar = 1500.0, fuera = true,
        rubros = listOf(Rubro("Viaje", 0.0, false, Viaje()), Rubro("Alojamiento (por noche)", 60_000.0, true, extranjera = true), Rubro("Comida (por día)", 40_000.0, true, extranjera = true)))

    @Test fun vaYVuelveEnElLink() {
        assertEquals(c, CargaViaje.leer("Mirá esto https://ejemplo.com/cargar.html#" + c.aLink() + " \nchau"))
        assertNull(CargaViaje.leer("https://airbnb.com/rooms/123"))
        assertNull(CargaViaje.leer("cargar=estonoesunjson"))
    }

    @Test fun cargaElViajeSinTocarLoDemas() {
        assertTrue(c.esPara(v)); assertFalse(c.esPara(v.copy(destino = "Mar del Plata")))
        val r = c.enElViaje(v)
        assertEquals("2028-02-10", r.fechaIda); assertEquals(4, r.dias); assertEquals(200.0, r.alojTotal, 0.0)
        assertEquals("USD", r.alojamiento!!.moneda); assertTrue(r.alojPagado); assertEquals("Calle Falsa 123", r.alojDir)
        assertEquals(v.rubros[2], r.rubros[2]); assertEquals(3, r.rubros.size); assertEquals(v.destino, r.destino)
        assertEquals(r, c.enElViaje(r))   // dos veces = igual
    }

    @Test fun laCompraNoSeDuplica() {
        val (uno, a) = c.compra(emptyMap(), emptyList())
        assertEquals(CargaViaje.Compra.NUEVA, a); assertEquals(1, uno.size)
        assertEquals(uno to CargaViaje.Compra.YA_ESTABA, c.compra(mapOf("ARS" to 900_000.0), uno))
        val mal = listOf(EnElCamino.Cambio("ARS", 500_000.0, "USD", 300.0, "2028-01-02"))
        val (bien, b) = c.compra(emptyMap(), mal)
        assertEquals(CargaViaje.Compra.CORREGIDA, b); assertEquals(1, bien.size); assertEquals(450_000.0, bien[0].montoDe, 0.0)
        val otra = listOf(EnElCamino.Cambio("ARS", 150_000.0, "USD", 100.0))
        assertEquals(otra to CargaViaje.Compra.NO_TOCADA, c.compra(emptyMap(), otra))
        assertEquals(CargaViaje.Compra.NO_TOCADA, c.compra(mapOf("USD" to 300.0), emptyList()).second)
    }
}
