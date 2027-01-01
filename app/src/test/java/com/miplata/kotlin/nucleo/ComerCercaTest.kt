package com.miplata.kotlin.nucleo

import org.junit.Assert.assertEquals
import org.junit.Test

class ComerCercaTest {
    private val mariscos = ComerCerca.OPCIONES[0]
    private val base = "https://www.google.com/maps/search/?api=1&query="

    @Test fun deViajeBuscaDondeEsten() = assertEquals(base + "restaurante%20de%20mariscos", ComerCerca.link(mariscos, "Viña del Mar, Chile", true))
    @Test fun antesDeSalirBuscaEnElDestino() = assertEquals(base + "restaurante%20de%20mariscos%20en%20Vi%C3%B1a%20del%20Mar", ComerCerca.link(mariscos, "Viña del Mar, Chile", false))
    @Test fun sinDestinoNoDejaUnEnSuelto() = assertEquals(base + "restaurante%20de%20mariscos", ComerCerca.link(mariscos, "", false))
}
