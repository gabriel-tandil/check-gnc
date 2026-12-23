package ar.gncobd

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Avisos hablados ("Por favor, encender las luces"). Salen por el canal de alarma, que suena
 * aunque el celular esté en silencio o en No molestar. Si el volumen de alarma está muy
 * bajo, lo sube mientras habla y después lo deja como estaba.
 */
object Voz {
    private val principal = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var lista = false
    private var pendiente: String? = null
    private var volumenOriginal: Int? = null

    private val atributos = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    fun decir(context: Context, texto: String) {
        val app = context.applicationContext
        principal.post {
            when {
                tts == null -> {
                    pendiente = texto
                    tts = TextToSpeech(app) { estado -> principal.post { iniciado(app, estado) } }
                }
                lista -> hablar(app, texto)
                else -> pendiente = texto
            }
        }
    }

    private fun iniciado(context: Context, estado: Int) {
        val t = tts ?: return
        if (estado != TextToSpeech.SUCCESS) {
            Monitor.tecnico("Voz: el motor de texto a voz no arrancó (estado $estado)")
            t.shutdown()
            tts = null
            return
        }
        // El idioma de la app; con el del celular se respeta también el país (es-AR, pt-BR…).
        val locale = Idioma.locale(context)
        if (t.setLanguage(locale) < 0 && t.setLanguage(Locale.forLanguageTag(locale.language)) < 0) {
            Monitor.tecnico("Voz: el motor de texto a voz no tiene el idioma ${locale.toLanguageTag()} instalado")
        }
        t.setAudioAttributes(atributos)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                principal.post { restaurarVolumen(context) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                principal.post { restaurarVolumen(context) }
            }
        })
        lista = true
        pendiente?.let { hablar(context, it) }
        pendiente = null
    }

    private fun hablar(context: Context, texto: String) {
        subirVolumen(context)
        val r = tts?.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "aviso-" + System.currentTimeMillis())
        if (r != TextToSpeech.SUCCESS) {
            Monitor.tecnico("Voz: no se pudo hablar (resultado $r)")
            restaurarVolumen(context)
        }
    }

    private fun subirVolumen(context: Context) {
        if (volumenOriginal != null) return
        val audio = context.getSystemService(AudioManager::class.java)
        val maximo = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val actual = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val minimo = (maximo * 0.7).roundToInt()
        if (actual < minimo) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, minimo, 0)
                volumenOriginal = actual
            } catch (e: SecurityException) {
                Monitor.tecnico("Voz: no se pudo subir el volumen: ${e.message}")
            }
        }
    }

    private fun restaurarVolumen(context: Context) {
        val v = volumenOriginal ?: return
        volumenOriginal = null
        try {
            context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, v, 0)
        } catch (_: SecurityException) {
        }
    }

    /** Libera el motor de voz (cuando termina la vigilancia del viaje). */
    fun cerrar(context: Context) = principal.post {
        restaurarVolumen(context.applicationContext)
        tts?.shutdown()
        tts = null
        lista = false
        pendiente = null
    }
}
