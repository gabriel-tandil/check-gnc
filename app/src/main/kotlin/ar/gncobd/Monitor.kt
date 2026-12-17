package ar.gncobd

import android.content.Context
import android.os.PowerManager
import ar.gncobd.core.AnalisisLuces
import ar.gncobd.core.Candidato
import ar.gncobd.core.Decision
import ar.gncobd.core.ExploradorCan
import ar.gncobd.core.Dtc
import ar.gncobd.core.ObdException
import ar.gncobd.core.SesionElm
import ar.gncobd.core.TransporteRegistrado
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

data class Estado(
    val revisando: Boolean = false,
    val ultimaRevision: Long? = null,
    val mensaje: String = "Todavía no se revisó",
    val confirmados: List<String> = emptyList(),
    val pendientes: List<String> = emptyList(),
    val desconocidas: List<String> = emptyList(),
)

/** Resumen de las grabaciones para encontrar el dato de las luces. */
data class EstadoExploracion(
    val apagadas: Int = 0,
    val bajas: Int = 0,
    val autoApagadas: Int = 0,
    val autoEncendidas: Int = 0,
    /** Bits que siguen a las luces en todas las grabaciones (perilla y automático): los que sirven. */
    val candidatos: List<Candidato> = emptyList(),
    /** Bits que cambian con la perilla (apagado/bajas) pero no siguen al automático. */
    val soloPerilla: List<Candidato> = emptyList(),
) {
    val sinLuz get() = apagadas + autoApagadas
    val conLuz get() = bajas + autoEncendidas
}

/** Estado compartido entre la pantalla y el servicio, y la revisión en sí. */
object Monitor {
    private lateinit var almacen: Almacen
    private val candado = Mutex()

    private val _estado = MutableStateFlow(Estado())
    val estado: StateFlow<Estado> = _estado.asStateFlow()

    private val _ajustes = MutableStateFlow(Ajustes())
    val ajustes: StateFlow<Ajustes> = _ajustes.asStateFlow()

    private val _exploracion = MutableStateFlow(EstadoExploracion())
    val exploracion: StateFlow<EstadoExploracion> = _exploracion.asStateFlow()

    private val _historial = MutableStateFlow<List<Evento>>(emptyList())
    val historial: StateFlow<List<Evento>> = _historial.asStateFlow()

    @Synchronized
    fun iniciar(context: Context) {
        if (::almacen.isInitialized) return
        almacen = Almacen(context.applicationContext)
        _ajustes.value = almacen.leerAjustes()
        _historial.value = almacen.leerHistorial()
        recalcularExploracion()
        _estado.update { it.copy(desconocidas = almacen.ultimasDesconocidas.sorted()) }
        Notificaciones.crearCanales(context)
    }

    fun cambiarAjustes(cambio: (Ajustes) -> Ajustes) {
        val nuevos = _ajustes.updateAndGet(cambio)
        almacen.guardarAjustes(nuevos)
    }

    fun agregarConocido(codigo: String) {
        if (codigo in _ajustes.value.conocidos) return // Doble toque: ya estaba marcado.
        cambiarAjustes { it.copy(conocidos = it.conocidos + codigo) }
        // Si era una de las desconocidas, deja de serlo.
        _estado.update { it.copy(desconocidas = it.desconocidas - codigo) }
        almacen.ultimasDesconocidas = almacen.ultimasDesconocidas - codigo
        registrar(TipoEvento.INFO, listOf(codigo), "Marcado como falla conocida del GNC")
    }

    fun quitarConocido(codigo: String) = cambiarAjustes { it.copy(conocidos = it.conocidos - codigo) }

    /** Anota una línea en el registro técnico (conexiones, comandos, eventos del servicio). */
    fun tecnico(linea: String) = almacen.anotarTecnico(linea)

    fun leerTecnico(): String = almacen.leerTecnico()

    fun vaciarHistorial() {
        almacen.vaciarHistorial()
        _historial.value = emptyList()
    }

