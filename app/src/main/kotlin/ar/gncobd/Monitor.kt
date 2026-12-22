package ar.gncobd

import android.content.Context
import android.os.PowerManager
import ar.gncobd.core.AnalisisLuces
import ar.gncobd.core.Candidato
import ar.gncobd.core.ConexionElm
import ar.gncobd.core.PruebaAdaptador
import ar.gncobd.core.Captura
import ar.gncobd.core.ClaveDiag
import ar.gncobd.core.ConsultaDiag
import ar.gncobd.core.ModulosFord
import ar.gncobd.core.Decision
import ar.gncobd.core.DetectorLuces
import ar.gncobd.core.ExploradorCan
import ar.gncobd.core.LectorLuces
import ar.gncobd.core.ReglaLuces
import ar.gncobd.core.TransporteElm
import ar.gncobd.core.Dtc
import ar.gncobd.core.ObdException
import ar.gncobd.core.SesionElm
import ar.gncobd.core.TransporteRegistrado
import ar.gncobd.core.TextoVoz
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
    /** Hay grabaciones con luces después de sin luces y al revés (ver AnalisisLuces.alternadas). */
    val alternadas: Boolean = false,
) {
    /** Se puede usar para el aviso: dos grabaciones de cada caso y alternadas. */
    fun usable(c: Candidato) = c.confiable && alternadas

    val sinLuz get() = apagadas + autoApagadas
    val conLuz get() = bajas + autoEncendidas
}

/** Última lectura de la vigilancia de luces. */
data class Vivo(val momento: Long, val velocidad: Int?, val lucesPrendidas: Boolean?)

/** Conexión abierta con el adaptador: el transporte sin registro y la sesión que anota todo. */
private class Conexion(val transporte: TransporteBluetooth, val sesion: SesionElm, val registrado: TransporteElm)

/** Estado compartido entre la pantalla y el servicio, y la revisión en sí. */
object Monitor {
    private lateinit var almacen: Almacen
    private val candado = Mutex()

    private val _estado = MutableStateFlow(Estado())
    val estado: StateFlow<Estado> = _estado.asStateFlow()

    private val _ajustes = MutableStateFlow(Ajustes())
    val ajustes: StateFlow<Ajustes> = _ajustes.asStateFlow()

    private val _vivo = MutableStateFlow<Vivo?>(null)
    val vivo: StateFlow<Vivo?> = _vivo.asStateFlow()

    /** Conexión con el adaptador; solo se usa con [candado] tomado. */
    private var conexion: Conexion? = null

    /**
     * Mientras el celular está en el auto la conexión queda abierta entre revisiones:
     * cerrarla y volver a abrirla enseguida suele dejar al adaptador sin contestar un buen
     * rato, y para las luces habría que abrirla cada 5 segundos. Si no, se cierra al
     * terminar cada revisión.
     */
    @Volatile
    var mantenerConexion = false

    private var detector: DetectorLuces? = null
    private var detectorConfig: Pair<Int, Int>? = null
    private var ultimasLuces: Boolean? = null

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
        diagnostico: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        candado.withLock {
            val ajustes = _ajustes.value
            val direccion = ajustes.direccionAdaptador
            val extra = when {
                grabarLuces != null -> " grabación guiada $grabarLuces"
                diagnostico != null -> " búsqueda en módulos: $diagnostico"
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
            // Buscar datos en un módulo tarda varios minutos.
            wakeLock.acquire(if (diagnostico != null) 40 * 60_000L else 2 * 60_000L)
            try {
                val c = conexion?.takeIf { sigueViva(it) } ?: abrirConexion(context, direccion, inicio)
                _estado.update { it.copy(mensaje = "Consultando al auto…") }
                val sesion = c.sesion
                val t = c.transporte
                run {
                    when {
                        grabarLuces != null -> grabar(sesion, t, grabarLuces)
                        diagnostico == BUSCAR_MODULOS -> buscarModulos(t)
                        diagnostico == PROBAR_ADAPTADOR -> probarAdaptador(t)
                        diagnostico != null -> buscarDatos(t, diagnostico)
                        borrarTodo -> borrarManual(context, sesion)
                        else -> {
                            revisarYActuar(context, sesion, ajustes.conocidos)
                            if (_ajustes.value.exploracionActiva) {
                                // La revisión ya terminó: que se vea el resultado y que todavía graba.
                                val resultado = _estado.value.mensaje
                                _estado.update { it.copy(mensaje = ConexionElm.mensajeGrabando(resultado)) }
                                // Que una falla de la exploración no afecte el resultado de la revisión.
                                try {
                                    grabar(sesion, t, Grabacion.AUTOMATICA)
                                } catch (e: Exception) {
                                    tecnico("Exploración: ${e.javaClass.simpleName}: ${e.message}")
                                } finally {
                                    _estado.update { it.copy(mensaje = resultado) }
                                }
                            }
                        }
                    }
                }
                true
            } catch (e: ObdException) {
                cerrarConexionTomada()
                terminar("El auto no responde (¿contacto apagado?): ${e.message}")
                false
            } catch (e: IOException) {
                cerrarConexionTomada()
                tecnico("Error de conexión: ${e.message}${ConexionElm.causa(e)}")
                terminar(ConexionElm.mensajeError(e))
                false
            } catch (e: SecurityException) {
                cerrarConexionTomada()
                terminar("Falta el permiso de Bluetooth: abrí la app y aceptalo")
                false
            } catch (e: Exception) {
                cerrarConexionTomada()
                // Cualquier otra cosa inesperada: que no tire abajo el servicio y quede registrada.
                tecnico("Error inesperado: ${e.javaClass.name}: ${e.message}\n" + e.stackTraceToString().take(2000))
                terminar("Error inesperado: ${e.message}")
                false
            } finally {
                if (!mantenerConexion) cerrarConexionTomada()
                tecnico("Resultado: ${_estado.value.mensaje} (${System.currentTimeMillis() - inicio} ms en total)")
                if (wakeLock.isHeld) wakeLock.release()
                _estado.update { it.copy(revisando = false) }
            }
        }
    }

