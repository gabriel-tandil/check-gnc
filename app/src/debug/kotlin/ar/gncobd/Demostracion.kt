package ar.gncobd

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Carga datos de ejemplo para sacar las capturas de pantalla en un emulador, sin auto ni
 * adaptador. Solo existe en la compilación de depuración:
 * adb shell am broadcast -n ar.gncobd/.Demostracion [--es que notificaciones | --es idioma es]
 */
class Demostracion : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Monitor.iniciar(context)
        // --es idioma <etiqueta>: elige el idioma de la app y no hace nada más (después se reabre).
        intent.getStringExtra("idioma")?.let {
            Idioma.elegir(context, it)
            Notificaciones.crearCanales(context)
            return
        }
        fun t(id: Int, vararg a: Any) = Idioma.texto(context, id, *a)
        Monitor.cambiarAjustes {
            it.copy(
                direccionAdaptador = "00:1D:A5:00:00:01", nombreAdaptador = "OBDII",
                direccionAuto = "00:1D:A5:00:00:02", nombreAuto = "Car audio", autoConectado = true,
                conocidos = setOf("P0171"),
                unidadVelocidad = Unidades.KMH, unidadTemperatura = Unidades.C,
            )
        }
        val ahora = System.currentTimeMillis()
        val min = 60_000L
        val dia = 24 * 60 * min
        val eventos = listOf(
            Evento(ahora - 3 * dia, TipoEvento.BORRADO, listOf("P0171"), t(R.string.borrado_apagado)),
            Evento(ahora - 2 * dia, TipoEvento.LUCES, emptyList(), t(R.string.notif_luces_texto, Unidades.textoVelocidad(context, 80))),
            Evento(ahora - dia, TipoEvento.BORRADO, listOf("P0171"), t(R.string.borrado_apagado)),
            Evento(ahora - 90 * min, TipoEvento.BORRADO, listOf("P0171"), t(R.string.borrado_apagado)),
            Evento(ahora - 70 * min, TipoEvento.NOTA, emptyList(), t(R.string.nota_nafta)),
            Evento(
                ahora - 40 * min, TipoEvento.VIAJE, emptyList(),
                t(R.string.viaje_resumen, 48, Unidades.textoTemperatura(context, 96)) + "\n" +
                    t(R.string.viaje_mezcla, "+2.3 %", "+8.6 %", "+11.7 %", "+10.2 %"),
            ),
        ).reversed()
        Monitor.simular(
            Estado(ultimaRevision = ahora - 2 * min, mensaje = t(R.string.borrado_apagado)),
            eventos,
            Vivo(ahora, 62, 2100, 89),
        )
        if (intent.getStringExtra("que") == "notificaciones") {
            // La de la falla, al final, para que quede arriba y abierta.
            Notificaciones.actualizarServicio(
                context, t(R.string.se_borro, "P0171"), false,
                Notificaciones.textoUltimoBorrado(context, eventos.first { it.tipo == TipoEvento.BORRADO }),
            )
            Notificaciones.luces(context, 80)
            Thread.sleep(300)
            Notificaciones.fallaDesconocida(context, listOf("P0300", "P0420"), listOf("P0420"))
        }
    }
}
