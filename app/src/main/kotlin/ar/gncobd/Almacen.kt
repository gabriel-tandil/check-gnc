package ar.gncobd

import android.content.Context
import androidx.annotation.StringRes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Ajustes(
    val direccionAdaptador: String? = null,
    val nombreAdaptador: String? = null,
    val conocidos: Set<String> = emptySet(),
    val intervaloMin: Int = 5,
    val monitoreoActivo: Boolean = false,
    /** Bluetooth del auto (equipo de audio o manos libres): al conectarse arranca el monitoreo y al desconectarse se detiene. */
    val direccionAuto: String? = null,
    val nombreAuto: String? = null,
    /** El celular está conectado al Bluetooth del auto en este momento. */
    val autoConectado: Boolean = false,
    /** El servicio queda corriendo siempre (desde que se prende el celular), aunque no revise. */
    val mantenerActiva: Boolean = true,
    /** Las fallas que no son del GNC suenan como alarma, aunque el celular esté en silencio. */
    val alarmaDesconocidas: Boolean = true,
    /** Recordatorio hablado de las luces, una vez por viaje, al ir rápido un rato. */
    val avisoLuces: Boolean = true,
    val velocidadAviso: Int = 80,
    val minutosAviso: Int = 1,
    /** Aviso hablado si el motor pasa de [temperaturaMaxima] °C. */
    val avisoTemperatura: Boolean = true,
    val temperaturaMaxima: Int = 110,
    /** Unidades para mostrar y decir (null: las del país del celular). Ver [Unidades]. */
    val unidadVelocidad: String? = null,
    val unidadTemperatura: String? = null,
    /** Textos de los avisos hablados cambiados por el usuario (null: el original). Ver [Frases]. */
    val vozLuces: String? = null,
    val vozMotor: String? = null,
    val vozFallas: String? = null,
    /** Recordatorio hablado del cinturón al empezar a moverse, una vez por viaje (para autos sin ese aviso). */
    val avisoCinturon: Boolean = false,
    val velocidadCinturon: Int = 10,
    val vozCinturon: String? = null,
    /**
     * Los códigos del GNC que solo están pendientes (la luz apagada) se borran en la primera
     * revisión de cada viaje y no otra vez en el mismo viaje: un pendiente no llega a prender la
     * luz hasta el viaje siguiente. Los confirmados se borran siempre enseguida.
     */
    val borrarAlInicio: Boolean = true,
    /**
     * Este auto rechaza el borrado con el motor en marcha (lo aprende la app, ver
     * [Monitor]): los códigos del GNC se borran solo con el motor parado.
     */
    val borrarConMotorParado: Boolean = false,
    /**
     * El Bluetooth del auto se cortó con el motor en marcha (el celular se alejó con el auto
     * prendido, o la radio se conectó a otro celular): no es el fin del viaje, y el equipo de
     * audio puede no volver a conectarse solo. Se sigue directamente con el adaptador hasta que
     * el auto deje de contestar o pase un rato sin encontrarlo (ver [Monitor]). No se guarda.
     */
    val siguePorAdaptador: Boolean = false,
    /** La app está prendida. Apagada no arranca sola, no revisa ni borra (solo a mano, con "Revisar ahora"). */
    val activa: Boolean = true,
    /** Borra solas las fallas del GNC. Apagado es "solo lectura": las muestra pero no las borra. */
    val borrarAutomatico: Boolean = true,
) {
    /**
     * El servicio tiene que estar revisando. Con el Bluetooth del auto elegido, solo mientras
     * está conectado: si no está, el auto no está cerca y probar solo daría errores. Sin el
     * Bluetooth del auto elegido, cuando está el monitoreo fijo.
     */
    val debeMonitorear: Boolean get() = activa && (if (direccionAuto != null) autoConectado || siguePorAdaptador else monitoreoActivo)

    /** El servicio tiene que estar corriendo, revise o no. */
    val servicioNecesario: Boolean get() = activa && (mantenerActiva || debeMonitorear)
}

enum class TipoEvento(@StringRes val titulo: Int) {
    BORRADO(R.string.evento_borrado),
    BORRADO_MANUAL(R.string.evento_borrado_manual),
    FALLA_NUEVA(R.string.evento_falla),
    ERROR(R.string.evento_error),
    LUCES(R.string.evento_luces),
    TEMPERATURA(R.string.evento_temperatura),
    INFO(R.string.evento_info),
    VIAJE(R.string.evento_viaje),
    NOTA(R.string.evento_nota),
}

data class Evento(val momento: Long, val tipo: TipoEvento, val codigos: List<String>, val texto: String)

