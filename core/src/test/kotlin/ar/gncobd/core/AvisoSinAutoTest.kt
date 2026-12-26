package ar.gncobd.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AvisoSinAutoTest {
    private val aviso = AvisoSinAuto(60_000)

    @Test
    fun `la radio que vuelve a los 20 segundos del arranque no se anota`() {
        aviso.cortado(0)
        assertFalse(aviso.lectura(500, true))
        assertFalse(aviso.lectura(18_000, true))
        aviso.terminado()
        assertFalse(aviso.lectura(120_000, true))
    }

    @Test
    fun `si la radio se apaga antes que el motor no se anota`() {
        aviso.cortado(0)
        assertFalse(aviso.lectura(30_000, true))
        assertFalse(aviso.lectura(65_000, false))
        assertFalse(aviso.lectura(70_000, null))
    }

    @Test
    fun `un corte de verdad se anota una vez por viaje`() {
        aviso.cortado(0)
        assertFalse(aviso.lectura(59_000, true))
        assertTrue(aviso.lectura(60_000, true))
        assertFalse(aviso.lectura(65_000, true))
        aviso.terminado()
        aviso.cortado(200_000)
        assertFalse(aviso.lectura(300_000, true))
        aviso.viajeNuevo()
        assertTrue(aviso.lectura(305_000, true))
    }

    @Test
    fun `otro corte vuelve a esperar desde cero`() {
        aviso.cortado(0)
        aviso.terminado()
        aviso.cortado(50_000)
        assertFalse(aviso.lectura(70_000, true))
        assertTrue(aviso.lectura(110_000, true))
    }

    @Test
    fun `al volver a arrancar se espera de nuevo`() {
        aviso.cortado(0)
        assertFalse(aviso.lectura(90_000, false))
        assertFalse(aviso.lectura(95_000, true))
        assertTrue(aviso.lectura(150_000, true))
    }
}
