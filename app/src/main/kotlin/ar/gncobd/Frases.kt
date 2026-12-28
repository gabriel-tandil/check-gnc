package ar.gncobd

import android.content.Context
import ar.gncobd.core.FrasesVoz
import ar.gncobd.core.TextoVoz

/** Los textos de los avisos hablados, en el idioma de la app. */
object Frases {
    /** En el texto del aviso de temperatura, dónde va la temperatura. */
    const val TEMP = "{temp}"

    private fun ajustes() = Monitor.ajustes.value
    private fun plantilla(context: Context, id: Int) = Idioma.contexto(context).resources.getString(id)

    // Los textos originales, para mostrar al cambiarlos.
    fun lucesOriginal(context: Context) = Idioma.texto(context, R.string.voz_luces)

    fun motorOriginal(context: Context) =
        (plantilla(context, R.string.voz_motor) + " " + plantilla(context, R.string.voz_motor_repito)).replace("%1\$s", TEMP)

    fun fallasOriginal(context: Context) = Idioma.texto(context, R.string.voz_falla_una)

    fun luces(context: Context) = ajustes().vozLuces ?: lucesOriginal(context)

    fun cinturonOriginal(context: Context) = Idioma.texto(context, R.string.voz_cinturon)

    fun cinturon(context: Context) = ajustes().vozCinturon ?: cinturonOriginal(context)

    fun motor(context: Context, grados: Int) =
        (ajustes().vozMotor ?: motorOriginal(context)).replace(TEMP, Unidades.vozTemperatura(context, grados))

    fun fallas(context: Context, codigos: List<String>, pendientes: Collection<String> = emptyList()): String {
        fun t(id: Int) = Idioma.texto(context, id)
        val frases = FrasesVoz(
            // La frase del principio: la del usuario, si la cambió (para una o varias fallas).
            fallaUna = ajustes().vozFallas ?: t(R.string.voz_falla_una),
            // Se completa en TextoVoz con la cantidad: se pasa la plantilla sin formatear.
            fallasVarias = ajustes().vozFallas?.replace("%", "%%") ?: plantilla(context, R.string.voz_fallas_varias),
            codigo = Idioma.contexto(context).resources.getString(R.string.voz_codigo),
            sinDescripcion = t(R.string.voz_sin_descripcion),
            pendiente = t(R.string.voz_pendiente),
            noSeBorro = t(R.string.voz_no_se_borro),
            repito = t(R.string.voz_repito),
            o = t(R.string.voz_o),
        )
        return TextoVoz.fallasDesconocidas(codigos, frases, { Descripciones.de(context, it) }, pendientes)
    }
}
