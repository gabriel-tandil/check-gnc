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
 * Qué lecturas de la mezcla en marcha se anotan en el registro técnico, para que no sea inmanejable:
 * las que cambiaron respecto de la última anotada y, si nada cambia, una cada [maximoMs].
 * Un dato que falta (null: el auto no contestó) no cuenta como cambio.
 */
class FiltroMezcla(
    private val cambioCorto: Double = 10.0,
    private val cambioLargo: Double = 3.0,
    private val cambioTemperatura: Int = 3,
    private val maximoMs: Long = 5 * 60_000L,
) {
    private var momento: Long? = null
    private var corto: Double? = null
    private var largo: Double? = null
    private var regulando: Boolean? = null
    private var temperatura: Int? = null

    /** true si hay que anotarla; queda como la última anotada. */
    fun anotar(ahora: Long, m: AjusteMezcla, regulando: Boolean, temperatura: Int?): Boolean {
        val antes = momento
        val cambio = antes == null || ahora - antes >= maximoMs || regulando != this.regulando ||
            cambio(corto, m.corto, cambioCorto) || cambio(largo, m.largo, cambioLargo) ||
            cambio(this.temperatura?.toDouble(), temperatura?.toDouble(), cambioTemperatura.toDouble())
        if (!cambio) return false
        momento = ahora
        corto = m.corto ?: corto
        largo = m.largo ?: largo
        this.regulando = regulando
        this.temperatura = temperatura ?: this.temperatura
        return true
    }

    /** La próxima lectura se anota siempre (por ejemplo, después de borrar). */
    fun reiniciar() {
        momento = null
    }

    private fun cambio(antes: Double?, ahora: Double?, minimo: Double): Boolean =
        ahora != null && (antes == null || kotlin.math.abs(ahora - antes) >= minimo)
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
