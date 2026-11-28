package com.silviaobd2.obd

/** Respuestas ELM327 de ejemplo. Solo para demostración y pruebas; nunca se muestra como dato real. */
class SimulatedTransport : ObdTransport {

    override var isConnected: Boolean = false
        private set

    override fun open() {
        Thread.sleep(120)
        isConnected = true
    }

    override fun send(command: String): String {
        if (!isConnected) throw ObdException("Adaptador no conectado")
        Thread.sleep(80)
        val cmd = command.trim().uppercase()
        if (cmd.startsWith("01") && cmd != "0100" && cmd != "0101") {
            return "41 04 4D 41 05 80 41 06 88 41 07 94 41 0C 21 70 41 0D 40 " +
                "41 11 36 41 10 01 E0 41 14 2A 7E 41 2F 73 41 42 37 14 41 5E 02 BC " +
                "41 5C 7E 41 A6 00 0A FC 58\r>"
        }
        return when (cmd) {
            "ATZ" -> "ELM327 v1.5\r>"
            "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0" -> "OK\r>"
            "0100" -> "41 00 BE 1F A8 13\r>"
            "0101" -> "41 01 00 C0 00 00 00\r>"
            "03" -> "43 03 01 01 71 04 55 00 00\r>"
            "02" -> "42 04 61 05 80 0C 21 70 0D 40 11 36 2F 73 42 37 14\r>"
            "06" -> "46 01 01 00 2A 00 01 02 00 00 00 01 03 00 00 00 01 04 00 01 00 02 01 00 00 00\r>"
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
}