/** Ajustes (SharedPreferences) e historial (archivo JSON en la memoria interna de la app). */
class Almacen(context: Context) {
    private val prefs = context.getSharedPreferences("gncobd", Context.MODE_PRIVATE)
    private val archivo = File(context.filesDir, "historial.json")
    private val tecnico = File(context.filesDir, "tecnico.log")
    private val horaTecnico = SimpleDateFormat("dd/MM HH:mm:ss.SSS", Locale.US)

    init {
        // Las grabaciones de la red de cuando se buscaba el dato de las luces ya no se usan.
        File(context.filesDir, "exploracion.jsonl").delete()
    }

    fun leerAjustes() = Ajustes(
        direccionAdaptador = prefs.getString("direccion", null),
        nombreAdaptador = prefs.getString("nombre", null)?.trim(),
        conocidos = prefs.getStringSet("conocidos", emptySet())!!.toSet(),
        intervaloMin = prefs.getInt("intervalo", 5),
        monitoreoActivo = prefs.getBoolean("monitoreo", false),
        direccionAuto = prefs.getString("direccionAuto", null),
        nombreAuto = prefs.getString("nombreAuto", null)?.trim(),
        autoConectado = prefs.getBoolean("autoConectado", false),
        mantenerActiva = prefs.getBoolean("mantenerActiva", true),
        alarmaDesconocidas = prefs.getBoolean("alarmaDesconocidas", true),
        avisoLuces = prefs.getBoolean("avisoLuces", true),
        velocidadAviso = prefs.getInt("velocidadAviso", 80),
        minutosAviso = prefs.getInt("minutosAviso", 1),
        avisoTemperatura = prefs.getBoolean("avisoTemperatura", true),
        temperaturaMaxima = prefs.getInt("temperaturaMaxima", 110),
        unidadVelocidad = prefs.getString("unidadVelocidad", null),
        unidadTemperatura = prefs.getString("unidadTemperatura", null),
        vozLuces = prefs.getString("vozLuces", null),
        vozMotor = prefs.getString("vozMotor", null),
        vozFallas = prefs.getString("vozFallas", null),
        avisoCinturon = prefs.getBoolean("avisoCinturon", false),
        activa = prefs.getBoolean("activa", true),
        borrarAutomatico = prefs.getBoolean("borrarAutomatico", true),
        velocidadCinturon = prefs.getInt("velocidadCinturon", 10),
        vozCinturon = prefs.getString("vozCinturon", null),
        borrarAlInicio = prefs.getBoolean("borrarAlInicio", true),
        borrarConMotorParado = prefs.getBoolean("borrarConMotorParado", false),
    )

    fun guardarAjustes(a: Ajustes) {
        prefs.edit()
            .putString("direccion", a.direccionAdaptador)
            .putString("nombre", a.nombreAdaptador)
            .putStringSet("conocidos", a.conocidos.toSet())
            .putInt("intervalo", a.intervaloMin)
            .putBoolean("monitoreo", a.monitoreoActivo)
            .putString("direccionAuto", a.direccionAuto)
            .putString("nombreAuto", a.nombreAuto)
            .putBoolean("autoConectado", a.autoConectado)
            .putBoolean("mantenerActiva", a.mantenerActiva)
            .putBoolean("alarmaDesconocidas", a.alarmaDesconocidas)
            .putBoolean("avisoLuces", a.avisoLuces)
            .putInt("velocidadAviso", a.velocidadAviso)
            .putInt("minutosAviso", a.minutosAviso)
            .putBoolean("avisoTemperatura", a.avisoTemperatura)
            .putInt("temperaturaMaxima", a.temperaturaMaxima)
            .putString("unidadVelocidad", a.unidadVelocidad)
            .putString("unidadTemperatura", a.unidadTemperatura)
            .putString("vozLuces", a.vozLuces)
            .putString("vozMotor", a.vozMotor)
            .putString("vozFallas", a.vozFallas)
            .putBoolean("avisoCinturon", a.avisoCinturon)
            .putBoolean("activa", a.activa)
            .putBoolean("borrarAutomatico", a.borrarAutomatico)
            .putInt("velocidadCinturon", a.velocidadCinturon)
            .putString("vozCinturon", a.vozCinturon)
            .putBoolean("borrarAlInicio", a.borrarAlInicio)
            .putBoolean("borrarConMotorParado", a.borrarConMotorParado)
            .apply()
    }

