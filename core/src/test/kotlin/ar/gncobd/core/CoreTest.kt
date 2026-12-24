package ar.gncobd.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DtcTest {
    @Test
    fun decodificaLosCuatroSistemas() {
        assertEquals("P0171", Dtc.decodificar(0x01, 0x71))
        assertEquals("P0420", Dtc.decodificar(0x04, 0x20))
        assertEquals("P1000", Dtc.decodificar(0x10, 0x00))
        assertEquals("C0035", Dtc.decodificar(0x40, 0x35))
        assertEquals("B1A2F", Dtc.decodificar(0x9A, 0x2F))
        assertEquals("U0100", Dtc.decodificar(0xC1, 0x00))
        assertEquals(null, Dtc.decodificar(0, 0))
    }

    @Test
    fun normaliza() {
        assertEquals("P0171", Dtc.normalizar(" p0171 "))
        assertEquals("P0A0F", Dtc.normalizar("p0a0f"))
        assertEquals(null, Dtc.normalizar("P01"))
        assertEquals(null, Dtc.normalizar("X0171"))
    }
}

class RespuestaObdTest {
    @Test
    fun canUnaLineaConEspacios() {
        assertEquals(listOf("P0171", "P0174"), RespuestaObd.codigos("43 02 01 71 01 74 \r\r>", 0x43, true))
    }

    @Test
    fun canSinEspaciosYConSearching() {
        assertEquals(listOf("P0300"), RespuestaObd.codigos("SEARCHING...\r430103 00\r\r>", 0x43, true))
    }

    @Test
    fun canSinCodigos() {
        assertEquals(emptyList(), RespuestaObd.codigos("43 00 \r\r>", 0x43, true))
        assertEquals(emptyList(), RespuestaObd.codigos("NO DATA\r\r>", 0x43, true))
    }

    @Test
    fun canVariosCuadros() {
        val r = "00A\r0: 43 04 01 71 01\r1: 74 03 00 04 20 00 00\r\r>"
        assertEquals(listOf("P0171", "P0174", "P0300", "P0420"), RespuestaObd.codigos(r, 0x43, true))
    }

    @Test
    fun canVariasEcuSinRepetir() {
        val r = "43 01 01 71\r43 02 07 00 01 71\r>"
        assertEquals(listOf("P0171", "P0700"), RespuestaObd.codigos(r, 0x43, true))
    }

    @Test
    fun protocolosViejosSinCantidad() {
        val r = "43 01 71 04 20 00 00\r43 03 00 00 00 00 00\r>"
        assertEquals(listOf("P0171", "P0420", "P0300"), RespuestaObd.codigos(r, 0x43, false))
        // Sin saber el protocolo se deduce por el largo del mensaje.
        assertEquals(listOf("P0171", "P0420", "P0300"), RespuestaObd.codigos(r, 0x43))
        assertEquals(listOf("P0171"), RespuestaObd.codigos("43 01 01 71", 0x43))
    }

    @Test
    fun pendientesUsanOtroByte() {
        val r = "47 01 01 71\r>"
        assertEquals(listOf("P0171"), RespuestaObd.codigos(r, 0x47, true))
        assertEquals(emptyList(), RespuestaObd.codigos(r, 0x43, true))
    }

    @Test
    fun erroresDelBus() {
        assertFailsWith<ObdException> { RespuestaObd.codigos("UNABLE TO CONNECT\r>", 0x43) }
        assertFailsWith<ObdException> { RespuestaObd.codigos("CAN ERROR\r>", 0x43) }
        assertFailsWith<ObdException> { RespuestaObd.codigos("?\r>", 0x43) }
    }

    @Test
    fun borradoPositivo() {
        assertTrue(RespuestaObd.esPositiva("44 \r\r>", 0x44))
        assertFalse(RespuestaObd.esPositiva("7F 04 22\r>", 0x44))
    }
}

class PoliticaTest {
    private val conocidos = setOf("P0171", "P0174")

    @Test
    fun sinFallas() = assertEquals(Decision.SinFallas, Politica.decidir(emptyList(), conocidos))

    @Test
    fun soloConocidasSeBorran() {
        assertEquals(Decision.BorrarConocidas(listOf("P0171")), Politica.decidir(listOf("P0171"), conocidos))
    }

    @Test
    fun unaDesconocidaFrenaElBorrado() {
        val d = Politica.decidir(listOf("P0171", "P0420"), conocidos)
        assertEquals(Decision.HayDesconocidas(listOf("P0420"), listOf("P0171")), d)
    }

    @Test
    fun pendientesConocidosSeBorran() {
        assertEquals(Decision.BorrarConocidas(listOf("P0171")), Politica.decidir(emptyList(), listOf("P0171"), conocidos))
        assertEquals(
            Decision.BorrarConocidas(listOf("P0171", "P0174")),
            Politica.decidir(listOf("P0171"), listOf("P0171", "P0174"), conocidos),
        )
    }

    @Test
    fun pendienteDesconocidoFrenaElBorrado() {
        val d = Politica.decidir(listOf("P0171"), listOf("P0420"), conocidos)
        assertEquals(Decision.HayDesconocidas(listOf("P0420"), listOf("P0171"), listOf("P0420")), d)
    }

    @Test
    fun sinConocidosTodoEsDesconocido() {
        assertIs<Decision.HayDesconocidas>(Politica.decidir(listOf("P0171"), emptySet()))
    }
}

/** ELM327 simulado: responde según una tabla y registra los comandos. */
private class ElmFalso(private val respuestas: MutableMap<String, ArrayDeque<String>>) : TransporteElm {
    val enviados = mutableListOf<String>()
    override fun enviar(comando: String, timeoutMs: Long): String {
        enviados += comando
        val cola = respuestas[comando] ?: return "OK\r\r"
        return if (cola.size > 1) cola.removeFirst() else cola.first()
    }
}

