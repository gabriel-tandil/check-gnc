package ar.gncobd

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Servicio en primer plano. Puede estar:
 *  - residente: corriendo sin revisar, esperando la conexión con el auto ("Arrancar sola al prender el celular");
 *  - revisando: cada N minutos, mientras el auto está conectado o el monitoreo fijo está activo.
 * También hace las revisiones y los borrados pedidos desde la pantalla.
 */
class ServicioMonitor : Service() {

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var ciclo: Job? = null
    private var vigilancia: Job? = null
    private val bloqueoVigilancia by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gncobd:luces")
            .apply { setReferenceCounted(false) }
    }
    private var tareasSueltas = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Monitor.iniciar(this)
        // La notificación fija muestra si está revisando o esperando, y el último resultado.
        alcance.launch {
            combine(Monitor.estado, Monitor.ajustes, Monitor.idioma, Monitor.historial) { e, a, _, h ->
                Triple(e, a, h.filter { it.tipo == TipoEvento.BORRADO }.maxByOrNull { it.momento })
            }.collect { (e, a, borrado) ->
                val hora = e.ultimaRevision?.let { " (" + HORA.format(Date(it)) + ")" } ?: ""
                val texto = if (a.debeMonitorear || e.revisando) {
                    e.mensaje + hora
                } else {
                    if (e.ultimaRevision == null) {
                        Idioma.texto(this@ServicioMonitor, R.string.servicio_esperando)
                    } else {
                        Idioma.texto(this@ServicioMonitor, R.string.servicio_ultimo, e.mensaje + hora)
                    }
                }
                val ultimoBorrado = borrado?.let { Notificaciones.textoUltimoBorrado(this@ServicioMonitor, it) }
                Notificaciones.actualizarServicio(this@ServicioMonitor, texto, a.debeMonitorear, ultimoBorrado)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this, Notificaciones.ID_SERVICIO,
                Notificaciones.servicio(this, Monitor.estado.value.mensaje, Monitor.ajustes.value.debeMonitorear),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } catch (e: Exception) {
            // Sin permiso de Bluetooth Android no deja iniciar este tipo de servicio.
            Monitor.tecnico("Servicio: Android no dejó pasarlo a primer plano: ${e.javaClass.simpleName}: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        Monitor.tecnico("Servicio: ${intent?.action?.substringAfterLast('.') ?: "reiniciado por Android"}")
        when (intent?.action) {
            ACCION_DETENER -> {
                // Deja de revisar hasta la próxima vez que el celular se conecte al auto.
                Monitor.detenidoHastaConexion = true
                Monitor.cambiarAjustes { it.copy(monitoreoActivo = false, autoConectado = false) }
                actualizar()
            }

            ACCION_REVISAR_AHORA -> tarea {
                Monitor.revisar(this, intent.getStringExtra(EXTRA_MOTIVO) ?: "pedida desde la app")
            }

            ACCION_AUTO_DESCONECTADO -> {
                val corte = Monitor.cortesAuto
                alcance.launch {
                    delay(ESPERA_CORTE_MS)
                    // Si volvió a conectarse, o llegó otro corte (que tiene su propia espera), nada.
                    if (Monitor.cortePendiente && Monitor.cortesAuto == corte) {
                        Monitor.tecnico("Sigue desconectado después de ${ESPERA_CORTE_MS / 1000} s")
                        launch(Dispatchers.Main) { Monitor.autoDesconectado(this@ServicioMonitor) }
                    }
                }
            }

            ACCION_BORRAR_TODO -> tarea { Monitor.revisar(this, "pedida desde la app", borrarTodo = true) }

            ACCION_AUTO_CONECTADO -> when {
                ciclo?.isActive != true -> actualizar()
                // El equipo de audio suele avisar dos veces la conexión (llamadas y música): no repetir la revisión.
                Monitor.estado.value.revisando ||
                    System.currentTimeMillis() - (Monitor.estado.value.ultimaRevision ?: 0) < 60_000 ->
                    Monitor.tecnico("Servicio: ya se está revisando, no hace falta otra vez")
                // Si ya estaba revisando (monitoreo fijo), revisa enseguida en vez de esperar el intervalo.
                else -> tarea { Monitor.revisar(this, "conexión con el auto") }
            }

            // ACCION_ACTUALIZAR, ACCION_INICIAR, o reinicio del servicio por Android (intent null)
            else -> actualizar()
        }
        return if (Monitor.ajustes.value.servicioNecesario) START_STICKY else START_NOT_STICKY
    }

    /** Arranca o corta el ciclo de revisión según los ajustes, y detiene el servicio si ya no hace falta. */
    private fun actualizar() {
        if (Monitor.ajustes.value.debeMonitorear) {
            iniciarCiclo()
        } else if (ciclo != null) {
            Monitor.tecnico("Servicio: fin del ciclo de monitoreo")
            ciclo?.cancel()
            ciclo = null
        }
        actualizarVigilancia()
        actualizarConexion()
        detenerSiNoHaceFalta()
    }

    /** En el auto la conexión con el adaptador queda abierta; al bajar, se cierra. */
    private fun actualizarConexion() {
        val mantener = Monitor.ajustes.value.debeMonitorear
        if (Monitor.mantenerConexion == mantener) return
        Monitor.mantenerConexion = mantener
        if (!mantener) CoroutineScope(Dispatchers.IO).launch { Monitor.cerrarConexion() }
    }

    /**
     * Vigilancia del viaje: mientras se revisa (auto conectado o monitoreo fijo), con el aviso
     * de luces o el de temperatura activado, lee velocidad, RPM y temperatura cada 5 segundos.
     */
    private fun actualizarVigilancia() {
        val a = Monitor.ajustes.value
        // También para borrar al apagar el motor en los autos que solo borran con el motor parado.
        val debe = a.debeMonitorear && (a.avisoLuces || a.avisoTemperatura || a.avisoCinturon || a.borrarConMotorParado)
        if (debe && vigilancia?.isActive != true) {
            Monitor.tecnico("Servicio: empieza la vigilancia del viaje")
            vigilancia = alcance.launch {
                var fallos = 0
                while (isActive) {
                    // Que el celular no se duerma entre lecturas; se renueva en cada vuelta.
                    bloqueoVigilancia.acquire(60_000)
                    val leyo = Monitor.vigilarViaje(this@ServicioMonitor)
                    fallos = if (leyo) 0 else fallos + 1
                    if (Monitor.motorRearrancado) {
                        // Viaje nuevo sin desconectarse del auto: revisar ya, antes de que la
                        // computadora vuelva a detectar la falla con el motor caliente.
                        Monitor.motorRearrancado = false
                        Monitor.revisar(this@ServicioMonitor, "el motor se volvió a prender")
                    }
                    if (Monitor.motorParado) {
                        // Hay un código del GNC esperando y este auto solo borra con el motor parado.
                        Monitor.motorParado = false
                        Monitor.revisar(this@ServicioMonitor, "el motor se apagó")
                    }
                    // Un error suelto del adaptador se reintenta enseguida; si sigue sin poder
                    // (auto apagado, adaptador fuera de alcance), espera más.
                    delay(if (fallos in 0..FALLOS_RAPIDOS) 5_000 else 30_000)
                }
            }
        } else if (!debe && vigilancia != null) {
            Monitor.tecnico("Servicio: termina la vigilancia del viaje")
            terminarVigilancia()
        }
    }

    private fun terminarVigilancia() {
        vigilancia?.cancel()
        vigilancia = null
        Monitor.terminarViaje()
        if (bloqueoVigilancia.isHeld) bloqueoVigilancia.release()
        Voz.cerrar(this)
    }

    private fun iniciarCiclo() {
        if (ciclo?.isActive == true) return
        // Al retomar por el adaptador ("Revisar ahora" con el motor en marcha) sigue el mismo viaje.
        if (!Monitor.ajustes.value.siguePorAdaptador) Monitor.nuevoViaje("inicio del monitoreo")
        ciclo = alcance.launch {
            var reintentos = 0
            var motivo = "inicio del monitoreo"
            if (Monitor.ajustes.value.autoConectado) {
                // Al conectarse al auto el Bluetooth del celular está ocupado unos segundos con
                // las llamadas y la música: conectar al adaptador justo ahí suele fallar.
                delay(ESPERA_INICIAL_MS)
            }
            while (isActive) {
                val contesto = Monitor.revisar(this@ServicioMonitor, motivo)
                // Al subir al auto puede que el motor o el adaptador tarden: reintenta pronto unas veces.
                // Solo al conectarse al auto: con el monitoreo fijo, no contestar es lo normal.
                val alSubir = Monitor.ajustes.value.direccionAuto != null
                val espera = if (!contesto && Monitor.ajustes.value.siguePorAdaptador) {
                    // Sin el Bluetooth del auto: se busca el adaptador seguido hasta encontrarlo.
                    ESPERA_REINTENTO_MS
                } else if (!contesto && alSubir && reintentos < REINTENTOS_RAPIDOS) {
                    reintentos++
                    ESPERA_REINTENTO_MS
                } else if (contesto && Monitor.repetirPronto) {
                    ESPERA_INCOMPLETA_MS
                } else {
                    if (contesto) reintentos = 0
                    Monitor.ajustes.value.intervaloMin * 60_000L
                }
                motivo = when {
                    !contesto && Monitor.ajustes.value.siguePorAdaptador -> "buscando el adaptador"
                    espera == ESPERA_INCOMPLETA_MS -> "el auto no había contestado los códigos"
                    espera == ESPERA_REINTENTO_MS -> "reintento $reintentos de $REINTENTOS_RAPIDOS"
                    else -> "periódica"
                }
                Monitor.tecnico("Próxima revisión en ${espera / 1000} s")
                delay(espera)
                if (!Monitor.ajustes.value.debeMonitorear) break
            }
            val yo = coroutineContext[Job]
            launch(Dispatchers.Main) {
                if (ciclo === yo) ciclo = null
                actualizar()
            }
        }
    }

    private fun tarea(bloque: suspend () -> Unit) {
        tareasSueltas++
        alcance.launch {
            try {
                bloque()
            } finally {
                launch(Dispatchers.Main) {
                    tareasSueltas--
                    detenerSiNoHaceFalta()
                }
            }
        }
    }

    private fun detenerSiNoHaceFalta() {
        if (Monitor.ajustes.value.servicioNecesario || tareasSueltas > 0 || ciclo != null) return
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        Monitor.tecnico("Servicio: detenido")
        if (vigilancia != null) terminarVigilancia()
        Monitor.mantenerConexion = false
        // Fuera de [alcance], para que se cierre aunque el servicio se esté destruyendo.
        CoroutineScope(Dispatchers.IO).launch { Monitor.cerrarConexion() }
        alcance.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACCION_INICIAR = "ar.gncobd.INICIAR"
        const val ACCION_ACTUALIZAR = "ar.gncobd.ACTUALIZAR"
        const val ACCION_DETENER = "ar.gncobd.DETENER"
        const val ACCION_REVISAR_AHORA = "ar.gncobd.REVISAR_AHORA"
        const val ACCION_BORRAR_TODO = "ar.gncobd.BORRAR_TODO"
        const val ACCION_AUTO_CONECTADO = "ar.gncobd.AUTO_CONECTADO"
        const val ACCION_AUTO_DESCONECTADO = "ar.gncobd.AUTO_DESCONECTADO"

        /** Un corte del Bluetooth del auto cuenta si dura esto (las radios suelen ir y volver al dar arranque). */
        private const val ESPERA_CORTE_MS = 8_000L
        const val EXTRA_MOTIVO = "motivo"

        private const val REINTENTOS_RAPIDOS = 3

        /** Lecturas fallidas seguidas del viaje que se reintentan a los 5 s, antes de esperar 30 s. */
        private const val FALLOS_RAPIDOS = 2
        private const val ESPERA_INCOMPLETA_MS = 10_000L
        private const val ESPERA_REINTENTO_MS = 30_000L
        private const val ESPERA_INICIAL_MS = 6_000L

        private val HORA = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun enviar(context: Context, accion: String, motivo: String? = null) {
            val intent = Intent(context, ServicioMonitor::class.java).setAction(accion)
            if (motivo != null) intent.putExtra(EXTRA_MOTIVO, motivo)
            ContextCompat.startForegroundService(context, intent)
        }

        /**
         * Avisa que cambiaron los ajustes: el servicio arranca o corta la revisión, y se
         * detiene si ya no hace falta. Si no hace falta, no lo inicia.
         */
        fun ajustesCambiados(context: Context) {
            try {
                if (Monitor.ajustes.value.servicioNecesario) {
                    enviar(context, ACCION_ACTUALIZAR)
                } else {
                    context.stopService(Intent(context, ServicioMonitor::class.java))
                }
            } catch (e: Exception) {
                Monitor.tecnico("Servicio: no se pudo actualizar: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }
}
