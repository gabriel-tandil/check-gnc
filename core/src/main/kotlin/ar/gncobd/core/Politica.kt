package ar.gncobd.core

/** Qué hacer con los códigos del auto. */
sealed class Decision {
    /** No hay códigos confirmados ni pendientes. */
    data object SinFallas : Decision()

    /**
     * Todos los códigos (confirmados y pendientes) son conocidos del GNC: se borran.
     * Borrar también los pendientes evita que la luz llegue a prenderse.
     */
    data class BorrarConocidas(val codigos: List<String>) : Decision()

    /**
     * Hay al menos un código desconocido, confirmado o pendiente. No se borra nada,
     * porque el modo 04 borra todos los códigos juntos: se perdería el aviso de la
     * falla nueva, y un pendiente borrado en cada viaje nunca llegaría a prender la luz.
     *
     * @param desconocidas todas las desconocidas, confirmadas y pendientes.
     * @param soloPendientes las desconocidas que todavía no prendieron la luz.
     */
    data class HayDesconocidas(
        val desconocidas: List<String>,
        val conocidas: List<String>,
        val soloPendientes: List<String> = emptyList(),
    ) : Decision()
}

object Politica {
    fun decidir(
        confirmados: Collection<String>,
        pendientes: Collection<String>,
        conocidos: Set<String>,
    ): Decision {
        val todos = (confirmados + pendientes).distinct()
        if (todos.isEmpty()) return Decision.SinFallas
        val (conocidas, desconocidas) = todos.partition { it in conocidos }
        return if (desconocidas.isEmpty()) {
            Decision.BorrarConocidas(conocidas)
        } else {
            Decision.HayDesconocidas(desconocidas, conocidas, desconocidas.filter { it !in confirmados })
        }
    }

    fun decidir(confirmados: Collection<String>, conocidos: Set<String>): Decision =
        decidir(confirmados, emptyList(), conocidos)
}
