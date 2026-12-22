package ar.gncobd.core

/**
 * Dónde está el dato de las luces en la red CAN: el mensaje [id], el [byte] dentro de
 * los datos, los bits [mascara] y el valor de esos bits con las luces prendidas.
 */
data class ReglaLuces(val id: String, val byte: Int, val mascara: Int, val valorPrendidas: Int) {
    fun prendidas(datos: List<Int>): Boolean? =
        datos.getOrNull(byte)?.let { (it and mascara) == valorPrendidas }

    /** Texto para guardar en los ajustes, por ejemplo "211:7:80:80". */
    fun guardar() = "%s:%d:%02X:%02X".format(id, byte, mascara, valorPrendidas)

    override fun toString() = (if (ClaveDiag.esDiag(id)) "dato $id" else "ID $id") +
        ", byte $byte, bits %02X = %02X".format(mascara, valorPrendidas)

    companion object {
        fun de(c: Candidato) = ReglaLuces(c.id, c.byte, c.mascara, c.valorEncendidas)

        fun leer(texto: String?): ReglaLuces? {
            val p = texto?.split(':') ?: return null
            if (p.size != 4) return null
            return try {
                ReglaLuces(p[0], p[1].toInt(), p[2].toInt(16), p[3].toInt(16))
            } catch (_: NumberFormatException) {
                null
            }
        }
    }
}

/**
 * Decide cuándo avisar que vas rápido con las luces apagadas: cuando pasan [segundos]
 * seguidos por encima de [velocidadMinima] con las luces apagadas. Mientras siga igual,
 * repite el aviso cada [repetirCadaMs].
 *
 * Si no se pudo leer la velocidad o las luces, no avisa y vuelve a empezar la cuenta:
 * es preferible no avisar a avisar de más.
 */
class DetectorLuces(
    private val velocidadMinima: Int,
    private val segundos: Int,
    private val repetirCadaMs: Long = 60_000,
) {
    private var desde: Long? = null
    private var ultimoAviso: Long? = null

    /** @return true si hay que avisar ahora. */
    fun actualizar(ahoraMs: Long, velocidad: Int?, lucesPrendidas: Boolean?): Boolean {
        val enFalta = velocidad != null && lucesPrendidas != null &&
            velocidad >= velocidadMinima && !lucesPrendidas
        if (!enFalta) {
            desde = null
            ultimoAviso = null
            return false
        }
        val inicio = desde ?: ahoraMs.also { desde = it }
        if (ahoraMs - inicio < segundos * 1_000L) return false
        val ultimo = ultimoAviso
        if (ultimo != null && ahoraMs - ultimo < repetirCadaMs) return false
        ultimoAviso = ahoraMs
        return true
    }
}

/**
 * Lee el estado de las luces: escuchando un momento el mensaje de la regla, o
 * preguntándole al módulo si la regla es un dato de diagnóstico ("726/4022").
 */
class LectorLuces(
    private val transporte: TransporteElm,
    private val regla: ReglaLuces,
    /** Ver [ConsultaDiag]: false para adaptadores con el filtro de respuestas roto. */
    private val filtrar: Boolean = true,
) {
    /** true/false según las luces; null si no hubo respuesta. */
    fun leer(escuchaMs: Long = 400): Boolean? {
        ClaveDiag.separar(regla.id)?.let { (codigo, did) ->
            return ConsultaDiag(transporte, filtrar).usar {
                (leerDid(codigo, did) as? RespuestaDiag.Datos)?.let { regla.prendidas(it.bytes) }
            }
        }
        try {
            for (c in listOf("ATH1", "ATS1", "ATCAF0", "ATCRA ${regla.id}")) transporte.enviar(c)
            val tramas = MonitorCan.parsear(transporte.monitorear("ATMA", escuchaMs)).filter { it.id == regla.id }
            return tramas.lastOrNull()?.let { regla.prendidas(it.datos) }
        } finally {
            for (c in listOf("ATAR", "ATCAF1", "ATH0")) {
                try {
                    transporte.enviar(c)
                } catch (_: Exception) {
                }
            }
        }
    }
}
