package com.miplata.kotlin.nucleo

import org.junit.Assert.*
import org.junit.Test

class EnElCaminoTest {
    private val v = Vacaciones(
        dias = 5, fuera = true, moneda = "CLP", cambio = 1.5, dolar = 1500.0, conTarjeta = false,
        destino = "Concón, Valparaíso, Chile", desde = "Perdriel, Mendoza", fechaIda = "2027-01-03", destLat = -32.93, destLon = -71.52,
        rubros = listOf(
            Rubro("Viaje", 0.0, false, Viaje(Viaje.AUTO, kmIda = 380.0, kmPorLitro = 17.0, precioLitro = 1600.0, idaYVuelta = true,
                kmAr = 200.0, frontera = "Cristo Redentor", precioAfuera = 1486.0, tanque = 45.0)),
            Rubro("Alojamiento (por noche)", 60_000.0, true),
            Rubro("Comida (por día)", 40_000.0, true, extranjera = true),
            Rubro("Salidas y paseos (por día)", 20_000.0, true, extranjera = true)),
        imprevistos = 10)

    @Test fun lasParadasSiguenElPlanDeCarga() {
        val p = EnElCamino.paradas(v)
        println(p.joinToString("\n"))
        assertEquals("salida", p.first().id)
        assertEquals("usp-ida", p[1].id)
        assertEquals("usp-vuelta", p.last().id)
        val plan = v.planCarga!!
        /* a la vuelta, en Uspallata, se carga lo justo para llegar a casa: no hace falta llenar */
        val justo = p.last().litros
        assertTrue(justo >= plan.aCasa && justo < plan.aCasa + 1)
        assertEquals(plan.hastaUltima, p[1].litros, 0.01)
        assertTrue(p.any { it.tipo == EnElCamino.Tipo.PEAJE && !it.vuelta })
        assertTrue(p.any { it.tipo == EnElCamino.Tipo.PEAJE && it.vuelta })
        val idIda = p.indexOfFirst { it.id == "usp-ida" }
        assertTrue(p.withIndex().filter { it.value.tipo == EnElCamino.Tipo.PEAJE && !it.value.vuelta }.all { it.index > idIda })
        assertEquals(p.size, p.map { it.id }.toSet().size)
    }

    @Test fun planContraReal() {
        val r = EnElCamino.comparar(v, listOf("nafta" to 80_000.0, "super" to 10_000.0, "comida" to 5_000.0, "peaje" to 1_900.0))
        val nafta = r.first { it.clave == "nafta" }
        assertEquals(v.naftaAca + v.copy(conTarjeta = false).naftaAfuera, nafta.plan, 1.0)
        assertEquals(80_000.0, nafta.real, 0.0)
        assertEquals(15_000.0, r.first { it.clave == "comida" }.real, 0.0)
        assertTrue(r.any { it.clave == "aloj" })
        assertFalse(r.any { it.nombre.startsWith("Imprevistos") })
    }

    @Test fun plataEnElBolsillo() {
        val b = EnElCamino.bolsillo(mapOf("ARS" to 200_000.0, "CLP" to 50_000.0, "USD" to 400.0),
            listOf("ARS" to 18_000.0, "CLP" to 2_400.0),
            listOf(EnElCamino.Cambio("USD", 100.0, "CLP", 93_000.0)))
        assertEquals(182_000.0, b["ARS"]!!, 0.0)
        assertEquals(140_600.0, b["CLP"]!!, 0.0)
        assertEquals(300.0, b["USD"]!!, 0.0)
    }

    @Test fun adivinaElTipo() {
        assertEquals("nafta", EnElCamino.adivinar("YPF Uspallata"))
        assertEquals("super", EnElCamino.adivinar("Jumbo Viña"))
        assertEquals("comida", EnElCamino.adivinar("Cena"))
        assertEquals("otro", EnElCamino.adivinar("Precio leído"))
    }

    @Test fun elDiaDelViaje() {
        assertNull(EnElCamino.diaDelViaje(v, "2027-01-02"))
        assertEquals(1, EnElCamino.diaDelViaje(v, "2027-01-03"))
        assertEquals(3, EnElCamino.diaDelViaje(v, "2027-01-05"))
        assertNull(EnElCamino.diaDelViaje(v, "2027-02-01"))
    }
}