    /** Códigos desconocidos del último aviso, para no repetir la notificación en cada revisión. */
    var ultimasDesconocidas: Set<String>
        get() = prefs.getStringSet("ultimasDesconocidas", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("ultimasDesconocidas", v.toSet()).apply()

    /**
     * Códigos del GNC pendientes que se dejaron para el próximo viaje y todavía no se borraron.
     * Si uno de ellos prende la luz, el modo "una vez por viaje" no le sirve a este auto.
     */
    /** Borrados rechazados seguidos con el motor en marcha (ver [Ajustes.borrarConMotorParado]). */
    var rechazosConMotor: Int
        get() = prefs.getInt("rechazosConMotor", 0)
        set(v) = prefs.edit().putInt("rechazosConMotor", v).apply()

    /**
     * Códigos del GNC que prendieron la luz pero no se borran porque hay una desconocida
     * pendiente: ya se avisó, para no repetirlo en cada revisión.
     */
    var gncBloqueadas: Set<String>
        get() = prefs.getStringSet("gncBloqueadas", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("gncBloqueadas", v.toSet()).apply()

    /** Resumen del auto y del adaptador de la última conexión, para el registro (ver [Compartir]). */
    /** El protocolo con el que contestó el auto la última vez, por adaptador ("ATDPN", ver SesionElm). */
    fun protocolo(adaptador: String): Int? = prefs.getInt("protocolo_$adaptador", 0).takeIf { it > 0 }

    fun guardarProtocolo(adaptador: String, protocolo: Int) =
        prefs.edit().putInt("protocolo_$adaptador", protocolo).apply()

    /** Cuándo se avisó por última vez que la falla del GNC se borra demasiado seguido. */
    var avisoFrecuencia: Long
        get() = prefs.getLong("avisoFrecuencia", 0L)
        set(v) = prefs.edit().putLong("avisoFrecuencia", v).apply()

    /** Últimas lecturas de la corrección de mezcla en marcha, desde el último borrado (ver PromedioMezcla). */
    var mezclaEnMarcha: String
        get() = prefs.getString("mezclaEnMarcha", null).orEmpty()
        set(v) = prefs.edit().putString("mezclaEnMarcha", v).apply()

    var infoAuto: String?
        get() = prefs.getString("infoAuto", null)
        set(v) = prefs.edit().putString("infoAuto", v).apply()

    /** Borrados automáticos aceptados y rechazados por el auto, para el registro. */
    var borradosAceptados: Int
        get() = prefs.getInt("borradosAceptados", 0)
        set(v) = prefs.edit().putInt("borradosAceptados", v).apply()
    var borradosRechazados: Int
        get() = prefs.getInt("borradosRechazados", 0)
        set(v) = prefs.edit().putInt("borradosRechazados", v).apply()

    var postergados: Set<String>
        get() = prefs.getStringSet("postergados", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("postergados", v.toSet()).apply()

    /** De esas, las que ya prendían la luz: para avisar con la voz cuando una pendiente se confirma. */
    var ultimasConfirmadas: Set<String>
        get() = prefs.getStringSet("ultimasConfirmadas", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("ultimasConfirmadas", v.toSet()).apply()

    @Synchronized
    fun leerHistorial(): List<Evento> {
        if (!archivo.exists()) return emptyList()
        return try {
            val arr = JSONArray(archivo.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val cods = o.optJSONArray("codigos") ?: JSONArray()
                Evento(
                    momento = o.getLong("momento"),
                    tipo = runCatching { TipoEvento.valueOf(o.getString("tipo")) }.getOrDefault(TipoEvento.INFO),
                    codigos = (0 until cods.length()).map { cods.getString(it) },
                    texto = o.optString("texto"),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Agrega un evento al principio y devuelve el historial actualizado (máximo [MAXIMO] eventos). */
    @Synchronized
    fun agregar(evento: Evento): List<Evento> {
        val lista = (listOf(evento) + leerHistorial()).take(MAXIMO)
        escribir(lista)
        return lista
    }

    @Synchronized
    fun vaciarHistorial() {
        escribir(emptyList())
        tecnico.delete()
    }

    /** Agrega una línea al registro técnico, con fecha y hora. Guarda como máximo ~800 KB. */
    @Synchronized
    fun anotarTecnico(linea: String) {
        try {
            tecnico.appendText(horaTecnico.format(Date()) + "  " + linea + "\n")
            if (tecnico.length() > MAXIMO_TECNICO) {
                val resto = tecnico.readText().takeLast(MAXIMO_TECNICO / 2)
                tecnico.writeText("(…registro anterior recortado…)\n" + resto.substringAfter('\n'))
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun leerTecnico(): String = if (tecnico.exists()) tecnico.readText() else ""

    private fun escribir(lista: List<Evento>) {
        val arr = JSONArray()
        for (e in lista) {
            arr.put(
                JSONObject()
                    .put("momento", e.momento)
                    .put("tipo", e.tipo.name)
                    .put("codigos", JSONArray(e.codigos))
                    .put("texto", e.texto),
            )
        }
        val tmp = File(archivo.parentFile, archivo.name + ".tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(archivo)
    }

    companion object {
        const val MAXIMO = 1000
        const val MAXIMO_TECNICO = 800_000
    }
}
