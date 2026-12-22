package ar.gncobd.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class ElmPrueba(private val stn: Boolean) : TransporteElm {
    val enviados = mutableListOf<String>()
    override fun enviar(comando: String, timeoutMs: Long): String {
        enviados += comando
        return when (comando) {
            "ATI" -> "ELM327 v1.5\r\r>"
            "ATRV" -> "12.4V\r\r>"
            "STI" -> if (stn) "STN1110 v4.0.1\r\r>" else "?\r\r>"
            "STDI" -> if (stn) "OBDLink MX\r\r>" else "?\r\r>"
            else -> if (comando.startsWith("ST") && !stn) "?\r\r>" else "OK\r\r>"
        }
    }

    override fun monitorear(comando: String, duracionMs: Long): String {
        enviados += comando
        return "286 80 00 00 00 00 00 00 00\r433 01 02\r"
    }
}

class PruebaAdaptadorTest {
    @Test
    fun elmComunNoPruebaLaRedDeCarroceria() {
        val elm = ElmPrueba(stn = false)
        val r = PruebaAdaptador(elm).probar()
        assertFalse(r.stn)
        assertNull(r.idsCarroceria)
        assertTrue("STP 53" !in elm.enviados)
        assertTrue(r.resumen().contains("no es un chip STN"))
        assertEquals("ELM327 v1.5", r.respuestas.first().second)
    }

    @Test
    fun stnEscuchaLaRedDeCarroceriaYVuelve() {
        val elm = ElmPrueba(stn = true)
        val r = PruebaAdaptador(elm).probar()
        assertTrue(r.stn)
        assertEquals(setOf("286", "433"), r.idsCarroceria)
        assertEquals(listOf("ATCAF1", "ATH0", "ATSP0"), elm.enviados.takeLast(3))
        assertTrue(r.resumen().contains("2 mensajes distintos"))
    }
}
