package ar.gncobd.core

import java.io.Closeable
import java.io.IOException

/**
 * Las reglas para abrir y mantener la conexión con el adaptador, sin Bluetooth ni Android
 * (la app pone cómo se conecta): así se pueden probar.
 */
object ConexionElm {
    /**
     * La conexión que quedó abierta sigue andando. ATI ("¿quién sos?") no cambia nada en el
     * adaptador y cualquier respuesta sirve: lo que importa es que conteste. (Un "AT" solo,
     * sin comando, lo contesta con "?": por eso no se usa.)
     */
    fun responde(transporte: TransporteElm, timeoutMs: Long = 2_000): Boolean = try {
        transporte.enviar("ATI", timeoutMs)
        true
    } catch (_: Exception) {
        false
    }

    /**
     * Conecta y prepara el adaptador, con hasta [intentos] intentos.
     *
     * - Si conecta pero no contesta al prepararlo ([IOException] en [preparar]), lo cierra,
     *   llama a [probarOtraForma] y reintenta.
     * - Si directamente no conecta, reintenta solo si [reintentarSiNoConecta] (con el auto
     *   conectado); si no, lo normal es que el adaptador no esté y se corta enseguida.
     * - Cualquier otro error al prepararlo cierra la conexión y se corta.
     *
     * Antes de cada reintento llama a [esperar] y lo anota.
     */
    fun <C : Closeable, R> abrir(
        intentos: Int,
        reintentarSiNoConecta: () -> Boolean,
        conectar: () -> C,
        preparar: (C) -> R,
        probarOtraForma: () -> Unit = {},
        esperar: () -> Unit = {},
        anotar: (String) -> Unit = {},
    ): R {
        var ultimo: IOException? = null
        for (intento in 1..intentos) {
            if (intento > 1) {
                anotar("Reintento de conexión $intento de $intentos")
                esperar()
            }
            val c = try {
                conectar()
            } catch (e: IOException) {
                ultimo = e
                anotar("No conectó: ${e.message}${causa(e)}")
                if (!reintentarSiNoConecta()) throw e
                continue
            }
            try {
                return preparar(c)
            } catch (e: IOException) {
                // Conectó pero no contesta: se cierra y la próxima vez se prueba otra forma de conectar.
                c.close()
                ultimo = e
                probarOtraForma()
            } catch (e: Exception) {
                c.close()
                throw e
            }
        }
        throw ultimo ?: IOException("No se pudo conectar con el adaptador")
    }

    /** " (Clase: mensaje)" de la causa, para el registro técnico; vacío si no hay. */
    fun causa(e: Throwable): String = e.cause?.let { " (${it.javaClass.simpleName}: ${it.message})" } ?: ""

    /** Lo que se muestra cuando la conexión falla. */
    fun mensajeError(e: IOException): String =
        if (e.message.orEmpty().contains("no respondió")) {
            "El adaptador no contesta: se conecta por Bluetooth pero no responde"
        } else {
            "No se encontró el adaptador (¿auto apagado o lejos?)"
        }

    /** El estado mientras graba la red después de una revisión: el resultado y que todavía graba. */
    fun mensajeGrabando(resultado: String) = "$resultado. Grabando la red para lo de las luces (unos 20 segundos)…"
}
