package com.silviaobd2.obd

/** Protocolo OBD-II sobre ELM327: initialize, Mode 03, 02, 06 y 04. */
class Elm327Protocol(private val transport: ObdTransport) {

    fun initialize() {
        if (!transport.isConnected) transport.open()
        send("ATZ")
        send("ATE0")
        send("ATL0")
        send("ATS0")
        send("ATH0")
        send("ATSP0")
    }

    fun readDtc(): List<Dtc> {
        val bytes = payloadBytes(send("03"), "43")
        val resultado = mutableListOf<Dtc>()
        var i = 0
        while (i + 1 < bytes.size) {
            val b1 = bytes[i] and 0xFF
            val b2 = bytes[i + 1] and 0xFF
            if (b1 == 0 && b2 == 0) break
            val code = decodeDtc(b1, b2)
            resultado.add(Dtc(code, DtcCatalog.describe(code)))
            i += 2
        }
        return resultado
    }

    fun readFreezeFrame(): FreezeFrame? {
        val bytes = payloadBytes(send("02"), "42")
        if (bytes.isEmpty()) return null

        val valores = mutableMapOf<Int, Int>()
        var i = 0
        while (i < bytes.size) {
            val pid = bytes[i] and 0xFF
            when (pid) {
                0x04, 0x05, 0x0D, 0x11, 0x2F -> {
                    if (i + 1 < bytes.size) {
                        valores[pid] = bytes[i + 1] and 0xFF
                        i += 2
                    } else i++
                }
                0x0C, 0x42 -> {
                    if (i + 2 < bytes.size) {
                        valores[pid] = ((bytes[i + 1] and 0xFF) shl 8) or (bytes[i + 2] and 0xFF)
                        i += 3
                    } else i++
                }
                else -> i++
            }
        }

        return FreezeFrame(
            rpm = valores[0x0C]?.div(4),
            speedKph = valores[0x0D],
            coolantC = valores[0x05]?.minus(40),
            loadPct = valores[0x04]?.times(100)?.div(255),
            tpsPct = valores[0x11]?.times(100)?.div(255),
            fuelPct = valores[0x2F]?.times(100)?.div(255),
            voltage = valores[0x42]?.let { it / 1000.0 }
        )
    }

    /**
     * Mode 06 puede llegar en varios frame (ISO-TP). Se unen los datos útiles
     * y se leen grupos de 5 bytes: MID, TID, valor, mínimo y máximo.
     */
    fun readMode06(): List<Mode06Result> {
        val datos = mutableListOf<Int>()
        send("06").lines().forEach { linea ->
            val hex = normalizar(linea)
            if (hex.isEmpty()) return@forEach
            val inicioContinuacion = listOf("21", "22", "23")
                .mapNotNull { hex.indexOf(it, 3).takeIf { pos -> pos >= 0 } }
                .minOrNull()
            val datosLinea = when {
                hex.startsWith("21") || hex.startsWith("22") || hex.startsWith("23") ->
                    hex.substring(2)
                inicioContinuacion != null -> hex.substring(inicioContinuacion + 2)
                hex.contains("46") -> hex.substring(hex.indexOf("46") + 2)
                else -> ""
            }
            var i = 0
            while (i + 1 < datosLinea.length) {
                datosLinea.substring(i, i + 2).toIntOrNull(16)?.let { datos.add(it) }
                i += 2
            }
        }

        val resultado = mutableListOf<Mode06Result>()
        var i = 0
        while (i + 4 < datos.size) {
            resultado.add(
                Mode06Result(
                    mid = datos[i] and 0xFF,
                    tid = datos[i + 1] and 0xFF,
                    value = datos[i + 2] and 0xFF,
                    min = datos[i + 3] and 0xFF,
                    max = datos[i + 4] and 0xFF
                )
            )
            i += 5
        }
        return resultado
    }

    /** VIN por Mode 09 PID 02. En Nissan el código exacto del motor no viene en el VIN: se coteja con la ECU. */
    fun readVin(): String? {
        val lineas = send("0902").lines()
            .map { it.trim() }
            .filter { limpiarLinea(it).startsWith("4902", ignoreCase = true) }
        if (lineas.isEmpty()) return null

        val sb = StringBuilder()
        for (linea in lineas) {
            val hex = limpiarLinea(linea)
            var i = 6 // 49 02 + número de línea; los tres primeros son < 0x20 y se filtran igualmente
            while (i + 1 < hex.length) {
                val c = hex.substring(i, i + 2).toIntOrNull(16) ?: 0
                if (c in 32..126) sb.append(c.toChar())
                i += 2
            }
        }
        val vin = sb.toString().trim()
        return when {
            vin.isEmpty() -> null
            vin.length >= 17 -> vin.take(17)
            else -> vin
        }
    }