    /**
     * Conecta e inicializa el adaptador. Solo con [candado] tomado.
     *
     * A veces el Bluetooth conecta pero el adaptador no contesta, o no conecta justo cuando
     * el celular se está conectando al SYNC: reintenta hasta [INTENTOS_CONEXION] veces,
     * cerrando y volviendo a abrir. Si directamente no se encuentra el adaptador, reintenta
     * solo con el auto conectado (si no, lo normal es que no esté).
     */
    private fun abrirConexion(context: Context, direccion: String, inicio: Long): Conexion =
        ConexionElm.abrir(
            intentos = INTENTOS_CONEXION,
            reintentarSiNoConecta = { _ajustes.value.autoConectado },
            conectar = { TransporteBluetooth.conectar(context, direccion) },
            preparar = { t ->
                tecnico("Conectado al adaptador (${t.forma}) en ${System.currentTimeMillis() - inicio} ms")
                val restos = t.despertar()
                if (restos.isNotEmpty()) tecnico("El adaptador mandó solo al conectarse: ${restos.take(120)}")
                val registrado = TransporteRegistrado(t) { tecnico(it) }
                val sesion = SesionElm(registrado)
                sesion.inicializar()
                tecnico("Adaptador: ${sesion.version.ifEmpty { "?" }}, protocolo ${sesion.protocolo ?: "?"}")
                Conexion(t, sesion, registrado).also { conexion = it }
            },
            probarOtraForma = { TransporteBluetooth.probarOtraForma() },
            esperar = { Thread.sleep(ESPERA_ENTRE_INTENTOS_MS) },
            anotar = { tecnico(it) },
        )

    /**
     * La conexión que quedó abierta sigue andando. Si no, se cierra (y se abre otra).
     * Solo con [candado] tomado.
     */
    private fun sigueViva(c: Conexion): Boolean {
        // ATI, y cualquier respuesta sirve (ver ConexionElm.responde).
        val viva = ConexionElm.responde(c.transporte)
        if (!viva) {
            tecnico("La conexión abierta con el adaptador ya no responde")
            cerrarConexionTomada()
        }
        return viva
    }

    /** Solo con [candado] tomado. */
    private fun cerrarConexionTomada() {
        conexion?.let {
            it.transporte.close()
            tecnico("Conexión con el adaptador cerrada")
        }
        conexion = null
    }

    suspend fun cerrarConexion() = withContext(Dispatchers.IO) {
        candado.withLock { cerrarConexionTomada() }
        _vivo.value = null
    }

