package ar.gncobd

import android.content.Context
import android.os.PowerManager
import ar.gncobd.core.Decision
import ar.gncobd.core.Dtc
import ar.gncobd.core.ObdException
import ar.gncobd.core.SesionElm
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

/** Estado compartido entre la pantalla y el servicio, y la revisión en sí. */
object Monitor {
    private lateinit var almacen: Almacen
    private val candado = Mutex()

    private val _estado = MutableStateFlow(Estado())
    val estado: StateFlow<Estado> = _estado.asStateFlow()

    private val _ajustes = MutableStateFlow(Ajustes())
    val ajustes: StateFlow<Ajustes> = _ajustes.asStateFlow()

    private val _historial = MutableStateFlow<List<Evento>>(emptyList())
    val historial: StateFlow<List<Evento>> = _historial.asStateFlow()

    @Synchronized
    fun iniciar(context: Context) {
        if (::almacen.isInitialized) return
        almacen = Almacen(context.applicationContext)
        _ajustes.value = almacen.leerAjustes()
        _historial.value = almacen.leerHistorial()
        _estado.update { it.copy(desconocidas = almacen.ultimasDesconocidas.sorted()) }
        Notificaciones.crearCanales(context)
    }

    fun cambiarAjustes(cambio: (Ajustes) -> Ajustes) {
        val nuevos = _ajustes.updateAndGet(cambio)
        almacen.guardarAjustes(nuevos)
    }

    fun agregarConocido(codigo: String) {
        cambiarAjustes { it.copy(conocidos = it.conocidos + codigo) }
        // Si era una de las desconocidas, deja de serlo.
        _estado.update { it.copy(desconocidas = it.desconocidas - codigo) }
        almacen.ultimasDesconocidas = almacen.ultimasDesconocidas - codigo
        registrar(TipoEvento.INFO, listOf(codigo), "Marcado como falla conocida del GNC")
    }

    fun quitarConocido(codigo: String) = cambiarAjustes { it.copy(conocidos = it.conocidos - codigo) }

    fun vaciarHistorial() {
        almacen.vaciarHistorial()
        _historial.value = emptyList()
    }

    /**
     * Se conecta al adaptador y revisa los códigos.
     * @param borrarTodo true para el borrado manual: borra aunque haya fallas desconocidas.
     * @return true si el auto contestó; false si no se pudo conectar o el auto no respondió.
     */
    suspend fun revisar(context: Context, borrarTodo: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        candado.withLock {
            val ajustes = _ajustes.value
            val direccion = ajustes.direccionAdaptador
            if (direccion == null) {
                _estado.update { it.copy(mensaje = "Elegí el adaptador OBD en la lista") }
                return@withLock false
            }
            _estado.update { it.copy(revisando = true, mensaje = "Conectando con el adaptador…") }
            val pm = context.getSystemService(PowerManager::class.java)
            val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gncobd:revision")
            wakeLock.acquire(2 * 60_000L)
            try {
                TransporteBluetooth.conectar(context, direccion).use { t ->
                    _estado.update { it.copy(mensaje = "Consultando al auto…") }
                    val sesion = SesionElm(t)
                    sesion.inicializar()
                    if (borrarTodo) borrarManual(context, sesion) else revisarYActuar(context, sesion, ajustes.conocidos)
                }
                true
            } catch (e: ObdException) {
                terminar("El auto no responde (¿contacto apagado?): ${e.message}")
                false
            } catch (e: IOException) {
                terminar("Adaptador no disponible: ${e.message}")
                false
            } catch (e: SecurityException) {
                terminar("Falta el permiso de Bluetooth: abrí la app y aceptalo")
                false
            } finally {
                if (wakeLock.isHeld) wakeLock.release()
                _estado.update { it.copy(revisando = false) }
            }
        }
    }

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
                        registrar(TipoEvento.BORRADO, d.codigos, "Se borró y se apagó el Check Engine")
                        Notificaciones.borrado(context, d.codigos)
                        terminar("Se borró ${d.codigos.joinToString()}", emptyList(), r.pendientes, emptyList())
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
                    val txt = "No se borró nada. " + d.desconocidas.joinToString("; ") { conDescripcion(it) }
                    registrar(TipoEvento.FALLA_NUEVA, r.confirmados, txt)
                    Notificaciones.fallaDesconocida(context, d.desconocidas)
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
