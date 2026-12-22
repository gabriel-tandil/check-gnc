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
            appendLine("Celular: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine()
            appendLine("== Ajustes ==")
            appendLine("Adaptador OBD: ${a.nombreAdaptador ?: "-"} ${a.direccionAdaptador ?: ""}")
            appendLine("Bluetooth del auto: ${a.nombreAuto ?: "-"} ${a.direccionAuto ?: ""} (conectado: ${if (a.autoConectado) "sí" else "no"})")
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
                append(fecha.format(Date(ev.momento))).append("  ").append(ev.tipo.titulo)
                if (ev.codigos.isNotEmpty()) append("  [").append(ev.codigos.joinToString()).append("]")
                append("  ").appendLine(ev.texto)
            }
            appendLine()
            val ex = Monitor.exploracion.value
            appendLine("== Exploración de luces ==")
            appendLine("Grabación automática: ${if (a.exploracionActiva) "sí" else "no"}")
            appendLine(
                "Grabaciones guiadas: perilla apagado ${ex.apagadas}, perilla bajas ${ex.bajas}, " +
                    "automático apagadas ${ex.autoApagadas}, automático prendidas ${ex.autoEncendidas}",
            )
            appendLine("Grabaciones alternadas: ${if (ex.alternadas) "sí" else "no"}")
            if (ex.candidatos.isEmpty()) appendLine("Candidatos: ninguno todavía")
            ex.candidatos.take(30).forEach { appendLine("Candidato: $it") }
            ex.soloPerilla.take(15).forEach { appendLine("Solo con la perilla: $it") }
            appendLine("Módulos que contestan: ${a.modulosDiag?.joinToString() ?: "no se buscó"}")
            appendLine("Prueba del adaptador: ${a.pruebaAdaptador ?: "no se hizo"}")
            appendLine("Consultas a módulos sin filtro del adaptador: ${if (a.diagSinFiltro) "sí" else "no"}")
            appendLine("Módulos con búsqueda completa: ${a.modulosBuscados.joinToString().ifEmpty { "ninguno" }}")
            appendLine("Datos de diagnóstico (${a.datosDiag.size}): ${a.datosDiag.joinToString(" ")}")
            appendLine("(Las grabaciones completas van en el archivo exploracion.jsonl)")
            appendLine()
            appendLine("== Registro técnico ==")
            append(Monitor.leerTecnico().ifEmpty { "(vacío)\n" })
        }

        val carpeta = File(context.cacheDir, "compartir").apply { mkdirs() }
        val nombre = "check-gnc-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt"
        carpeta.listFiles()?.forEach { it.delete() }
        val archivo = File(carpeta, nombre).apply { writeText(texto) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".archivos", archivo)

        val uris = arrayListOf(uri)
        val exploracion = Monitor.archivoExploracion()
        if (exploracion.exists() && exploracion.length() > 0) {
            val copia = File(carpeta, "exploracion.jsonl")
            exploracion.copyTo(copia, overwrite = true)
            uris += FileProvider.getUriForFile(context, context.packageName + ".archivos", copia)
        }

        val enviar = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND)
            .setType("text/plain")
            .apply {
                if (uris.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                else putExtra(Intent.EXTRA_STREAM, uri)
            }
            .putExtra(Intent.EXTRA_SUBJECT, "Registro de Check GNC")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(enviar, "Compartir historial"))
    }
}
