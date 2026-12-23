package ar.gncobd

import android.content.Context
import ar.gncobd.core.FrasesVoz
import ar.gncobd.core.TextoVoz

/** Los textos de los avisos hablados, en el idioma de la app. */
object Frases {
    fun luces(context: Context) = Idioma.texto(context, R.string.voz_luces)

    fun motor(context: Context, grados: Int) =
        Unidades.vozTemperatura(context, grados).let {
            Idioma.texto(context, R.string.voz_motor, it) + " " + Idioma.texto(context, R.string.voz_motor_repito, it)
        }

    fun fallas(context: Context, codigos: List<String>, pendientes: Collection<String> = emptyList()): String {
        fun t(id: Int) = Idioma.texto(context, id)
        val frases = FrasesVoz(
            fallaUna = t(R.string.voz_falla_una),
            // Se completa en TextoVoz con la cantidad: se pasa la plantilla sin formatear.
            fallasVarias = Idioma.contexto(context).resources.getString(R.string.voz_fallas_varias),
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
