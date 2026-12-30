package ar.gncobd

import android.content.Context
import android.os.PowerManager
import ar.gncobd.core.AjusteMezcla
import ar.gncobd.core.AvisoSinAuto
import ar.gncobd.core.AvisoViaje
import ar.gncobd.core.ConexionElm
import ar.gncobd.core.Decision
import ar.gncobd.core.FrecuenciaBorrados
import ar.gncobd.core.ObdException
import ar.gncobd.core.FiltroMezcla
import ar.gncobd.core.PromedioMezcla
import ar.gncobd.core.ResumenViaje
import ar.gncobd.core.SesionElm
import ar.gncobd.core.TransporteElm
import ar.gncobd.core.TransporteRegistrado
import ar.gncobd.core.VigiaViaje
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
    val mensaje: String = "",
    val confirmados: List<String> = emptyList(),
    val pendientes: List<String> = emptyList(),
    val desconocidas: List<String> = emptyList(),
)

/** Cómo está la conexión con el adaptador OBD, para mostrarla arriba en la pantalla. */
enum class EstadoAdaptador { SIN_CONEXION, CONECTANDO, CONECTADO, NO_RESPONDE }

/** Última lectura de la vigilancia del viaje. */
data class Vivo(val momento: Long, val velocidad: Int?, val rpm: Int?, val temperatura: Int?)

/** Conexión abierta con el adaptador: el transporte sin registro y la sesión que anota todo. */
private class Conexion(val transporte: TransporteBluetooth, val sesion: SesionElm, val registrado: TransporteElm)

/** Estado compartido entre la pantalla y el servicio, y la revisión en sí. */
object Monitor {
    private lateinit var almacen: Almacen
    private lateinit var app: Context

    /** Un texto en el idioma de la app. */
    private fun t(id: Int, vararg args: Any) = Idioma.texto(app, id, *args)
    private val candado = Mutex()

    private val _estado = MutableStateFlow(Estado())
    val estado: StateFlow<Estado> = _estado.asStateFlow()

    private val _ajustes = MutableStateFlow(Ajustes())
    val ajustes: StateFlow<Ajustes> = _ajustes.asStateFlow()

    private val _adaptador = MutableStateFlow(EstadoAdaptador.SIN_CONEXION)
    val adaptador: StateFlow<EstadoAdaptador> = _adaptador.asStateFlow()

    private val _vivo = MutableStateFlow<Vivo?>(null)
    val vivo: StateFlow<Vivo?> = _vivo.asStateFlow()

    /** Conexión con el adaptador; solo se usa con [candado] tomado. */
    private var conexion: Conexion? = null

    /**
     * Mientras el celular está en el auto la conexión queda abierta entre revisiones:
     * cerrarla y volver a abrirla enseguida suele dejar al adaptador sin contestar un buen
     * rato, y la vigilancia del viaje lee cada 5 segundos. Si no, se cierra al
     * terminar cada revisión.
     */
    @Volatile
    var mantenerConexion = false

    private var vigia: VigiaViaje? = null
    private var vigiaConfig: List<Any>? = null

    /** Cambia cuando se elige otro idioma, para rehacer los textos que se muestran. */
    private val _idioma = MutableStateFlow(0)
    val idioma: StateFlow<Int> = _idioma.asStateFlow()

    fun idiomaCambiado() {
        val antes = _estado.value
        // Si todavía no se revisó, el mensaje se puede traducir; los demás quedan hasta la próxima revisión.
        if (antes.ultimaRevision == null) _estado.update { it.copy(mensaje = t(R.string.estado_sin_revisar)) }
        _idioma.value++
    }

    private val _historial = MutableStateFlow<List<Evento>>(emptyList())
    val historial: StateFlow<List<Evento>> = _historial.asStateFlow()

    @Synchronized
    fun iniciar(context: Context) {
        if (::almacen.isInitialized) return
        app = context.applicationContext
        Unidades.iniciar(app)
        almacen = Almacen(app)
        _estado.update { it.copy(mensaje = t(R.string.estado_sin_revisar)) }
        _ajustes.value = almacen.leerAjustes()
        _historial.value = almacen.leerHistorial()
        _estado.update { it.copy(desconocidas = almacen.ultimasDesconocidas.sorted()) }
        Notificaciones.crearCanales(context)
    }

    /**
     * Todavía no hubo una revisión con respuesta del auto en este viaje. Ver [Ajustes.borrarAlInicio].
     * Empieza un viaje: al conectarse al auto, al arrancar el monitoreo, cuando el motor se
     * vuelve a prender, o cuando el auto dejó de contestar (contacto apagado).
     */
    @Volatile
    private var inicioDeViaje = true

    /** Revisiones seguidas en las que el auto no contestó los códigos. */
    private var incompletas = 0

    /** La primera revisión del viaje quedó incompleta: el servicio la repite enseguida. */
    @Volatile
    var repetirPronto = false
        private set

    private val resumen = ResumenViaje()

    /**
     * Anota en el historial el resumen del viaje, si había uno: al apagarse el motor, al terminar la
     * vigilancia o al empezar otro (si no se llegó a ver el motor apagado).
     */
    fun terminarViaje() {
        val d = resumen.terminar() ?: return
        val partes = listOfNotNull(
            t(R.string.viaje_resumen, d.minutos, d.temperaturaMaxima?.let { Unidades.textoTemperatura(app, it) } ?: "-"),
            d.promedio?.let { p ->
                t(R.string.viaje_mezcla, porcentaje(p.corto), porcentaje(p.largo), porcentaje(d.maximo?.corto), porcentaje(d.maximo?.largo))
            },
        )
        val texto = partes.joinToString("\n")
        tecnico("Resumen del viaje: ${partes.joinToString(" ")}")
        // Con la hora en que terminó: a veces se sabe recién al empezar el siguiente.
        _historial.value = almacen.agregar(Evento(d.fin, TipoEvento.VIAJE, emptyList(), texto))
    }

    /** Una nota del usuario ("pasé a nafta", "agregué agua"): la app no puede saberlo sola. */
    fun anotar(texto: String) {
        tecnico("Nota: $texto")
        registrar(TipoEvento.NOTA, emptyList(), texto)
    }

