package ar.gncobd

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat

/**
 * Escucha cuando el celular se conecta o se desconecta del Bluetooth del auto (SYNC).
 * Al conectarse arranca el monitoreo; al desconectarse lo detiene.
 *
 * Android permite iniciar un servicio en primer plano desde segundo plano al recibir
 * este aviso de Bluetooth, así que funciona aunque la app esté cerrada.
 */
class ConexionAutoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val conectado = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val dispositivo = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            ?: return
        Monitor.iniciar(context)
        val ajustes = Monitor.ajustes.value
        if (ajustes.direccionAuto == null || !dispositivo.address.equals(ajustes.direccionAuto, ignoreCase = true)) return
        val repetido = if (ajustes.autoConectado == conectado) " (ya figuraba así)" else ""
        Monitor.tecnico(
            "Bluetooth del auto (${ajustes.nombreAuto ?: dispositivo.address}): " +
                (if (conectado) "conectado" else "desconectado") + repetido,
        )
        // Una conexión siempre dispara la revisión, aunque figure conectado de antes: si se perdió
        // el aviso de desconexión del viaje anterior, ignorarla dejaría todo este viaje sin revisar.
        if (!conectado && repetido.isNotEmpty()) return
        Monitor.cambiarAjustes { it.copy(autoConectado = conectado) }
        if (conectado) {
            try {
                ServicioMonitor.enviar(context, ServicioMonitor.ACCION_AUTO_CONECTADO)
            } catch (e: Exception) {
                Monitor.registrarInfo("Android no dejó arrancar el monitoreo al conectar con el auto: ${e.message}")
            }
        } else if (!ajustes.monitoreoActivo) {
            // Si el servicio no está corriendo no hay nada que detener.
            context.stopService(Intent(context, ServicioMonitor::class.java))
        }
    }
}