    /**
     * Se conecta al adaptador y revisa los códigos.
     * @param motivo por qué se revisa (para el registro técnico).
     * @param borrarTodo true para el borrado manual: borra aunque haya fallas desconocidas.
     * @param grabarLuces si no es null, en lugar de revisar códigos hace una grabación guiada
     *   de la red con esa etiqueta (por ejemplo [Grabacion.APAGADAS] o [Grabacion.AUTO_ENCENDIDAS]).
     * @return true si el auto contestó; false si no se pudo conectar o el auto no respondió.
     */
    suspend fun revisar(
        context: Context,
        motivo: String,
        borrarTodo: Boolean = false,
        grabarLuces: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        candado.withLock {
            val ajustes = _ajustes.value
            val direccion = ajustes.direccionAdaptador
            val extra = when {
                grabarLuces != null -> " grabación guiada $grabarLuces"
                borrarTodo -> " con borrado manual"
                else -> ""
            }
            tecnico("=== Revisión ($motivo)$extra ===")
            if (direccion == null) {
                tecnico("Sin adaptador elegido")
                _estado.update { it.copy(mensaje = "Elegí el adaptador OBD en la lista") }
                return@withLock false
            }
            val inicio = System.currentTimeMillis()
            _estado.update { it.copy(revisando = true, mensaje = "Conectando con el adaptador…") }
            val pm = context.getSystemService(PowerManager::class.java)
            val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gncobd:revision")
            wakeLock.acquire(2 * 60_000L)
            try {
                TransporteBluetooth.conectar(context, direccion).use { t ->
                    tecnico("Conectado al adaptador en ${System.currentTimeMillis() - inicio} ms")
                    _estado.update { it.copy(mensaje = "Consultando al auto…") }
                    val sesion = SesionElm(TransporteRegistrado(t) { tecnico(it) })
                    sesion.inicializar()
                    tecnico("Adaptador: ${sesion.version.ifEmpty { "?" }}, protocolo ${sesion.protocolo ?: "?"}")
                    when {
                        grabarLuces != null -> grabar(sesion, t, grabarLuces)
                        borrarTodo -> borrarManual(context, sesion)
                        else -> {
                            revisarYActuar(context, sesion, ajustes.conocidos)
                            if (_ajustes.value.exploracionActiva) {
                                // Que una falla de la exploración no afecte el resultado de la revisión.
                                try {
                                    grabar(sesion, t, Grabacion.AUTOMATICA)
                                } catch (e: Exception) {
                                    tecnico("Exploración: ${e.javaClass.simpleName}: ${e.message}")
                                }
                            }
                        }
                    }
                }
                true
            } catch (e: ObdException) {
                terminar("El auto no responde (¿contacto apagado?): ${e.message}")
                false
            } catch (e: IOException) {
                val causa = e.cause?.let { " (${it.javaClass.simpleName}: ${it.message})" } ?: ""
                tecnico("Error de conexión: ${e.message}$causa")
                terminar("Adaptador no disponible: ${e.message}")
                false
            } catch (e: SecurityException) {
                terminar("Falta el permiso de Bluetooth: abrí la app y aceptalo")
                false
            } catch (e: Exception) {
                // Cualquier otra cosa inesperada: que no tire abajo el servicio y quede registrada.
                tecnico("Error inesperado: ${e.javaClass.name}: ${e.message}\n" + e.stackTraceToString().take(2000))
                terminar("Error inesperado: ${e.message}")
                false
            } finally {
                tecnico("Resultado: ${_estado.value.mensaje} (${System.currentTimeMillis() - inicio} ms en total)")
                if (wakeLock.isHeld) wakeLock.release()
                _estado.update { it.copy(revisando = false) }
            }
        }
    }

    /** Graba el tráfico de la red CAN, con la velocidad y las RPM de ese momento. */
    private fun grabar(sesion: SesionElm, transporte: ar.gncobd.core.TransporteElm, etiqueta: String) {
        val guiada = etiqueta != Grabacion.AUTOMATICA
        if (guiada) _estado.update { it.copy(mensaje = "Grabando la red del auto… no toques las luces") }
        val velocidad = sesion.leerVelocidad()
        val rpm = sesion.leerRpm()
        val captura = ExploradorCan(TransporteRegistrado(transporte) { tecnico(it) }).barrido()
        almacen.agregarGrabacion(Grabacion(System.currentTimeMillis(), etiqueta, captura, velocidad, rpm))
        tecnico("Exploración ($etiqueta): ${captura.ids.size} IDs, velocidad ${velocidad ?: "?"} km/h, ${rpm ?: "?"} rpm")
        if (guiada) {
            recalcularExploracion()
            terminar("Grabación (${Grabacion.descripcion(etiqueta)}) guardada: ${captura.ids.size} mensajes distintos en la red")
        }
    }

    private fun recalcularExploracion() {
        val guiadas = almacen.leerGrabaciones(soloGuiadas = true)
        fun de(etiqueta: String) = guiadas.filter { it.etiqueta == etiqueta }.map { it.captura }
        val apagadas = de(Grabacion.APAGADAS)
        val bajas = de(Grabacion.BAJAS)
        val autoApagadas = de(Grabacion.AUTO_APAGADAS)
        val autoEncendidas = de(Grabacion.AUTO_ENCENDIDAS)
        val todos = AnalisisLuces.candidatos(apagadas + autoApagadas, bajas + autoEncendidas)
        val hayAuto = autoApagadas.isNotEmpty() || autoEncendidas.isNotEmpty()
        val perilla = if (hayAuto) AnalisisLuces.candidatos(apagadas, bajas) else emptyList()
        val claves = todos.map { Triple(it.id, it.byte, it.mascara) }.toSet()
        _exploracion.value = EstadoExploracion(
            apagadas.size, bajas.size, autoApagadas.size, autoEncendidas.size,
            todos, perilla.filter { Triple(it.id, it.byte, it.mascara) !in claves },
        )
    }