    fun nuevoViaje(motivo: String) {
        terminarViaje()
        if (!inicioDeViaje) tecnico("Viaje nuevo ($motivo)")
        inicioDeViaje = true
        incompletas = 0
        avisoEsperaDado = false
        avisoSinAuto.viajeNuevo()
    }

    /**
     * Autos que solo borran con el motor parado ([Ajustes.borrarConMotorParado]): hay un código
     * del GNC esperando a que se apague el motor.
     */
    @Volatile
    private var borrarAlApagar = false

    /** Ya se avisó en este viaje que la luz prendida se borra al apagar el motor. */
    @Volatile
    private var avisoEsperaDado = false

    /** Se le pidió al usuario que deje el contacto puesto hasta que termine el borrado. */
    @Volatile
    private var esperandoContacto = false

    /** El motor se apagó con un código esperando ([borrarAlApagar]): el servicio revisa enseguida. */
    @Volatile
    var motorParado = false

    /** El motor se volvió a prender sin desconectarse del auto: el servicio revisa enseguida. */
    @Volatile
    var motorRearrancado = false

    /** Última vez que se vio el motor en marcha (0 si la última lectura lo vio parado). */
    @Volatile
    private var motorVistoEnMarcha = 0L

    /** Última vez que el auto contestó una revisión. */
    @Volatile
    private var ultimoContacto = 0L

    /** Cuándo anotar en el historial que se sigue por el adaptador (no enseguida, y una vez por viaje). */
    private val avisoSinAuto = AvisoSinAuto()

    private fun verMotor(enMarcha: Boolean?) {
        if (enMarcha == true) motorVistoEnMarcha = System.currentTimeMillis()
        else if (enMarcha == false) motorVistoEnMarcha = 0L
    }

    /**
     * La última lectura vio el motor en marcha, y hace poco: un corte del Bluetooth del auto
     * ahora no es el fin del viaje (el contacto se apagó), sino que el celular se alejó o la radio
     * se conectó a otro. "Hace poco" alcanza para una revisión periódica sin vigilancia del viaje.
     */
    fun motorAndabaHacePoco(): Boolean {
        val margen = maxOf(3, _ajustes.value.intervaloMin + 1) * 60_000L
        return System.currentTimeMillis() - motorVistoEnMarcha < margen
    }

    /** Llegó un aviso de desconexión del Bluetooth del auto que todavía no se tomó en cuenta. */
    @Volatile
    var cortePendiente = false

    /** Cuenta los avisos de desconexión, para saber si el que se espera sigue siendo el último. */
    @Volatile
    var cortesAuto = 0

    /**
     * El Bluetooth del auto lleva unos segundos desconectado. Si el motor andaba hace poco no es el
     * fin del viaje ([Ajustes.siguePorAdaptador]); si no, se corta la revisión como siempre.
     */
    fun autoDesconectado(context: Context) {
        cortePendiente = false
        val seguir = motorAndabaHacePoco()
        if (seguir) empezarBusqueda()
        cambiarAjustes { it.copy(autoConectado = false, siguePorAdaptador = seguir) }
        if (seguir) {
            // Revisa enseguida: si en realidad se apagó el contacto, el auto no contesta y se
            // termina el viaje como siempre; si el celular se alejó, se sigue buscando el adaptador.
            try {
                ServicioMonitor.enviar(context, ServicioMonitor.ACCION_REVISAR_AHORA, "se cortó el Bluetooth del auto")
            } catch (e: Exception) {
                registrarInfo("Android no dejó seguir revisando sin el Bluetooth del auto: ${e.message}")
            }
        } else {
            // Corta la revisión; el servicio sigue si está en "Arrancar sola al prender el celular".
            ServicioMonitor.ajustesCambiados(context)
        }
    }

    /** Empieza a seguir el viaje por el adaptador, sin el Bluetooth del auto ([Ajustes.siguePorAdaptador]). */
    fun empezarBusqueda() {
        val ahora = System.currentTimeMillis()
        ultimoContacto = maxOf(ultimoContacto, ahora)
        avisoSinAuto.cortado(ahora)
        tecnico("El motor andaba: no es el fin del viaje, se sigue directo con el adaptador")
    }

    private fun terminarBusqueda(context: Context, motivo: String) {
        if (!_ajustes.value.siguePorAdaptador) return
        tecnico("Deja de seguir por el adaptador: $motivo")
        cambiarAjustes { it.copy(siguePorAdaptador = false) }
        ServicioMonitor.ajustesCambiados(context)
    }

    /** Se tocó "Detener": no se retoma solo hasta que el celular vuelva a conectarse al auto. */
    @Volatile
    var detenidoHastaConexion = false

    /**
     * Si el celular ya está conectado al Bluetooth del auto pero la app no se enteró (por
     * ejemplo, se actualizó o se abrió con el celular ya conectado, y no le llegó el aviso de
     * conexión de Android), lo marca conectado y arranca la revisión. Solo corrige hacia
     * "conectado": si no se puede saber, no cambia nada.
     */
    fun comprobarAuto(context: Context, origen: String) {
        val a = _ajustes.value
        val direccion = a.direccionAuto ?: return
        if (a.autoConectado || detenidoHastaConexion || !a.activa) return
        if (!TransporteBluetooth.estaConectado(context, direccion)) return
        tecnico("Bluetooth del auto: ya estaba conectado ($origen)")
        cambiarAjustes { it.copy(autoConectado = true) }
        try {
            ServicioMonitor.enviar(context, ServicioMonitor.ACCION_AUTO_CONECTADO)
        } catch (e: Exception) {
            tecnico("No se pudo arrancar el monitoreo: ${e.message}")
        }
    }

    fun cambiarAjustes(cambio: (Ajustes) -> Ajustes) {
        val nuevos = _ajustes.updateAndGet(cambio)
        if (!nuevos.siguePorAdaptador) avisoSinAuto.terminado()
        almacen.guardarAjustes(nuevos)
    }

