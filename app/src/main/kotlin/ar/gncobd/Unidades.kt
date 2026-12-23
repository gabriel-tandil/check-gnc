package ar.gncobd

import android.content.Context
import android.content.res.Resources
import android.telephony.TelephonyManager
import kotlin.math.roundToInt

/**
 * Unidades de velocidad y temperatura para mostrar y decir. Por dentro todo va en km/h y °C
 * (lo que da el auto); solo se convierte para el usuario. Por defecto, las del país del celular.
 */
object Unidades {
    const val KMH = "kmh"
    const val MPH = "mph"
    const val C = "c"
    const val F = "f"

    // Países que usan millas por hora en las rutas, y Fahrenheit para la temperatura.
    private val PAISES_MPH = setOf(
        "US", "GB", "LR", "MM", "PR", "GU", "VI", "AS", "MP", "BS", "BZ", "KY", "VG",
        "AG", "DM", "GD", "KN", "LC", "VC", "AI", "MS", "TC", "FK", "WS",
    )
    private val PAISES_F = setOf("US", "LR", "PR", "GU", "VI", "AS", "MP", "BS", "BZ", "KY", "PW", "FM", "MH")

    private var app: Context? = null

    fun iniciar(context: Context) {
        app = context.applicationContext
    }

    /**
     * El país donde está el celular: el de la red celular, si no el de la SIM, y si no el del
     * idioma del celular. El del idioma solo, no alcanza: en muchos países se usa el celular en
     * "Español (Estados Unidos)" o "English (United States)" sin estar en Estados Unidos.
     */
    fun pais(): String {
        val tel = app?.getSystemService(TelephonyManager::class.java)
        val red = runCatching { tel?.networkCountryIso }.getOrNull()
        val sim = runCatching { tel?.simCountryIso }.getOrNull()
        return listOf(red, sim, Resources.getSystem().configuration.locales[0].country)
            .firstOrNull { !it.isNullOrBlank() }.orEmpty().uppercase()
    }

    fun millas(a: Ajustes) = (a.unidadVelocidad ?: if (pais() in PAISES_MPH) MPH else KMH) == MPH
    fun fahrenheit(a: Ajustes) = (a.unidadTemperatura ?: if (pais() in PAISES_F) F else C) == F

    private fun ajustes() = Monitor.ajustes.value

    // Conversiones: de km/h y °C a la unidad elegida, y de vuelta.
    fun velocidad(kmh: Int, a: Ajustes = ajustes()) = if (millas(a)) (kmh / 1.609344).roundToInt() else kmh
    fun aKmh(v: Int, a: Ajustes = ajustes()) = if (millas(a)) (v * 1.609344).roundToInt() else v
    fun temperatura(c: Int, a: Ajustes = ajustes()) = if (fahrenheit(a)) (c * 9 / 5.0 + 32).roundToInt() else c
    fun aCelsius(t: Int, a: Ajustes = ajustes()) = if (fahrenheit(a)) ((t - 32) * 5 / 9.0).roundToInt() else t

    /** Rangos en la unidad elegida, para los campos de la pantalla. */
    fun rangoVelocidad(kmh: IntRange, a: Ajustes = ajustes()) = velocidad(kmh.first, a)..velocidad(kmh.last, a)
    fun rangoTemperatura(c: IntRange, a: Ajustes = ajustes()) = temperatura(c.first, a)..temperatura(c.last, a)

    fun nombreVelocidad(context: Context, a: Ajustes = ajustes()) =
        Idioma.texto(context, if (millas(a)) R.string.u_mph else R.string.u_kmh)

    fun nombreTemperatura(context: Context, a: Ajustes = ajustes()) =
        Idioma.texto(context, if (fahrenheit(a)) R.string.u_f else R.string.u_c)

    private fun numero(context: Context, n: Int) = String.format(Idioma.locale(context), "%d", n)

    /** "80 km/h" o "50 mph", a partir de km/h. */
    fun textoVelocidad(context: Context, kmh: Int, a: Ajustes = ajustes()) =
        numero(context, velocidad(kmh, a)) + " " + nombreVelocidad(context, a)

    /** "110 °C" o "230 °F", a partir de °C. */
    fun textoTemperatura(context: Context, c: Int, a: Ajustes = ajustes()) =
        numero(context, temperatura(c, a)) + " " + nombreTemperatura(context, a)

    /** Para la voz: "110 grados" o "230 grados Fahrenheit". */
    fun vozTemperatura(context: Context, c: Int, a: Ajustes = ajustes()) =
        Idioma.texto(context, if (fahrenheit(a)) R.string.voz_temp_f else R.string.voz_temp_c, temperatura(c, a))
}
