package ar.gncobd.core

/** Qué hacer con los códigos confirmados (los que prenden el Check Engine). */
sealed class Decision {
    /** No hay códigos confirmados. */
    data object SinFallas : Decision()

    /** Todos los códigos son conocidos (del GNC): se pueden borrar. */
    data class BorrarConocidas(val codigos: List<String>) : Decision()

    /**
     * Hay al menos un código desconocido. No se borra nada, porque el modo 04
     * borra todos los códigos juntos y se perdería el aviso de la falla nueva.
     */
    data class HayDesconocidas(val desconocidas: List<String>, val conocidas: List<String>) : Decision()
}

object Politica {
    fun decidir(confirmados: Collection<String>, conocidos: Set<String>): Decision {
        if (confirmados.isEmpty()) return Decision.SinFallas
        val (conocidas, desconocidas) = confirmados.distinct().partition { it in conocidos }
        return if (desconocidas.isEmpty()) {
            Decision.BorrarConocidas(conocidas)
        } else {
            Decision.HayDesconocidas(desconocidas, conocidas)
        }
    }
}
