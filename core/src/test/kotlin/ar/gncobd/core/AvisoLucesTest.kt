package ar.gncobd.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReglaLucesTest {
    @Test
    fun guardaYLee() {
        val r = ReglaLuces("211", 7, 0x80, 0x80)
        assertEquals("211:7:80:80", r.guardar())
        assertEquals(r, ReglaLuces.leer("211:7:80:80"))
        assertNull(ReglaLuces.leer("basura"))
        assertNull(ReglaLuces.leer(null))
    }

    @Test
    fun interpretaLosDatos() {
        val r = ReglaLuces("211", 7, 0x80, 0x80)
        assertEquals(true, r.prendidas(listOf(0, 0, 0, 0, 0, 0, 0, 0x81)))
        assertEquals(false, r.prendidas(listOf(0, 0, 0, 0, 0, 0, 0, 0x01)))
        assertNull(r.prendidas(listOf(0, 0)))
    }
}

class DetectorLucesTest {
    @Test
    fun avisaRecienDespuesDelTiempoYRepiteCadaMinuto() {
        val d = DetectorLuces(velocidadMinima = 80, segundos = 15)
        assertFalse(d.actualizar(0, 90, false))
        assertFalse(d.actualizar(10_000, 90, false))
        assertTrue(d.actualizar(15_000, 90, false))
        assertFalse(d.actualizar(20_000, 90, false))
        assertTrue(d.actualizar(75_000, 90, false))
    }

    @Test
    fun noAvisaConLucesOAbajoDeLaVelocidad() {
        val d = DetectorLuces(80, 15)
        for (t in 0L..60_000L step 5_000) {
            assertFalse(d.actualizar(t, 100, true))
            assertFalse(d.actualizar(t, 79, false))
        }
    }

    @Test
    fun bajarLaVelocidadOPrenderLasLucesReiniciaLaCuenta() {
        val d = DetectorLuces(80, 15)
        d.actualizar(0, 90, false)
        d.actualizar(10_000, 70, false)
        assertFalse(d.actualizar(20_000, 90, false))
        assertFalse(d.actualizar(30_000, 90, false))
        assertTrue(d.actualizar(35_000, 90, false))
    }

    @Test
    fun siNoSeLeeNoAvisa() {
        val d = DetectorLuces(80, 15)
        d.actualizar(0, 90, false)
        assertFalse(d.actualizar(20_000, 90, null))
        assertFalse(d.actualizar(25_000, null, false))
    }
}

class LectorLucesTest {
    private class Elm(private val respuesta: String) : TransporteElm {
        val enviados = mutableListOf<String>()
        override fun enviar(comando: String, timeoutMs: Long): String { enviados += comando; return "OK\r" }
        override fun monitorear(comando: String, duracionMs: Long): String { enviados += comando; return respuesta }
    }

    @Test
    fun leeElUltimoMensajeYRestablece() {
        val elm = Elm("211 00 00 00 00 00 00 00 00\r211 00 00 00 00 00 00 00 80\r")
        assertEquals(true, LectorLuces(elm, ReglaLuces("211", 7, 0x80, 0x80)).leer())
        assertTrue("ATCRA 211" in elm.enviados)
        assertEquals(listOf("ATAR", "ATCAF1", "ATH0"), elm.enviados.takeLast(3))
    }

    @Test
    fun sinMensajeDevuelveNull() {
        assertNull(LectorLuces(Elm("BUFFER FULL\r"), ReglaLuces("211", 7, 0x80, 0x80)).leer())
    }
}
