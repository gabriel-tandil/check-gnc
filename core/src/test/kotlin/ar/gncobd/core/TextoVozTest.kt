package ar.gncobd.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextoVozTest {
    private val frases = FrasesVoz(
        fallaUna = "Atención. El auto tiene una falla que no es del GNC.",
        fallasVarias = "Atención. El auto tiene %1\$d fallas que no son del GNC.",
        codigo = "Código %1\$s: %2\$s",
        sinDescripcion = "sin descripción en la app",
        pendiente = ", todavía no prendió la luz del motor",
        noSeBorro = "No se borró nada.",
        repito = "Repito.",
        o = "o",
    )
    private val descripciones = mapOf("P0101" to "Sensor de flujo de aire (MAF): rango/rendimiento")

    @Test
    fun unaFallaConDescripcionSeRepite() {
        val t = TextoVoz.fallasDesconocidas(listOf("P0101"), frases, descripciones::get)
        val una = "Atención. El auto tiene una falla que no es del GNC. " +
            "Código P 0 1 0 1: Sensor de flujo de aire, rango o rendimiento. No se borró nada."
        assertEquals("$una Repito. $una", t)
    }

    @Test
    fun variasFallasYPendientes() {
        val t = TextoVoz.fallasDesconocidas(
            listOf("P0101", "P1234", "U0100"), frases, descripciones::get, pendientes = setOf("P1234"),
        )
        assertTrue(t.startsWith("Atención. El auto tiene 3 fallas que no son del GNC."))
        assertTrue("Código P 1 2 3 4: sin descripción en la app, todavía no prendió la luz del motor" in t)
        assertTrue("Repito" !in t)
    }

    @Test
    fun paraDecirEnOtroIdioma() {
        assertEquals("Mass air flow sensor, range or performance",
            TextoVoz.paraDecir("Mass air flow sensor (MAF): range/performance", "or"))
    }
}
