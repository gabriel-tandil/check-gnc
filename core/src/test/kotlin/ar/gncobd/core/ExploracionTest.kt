package ar.gncobd.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MonitorCanTest {
    @Test
    fun parseaTramasDe11Y29Bits() {
        val texto = "3B3 40 00 04 00 00 00 00 00\r" +
            "201 0A 1F\r" +
            "18 DA F1 10 03 41 0D 3C\r" +
            "BUFFER FULL\r>"
        assertEquals(
            listOf(
                Trama("3B3", listOf(0x40, 0, 4, 0, 0, 0, 0, 0)),
                Trama("201", listOf(0x0A, 0x1F)),
                Trama("18DAF110", listOf(0x03, 0x41, 0x0D, 0x3C)),
            ),
            MonitorCan.parsear(texto),
        )
    }
}

class AnalisisLucesTest {
    private fun cap(vararg t: Pair<String, List<Int>>) = Captura.de(t.map { Trama(it.first, it.second) })

    @Test
    fun encuentraElBitDeLasLuces() {
        // 3B3 byte 2 bit 2 = luces; 201 byte 0 es un contador que cambia siempre.
        val apagadas = listOf(
            cap("3B3" to listOf(0x40, 0, 0x00), "201" to listOf(1, 9)),
            cap("3B3" to listOf(0x40, 0, 0x00), "201" to listOf(2, 9)),
        )
        val encendidas = listOf(
            cap("3B3" to listOf(0x40, 0, 0x04), "201" to listOf(3, 9)),
            cap("3B3" to listOf(0x40, 0, 0x04), "201" to listOf(4, 9)),
        )
        val c = AnalisisLuces.candidatos(apagadas, encendidas)
        assertEquals(Candidato("3B3", 2, 0x04, 0x04, 2, 2, 2, 2), c.first())
        assertTrue(c.first().confiable)
        assertEquals(true, c.first().luzEncendida(listOf(0x40, 0, 0x05)))
        assertEquals(false, c.first().luzEncendida(listOf(0x40, 0, 0x01)))
    }

    @Test
    fun descartaContadores() {
        // Caso real de la EcoSport: el último byte de 211 es un contador. Con las luces
        // apagadas justo estaba en 20..4A y con las bajas en 95..C1: el bit 80 parecía
        // seguir a las luces.
        fun contador(desde: Int) = Captura.de((desde until desde + 40).map { Trama("211", listOf(0xFF, 0xFE, it and 0xFF)) })
        assertTrue(AnalisisLuces.candidatos(listOf(contador(0x20)), listOf(contador(0x95))).isEmpty())
    }

    @Test
    fun descartaBitsQueCambianSolosEnOtraGrabacion() {
        // 200 byte 1: 16 con apagadas y 17 con bajas, pero en una automática anduvo entre 14 y 17.
        val c = AnalisisLuces.candidatos(
            listOf(cap("200" to listOf(0x27, 0x16))),
            listOf(cap("200" to listOf(0x27, 0x17))),
            otras = listOf(cap("200" to listOf(0x27, 0x15), "200" to listOf(0x27, 0x17), "200" to listOf(0x27, 0x14))),
        )
        assertTrue(c.isEmpty())
    }

    @Test
    fun conUnaGrabacionPorCasoNoEsConfiable() {
        val c = AnalisisLuces.candidatos(listOf(cap("3B3" to listOf(0))), listOf(cap("3B3" to listOf(4))))
        assertEquals(1, c.size)
        assertFalse(c.first().confiable)
    }

    @Test
    fun descartaMedicionesDeDiagnostico() {
        // Caso real: 720/411A es una medición que oscila; un bit coincidió con las luces.
        fun d(v: Int) = cap("720/411A" to listOf(0x02, v))
        val c = AnalisisLuces.candidatos(listOf(d(0x6A), d(0x57), d(0x7E), d(0x6E)), listOf(d(0x7C), d(0x55)))
        assertTrue(c.isEmpty())
    }

    @Test
    fun grabacionesAlternadas() {
        assertFalse(AnalisisLuces.alternadas(listOf(false, false, true, true)))
        assertTrue(AnalisisLuces.alternadas(listOf(false, true, false, true)))
        assertTrue(AnalisisLuces.alternadas(listOf(false, false, true, true, false)))
        assertFalse(AnalisisLuces.alternadas(listOf(true)))
    }

    @Test
    fun ignoraIdsQueNoEstanEnTodas() {
        val c = AnalisisLuces.candidatos(
            listOf(cap("100" to listOf(0)), cap("100" to listOf(0), "300" to listOf(0))),
            listOf(cap("100" to listOf(0), "300" to listOf(1)), cap("100" to listOf(0))),
        )
        assertTrue(c.isEmpty())
    }
}

/** ELM simulado que responde al monitor según el filtro ATCRA activo. */
private class ElmCan(private val trafico: List<String>) : TransporteElm {
    val enviados = mutableListOf<String>()
    private var filtro: String? = null
    override fun enviar(comando: String, timeoutMs: Long): String {
        enviados += comando
        when {
            comando.startsWith("ATCRA ") -> filtro = comando.removePrefix("ATCRA ")
            comando == "ATAR" -> filtro = null
            comando == "010D" -> return "41 0D 3C \r\r"
            comando == "010C" -> return "41 0C 0F A0 \r\r"
        }
        return "OK\r\r"
    }

    override fun monitorear(comando: String, duracionMs: Long): String {
        enviados += comando
        return trafico.filter { f -> filtro == null || f.replace(" ", "").startsWith(filtro!!) }
            .joinToString("\r") + "\r"
    }
}

class ExploradorCanTest {
    @Test
    fun barreCadaIdYRestableceElAdaptador() {
        val elm = ElmCan(listOf("3B3 40 00 04", "201 0A 1F", "3B3 40 00 04", "18 DA F1 10 03 41"))
        val cap = ExploradorCan(elm).barrido()
        assertEquals(setOf("3B3", "201", "18DAF110"), cap.ids)
        assertEquals(listOf(0x40, 0, 4), cap.tramas["3B3"]!!.first())
        assertTrue("ATCRA 3B3" in elm.enviados)
        assertEquals(listOf("ATAR", "ATCAF1", "ATH0"), elm.enviados.takeLast(3))
    }

    @Test
    fun leeVelocidadYRpm() {
        val s = SesionElm(ElmCan(emptyList())) {}
        assertEquals(60, s.leerVelocidad())
        assertEquals(1000, s.leerRpm())
    }
}
