package ar.gncobd.core

import java.io.IOException

/** Resultado de [PruebaAdaptador.probar]. */
data class ResultadoPrueba(
    /** Comando → respuesta (o "sin respuesta"), en el orden en que se mandaron. */
    val respuestas: List<Pair<String, String>>,
    /** El chip es un STN (OBDLink, vLinker y otros): puede cambiar de red por comando. */
    val stn: Boolean,
    /** IDs vistos en la red de carrocería (MS-CAN); null si no se pudo probar. */
    val idsCarroceria: Set<String>?,
    /** Las tramas de la red de carrocería, para guardarlas como grabación. */
    val captura: Captura? = null,
) {
    fun resumen(): String {
        val chip = respuestas.firstOrNull { it.first == "ATI" }?.second ?: "?"
        val ms = when {
            idsCarroceria == null && !stn -> "la red de carrocería no se puede probar (no es un chip STN)"
            idsCarroceria == null -> "no aceptó pasar a la red de carrocería"
            idsCarroceria.isEmpty() -> "en la red de carrocería no se vio nada"
            else -> "en la red de carrocería se ven ${idsCarroceria.size} mensajes distintos"
        }
        return "Prueba del adaptador: $chip${if (stn) " (chip STN)" else ""}; $ms"
    }
}

/**
 * Averigua qué es el adaptador y qué redes ve. Solo manda comandos de identificación y
 * de configuración del propio adaptador (no le pide nada al auto, salvo escuchar).
 */
class PruebaAdaptador(private val transporte: TransporteElm) {
    /** Comandos de identificación: los que el adaptador no entienda contestan "?". */
    private val identificacion = listOf(
        "ATI",   // versión ELM327
        "AT@1",  // descripción del fabricante
        "ATRV",  // tensión de la batería
        "ATDP",  // protocolo actual
        "STI",   // chips STN: versión de firmware
        "STDI",  // chips STN: modelo del equipo
    )

    fun probar(escuchaMs: Long = 3_000): ResultadoPrueba {
        val respuestas = identificacion.map { c -> c to pedir(c) }
        val sti = respuestas.first { it.first == "STI" }.second
        val stn = sti.contains("STN", ignoreCase = true) || sti.contains("OBDLink", ignoreCase = true)
        if (!stn) return ResultadoPrueba(respuestas, false, null)

        // STP 53: CAN de 11 bits a 125 kbps por las patas de la MS-CAN de Ford.
        val extra = mutableListOf<Pair<String, String>>()
        val cambio = pedir("STP 53").also { extra += "STP 53" to it }
        if (!cambio.contains("OK")) return ResultadoPrueba(respuestas + extra, true, null)
        return try {
            for (c in listOf("ATH1", "ATS1", "ATCAF0")) extra += c to pedir(c)
            val texto = transporte.monitorear("ATMA", escuchaMs)
            val tramas = MonitorCan.parsear(texto)
            extra += "ATMA" to "${tramas.size} tramas, ${tramas.map { it.id }.toSet().size} IDs"
            ResultadoPrueba(respuestas + extra, true, tramas.map { it.id }.toSet(), Captura.de(tramas))
        } finally {
            // De vuelta a la red del motor con búsqueda automática.
            for (c in listOf("ATCAF1", "ATH0", "ATSP0")) pedir(c)
        }
    }

    private fun pedir(comando: String): String = try {
        transporte.enviar(comando, 2_000).replace(">", "").split('\r', '\n').map { it.trim() }
            .filter { it.isNotEmpty() && it != comando }.joinToString(" | ").ifEmpty { "(vacío)" }
    } catch (_: IOException) {
        "sin respuesta"
    }
}
