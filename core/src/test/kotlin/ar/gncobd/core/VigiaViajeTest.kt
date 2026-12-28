package ar.gncobd.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VigiaViajeTest {
    private fun vigia() = VigiaViaje(velocidadLuces = 80, segundosLuces = 60, temperaturaMaxima = 110)

    /** Lecturas cada 5 s desde [desde] durante [segundos], todas iguales. */
    private fun VigiaViaje.durante(
        desde: Long, segundos: Int, velocidad: Int?, rpm: Int? = 2500, temp: Int? = 90,
    ): List<AvisoViaje> = (0..segundos step 5).flatMap { actualizar(desde + it * 1_000L, velocidad, rpm, temp) }

    @Test
    fun avisaLasLucesUnaSolaVezPorViaje() {
        val v = vigia()
        assertEquals(emptyList(), v.durante(0, 55, 90))
        assertEquals(listOf<AvisoViaje>(AvisoViaje.Luces(90)), v.durante(60_000, 30, 90).distinct())
        // Desacelerar y volver a acelerar: no se repite.
        assertEquals(emptyList(), v.durante(100_000, 30, 40))
        assertEquals(emptyList(), v.durante(140_000, 120, 100))
    }

    @Test
    fun bajarAntesDeTiempoReiniciaLaCuenta() {
        val v = vigia()
        assertEquals(emptyList(), v.durante(0, 50, 90))
        v.actualizar(55_000, 60, 2000, 90)
        assertEquals(emptyList(), v.durante(60_000, 55, 90))
        assertEquals(1, v.durante(120_000, 10, 90).size)
    }

    @Test
    fun apagarYPrenderElMotorEsUnViajeNuevo() {
        val v = vigia()
        assertEquals(1, v.durante(0, 70, 90).size)
        // Parado con el motor en marcha (semáforo): sigue siendo el mismo viaje.
        v.durante(80_000, 60, 0, rpm = 800)
        assertEquals(0, v.durante(150_000, 70, 90).size)
        // Motor apagado (RPM 0) y prendido de nuevo.
        v.durante(230_000, 20, 0, rpm = 0)
        assertEquals(1, v.durante(260_000, 70, 90).size)
    }

    @Test
    fun unaSolaLecturaEnCeroNoCortaElViaje() {
        val v = vigia()
        assertEquals(1, v.durante(0, 70, 90).size)
        v.actualizar(75_000, null, null, null)
        assertEquals(0, v.durante(80_000, 70, 90).size)
    }

    @Test
    fun sinLecturasUnRatoEsUnViajeNuevo() {
        val v = vigia()
        assertEquals(1, v.durante(0, 70, 90).size)
        // El celular se desconectó del auto (sin lecturas) y volvió 10 minutos después.
        assertEquals(1, v.durante(670_000, 70, 90).size)
    }

    @Test
    fun temperaturaAvisaYRepiteMientrasSigaAlta() {
        val v = VigiaViaje(80, 60, 110, avisarLuces = false)
        assertEquals(emptyList(), v.durante(0, 30, 50, temp = 105))
        val a = v.durante(40_000, 60, 50, temp = 112)
        assertEquals(listOf<AvisoViaje>(AvisoViaje.Temperatura(112)), a)
        // A los 5 minutos, si sigue alta, repite.
        assertEquals(1, v.durante(110_000, 240, 50, temp = 111).size)
        // Baja 5 grados y vuelve a subir: avisa enseguida.
        v.actualizar(360_000, 50, 2000, 104)
        assertEquals(listOf<AvisoViaje>(AvisoViaje.Temperatura(110)), v.actualizar(365_000, 50, 2000, 110))
    }

    @Test
    fun lecturasQueFallanNoCuentan() {
        val v = vigia()
        assertTrue(v.durante(0, 60, null, temp = null).isEmpty())
    }

    @Test
    fun cinturonUnaVezPorViajeAlEmpezarAMoverse() {
        val v = VigiaViaje(80, 60, 110, avisarCinturon = true)
        assertEquals(emptyList(), v.actualizar(0, 0, 800, 80))
        assertEquals(emptyList(), v.actualizar(5_000, 6, 900, 80))
        assertEquals(listOf<AvisoViaje>(AvisoViaje.Cinturon), v.actualizar(10_000, 15, 1500, 80))
        assertEquals(emptyList(), v.actualizar(15_000, 30, 2000, 80))
        // Se apaga y se prende el motor: viaje nuevo, vuelve a recordar.
        v.actualizar(20_000, 0, 0, 80)
        v.actualizar(25_000, 0, 0, 80)
        v.actualizar(30_000, 0, 800, 80)
        assertEquals(listOf<AvisoViaje>(AvisoViaje.Cinturon), v.actualizar(35_000, 12, 1500, 80))
    }

    @Test
    fun cinturonApagadoNoAvisa() {
        val v = VigiaViaje(80, 60, 110)
        assertEquals(emptyList(), v.actualizar(0, 30, 2000, 80))
    }
}
