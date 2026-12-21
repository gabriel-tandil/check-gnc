package ar.gncobd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.SystemClock
import ar.gncobd.core.TransporteElm
import java.io.Closeable
import java.io.IOException
import java.util.UUID

/** Conexión por Bluetooth clásico (perfil serie SPP) con un adaptador ELM327. */
class TransporteBluetooth private constructor(
    private val socket: BluetoothSocket,
    /** Forma de conexión que funcionó (para el registro técnico). */
    val forma: String,
) : TransporteElm, Closeable {

    private val entrada = socket.inputStream
    private val salida = socket.outputStream

    override fun enviar(comando: String, timeoutMs: Long): String {
        // Descarta restos de una respuesta anterior.
        while (entrada.available() > 0) entrada.read()

        salida.write("$comando\r".toByteArray(Charsets.US_ASCII))
        salida.flush()

        val texto = StringBuilder()
        var limite = SystemClock.elapsedRealtime() + timeoutMs
        var extendido = false
        while (true) {
            if (entrada.available() > 0) {
                val c = entrada.read()
                if (c < 0) throw IOException("El adaptador cerró la conexión")
                if (c == '>'.code) return texto.toString()
                if (c != 0) texto.append(c.toChar())
                // Buscando el protocolo puede tardar más que el tiempo pedido: se le da hasta 20 s.
                if (!extendido && "SEARCHING" in texto) {
                    extendido = true
                    limite = maxOf(limite, SystemClock.elapsedRealtime() + 20_000)
                }
            } else {
                if (SystemClock.elapsedRealtime() > limite) {
                    val llego = texto.toString().trim().replace('\r', '|').replace('\n', '|').take(80)
                    throw IOException(
                        "El adaptador no respondió a $comando" + if (llego.isNotEmpty()) " (llegó: $llego)" else "",
                    )
                }
                Thread.sleep(10)
            }
        }
    }

    /**
     * Antes del primer comando: junta lo que el adaptador mande solo al conectarse, sin
     * mandarle nada. Algunos adaptadores toman cualquier caracter suelto como un Enter y
     * repiten el último comando (eso hacía antes un espacio: el adaptador nuevo contestaba
     * "SEARCHING..." y quedaba ocupado). Si el adaptador está buscando el protocolo, espera
     * a que termine (hasta [busquedaMs]). Devuelve lo que llegó, para el registro.
     */
    fun despertar(esperaMs: Long = 1_000, busquedaMs: Long = 20_000): String {
        val texto = StringBuilder()
        val inicio = SystemClock.elapsedRealtime()
        var limite = inicio + esperaMs
        while (SystemClock.elapsedRealtime() < limite) {
            if (entrada.available() > 0) {
                val c = entrada.read()
                if (c < 0) throw IOException("El adaptador cerró la conexión")
                if (c == '>'.code) break
                if (c != 0) texto.append(c.toChar())
                if ("SEARCHING" in texto) limite = maxOf(limite, inicio + busquedaMs)
            } else {
                Thread.sleep(10)
            }
        }
        return texto.toString().trim()
    }

    override fun monitorear(comando: String, duracionMs: Long): String {
        while (entrada.available() > 0) entrada.read()
        salida.write("$comando\r".toByteArray(Charsets.US_ASCII))
        salida.flush()

        val texto = StringBuilder()
        val fin = SystemClock.elapsedRealtime() + duracionMs
        // Junta lo que llega. Si el adaptador corta solo (por ejemplo, "BUFFER FULL"),
        // aparece el prompt '>' y no hay que mandarle nada: un CR repetiría el ATMA.
        while (SystemClock.elapsedRealtime() < fin) {
            if (entrada.available() > 0) {
                val c = entrada.read()
                if (c < 0) throw IOException("El adaptador cerró la conexión")
                if (c == '>'.code) return texto.toString()
                if (c != 0) texto.append(c.toChar())
            } else {
                Thread.sleep(5)
            }
        }
        // Cualquier caracter corta el monitoreo. Un espacio, porque el ELM327 ignora los
        // espacios si llegara a quedar delante del próximo comando.
        for (intento in 1..2) {
            salida.write(" ".toByteArray(Charsets.US_ASCII))
            salida.flush()
            val limite = SystemClock.elapsedRealtime() + 2_000
            while (SystemClock.elapsedRealtime() < limite) {
                if (entrada.available() > 0) {
                    val c = entrada.read()
                    if (c < 0) throw IOException("El adaptador cerró la conexión")
                    if (c == '>'.code) return texto.toString()
                    if (c != 0) texto.append(c.toChar())
                } else {
                    Thread.sleep(5)
                }
            }
        }
        throw IOException("El adaptador no dejó de monitorear")
    }

    override fun close() {
        try {
            socket.close()
        } catch (_: IOException) {
        }
    }

    companion object {
        private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        @SuppressLint("MissingPermission")
        private val FORMAS: List<Pair<String, (BluetoothDevice) -> BluetoothSocket>> = listOf(
            "segura" to { it.createRfcommSocketToServiceRecord(SPP) },
            "insegura" to { it.createInsecureRfcommSocketToServiceRecord(SPP) },
            "canal 1" to {
                it.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                    .invoke(it, 1) as BluetoothSocket
            },
        )

        /** Índice en [FORMAS] de la última que conectó: se prueba primero. */
        @Volatile
        private var ultimaForma = 0

        /** La próxima conexión empieza por otra forma (si la anterior conectó pero el adaptador no contestó). */
        fun probarOtraForma() {
            ultimaForma = (ultimaForma + 1) % FORMAS.size
        }

        /**
         * Conecta con el adaptador ya emparejado. Prueba tres formas, porque muchos
         * ELM327 clones solo aceptan alguna de ellas.
         * @throws IOException si no se pudo conectar.
         * @throws SecurityException si falta el permiso BLUETOOTH_CONNECT.
         */
        @SuppressLint("MissingPermission")
        fun conectar(context: Context, direccion: String): TransporteBluetooth {
            val adaptador = context.getSystemService(BluetoothManager::class.java)?.adapter
                ?: throw IOException("El celular no tiene Bluetooth")
            if (!adaptador.isEnabled) throw IOException("El Bluetooth del celular está apagado")
            val dispositivo = adaptador.getRemoteDevice(direccion)

            // Primero la forma que funcionó la última vez.
            val orden = FORMAS.indices.sortedBy { if (it == ultimaForma) -1 else it }
            var ultimoError: Exception? = null
            for (i in orden) {
                val (nombre, crear) = FORMAS[i]
                val socket = try {
                    crear(dispositivo)
                } catch (e: Exception) {
                    ultimoError = e
                    continue
                }
                try {
                    socket.connect()
                    ultimaForma = i
                    return TransporteBluetooth(socket, nombre)
                } catch (e: IOException) {
                    ultimoError = e
                    try {
                        socket.close()
                    } catch (_: IOException) {
                    }
                }
            }
            throw IOException("No se pudo conectar con el adaptador", ultimoError)
        }

        /**
         * true si el celular está conectado ahora a ese dispositivo. Usa un método oculto de
         * Android (BluetoothDevice.isConnected); si no está disponible devuelve false.
         */
        fun estaConectado(context: Context, direccion: String): Boolean = try {
            val adaptador = context.getSystemService(BluetoothManager::class.java)?.adapter
            val dispositivo = adaptador?.getRemoteDevice(direccion)
            dispositivo?.javaClass?.getMethod("isConnected")?.invoke(dispositivo) as? Boolean ?: false
        } catch (_: Exception) {
            false
        }

        /** Dispositivos emparejados con el celular (nombre, dirección). */
        @SuppressLint("MissingPermission")
        fun emparejados(context: Context): List<Pair<String, String>> {
            val adaptador = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
            return try {
                adaptador.bondedDevices.orEmpty()
                    .map { (it.name ?: it.address) to it.address }
                    .sortedBy { it.first.lowercase() }
            } catch (_: SecurityException) {
                emptyList()
            }
        }
    }
}
