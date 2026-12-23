package ar.gncobd

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale

/**
 * Idioma de la app. Por defecto, el del celular (si la app lo tiene; si no, inglés). Se puede
 * elegir otro desde la app: se guarda aparte de los ajustes, porque hace falta antes de que
 * arranque el resto (al crear la pantalla y el servicio).
 */
object Idioma {
    /** Idiomas que tiene la app: etiqueta → nombre en ese idioma. */
    val DISPONIBLES: Map<String, String> = linkedMapOf(
        "es" to "Español",
        "en" to "English",
    )

    private const val PREFS = "gncobd"
    private const val CLAVE = "idioma"
    private val contextos = HashMap<String, Context>()

    /** Etiqueta elegida en la app, o null para usar la del celular. */
    fun elegido(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLAVE, null)
            ?.takeIf { it in DISPONIBLES }

    fun elegir(context: Context, etiqueta: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE, etiqueta).apply()
        synchronized(contextos) { contextos.clear() }
    }

    /** El idioma en uso: el elegido o el del celular. */
    fun locale(context: Context): Locale =
        elegido(context)?.let { Locale.forLanguageTag(it) } ?: Resources.getSystem().configuration.locales[0]

    /**
     * Un contexto con el idioma elegido; sin elección, el de la aplicación (idioma del celular).
     * Siempre parte del de la aplicación, así no arrastra el idioma con que se creó [base].
     */
    fun contexto(base: Context): Context {
        val app = base.applicationContext ?: base
        val etiqueta = elegido(base) ?: return app
        return synchronized(contextos) {
            contextos.getOrPut(etiqueta) {
                val config = Configuration(app.resources.configuration)
                config.setLocale(Locale.forLanguageTag(etiqueta))
                app.createConfigurationContext(config)
            }
        }
    }

    /** Para envolver el contexto de la pantalla (attachBaseContext); al cambiar de idioma se recrea. */
    fun envolver(base: Context): Context {
        val etiqueta = elegido(base) ?: return base
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.forLanguageTag(etiqueta))
        return base.createConfigurationContext(config)
    }

    fun texto(context: Context, @StringRes id: Int, vararg args: Any): String =
        contexto(context).getString(id, *args)
}
