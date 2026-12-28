package ar.gncobd

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat

/**
 * Escucha cuando el celular se conecta o se desconecta del Bluetooth del auto (el equipo de audio o manos libres).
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
        if (!ajustes.activa) {
            // Apagada: solo se lleva la cuenta, para que al prenderla sepa si está en el auto.
            Monitor.cortePendiente = false
            Monitor.cambiarAjustes { it.copy(autoConectado = conectado, siguePorAdaptador = false) }
            return
        }
        // Muchas radios se desconectan y reconectan en menos de un segundo, sobre todo al dar
        // arranque (baja la tensión). Un corte cuenta recién si dura unos segundos (ver
        // ServicioMonitor.ACCION_AUTO_DESCONECTADO): si vuelve antes, no pasó nada.
        if (conectado && Monitor.cortePendiente) {
            Monitor.cortePendiente = false
            Monitor.tecnico("Volvió enseguida: no cuenta como corte")
            return
        }
        if (!conectado) {
            Monitor.cortePendiente = true
            Monitor.cortesAuto++
            try {
                ServicioMonitor.enviar(context, ServicioMonitor.ACCION_AUTO_DESCONECTADO)
            } catch (e: Exception) {
                Monitor.autoDesconectado(context)
            }
            return
        }
        // Se seguía por el adaptador después de un corte con el motor en marcha: es el mismo viaje.
        Monitor.detenidoHastaConexion = false
        if (ajustes.siguePorAdaptador) Monitor.tecnico("Volvió el Bluetooth del auto: sigue el mismo viaje")
        else Monitor.nuevoViaje("conexión con el auto")
        Monitor.cambiarAjustes { it.copy(autoConectado = true, siguePorAdaptador = false) }
        try {
            ServicioMonitor.enviar(context, ServicioMonitor.ACCION_AUTO_CONECTADO)
        } catch (e: Exception) {
            Monitor.registrarInfo("Android no dejó arrancar el monitoreo al conectar con el auto: ${e.message}")
        }
    }
}
