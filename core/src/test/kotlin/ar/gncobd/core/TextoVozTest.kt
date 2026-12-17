package ar.gncobd.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextoVozTest {
    @Test
    fun unaFallaConDescripcionSeRepite() {
        val t = TextoVoz.fallasDesconocidas(listOf("P0101"))
        val una = "Atención. El auto tiene una falla que no es del GNC. " +
            "Código P 0 1 0 1: Sensor de flujo de aire, rango o rendimiento. No se borró nada."
        assertEquals("$una Repito. $una", t)
    }

    @Test
    fun variasFallasYPendientes() {
        val t = TextoVoz.fallasDesconocidas(listOf("P0101", "P1234", "U0100"), pendientes = setOf("P1234"))
        assertTrue(t.startsWith("Atención. El auto tiene 3 fallas que no son del GNC."))
        assertTrue("Código P 1 2 3 4: sin descripción en la app, todavía no prendió la luz del motor" in t)
        assertTrue("Repito" !in t)
    }
}
