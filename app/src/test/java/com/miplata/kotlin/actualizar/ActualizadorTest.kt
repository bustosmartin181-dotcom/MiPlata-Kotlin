package com.miplata.kotlin.actualizar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActualizadorTest {
    @Test fun leeElUltimoReleaseDeGitHub() {
        val json = """{"tag_name":"v10.0.212","name":"Mi plata 10.0.212","assets":[
            {"name":"notas.txt","browser_download_url":"https://x/notas.txt","size":10},
            {"name":"MiPlata-10.0.212.apk","browser_download_url":"https://github.com/b/r/releases/download/v10.0.212/MiPlata-10.0.212.apk","size":35560852}]}"""
        val n = Actualizador.leer(json)!!
        assertEquals(212L, n.numero)
        assertEquals("10.0.212", n.nombre)
        assertEquals("https://github.com/b/r/releases/download/v10.0.212/MiPlata-10.0.212.apk", n.url)
        assertEquals(35560852L, n.bytes)
    }

    @Test fun sinApkNoHayNovedad() {
        assertNull(Actualizador.leer("""{"tag_name":"v10.0.213","assets":[]}"""))
        assertNull(Actualizador.leer("""{"tag_name":"sin-numero","assets":[{"name":"a.apk","browser_download_url":"u","size":1}]}"""))
        assertNull(Actualizador.leer("no es json"))
    }
}
