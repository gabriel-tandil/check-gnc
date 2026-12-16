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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Servicio en primer plano: revisa cada N minutos mientras el monitoreo está activo,
 * y también hace las revisiones y los borrados pedidos desde la pantalla.
 */
class ServicioMonitor : Service() {

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var ciclo: Job? = null
    private var tareasSueltas = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Monitor.iniciar(this)
        // La notificación fija muestra el último resultado.
        alcance.launch {
            Monitor.estado.collect { e ->
                val hora = e.ultimaRevision?.let { " (" + HORA.format(Date(it)) + ")" } ?: ""
                Notificaciones.actualizarServicio(this@ServicioMonitor, e.mensaje + hora)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this, Notificaciones.ID_SERVICIO,
                Notificaciones.servicio(this, Monitor.estado.value.mensaje),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } catch (e: Exception) {
            // Sin permiso de Bluetooth Android no deja iniciar este tipo de servicio.
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACCION_DETENER -> {
                // Se retoma la próxima vez que el celular se conecte al auto.
                Monitor.cambiarAjustes { it.copy(monitoreoActivo = false, autoConectado = false) }
                ciclo?.cancel()
                ciclo = null
                if (tareasSueltas == 0) detener()
            }

            ACCION_REVISAR_AHORA -> tarea { Monitor.revisar(this) }
            ACCION_BORRAR_TODO -> tarea { Monitor.revisar(this, borrarTodo = true) }
            ACCION_AUTO_CONECTADO ->
                // Si ya estaba revisando (monitoreo fijo), revisa enseguida en vez de esperar el intervalo.
                if (ciclo?.isActive == true) tarea { Monitor.revisar(this) } else iniciarCiclo()
            // ACCION_INICIAR, o reinicio del servicio por el sistema (intent null)
            else -> iniciarCiclo()
        }
        return if (Monitor.ajustes.value.debeMonitorear) START_STICKY else START_NOT_STICKY
    }

    private fun iniciarCiclo() {
        if (!Monitor.ajustes.value.debeMonitorear) {
            if (tareasSueltas == 0 && ciclo == null) detener()
            return
        }
        if (ciclo?.isActive == true) return
        ciclo = alcance.launch {
            var reintentos = 0
            while (isActive) {
                val contesto = Monitor.revisar(this@ServicioMonitor)
                // Al subir al auto puede que el motor o el adaptador tarden: reintenta pronto unas veces.
                val espera = if (!contesto && reintentos < REINTENTOS_RAPIDOS) {
                    reintentos++
                    ESPERA_REINTENTO_MS
                } else {
                    if (contesto) reintentos = 0
                    Monitor.ajustes.value.intervaloMin * 60_000L
                }
                delay(espera)
                if (!Monitor.ajustes.value.debeMonitorear) break
            }
            val yo = coroutineContext[Job]
            launch(Dispatchers.Main) {
                if (ciclo === yo) ciclo = null
                // Si mientras tanto se volvió a pedir el monitoreo, arranca un ciclo nuevo.
                if (Monitor.ajustes.value.debeMonitorear) iniciarCiclo()
                else if (tareasSueltas == 0 && ciclo == null) detener()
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
                    if (tareasSueltas == 0 && ciclo == null) detener()
                }
            }
        }
    }

    private fun detener() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        alcance.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACCION_INICIAR = "ar.gncobd.INICIAR"
        const val ACCION_DETENER = "ar.gncobd.DETENER"
        const val ACCION_REVISAR_AHORA = "ar.gncobd.REVISAR_AHORA"
        const val ACCION_BORRAR_TODO = "ar.gncobd.BORRAR_TODO"
        const val ACCION_AUTO_CONECTADO = "ar.gncobd.AUTO_CONECTADO"

        private const val REINTENTOS_RAPIDOS = 3
        private const val ESPERA_REINTENTO_MS = 30_000L

        private val HORA = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun enviar(context: Context, accion: String) {
            ContextCompat.startForegroundService(
                context, Intent(context, ServicioMonitor::class.java).setAction(accion),
            )
        }
    }
}
