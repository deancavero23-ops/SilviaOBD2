package com.silviaobd2.obd

import java.util.Locale

/**
 * Catálogo de PIDs Mode 01 relevantes para el Sentra 2.0 y para el diagnóstico
 * del usuario. Solo describe cómo se interpreta la máscara que envía la ECU;
 * nunca inventa un valor cuando el PID no está soportado.
 */
object PidCatalog {

    private val nombres = mapOf(
        0x01 to "01 DTC activos",
        0x02 to "02 Estado del combustible",
        0x03 to "03 DTC almacenados",
        0x04 to "04 Carga del motor",
        0x05 to "05 Refrigerante",
        0x06 to "06 STFT banco 1",
        0x07 to "07 LTFT banco 1",
        0x08 to "08 STFT banco 2",
        0x0C to "0C RPM",
        0x0D to "0D Velocidad",
        0x0E to "0E Avance de encendido",
        0x0F to "0F Temperatura de aire",
        0x10 to "10 MAF",
        0x11 to "11 TPS",
        0x13 to "13 Sensor de oxígeno",
        0x15 to "15 Ajuste combustible B1",
        0x1C to "1C Norma OBD",
        0x1F to "1F Tipo de combustible",
        0x2F to "2F Nivel de combustible",
        0x42 to "42 Voltaje de la ECU",
        0x5C to "5C Aceite del motor",
        0x5E to "5E Caudal de combustible",
        0xA6 to "A6 Odómetro OBD"
    )

    /** Decodifica una máscara de 4 bytes: bit 7 del primer byte = primer PID del rango. */
    fun decode(mascara: String, primerPid: Int): List<Int> {
        val hex = mascara.uppercase(Locale.ROOT).filter { it.isDigit() || it in 'A'..'F' }
        if (hex.length != 8) return emptyList()
        val bits = buildString {
            hex.forEach { append(it.digitToInt(16).toString(2).padStart(4, '0')) }
        }
        return bits.indices.filter { bits[it] == '1' }.map { primerPid + it }
    }

    fun describe(pid: Int): String =
        nombres[pid] ?: "%02X (sin etiqueta local)".format(Locale.ROOT, pid)

    /** Lista legible de los PID que la ECU dice soportar. */
    fun resumen(soportados: Collection<Int>): String =
        soportados.sorted().distinct().joinToString(" · ") { describe(it) }

    fun soporta(pid: Int, soportados: Collection<Int>): Boolean = pid in soportados
}
