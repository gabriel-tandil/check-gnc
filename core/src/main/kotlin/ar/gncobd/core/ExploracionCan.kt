package ar.gncobd.core

/** Un mensaje visto en la red CAN: identificador (hex, sin espacios) y bytes de datos. */
data class Trama(val id: String, val datos: List<Int>)

/** Tramas grabadas en un momento, agrupadas por identificador. */
data class Captura(val tramas: Map<String, List<List<Int>>>) {
    val ids: Set<String> get() = tramas.keys

    companion object {
        fun de(tramas: List<Trama>) = Captura(tramas.groupBy({ it.id }, { it.datos }))
    }
}

/**
 * Bits de un mensaje que cambian siempre igual con las luces: en todas las grabaciones con
 * luces apagadas valen lo mismo, y en todas las con luces bajas valen otra cosa.
 *
 * @param byte posición del byte dentro de los datos (desde 0).
 * @param mascara bits que cambian.
 * @param valorEncendidas valor de esos bits con las luces bajas prendidas.
 */
data class Candidato(
    val id: String,
    val byte: Int,
    val mascara: Int,
    val valorEncendidas: Int,
    val tramasApagadas: Int,
    val tramasEncendidas: Int,
    /** Cuántas grabaciones distintas de cada caso lo confirman. */
    val grabacionesApagadas: Int = 1,
    val grabacionesEncendidas: Int = 1,
) {
    /** Visto igual en al menos dos grabaciones de cada caso: recién ahí se puede usar para el aviso. */
    val confiable: Boolean get() = grabacionesApagadas >= 2 && grabacionesEncendidas >= 2

    fun luzEncendida(datos: List<Int>): Boolean? =
        datos.getOrNull(byte)?.let { (it and mascara) == valorEncendidas }

    override fun toString() =
        "ID $id, byte $byte, bits %02X: luces bajas = %02X (%d grabaciones apagadas, %d encendidas; %d y %d tramas)"
            .format(mascara, valorEncendidas, grabacionesApagadas, grabacionesEncendidas, tramasApagadas, tramasEncendidas)
}

/** Lectura de la salida del modo monitor del ELM327 (ATMA) con encabezados (ATH1) y espacios (ATS1). */
object MonitorCan {
    // 11 bits: "3B3 40 00 00 00 00 00 00 00"; 29 bits: "18 DA F1 10 03 41 0D 00".
    private val CORTO = Regex("^([0-9A-F]{3}) ((?:[0-9A-F]{2} ?){0,8})$")
    private val LARGO = Regex("^([0-9A-F]{2}) ([0-9A-F]{2}) ([0-9A-F]{2}) ([0-9A-F]{2}) ((?:[0-9A-F]{2} ?){0,8})$")

    fun parsear(texto: String): List<Trama> =
        texto.uppercase().split('\r', '\n').mapNotNull { linea ->
            val l = linea.trim().replace(">", "").trim()
            CORTO.matchEntire(l)?.let { m -> Trama(m.groupValues[1], bytes(m.groupValues[2])) }
                ?: LARGO.matchEntire(l)?.let { m ->
                    Trama(m.groupValues.subList(1, 5).joinToString(""), bytes(m.groupValues[5]))
                }
        }

    private fun bytes(texto: String) = texto.trim().split(' ').filter { it.isNotEmpty() }.map { it.toInt(16) }
}

object AnalisisLuces {
    /** Un byte que toma más valores distintos que esto en una sola grabación es un contador o una medición. */
    private const val MAXIMO_VALORES = 4

