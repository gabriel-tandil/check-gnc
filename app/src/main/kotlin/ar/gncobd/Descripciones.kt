package ar.gncobd

// Generado desde i18n/textos.py: editá ese archivo y corré i18n/generar.py.

import android.content.Context

/** Descripción de los códigos más comunes, en el idioma de la app. */
object Descripciones {
    private val RECURSOS = mapOf(
        "P0100" to R.string.dtc_p0100,
        "P0101" to R.string.dtc_p0101,
        "P0102" to R.string.dtc_p0102,
        "P0103" to R.string.dtc_p0103,
        "P0106" to R.string.dtc_p0106,
        "P0110" to R.string.dtc_p0110,
        "P0115" to R.string.dtc_p0115,
        "P0120" to R.string.dtc_p0120,
        "P0125" to R.string.dtc_p0125,
        "P0128" to R.string.dtc_p0128,
        "P0130" to R.string.dtc_p0130,
        "P0131" to R.string.dtc_p0131,
        "P0132" to R.string.dtc_p0132,
        "P0133" to R.string.dtc_p0133,
        "P0134" to R.string.dtc_p0134,
        "P0135" to R.string.dtc_p0135,
        "P0136" to R.string.dtc_p0136,
        "P0141" to R.string.dtc_p0141,
        "P0170" to R.string.dtc_p0170,
        "P0171" to R.string.dtc_p0171,
        "P0172" to R.string.dtc_p0172,
        "P0174" to R.string.dtc_p0174,
        "P0175" to R.string.dtc_p0175,
        "P0300" to R.string.dtc_p0300,
        "P0301" to R.string.dtc_p0301,
        "P0302" to R.string.dtc_p0302,
        "P0303" to R.string.dtc_p0303,
        "P0304" to R.string.dtc_p0304,
        "P0316" to R.string.dtc_p0316,
        "P0325" to R.string.dtc_p0325,
        "P0335" to R.string.dtc_p0335,
        "P0340" to R.string.dtc_p0340,
        "P0400" to R.string.dtc_p0400,
        "P0401" to R.string.dtc_p0401,
        "P0420" to R.string.dtc_p0420,
        "P0440" to R.string.dtc_p0440,
        "P0441" to R.string.dtc_p0441,
        "P0442" to R.string.dtc_p0442,
        "P0443" to R.string.dtc_p0443,
        "P0455" to R.string.dtc_p0455,
        "P0456" to R.string.dtc_p0456,
        "P0457" to R.string.dtc_p0457,
        "P0500" to R.string.dtc_p0500,
        "P0505" to R.string.dtc_p0505,
        "P0506" to R.string.dtc_p0506,
        "P0507" to R.string.dtc_p0507,
        "P0560" to R.string.dtc_p0560,
        "P0562" to R.string.dtc_p0562,
        "P0563" to R.string.dtc_p0563,
        "P0603" to R.string.dtc_p0603,
        "P0700" to R.string.dtc_p0700,
        "P1000" to R.string.dtc_p1000,
        "P2195" to R.string.dtc_p2195,
        "P2196" to R.string.dtc_p2196,
        "P2270" to R.string.dtc_p2270,
        "P2271" to R.string.dtc_p2271,
    )

    /** null si el código no está en la lista. */
    fun de(context: Context, codigo: String): String? = RECURSOS[codigo]?.let { Idioma.texto(context, it) }
}
