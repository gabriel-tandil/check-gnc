package ar.gncobd.core

/**
 * Las frases de los avisos hablados, en el idioma de la app (la app las saca de sus textos).
 * Las que tienen %1$s / %1$d se completan con String.format.
 */
data class FrasesVoz(
    val fallaUna: String,
    /** %1$d: cantidad. */
    val fallasVarias: String,
    /** %1$s: código deletreado, %2$s: descripción. */
    val codigo: String,
    val sinDescripcion: String,
    val pendiente: String,
    val noSeBorro: String,
    val repito: String,
    /** La palabra "o", para decir "A/B" como "A o B". */
    val o: String,
)

/** Arma los textos para decir en voz alta (texto a voz). */
object TextoVoz {
    /**
     * Aviso de fallas que no son del GNC, con el código deletreado y la descripción.
     * @param pendientes códigos que todavía no prendieron la luz del motor.
     * @param descripcion la descripción de un código, o null si no se conoce.
     */
    fun fallasDesconocidas(
        codigos: List<String>,
        frases: FrasesVoz,
        descripcion: (String) -> String?,
        pendientes: Collection<String> = emptyList(),
    ): String {
        val partes = codigos.map { codigo ->
            val desc = descripcion(codigo)?.let { paraDecir(it, frases.o) } ?: frases.sinDescripcion
            frases.codigo.format(deletrear(codigo), desc) + if (codigo in pendientes) frases.pendiente else ""
        }
        val inicio = if (codigos.size == 1) frases.fallaUna else frases.fallasVarias.format(codigos.size)
        val texto = "$inicio ${partes.joinToString(". ")}. ${frases.noSeBorro}"
        // Con una o dos fallas se repite, por si no se escuchó bien la primera vez.
        return if (codigos.size <= 2) "$texto ${frases.repito} $texto" else texto
    }

    /** "P0171" → "P 0 1 7 1": así el texto a voz lo dice letra por letra. */
    fun deletrear(codigo: String) = codigo.toCharArray().joinToString(" ")

    /** Quita lo que suena mal en voz alta: siglas entre paréntesis, barras, dos puntos. */
    fun paraDecir(descripcion: String, o: String) = descripcion
        .replace(Regex("\\s*\\([^)]*\\)"), "")
        .replace("/", " $o ")
        .replace(":", ",")
        .trim()
}
