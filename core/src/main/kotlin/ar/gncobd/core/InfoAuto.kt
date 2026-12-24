package ar.gncobd.core

/**
 * Datos del auto y del adaptador para el registro que se comparte: sirven para entender un
 * problema en un auto que no se tiene a mano. Lo que el auto o el adaptador no informan queda
 * en null.
 */
data class InfoAuto(
    /** Lo que contesta ATI, por ejemplo "ELM327 v2.1" (los clones suelen informar otra versión). */
    val version: String?,
    /** Descripción del adaptador (AT@1); muchos clones no la tienen. */
    val descripcion: String?,
    /** Tensión de la batería medida por el adaptador (ATRV), por ejemplo "12.6V". */
    val voltaje: String?,
    /** Protocolo con nombre (ATDP), por ejemplo "AUTO, ISO 15765-4 (CAN 11/500)". */
    val protocolo: String?,
    /**
     * VIN sin el número de serie: los primeros 11 caracteres (fabricante, modelo, año y planta).
     * Los últimos 6 identifican a ese auto en particular y no se guardan.
     */
    val vinParcial: String?,
    /** Nombre de la computadora del motor (modo 09, PID 0A). */
    val computadora: String?,
    /** PID del modo 01 que la computadora dice soportar (del 01 al 20). */
    val pidsSoportados: Set<Int>,
) {
    /** Año del modelo según el VIN (carácter 10). Ver [Vin.anio]. */
    val anio: Int? get() = vinParcial?.let { Vin.anio(it) }
}

object Vin {
    private const val CARACTERES_ANIO = "ABCDEFGHJKLMNPRSTVWXY123456789"

    /**
     * Junta los caracteres del VIN de la respuesta al modo 09 PID 02. En CAN viene en un
     * mensaje de varios cuadros (49 02 01 + 17 caracteres); en los protocolos viejos, en cinco
     * mensajes de 4 bytes (49 02 NN + 4 bytes, con ceros de relleno al principio).
     */
    fun deRespuesta(texto: String): String? = texto09(texto, 0x02)?.takeLast(17)?.takeIf { it.length == 17 }

    /** El VIN sin los últimos 6 caracteres (el número de serie del auto). */
    fun parcial(vin: String): String = vin.take(11)

    /**
     * Año del modelo según el carácter 10 del VIN. La letra se repite cada 30 años (A es 1980
     * y 2010): se toma el año más reciente que no esté en el futuro.
     */
    fun anio(vin: String, anioActual: Int = java.time.Year.now().value): Int? {
        val i = CARACTERES_ANIO.indexOf(vin.getOrNull(9) ?: return null)
        if (i < 0) return null
        var anio = 1980 + i
        while (anio + 30 <= anioActual + 1) anio += 30
        return anio
    }

    /** Texto ASCII de una respuesta del modo 09 para [pid], sin el encabezado ni el relleno. */
    fun texto09(texto: String, pid: Int): String? {
        val bytes = RespuestaObd.mensajes(texto)
            .filter { it.size > 3 && it[0] == 0x49 && it[1] == pid }
            .flatMap { it.drop(3) }
        val s = bytes.filter { it in 0x20..0x7E }.map { it.toChar() }.joinToString("").trim()
        return s.ifEmpty { null }
    }
}

/** PID soportados según la respuesta a 0100 (41 00 + 4 bytes con un bit por PID, del 01 al 20). */
fun pidsSoportados(respuesta0100: String): Set<Int> {
    val m = RespuestaObd.mensajes(respuesta0100).firstOrNull { it.size >= 6 && it[0] == 0x41 && it[1] == 0x00 }
        ?: return emptySet()
    val pids = mutableSetOf<Int>()
    for (pid in 1..0x20) {
        val b = m[2 + (pid - 1) / 8]
        if (b and (0x80 shr ((pid - 1) % 8)) != 0) pids += pid
    }
    return pids
}
