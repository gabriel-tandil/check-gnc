package ar.gncobd

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.roundToInt

/**
 * Alarma para las fallas que no son del GNC: suena por el canal de alarma, que no depende
 * del modo silencio ni de que las notificaciones de la app estén activadas, y vibra.
 * Si el volumen de alarma está muy bajo, lo sube mientras suena y después lo deja como estaba.
 */
object Alarma {
    private const val DURACION_MS = 10_000L
    private val principal = Handler(Looper.getMainLooper())
    private var reproductor: MediaPlayer? = null
    private var volumenOriginal: Int? = null

    private val atributos = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun sonar(context: Context) = principal.post { iniciar(context.applicationContext) }

    @Suppress("DEPRECATION")
    private fun iniciar(context: Context) {
        detener(context)
        val audio = context.getSystemService(AudioManager::class.java)
        val maximo = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val actual = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val minimo = (maximo * 0.7).roundToInt()
        if (actual < minimo) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, minimo, 0)
                volumenOriginal = actual
            } catch (e: SecurityException) {
                Monitor.tecnico("Alarma: no se pudo subir el volumen: ${e.message}")
            }
        }

        val sonido = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        try {
            reproductor = MediaPlayer().apply {
                setAudioAttributes(atributos)
                setDataSource(context, sonido)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            Monitor.tecnico("Alarma: no se pudo reproducir el sonido: ${e.javaClass.simpleName}: ${e.message}")
        }

        try {
            context.getSystemService(Vibrator::class.java)?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 700, 300, 700, 300, 700, 300, 700), -1),
                atributos,
            )
        } catch (_: Exception) {
        }

        principal.postDelayed({ detener(context) }, DURACION_MS)
    }

    /** Corta la alarma y devuelve el volumen de alarma a como estaba. */
    fun detener(context: Context) {
        principal.removeCallbacksAndMessages(null)
        reproductor?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        reproductor = null
        volumenOriginal?.let {
            try {
                context.getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, it, 0)
            } catch (_: SecurityException) {
            }
        }
        volumenOriginal = null
    }
}
