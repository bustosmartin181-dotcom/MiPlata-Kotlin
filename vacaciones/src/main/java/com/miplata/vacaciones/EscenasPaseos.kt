package com.miplata.vacaciones

import androidx.compose.ui.graphics.Color
import com.miplata.kotlin.nucleo.Paseos

/* 🏖️ Las postales: un dibujo por cada tipo de día. */

enum class Postal { RELOJ, PLAYA, CERROS, DUNAS, RUEDA, JARDIN }

/** Qué dibujo va con ese día, según los lugares que visitan. */
fun postalDe(d: Paseos.Dia): Postal {
    val n = (d.paseos.joinToString(" ") { it.nombre } + " " + d.titulo).lowercase()
    return when {
        "dunas" in n -> Postal.DUNAS
        "valpara" in n || "sebastiana" in n -> Postal.CERROS
        "rueda" in n -> Postal.RUEDA
        "botánico" in n -> Postal.JARDIN
        "playa" in n -> Postal.PLAYA
        "reloj" in n -> Postal.RELOJ
        else -> Postal.PLAYA
    }
}

private fun Dibujo.mar() { caja(0f, 0f, 360f, 210f, Color(0xFF9FDCE4)); caja(0f, 96f, 360f, 114f, Color(0xFF1B8EA3)) }
private fun Dibujo.arena() = f("M0 166q150 -34 360 -10v54H0z", Color(0xFFF6DCA6))
private fun Dibujo.casa(x: Float, y: Float, w: Float, h: Float, color: Color) {
    caja(x, y, w, h, color); s.drawRect(TINTA, androidx.compose.ui.geometry.Offset(x + w * .7f, y), androidx.compose.ui.geometry.Size(w * .3f, h), alpha = .16f)
    caja(x + w * .16f, y + 9, w * .2f, 11f, PAPEL); caja(x + w * .5f, y + 9, w * .2f, 11f, PAPEL)
}
private val VERDE_COPA = Color(0xFF397341)

/** Medidas: 360 × 210. */
fun Dibujo.postal(p: Postal) = when (p) {
    Postal.RELOJ -> { mar(); arena(); c(190f, 142f, 56f, VERDE_COPA)
        for (i in 0..11) { val a = i * Math.PI / 6; c((190 + 44 * Math.sin(a)).toFloat(), (142 - 44 * Math.cos(a)).toFloat(), 7f, if (i % 3 != 0) SOL else CORAL) }
        l("M190 142V110M190 142l22 12", PAPEL, 6f, true) }
    Postal.PLAYA -> { mar(); arena(); c(70f, 50f, 24f, Color(0xFFFFF3C9)); palmera(300f, 182f, 1.5f)
        en(130f, 176f) { l("M0 0V-62", TINTA, 4f); f("M-52 -52Q0 -104 52 -52z", CORAL); f("M-18 -52Q0 -104 18 -52z", PAPEL) }
        f("M150 180h58l10 7h-78z", SOL) }
    Postal.CERROS -> { mar(); f("M0 210V120Q120 30 360 66v144z", Color(0xFFB98A5C))
        val menta = Color(0xFF8FC7B4); val durazno = Color(0xFFF2997A)
        listOf(listOf(20, 136, 46) to CORAL, listOf(74, 110, 42) to SOL, listOf(126, 86, 48) to Color(0xFF1B8EA3), listOf(184, 70, 44) to durazno, listOf(238, 66, 50) to menta,
            listOf(298, 70, 46) to SOL, listOf(52, 160, 50) to menta, listOf(112, 140, 46) to durazno, listOf(168, 122, 52) to CORAL, listOf(230, 118, 46) to Color(0xFFFFF3C9), listOf(286, 124, 54) to Color(0xFF7E6BB0))
            .forEach { (a, k) -> casa(a[0].toFloat(), a[1].toFloat(), a[2].toFloat(), 62f, k) } }
    Postal.DUNAS -> { caja(0f, 0f, 360f, 210f, Color(0xFF9FDCE4)); caja(0f, 84f, 360f, 60f, Color(0xFF1B8EA3)); c(292f, 44f, 25f, Color(0xFFFFF3C9))
        f("M0 210V130Q110 34 210 128q70 40 150 -14v96z", Color(0xFFF0C27C)); f("M116 80Q170 86 210 128q50 34 90 18 -80 40 -140 64H60Q150 150 116 80z", Color(0xFFDCA05C))
        en(108f, 78f) { c(0f, -22f, 5f, TINTA); l("M0 -17V-6l-5 8M0 -6l5 8M0 -14l8 4", TINTA, 3f) } }
    Postal.RUEDA -> { caja(0f, 0f, 360f, 210f, Color(0xFFEF9A7C)); caja(0f, 130f, 360f, 80f, Color(0xFF17677E)); l("M190 88l-44 92M190 88l44 92", TINTA, 7f)
        aro(190f, 88f, 72f, PAPEL, 5f)
        for (i in 0..9) { val a = i * Math.PI / 5; val x = (190 + 72 * Math.cos(a)).toFloat(); val y = (88 + 72 * Math.sin(a)).toFloat()
            s.drawLine(PAPEL, androidx.compose.ui.geometry.Offset(190f, 88f), androidx.compose.ui.geometry.Offset(x, y), 3f); c(x, y, 9f, if (i % 2 == 1) SOL else CORAL) }
        caja(0f, 178f, 360f, 32f, TINTA) }
    Postal.JARDIN -> { caja(0f, 0f, 360f, 210f, Color(0xFFCFE9C8)); alamo(50f, 170f, 120f); alamo(316f, 172f, 130f); f("M0 158q180 -30 360 0v52H0z", Color(0xFF6F9A4D))
        l("M176 170V96", Color(0xFF7B4A2D), 13f); c(150f, 86f, 38f, VERDE_COPA); c(206f, 84f, 40f, Color(0xFF4D8A4C)); c(178f, 56f, 38f, Color(0xFF5C9B58))
        f("M130 210q30 -34 60 -40t70 40z", Color(0xFFF6DCA6)) }
}
