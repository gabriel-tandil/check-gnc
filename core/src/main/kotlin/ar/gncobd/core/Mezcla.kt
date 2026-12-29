package ar.gncobd.core

/**
 * Cuánto corrige la computadora la mezcla (banco 1), en %: positivo es que agrega combustible
 * porque la ve pobre. Corto plazo (PID 06) y largo plazo (PID 07, lo aprendido). Con el P0171
 * el de largo plazo suele estar cerca del límite (+20 a +25 %): es el dato que le sirve al
 * gasista para calibrar. Borrar los códigos suele reiniciar lo aprendido, por eso se lee antes.
 */
data class AjusteMezcla(val corto: Double?, val largo: Double?) {
    val vacio: Boolean get() = corto == null && largo == null

    companion object {
        /** El byte A del PID 06/07: (A - 128) × 100 / 128. */
        fun porcentaje(a: Int): Double = (a - 128) * 100.0 / 128
    }
}

/**
 * Cuándo avisar que la falla del GNC aparece demasiado seguido: [umbral] borrados automáticos o
 * más en [ventanaMs], y como mucho un aviso por [ventanaMs]. Si aparece tan seguido, lo más
 * probable es que la mezcla esté pobre a gas y haya que recalibrar el equipo.
 */
object FrecuenciaBorrados {
    const val UMBRAL = 4
    const val VENTANA_MS = 7 * 24 * 3_600_000L

    fun cuantos(borrados: List<Long>, ahora: Long, ventanaMs: Long = VENTANA_MS): Int =
        borrados.count { ahora - it in 0 until ventanaMs }

    fun debeAvisar(
        borrados: List<Long>,
        ahora: Long,
        ultimoAviso: Long,
        umbral: Int = UMBRAL,
        ventanaMs: Long = VENTANA_MS,
    ): Boolean = cuantos(borrados, ahora, ventanaMs) >= umbral && ahora - ultimoAviso >= ventanaMs
}
