package ar.gncobd.core

/**
 * Resumen de un viaje para el historial: duración, temperatura máxima (si va subiendo de un viaje a
 * otro, puede faltar refrigerante antes de llegar al aviso) y corrección de mezcla. Los viajes de
 * menos de [minimoMs] no se anotan, para no llenar el historial.
 */
class ResumenViaje(private val minimoMs: Long = 3 * 60_000L) {
    data class Datos(
        val inicio: Long,
        val fin: Long,
        val temperaturaMaxima: Int?,
        val promedio: AjusteMezcla?,
        val maximo: AjusteMezcla?,
    ) {
        val minutos: Int get() = ((fin - inicio) / 60_000L).toInt()
    }

    private var inicio: Long? = null
    private var fin = 0L
    private var temperaturaMaxima: Int? = null
    private val cortos = mutableListOf<Double>()
    private val largos = mutableListOf<Double>()

    /** Una lectura con el motor en marcha; la primera empieza el viaje. */
    @Synchronized
    fun lectura(ahora: Long, temperatura: Int?) {
        if (inicio == null) inicio = ahora
        fin = ahora
        if (temperatura != null) temperaturaMaxima = maxOf(temperatura, temperaturaMaxima ?: temperatura)
    }

    /** Una lectura de la mezcla con la sonda regulando. Fuera de un viaje no cuenta. */
    @Synchronized
    fun mezcla(m: AjusteMezcla) {
        if (inicio == null) return
        m.corto?.let(cortos::add)
        m.largo?.let(largos::add)
    }

    /** Termina el viaje y devuelve sus datos; null si no había ninguno o fue muy corto. */
    @Synchronized
    fun terminar(): Datos? {
        val desde = inicio ?: return null
        val hayMezcla = cortos.isNotEmpty() || largos.isNotEmpty()
        val datos = Datos(
            desde, fin, temperaturaMaxima,
            if (hayMezcla) AjusteMezcla(cortos.promedio(), largos.promedio()) else null,
            if (hayMezcla) AjusteMezcla(cortos.maxOrNull(), largos.maxOrNull()) else null,
        )
        inicio = null
        temperaturaMaxima = null
        cortos.clear()
        largos.clear()
        return datos.takeIf { it.fin - it.inicio >= minimoMs }
    }

    private fun List<Double>.promedio(): Double? = if (isEmpty()) null else average()
}