    /** PIDs soportados en el rango 01-20, según Mode 01 PID 00. */
    fun readSupportedPids(): String? = readPidMask("0100")

    /**
     * Descubre rangos 01-20, 21-40, 41-60 y 61-80 con 0100/0120/0140/0160.
     * Si un rango no responde se omite; nunca se asume que existe un PID.
     */
    fun readPidInfo(): PidInfo? {
        val rangos = listOf(
            "0100" to 0x01,
            "0120" to 0x21,
            "0140" to 0x41,
            "0160" to 0x61
        )
        val soportados = mutableListOf<Int>()
        var primera: String? = null
        for ((comando, inicio) in rangos) {
            val mascara = readPidMask(comando) ?: continue
            if (primera == null) primera = mascara
            soportados.addAll(PidCatalog.decode(mascara, inicio))
        }
        val mascara = primera ?: return null
        return PidInfo(
            mascara01 = mascara,
            soportados = soportados.sorted().distinct(),
            detalle = PidCatalog.resumen(soportados),
            refrigeranteSoportado = PidCatalog.soporta(0x05, soportados)
        )
    }

    private fun readPidMask(comando: String): String? {
        val hex = normalizar(send(comando))
        val marca = "41" + comando.substring(2)
        val i = hex.indexOf(marca)
        if (i < 0 || i + 12 > hex.length) return null
        val mascara = hex.substring(i + 4, i + 12)
        return if (mascara.all { it == '0' }) null else mascara
    }

    /** Estado de readiness y testigo MIL, según Mode 01 PID 01. */
    fun readReadiness(): String? {
        val hex = normalizar(send("0101"))
        val i = hex.indexOf("4101")
        if (i < 0 || i + 14 > hex.length) return null
        val a = hex.substring(i + 4, i + 6).toIntOrNull(16) ?: return null
        val mil = if ((a and 0x80) != 0) "ON" else "OFF"
        val confirmados = a and 0x7F
        val spark = hex.substring(i + 6, i + 10)
        val compression = hex.substring(i + 10, i + 14)
        return "MIL $mil · DTC confirmados $confirmados · readiness $spark / $compression"
    }

    /** Borrado de DTC. La UI debe pedir confirmación antes de llamarlo. */
    fun clearDtc(): Boolean {
        val respuesta = normalizar(send("04"))
        return respuesta.contains("44") || respuesta.contains("OK")
    }

    /** @param closeTransport false para reutilizar una conexión Bluetooth ya abierta. */
    fun fullScan(closeTransport: Boolean = true): DiagnosticReport {
        try {
            initialize()
            val dtcs = readDtc()
            val freeze = readFreezeFrame()
            val mode06 = readMode06()
            val vin = readVin()
            val pids = try { readSupportedPids() } catch (e: Exception) { null }
            val pidInfo = try { readPidInfo() } catch (e: Exception) { null }
            val readiness = try { readReadiness() } catch (e: Exception) { null }
            return DiagnosticReport(dtcs, freeze, mode06, vin, pids, readiness, pidInfo)
        } finally {
            if (closeTransport) transport.close()
        }
    }

    private fun send(comando: String): String = transport.send(comando)

    private fun payloadBytes(raw: String, modeByte: String): List<Int> {
        val linea = raw.lines()
            .map { it.trim() }
            .firstOrNull { limpiarLinea(it).startsWith(modeByte, ignoreCase = true) }
            ?: return emptyList()

        val hex = limpiarLinea(linea)
        val inicio = hex.indexOf(modeByte, ignoreCase = true)
        if (inicio < 0) return emptyList()

        val datos = hex.substring(inicio + modeByte.length)
        val salida = mutableListOf<Int>()
        var i = 0
        while (i + 1 < datos.length) {
            datos.substring(i, i + 2).toIntOrNull(16)?.let { salida.add(it) }
            i += 2
        }
        return salida
    }

    private fun limpiarLinea(linea: String): String {
        var s = linea
        if (s.contains(':')) s = s.substring(s.lastIndexOf(':') + 1)
        return s.filter { it.isDigit() || it in 'A'..'F' || it in 'a'..'f' }
    }

    private fun normalizar(raw: String): String =
        raw.uppercase().filter { it.isDigit() || it in 'A'..'F' }

    private fun decodeDtc(b1: Int, b2: Int): String {
        val prefijo = when ((b1 shr 6) and 0x03) {
            0 -> "P"
            1 -> "C"
            2 -> "B"
            else -> "U"
        }
        val d1 = (b1 shr 4) and 0x03
        val d2 = b1 and 0x0F
        val d3 = (b2 shr 4) and 0x0F
        val d4 = b2 and 0x0F
        return "$prefijo$d1$d2$d3$d4"
    }
}
