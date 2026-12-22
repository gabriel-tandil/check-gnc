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
    /** Graba el tráfico de la red del auto en cada revisión, para buscar el dato de las luces. */
    val exploracionActiva: Boolean = true,
    /** Aviso hablado si vas rápido con las luces apagadas. */
    val avisoLuces: Boolean = true,
    val velocidadAviso: Int = 80,
    val segundosAviso: Int = 15,
    /** Dónde está el dato de las luces (ReglaLuces.guardar()); null mientras no se elija. */
    val reglaLuces: String? = null,
    /** Módulos que contestaron consultas de diagnóstico (códigos, "726"); null si nunca se buscó. */
    val modulosDiag: List<String>? = null,
    /** Datos de diagnóstico que contestan los módulos ("726/4022"): se leen en cada grabación guiada. */
    val datosDiag: List<String> = emptyList(),
    /** Módulos en los que ya se terminó de buscar datos. */
    val modulosBuscados: List<String> = emptyList(),
    /** Resumen de la última "Probar el adaptador". */
    val pruebaAdaptador: String? = null,
    /** El adaptador tiene el filtro de respuestas roto: las consultas a módulos van sin filtro. */
    val diagSinFiltro: Boolean = false,
) {
    /**
     * El servicio tiene que estar revisando. Con el Bluetooth del auto elegido, solo mientras
     * está conectado: si no está, el auto no está cerca y probar solo daría errores. Sin el
     * Bluetooth del auto elegido, cuando está el monitoreo fijo.
     */
    val debeMonitorear: Boolean get() = if (direccionAuto != null) autoConectado else monitoreoActivo

    /** El servicio tiene que estar corriendo, revise o no. */
    val servicioNecesario: Boolean get() = mantenerActiva || debeMonitorear
}

enum class TipoEvento(val titulo: String) {
    BORRADO("Borrado automático"),
    BORRADO_MANUAL("Borrado manual"),
    FALLA_NUEVA("Falla desconocida"),
    ERROR("Error"),
    LUCES("Luces apagadas"),
    INFO("Info"),
}

/** Una grabación de la red CAN, con la etiqueta de cómo estaban las luces. */
data class Grabacion(
    val momento: Long,
    val etiqueta: String,
    val captura: ar.gncobd.core.Captura,
    val velocidad: Int? = null,
    val rpm: Int? = null,
) {
    companion object {
        const val AUTOMATICA = "automatica"
        const val APAGADAS = "luces_apagadas"
        const val BAJAS = "luces_bajas"
        const val AUTO_APAGADAS = "auto_apagadas"
        const val AUTO_ENCENDIDAS = "auto_encendidas"

        /** Grabaciones con las luces realmente apagadas / prendidas, sea con la perilla o en automático. */
        val SIN_LUZ = setOf(APAGADAS, AUTO_APAGADAS)
        val CON_LUZ = setOf(BAJAS, AUTO_ENCENDIDAS)

        fun descripcion(etiqueta: String?) = when (etiqueta) {
            APAGADAS -> "perilla en apagado"
            BAJAS -> "perilla en bajas"
            AUTO_APAGADAS -> "automático, luces apagadas"
            AUTO_ENCENDIDAS -> "automático, luces prendidas"
            else -> "automática"
        }
    }
}

data class Evento(val momento: Long, val tipo: TipoEvento, val codigos: List<String>, val texto: String)