    /**
     * Lee la velocidad y las luces y, si corresponde, avisa con la voz.
     * @return true si se pudo leer; false si no hay regla, adaptador o el auto no contestó.
     */
    suspend fun vigilarLuces(context: Context): Boolean = withContext(Dispatchers.IO) {
        candado.withLock {
            val a = _ajustes.value
            val regla = ReglaLuces.leer(a.reglaLuces) ?: return@withLock false
            val direccion = a.direccionAdaptador ?: return@withLock false
            try {
                val c = conexion ?: abrirConexion(context, direccion, System.currentTimeMillis())
                // Sin registro: cada 5 segundos llenaría el registro técnico; se anotan solo los cambios.
                val velocidad = SesionElm(c.transporte).leerVelocidad()
                val luces = LectorLuces(c.transporte, regla, !_ajustes.value.diagSinFiltro).leer()
                val ahora = System.currentTimeMillis()
                _vivo.value = Vivo(ahora, velocidad, luces)
                if (luces != ultimasLuces) {
                    tecnico("Luces: ${textoLuces(luces)} (velocidad ${velocidad ?: "?"} km/h)")
                    ultimasLuces = luces
                }
                val config = a.velocidadAviso to a.segundosAviso
                if (detector == null || detectorConfig != config) {
                    detector = DetectorLuces(a.velocidadAviso, a.segundosAviso)
                    detectorConfig = config
                }
                if (detector!!.actualizar(ahora, velocidad, luces)) {
                    tecnico("Aviso de luces: $velocidad km/h con las luces apagadas")
                    registrar(TipoEvento.LUCES, emptyList(), "Ibas a $velocidad km/h con las luces apagadas")
                    Voz.decir(context, TEXTO_AVISO_LUCES)
                    Notificaciones.luces(context, velocidad ?: 0)
                }
                true
            } catch (e: Exception) {
                tecnico("Vigilancia de luces: ${e.javaClass.simpleName}: ${e.message}")
                cerrarConexionTomada()
                _vivo.value = null
                false
            }
        }
    }

    fun textoLuces(luces: Boolean?) = when (luces) {
        true -> "prendidas"
        false -> "apagadas"
        null -> "sin dato"
    }

    const val TEXTO_AVISO_LUCES = "Por favor, encender las luces"

    private const val LECTURAS_DIAG = 3
    private const val INTENTOS_CONEXION = 3
    private const val ESPERA_ENTRE_INTENTOS_MS = 10_000L

    /** Valor de `diagnostico` en [revisar] para preguntar qué módulos contestan. */
    const val BUSCAR_MODULOS = "modulos"

    /** Valor de `diagnostico` en [revisar] para averiguar qué es el adaptador y qué redes ve. */
    const val PROBAR_ADAPTADOR = "adaptador"

    /** Qué es el adaptador y si llega a la red de carrocería. Todo queda en el registro técnico. */
    private fun probarAdaptador(transporte: TransporteElm) {
        _estado.update { it.copy(mensaje = "Probando el adaptador…") }
        val r = try {
            PruebaAdaptador(transporte).probar()
        } finally {
            // Se cambió la configuración del adaptador: la próxima revisión lo prepara de cero.
            cerrarConexionTomada()
        }
        for ((comando, respuesta) in r.respuestas) tecnico("Prueba: $comando → $respuesta")
        r.captura?.tramas?.forEach { (id, tramas) ->
            tecnico("Carrocería $id: " + tramas.take(3).joinToString(" / ") { t -> t.joinToString(" ") { "%02X".format(it) } })
        }
        val resumen = r.resumen()
        tecnico(resumen)
        cambiarAjustes { it.copy(pruebaAdaptador = resumen) }
        terminar(resumen)
    }

    /** Graba el tráfico de la red CAN, con la velocidad y las RPM de ese momento. */
    private fun grabar(sesion: SesionElm, transporte: TransporteElm, etiqueta: String) {
        val guiada = etiqueta != Grabacion.AUTOMATICA
        if (guiada) _estado.update { it.copy(mensaje = "Grabando la red del auto… no toques las luces") }
        val velocidad = sesion.leerVelocidad()
        val rpm = sesion.leerRpm()
        var captura = ExploradorCan(TransporteRegistrado(transporte) { tecnico(it) }).barrido()
        val datos = _ajustes.value.datosDiag
        if (guiada && datos.isNotEmpty()) {
            // Además de escuchar la red, se les pregunta a los módulos los datos que contestan.
            _estado.update { it.copy(mensaje = "Leyendo ${datos.size} datos de los módulos… no toques las luces") }
            // Tres lecturas separadas: así se ven las mediciones que oscilan solas.
            val leidos = ConsultaDiag(transporte, !_ajustes.value.diagSinFiltro).usar {
                (1..LECTURAS_DIAG).flatMap { vez ->
                    if (vez > 1) Thread.sleep(1_500)
                    leerTodos(datos)
                }
            }
            tecnico("Datos de diagnóstico leídos: ${leidos.size} de ${datos.size * LECTURAS_DIAG}")
            captura = Captura(captura.tramas + leidos.groupBy({ it.id }, { it.datos }))
        }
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
        // Las automáticas sirven para descartar lo que cambia solo (contadores, mediciones).
        val otras = almacen.leerGrabaciones(soloGuiadas = false)
            .filter { it.etiqueta == Grabacion.AUTOMATICA }.map { it.captura }
        val todos = AnalisisLuces.candidatos(apagadas + autoApagadas, bajas + autoEncendidas, otras)
        val hayAuto = autoApagadas.isNotEmpty() || autoEncendidas.isNotEmpty()
        val perilla = if (hayAuto) AnalisisLuces.candidatos(apagadas, bajas, otras) else emptyList()
        val claves = todos.map { Triple(it.id, it.byte, it.mascara) }.toSet()
        val enOrden = guiadas.filter { it.etiqueta in Grabacion.SIN_LUZ || it.etiqueta in Grabacion.CON_LUZ }
            .map { it.etiqueta in Grabacion.CON_LUZ }
        _exploracion.value = EstadoExploracion(
            apagadas.size, bajas.size, autoApagadas.size, autoEncendidas.size,
            todos, perilla.filter { Triple(it.id, it.byte, it.mascara) !in claves },
            AnalisisLuces.alternadas(enOrden),
        )
    }

