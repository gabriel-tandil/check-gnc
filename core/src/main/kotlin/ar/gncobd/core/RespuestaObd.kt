package ar.gncobd.core

/** El ELM327 respondió con un error: contacto apagado, bus sin respuesta, comando no aceptado, etc. */
class ObdException(mensaje: String) : Exception(mensaje)

/**
 * Interpreta el texto que devuelve el ELM327 (con encabezados apagados, ATH0).
 *
 * Formatos que maneja:
 *  - Un mensaje por línea, con o sin espacios: `43 02 01 71 01 74` o `430201710174`.
 *  - Varias ECU respondiendo, una línea cada una.
 *  - Mensajes CAN de varios cuadros (ISO-TP):
 *    ```
 *    00A
 *    0: 43 04 01 71 01
 *    1: 74 03 00 04 20 00 00
 *    ```
 */
object RespuestaObd {

    private val ERRORES = listOf(
        "UNABLE TO CONNECT", "CAN ERROR", "BUS ERROR", "BUS BUSY", "BUFFER FULL",
        "DATA ERROR", "FB ERROR", "LV RESET", "STOPPED", "ERR",
    )
    private val LARGO_MULTICUADRO = Regex("^[0-9A-F]{3}$")
    private val CUADRO = Regex("^([0-9A-F]):([0-9A-F]*)$")
    private val HEX = Regex("^[0-9A-F]+$")

    /** Líneas útiles en mayúsculas y sin espacios; sin eco, prompt ni avisos "SEARCHING...". */
    fun lineas(texto: String): List<String> =
        texto.uppercase()
            .split('\r', '\n')
            .map { it.replace(" ", "").replace(">", "").trim() }
            .filter { it.isNotEmpty() && it != "SEARCHING..." && !it.startsWith("BUSINIT") }

    /** Lanza [ObdException] si la respuesta es un error del ELM327 o del bus. */
    fun verificarError(texto: String) {
        val compacto = texto.uppercase().replace(" ", "")
        if (compacto.trim().replace(">", "").trim() == "?") throw ObdException("Comando no reconocido por el adaptador")
        for (e in ERRORES) {
            if (compacto.contains(e.replace(" ", ""))) throw ObdException(e)
        }
    }

    /** Separa la respuesta en mensajes (lista de bytes), juntando los mensajes CAN de varios cuadros. */
    fun mensajes(texto: String): List<List<Int>> {
        val resultado = mutableListOf<List<Int>>()
        var pendiente: MutableList<Int>? = null
        var largo = 0

        fun cerrarPendiente() {
            pendiente?.let { resultado.add(it.take(largo)) }
            pendiente = null
        }

        for (linea in lineas(texto)) {
            if (linea == "NODATA" || linea == "OK") continue
            val cuadro = CUADRO.matchEntire(linea)
            when {
                LARGO_MULTICUADRO.matches(linea) -> {
                    cerrarPendiente()
                    largo = linea.toInt(16)
                    pendiente = mutableListOf()
                }
                cuadro != null && pendiente != null -> {
                    pendiente!!.addAll(bytes(cuadro.groupValues[2]))
                    if (pendiente!!.size >= largo) cerrarPendiente()
                }
                HEX.matches(linea) && linea.length % 2 == 0 -> {
                    cerrarPendiente()
                    resultado.add(bytes(linea))
                }
                // Cualquier otra cosa (eco de un comando, texto suelto) se ignora.
            }
        }
        cerrarPendiente()
        return resultado
    }

    /**
     * Códigos de una respuesta a modo 03 (confirmados, byte 0x43), 07 (pendientes, 0x47)
     * o 0A (permanentes, 0x4A).
     *
     * @param esCan true si el protocolo es CAN: después del byte de respuesta viene la
     *   cantidad de códigos. Si es null se deduce del largo del mensaje.
     */
    fun codigos(texto: String, byteRespuesta: Int, esCan: Boolean? = null): List<String> {
        verificarError(texto)
        val codigos = LinkedHashSet<String>()
        for (m in mensajes(texto)) {
            if (m.isEmpty() || m[0] != byteRespuesta) continue
            // CAN: 43 NN (c1 c2)*N   → largo par (2 + 2N)
            // Otros: 43 (c1 c2)×3     → largo impar (siempre 7)
            val can = esCan ?: (m.size % 2 == 0)
            if (can) {
                val n = m.getOrNull(1) ?: 0
                var i = 2
                repeat(n) {
                    if (i + 1 < m.size) Dtc.decodificar(m[i], m[i + 1])?.let(codigos::add)
                    i += 2
                }
            } else {
                var i = 1
                while (i + 1 < m.size) {
                    Dtc.decodificar(m[i], m[i + 1])?.let(codigos::add)
                    i += 2
                }
            }
        }
        return codigos.toList()
    }

    /** true si la respuesta contiene el mensaje positivo esperado, por ejemplo 0x44 para el modo 04. */
    fun esPositiva(texto: String, byteRespuesta: Int): Boolean {
        verificarError(texto)
        return mensajes(texto).any { it.firstOrNull() == byteRespuesta }
    }

    private fun bytes(hex: String): List<Int> =
        hex.chunked(2).filter { it.length == 2 }.map { it.toInt(16) }
}
