package ar.gncobd

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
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
 *  - residente: corriendo sin revisar, esperando la conexión con el auto ("mantener activa");
 *  - revisando: cada N minutos, mientras el auto está conectado o el monitoreo fijo está activo.
 * También hace las revisiones y los borrados pedidos desde la pantalla.
 */
class ServicioMonitor : Service() {

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var ciclo: Job? = null
    private var tareasSueltas = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Monitor.iniciar(this)
        // La notificación fija muestra si está revisando o esperando, y el último resultado.
        alcance.launch {
            combine(Monitor.estado, Monitor.ajustes) { e, a -> e to a }.collect { (e, a) ->
                val hora = e.ultimaRevision?.let { " (" + HORA.format(Date(it)) + ")" } ?: ""
                val texto = if (a.debeMonitorear || e.revisando) {
                    e.mensaje + hora
                } else {
                    "Esperando la conexión con el auto" + (e.ultimaRevision?.let { ". Último: ${e.mensaje}$hora" } ?: "")
                }
                Notificaciones.actualizarServicio(this@ServicioMonitor, texto, a.debeMonitorear)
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
                Monitor.cambiarAjustes { it.copy(monitoreoActivo = false, autoConectado = false) }
                actualizar()
            }

            ACCION_REVISAR_AHORA -> tarea {
                Monitor.revisar(this, intent.getStringExtra(EXTRA_MOTIVO) ?: "pedida desde la app")
            }

            ACCION_BORRAR_TODO -> tarea { Monitor.revisar(this, "pedida desde la app", borrarTodo = true) }

            ACCION_GRABAR_LUCES -> tarea {
                Monitor.revisar(this, "pedida desde la app", grabarLuces = intent.getStringExtra(EXTRA_MOTIVO))
            }

            ACCION_AUTO_CONECTADO ->
                // Si ya estaba revisando (monitoreo fijo), revisa enseguida en vez de esperar el intervalo.
                if (ciclo?.isActive == true) tarea { Monitor.revisar(this, "conexión con el auto") } else actualizar()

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
        detenerSiNoHaceFalta()
    }

    private fun iniciarCiclo() {
        if (ciclo?.isActive == true) return
        ciclo = alcance.launch {
            var reintentos = 0
            var motivo = "inicio del monitoreo"
            while (isActive) {
                val contesto = Monitor.revisar(this@ServicioMonitor, motivo)
                // Al subir al auto puede que el motor o el adaptador tarden: reintenta pronto unas veces.
                val espera = if (!contesto && reintentos < REINTENTOS_RAPIDOS) {
                    reintentos++
                    ESPERA_REINTENTO_MS
                } else {
                    if (contesto) reintentos = 0
                    Monitor.ajustes.value.intervaloMin * 60_000L
                }
                motivo = if (espera == ESPERA_REINTENTO_MS) "reintento $reintentos de $REINTENTOS_RAPIDOS" else "periódica"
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
        /** Grabación guiada de la red; EXTRA_MOTIVO lleva la etiqueta (luces apagadas o bajas). */
        const val ACCION_GRABAR_LUCES = "ar.gncobd.GRABAR_LUCES"
        const val EXTRA_MOTIVO = "motivo"

        private const val REINTENTOS_RAPIDOS = 3
        private const val ESPERA_REINTENTO_MS = 30_000L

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