    /** Pide cortar la búsqueda de datos en curso (se guarda lo encontrado hasta ahí). */
    @Volatile
    var cancelarBusqueda = false

    /** Pregunta a los módulos Ford habituales si están, con consultas de diagnóstico. */
    private fun buscarModulos(transporte: TransporteElm) {
        _estado.update { it.copy(mensaje = "Preguntando a los módulos del auto…") }
        val consulta = ConsultaDiag(TransporteRegistrado(transporte) { tecnico(it) })
        val r = consulta.usar { sondear() }
        val vivos = r.filterValues { it }.keys
        val sinFiltro = consulta.contestanSinFiltro
        tecnico("Módulos: " + r.entries.joinToString { "${it.key}: ${if (it.value) "contesta" else "no contesta"}" })
        tecnico("Respuestas de: ${consulta.idsVistos.joinToString().ifEmpty { "nadie" }}")
        if (sinFiltro.isNotEmpty()) tecnico("Contestan solo sin el filtro del adaptador: ${sinFiltro.joinToString()}")
        cambiarAjustes { it.copy(modulosDiag = vivos.map { m -> m.codigo }, diagSinFiltro = sinFiltro.isNotEmpty()) }
        terminar(
            if (vivos.isEmpty()) {
                "Ningún módulo contestó"
            } else {
                "Contestan: ${vivos.joinToString { it.nombre }}"
            },
        )
    }

    /** Prueba todos los datos de un módulo y guarda los que contesta. Tarda varios minutos. */
    private fun buscarDatos(transporte: TransporteElm, codigo: String) {
        cancelarBusqueda = false
        val nombre = ModulosFord.nombre(codigo)
        val inicio = System.currentTimeMillis()
        var guardados = 0
        fun guardar(dids: List<Int>) {
            val claves = dids.map { ClaveDiag.de(codigo, it) }
            cambiarAjustes { a -> a.copy(datosDiag = (a.datosDiag.filterNot { it.startsWith("$codigo/") } + claves)) }
            guardados = dids.size
        }
        // Sin registro de cada consulta: son miles.
        val encontrados = ConsultaDiag(transporte, !_ajustes.value.diagSinFiltro).usar {
            buscarDids(codigo) { hechos, total, dids ->
                if (dids.size != guardados) guardar(dids)
                val seg = (System.currentTimeMillis() - inicio) / 1000
                val faltan = if (hechos > 0) seg * (total - hechos) / hechos else 0
                _estado.update {
                    it.copy(
                        mensaje = "Buscando datos en $nombre: $hechos de $total, ${dids.size} encontrados " +
                            "(faltan unos ${(faltan + 59) / 60} min)",
                    )
                }
                !cancelarBusqueda
            }
        }
        guardar(encontrados)
        val completo = !cancelarBusqueda
        if (completo) cambiarAjustes { it.copy(modulosBuscados = (it.modulosBuscados + codigo).distinct()) }
        tecnico(
            "Datos en $nombre: ${encontrados.size} (${if (completo) "búsqueda completa" else "cortada"}, " +
                "${(System.currentTimeMillis() - inicio) / 1000} s): " +
                encontrados.joinToString(" ") { "%04X".format(it) },
        )
        terminar(
            (if (completo) "Búsqueda terminada" else "Búsqueda cortada") +
                ": $nombre contesta ${encontrados.size} datos",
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
                        tecnico("Aviso hablado por falla desconocida")
                        Voz.decir(context, TextoVoz.fallasDesconocidas(d.desconocidas, d.soloPendientes))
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
