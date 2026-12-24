package ar.gncobd

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Al prender el celular (o actualizar la app) retoma el monitoreo si estaba activo. */
class ArranqueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACCIONES) return
        Monitor.iniciar(context)
        val encendido = intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        Monitor.tecnico(if (encendido) "Celular encendido" else "App actualizada")
        if (encendido) {
            // Recién prendido el celular todavía no está conectado al auto; avisa el receptor de Bluetooth.
            Monitor.cambiarAjustes { it.copy(autoConectado = false) }
        }
        // Si el celular ya estaba conectado al auto (por ejemplo, al actualizar la app en el viaje),
        // no va a llegar el aviso de conexión: se comprueba ahora.
        Monitor.comprobarAuto(context, if (encendido) "al prender el celular" else "al actualizar la app")
        if (Monitor.ajustes.value.servicioNecesario) {
            try {
                ServicioMonitor.enviar(context, ServicioMonitor.ACCION_INICIAR)
            } catch (_: Exception) {
                // Android puede negarse a iniciar el servicio; se retoma al abrir la app.
            }
        }
    }

    private companion object {
        // QUICKBOOT_POWERON: algunas marcas (Xiaomi, HTC) lo mandan en lugar de BOOT_COMPLETED.
        val ACCIONES = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
        )
    }
}
