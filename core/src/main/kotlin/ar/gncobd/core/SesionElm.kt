package ar.gncobd.core

/**
 * Canal de texto con el ELM327: manda un comando y devuelve todo lo recibido
 * hasta el prompt '>' (sin incluirlo). Lo implementa la app con Bluetooth.
 */
interface TransporteElm {
    fun enviar(comando: String, timeoutMs: Long = 5_000): String
}

/** Resultado de una revisión completa. */
data class Revision(
    val confirmados: List<String>,
    val pendientes: List<String>,
    val decision: Decision,
    /** true si se mandó el borrado (modo 04) y el adaptador lo aceptó. */
    val borrado: Boolean = false,
    /** Códigos confirmados que siguen presentes después de borrar (debería estar vacío). */
    val despuesDeBorrar: List<String> = emptyList(),
)

/** Diálogo OBD-II con el ELM327: inicialización, lectura y borrado de códigos. */
class SesionElm(
    private val transporte: TransporteElm,
    private val esperar: (Long) -> Unit = { Thread.sleep(it) },
) {
    /** Protocolo detectado por el ELM327 (ATDPN); null si todavía no se inicializó. */
    var protocolo: Int? = null
        private set

    /** Versión que informa el adaptador al reiniciarse, por ejemplo "ELM327 v1.5". */
    var version: String = ""
        private set

    private val esCan: Boolean? get() = protocolo?.let { it in 6..9 }

    /**
     * Reinicia y configura el adaptador, y busca el protocolo del auto.
     * @throws ObdException si la computadora del auto no responde (contacto apagado).
     */
    fun inicializar() {
        version = transporte.enviar("ATZ", 5_000).split('\r', '\n').map { it.trim() }
            .lastOrNull { it.contains("ELM", ignoreCase = true) } ?: ""
        for (c in listOf("ATE0", "ATL0", "ATS1", "ATH0", "ATAT1", "ATSP0")) {
            transporte.enviar(c)
        }
        // La primera consulta dispara la búsqueda automática del protocolo ("SEARCHING...").
        val r = transporte.enviar("0100", 15_000)
        RespuestaObd.verificarError(r)
        if (!RespuestaObd.esPositiva(r, 0x41)) {
            throw ObdException("La computadora del auto no responde (¿contacto apagado?)")
        }
        protocolo = leerProtocolo()
    }

    private fun leerProtocolo(): Int? {
        val linea = RespuestaObd.lineas(transporte.enviar("ATDPN")).lastOrNull() ?: return null
        // "A6" = automático, protocolo 6.
        return linea.removePrefix("A").takeLast(1).toIntOrNull(16)
    }

    /** Códigos confirmados (modo 03): son los que prenden la luz de Check Engine. */
    fun leerConfirmados(): List<String> =
        RespuestaObd.codigos(transporte.enviar("03", 10_000), 0x43, esCan)

    /** Códigos pendientes (modo 07): detectados una vez, todavía no confirmados. */
    fun leerPendientes(): List<String> =
        RespuestaObd.codigos(transporte.enviar("07", 10_000), 0x47, esCan)

    /**
     * Borra TODOS los códigos y apaga el Check Engine (modo 04). OBD-II no permite
     * borrar uno solo. También reinicia los monitores de preparación (readiness).
     */
    fun borrarCodigos(): Boolean = RespuestaObd.esPositiva(transporte.enviar("04", 10_000), 0x44)

    /**
     * Lee los códigos y, si todos los confirmados son conocidos, los borra.
     * Si hay alguno desconocido, no borra nada.
     */
    fun revisar(conocidos: Set<String>, permitirBorrar: Boolean = true): Revision {
        val confirmados = leerConfirmados()
        val pendientes = try {
            leerPendientes()
        } catch (e: ObdException) {
            emptyList() // Hay ECU que no aceptan el modo 07; no es motivo para cortar.
        }
        val decision = Politica.decidir(confirmados, conocidos)
        if (decision !is Decision.BorrarConocidas || !permitirBorrar) {
            return Revision(confirmados, pendientes, decision)
        }
        val aceptado = borrarCodigos()
        esperar(1_000)
        val despues = if (aceptado) leerConfirmados() else confirmados
        return Revision(confirmados, pendientes, decision, aceptado, despues)
    }

    /** Borrado manual pedido por el usuario aunque haya códigos desconocidos. */
    fun borrarYVerificar(): Pair<Boolean, List<String>> {
        val aceptado = borrarCodigos()
        esperar(1_000)
        return aceptado to leerConfirmados()
    }
}
