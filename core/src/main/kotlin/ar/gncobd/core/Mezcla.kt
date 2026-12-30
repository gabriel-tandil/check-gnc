package ar.gncobd.core

/**
 * Cuánto intenta corregir la computadora la mezcla (banco 1), en %: positivo es que quiere agregar
 * combustible porque la ve pobre. Corto plazo (PID 06) y largo plazo (PID 07, lo aprendido).
 * Corrige el tiempo de los inyectores de nafta. Los equipos de GNC secuenciales (5ª generación)
 * normalmente parten de ese tiempo y la corrección llega al gas; si el equipo no lo toma, a gas no
 * tiene efecto y el de largo plazo puede subir hasta el tope, sin decir cuánto gas falta.
 * Borrar los códigos suele reiniciar lo aprendido, por eso se lee antes.
 */
data class AjusteMezcla(val corto: Double?, val largo: Double?) {
    val vacio: Boolean get() = corto == null && largo == null

    companion object {
        /** El byte A del PID 06/07: (A - 128) × 100 / 128. */
        fun porcentaje(a: Int): Double = (a - 128) * 100.0 / 128
    }
}

/**
 * Promedio de la corrección de mezcla de las últimas lecturas en marcha. Los pendientes se suelen
 * borrar recién arrancado el motor, cuando la computadora todavía no regula con la sonda y el corto
 * plazo da 0: el dato útil es el de antes. Solo hay que agregar lecturas en lazo cerrado (ver
 * [SesionElm.enLazoCerrado]). Con las últimas [maximo], el arranque a nafta queda afuera.
 */
class PromedioMezcla(private val maximo: Int = 10) {
    private val lecturas = ArrayDeque<AjusteMezcla>()

    fun agregar(m: AjusteMezcla) {
        if (m.vacio) return
        lecturas.addLast(m)
        while (lecturas.size > maximo) lecturas.removeFirst()
    }

    fun vaciar() = lecturas.clear()

    /** null si no hay lecturas. */
    fun promedio(): AjusteMezcla? = if (lecturas.isEmpty()) null else AjusteMezcla(
        lecturas.mapNotNull { it.corto }.promedioONull(),
        lecturas.mapNotNull { it.largo }.promedioONull(),
    )

    /** Para guardarlo entre viajes: "corto,largo;corto,largo…" (vacío donde no hay dato). */
    fun aTexto(): String = lecturas.joinToString(";") { "${it.corto ?: ""},${it.largo ?: ""}" }

    /** Reemplaza las lecturas por las de [aTexto]; lo que no se entiende se ignora. */
    fun deTexto(texto: String) {
        vaciar()
        for (l in texto.split(';')) {
            val p = l.split(',')
            if (p.size == 2) agregar(AjusteMezcla(p[0].toDoubleOrNull(), p[1].toDoubleOrNull()))
        }
    }

    private fun List<Double>.promedioONull(): Double? = if (isEmpty()) null else average()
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
