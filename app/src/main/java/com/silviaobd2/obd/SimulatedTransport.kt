package com.silviaobd2.obd

/**
 * Respuestas ELM327 de ejemplo. Solo para demostración y pruebas; nunca se muestra como dato real.
 * Con extremo = true se simulan valores fuera de rango para ver colores y avisos.
 */
class SimulatedTransport(
    private val extremo: Boolean = false,
    /** Simula la forma en que responden los ELM327 reales sobre CAN: cabecera 7E8 + PCI. */
    private val canFrames: Boolean = false
) : ObdTransport {

    override var isConnected: Boolean = false
        private set

    override fun open() {
        Thread.sleep(if (extremo) 5 else 120)
        isConnected = true
    }

    override fun send(command: String): String {
        if (!isConnected) throw ObdException("Adaptador no conectado")
        Thread.sleep(if (extremo) 2 else 80)
        val cmd = command.trim().uppercase()
        if (cmd.startsWith("01") && cmd !in setOf("0100", "0101", "0120", "0140", "0160")) {
            return if (extremo) paqueteExtremo() else paqueteNormal()
        }
        return when (cmd) {
            "ATZ" -> "ELM327 v1.5\r>"
            "ATE0", "ATL0", "ATS0", "ATH0", "ATH1", "ATSP0" -> "OK\r>"
            "0100" -> if (extremo) "41 00 FF FF FF FF\r>" else "41 00 BE 1F A8 13\r>"
            "0101" -> if (extremo) "41 01 80 C0 00 00 00\r>" else "41 01 00 C0 00 00 00\r>"
            "0120" -> if (extremo) "41 20 FF FF FF FF\r>" else "NO DATA\r>"
            "0140" -> if (extremo) "41 40 FF FF FF FF\r>" else "NO DATA\r>"
            "0160" -> if (extremo) "41 60 FF FF FF FF\r>" else "NO DATA\r>"
            "03" -> if (canFrames) {
                "7E8 06 43 03 01 01 71 04 55\r\n7E9 06 43 01 71 00 00 00 00\r>"
            } else "43 03 01 01 71 04 55 00 00\r>"
            "07" -> if (canFrames) "7E8 08 47 01 71 04 20 00 00 00 00\r" else "NO DATA\r>"
            "02" -> "42 04 61 05 80 0C 21 70 0D 40 11 36 2F 73 42 37 14\r>"
            "06" -> if (extremo) modo06Extremo() else modo06Normal()
            "04" -> "44\r>"
            "0902" -> "49 02 01 33 4E 31 41 42 36 41\r\n" +
                "49 02 02 50 30 42 4C 31 32 33\r\n" +
                "49 02 03 34 35 36 00 00 00 00\r\n>"
            else -> "NO DATA\r>"
        }
    }

    override fun close() {
        isConnected = false
    }

    private fun paqueteNormal(): String =
        "41 04 4D 41 05 80 41 06 88 41 07 94 41 0C 21 70 41 0D 40 41 0F 46 " +
            "41 11 36 41 10 01 E0 41 14 2A 41 2F 73 41 42 37 14 41 5E 02 BC " +
            "41 5C 7E 41 31 03 E8 41 A6 00 0A FC 58\r>"

    /** Valores deliberadamente fuera de rango: agua 150 °C, RPM 6800, voltaje 10,8 V, LTFT +25 %. */
    private fun paqueteExtremo(): String = construir(
        0x04 to listOf(0xFF),      // carga 100 %
        0x05 to listOf(0xBE),      // refrigerante 150 °C
        0x06 to listOf(0x80),      // STFT 0 %
        0x07 to listOf(0xA0),      // LTFT +25 %
        0x0A to listOf(0xA7),      // presión combustible 501 kPa
        0x0B to listOf(0x64),      // MAP 100 kPa
        0x0C to listOf(0x6A, 0x40),// 6800 rpm
        0x0D to listOf(0xA0),      // 160 km/h
        0x0E to listOf(0xD0),      // avance 40°
        0x0F to listOf(0x6E),      // aire admisión 70 °C
        0x10 to listOf(0x1F, 0x40),// MAF 80 g/s
        0x11 to listOf(0xFF),      // TPS 100 %
        0x14 to listOf(0x04),      // O2 B1S1 0,02 V
        0x15 to listOf(0xB4),      // O2 B1S2 0,90 V
        0x1F to listOf(0xF0),      // 240 s desde arranque
        0x2F to listOf(0x0D),      // nivel 5 %
        0x31 to listOf(0x03, 0xE8),// 1000 km
        0x33 to listOf(0x5F),      // barométrica 95 kPa
        0x3C to listOf(0x26, 0xAC),// catalizador 950 °C
        0x42 to listOf(0x2A, 0x30),// 10,8 V
        0x43 to listOf(0x01, 0x18),// carga absoluta 110 %
        0x44 to listOf(0x6C, 0xCC),// lambda 0,85
        0x45 to listOf(0xFF),      // mariposa relativa 100 %
        0x46 to listOf(0x55),      // ambiente 45 °C
        0x5C to listOf(0xB9),      // aceite 145 °C
        0x5E to listOf(0x0B, 0xB8),// 30 L/h
        0xA6 to listOf(0x00, 0x0A, 0xFC, 0x58) // 71996 km
    )

    private fun construir(vararg pidBytes: Pair<Int, List<Int>>): String {
        val sb = StringBuilder()
        pidBytes.forEach { (pid, bytes) ->
            sb.append("41 ").append("%02X".format(pid)).append(' ')
            bytes.forEach { sb.append("%02X ".format(it)) }
        }
        return sb.toString().trim() + "\r>"
    }

    private fun modo06Normal(): String =
        "46 01 01 2A 00 FF 01 02 00 00 00 01 03 00 00 00 01 04 1E 00 FF " +
            "02 01 00 00 FF 04 01 C8 00 FF\r>"

    /** Dos frame ISO-TP: ocho monitores, el primero por encima del máximo que reporta la ECU. */
    private fun modo06Extremo(): String =
        "7E8 10 15 46 01 01 FF 00 64 01 02 0A 00 FF 01 03 00 00 FF 01 04 14 00 FF 02 01 05 00 FF\r\n" +
            "7E8 21 03 01 1E 00 FF 04 01 C8 00 FF 06 01 01 00 FF\r\n>"
}
