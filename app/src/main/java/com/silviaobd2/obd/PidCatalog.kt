package com.silviaobd2.obd

import java.util.Locale

/** Valor ya escalado, con texto listo para mostrar y el id de umbral que le corresponde. */
data class PidValor(
    val numero: Double,
    val texto: String,
    val nivelId: String
)

data class PidDef(
    val id: Int,
    val bytes: Int,
    val calcular: (List<Int>) -> Double?,
    val digitos: Int = 1,
    val sufijo: String = "",
    val nivelId: String = "",
    val miles: Boolean = false
)

/**
 * Catálogo de PIDs Mode 01. La lista de etiquetas incluye también los PID de
 * estado (bitmap) para que "sensores declarados" sea legible; las definiciones
 * numéricas son las que Se leen y se escalan.
 */
object PidCatalog {

    private val es = Locale("es", "ES")

    private val nombres = mapOf(
        0x01 to "01 Estado desde borrado DTC",
        0x02 to "02 DTC del congelado",
        0x03 to "03 Estado del combustible",
        0x04 to "04 Carga del motor",
        0x05 to "05 Refrigerante",
        0x06 to "06 STFT banco 1",
        0x07 to "07 LTFT banco 1",
        0x08 to "08 STFT banco 2",
        0x09 to "09 LTFT banco 2",
        0x0A to "0A Presión de combustible",
        0x0B to "0B Presión admisión (MAP)",
        0x0C to "0C RPM",
        0x0D to "0D Velocidad",
        0x0E to "0E Avance de encendido",
        0x0F to "0F Temperatura de aire",
        0x10 to "10 MAF",
        0x11 to "11 TPS",
        0x12 to "12 Aire secundario",
        0x13 to "13 Sensores O2 presentes",
        0x14 to "14 O2 B1S1",
        0x15 to "15 O2 B1S2",
        0x16 to "16 O2 B1S3",
        0x17 to "17 O2 B1S4",
        0x18 to "18 O2 B2S1",
        0x19 to "19 O2 B2S2",
        0x1A to "1A O2 B2S3",
        0x1B to "1B O2 B2S4",
        0x1C to "1C Norma OBD",
        0x1F to "1F Tiempo desde arranque",
        0x20 to "20 PIDs soportados 21-40",
        0x2F to "2F Nivel de combustible",
        0x31 to "31 Distancia desde borrado DTC",
        0x33 to "33 Presión barométrica",
        0x3C to "3C Temp. catalizador B1S1",
        0x3D to "3D Temp. catalizador B2S1",
        0x3E to "3E Temp. catalizador B1S2",
        0x3F to "3F Temp. catalizador B2S2",
        0x40 to "40 PIDs soportados 41-60",
        0x41 to "41 Estado del ciclo",
        0x42 to "42 Voltaje de la ECU",
        0x43 to "43 Carga absoluta",
        0x44 to "44 Lambda comandada",
        0x45 to "45 Mariposa relativa",
        0x46 to "46 Temperatura ambiente",
        0x5C to "5C Aceite del motor",
        0x5E to "5E Caudal de combustible",
        0x60 to "60 PIDs soportados 61-80",
        0xA6 to "A6 Odómetro OBD"
    )

    private fun d1(
        id: Int,
        bytes: Int,
        factor: (Int) -> Double,
        digitos: Int = 1,
        sufijo: String = "",
        nivelId: String = ""
    ) = PidDef(id, 1, { b -> factor(b[0]) }, digitos, sufijo, nivelId)

    private fun d2(
        id: Int,
        factor: (Int) -> Double,
        digitos: Int = 1,
        sufijo: String = "",
        nivelId: String = "",
        miles: Boolean = false
    ) = PidDef(id, 2, { b -> factor((b[0] shl 8) or b[1]) }, digitos, sufijo, nivelId, miles)

    private fun d4(
        id: Int,
        factor: (Long) -> Double,
        digitos: Int = 1,
        sufijo: String = "",
        nivelId: String = "",
        miles: Boolean = false
    ) = PidDef(
        id, 4, {
            val v = ((it[0].toLong() and 0xFF) shl 24) or
                ((it[1].toLong() and 0xFF) shl 16) or
                ((it[2].toLong() and 0xFF) shl 8) or
                (it[3].toLong() and 0xFF)
            factor(v)
        }, digitos, sufijo, nivelId, miles
    )

