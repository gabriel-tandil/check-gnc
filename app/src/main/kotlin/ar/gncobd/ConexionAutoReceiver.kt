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
        // Se seguía por el adaptador después de un corte con el motor en marcha: es el mismo viaje.
        val mismoViaje = conectado && ajustes.siguePorAdaptador
        if (conectado) {
            Monitor.detenidoHastaConexion = false
            if (mismoViaje) Monitor.tecnico("Volvió el Bluetooth del auto: sigue el mismo viaje")
            else Monitor.nuevoViaje("conexión con el auto")
        }
        // Un corte con el motor andando no es el fin del viaje (ver Ajustes.siguePorAdaptador).
        val seguir = !conectado && Monitor.motorAndabaHacePoco()
        if (seguir) Monitor.empezarBusqueda()
        Monitor.cambiarAjustes { it.copy(autoConectado = conectado, siguePorAdaptador = seguir) }
        if (conectado) {
            try {
                ServicioMonitor.enviar(context, ServicioMonitor.ACCION_AUTO_CONECTADO)
            } catch (e: Exception) {
                Monitor.registrarInfo("Android no dejó arrancar el monitoreo al conectar con el auto: ${e.message}")
            }
        } else if (seguir) {
            // Revisa enseguida: si en realidad se apagó el contacto, el auto no contesta y se
            // termina el viaje como siempre; si el celular se alejó, se sigue buscando el adaptador.
            try {
                ServicioMonitor.enviar(context, ServicioMonitor.ACCION_REVISAR_AHORA, "se cortó el Bluetooth del auto")
            } catch (e: Exception) {
                Monitor.registrarInfo("Android no dejó seguir revisando sin el Bluetooth del auto: ${e.message}")
            }
        } else {
            // Corta la revisión; el servicio sigue si está en "Arrancar sola al prender el celular".
            ServicioMonitor.ajustesCambiados(context)
        }
    }
}
