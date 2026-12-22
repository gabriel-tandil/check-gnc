package ar.gncobd.core

/**
 * Un módulo del auto al que se le hacen consultas de diagnóstico (UDS): se le habla en
 * [codigo] y contesta en [codigo] + 8.
 */
data class ModuloDiag(val codigo: String, val nombre: String) {
    val respuesta: String get() = "%03X".format(codigo.toInt(16) + 8)

    override fun toString() = "$nombre ($codigo)"
}

/** Direcciones de diagnóstico habituales de los módulos Ford en la red del motor (HS-CAN). */
object ModulosFord {
    val TODOS = listOf(
        ModuloDiag("726", "Carrocería (BCM)"),
        ModuloDiag("720", "Tablero (IPC)"),
        ModuloDiag("7E0", "Motor (PCM)"),
        ModuloDiag("7E1", "Caja (TCM)"),
        ModuloDiag("760", "Frenos (ABS)"),
        ModuloDiag("730", "Dirección (PSCM)"),
        ModuloDiag("737", "Airbag (RCM)"),
        ModuloDiag("733", "Climatizador (HVAC)"),
        ModuloDiag("7D0", "SYNC (APIM)"),
    )

    /** Los módulos que pueden saber si las luces están prendidas. */
    val PARA_LUCES = setOf("726", "720", "7D0")

    /**
     * Rangos de datos (DIDs) que se prueban: en Ford, los propios de cada módulo
     * (entradas, interruptores, estados) suelen estar en 4000-4FFF y D000-DFFF.
     */
    val RANGOS = listOf(0x4000..0x4FFF, 0xD000..0xDFFF)

    fun nombre(codigo: String) = TODOS.firstOrNull { it.codigo == codigo }?.nombre ?: "Módulo $codigo"
}

sealed interface RespuestaDiag {
    data class Datos(val bytes: List<Int>) : RespuestaDiag
    data class Negativa(val codigo: Int) : RespuestaDiag
    data object Nada : RespuestaDiag
}

/** Arma los mensajes ISO-TP (de una o varias tramas) a partir de las tramas recibidas, con PCI. */
object IsoTp {
    fun mensajes(tramas: List<Trama>): List<List<Int>> {
        val salida = mutableListOf<List<Int>>()
        var largo = -1
        val datos = mutableListOf<Int>()
        fun cerrarLargo() {
            if (largo >= 0) salida += datos.take(largo).toList()
            largo = -1
            datos.clear()
        }
        for (t in tramas) {
            val pci = t.datos.firstOrNull() ?: continue
            when (pci shr 4) {
                0 -> {
                    cerrarLargo()
                    val n = pci and 0x0F
                    if (n > 0) salida += t.datos.drop(1).take(n)
                }
                1 -> {
                    cerrarLargo()
                    if (t.datos.size < 2) continue
                    largo = ((pci and 0x0F) shl 8) or t.datos[1]
                    datos += t.datos.drop(2)
                }
                2 -> if (largo >= 0) {
                    datos += t.datos.drop(1)
                    if (datos.size >= largo) cerrarLargo()
                }
            }
        }
        // Si faltaron tramas, queda lo que llegó.
        cerrarLargo()
        return salida
    }
}

/**
 * Consultas de diagnóstico a un módulo: solo lectura (servicio 22, leer un dato) y
 * "estoy presente" (3E). No cambia nada en el auto.
 *
 * Se usa dentro de [usar], que prepara el adaptador y lo deja como estaba.
 */
