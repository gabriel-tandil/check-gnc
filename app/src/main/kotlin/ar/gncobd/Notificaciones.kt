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
    private const val CANAL_BORRADOS = "borrados"

    const val ID_SERVICIO = 1
    private const val ID_FALLA = 2
    private const val ID_BORRADO = 3
    private const val ID_ERROR = 4

    fun crearCanales(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CANAL_SERVICIO, "Monitoreo en segundo plano", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CANAL_FALLAS, "Fallas desconocidas y errores", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CANAL_BORRADOS, "Borrados del código del GNC", NotificationManager.IMPORTANCE_LOW),
            ),
        )
    }

    private fun abrirApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun servicio(context: Context, texto: String): Notification {
        val detener = PendingIntent.getService(
            context, 1,
            Intent(context, ServicioMonitor::class.java).setAction(ServicioMonitor.ACCION_DETENER),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CANAL_SERVICIO)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Vigilando el Check Engine")
            .setContentText(texto)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(abrirApp(context))
            .addAction(0, "Detener", detener)
            .build()
    }

    fun actualizarServicio(context: Context, texto: String) = mostrar(context, ID_SERVICIO, servicio(context, texto))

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
