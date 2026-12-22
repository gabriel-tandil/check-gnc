package ar.gncobd.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** ELM simulado con un módulo de carrocería en 726 que conoce algunos datos. */
private class ElmDiag(private val datos: Map<Int, String>, private val entiendeRapido: Boolean = true) : TransporteElm {
    val enviados = mutableListOf<String>()
    var cabecera = "7DF"
    override fun enviar(comando: String, timeoutMs: Long): String {
        enviados += comando
        if (comando.startsWith("AT")) {
            if (comando.startsWith("ATSH ")) cabecera = comando.removePrefix("ATSH ")
            return "OK\r\r>"
        }
        var c = comando
        if (c.length % 2 == 1) {
            if (!entiendeRapido) return "?\r\r>"
            c = c.dropLast(1)
        }
        if (cabecera != "726") return "NO DATA\r\r>"
        if (c == "3E00") return "72E 02 7E 00\r\r>"
        val did = c.drop(2).toInt(16)
        val v = datos[did] ?: return "72E 03 7F 22 31 \r\r>"
        val bytes = "62 %02X %02X %s".format(did shr 8, did and 0xFF, v).split(' ')
        return if (bytes.size <= 7) {
            "72E %02X %s\r\r>".format(bytes.size, bytes.joinToString(" "))
        } else {
            "72E 10 %02X %s\r72E 21 %s\r\r>".format(bytes.size, bytes.take(6).joinToString(" "), bytes.drop(6).joinToString(" "))
        }
    }
}

class DiagnosticoTest {
    @Test
    fun siElModuloPideTiempoVuelveAPreguntarEsperandoMas() {
        val elm = object : TransporteElm {
            val enviados = mutableListOf<String>()
            override fun enviar(comando: String, timeoutMs: Long): String {
                enviados += comando
                return when {
                    comando.startsWith("AT") -> "OK\r\r>"
                    comando == "22D1001" -> "7D8 03 7F 22 78\r\r>"
                    comando == "22D100" -> "7D8 03 7F 22 78\r7D8 04 62 D1 00 01\r\r>"
                    else -> "NO DATA\r\r>"
                }
            }
        }
        val r = ConsultaDiag(elm).usar { leerDid("7D0", 0xD100, rapido = true) }
        assertEquals(RespuestaDiag.Datos(listOf(0x01)), r)
        assertEquals(listOf("22D1001", "ATST FF", "22D100", "ATST 19"), elm.enviados.filter { it.startsWith("22") || it.startsWith("ATST F") || it == "ATST 19" }.drop(1))
    }

    @Test
    fun armaMensajesDeVariasTramas() {
        val m = IsoTp.mensajes(
            listOf(
                Trama("72E", listOf(0x03, 0x7F, 0x22, 0x78)),
                Trama("72E", listOf(0x10, 0x09, 0x62, 0xF1, 0x90, 0x41, 0x42, 0x43)),
                Trama("72E", listOf(0x21, 0x44, 0x45, 0x46, 0x47, 0x00, 0x00, 0x00)),
            ),
        )
        assertEquals(listOf(listOf(0x7F, 0x22, 0x78), listOf(0x62, 0xF1, 0x90, 0x41, 0x42, 0x43, 0x44, 0x45, 0x46)), m)
    }

    @Test
    fun leeDatosYRespuestasNegativas() {
        val elm = ElmDiag(mapOf(0x4022 to "01 80", 0xF190 to "39 42 41 44 35 36 37"))
        ConsultaDiag(elm).usar {
            assertEquals(RespuestaDiag.Datos(listOf(0x01, 0x80)), leerDid("726", 0x4022))
            assertEquals(RespuestaDiag.Datos(listOf(0x39, 0x42, 0x41, 0x44, 0x35, 0x36, 0x37)), leerDid("726", 0xF190))
            assertEquals(RespuestaDiag.Negativa(0x31), leerDid("726", 0x4023))
            assertEquals(RespuestaDiag.Nada, leerDid("720", 0x4022))
        }
        // Deja el adaptador como estaba.
        assertEquals(listOf("ATAR", "ATSH 7DF", "ATST 32", "ATH0"), elm.enviados.takeLast(4))
    }

    @Test
    fun sondeaYBuscaDatos() {
        val elm = ElmDiag(mapOf(0x4005 to "00", 0x4022 to "01 80", 0xD123 to "7F"))
        ConsultaDiag(elm).usar {
            val vivos = sondear().filterValues { it }.keys.map { it.codigo }
            assertEquals(listOf("726"), vivos)
            assertEquals(listOf(0x4005, 0x4022), buscarDids("726", listOf(0x4000..0x40FF)))
            assertEquals(
                listOf(Trama("726/4022", listOf(0x01, 0x80)), Trama("726/D123", listOf(0x7F))),
                leerTodos(listOf("726/4022", "726/D123", "726/4444")),
            )
        }
    }

    @Test
    fun siElAdaptadorNoEntiendeElPedidoRapidoSigueSinEso() {
        val elm = ElmDiag(mapOf(0x4001 to "05"), entiendeRapido = false)
        val r = ConsultaDiag(elm).usar { buscarDids("726", listOf(0x4000..0x4002)) }
        assertEquals(listOf(0x4001), r)
        assertEquals(1, elm.enviados.count { it == "2240001" })
    }

    @Test
    fun lectorDeLucesPorDiagnostico() {
        val elm = ElmDiag(mapOf(0x4022 to "01 80"))
        assertEquals(true, LectorLuces(elm, ReglaLuces("726/4022", 1, 0x80, 0x80)).leer())
        assertEquals(false, LectorLuces(elm, ReglaLuces("726/4022", 0, 0x02, 0x02)).leer())
        assertEquals(ReglaLuces("726/4022", 1, 0x80, 0x80), ReglaLuces.leer("726/4022:1:80:80"))
    }
}

class DiagnosticoSinFiltroTest {
    /** Adaptador con el filtro roto: con ATCRA puesto en otro ID que no sea 7E8, no deja pasar nada. */
    private class ElmFiltroRoto : TransporteElm {
        var cabecera = "7DF"
        var filtro: String? = null
        override fun enviar(comando: String, timeoutMs: Long): String {
            when {
                comando.startsWith("ATSH ") -> cabecera = comando.removePrefix("ATSH ")
                comando == "ATCRA" -> filtro = null
                comando.startsWith("ATCRA ") -> filtro = comando.removePrefix("ATCRA ")
            }
            if (comando.startsWith("AT")) return "OK\r\r>"
            val resp = when (cabecera) {
                "7E0" -> "7E8"
                "720" -> "728"
                else -> return "NO DATA\r\r>"
            }
            if (filtro != null && filtro != "7E8") return "NO DATA\r\r>"
            return "$resp 03 7F 22 31\r\r>"
        }
    }

    @Test
    fun losQueNoContestanSePruebanSinFiltro() {
        val c = ConsultaDiag(ElmFiltroRoto())
        val r = c.usar { sondear() }
        assertEquals(setOf("7E0", "720"), r.filterValues { it }.keys.map { it.codigo }.toSet())
        assertEquals(setOf("720"), c.contestanSinFiltro)
        assertEquals(setOf("7E8", "728"), c.idsVistos.toSet())
    }

    @Test
    fun sinFiltroDesdeElPrincipioLeeElDato() {
        val r = ConsultaDiag(ElmFiltroRoto(), filtrar = false).usar { pedir("720", "22F190") }
        assertEquals(RespuestaDiag.Negativa(0x31), r)
    }
}
