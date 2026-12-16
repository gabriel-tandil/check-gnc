package ar.gncobd

import android.content.Context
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
    /** Bluetooth del auto (SYNC): al conectarse arranca el monitoreo y al desconectarse se detiene. */
    val direccionAuto: String? = null,
    val nombreAuto: String? = null,
    /** El celular está conectado al Bluetooth del auto en este momento. */
    val autoConectado: Boolean = false,
    /** El servicio queda corriendo siempre (desde que se prende el celular), aunque no revise. */
    val mantenerActiva: Boolean = true,
    /** Las fallas que no son del GNC suenan como alarma, aunque el celular esté en silencio. */
    val alarmaDesconocidas: Boolean = true,
) {
    /** El servicio tiene que estar revisando: monitoreo fijo, o auto conectado. */
    val debeMonitorear: Boolean get() = monitoreoActivo || (direccionAuto != null && autoConectado)

    /** El servicio tiene que estar corriendo, revise o no. */
    val servicioNecesario: Boolean get() = mantenerActiva || debeMonitorear
}

enum class TipoEvento(val titulo: String) {
    BORRADO("Borrado automático"),
    BORRADO_MANUAL("Borrado manual"),
    FALLA_NUEVA("Falla desconocida"),
    ERROR("Error"),
    INFO("Info"),
}

data class Evento(val momento: Long, val tipo: TipoEvento, val codigos: List<String>, val texto: String)

/** Ajustes (SharedPreferences) e historial (archivo JSON en la memoria interna de la app). */
class Almacen(context: Context) {
    private val prefs = context.getSharedPreferences("gncobd", Context.MODE_PRIVATE)
    private val archivo = File(context.filesDir, "historial.json")
    private val tecnico = File(context.filesDir, "tecnico.log")
    private val horaTecnico = SimpleDateFormat("dd/MM HH:mm:ss.SSS", Locale.US)

    fun leerAjustes() = Ajustes(
        direccionAdaptador = prefs.getString("direccion", null),
        nombreAdaptador = prefs.getString("nombre", null),
        conocidos = prefs.getStringSet("conocidos", emptySet())!!.toSet(),
        intervaloMin = prefs.getInt("intervalo", 5),
        monitoreoActivo = prefs.getBoolean("monitoreo", false),
        direccionAuto = prefs.getString("direccionAuto", null),
        nombreAuto = prefs.getString("nombreAuto", null),
        autoConectado = prefs.getBoolean("autoConectado", false),
        mantenerActiva = prefs.getBoolean("mantenerActiva", true),
        alarmaDesconocidas = prefs.getBoolean("alarmaDesconocidas", true),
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
            .apply()
    }

    /** Códigos desconocidos del último aviso, para no repetir la notificación en cada revisión. */
    var ultimasDesconocidas: Set<String>
        get() = prefs.getStringSet("ultimasDesconocidas", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("ultimasDesconocidas", v.toSet()).apply()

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

    /** Agrega una línea al registro técnico, con fecha y hora. Guarda como máximo ~400 KB. */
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
        const val MAXIMO_TECNICO = 400_000
    }
}
