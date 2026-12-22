package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class ZonasDestinoTest {
    private val json = """{"v":1,"actualizado":"2026-12-22T11:00:00Z","items":[
        {"clave":"menu_dia","nombre":"Menú","grupo":"afuera","precio":9000},
        {"clave":"helado","nombre":"Helado","grupo":"afuera","precio":3000},
        {"clave":"pan_kg","nombre":"Pan","grupo":"super","precio":2000},
        {"clave":"micro","nombre":"Micro","grupo":"transporte","precio":790}],
      "zonas":[
        {"nombre":"Viña del Mar","n":5,"items":[{"clave":"menu_dia","grupo":"afuera","precio":9900},{"clave":"cafe","grupo":"afuera","precio":3350},
            {"clave":"plato_restaurante","grupo":"afuera","precio":14400},{"clave":"alojamiento_noche","grupo":"alojamiento","precio":25000}]},
        {"nombre":"Concón","n":2,"items":[{"clave":"plato_restaurante","grupo":"afuera","precio":13490}]},
        {"nombre":"Valparaíso","n":9,"items":[{"clave":"menu_dia","grupo":"afuera","precio":6000}]}]}"""
    private val l = PreciosDestino.leer(json)!!

    @Test fun leeLasZonas() {
        assertEquals(3, l.zonas.size)
        assertEquals(25000.0, ZonasDestino.zona(l, "Viña del Mar")!!.precio("alojamiento_noche")!!, 0.1)
        assertEquals(3, ZonasDestino.propios(l, "Viña del Mar"))
    }

    @Test fun zonaDelDestino() {
        assertEquals("Viña del Mar", ZonasDestino.zonaDe("Viña del Mar, Valparaíso, Chile"))
        assertEquals("Concón", ZonasDestino.zonaDe("Concon"))
        assertEquals("Reñaca", ZonasDestino.zonaDe("Reñaca, Viña del Mar"))
        assertNull(ZonasDestino.zonaDe("La Serena"))
    }

    @Test fun sinMenuPropioNoSeComparaLaComida() {
        assertNull(ZonasDestino.listaDeZona(l, "Concón"))
        assertNull(ZonasDestino.listaDeZona(l, "Reñaca"))
        val v = ZonasDestino.listaDeZona(l, "Viña del Mar")!!
        assertEquals(9900.0, v.precio("menu_dia")!!, 0.1)
        assertEquals(3000.0, v.precio("helado")!!, 0.1)   // lo que la zona no tiene: el general
    }

    @Test fun ahorroDeConcon() {
        val vina = ZonasDestino.opcion(l, "Viña del Mar", 50_000.0, 5, 3)
        val concon = ZonasDestino.opcion(l, "Concón", 40_100.0, 5, 3)
        assertEquals(0.0, vina.micro, 0.1)
        assertEquals(9_480.0, concon.micro, 0.1)
        assertTrue(concon.pocosDatos)
        val a = ZonasDestino.ahorro(vina, concon)!!
        assertFalse(a.conComida)
        assertEquals(49_500.0, a.alojamiento, 0.1)
        assertEquals(40_020.0, a.total, 0.1)
    }

    @Test fun conComidaEntraLaDiferencia() {
        val vina = ZonasDestino.opcion(l, "Viña del Mar", 50_000.0, 5, 3)
        val valpo = ZonasDestino.opcion(l, "Valparaíso", 50_000.0, 5, 3)
        val a = ZonasDestino.ahorro(vina, valpo)!!
        assertTrue(a.conComida)
        assertEquals((9900 - 6000) * 2 * 5.0, a.comida, 1.0)
    }

    @Test fun sinPrecioDeAlojamientoNoHayCuenta() {
        assertNull(ZonasDestino.ahorro(ZonasDestino.opcion(l, "Viña del Mar", 50_000.0, 5, 3), ZonasDestino.opcion(l, "Concón", null, 5, 3)))
    }
}
