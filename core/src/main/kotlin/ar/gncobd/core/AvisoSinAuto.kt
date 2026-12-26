package ar.gncobd.core

/**
 * Decide cuándo anotar que el Bluetooth del auto se cortó con el motor en marcha.
 *
 * No se anota enseguida: algunas radios tardan unos 20 segundos en quedar conectadas al dar
 * arranque, y al bajarse la radio puede apagarse bastante antes que el motor. Recién si después de
 * [demoraMs] sigue cortado y el motor sigue andando es un corte de verdad. Una vez por viaje.
 */
class AvisoSinAuto(private val demoraMs: Long = 60_000L) {
    private var desde: Long? = null
    private var dado = false

    /** Se empezó a seguir el viaje sin el Bluetooth del auto. */
    @Synchronized
    fun cortado(ahora: Long) {
        desde = ahora
    }

    /** Volvió el Bluetooth del auto, o se dejó de seguir el viaje. */
    @Synchronized
    fun terminado() {
        desde = null
    }

    @Synchronized
    fun viajeNuevo() {
        dado = false
    }

    /** Con cada lectura del motor (null: no se sabe). @return true si hay que anotarlo ahora. */
    @Synchronized
    fun lectura(ahora: Long, motorEnMarcha: Boolean?): Boolean {
        val inicio = desde ?: return false
        // Si se apaga y vuelve a arrancar, la radio tiene otra vez su tiempo para conectarse.
        if (motorEnMarcha == false) desde = ahora
        if (dado || motorEnMarcha != true || ahora - inicio < demoraMs) return false
        dado = true
        return true
    }
}
