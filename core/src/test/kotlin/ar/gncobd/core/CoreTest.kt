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
    fun usaElProtocoloConocido() {
        val falso = elm()
        SesionElm(falso) {}.inicializar(protocoloConocido = 6)
        assertTrue("ATSP6" in falso.enviados)
        assertTrue("ATSP0" !in falso.enviados)
    }

    @Test
    fun protocoloConocidoQueNoAnda() {
        val falso = elm("0100" to listOf("NO DATA\r\r", "SEARCHING...\r41 00 BE 3F A8 13 \r\r"))
        val s = SesionElm(falso) {}
        s.inicializar(protocoloConocido = 3)
        assertEquals(listOf("ATSP3", "0100", "ATSP0", "0100"), falso.enviados.filter { it.startsWith("ATSP") || it == "0100" })
        assertEquals(6, s.protocolo)
    }

    @Test
    fun noDataSueltoSeVuelveAPreguntar() {
        val falso = elm("07" to listOf("NO DATA\r\r", "47 01 01 71 \r\r"))
        val s = SesionElm(falso) {}
        s.inicializar()
        assertEquals(listOf("P0171"), s.leerPendientes())
    }

    @Test
    fun protocoloConocidoQueElClonNoEntiende() {
        val falso = elm("ATSP6" to listOf("?\r\r"))
        SesionElm(falso) {}.inicializar(protocoloConocido = 6)
        assertTrue("ATSP0" in falso.enviados)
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

class InfoAutoTest {
    @Test
    fun elRegistroNoGuardaElVinCompleto() {
        val r = "014\r0: 49 02 01 38 41 46\r1: 42 5A 5A 46 48 43 42\r2: 4A 31 32 33 34 35 36\r\r"
        val lineas = mutableListOf<String>()
        TransporteRegistrado(elm("0902" to listOf(r)), { 0L }) { lineas += it }.enviar("0902", 1_000)
        assertTrue(lineas.single().contains("8AFBZZFHCBJ…"))
        assertFalse(lineas.single().contains("123456"))
        assertFalse(lineas.single().contains("34 35 36"))
    }

    @Test
    fun vinEnCanDeVariosCuadros() {
        val r = "014\r0: 49 02 01 38 41 46\r1: 42 5A 5A 46 48 43 42\r2: 4A 31 32 33 34 35 36\r\r"
        assertEquals("8AFBZZFHCBJ123456", Vin.deRespuesta(r))
        assertEquals("8AFBZZFHCBJ", Vin.parcial("8AFBZZFHCBJ123456"))
    }

    @Test
    fun vinEnProtocoloViejoConRelleno() {
        val r = "49 02 01 00 00 00 39\r49 02 02 42 57 5A 5A\r49 02 03 5A 33 37 37\r" +
            "49 02 04 39 54 30 30\r49 02 05 34 35 36 37\r\r"
        assertEquals("9BWZZZ3779T004567", Vin.deRespuesta(r))
    }

    @Test
    fun vinQueNoContesta() {
        assertEquals(null, Vin.deRespuesta("NO DATA\r\r"))
    }

    @Test
    fun anioDelVin() {
        assertEquals(2012, Vin.anio("8AFBZZFHCCJ", 2026))
        assertEquals(2009, Vin.anio("9BWZZZ3779T", 2026))
        assertEquals(2027, Vin.anio("XXXXXXXXXVX", 2026))
        assertEquals(1997, Vin.anio("XXXXXXXXXVX", 2025))
        assertEquals(null, Vin.anio("XXXXXXXXXUX", 2026))
    }

    @Test
    fun pidsDeLaRespuesta0100() {
        val pids = pidsSoportados("41 00 BE 3F A8 13\r\r")
        assertTrue(0x05 in pids)
        assertTrue(0x0C in pids)
        assertTrue(0x0D in pids)
        assertFalse(0x02 in pids)
        assertTrue(0x20 in pids)
    }

    @Test
    fun leeLaInfoSinCortarseSiAlgoNoContesta() {
        val falso = elm(
            "ATI" to listOf("ELM327 v2.1\r\r"),
            "AT@1" to listOf("?\r\r"),
            "ATRV" to listOf("12.4V\r\r"),
            "ATDP" to listOf("AUTO, ISO 15765-4 (CAN 11/500)\r\r"),
            "0902" to listOf("NO DATA\r\r"),
            "090A" to listOf("014\r0: 49 0A 01 45 43 4D\r1: 00 2D 45 6E 67 69 6E\r2: 65 43 6F 6E 74 72 6F\r\r"),
        )
        val s = SesionElm(falso) {}
        s.inicializar()
        val i = s.leerInfo()
        assertEquals("ELM327 v2.1", i.version)
        assertEquals(null, i.descripcion)
        assertEquals("12.4V", i.voltaje)
        assertEquals("AUTO, ISO 15765-4 (CAN 11/500)", i.protocolo)
        assertEquals(null, i.vinParcial)
        assertEquals("ECM-EngineContro", i.computadora)
        assertTrue(0x0C in i.pidsSoportados)
    }
}

class RevisionIncompletaTest {
    private fun sesion(vararg pares: Pair<String, List<String>>) = SesionElm(elm(*pares)) {}.also { it.inicializar() }

    @Test
    fun sinRespuestaNoEsSinFallas() {
        // Recién arrancado el auto no contesta los pendientes; en la revisión siguiente sí.
        val s = sesion(
            "03" to listOf("43 00 \r\r"),
            "07" to listOf("NO DATA\r\r", "NO DATA\r\r", "47 01 01 71 \r\r", "47 00 \r\r"),
            "04" to listOf("44 \r\r"),
        )
        val primera = s.revisar(setOf("P0171"))
        assertEquals(Decision.SinFallas, primera.decision)
        assertTrue(primera.incompleta)
        val segunda = s.revisar(setOf("P0171"))
        assertFalse(segunda.incompleta)
        assertTrue(segunda.borrado)
    }

    @Test
    fun unNoDataSueltoNoLaHaceIncompleta() {
        val s = sesion("03" to listOf("43 00 \r\r"), "07" to listOf("NO DATA\r\r", "47 00 \r\r"))
        assertFalse(s.revisar(setOf("P0171")).incompleta)
    }
}

class MezclaTest {
    @Test
    fun porcentajes() {
        assertEquals(0.0, AjusteMezcla.porcentaje(0x80))
        assertEquals(25.0, AjusteMezcla.porcentaje(0xA0))
        assertEquals(-100.0, AjusteMezcla.porcentaje(0x00))
    }

    @Test
    fun seLeeAntesDeBorrar() {
        val falso = elm(
            "03" to listOf("43 01 01 71 \r\r"),
            "0106" to listOf("41 06 88 \r\r"),
            "0107" to listOf("41 07 9C \r\r"),
        )
        val s = SesionElm(falso) {}
        s.inicializar()
        var leido: AjusteMezcla? = null
        s.revisar(setOf("P0171"), antesDeBorrar = { leido = s.leerAjusteMezcla() })
        assertEquals(6.25, leido?.corto)
        assertEquals(21.875, leido?.largo)
        assertTrue(falso.enviados.indexOf("0107") < falso.enviados.indexOf("04"))
    }

    @Test
    fun lazoCerrado() {
        fun cerrado(r: String) = SesionElm(elm("0103" to listOf(r))) {}.enLazoCerrado()
        assertTrue(cerrado("41 03 02 00 \r\r"))
        assertTrue(cerrado("41 03 10 00 \r\r"))
        assertFalse(cerrado("41 03 01 00 \r\r")) // Motor frío.
        assertFalse(cerrado("41 03 04 00 \r\r")) // Desaceleración o a fondo.
        assertFalse(cerrado("NO DATA\r\r"))
    }

    @Test
    fun promedioEnMarcha() {
        val p = PromedioMezcla(maximo = 2)
        assertEquals(null, p.promedio())
        p.agregar(AjusteMezcla(null, null))
        assertEquals(null, p.promedio())
        p.agregar(AjusteMezcla(90.0, 90.0)) // Queda afuera: solo cuentan las últimas 2.
        p.agregar(AjusteMezcla(10.0, 60.0))
        p.agregar(AjusteMezcla(20.0, null))
        assertEquals(AjusteMezcla(15.0, 60.0), p.promedio())
        val otro = PromedioMezcla(maximo = 2)
        otro.deTexto(p.aTexto())
        assertEquals(p.promedio(), otro.promedio())
        otro.deTexto("")
        assertEquals(null, otro.promedio())
        otro.deTexto("basura;1.0,2.0")
        assertEquals(AjusteMezcla(1.0, 2.0), otro.promedio())
    }

    @Test
    fun seAnotaMasSeguidoSiCambia() {
        val f = FiltroMezcla()
        val m = AjusteMezcla(10.0, 70.0)
        assertTrue(f.anotar(0, m, true, 90)) // La primera.
        assertFalse(f.anotar(30_000, m, true, 91))
        assertFalse(f.anotar(60_000, AjusteMezcla(19.0, 72.0), true, 90))
        assertFalse(f.anotar(90_000, AjusteMezcla(null, null), true, null)) // Sin dato no es un cambio.
        assertTrue(f.anotar(120_000, AjusteMezcla(-30.0, 70.0), true, 90)) // Corto.
        assertTrue(f.anotar(150_000, AjusteMezcla(-30.0, 74.0), true, 90)) // Largo.
        assertTrue(f.anotar(180_000, AjusteMezcla(-30.0, 74.0), true, 93)) // Temperatura.
        assertTrue(f.anotar(210_000, AjusteMezcla(-30.0, 74.0), false, 93)) // Dejó de regular.
        assertFalse(f.anotar(240_000, AjusteMezcla(-30.0, 74.0), false, 93))
        assertTrue(f.anotar(510_000, AjusteMezcla(-30.0, 74.0), false, 93)) // 5 minutos sin cambios.
        f.reiniciar()
        assertTrue(f.anotar(511_000, AjusteMezcla(-30.0, 74.0), false, 93))
    }

    @Test
    fun cargaYAdmision() {
        val s = SesionElm(elm("0104" to listOf("41 04 80 \r\r"), "010B" to listOf("41 0B 3C \r\r"), "010F" to listOf("41 0F 41 \r\r"))) {}
        assertEquals(50, s.leerCarga())
        assertEquals(60, s.leerPresionAdmision())
        assertEquals(25, s.leerTemperaturaAdmision())
    }

    @Test
    fun cuadroCongelado() {
        val s = SesionElm(
            elm(
                "020200" to listOf("42 02 00 01 71 \r\r"),
                "020C00" to listOf("42 0C 00 20 D0 \r\r"),
                "020D00" to listOf("42 0D 00 58 \r\r"),
                "020400" to listOf("42 04 00 80 \r\r"),
                "020500" to listOf("42 05 00 88 \r\r"),
                "020B00" to listOf("NO DATA\r\r"),
                "020600" to listOf("42 06 00 A0 \r\r"),
                "020700" to listOf("42 07 00 E6 \r\r"),
            ),
        ) {}
        assertEquals(
            CuadroCongelado("P0171", 2100, 88, 50, 96, null, AjusteMezcla(25.0, 79.6875)),
            s.leerCuadroCongelado(),
        )
        // Sin cuadro guardado: el código es 0000, o no contesta. No pide nada más.
        for (r in listOf("42 02 00 00 00 \r\r", "NO DATA\r\r")) {
            val falso = elm("020200" to listOf(r))
            assertEquals(null, SesionElm(falso) {}.leerCuadroCongelado())
            assertEquals(listOf("020200"), falso.enviados)
        }
    }

    @Test
    fun resumenDelViaje() {
        val r = ResumenViaje()
        r.mezcla(AjusteMezcla(99.0, 99.0)) // Fuera de un viaje no cuenta.
        assertEquals(null, r.terminar())
        r.lectura(0, 80)
        r.mezcla(AjusteMezcla(10.0, 60.0))
        r.lectura(60_000, 99)
        r.mezcla(AjusteMezcla(-20.0, null))
        r.lectura(10 * 60_000, null)
        val d = r.terminar()
        assertEquals(ResumenViaje.Datos(0, 600_000, 99, AjusteMezcla(-5.0, 60.0), AjusteMezcla(10.0, 60.0)), d)
        assertEquals(10, d?.minutos)
        assertEquals(null, r.terminar())
        r.lectura(0, 80)
        r.lectura(60_000, 80) // Muy corto.
        assertEquals(null, r.terminar())
        r.lectura(0, null)
        r.lectura(300_000, null)
        assertEquals(ResumenViaje.Datos(0, 300_000, null, null, null), r.terminar())
    }

    @Test
    fun frecuencia() {
        val dia = 24 * 3_600_000L
        val ahora = 30 * dia
        val tres = listOf(ahora - 1 * dia, ahora - 2 * dia, ahora - 3 * dia)
        assertFalse(FrecuenciaBorrados.debeAvisar(tres, ahora, 0))
        val cuatro = tres + (ahora - 6 * dia)
        assertTrue(FrecuenciaBorrados.debeAvisar(cuatro, ahora, 0))
        // Uno de hace más de 7 días no cuenta.
        assertFalse(FrecuenciaBorrados.debeAvisar(tres + (ahora - 8 * dia), ahora, 0))
        // Ya se avisó hace 2 días: no se repite hasta la semana.
        assertFalse(FrecuenciaBorrados.debeAvisar(cuatro, ahora, ahora - 2 * dia))
    }
}