    fun borrarGrabaciones() {
        almacen.borrarGrabaciones()
        _exploracion.value = EstadoExploracion()
    }

    fun archivoExploracion() = almacen.archivoExploracion()

    private fun revisarYActuar(context: Context, sesion: SesionElm, conocidos: Set<String>) {
        val r = sesion.revisar(conocidos)
        when (val d = r.decision) {
            is Decision.SinFallas -> {
                almacen.ultimasDesconocidas = emptySet()
                terminar("Sin fallas", r.confirmados, r.pendientes, emptyList())
            }

            is Decision.BorrarConocidas -> {
                almacen.ultimasDesconocidas = emptySet()
                when {
                    r.borrado && r.despuesDeBorrar.isEmpty() -> {
                        val txt = if (r.confirmados.isEmpty()) {
                            "Se borró antes de que se prenda el Check Engine (estaba pendiente)"
                        } else {
                            "Se borró y se apagó el Check Engine"
                        }
                        registrar(TipoEvento.BORRADO, d.codigos, txt)
                        Notificaciones.borrado(context, d.codigos)
                        terminar("Se borró ${d.codigos.joinToString()}", emptyList(), r.pendientesDespues, emptyList())
                    }

                    r.borrado -> {
                        val txt = "Se mandó el borrado pero siguen: ${r.despuesDeBorrar.joinToString()}"
                        registrar(TipoEvento.ERROR, r.despuesDeBorrar, txt)
                        Notificaciones.error(context, txt)
                        terminar(txt, r.despuesDeBorrar, r.pendientes, emptyList())
                    }

                    else -> {
                        val txt = "El auto rechazó el borrado (puede que no lo acepte con el motor en marcha)"
                        registrar(TipoEvento.ERROR, d.codigos, txt)
                        Notificaciones.error(context, txt)
                        terminar(txt, r.confirmados, r.pendientes, emptyList())
                    }
                }
            }

            is Decision.HayDesconocidas -> {
                val nuevas = d.desconocidas.toSet()
                if (nuevas != almacen.ultimasDesconocidas) {
                    almacen.ultimasDesconocidas = nuevas
                    val txt = "No se borró nada. " + d.desconocidas.joinToString("; ") {
                        conDescripcion(it) + if (it in d.soloPendientes) " [pendiente, todavía no prende la luz]" else ""
                    }
                    registrar(TipoEvento.FALLA_NUEVA, (r.confirmados + r.pendientes).distinct(), txt)
                    Notificaciones.fallaDesconocida(context, d.desconocidas)
                    if (_ajustes.value.alarmaDesconocidas) {
                        tecnico("Alarma sonando por falla desconocida")
                        Alarma.sonar(context)
                    }
                }
                terminar(
                    "Falla desconocida: ${d.desconocidas.joinToString()}. No se borró nada.",
                    r.confirmados, r.pendientes, d.desconocidas,
                )
            }
        }
    }

    private fun borrarManual(context: Context, sesion: SesionElm) {
        val antes = sesion.leerConfirmados()
        val (aceptado, despues) = sesion.borrarYVerificar()
        if (aceptado && despues.isEmpty()) {
            almacen.ultimasDesconocidas = emptySet()
            registrar(TipoEvento.BORRADO_MANUAL, antes, "Borrado pedido desde la app")
            terminar("Se borraron todos los códigos", emptyList(), emptyList(), emptyList())
        } else {
            val txt = if (aceptado) "Siguen: ${despues.joinToString()}" else "El auto rechazó el borrado"
            registrar(TipoEvento.ERROR, despues, txt)
            Notificaciones.error(context, txt)
            terminar(txt, despues, emptyList(), despues.filter { it !in _ajustes.value.conocidos })
        }
    }

    private fun terminar(
        mensaje: String,
        confirmados: List<String>? = null,
        pendientes: List<String>? = null,
        desconocidas: List<String>? = null,
    ) {
        _estado.update {
            it.copy(
                ultimaRevision = System.currentTimeMillis(),
                mensaje = mensaje,
                confirmados = confirmados ?: it.confirmados,
                pendientes = pendientes ?: it.pendientes,
                desconocidas = desconocidas ?: it.desconocidas,
            )
        }
    }

    fun registrarInfo(texto: String) = registrar(TipoEvento.INFO, emptyList(), texto)

    private fun registrar(tipo: TipoEvento, codigos: List<String>, texto: String) {
        _historial.value = almacen.agregar(Evento(System.currentTimeMillis(), tipo, codigos, texto))
    }

    fun conDescripcion(codigo: String): String =
        Dtc.descripcion(codigo)?.let { "$codigo ($it)" } ?: codigo
}

private fun <T> MutableStateFlow<T>.updateAndGet(f: (T) -> T): T {
    while (true) {
        val anterior = value
        val nuevo = f(anterior)
        if (compareAndSet(anterior, nuevo)) return nuevo
    }
}