class ConsultaDiag(
    private val transporte: TransporteElm,
    /**
     * Si es false, no se le pone filtro de respuestas al adaptador (ATCRA): se acepta todo y
     * la app separa la respuesta del módulo. Para adaptadores con el filtro roto.
     */
    private var filtrar: Boolean = true,
) {
    private var modulo: String? = null
    private var rapidoAnda = true

    /** Módulos que contestaron solo sin el filtro, en [sondear]. */
    val contestanSinFiltro = mutableSetOf<String>()

    /** IDs de todas las tramas que llegaron (de cualquier módulo), para el registro. */
    val idsVistos = sortedSetOf<String>()

    fun <T> usar(bloque: ConsultaDiag.() -> T): T {
        try {
            // ATST 19: espera hasta 100 ms una respuesta; los módulos contestan en menos.
            for (c in listOf("ATH1", "ATS1", "ATCAF1", "ATST 19")) transporte.enviar(c)
            return bloque()
        } finally {
            modulo = null
            for (c in listOf("ATAR", "ATSH 7DF", "ATST 32", "ATH0")) {
                try {
                    transporte.enviar(c)
                } catch (_: Exception) {
                }
            }
        }
    }

    /**
     * Manda [pedido] (por ejemplo "22F190") al módulo [codigo].
     * @param rapido le pide al adaptador que no espere más respuestas después de la primera.
     */
    fun pedir(codigo: String, pedido: String, rapido: Boolean = false): RespuestaDiag {
        if (modulo != codigo) {
            transporte.enviar("ATSH $codigo")
            // "ATCRA" solo borra el filtro: llega todo.
            transporte.enviar(if (filtrar) "ATCRA ${respuestaDe(codigo)}" else "ATCRA")
            modulo = codigo
        }
        val usarRapido = rapido && rapidoAnda
        var texto = transporte.enviar(pedido + if (usarRapido) "1" else "", 2_000)
        if (usarRapido && texto.replace(">", "").trim() == "?") {
            // Adaptador que no entiende la cantidad de respuestas: sigue sin eso.
            rapidoAnda = false
            texto = transporte.enviar(pedido, 2_000)
        }
        MonitorCan.parsear(texto).mapTo(idsVistos) { it.id }
        var todos = IsoTp.mensajes(MonitorCan.parsear(texto).filter { it.id == respuestaDe(codigo) })
        if (todos.isNotEmpty() && todos.all { esperar(it) }) {
            // El módulo pidió tiempo (7F xx 78) y el adaptador dejó de escuchar: se repite
            // esperando más (SYNC es lento para algunos datos).
            transporte.enviar("ATST FF")
            try {
                texto = transporte.enviar(pedido, 5_000)
            } finally {
                transporte.enviar("ATST 19")
            }
            todos = IsoTp.mensajes(MonitorCan.parsear(texto).filter { it.id == respuestaDe(codigo) })
        }
        // 7F xx 78: "esperá, ya contesto". Cuenta la respuesta que viene después.
        val mensajes = todos.filterNot { esperar(it) }
        val m = mensajes.lastOrNull() ?: return RespuestaDiag.Nada
        val servicio = pedido.take(2).toInt(16)
        return when {
            m.isNotEmpty() && m[0] == servicio + 0x40 -> RespuestaDiag.Datos(m.drop(1))
            m.size >= 3 && m[0] == 0x7F -> RespuestaDiag.Negativa(m[2])
            else -> RespuestaDiag.Nada
        }
    }

    /** Lee el dato [did] del módulo: devuelve solo los bytes del valor. */
    fun leerDid(codigo: String, did: Int, rapido: Boolean = false): RespuestaDiag {
        val r = pedir(codigo, "22%04X".format(did), rapido)
        if (r !is RespuestaDiag.Datos) return r
        val b = r.bytes
        return if (b.size >= 2 && ((b[0] shl 8) or b[1]) == did) RespuestaDiag.Datos(b.drop(2)) else RespuestaDiag.Nada
    }

    /** Pregunta a cada módulo si está: cualquier respuesta, aunque sea negativa, cuenta. */
    fun sondear(modulos: List<ModuloDiag> = ModulosFord.TODOS): Map<ModuloDiag, Boolean> {
        fun contesta(m: ModuloDiag) =
            leerDid(m.codigo, 0xF190) != RespuestaDiag.Nada || pedir(m.codigo, "3E00") != RespuestaDiag.Nada
        val r = modulos.associateWith { contesta(it) }.toMutableMap()
        if (!filtrar) return r
        // Los que no contestaron se prueban de nuevo sin filtro de respuestas.
        filtrar = false
        try {
            for (m in modulos.filter { r[it] == false }) {
                modulo = null
                if (contesta(m)) {
                    r[m] = true
                    contestanSinFiltro += m.codigo
                }
            }
        } finally {
            filtrar = true
            modulo = null
        }
        return r
    }

    /**
     * Prueba todos los datos de [rangos] en el módulo y devuelve los que contesta.
     * @param avance se llama cada tanto con (probados, total, encontrados); si devuelve
     *   false, se corta la búsqueda y se devuelve lo encontrado hasta ahí.
     */
    fun buscarDids(
        codigo: String,
        rangos: List<IntRange> = ModulosFord.RANGOS,
        avance: (Int, Int, List<Int>) -> Boolean = { _, _, _ -> true },
    ): List<Int> {
        val total = rangos.sumOf { it.count() }
        val encontrados = mutableListOf<Int>()
        var hechos = 0
        for (rango in rangos) {
            for (did in rango) {
                if (leerDid(codigo, did, rapido = true) is RespuestaDiag.Datos) encontrados += did
                hechos++
                if (hechos % 32 == 0 && !avance(hechos, total, encontrados)) return encontrados
            }
        }
        avance(hechos, total, encontrados)
        return encontrados
    }

    /**
     * Lee los datos [claves] ("726/4022") y los devuelve como si fueran tramas, para
     * analizarlos junto con lo grabado en la red.
     */
    fun leerTodos(claves: List<String>): List<Trama> = claves.mapNotNull { clave ->
        val (codigo, did) = ClaveDiag.separar(clave) ?: return@mapNotNull null
        (leerDid(codigo, did) as? RespuestaDiag.Datos)?.let { Trama(clave, it.bytes) }
    }

    private fun esperar(m: List<Int>) = m.size >= 3 && m[0] == 0x7F && m[2] == 0x78

    private fun respuestaDe(codigo: String) = "%03X".format(codigo.toInt(16) + 8)
}

/** Clave de un dato de diagnóstico: módulo y número de dato, por ejemplo "726/4022". */
object ClaveDiag {
    fun de(codigo: String, did: Int) = "%s/%04X".format(codigo, did)

    fun separar(clave: String): Pair<String, Int>? {
        val p = clave.split('/')
        if (p.size != 2) return null
        return p[1].toIntOrNull(16)?.let { p[0] to it }
    }

    fun esDiag(id: String) = '/' in id
}