/** Ajustes (SharedPreferences) e historial (archivo JSON en la memoria interna de la app). */
class Almacen(context: Context) {
    private val prefs = context.getSharedPreferences("gncobd", Context.MODE_PRIVATE)
    private val archivo = File(context.filesDir, "historial.json")
    private val tecnico = File(context.filesDir, "tecnico.log")
    private val exploracion = File(context.filesDir, "exploracion.jsonl")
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
        exploracionActiva = prefs.getBoolean("exploracionActiva", true),
        avisoLuces = prefs.getBoolean("avisoLuces", true),
        velocidadAviso = prefs.getInt("velocidadAviso", 80),
        segundosAviso = prefs.getInt("segundosAviso", 15),
        reglaLuces = prefs.getString("reglaLuces", null),
        modulosDiag = prefs.getString("modulosDiag", null)?.let { lista(it) },
        datosDiag = lista(prefs.getString("datosDiag", "")),
        modulosBuscados = lista(prefs.getString("modulosBuscados", "")),
        pruebaAdaptador = prefs.getString("pruebaAdaptador", null),
        diagSinFiltro = prefs.getBoolean("diagSinFiltro", false),
    )

    private fun lista(texto: String?) = texto.orEmpty().split(',').filter { it.isNotBlank() }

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
            .putBoolean("exploracionActiva", a.exploracionActiva)
            .putBoolean("avisoLuces", a.avisoLuces)
            .putInt("velocidadAviso", a.velocidadAviso)
            .putInt("segundosAviso", a.segundosAviso)
            .putString("reglaLuces", a.reglaLuces)
            .putString("modulosDiag", a.modulosDiag?.joinToString(","))
            .putString("datosDiag", a.datosDiag.joinToString(","))
            .putString("modulosBuscados", a.modulosBuscados.joinToString(","))
            .putString("pruebaAdaptador", a.pruebaAdaptador)
            .putBoolean("diagSinFiltro", a.diagSinFiltro)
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

    /** Agrega una grabación de la red CAN (una línea JSON por grabación). Guarda como máximo ~2 MB. */
    @Synchronized
    fun agregarGrabacion(g: Grabacion) {
        try {
            val tramas = JSONObject()
            for ((id, lista) in g.captura.tramas) {
                tramas.put(id, JSONArray(lista.map { d -> d.joinToString(" ") { "%02X".format(it) } }.distinct()))
            }
            val o = JSONObject()
                .put("momento", g.momento)
                .put("etiqueta", g.etiqueta)
                .put("velocidad", g.velocidad ?: JSONObject.NULL)
                .put("rpm", g.rpm ?: JSONObject.NULL)
                .put("tramas", tramas)
            exploracion.appendText(o.toString() + "\n")
            if (exploracion.length() > MAXIMO_EXPLORACION) {
                // Recorta las automáticas más viejas; las guiadas (con etiqueta de luces) se conservan.
                val lineas = exploracion.readLines()
                val guiadas = lineas.filter { !it.contains("\"etiqueta\":\"${Grabacion.AUTOMATICA}\"") }
                val automaticas = lineas - guiadas.toSet()
                exploracion.writeText((guiadas + automaticas.takeLast(automaticas.size / 2)).joinToString("\n") + "\n")
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun leerGrabaciones(soloGuiadas: Boolean = true): List<Grabacion> {
        if (!exploracion.exists()) return emptyList()
        return exploracion.readLines().mapNotNull { linea ->
            try {
                val o = JSONObject(linea)
                val etiqueta = o.getString("etiqueta")
                if (soloGuiadas && etiqueta == Grabacion.AUTOMATICA) return@mapNotNull null
                val t = o.getJSONObject("tramas")
                val mapa = t.keys().asSequence().associateWith { id ->
                    val arr = t.getJSONArray(id)
                    (0 until arr.length()).map { i ->
                        arr.getString(i).split(' ').filter { it.isNotEmpty() }.map { it.toInt(16) }
                    }
                }
                Grabacion(
                    o.getLong("momento"), etiqueta, ar.gncobd.core.Captura(mapa),
                    o.optInt("velocidad", -1).takeIf { it >= 0 }, o.optInt("rpm", -1).takeIf { it >= 0 },
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    fun archivoExploracion(): File = exploracion

    @Synchronized
    fun borrarGrabaciones() {
        exploracion.delete()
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
        const val MAXIMO_EXPLORACION = 2_000_000
    }
}
