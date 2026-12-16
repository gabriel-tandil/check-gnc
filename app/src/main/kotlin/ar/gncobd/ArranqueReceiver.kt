package ar.gncobd

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Al prender el celular (o actualizar la app) retoma el monitoreo si estaba activo. */
class ArranqueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Monitor.iniciar(context)
        Monitor.tecnico(if (intent.action == Intent.ACTION_BOOT_COMPLETED) "Celular encendido" else "App actualizada")
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // Recién prendido el celular todavía no está conectado al auto; avisa el receptor de Bluetooth.
            Monitor.cambiarAjustes { it.copy(autoConectado = false) }
        }
        if (Monitor.ajustes.value.debeMonitorear) {
            try {
                ServicioMonitor.enviar(context, ServicioMonitor.ACCION_INICIAR)
            } catch (_: Exception) {
                // Android puede negarse a iniciar el servicio; se retoma al abrir la app.
            }
        }
    }
}
