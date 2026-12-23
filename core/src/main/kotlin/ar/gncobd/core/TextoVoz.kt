package ar.gncobd.core

/** Textos para decir en voz alta (texto a voz). */
object TextoVoz {
    /**
     * Aviso de fallas que no son del GNC, con el código deletreado y la descripción.
     * @param pendientes códigos que todavía no prendieron la luz del motor.
     */
    fun fallasDesconocidas(codigos: List<String>, pendientes: Collection<String> = emptyList()): String {
        val partes = codigos.map { codigo ->
            val desc = Dtc.descripcion(codigo)?.let { paraDecir(it) } ?: "sin descripción en la app"
            "código ${deletrear(codigo)}: $desc" +
                if (codigo in pendientes) ", todavía no prendió la luz del motor" else ""
        }
        val inicio = if (codigos.size == 1) {
            "Atención. El auto tiene una falla que no es del GNC."
        } else {
            "Atención. El auto tiene ${codigos.size} fallas que no son del GNC."
        }
        val texto = "$inicio ${partes.joinToString(". ") { it.replaceFirstChar(Char::uppercase) }}. No se borró nada."
        // Con una o dos fallas se repite, por si no se escuchó bien la primera vez.
        return if (codigos.size <= 2) "$texto Repito. $texto" else texto
    }

    /** Recordatorio de las luces al ir rápido (no se sabe si están prendidas). */
    const val LUCES = "Por favor, encender las luces"

    /** Aviso de motor caliente, con la temperatura; se repite como el de fallas. */
    fun temperatura(grados: Int): String {
        val texto = "Atención. La temperatura del motor está en $grados grados. " +
            "Si sigue subiendo, pará en un lugar seguro y revisá el líquido refrigerante."
        return "$texto Repito. La temperatura del motor está en $grados grados."
    }

    /** "P0171" → "P 0 1 7 1": así el texto a voz lo dice letra por letra. */
    fun deletrear(codigo: String) = codigo.toCharArray().joinToString(" ")

    /** Quita lo que suena mal en voz alta: siglas entre paréntesis, barras, dos puntos. */
    fun paraDecir(descripcion: String) = descripcion
        .replace(Regex("\\s*\\([^)]*\\)"), "")
        .replace("/", " o ")
        .replace(":", ",")
        .trim()
}
