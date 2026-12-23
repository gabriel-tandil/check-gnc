package ar.gncobd.core

/** Un aviso que hay que dar en este momento. */
sealed class AvisoViaje {
    /** Pasaste [velocidad] km/h el tiempo pedido: recordar las luces. */
    data class Luces(val velocidad: Int) : AvisoViaje()

    /** El motor está a [grados] °C, por encima del máximo. */
    data class Temperatura(val grados: Int) : AvisoViaje()
}

/**
 * Decide los avisos de un viaje a partir de lo que se lee del auto cada pocos segundos.
 *
 * **Luces** (sin saber si están prendidas): una sola vez por viaje, cuando se va
 * [segundosLuces] seguidos a [velocidadLuces] km/h o más. Bajar la velocidad y volver a
 * acelerar no lo repite. Un viaje nuevo empieza cuando se apaga el motor y se vuelve a
 * prender: RPM en 0 (o el auto sin contestar) en [lecturasMotorApagado] lecturas seguidas,
 * o [pausaViajeMs] sin lecturas (el celular se desconectó del auto).
 *
 * **Temperatura**: cuando el refrigerante llega a [temperaturaMaxima] °C. Mientras siga
 * arriba se repite cada [repetirTemperaturaMs]; si baja [histeresis] grados, la próxima
 * vez que suba avisa enseguida.
 *
 * Una lectura que falla (null) no cuenta ni a favor ni en contra.
 */
class VigiaViaje(
    private val velocidadLuces: Int,
    private val segundosLuces: Int,
    private val temperaturaMaxima: Int,
    private val avisarLuces: Boolean = true,
    private val avisarTemperatura: Boolean = true,
    private val repetirTemperaturaMs: Long = 5 * 60_000L,
    private val histeresis: Int = 5,
    private val lecturasMotorApagado: Int = 2,
    private val pausaViajeMs: Long = 2 * 60_000L,
) {
    /** Ya se avisó de las luces en este viaje. */
    var lucesAvisadas = false
        private set

    /** Para un vigía nuevo en pleno viaje (cambiaron los ajustes): no repetir el recordatorio. */
    fun marcarLucesAvisadas() {
        lucesAvisadas = true
    }

    private var rapidoDesde: Long? = null
    private var apagadoSeguidas = 0
    private var ultimaLectura: Long? = null
    private var ultimoAvisoTemperatura: Long? = null

    /** Lo anota la app en el registro cuando cambia. */
    var motorEncendido: Boolean? = null
        private set

    fun actualizar(ahoraMs: Long, velocidad: Int?, rpm: Int?, temperatura: Int?): List<AvisoViaje> {
        val anterior = ultimaLectura
        ultimaLectura = ahoraMs
        if (anterior != null && ahoraMs - anterior > pausaViajeMs) nuevoViaje()

        // Motor apagado: RPM en 0, o el auto no contesta nada.
        val apagado = rpm == 0 || (rpm == null && velocidad == null && temperatura == null)
        if (apagado) {
            apagadoSeguidas++
            if (apagadoSeguidas >= lecturasMotorApagado) {
                if (motorEncendido != false) nuevoViaje()
                motorEncendido = false
            }
            rapidoDesde = null
            return emptyList()
        }
        apagadoSeguidas = 0
        if (rpm != null) motorEncendido = true

        val avisos = mutableListOf<AvisoViaje>()
        if (avisarLuces && !lucesAvisadas && velocidad != null) {
            if (velocidad >= velocidadLuces) {
                val desde = rapidoDesde ?: ahoraMs.also { rapidoDesde = it }
                if (ahoraMs - desde >= segundosLuces * 1_000L) {
                    lucesAvisadas = true
                    avisos += AvisoViaje.Luces(velocidad)
                }
            } else {
                rapidoDesde = null
            }
        }
        if (avisarTemperatura && temperatura != null) {
            if (temperatura >= temperaturaMaxima) {
                val ultimo = ultimoAvisoTemperatura
                if (ultimo == null || ahoraMs - ultimo >= repetirTemperaturaMs) {
                    ultimoAvisoTemperatura = ahoraMs
                    avisos += AvisoViaje.Temperatura(temperatura)
                }
            } else if (temperatura <= temperaturaMaxima - histeresis) {
                ultimoAvisoTemperatura = null
            }
        }
        return avisos
    }

    private fun nuevoViaje() {
        lucesAvisadas = false
        rapidoDesde = null
        ultimoAvisoTemperatura = null
    }
}
