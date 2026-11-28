package com.silviaobd2.obd

import java.util.Locale

/**
 * Mode 01 en vivo. Consulta varios PID en una sola orden ELM327 y etiqueta
 * cada valor con su origen real: OBD, CALC o GPS.
 */
class Mode01Reader(
    private val transport: ObdTransport,
    private val origen: String = "SIMULADO",
    private val altitud: String? = null,
    private val rendimiento: Double = 0.28
) {

    /** Longitud en bytes de los datos de cada PID soportado. */
    private val longitudes = mapOf(
        0x04 to 1,  // carga del motor
        0x05 to 1,  // temperatura del refrigerante
        0x06 to 1,  // STFT banco 1
        0x07 to 1,  // LTFT banco 1
        0x0C to 2,  // rpm
        0x0D to 1,  // velocidad
        0x11 to 1,  // TPS
        0x2F to 1,  // nivel de combustible
        0x42 to 2,  // voltaje de la ECU
        0x10 to 2,  // MAF
        0x14 to 2,  // sensor O2 banco 1 sensor 1
        0x5E to 2   // caudal de combustible
    )

    private val pidOrder = longitudes.keys.sorted()
    private val es = Locale("es", "ES")

    fun readLive(): LiveSnapshot {
        if (!transport.isConnected) transport.open()

        // BLE sin negociación de MTU solo acepta 20 bytes por escritura. Se agrupan
        // 4 PID por orden (10 bytes + CR) y se fusionan las respuestas.
        val v = mutableMapOf<Int, List<Int>>()
        for (grupo in pidOrder.chunked(4)) {
            val comando = "01" + grupo.joinToString("") { "%02X".format(it).uppercase() }
            v.putAll(parsear(transport.send(comando)))
        }

        val rpm = wordAB(v[0x0C])?.div(4.0)
        val velocidad = byteA(v[0x0D])?.toDouble()
        val carga = byteA(v[0x04])?.let { it * 100.0 / 255.0 }
        val agua = byteA(v[0x05])?.let { it - 40.0 }
        val stft = trim(v[0x06])
        val ltft = trim(v[0x07])
        val tps = byteA(v[0x11])?.let { it * 100.0 / 255.0 }
        val nivel = byteA(v[0x2F])?.let { it * 100.0 / 255.0 }
        val voltaje = wordAB(v[0x42])?.div(1000.0)
        val maf = wordAB(v[0x10])?.div(100.0)
        val o2 = byteA(v[0x14])?.div(200.0)
        val caudal = wordAB(v[0x5E])?.let { it * 0.01 }

        // Derivado: potencia estimada desde MAF, con rendimiento ajustable (28 % por defecto).
        val potencia = maf?.times(0.84)?.times(rendimiento / 0.28)
        val sinDato = LiveSnapshot.SIN_DATO

        val metricas = listOf(
            Metric("rpm", "RPM", rpm?.let { entero(it) + " rpm" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("rpm", rpm)),
            Metric("speed", "Velocidad", velocidad?.let { entero(it) + " km/h" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("speed", velocidad)),
            Metric("load", "Carga", carga?.let { dec(it) + " %" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("load", carga)),
            Metric("coolant", "Agua", agua?.let { entero(it) + " °C" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("coolant", agua)),
            Metric("stft", "STFT B1", stft?.let { conSigno(it) } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("stft", stft)),
            Metric("ltft", "LTFT B1", ltft?.let { conSigno(it) } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("ltft", ltft)),
            Metric("tps", "TPS", tps?.let { dec(it) + " %" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("tps", tps)),
            Metric("fuel", "Nivel", nivel?.let { dec(it) + " %" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("fuel", nivel)),
            Metric("voltage", "ECU", voltaje?.let { dec(it) + " V" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("voltage", voltaje)),
            Metric("maf", "MAF", maf?.let { dec(it) + " g/s" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("maf", maf)),
            Metric("o2", "O2 B1S1", o2?.let { dec(it, 2) + " V" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("o2", o2)),
            Metric("fuelrate", "Caudal", caudal?.let { dec(it) + " L/h" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("fuelrate", caudal)),
            Metric("power", "Potencia (MAF)", potencia?.let { dec(it) + " kW" } ?: sinDato,
                MetricSource.CALC, AlertLevel.UNKNOWN),
            Metric("atf", "ATF CVT", sinDato, MetricSource.OBD, AlertLevel.UNKNOWN),
            Metric("altitud", "Altitud", altitud ?: sinDato, MetricSource.GPS, AlertLevel.UNKNOWN)
        )

        return LiveSnapshot(origen, metricas)
    }

    private fun trim(bytes: List<Int>?): Double? =
        byteA(bytes)?.let { (it - 128) * 100.0 / 128.0 }

    private fun byteA(v: List<Int>?): Int? = v?.getOrNull(0)

    private fun wordAB(v: List<Int>?): Int? = v?.let {
        if (it.size >= 2) (it[0] shl 8) or it[1] else null
    }

    /** Recorre la respuesta "41 <PID> <datos> 41 <PID> <datos>…" sin confundir 0x41 en los datos. */
    private fun parsear(raw: String): Map<Int, List<Int>> {
        val hex = raw.uppercase().filter { it.isDigit() || it in 'A'..'F' }
        val salida = mutableMapOf<Int, List<Int>>()
        var i = hex.indexOf("41")
        while (i >= 0 && i + 4 <= hex.length) {
            val pid = hex.substring(i + 2, i + 4).toIntOrNull(16)
            if (pid == null || !longitudes.containsKey(pid)) break
            val fin = i + 4 + longitudes.getValue(pid) * 2
            if (fin > hex.length) break
            val datos = mutableListOf<Int>()
            var j = i + 4
            while (j + 1 < fin) {
                hex.substring(j, j + 2).toIntOrNull(16)?.let { datos.add(it) }
                j += 2
            }
            salida[pid] = datos
            i = hex.indexOf("41", fin)
        }
        return salida
    }

    private fun entero(v: Double): String = String.format(es, "%,.0f", v)

    private fun dec(v: Double, digits: Int = 1): String =
        String.format(es, "%." + digits + "f", v)

    private fun conSigno(v: Double): String =
        (if (v >= 0) "+" else "−") + dec(kotlin.math.abs(v)) + " %"
}
