package ar.gncobd.core

/**
 * Códigos de falla OBD-II (DTC) como P0171.
 *
 * Cada código viaja en dos bytes:
 *  - bits 7-6 del primer byte: sistema (00 P motor, 01 C chasis, 10 B carrocería, 11 U red)
 *  - bits 5-4: primer dígito (0 genérico, 1 del fabricante, ...)
 *  - bits 3-0: segundo dígito
 *  - segundo byte: los dos últimos dígitos
 */
object Dtc {
    private val SISTEMAS = charArrayOf('P', 'C', 'B', 'U')
    private val FORMATO = Regex("^[PCBU][0-3][0-9A-F]{3}$")

    /** Devuelve el código, o null si los dos bytes son 00 00 (relleno, "sin código"). */
    fun decodificar(b1: Int, b2: Int): String? {
        if (b1 == 0 && b2 == 0) return null
        val sistema = SISTEMAS[(b1 shr 6) and 0x3]
        val d1 = (b1 shr 4) and 0x3
        val d2 = b1 and 0xF
        return "%c%d%X%02X".format(sistema, d1, d2, b2 and 0xFF)
    }

    /** Pone en mayúsculas y quita espacios; null si no tiene forma de código OBD-II. */
    fun normalizar(texto: String): String? {
        val c = texto.trim().uppercase().replace(" ", "")
        return if (FORMATO.matches(c)) c else null
    }

    /** Descripción en castellano de los códigos más comunes; null si no está en la lista. */
    fun descripcion(codigo: String): String? = DESCRIPCIONES[codigo]

    private val DESCRIPCIONES = mapOf(
        "P0100" to "Sensor de flujo de aire (MAF): circuito",
        "P0101" to "Sensor de flujo de aire (MAF): rango/rendimiento",
        "P0102" to "Sensor de flujo de aire (MAF): señal baja",
        "P0103" to "Sensor de flujo de aire (MAF): señal alta",
        "P0106" to "Sensor de presión del múltiple (MAP): rango/rendimiento",
        "P0110" to "Sensor de temperatura de aire de admisión: circuito",
        "P0115" to "Sensor de temperatura del refrigerante: circuito",
        "P0120" to "Sensor de posición del acelerador: circuito",
        "P0125" to "Temperatura del refrigerante insuficiente para lazo cerrado",
        "P0128" to "Termostato: temperatura del refrigerante por debajo de la de regulación",
        "P0130" to "Sonda lambda (banco 1, sensor 1): circuito",
        "P0131" to "Sonda lambda (banco 1, sensor 1): tensión baja",
        "P0132" to "Sonda lambda (banco 1, sensor 1): tensión alta",
        "P0133" to "Sonda lambda (banco 1, sensor 1): respuesta lenta",
        "P0134" to "Sonda lambda (banco 1, sensor 1): sin actividad",
        "P0135" to "Sonda lambda (banco 1, sensor 1): calefactor",
        "P0136" to "Sonda lambda (banco 1, sensor 2): circuito",
        "P0141" to "Sonda lambda (banco 1, sensor 2): calefactor",
        "P0170" to "Corrección de combustible (banco 1)",
        "P0171" to "Mezcla demasiado pobre (banco 1)",
        "P0172" to "Mezcla demasiado rica (banco 1)",
        "P0174" to "Mezcla demasiado pobre (banco 2)",
        "P0175" to "Mezcla demasiado rica (banco 2)",
        "P0300" to "Fallo de encendido aleatorio / en varios cilindros",
        "P0301" to "Fallo de encendido en cilindro 1",
        "P0302" to "Fallo de encendido en cilindro 2",
        "P0303" to "Fallo de encendido en cilindro 3",
        "P0304" to "Fallo de encendido en cilindro 4",
        "P0316" to "Fallo de encendido detectado al arrancar (primeras 1000 rev.)",
        "P0325" to "Sensor de detonación: circuito",
        "P0335" to "Sensor de posición del cigüeñal: circuito",
        "P0340" to "Sensor de posición del árbol de levas: circuito",
        "P0400" to "Recirculación de gases de escape (EGR): flujo",
        "P0401" to "Recirculación de gases de escape (EGR): flujo insuficiente",
        "P0420" to "Eficiencia del catalizador por debajo del umbral (banco 1)",
        "P0440" to "Sistema de control de evaporación (EVAP)",
        "P0441" to "Sistema EVAP: flujo de purga incorrecto",
        "P0442" to "Sistema EVAP: pérdida pequeña",
        "P0443" to "Sistema EVAP: válvula de purga, circuito",
        "P0455" to "Sistema EVAP: pérdida grande",
        "P0456" to "Sistema EVAP: pérdida muy pequeña",
        "P0457" to "Sistema EVAP: pérdida (tapa de combustible floja o ausente)",
        "P0500" to "Sensor de velocidad del vehículo",
        "P0505" to "Control de ralentí",
        "P0506" to "Ralentí más bajo que lo esperado",
        "P0507" to "Ralentí más alto que lo esperado",
        "P0560" to "Tensión del sistema (batería)",
        "P0562" to "Tensión del sistema baja",
        "P0563" to "Tensión del sistema alta",
        "P0603" to "Módulo de control: error de memoria KAM",
        "P0700" to "Falla en el sistema de control de la transmisión",
        "P1000" to "Ford: monitores de diagnóstico sin completar (no es una falla)",
        "P2195" to "Sonda lambda (banco 1, sensor 1): señal clavada en pobre",
        "P2196" to "Sonda lambda (banco 1, sensor 1): señal clavada en rico",
        "P2270" to "Sonda lambda (banco 1, sensor 2): señal clavada en pobre",
        "P2271" to "Sonda lambda (banco 1, sensor 2): señal clavada en rico",
    )
}