    /**
     * Compara grabaciones con luces apagadas y con luces bajas, y devuelve los bits que
     * cambian de forma consistente. Primero los más confiables: los que aparecen en más
     * grabaciones y cambian menos bits.
     *
     * Descarta los bits que cambian solos: los que varían dentro de una misma grabación
     * (en cualquiera, también en [otras], las automáticas) y los bytes enteros que se
     * comportan como contadores. Un contador puede parecer un dato de las luces si en una
     * grabación justo estaba abajo de 80 y en la otra arriba.
     */
    fun candidatos(
        apagadas: List<Captura>,
        encendidas: List<Captura>,
        otras: List<Captura> = emptyList(),
    ): List<Candidato> {
        if (apagadas.isEmpty() || encendidas.isEmpty()) return emptyList()
        // Solo IDs presentes en todas las grabaciones: un mensaje que a veces no se ve no sirve para avisar.
        val ids = (apagadas + encendidas).map { it.ids }.reduce { a, b -> a intersect b }
        val todas = apagadas + encendidas + otras
        val resultado = mutableListOf<Candidato>()
        for (id in ids.sorted()) {
            val a = apagadas.flatMap { it.tramas[id].orEmpty() }
            val e = encendidas.flatMap { it.tramas[id].orEmpty() }
            val largo = (a + e).minOf { it.size }
            for (i in 0 until largo) {
                val va = a.map { it[i] }
                val ve = e.map { it[i] }
                // Bits constantes dentro de cada grupo: AND y OR coinciden en esos bits.
                val constA = (va.reduce(Int::and) xor va.reduce(Int::or)).inv() and 0xFF
                val constE = (ve.reduce(Int::and) xor ve.reduce(Int::or)).inv() and 0xFF
                val distintos = (va[0] xor ve[0]) and 0xFF
                // Un dato de diagnóstico se lee pocas veces por grabación: si entre todas las
                // grabaciones tomó muchos valores, es una medición (combustible, temperatura).
                if (ClaveDiag.esDiag(id) && todas.flatMap { c -> c.tramas[id].orEmpty().mapNotNull { it.getOrNull(i) } }
                        .distinct().size > MAXIMO_VALORES
                ) {
                    continue
                }
                val mascara = constA and constE and distintos and ruido(todas, id, i).inv() and 0xFF
                if (mascara != 0) {
                    resultado += Candidato(
                        id, i, mascara, ve[0] and mascara, a.size, e.size,
                        apagadas.size, encendidas.size,
                    )
                }
            }
        }
        return resultado.sortedWith(
            compareByDescending<Candidato> { minOf(it.grabacionesApagadas, it.grabacionesEncendidas) }
                .thenBy { Integer.bitCount(it.mascara) }
                .thenByDescending { minOf(it.tramasApagadas, it.tramasEncendidas) },
        )
    }

    /**
     * Las grabaciones están alternadas: hay alguna con luces prendidas después de una con
     * luces apagadas y al revés. Si no, un valor que sube solo con el tiempo (el
     * odómetro, un reloj) puede parecer que sigue a las luces.
     *
     * @param enOrden si cada grabación (en orden de tiempo) tenía las luces prendidas.
     */
    fun alternadas(enOrden: List<Boolean>): Boolean {
        val pares = enOrden.zipWithNext()
        return pares.any { (a, b) -> !a && b } && pares.any { (a, b) -> a && !b }
    }

    /** Bits del byte [i] del mensaje [id] que cambian solos dentro de alguna grabación. */
    fun ruido(capturas: List<Captura>, id: String, i: Int): Int {
        var bits = 0
        for (c in capturas) {
            val valores = c.tramas[id].orEmpty().mapNotNull { it.getOrNull(i) }
            if (valores.isEmpty()) continue
            if (valores.distinct().size > MAXIMO_VALORES) return 0xFF
            bits = bits or (valores.reduce(Int::and) xor valores.reduce(Int::or))
        }
        return bits and 0xFF
    }
}

/**
 * Graba el tráfico de la red CAN con el ELM327 sin mandar nada al auto: el modo monitor
 * del ELM327 solo escucha.
 */
class ExploradorCan(private val transporte: TransporteElm) {
    /**
     * Primero escucha todo un rato para ver qué IDs circulan; después escucha cada ID por
     * separado (con filtro), porque un adaptador barato no da abasto con todo junto.
     */
    fun barrido(descubrimientoMs: Long = 1_500, porIdMs: Long = 450, maxIds: Int = 80): Captura {
        try {
            for (c in listOf("ATH1", "ATS1", "ATCAF0")) transporte.enviar(c)
            val vistas = mutableListOf<Trama>()
            repeat(2) { vistas += MonitorCan.parsear(transporte.monitorear("ATMA", descubrimientoMs)) }
            val ids = vistas.groupingBy { it.id }.eachCount().entries
                .sortedByDescending { it.value }.map { it.key }.take(maxIds)

            val tramas = mutableListOf<Trama>()
            for (id in ids) {
                transporte.enviar("ATCRA $id")
                tramas += MonitorCan.parsear(transporte.monitorear("ATMA", porIdMs)).filter { it.id == id }
            }
            // IDs que no se volvieron a ver con filtro: quedan con lo del descubrimiento.
            val faltantes = ids.toSet() - tramas.map { it.id }.toSet()
            tramas += vistas.filter { it.id in faltantes }
            return Captura.de(tramas)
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
