package ar.gncobd

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object Notificaciones {
    private const val CANAL_SERVICIO = "servicio"
    private const val CANAL_FALLAS = "fallas"
    private const val CANAL_LUCES = "luces"
    // Un canal no puede cambiar de importancia una vez creado: el borrado del GNC pasó de
    // silencioso ("borrados") a notificación normal, así que usa un canal nuevo.
    private const val CANAL_BORRADOS = "borrados_gnc"

    const val ID_SERVICIO = 1
    private const val ID_FALLA = 2
    private const val ID_BORRADO = 3
    private const val ID_ERROR = 4
    private const val ID_LUCES = 5
    private const val ID_TEMPERATURA = 6
    private const val ID_MOTOR_PARADO = 7
    private const val ID_CALIBRACION = 8

    /** Crea los canales, o les cambia el nombre si cambió el idioma. */
    fun crearCanales(context: Context) {
        fun t(id: Int) = Idioma.texto(context, id)
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("borrados")
        // El sonido del aviso de luces es la voz: la notificación en sí es muda.
        nm.createNotificationChannel(
            NotificationChannel(CANAL_LUCES, t(R.string.canal_luces), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
            },
        )
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CANAL_SERVICIO, t(R.string.canal_servicio), NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CANAL_FALLAS, t(R.string.canal_fallas), NotificationManager.IMPORTANCE_HIGH),
            ),
        )
        // Los borrados del GNC ahora se muestran en la notificación fija: se quita el canal y
        // el aviso aparte que tenían las versiones anteriores.
        nm.deleteNotificationChannel(CANAL_BORRADOS)
        nm.cancel(ID_BORRADO)
    }

    private fun abrirApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** @param ultimoBorrado línea con el último borrado del GNC, o null si no hubo. */
    fun servicio(context: Context, texto: String, revisando: Boolean, ultimoBorrado: String? = null): Notification {
        val detener = PendingIntent.getService(
            context, 1,
            Intent(context, ServicioMonitor::class.java).setAction(ServicioMonitor.ACCION_DETENER),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CANAL_SERVICIO)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(Idioma.texto(context, if (revisando) R.string.notif_vigilando else R.string.notif_activa))
            .setContentText(texto)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(abrirApp(context))
        if (ultimoBorrado != null) {
            n.setStyle(NotificationCompat.BigTextStyle().bigText(texto + "\n" + ultimoBorrado))
        }
        if (revisando) n.addAction(0, Idioma.texto(context, R.string.notif_dejar), detener)
        return n.build()
    }

    fun actualizarServicio(context: Context, texto: String, revisando: Boolean, ultimoBorrado: String? = null) =
        mostrar(context, ID_SERVICIO, servicio(context, texto, revisando, ultimoBorrado))

    /** "Último borrado del GNC: P0171, 08:06" (con la fecha si no fue hoy). */
    fun textoUltimoBorrado(context: Context, evento: Evento): String {
        val locale = Idioma.locale(context)
        val hoy = android.text.format.DateUtils.isToday(evento.momento)
        val formato = if (hoy) {
            java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, locale)
        } else {
            java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT, locale)
        }
        return Idioma.texto(
            context, R.string.notif_ultimo_borrado,
            evento.codigos.joinToString(), formato.format(java.util.Date(evento.momento)),
        )
    }

    /** @param pendientes las que todavía no prendieron la luz: se marcan como tales. */
    fun fallaDesconocida(context: Context, codigos: List<String>, pendientes: Collection<String> = emptyList()) {
        val detalle = codigos.joinToString("\n") {
            val c = Monitor.conDescripcion(it)
            if (it in pendientes) Idioma.texto(context, R.string.pendiente_sin_luz, c) else c
        }
        mostrar(
            context, ID_FALLA,
            NotificationCompat.Builder(context, CANAL_FALLAS)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(Idioma.texto(context, R.string.notif_falla_titulo, codigos.joinToString()))
                .setContentText(Idioma.texto(context, R.string.notif_falla_texto))
                .setStyle(NotificationCompat.BigTextStyle().bigText("$detalle\n\n" + Idioma.texto(context, R.string.notif_falla_texto)))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(abrirApp(context))
                .build(),
        )
    }

    fun luces(context: Context, velocidad: Int) = mostrar(
        context, ID_LUCES,
        NotificationCompat.Builder(context, CANAL_LUCES)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(Idioma.texto(context, R.string.notif_luces_titulo))
            .setContentText(Idioma.texto(context, R.string.notif_luces_texto, Unidades.textoVelocidad(context, velocidad)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(120_000)
            .setContentIntent(abrirApp(context))
            .build(),
    )

    fun temperatura(context: Context, grados: Int) = mostrar(
        context, ID_TEMPERATURA,
        NotificationCompat.Builder(context, CANAL_FALLAS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(Idioma.texto(context, R.string.notif_motor_titulo, Unidades.textoTemperatura(context, grados)))
            .setContentText(Idioma.texto(context, R.string.notif_motor_texto))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(Idioma.texto(context, R.string.notif_motor_largo, Unidades.textoTemperatura(context, grados))),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(abrirApp(context))
            .build(),
    )

    fun error(context: Context, texto: String) = mostrar(
        context, ID_ERROR,
        NotificationCompat.Builder(context, CANAL_FALLAS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(Idioma.texto(context, R.string.notif_error_titulo))
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(abrirApp(context))
            .build(),
    )

    /** La falla del GNC aparece demasiado seguido: revisar la calibración del equipo. */
    fun calibracion(context: Context, texto: String) = mostrar(
        context, ID_CALIBRACION,
        NotificationCompat.Builder(context, CANAL_FALLAS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(Idioma.texto(context, R.string.frecuencia_titulo))
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(abrirApp(context))
            .build(),
    )

    /** Avisos sobre el borrado con el motor parado (ver [Ajustes.borrarConMotorParado]). */
    fun motorParado(context: Context, texto: String) = mostrar(
        context, ID_MOTOR_PARADO,
        NotificationCompat.Builder(context, CANAL_FALLAS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(Idioma.texto(context, R.string.notif_motor_parado_titulo))
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(abrirApp(context))
            .build(),
    )

    @SuppressLint("MissingPermission") // Se verifica el permiso justo abajo.
    private fun mostrar(context: Context, id: Int, n: Notification) {
        val permitido = android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (permitido) NotificationManagerCompat.from(context).notify(id, n)
    }
}
