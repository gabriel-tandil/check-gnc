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

    fun crearCanales(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("borrados")
        // El sonido del aviso de luces es la voz: la notificación en sí es muda.
        nm.createNotificationChannel(
            NotificationChannel(CANAL_LUCES, "Recordatorio de luces", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
            },
        )
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CANAL_SERVICIO, "Monitoreo en segundo plano", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CANAL_FALLAS, "Fallas desconocidas y errores", NotificationManager.IMPORTANCE_HIGH),
                // Normal: suena y vibra según la configuración del celular (silencio, No molestar, volumen).
                NotificationChannel(CANAL_BORRADOS, "Borrados del código del GNC", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    private fun abrirApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun servicio(context: Context, texto: String, revisando: Boolean): Notification {
        val detener = PendingIntent.getService(
            context, 1,
            Intent(context, ServicioMonitor::class.java).setAction(ServicioMonitor.ACCION_DETENER),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CANAL_SERVICIO)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(if (revisando) "Vigilando el Check Engine" else "Check GNC activo")
            .setContentText(texto)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(abrirApp(context))
        if (revisando) n.addAction(0, "Dejar de revisar", detener)
        return n.build()
    }

    fun actualizarServicio(context: Context, texto: String, revisando: Boolean) =
        mostrar(context, ID_SERVICIO, servicio(context, texto, revisando))

    fun fallaDesconocida(context: Context, codigos: List<String>) {
        val detalle = codigos.joinToString("\n") { Monitor.conDescripcion(it) }
        mostrar(
            context, ID_FALLA,
            NotificationCompat.Builder(context, CANAL_FALLAS)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("Falla desconocida: ${codigos.joinToString()}")
                .setContentText("No se borró nada. Revisala en la app.")
                .setStyle(NotificationCompat.BigTextStyle().bigText("$detalle\n\nNo se borró nada. Revisala en la app."))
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
            .setContentTitle("¿Luces prendidas?")
            .setContentText("Vas a $velocidad km/h: acordate de encender las luces")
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
            .setContentTitle("Motor caliente: $grados °C")
            .setContentText("Si sigue subiendo, pará en un lugar seguro y revisá el refrigerante.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("El líquido refrigerante está a $grados °C. Si sigue subiendo, pará en un lugar seguro y revisá el refrigerante."),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(abrirApp(context))
            .build(),
    )

    fun borrado(context: Context, codigos: List<String>) = mostrar(
        context, ID_BORRADO,
        NotificationCompat.Builder(context, CANAL_BORRADOS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Check Engine apagado")
            .setContentText("Se borró ${codigos.joinToString()} (GNC)")
            .setAutoCancel(true)
            .setContentIntent(abrirApp(context))
            .build(),
    )

    fun error(context: Context, texto: String) = mostrar(
        context, ID_ERROR,
        NotificationCompat.Builder(context, CANAL_FALLAS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("No se pudo apagar el Check Engine")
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