    fun agregarConocido(codigo: String) {
        if (codigo in _ajustes.value.conocidos) return // Doble toque: ya estaba marcado.
        cambiarAjustes { it.copy(conocidos = it.conocidos + codigo) }
        // Si era una de las desconocidas, deja de serlo.
        _estado.update { it.copy(desconocidas = it.desconocidas - codigo) }
        almacen.ultimasDesconocidas = almacen.ultimasDesconocidas - codigo
        almacen.ultimasConfirmadas = almacen.ultimasConfirmadas - codigo
        registrar(TipoEvento.INFO, listOf(codigo), t(R.string.marcado_gnc))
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
     * @return true si el auto contestó; false si no se pudo conectar o el auto no respondió.
     */
    suspend fun revisar(
        context: Context,
        motivo: String,
        borrarTodo: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        candado.withLock {
            val ajustes = _ajustes.value
            val direccion = ajustes.direccionAdaptador
            val extra = if (borrarTodo) " con borrado manual" else ""
            tecnico("=== Revisión ($motivo)$extra ===")
            if (direccion == null) {
                tecnico("Sin adaptador elegido")
                _estado.update { it.copy(mensaje = t(R.string.elegi_adaptador)) }
                return@withLock false
            }
            val inicio = System.currentTimeMillis()
            _estado.update { it.copy(revisando = true, mensaje = t(R.string.conectando)) }
            val pm = context.getSystemService(PowerManager::class.java)
            val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gncobd:revision")
            wakeLock.acquire(2 * 60_000L)
            try {
                val c = conexion?.takeIf { sigueViva(it) } ?: abrirConexion(context, direccion, inicio)
                _estado.update { it.copy(mensaje = t(R.string.consultando)) }
                if (borrarTodo) {
                    borrarManual(context, c.sesion)
                } else {
                    val borrarPendientes = !ajustes.borrarAlInicio || inicioDeViaje
                    val completa = revisarYActuar(context, c.sesion, ajustes.conocidos, borrarPendientes)
                    // Si el auto no contestó los códigos, la del principio del viaje es la próxima: si no,
                    // un pendiente se dejaría para otro viaje y prendería la luz en este. Con un límite,
                    // por si hay autos que sin códigos nunca contestan.
                    incompletas = if (completa) 0 else incompletas + 1
                    repetirPronto = inicioDeViaje && incompletas in 1 until INCOMPLETAS_MAXIMAS
                    if (repetirPronto) tecnico("El auto no contestó los códigos: se repite como primera revisión del viaje")
                    else inicioDeViaje = false
                    // También acá: sin avisos del viaje no hay vigilancia que la lea.
                    // Sin el registro de comandos: se anota una sola línea, y solo si cambió.
                    anotarMezclaEnMarcha(SesionElm(c.transporte))
                }
                ultimoContacto = System.currentTimeMillis()
                if (ajustes.direccionAuto != null && !_ajustes.value.autoConectado) seguirSinAuto(context, c.sesion)
                true
            } catch (e: ObdException) {
                noResponde()
                // El auto no contesta: lo normal es que tenga el contacto apagado.
                nuevoViaje("el auto no responde")
                terminarBusqueda(context, "el auto no responde")
                tecnico("El auto no responde: ${e.message}")
                terminar(t(R.string.auto_no_responde))
                false
            } catch (e: IOException) {
                noResponde()
                tecnico("Error de conexión: ${e.message}${ConexionElm.causa(e)}")
                if (System.currentTimeMillis() - ultimoContacto > BUSQUEDA_MS) {
                    terminarBusqueda(context, "no se encontró el adaptador en ${BUSQUEDA_MS / 60_000} min")
                }
                terminar(t(if (ConexionElm.noContesta(e)) R.string.adaptador_no_contesta else R.string.adaptador_no_encontrado))
                false
            } catch (e: SecurityException) {
                noResponde()
                terminar(t(R.string.falta_permiso_bt))
                false
            } catch (e: Exception) {
                noResponde()
                // Cualquier otra cosa inesperada: que no tire abajo el servicio y quede registrada.
                tecnico("Error inesperado: ${e.javaClass.name}: ${e.message}\n" + e.stackTraceToString().take(2000))
                terminar(t(R.string.error_inesperado, e.message.orEmpty()))
                false
            } finally {
                if (esperandoContacto) {
                    // Se había pedido dejar el contacto puesto y no se llegó a borrar.
                    esperandoContacto = false
                    tecnico("No se llegó a borrar con el motor apagado")
                    Notificaciones.motorParado(context, t(R.string.no_llego_borrar))
                }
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
     * el celular se está conectando al equipo de audio del auto: reintenta hasta [INTENTOS_CONEXION] veces,
     * cerrando y volviendo a abrir. Si directamente no se encuentra el adaptador, reintenta
     * solo con el auto conectado y al empezar el viaje (si no, lo normal es que no esté).
     */
    private fun abrirConexion(context: Context, direccion: String, inicio: Long): Conexion {
        _adaptador.value = EstadoAdaptador.CONECTANDO
        return ConexionElm.abrir(
            intentos = INTENTOS_CONEXION,
            // Solo al empezar el viaje: el celular está ocupado conectándose a la radio y el primer
            // intento suele fallar. A mitad de viaje, si no conecta es que el celular se alejó:
            // insistir solo ocupa el adaptador (cada intento tarda 10 a 25 s) y demora la
            // búsqueda que lo encuentra al volver.
            reintentarSiNoConecta = { _ajustes.value.autoConectado && inicioDeViaje },
            conectar = { TransporteBluetooth.conectar(context, direccion) },
            preparar = { t ->
                tecnico("Conectado al adaptador (${t.forma}) en ${System.currentTimeMillis() - inicio} ms")
                val restos = t.despertar()
                if (restos.isNotEmpty()) tecnico("El adaptador mandó solo al conectarse: ${restos.take(120)}")
                val registrado = TransporteRegistrado(t) { tecnico(it) }
                val sesion = SesionElm(registrado)
                sesion.inicializar(almacen.protocolo(direccion))
                tecnico("Adaptador: ${sesion.version.ifEmpty { "?" }}, protocolo ${sesion.protocolo ?: "?"}")
                sesion.protocolo?.let { almacen.guardarProtocolo(direccion, it) }
                // Una vez cada tanto: al subir al auto suele conectarse dos veces seguidas.
                if (System.currentTimeMillis() - infoLeida > INFO_CADA_MS) {
                    guardarInfo(sesion)
                    infoLeida = System.currentTimeMillis()
                }
                Conexion(t, sesion, registrado).also {
                    conexion = it
                    _adaptador.value = EstadoAdaptador.CONECTADO
                }
            },
            probarOtraForma = { TransporteBluetooth.probarOtraForma() },
            esperar = { Thread.sleep(ESPERA_ENTRE_INTENTOS_MS) },
            anotar = { tecnico(it) },
        )
    }

    @Volatile
    private var infoLeida = 0L

    /** Solo lectura: los códigos del GNC ya anotados en el historial (se anotan de nuevo si vuelven). */
    @Volatile
    private var gncSinBorrar: Set<String> = emptySet()

    /** Guarda los datos del auto y del adaptador para el registro. Si algo falla, no importa. */
    private fun guardarInfo(sesion: SesionElm) {
        try {
            val i = sesion.leerInfo()
            fun sn(b: Boolean) = if (b) "sí" else "no"
            val fecha = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.US).format(java.util.Date())
            almacen.infoAuto = buildString {
                appendLine("Leído el $fecha")
                appendLine("Adaptador al reiniciarse: ${sesion.version.ifEmpty { "-" }}; ATI: ${i.version ?: "-"}; descripción: ${i.descripcion ?: "no informa"}")
                appendLine("Voltaje: ${i.voltaje ?: "no informa"}")
                appendLine("Protocolo: ${i.protocolo ?: "-"} (${sesion.protocolo ?: "?"})")
                appendLine("VIN sin número de serie: ${i.vinParcial ?: "no informa"}${i.anio?.let { ", modelo $it" } ?: ""}")
                appendLine("Computadora: ${i.computadora ?: "no informa"}")
                val p = i.pidsSoportados
                appendLine("Datos en vivo: velocidad ${sn(0x0D in p)}, rpm ${sn(0x0C in p)}, temperatura ${sn(0x05 in p)}")
            }.trimEnd()
        } catch (e: Exception) {
            tecnico("No se pudieron leer los datos del auto: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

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
            _adaptador.value = EstadoAdaptador.SIN_CONEXION
        }
        conexion = null
    }

    /** Cierra la conexión después de un error: el adaptador figura "no responde". Solo con [candado] tomado. */
    private fun noResponde() {
        cerrarConexionTomada()
        _adaptador.value = EstadoAdaptador.NO_RESPONDE
    }

    suspend fun cerrarConexion() = withContext(Dispatchers.IO) {
        candado.withLock { cerrarConexionTomada() }
        _adaptador.value = EstadoAdaptador.SIN_CONEXION
        _vivo.value = null
    }

    /**
     * Lee velocidad, RPM y temperatura y, si corresponde, avisa con la voz (ver [VigiaViaje]).
     * @return true si se pudo leer; false si no hay adaptador o no se pudo conectar.
     */
    suspend fun vigilarViaje(context: Context): Boolean = withContext(Dispatchers.IO) {
        candado.withLock {
            val a = _ajustes.value
            val direccion = a.direccionAdaptador ?: return@withLock false
            try {
                // Sin el Bluetooth del auto el adaptador lo busca la revisión (cada 30 s): no probar dos veces.
                val c = conexion
                    ?: if (a.siguePorAdaptador) return@withLock false
                    else abrirConexion(context, direccion, System.currentTimeMillis())
                // Sin registro: cada 5 segundos llenaría el registro técnico; se anotan solo los cambios.
                val sesion = SesionElm(c.transporte)
                val velocidad = sesion.leerVelocidad()
                val rpm = sesion.leerRpm()
                // Se lee aunque el aviso de motor caliente esté apagado: se muestra en el estado.
                val temperatura = sesion.leerTemperatura()
                val ahora = System.currentTimeMillis()
                _vivo.value = Vivo(ahora, velocidad, rpm, temperatura)
                val enMarcha = rpm?.let { it >= RPM_EN_MARCHA }
                verMotor(enMarcha)
                anotarSinAuto(enMarcha)
                val config = listOf(a.avisoLuces, a.velocidadAviso, a.minutosAviso, a.avisoTemperatura, a.temperaturaMaxima, a.avisoCinturon, a.velocidadCinturon)
                val v = vigia?.takeIf { vigiaConfig == config }
                    ?: VigiaViaje(
                        a.velocidadAviso, a.minutosAviso * 60, a.temperaturaMaxima,
                        avisarLuces = a.avisoLuces, avisarTemperatura = a.avisoTemperatura,
                        avisarCinturon = a.avisoCinturon, velocidadCinturon = a.velocidadCinturon,
                    ).also {
                        // Cambiar los ajustes en pleno viaje no repite un aviso ya dado.
                        vigia?.let { viejo -> it.marcarAvisados(viejo.lucesAvisadas, viejo.cinturonAvisado) }
                        vigia = it
                        vigiaConfig = config
                    }
                val motorAntes = v.motorEncendido
                val avisos = v.actualizar(ahora, velocidad, rpm, temperatura)
                if (v.motorEncendido != motorAntes && v.motorEncendido != null) {
                    tecnico("Motor ${if (v.motorEncendido == true) "en marcha" else "apagado"} (${rpm ?: "?"} rpm)")
                    if (v.motorEncendido == false) terminarViaje()
                    if (motorAntes == true && v.motorEncendido == false && borrarAlApagar) {
                        // Se borra enseguida. Lo que hay que hacer se dijo antes, con el motor en
                        // marcha (ver revisarYActuar): acá ya pueden estar sacando la llave y no se
                        // escucharía. La voz habla recién al terminar ("ya podés apagar el contacto").
                        motorParado = true
                        esperandoContacto = true
                        tecnico("Motor apagado con un código esperando: se borra ahora")
                        Notificaciones.motorParado(context, t(R.string.esperar_contacto))
                    }
                    if (motorAntes == false && v.motorEncendido == true) {
                        nuevoViaje("el motor se volvió a prender")
                        motorRearrancado = true
                    }
                }
                if (enMarcha == true) resumen.lectura(ahora, temperatura)
                for (aviso in avisos) avisar(context, aviso)
                anotarMezclaEnMarcha(sesion, _vivo.value)
                true
            } catch (e: Exception) {
                tecnico("Vigilancia del viaje: ${e.javaClass.simpleName}: ${e.message}")
                noResponde()
                if (e is ObdException) terminarBusqueda(context, "el auto no responde")
                // Los últimos valores quedan a la vista (la pantalla los muestra apagados si son
                // viejos): con un error suelto del adaptador no desaparecen y vuelven.
                false
            }
        }
    }

    private fun avisar(context: Context, aviso: AvisoViaje) {
        when (aviso) {
            is AvisoViaje.Luces -> {
                tecnico("Recordatorio de luces: ${aviso.velocidad} km/h")
                registrar(TipoEvento.LUCES, emptyList(), t(R.string.evento_luces_texto, Unidades.textoVelocidad(app, aviso.velocidad)))
                Voz.decir(context, Frases.luces(context))
                Notificaciones.luces(context, aviso.velocidad)
            }

            is AvisoViaje.Cinturon -> {
                // Solo la voz: un aviso por viaje en el historial lo llenaría.
                tecnico("Recordatorio del cinturón")
                Voz.decir(context, Frases.cinturon(context))
            }

            is AvisoViaje.Temperatura -> {
                tecnico("Aviso de temperatura: ${aviso.grados} °C")
                registrar(TipoEvento.TEMPERATURA, emptyList(), t(R.string.evento_motor_texto, Unidades.textoTemperatura(app, aviso.grados)))
                Voz.decir(context, Frases.motor(context, aviso.grados))
                Notificaciones.temperatura(context, aviso.grados)
            }
        }
    }

    private const val INTENTOS_CONEXION = 3
    private const val RPM_EN_MARCHA = 300
    private const val INCOMPLETAS_MAXIMAS = 4
    private const val MEZCLA_CADA_MS = 30_000L
    private const val INFO_CADA_MS = 30 * 60_000L

    /** Sin el Bluetooth del auto, cuánto se sigue buscando el adaptador desde la última respuesta del auto. */
    private const val BUSQUEDA_MS = 30 * 60_000L
    private const val RECHAZOS_PARA_APRENDER = 2
    private const val ESPERA_ENTRE_INTENTOS_MS = 10_000L

    private fun leerMezcla(sesion: SesionElm): AjusteMezcla? = try {
        sesion.leerAjusteMezcla().takeUnless { it.vacio }?.also {
            tecnico("Corrección de mezcla: corto ${porcentaje(it.corto)}, largo ${porcentaje(it.largo)}")
        }
    } catch (e: Exception) {
        null
    }

    /** Las condiciones en que apareció la falla, al registro técnico: el borrado las elimina. */
    private fun anotarCuadroCongelado(sesion: SesionElm) {
        try {
            val c = sesion.leerCuadroCongelado()
            tecnico(
                if (c == null) "El auto no guardó las condiciones de la falla"
                else "Condiciones al detectar ${c.codigo}: ${c.rpm ?: "?"} rpm, ${c.velocidad ?: "?"} km/h, " +
                    "carga ${c.carga ?: "?"} %, ${c.temperatura ?: "?"} °C, admisión ${c.presionAdmision ?: "?"} kPa, " +
                    "corto ${porcentaje(c.mezcla.corto)}, largo ${porcentaje(c.mezcla.largo)}",
            )
        } catch (e: Exception) {
            tecnico("No se pudieron leer las condiciones de la falla: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun porcentaje(v: Double?): String = v?.let { String.format(java.util.Locale.getDefault(), "%+.1f %%", it) } ?: "-"

    /** Lecturas en marcha desde el último borrado, también de viajes anteriores. Solo con [candado] tomado. */
    private val mezclaEnMarcha by lazy { PromedioMezcla().also { it.deTexto(almacen.mezclaEnMarcha) } }
    private var mezclaLeida = 0L
    private val filtroMezcla = FiltroMezcla()

    /**
     * Cada [MEZCLA_CADA_MS], con el motor en marcha y la sonda regulando, guarda la corrección de
     * mezcla: al borrar (casi siempre recién arrancado) la de corto plazo todavía da 0. En el
     * registro técnico van también las lecturas sin regular, solo si algo cambió ([FiltroMezcla]).
     * [vivo]: lo que se acaba de leer, para no pedirlo otra vez.
     */
    private fun anotarMezclaEnMarcha(sesion: SesionElm, vivo: Vivo? = null) {
        val ahora = System.currentTimeMillis()
        if (ahora - mezclaLeida < MEZCLA_CADA_MS) return
        mezclaLeida = ahora
        try {
            val rpm = (if (vivo != null) vivo.rpm else sesion.leerRpm()) ?: return
            if (rpm < RPM_EN_MARCHA) return
            val regulando = sesion.enLazoCerrado()
            val mezcla = sesion.leerAjusteMezcla()
            if (mezcla.vacio) return
            val velocidad = if (vivo != null) vivo.velocidad else sesion.leerVelocidad()
            val temperatura = if (vivo != null) vivo.temperatura else sesion.leerTemperatura()
            if (filtroMezcla.anotar(ahora, mezcla, regulando, temperatura)) {
                // La carga y la presión de admisión dicen si falta más gas al exigir el motor.
                val carga = sesion.leerCarga()
                val presion = sesion.leerPresionAdmision()
                val admision = sesion.leerTemperaturaAdmision()
                tecnico(
                    "Mezcla: corto ${porcentaje(mezcla.corto)}, largo ${porcentaje(mezcla.largo)}, " +
                        "${if (regulando) "sonda regulando" else "sin regular"}, $rpm rpm, " +
                        "${velocidad ?: "?"} km/h, ${temperatura ?: "?"} °C, " +
                        "carga ${carga ?: "?"} %, admisión ${presion ?: "?"} kPa y ${admision ?: "?"} °C",
                )
            }
            if (!regulando) return
            resumen.mezcla(mezcla)
            mezclaEnMarcha.agregar(mezcla)
            almacen.mezclaEnMarcha = mezclaEnMarcha.aTexto()
        } catch (e: Exception) {
            // Es un dato extra: si la conexión se cortó, lo ve la próxima lectura.
            tecnico("No se pudo leer la mezcla en marcha: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** Después de borrar, la computadora empieza a aprender de nuevo: lo anterior ya no vale. */
    private fun olvidarMezclaEnMarcha() {
        mezclaEnMarcha.vaciar()
        filtroMezcla.reiniciar()
        almacen.mezclaEnMarcha = ""
    }

    /**
     * Para el historial, cada dato en su renglón: el promedio en marcha y la corrección de mezcla de
     * este momento, lo que haya de las dos.
     */
    private fun textoMezcla(m: AjusteMezcla?): String {
        val partes = listOfNotNull(
            mezclaEnMarcha.promedio()?.let { t(R.string.ajuste_mezcla_marcha, porcentaje(it.corto), porcentaje(it.largo)) },
            m?.let { t(R.string.ajuste_mezcla, porcentaje(it.corto), porcentaje(it.largo)) },
        )
        return partes.joinToString("") { "\n$it" }
    }

    /**
     * La falla del GNC se borra demasiado seguido: no es para tapar, es señal de que la mezcla está
     * pobre a gas. Se avisa (notificación, sin voz) como mucho una vez por semana.
     */
    private fun avisarSiEsMuySeguido(context: Context, codigos: List<String>) {
        val ahora = System.currentTimeMillis()
        val borrados = _historial.value.filter { it.tipo == TipoEvento.BORRADO }.map { it.momento }
        if (!FrecuenciaBorrados.debeAvisar(borrados, ahora, almacen.avisoFrecuencia)) return
        almacen.avisoFrecuencia = ahora
        val n = FrecuenciaBorrados.cuantos(borrados, ahora)
        val aviso = t(R.string.frecuencia_aviso, codigos.joinToString(), n)
        tecnico("Se borró $n veces en 7 días: se avisa que revisen la calibración")
        registrar(TipoEvento.INFO, codigos, aviso)
        Notificaciones.calibracion(context, aviso)
    }

    /** El motor está en marcha, según las RPM; null si el auto no las informa. */
    private fun motorEnMarcha(sesion: SesionElm): Boolean? = try {
        sesion.leerRpm()?.let { it >= RPM_EN_MARCHA }.also { verMotor(it) }
    } catch (e: Exception) {
        null
    }

    /**
     * El auto contestó sin el Bluetooth del auto conectado. Si el motor anda, se sigue el viaje
     * por el adaptador (por ejemplo, "Revisar ahora" al volver al auto, si la radio no se
     * reconectó), y si dura queda anotado en el historial. Solo con [candado] tomado.
     */
    private fun seguirSinAuto(context: Context, sesion: SesionElm) {
        val enMarcha = motorEnMarcha(sesion)
        val siguiendo = _ajustes.value.siguePorAdaptador
        if (!siguiendo && enMarcha != true) return
        if (!siguiendo) {
            empezarBusqueda()
            cambiarAjustes { it.copy(siguePorAdaptador = true) }
            ServicioMonitor.ajustesCambiados(context)
        }
        anotarSinAuto(enMarcha)
    }

    /**
     * Anota en el historial que se sigue por el adaptador, si el corte ya duró lo suficiente y el
     * motor sigue andando (ver [AvisoSinAuto]).
     */
    private fun anotarSinAuto(enMarcha: Boolean?) {
        if (avisoSinAuto.lectura(System.currentTimeMillis(), enMarcha)) registrarInfo(t(R.string.sigue_por_adaptador))
    }

    /** @return false si el auto no contestó todos los pedidos de códigos ([Revision.incompleta]). */
    private fun revisarYActuar(context: Context, sesion: SesionElm, conocidos: Set<String>, borrarPendientesInicio: Boolean): Boolean {
        val soloParado = _ajustes.value.borrarConMotorParado
        // Solo lectura: se revisa igual, pero no se manda ningún borrado automático.
        val soloLectura = !_ajustes.value.borrarAutomatico
        // En los autos que solo borran con el motor parado no se intenta con el motor en marcha.
        // Con el motor parado se borra todo, también los pendientes: es el principio o el final del viaje.
        val esperarMotor = !soloLectura && soloParado && motorEnMarcha(sesion) == true
        val borrarPendientes = soloParado || borrarPendientesInicio
        // La corrección de mezcla se lee justo antes de borrar: el borrado suele reiniciar lo aprendido.
        var mezcla: AjusteMezcla? = null
        val r = sesion.revisar(
            conocidos, permitirBorrar = !esperarMotor && !soloLectura, borrarPendientes = borrarPendientes,
            antesDeBorrar = {
                mezcla = leerMezcla(sesion)
                anotarCuadroCongelado(sesion)
            },
        )
        when (val d = r.decision) {
            is Decision.SinFallas -> if (r.incompleta) {
                // No contestó: no se sabe si no hay fallas, así que lo que se estaba esperando sigue.
                terminar(t(R.string.sin_fallas), r.confirmados, r.pendientes, emptyList())
            } else {
                borrarAlApagar = false
                almacen.gncBloqueadas = emptySet()
                gncSinBorrar = emptySet()
                // Un pendiente dejado para este viaje que ya no está (la computadora lo retiró
                // sola): no queda anotado, o un Check Engine posterior se tomaría como suyo.
                almacen.postergados = emptySet()
                if (esperandoContacto) {
                    // El código ya no estaba: no hace falta esperar más.
                    esperandoContacto = false
                    Voz.decir(context, t(R.string.voz_listo_contacto))
                    Notificaciones.motorParado(context, t(R.string.voz_listo_contacto))
                }
                almacen.ultimasDesconocidas = emptySet()
                almacen.ultimasConfirmadas = emptySet()
                terminar(t(R.string.sin_fallas), r.confirmados, r.pendientes, emptyList())
            }

            is Decision.BorrarConocidas -> {
                almacen.gncBloqueadas = emptySet()
                almacen.ultimasDesconocidas = emptySet()
                almacen.ultimasConfirmadas = emptySet()
                when {
                    soloLectura -> {
                        // Se anota una vez cada código (sin voz): no en cada revisión.
                        val nuevos = d.codigos.toSet() - gncSinBorrar
                        gncSinBorrar = d.codigos.toSet()
                        if (nuevos.isNotEmpty()) {
                            tecnico("Solo lectura: ${nuevos.joinToString()} no se borra")
                            registrar(TipoEvento.INFO, nuevos.toList(), t(R.string.solo_lectura_evento) + textoMezcla(leerMezcla(sesion)))
                        }
                        terminar(t(R.string.solo_lectura_estado, d.codigos.joinToString()), r.confirmados, r.pendientes, emptyList())
                    }

                    esperarMotor -> {
                        borrarAlApagar = true
                        tecnico("Para borrar ${d.codigos.joinToString()}: este auto solo borra con el motor parado, se borra al apagarlo")
                        // Se explica qué hacer al llegar, con la voz, una vez por viaje: si la luz ya
                        // está prendida, o si al empezar el viaje el motor ya andaba y el código sigue
                        // (no se pudo borrar ni al apagar el motor ni al poner el contacto).
                        val noSeLlego = inicioDeViaje
                        if ((r.confirmados.isNotEmpty() || noSeLlego) && !avisoEsperaDado) {
                            avisoEsperaDado = true
                            val aviso = if (noSeLlego) {
                                t(R.string.aviso_contacto_perdido, d.codigos.joinToString())
                            } else {
                                t(R.string.aviso_contacto_luz, r.confirmados.joinToString())
                            }
                            tecnico(if (noSeLlego) "No se pudo borrar ni al apagar ni al arrancar: se avisa qué hacer" else "Luz prendida: se avisa qué hacer al llegar")
                            registrar(TipoEvento.INFO, d.codigos, aviso)
                            Notificaciones.motorParado(context, aviso)
                            Voz.decir(context, t(R.string.voz_aviso_contacto))
                        }
                        terminar(t(R.string.borrar_al_apagar, d.codigos.joinToString()), r.confirmados, r.pendientes, emptyList())
                    }

                    r.postergado -> {
                        tecnico("Pendiente del GNC: ya se borró en este viaje, se borra al empezar el próximo")
                        almacen.postergados = almacen.postergados + d.codigos
                        terminar(t(R.string.pendiente_postergado, d.codigos.joinToString()), emptyList(), r.pendientes, emptyList())
                    }

                    r.borrado && r.despuesDeBorrar.isEmpty() -> {
                        val txt = if (r.confirmados.isEmpty()) {
                            t(R.string.borrado_pendiente)
                        } else {
                            t(R.string.borrado_apagado)
                        }
                        registrar(TipoEvento.BORRADO, d.codigos, txt + textoMezcla(mezcla))
                        olvidarMezclaEnMarcha()
                        almacen.borradosAceptados += 1
                        avisarSiEsMuySeguido(context, d.codigos)
                        borrarAlApagar = false
                        almacen.rechazosConMotor = 0
                        if (esperandoContacto) {
                            esperandoContacto = false
                            Voz.decir(context, t(R.string.voz_listo_contacto))
                            Notificaciones.motorParado(context, t(R.string.listo_contacto, d.codigos.joinToString()))
                        }
                        // Uno que se había dejado para el próximo viaje prendió la luz: en este auto
                        // conviene borrar en el momento. Se avisa (no se cambia el ajuste solo).
                        val seConfirmaron = r.confirmados.filter { it in almacen.postergados }
                        almacen.postergados = emptySet()
                        if (seConfirmaron.isNotEmpty() && _ajustes.value.borrarAlInicio) {
                            val aviso = t(R.string.sugerir_borrar_ya, seConfirmaron.joinToString())
                            tecnico("Se prendió la luz con un pendiente postergado: ${seConfirmaron.joinToString()}")
                            registrar(TipoEvento.ERROR, seConfirmaron, aviso)
                            Notificaciones.error(context, aviso)
                        }
                        terminar(t(R.string.se_borro, d.codigos.joinToString()), emptyList(), r.pendientesDespues, emptyList())
                    }

                    r.borrado -> {
                        olvidarMezclaEnMarcha()
                        val txt = t(R.string.siguen_tras_borrar, r.despuesDeBorrar.joinToString())
                        registrar(TipoEvento.ERROR, r.despuesDeBorrar, txt)
                        Notificaciones.error(context, txt)
                        terminar(txt, r.despuesDeBorrar, r.pendientes, emptyList())
                    }

                    !soloParado && motorEnMarcha(sesion) == true -> {
                        almacen.borradosRechazados += 1
                        rechazoConMotor(context, d.codigos, r.confirmados, r.pendientes)
                    }

                    else -> {
                        almacen.borradosRechazados += 1
                        val txt = t(R.string.rechazo_borrado_motor)
                        registrar(TipoEvento.ERROR, d.codigos, txt)
                        Notificaciones.error(context, txt)
                        terminar(txt, r.confirmados, r.pendientes, emptyList())
                    }
                }
            }

            is Decision.HayDesconocidas -> {
                // Con una desconocida no se borra nada, a propósito: no se espera al motor parado
                // (si se estaba esperando, no se "perdió" el borrado) y un pendiente del GNC que
                // se había dejado para el próximo viaje no es lo que prende la luz.
                borrarAlApagar = false
                esperandoContacto = false
                almacen.postergados = emptySet()
                // En solo lectura no hay nada que "desbloquear": no se iba a borrar igual.
                if (!soloLectura) avisarGncBloqueada(context, d, r.confirmados)
                val nuevas = d.desconocidas.toSet()
                // Las que ya prenden la luz. Las pendientes solo van en la notificación: la voz
                // avisa recién cuando la falla prende el Check Engine.
                val confirmadas = nuevas - d.soloPendientes.toSet()
                val confirmadasNuevas = confirmadas - almacen.ultimasConfirmadas
                if (nuevas != almacen.ultimasDesconocidas || confirmadasNuevas.isNotEmpty()) {
                    almacen.ultimasDesconocidas = nuevas
                    val txt = t(R.string.no_se_borro_detalle, d.desconocidas.joinToString("; ") {
                        if (it in d.soloPendientes) t(R.string.pendiente_sin_luz, conDescripcion(it)) else conDescripcion(it)
                    })
                    registrar(TipoEvento.FALLA_NUEVA, (r.confirmados + r.pendientes).distinct(), txt)
                    Notificaciones.fallaDesconocida(context, d.desconocidas, d.soloPendientes)
                    if (confirmadasNuevas.isEmpty()) {
                        tecnico("Falla desconocida solo pendiente: notificación sin aviso hablado")
                    } else if (_ajustes.value.alarmaDesconocidas) {
                        tecnico("Aviso hablado por falla desconocida: ${confirmadas.joinToString()}")
                        Voz.decir(context, Frases.fallas(context, confirmadas.sorted()))
                    }
                }
                almacen.ultimasConfirmadas = confirmadas
                terminar(
                    t(R.string.falla_desconocida_estado, d.desconocidas.joinToString()),
                    r.confirmados, r.pendientes, d.desconocidas,
                )
            }
        }
        return !r.incompleta
    }

    /**
     * El auto rechazó el borrado con el motor en marcha. Una vez puede ser un error suelto: se
     * vuelve a probar en la revisión siguiente. Si lo rechaza [RECHAZOS_PARA_APRENDER] veces
     * seguidas, la app aprende que este auto solo borra con el motor parado y lo avisa.
     */
    private fun rechazoConMotor(context: Context, codigos: List<String>, confirmados: List<String>, pendientes: List<String>) {
        val n = almacen.rechazosConMotor + 1
        if (n < RECHAZOS_PARA_APRENDER) {
            almacen.rechazosConMotor = n
            tecnico("Borrado rechazado con el motor en marcha ($n): se vuelve a probar en la próxima revisión")
            terminar(t(R.string.rechazo_reintenta), confirmados, pendientes, emptyList())
            return
        }
        almacen.rechazosConMotor = 0
        cambiarAjustes { it.copy(borrarConMotorParado = true) }
        // Para que empiece a vigilar el motor aunque estén apagados los avisos del viaje.
        ServicioMonitor.ajustesCambiados(context)
        borrarAlApagar = true
        avisoEsperaDado = true
        tecnico("Borrado rechazado $n veces seguidas con el motor en marcha: desde ahora se borra con el motor parado")
        val aviso = t(R.string.motor_parado_aprendido)
        registrar(TipoEvento.INFO, codigos, aviso)
        Notificaciones.motorParado(context, aviso)
        Voz.decir(context, t(R.string.voz_aviso_contacto))
        terminar(t(R.string.borrar_al_apagar, codigos.joinToString()), confirmados, pendientes, emptyList())
    }

    fun infoAuto(): String? = almacen.infoAuto
    fun borradosAceptados(): Int = almacen.borradosAceptados
    fun borradosRechazados(): Int = almacen.borradosRechazados

    /** El usuario pidió olvidar lo aprendido: se vuelve a probar con el motor en marcha. */
    fun olvidarMotorParado(context: Context) {
        almacen.rechazosConMotor = 0
        borrarAlApagar = false
        cambiarAjustes { it.copy(borrarConMotorParado = false) }
        ServicioMonitor.ajustesCambiados(context)
        tecnico("Se olvidó que este auto solo borra con el motor parado")
    }

    /**
     * Un código del GNC prendió la luz, pero no se borra porque hay otra falla, desconocida y
     * todavía pendiente (si estuviera confirmada, ya avisa la voz por esa falla). Sin este aviso la
     * luz quedaría prendida sin explicación. Se avisa una vez por cada código que prende la luz.
     */
    private fun avisarGncBloqueada(context: Context, d: Decision.HayDesconocidas, confirmados: List<String>) {
        val conLuz = d.conocidas.filter { it in confirmados }.toSet()
        val desconocidasConLuz = d.desconocidas.filter { it !in d.soloPendientes }
        if (conLuz.isEmpty() || desconocidasConLuz.isNotEmpty()) {
            almacen.gncBloqueadas = conLuz
            return
        }
        val nuevas = conLuz - almacen.gncBloqueadas
        almacen.gncBloqueadas = conLuz
        if (nuevas.isEmpty()) return
        val txt = t(R.string.gnc_bloqueada, conLuz.sorted().joinToString(), d.soloPendientes.joinToString { conDescripcion(it) })
        tecnico("Luz prendida por ${conLuz.joinToString()} (GNC), sin borrar por la pendiente ${d.soloPendientes.joinToString()}")
        registrar(TipoEvento.ERROR, (conLuz + d.soloPendientes).toList(), txt)
        Notificaciones.error(context, txt)
        if (_ajustes.value.alarmaDesconocidas) Voz.decir(context, t(R.string.voz_gnc_bloqueada))
    }

    private fun borrarManual(context: Context, sesion: SesionElm) {
        val antes = sesion.leerConfirmados()
        anotarCuadroCongelado(sesion)
        val (aceptado, despues) = sesion.borrarYVerificar()
        if (aceptado) olvidarMezclaEnMarcha()
        if (aceptado && despues.isEmpty()) {
            almacen.gncBloqueadas = emptySet()
            almacen.ultimasDesconocidas = emptySet()
            almacen.ultimasConfirmadas = emptySet()
            registrar(TipoEvento.BORRADO_MANUAL, antes, t(R.string.borrado_desde_app))
            terminar(t(R.string.se_borraron_todos), emptyList(), emptyList(), emptyList())
        } else {
            val txt = if (aceptado) t(R.string.siguen, despues.joinToString()) else t(R.string.rechazo_borrado)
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

    /** Para las capturas de pantalla (solo la compilación de depuración lo usa): datos de ejemplo. */
    fun simular(estado: Estado, eventos: List<Evento>, vivo: Vivo?) {
        _estado.value = estado
        _historial.value = eventos
        _vivo.value = vivo
        _adaptador.value = if (vivo != null) EstadoAdaptador.CONECTADO else EstadoAdaptador.SIN_CONEXION
    }

    fun registrarInfo(texto: String) = registrar(TipoEvento.INFO, emptyList(), texto)

    private fun registrar(tipo: TipoEvento, codigos: List<String>, texto: String) {
        _historial.value = almacen.agregar(Evento(System.currentTimeMillis(), tipo, codigos, texto))
    }

    fun conDescripcion(codigo: String): String =
        Descripciones.de(app, codigo)?.let { "$codigo ($it)" } ?: codigo
}

private fun <T> MutableStateFlow<T>.updateAndGet(f: (T) -> T): T {
    while (true) {
        val anterior = value
        val nuevo = f(anterior)
        if (compareAndSet(anterior, nuevo)) return nuevo
    }
}
