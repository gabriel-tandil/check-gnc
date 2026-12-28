package ar.gncobd

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Arma un .txt con ajustes, estado, historial y registro técnico, y abre el menú de compartir. */
object Compartir {
    fun historial(context: Context) {
        val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
        val a = Monitor.ajustes.value
        val e = Monitor.estado.value
        val version = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: Exception) {
            "?"
        }

        val texto = buildString {
            appendLine("Check GNC $version — registro generado el ${fecha.format(Date())}")
            appendLine("Idioma: ${Idioma.locale(context).toLanguageTag()}${if (Idioma.elegido(context) == null) " (del celular)" else ""}")
            appendLine("Celular: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine()
            appendLine("== Auto y adaptador (última conexión) ==")
            appendLine(Monitor.infoAuto() ?: "(todavía no se conectó)")
            appendLine("Borrados automáticos: ${Monitor.borradosAceptados()} aceptados, ${Monitor.borradosRechazados()} rechazados por el auto")
            appendLine()
            appendLine("== Ajustes ==")
            appendLine("Adaptador OBD: ${a.nombreAdaptador ?: "-"} ${a.direccionAdaptador ?: ""}")
            appendLine("Bluetooth del auto: ${a.nombreAuto ?: "-"} ${a.direccionAuto ?: ""} (conectado: ${if (a.autoConectado) "sí" else "no"}${if (a.siguePorAdaptador) ", sigue por el adaptador" else ""})")
            appendLine("Borrar pendientes solo al empezar el viaje: ${if (a.borrarAlInicio) "sí" else "no"}")
            appendLine("Borrar solo con el motor parado (aprendido): ${if (a.borrarConMotorParado) "sí" else "no"}")
            appendLine("Monitoreo siempre activo: ${if (a.monitoreoActivo) "sí" else "no"}, cada ${a.intervaloMin} min")
            appendLine("Códigos del GNC: ${a.conocidos.sorted().joinToString().ifEmpty { "-" }}")
            appendLine()
            appendLine("== Estado actual ==")
            appendLine(e.mensaje)
            e.ultimaRevision?.let { appendLine("Última revisión: ${fecha.format(Date(it))}") }
            appendLine("Confirmados: ${e.confirmados.joinToString().ifEmpty { "-" }}")
            appendLine("Pendientes: ${e.pendientes.joinToString().ifEmpty { "-" }}")
            appendLine()
            appendLine("== Historial ==")
            val historial = Monitor.historial.value
            if (historial.isEmpty()) appendLine("(vacío)")
            for (ev in historial) {
                append(fecha.format(Date(ev.momento))).append("  ").append(Idioma.texto(context, ev.tipo.titulo))
                if (ev.codigos.isNotEmpty()) append("  [").append(ev.codigos.joinToString()).append("]")
                append("  ").appendLine(ev.texto)
            }
            appendLine()
            appendLine("== Avisos en el viaje ==")
            appendLine("App activa: ${if (a.activa) "sí" else "no (apagada)"}")
            appendLine("Borrar solas las fallas del GNC: ${if (a.borrarAutomatico) "sí" else "no (solo lectura)"}")
            appendLine("Recordatorio del cinturón: ${if (a.avisoCinturon) "desde ${a.velocidadCinturon} km/h" else "no"}")
            appendLine("Recordatorio de luces: ${if (a.avisoLuces) "desde ${a.velocidadAviso} km/h durante ${a.minutosAviso} min" else "no"}")
            appendLine("Unidades: ${a.unidadVelocidad ?: "auto"} / ${a.unidadTemperatura ?: "auto"}, país ${Unidades.pais()} → ${if (Unidades.millas(a)) "mph" else "km/h"} y ${if (Unidades.fahrenheit(a)) "°F" else "°C"}")
            appendLine("Motor caliente: ${if (a.avisoTemperatura) "desde ${a.temperaturaMaxima} °C" else "no"}")
            appendLine()
            appendLine("== Registro técnico ==")
            append(Monitor.leerTecnico().ifEmpty { "(vacío)\n" })
        }

        val carpeta = File(context.cacheDir, "compartir").apply { mkdirs() }
        val nombre = "check-gnc-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt"
        carpeta.listFiles()?.forEach { it.delete() }
        val archivo = File(carpeta, nombre).apply { writeText(texto) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".archivos", archivo)

        val enviar = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Registro de Check GNC")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(enviar, "Compartir historial"))
    }
}
