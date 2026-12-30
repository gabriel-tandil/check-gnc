package ar.gncobd.core

/**
 * Canal de texto con el ELM327: manda un comando y devuelve todo lo recibido
 * hasta el prompt '>' (sin incluirlo). Lo implementa la app con Bluetooth.
 */
interface TransporteElm {
    fun enviar(comando: String, timeoutMs: Long = 5_000): String

}

/** Condiciones guardadas por la computadora al detectar [codigo] (ver [SesionElm.leerCuadroCongelado]). */
data class CuadroCongelado(
    val codigo: String,
    val rpm: Int?,
    val velocidad: Int?,
    val carga: Int?,
    val temperatura: Int?,
    val presionAdmision: Int?,
    val mezcla: AjusteMezcla,
)

/** Resultado de una revisión completa. */
data class Revision(
    val confirmados: List<String>,
    val pendientes: List<String>,
    val decision: Decision,
    /** true si se mandó el borrado (modo 04) y el adaptador lo aceptó. */
    val borrado: Boolean = false,
    /** Códigos confirmados que siguen presentes después de borrar (debería estar vacío). */
    val despuesDeBorrar: List<String> = emptyList(),
    /** Códigos pendientes leídos después de borrar (informativo). */
    val pendientesDespues: List<String> = emptyList(),
    /**
     * true si había que borrar solo pendientes del GNC y se dejó para el próximo viaje
     * (ver [SesionElm.revisar], borrarPendientes).
     */
    val postergado: Boolean = false,
    /**
     * true si el auto no contestó alguno de los pedidos de códigos (pasa recién arrancado): que no
     * haya fallas no es seguro. Solo con CAN, donde sin códigos contesta "43 00" / "47 00".
     */
    val incompleta: Boolean = false,
)

/**
 * Envuelve un transporte y anota cada comando, su respuesta y cuánto tardó,
 * para el registro técnico que se comparte desde la app.
 */
class TransporteRegistrado(
    private val transporte: TransporteElm,
    private val reloj: () -> Long = System::currentTimeMillis,
    private val anotar: (String) -> Unit,
) : TransporteElm {
    override fun enviar(comando: String, timeoutMs: Long): String {
        val inicio = reloj()
        try {
            val r = transporte.enviar(comando, timeoutMs)
            val limpio = if (comando == "0902") {
                // El VIN completo identifica al auto: el registro se comparte, así que va sin el número de serie.
                Vin.deRespuesta(r)?.let { "VIN ${Vin.parcial(it)}… (sin el número de serie)" } ?: "sin VIN"
            } else {
                r.split('\r', '\n').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" | ")
            }
            anotar("> $comando  < $limpio  (${reloj() - inicio} ms)")
            return r
        } catch (e: Exception) {
            anotar("> $comando  ✗ ${e.javaClass.simpleName}: ${e.message}  (${reloj() - inicio} ms)")
            throw e
        }
    }

}

