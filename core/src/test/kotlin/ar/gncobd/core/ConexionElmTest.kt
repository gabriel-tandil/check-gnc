package ar.gncobd.core

import java.io.Closeable
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ConexionElmTest {
    /** Transporte que contesta lo que se le diga, o tira el error. */
    private class Respuesta(val responder: (String) -> String) : TransporteElm {
        val enviados = mutableListOf<String>()
        override fun enviar(comando: String, timeoutMs: Long): String {
            enviados += comando
            return responder(comando)
        }
    }

    /** Una conexión de mentira que anota si se cerró. */
    private class Enchufe(val nombre: String) : Closeable {
        var cerrado = false
        override fun close() {
            cerrado = true
        }
    }

    @Test
    fun respondeConCualquierCosaAlAti() {
        val t = Respuesta { "ELM327 v1.5\r\r" }
        assertTrue(ConexionElm.responde(t))
        assertEquals(listOf("ATI"), t.enviados, "pregunta con ATI, que no cambia nada en el adaptador")
        // Un clon que contesta "?" (como al "AT" solo) también está vivo: contestó.
        assertTrue(ConexionElm.responde(Respuesta { "?\r" }))
        assertTrue(ConexionElm.responde(Respuesta { "" }))
    }

    @Test
    fun noRespondeSiTiraError() {
        assertFalse(ConexionElm.responde(Respuesta { throw IOException("El adaptador no respondió a ATI") }))
        assertFalse(ConexionElm.responde(Respuesta { throw IOException("El adaptador cerró la conexión") }))
        assertFalse(ConexionElm.responde(Respuesta { throw IllegalStateException("socket cerrado") }))
    }

    @Test
    fun conectaYPreparaALaPrimera() {
        val notas = mutableListOf<String>()
        var esperas = 0
        val e = Enchufe("1")
        val r = ConexionElm.abrir(
            intentos = 3, reintentarSiNoConecta = { true },
            conectar = { e }, preparar = { "listo ${it.nombre}" },
            esperar = { esperas++ }, anotar = { notas += it },
        )
        assertEquals("listo 1", r)
        assertFalse(e.cerrado, "la conexión preparada queda abierta")
        assertEquals(0, esperas)
        assertEquals(emptyList(), notas)
    }

    @Test
    fun siConectaPeroNoContestaCierraPruebaOtraFormaYReintenta() {
        val enchufes = mutableListOf<Enchufe>()
        var otraForma = 0
        var esperas = 0
        val notas = mutableListOf<String>()
        val r = ConexionElm.abrir(
            intentos = 3, reintentarSiNoConecta = { false },  // conecta: reintenta aunque el auto no esté conectado
            conectar = { Enchufe("${enchufes.size + 1}").also { enchufes += it } },
            preparar = { if (it.nombre == "3") "listo" else throw IOException("El adaptador no respondió a ATZ") },
            probarOtraForma = { otraForma++ }, esperar = { esperas++ }, anotar = { notas += it },
        )
        assertEquals("listo", r)
        assertEquals(listOf(true, true, false), enchufes.map { it.cerrado }, "cierra las que no contestaron")
        assertEquals(2, otraForma)
        assertEquals(2, esperas, "espera antes de cada reintento")
        assertEquals(listOf("Reintento de conexión 2 de 3", "Reintento de conexión 3 de 3"), notas)
    }

    @Test
    fun siNuncaContestaTiraElUltimoError() {
        val enchufes = mutableListOf<Enchufe>()
        val e = assertFailsWith<IOException> {
            ConexionElm.abrir(
                intentos = 3, reintentarSiNoConecta = { true },
                conectar = { Enchufe("x").also { enchufes += it } },
                preparar = { throw IOException("El adaptador no respondió a ATZ (llegó: ${enchufes.size})") },
            )
        }
        assertEquals("El adaptador no respondió a ATZ (llegó: 3)", e.message)
        assertEquals(3, enchufes.size)
        assertTrue(enchufes.all { it.cerrado })
        assertEquals("El adaptador no contesta: se conecta por Bluetooth pero no responde", ConexionElm.mensajeError(e))
    }

    @Test
    fun sinElAutoConectadoNoReintentaSiNoConecta() {
        var intentos = 0
        var esperas = 0
        val notas = mutableListOf<String>()
        val error = IOException("No se pudo conectar con el adaptador", IOException("read failed"))
        val e = assertFailsWith<IOException> {
            ConexionElm.abrir<Enchufe, String>(
                intentos = 3, reintentarSiNoConecta = { false },
                conectar = { intentos++; throw error }, preparar = { "listo" },
                esperar = { esperas++ }, anotar = { notas += it },
            )
        }
        assertSame(error, e)
        assertEquals(1, intentos, "lo normal es que el adaptador no esté: no insiste")
        assertEquals(0, esperas)
        assertEquals(listOf("No conectó: No se pudo conectar con el adaptador (IOException: read failed)"), notas)
        assertEquals("No se encontró el adaptador (¿auto apagado o lejos?)", ConexionElm.mensajeError(e))
    }

    @Test
    fun conElAutoConectadoReintentaSiNoConecta() {
        var intentos = 0
        var esperas = 0
        val r = ConexionElm.abrir(
            intentos = 3, reintentarSiNoConecta = { true },
            conectar = { if (++intentos < 3) throw IOException("No se pudo conectar con el adaptador") else Enchufe("ok") },
            preparar = { it.nombre }, esperar = { esperas++ },
        )
        assertEquals("ok", r)
        assertEquals(3, intentos)
        assertEquals(2, esperas)
    }

    @Test
    fun elAjusteDelAutoSeLeeEnCadaIntento() {
        // Si el celular se desconecta del auto en medio de los reintentos, deja de insistir.
        var conectado = true
        var intentos = 0
        assertFailsWith<IOException> {
            ConexionElm.abrir<Enchufe, String>(
                intentos = 5, reintentarSiNoConecta = { conectado },
                conectar = { intentos++; if (intentos == 2) conectado = false; throw IOException("no está") },
                preparar = { "listo" },
            )
        }
        assertEquals(2, intentos)
    }

    @Test
    fun otroErrorAlPrepararCierraYNoReintenta() {
        val enchufes = mutableListOf<Enchufe>()
        assertFailsWith<SecurityException> {
            ConexionElm.abrir<Enchufe, String>(
                intentos = 3, reintentarSiNoConecta = { true },
                conectar = { Enchufe("x").also { enchufes += it } },
                preparar = { throw SecurityException("Falta el permiso") },
            )
        }
        assertEquals(1, enchufes.size)
        assertTrue(enchufes[0].cerrado)
    }

    @Test
    fun obdExceptionAlPrepararNoEsDeConexion() {
        // El auto no contesta (contacto apagado): no tiene sentido reconectar; se cierra y sigue arriba.
        val enchufes = mutableListOf<Enchufe>()
        assertFailsWith<ObdException> {
            ConexionElm.abrir<Enchufe, String>(
                intentos = 3, reintentarSiNoConecta = { true },
                conectar = { Enchufe("x").also { enchufes += it } },
                preparar = { throw ObdException("UNABLE TO CONNECT") },
            )
        }
        assertEquals(1, enchufes.size)
        assertTrue(enchufes[0].cerrado)
    }

    @Test
    fun conCeroIntentosTiraUnErrorClaro() {
        val e = assertFailsWith<IOException> {
            ConexionElm.abrir<Enchufe, String>(0, { true }, { Enchufe("x") }, { "listo" })
        }
        assertEquals("No se pudo conectar con el adaptador", e.message)
    }

    @Test
    fun causaYMensajes() {
        assertEquals("", ConexionElm.causa(IOException("x")))
        assertEquals(" (IOException: read failed, socket might closed)",
            ConexionElm.causa(IOException("x", IOException("read failed, socket might closed"))))
        assertEquals("No se encontró el adaptador (¿auto apagado o lejos?)",
            ConexionElm.mensajeError(IOException("El Bluetooth del celular está apagado")))
        assertEquals("No se encontró el adaptador (¿auto apagado o lejos?)", ConexionElm.mensajeError(IOException()))
        assertEquals("Sin fallas. Grabando la red para lo de las luces (unos 20 segundos)…",
            ConexionElm.mensajeGrabando("Sin fallas"))
    }
}