    /** Definiciones numéricas; el resto de PID se muestran solo como "declarado". */
    val definiciones: Map<Int, PidDef> = listOf(
        d1(0x04, 1, { it * 100.0 / 255.0 }, 1, " %", "load"),
        d1(0x05, 1, { it - 40.0 }, 0, " °C", "coolant"),
        d1(0x06, 1, { (it - 128) * 100.0 / 128.0 }, 1, " %", "stft"),
        d1(0x07, 1, { (it - 128) * 100.0 / 128.0 }, 1, " %", "ltft"),
        d1(0x08, 1, { (it - 128) * 100.0 / 128.0 }, 1, " %", "stft"),
        d1(0x09, 1, { (it - 128) * 100.0 / 128.0 }, 1, " %", "ltft"),
        d1(0x0A, 1, { it * 3.0 }, 0, " kPa", "fuelpressure"),
        d1(0x0B, 1, { it.toDouble() }, 0, " kPa", "map"),
        d2(0x0C, { it / 4.0 }, 0, " rpm", "rpm", true),
        d1(0x0D, 1, { it.toDouble() }, 0, " km/h", "speed"),
        d1(0x0E, 1, { (it - 128) / 2.0 }, 1, "°", "spark"),
        d1(0x0F, 1, { it - 40.0 }, 0, " °C", "intake"),
        d2(0x10, { it / 100.0 }, 1, " g/s", "maf"),
        d1(0x11, 1, { it * 100.0 / 255.0 }, 1, " %", "tps"),
        d1(0x14, 1, { it / 200.0 }, 2, " V", "o2"),
        d1(0x15, 1, { it / 200.0 }, 2, " V", "o2"),
        d1(0x16, 1, { it / 200.0 }, 2, " V", "o2"),
        d1(0x17, 1, { it / 200.0 }, 2, " V", "o2"),
        d1(0x18, 1, { it / 200.0 }, 2, " V", "o2"),
        d1(0x19, 1, { it / 200.0 }, 2, " V", "o2"),
        d1(0x1A, 1, { it / 200.0 }, 2, " V", "o2"),
        d1(0x1B, 1, { it / 200.0 }, 2, " V", "o2"),
        d1(0x1F, 1, { it.toDouble() }, 0, " s", "runtime"),
        d1(0x2F, 1, { it * 100.0 / 255.0 }, 1, " %", "fuel"),
        d2(0x31, { it.toDouble() }, 0, " km", "distance", true),
        d1(0x33, 1, { it.toDouble() }, 0, " kPa", "baro"),
        d2(0x3C, { it / 10.0 - 40.0 }, 0, " °C", "cattemp"),
        d2(0x3D, { it / 10.0 - 40.0 }, 0, " °C", "cattemp"),
        d2(0x3E, { it / 10.0 - 40.0 }, 0, " °C", "cattemp"),
        d2(0x3F, { it / 10.0 - 40.0 }, 0, " °C", "cattemp"),
        d2(0x42, { it / 1000.0 }, 2, " V", "voltage"),
        d2(0x43, { it * 100.0 / 255.0 }, 1, " %", "load"),
        d2(0x44, { it * 2.0 / 65536.0 }, 2, " λ", "lambda"),
        d1(0x45, 1, { it * 100.0 / 255.0 }, 1, " %", "tps"),
        d1(0x46, 1, { it - 40.0 }, 0, " °C", "intake"),
        d1(0x5C, 1, { it - 40.0 }, 0, " °C", "aceite"),
        d2(0x5E, { it * 0.01 }, 2, " L/h", "fuelrate"),
        d4(0xA6, { it / 10.0 }, 1, " km", "odometro", true)
    ).associateBy { it.id }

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

    /** Nombre orientativo del monitor Mode 06; los desconocidos se dejan como MID genérico. */
    fun midNombre(mid: Int): String = when (mid) {
        0x01 -> "MID 01 · Fallos de encendido"
        0x02 -> "MID 02 · Sistema de combustible"
        0x03 -> "MID 03 · Componentes completos"
        0x04 -> "MID 04 · Catalizador"
        0x05 -> "MID 05 · Sensor de oxígeno"
        else -> "MID %02X · Monitor".format(Locale.ROOT, mid)
    }

    /** Escala un PID y devuelve número + texto, o null si no hay dato suficiente. */
    fun valor(pid: Int, bytes: List<Int>?): PidValor? {
        val def = definiciones[pid] ?: return null
        if (bytes == null || bytes.size < def.bytes) return null
        val numero = def.calcular(bytes) ?: return null
        if (numero.isNaN() || numero.isInfinite()) return null
        val texto = if (def.digitos == 0 && def.miles) {
            String.format(es, "%,.0f", numero)
        } else {
            String.format(es, "%." + def.digitos + "f", numero)
        }
        return PidValor(numero, texto + def.sufijo, def.nivelId)
    }
}