private fun elm(vararg pares: Pair<String, List<String>>) =
    ElmFalso(
        (mapOf(
            "ATZ" to listOf("\r\rELM327 v1.5\r\r"),
            "0100" to listOf("SEARCHING...\r41 00 BE 3F A8 13 \r\r"),
            "ATDPN" to listOf("A6\r\r"),
            "07" to listOf("47 00 \r\r"),
        ) + pares).mapValues { ArrayDeque(it.value) }.toMutableMap(),
    )

class SesionElmTest {
    @Test
    fun inicializaYDetectaCan() {
        val falso = elm()
        val s = SesionElm(falso) {}
        s.inicializar()
        assertEquals(6, s.protocolo)
        assertEquals("ELM327 v1.5", s.version)
        assertEquals("ATZ", falso.enviados.first())
    }

    @Test
    fun contactoApagado() {
        val falso = elm("0100" to listOf("SEARCHING...\rUNABLE TO CONNECT\r\r"))
        assertFailsWith<ObdException> { SesionElm(falso) {}.inicializar() }
    }

    @Test
    fun borraCuandoSoloEstaLaDelGnc() {
        val falso = elm("03" to listOf("43 01 01 71 \r\r", "43 00 \r\r"), "04" to listOf("44 \r\r"))
        val s = SesionElm(falso) {}
        s.inicializar()
        val r = s.revisar(setOf("P0171"))
        assertTrue(r.borrado)
        assertEquals(listOf("P0171"), r.confirmados)
        assertEquals(emptyList(), r.despuesDeBorrar)
        assertTrue("04" in falso.enviados)
    }

    @Test
    fun noBorraSiHayOtraFalla() {
        val falso = elm("03" to listOf("43 02 01 71 04 20 \r\r"))
        val s = SesionElm(falso) {}
        s.inicializar()
        val r = s.revisar(setOf("P0171"))
        assertFalse(r.borrado)
        assertEquals(Decision.HayDesconocidas(listOf("P0420"), listOf("P0171")), r.decision)
        assertFalse("04" in falso.enviados)
    }

    @Test
    fun noBorraSiNoHayFallas() {
        val falso = elm("03" to listOf("43 00 \r\r"))
        val s = SesionElm(falso) {}
        s.inicializar()
        assertEquals(Decision.SinFallas, s.revisar(setOf("P0171")).decision)
        assertFalse("04" in falso.enviados)
    }

    @Test
    fun borraCuandoSoloHayPendienteDelGnc() {
        val falso = elm("03" to listOf("43 00 \r\r"), "07" to listOf("47 01 01 71 \r\r", "47 00 \r\r"), "04" to listOf("44 \r\r"))
        val s = SesionElm(falso) {}
        s.inicializar()
        val r = s.revisar(setOf("P0171"))
        assertTrue(r.borrado)
        assertEquals(listOf("P0171"), r.pendientes)
        assertEquals(emptyList(), r.pendientesDespues)
    }

    @Test
    fun postergaElPendienteDelGncFueraDelInicioDelViaje() {
        val falso = elm("03" to listOf("43 00 \r\r"), "07" to listOf("47 01 01 71 \r\r"))
        val s = SesionElm(falso) {}
        s.inicializar()
        val r = s.revisar(setOf("P0171"), borrarPendientes = false)
        assertTrue(r.postergado)
        assertFalse(r.borrado)
        assertFalse("04" in falso.enviados)
    }

    @Test
    fun conLuzPrendidaBorraAunqueNoSeaElInicioDelViaje() {
        val falso = elm("03" to listOf("43 01 01 71 \r\r", "43 00 \r\r"), "07" to listOf("47 01 01 71 \r\r", "47 00 \r\r"), "04" to listOf("44 \r\r"))
        val s = SesionElm(falso) {}
        s.inicializar()
        val r = s.revisar(setOf("P0171"), borrarPendientes = false)
        assertTrue(r.borrado)
        assertFalse(r.postergado)
    }

    @Test
    fun noBorraSiHayPendienteDesconocido() {
        val falso = elm("03" to listOf("43 01 01 71 \r\r"), "07" to listOf("47 01 04 20 \r\r"))
        val s = SesionElm(falso) {}
        s.inicializar()
        val r = s.revisar(setOf("P0171"))
        assertFalse(r.borrado)
        assertFalse("04" in falso.enviados)
    }

    @Test
    fun registraComandosYErrores() {
        val lineas = mutableListOf<String>()
        var t = 0L
        val falso = elm("03" to listOf("43 01 01 71 \r\r"))
        val reg = TransporteRegistrado(falso, { t += 5; t }) { lineas += it }
        reg.enviar("03", 1000)
        assertEquals("> 03  < 43 01 01 71  (5 ms)", lineas.single())
        val roto = TransporteRegistrado(object : TransporteElm {
            override fun enviar(comando: String, timeoutMs: Long): String = throw java.io.IOException("sin respuesta")
        }, { 0L }) { lineas += it }
        assertFailsWith<java.io.IOException> { roto.enviar("ATZ", 1000) }
        assertEquals("> ATZ  ✗ IOException: sin respuesta  (0 ms)", lineas.last())
    }

    @Test
    fun pendientesQueFallanNoCortanLaRevision() {
        val falso = elm("03" to listOf("43 00 \r\r"), "07" to listOf("?\r\r"))
        val s = SesionElm(falso) {}
        s.inicializar()
        assertEquals(emptyList(), s.revisar(emptySet()).pendientes)
    }
}
