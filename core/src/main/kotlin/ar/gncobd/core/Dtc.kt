package ar.gncobd.core

/**
 * Códigos de falla OBD-II (DTC) como P0171.
 *
 * Cada código viaja en dos bytes:
 *  - bits 7-6 del primer byte: sistema (00 P motor, 01 C chasis, 10 B carrocería, 11 U red)
 *  - bits 5-4: primer dígito (0 genérico, 1 del fabricante, ...)
 *  - bits 3-0: segundo dígito
 *  - segundo byte: los dos últimos dígitos
 */
object Dtc {
    private val SISTEMAS = charArrayOf('P', 'C', 'B', 'U')
    private val FORMATO = Regex("^[PCBU][0-3][0-9A-F]{3}$")

    /** Devuelve el código, o null si los dos bytes son 00 00 (relleno, "sin código"). */
    fun decodificar(b1: Int, b2: Int): String? {
        if (b1 == 0 && b2 == 0) return null
        val sistema = SISTEMAS[(b1 shr 6) and 0x3]
        val d1 = (b1 shr 4) and 0x3
        val d2 = b1 and 0xF
        return "%c%d%X%02X".format(sistema, d1, d2, b2 and 0xFF)
    }

    /** Pone en mayúsculas y quita espacios; null si no tiene forma de código OBD-II. */
    fun normalizar(texto: String): String? {
        val c = texto.trim().uppercase().replace(" ", "")
        return if (FORMATO.matches(c)) c else null
    }
}