/** Diálogo OBD-II con el ELM327: inicialización, lectura y borrado de códigos. */
class SesionElm(
    private val transporte: TransporteElm,
    private val esperar: (Long) -> Unit = { Thread.sleep(it) },
) {
    /** Protocolo detectado por el ELM327 (ATDPN); null si todavía no se inicializó. */
    var protocolo: Int? = null
        private set

    /** Versión que informa el adaptador al reiniciarse, por ejemplo "ELM327 v1.5". */
    var version: String = ""
        private set

    private val esCan: Boolean? get() = protocolo?.let { it in 6..9 }

    /** Respuesta a 0100 al inicializar: dice qué PID soporta la computadora. */
    private var respuesta0100: String = ""

    /**
     * Reinicia y configura el adaptador, y busca el protocolo del auto.
     * @throws ObdException si la computadora del auto no responde (contacto apagado).
     */
    fun inicializar(protocoloConocido: Int? = null) {
        version = transporte.enviar("ATZ", 8_000).split('\r', '\n').map { it.trim() }
            .lastOrNull { it.contains("ELM", ignoreCase = true) } ?: ""
        for (c in listOf("ATE0", "ATL0", "ATS1", "ATH0", "ATAT1")) {
            transporte.enviar(c)
        }
        // Con el protocolo de la conexión anterior no hace falta recorrerlos todos (puede tardar
        // 15 s o más). Se fija ese ("ATSPh"); si el auto no contesta así, búsqueda normal.
        // No "ATSPAh" (probar primero h y seguir buscando): un clon v2.1 lo tomó como el
        // protocolo A y quedó en un estado raro (ATDPN "A", respuestas con relleno, VIN ilegible).
        val r = protocoloConocido?.takeIf { it in 1..0xC }?.let { conProtocolo(it) }
            ?: run {
                transporte.enviar("ATSP0")
                // La primera consulta dispara la búsqueda automática del protocolo ("SEARCHING...").
                transporte.enviar("0100", 15_000)
            }
        RespuestaObd.verificarError(r)
        respuesta0100 = r
        if (!RespuestaObd.esPositiva(r, 0x41)) {
            throw ObdException("La computadora del auto no responde (¿contacto apagado?)")
        }
        protocolo = leerProtocolo()
    }

    /** La respuesta a 0100 con el protocolo [p] fijo, o null si así no contesta. */
    private fun conProtocolo(p: Int): String? {
        if (transporte.enviar("ATSP%X".format(p)).contains('?')) return null
        val r = transporte.enviar("0100", 5_000)
        val anda = try {
            RespuestaObd.verificarError(r)
            RespuestaObd.esPositiva(r, 0x41)
        } catch (e: ObdException) {
            false
        }
        return r.takeIf { anda }
    }

    private fun leerProtocolo(): Int? {
        val linea = RespuestaObd.lineas(transporte.enviar("ATDPN")).lastOrNull() ?: return null
        // "A6" = automático, protocolo 6.
        return linea.removePrefix("A").takeLast(1).toIntOrNull(16)
    }

    /** Datos de un PID del modo 01 (sin el 41 ni el número de PID), o null si no contestó. */
    fun leerPid(pid: Int): List<Int>? = try {
        RespuestaObd.mensajes(transporte.enviar("01%02X".format(pid), 5_000))
            .firstOrNull { it.size >= 2 && it[0] == 0x41 && it[1] == pid }?.drop(2)
    } catch (e: ObdException) {
        null
    }

    /**
     * Datos del adaptador y del auto para el registro (ver [InfoAuto]). Lo que no contesta
     * queda en null; nunca corta la conexión.
     */
    fun leerInfo(): InfoAuto {
        fun pedir(comando: String, timeoutMs: Long = 5_000): String? = try {
            transporte.enviar(comando, timeoutMs)
        } catch (e: ObdException) {
            null
        }
        fun texto(comando: String): String? = pedir(comando)
            ?.let { RespuestaObd.lineas(it).lastOrNull() }
            ?.takeIf { it != "?" && it != "NODATA" }
        // Las respuestas de texto del adaptador sin los espacios que quita [RespuestaObd.lineas].
        fun textoConEspacios(comando: String): String? = pedir(comando)
            ?.split('\r', '\n')?.map { it.replace(">", "").trim() }
            ?.lastOrNull { it.isNotEmpty() && it != comando }
            ?.takeIf { it != "?" && !it.equals("NO DATA", ignoreCase = true) }
        return InfoAuto(
            version = textoConEspacios("ATI"),
            descripcion = textoConEspacios("AT@1"),
            voltaje = texto("ATRV"),
            protocolo = textoConEspacios("ATDP"),
            vinParcial = pedir("0902", 10_000)?.let { Vin.deRespuesta(it) }?.let { Vin.parcial(it) },
            computadora = pedir("090A", 10_000)?.let { Vin.texto09(it, 0x0A) },
            pidsSoportados = pidsSoportados(respuesta0100),
        )
    }

    /** Velocidad en km/h (PID 0D), o null si no contestó. */
    fun leerVelocidad(): Int? = leerPid(0x0D)?.firstOrNull()

    /** RPM del motor (PID 0C), o null si no contestó. */
    fun leerRpm(): Int? = leerPid(0x0C)?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 4 }

    /** Corrección de mezcla del banco 1 (PIDs 06 y 07). Ver [AjusteMezcla]. */
    fun leerAjusteMezcla(): AjusteMezcla = AjusteMezcla(
        leerPid(0x06)?.firstOrNull()?.let(AjusteMezcla::porcentaje),
        leerPid(0x07)?.firstOrNull()?.let(AjusteMezcla::porcentaje),
    )

    /**
     * La computadora está regulando la mezcla con la sonda (PID 03: 2, o 16 si además hay una falla
     * en otra sonda). Con el motor frío, al acelerar a fondo o en una desaceleración no lo hace, y la
     * corrección de corto plazo no dice nada. false también si el auto no lo informa.
     */
    fun enLazoCerrado(): Boolean = leerPid(0x03)?.firstOrNull().let { it == 2 || it == 16 }

    /** Carga calculada del motor en % (PID 04), o null si no contestó. */
    fun leerCarga(): Int? = leerPid(0x04)?.firstOrNull()?.let { it * 100 / 255 }

    /** Presión absoluta en la admisión en kPa (PID 0B), o null si no contestó. */
    fun leerPresionAdmision(): Int? = leerPid(0x0B)?.firstOrNull()

    /** Temperatura del aire de admisión en °C (PID 0F), o null si no contestó. */
    fun leerTemperaturaAdmision(): Int? = leerPid(0x0F)?.firstOrNull()?.let { it - 40 }

    /**
     * Las condiciones que guardó la computadora al detectar la falla (cuadro congelado, modo 02), o
     * null si no guardó ninguna. El borrado las elimina: hay que leerlas antes.
     */
    fun leerCuadroCongelado(): CuadroCongelado? {
        val codigo = leerCongelado(0x02)?.takeIf { it.size >= 2 }?.let { Dtc.decodificar(it[0], it[1]) } ?: return null
        return CuadroCongelado(
            codigo = codigo,
            rpm = leerCongelado(0x0C)?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 4 },
            velocidad = leerCongelado(0x0D)?.firstOrNull(),
            carga = leerCongelado(0x04)?.firstOrNull()?.let { it * 100 / 255 },
            temperatura = leerCongelado(0x05)?.firstOrNull()?.let { it - 40 },
            presionAdmision = leerCongelado(0x0B)?.firstOrNull(),
            mezcla = AjusteMezcla(
                leerCongelado(0x06)?.firstOrNull()?.let(AjusteMezcla::porcentaje),
                leerCongelado(0x07)?.firstOrNull()?.let(AjusteMezcla::porcentaje),
            ),
        )
    }

    /** Datos de un PID del cuadro congelado 0 (sin el 42, el PID ni el número de cuadro), o null. */
    private fun leerCongelado(pid: Int): List<Int>? = try {
        RespuestaObd.mensajes(transporte.enviar("02%02X00".format(pid), 5_000))
            .firstOrNull { it.size >= 4 && it[0] == 0x42 && it[1] == pid }?.drop(3)
    } catch (e: ObdException) {
        null
    }

    /** Temperatura del líquido refrigerante en °C (PID 05), o null si no contestó. */
    fun leerTemperatura(): Int? = leerPid(0x05)?.firstOrNull()?.let { it - 40 }

    /** Códigos confirmados (modo 03): son los que prenden la luz de Check Engine. */
    fun leerConfirmados(): List<String> = RespuestaObd.codigos(pedirCodigos("03"), 0x43, esCan)

    /** Códigos pendientes (modo 07): detectados una vez, todavía no confirmados. */
    fun leerPendientes(): List<String> = RespuestaObd.codigos(pedirCodigos("07"), 0x47, esCan)

    /**
     * Con CAN, sin códigos el auto contesta "43 00"; un "NO DATA" suelto es que no llegó la
     * respuesta (pasa de vez en cuando): se pregunta otra vez. Si sigue, se toma como sin códigos
     * (hay computadoras viejas que contestan así).
     */
    private fun pedirCodigos(modo: String): String {
        val r = transporte.enviar(modo, 10_000)
        if (!r.contains("NO DATA", ignoreCase = true)) return r
        val otra = transporte.enviar(modo, 10_000)
        if (esCan == true && otra.contains("NO DATA", ignoreCase = true)) sinRespuesta = true
        return otra
    }

    /** En la revisión en curso, algún pedido de códigos quedó sin respuesta (ver [Revision.incompleta]). */
    private var sinRespuesta = false

    /**
     * Borra TODOS los códigos y apaga el Check Engine (modo 04). OBD-II no permite
     * borrar uno solo. También reinicia los monitores de preparación (readiness).
     */
    fun borrarCodigos(): Boolean = RespuestaObd.esPositiva(transporte.enviar("04", 10_000), 0x44)

    /**
     * Lee los códigos y, si todos los confirmados son conocidos, los borra.
     * Si hay alguno desconocido, no borra nada.
     */
    fun revisar(
        conocidos: Set<String>,
        permitirBorrar: Boolean = true,
        borrarPendientes: Boolean = true,
        antesDeBorrar: () -> Unit = {},
    ): Revision {
        sinRespuesta = false
        val confirmados = leerConfirmados()
        val pendientes = leerPendientesSinFallar()
        val incompleta = sinRespuesta
        val decision = Politica.decidir(confirmados, pendientes, conocidos)
        if (decision !is Decision.BorrarConocidas || !permitirBorrar) {
            return Revision(confirmados, pendientes, decision, incompleta = incompleta)
        }
        // Solo pendientes (la luz apagada): un pendiente no llega a prender la luz en el mismo
        // viaje, así que se puede dejar para la primera revisión del viaje siguiente.
        if (confirmados.isEmpty() && !borrarPendientes) {
            return Revision(confirmados, pendientes, decision, postergado = true)
        }
        antesDeBorrar()
        val aceptado = borrarCodigos()
        esperar(1_000)
        if (!aceptado) return Revision(confirmados, pendientes, decision, false, confirmados, pendientes)
        return Revision(confirmados, pendientes, decision, true, leerConfirmados(), leerPendientesSinFallar())
    }

    /** Hay ECU que no aceptan el modo 07; no es motivo para cortar la revisión. */
    private fun leerPendientesSinFallar(): List<String> = try {
        leerPendientes()
    } catch (e: ObdException) {
        emptyList()
    }

    /** Borrado manual pedido por el usuario aunque haya códigos desconocidos. */
    fun borrarYVerificar(): Pair<Boolean, List<String>> {
        val aceptado = borrarCodigos()
        esperar(1_000)
        return aceptado to leerConfirmados()
    }
}
