package com.silviaobd2.obd

import java.util.Locale

/**
 * Mode 01 en vivo. Consulta cada PID por separado (compatible con BLE y clones)
 * y etiqueta cada valor con su origen real: OBD, CALC o GPS.
 */
class Mode01Reader(
    private val transport: ObdTransport,
    private val origen: String = "SIMULADO",
    private val altitud: String? = null,
    private val rendimiento: Double = 0.28,
    pidInfo: PidInfo? = null
) {

    private companion object {
        /** PID que ya tienen una métrica propia y no se duplican en la lista extendida. */
        val BASE = setOf(
            0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x11, 0x2F,
            0x42, 0x10, 0x14, 0x5E, 0x5C, 0x31, 0xA6
        )
    }

    private val longitudes = PidCatalog.definiciones.mapValues { it.value.bytes }

    /** Con scan previo se consultan los PID declarados por la ECU; sin él, el conjunto básico. */
    private val pidOrder: List<Int> = pidInfo?.soportados
        ?.filter { it in longitudes }
        ?.sorted()
        ?.takeIf { it.isNotEmpty() }
        ?: longitudes.keys.filter { it in BASE }.sorted()

    private val es = Locale("es", "ES")

    fun readLive(): LiveSnapshot {
        if (!transport.isConnected) transport.open()

        // Consulta PID por PID. Muchos ELM327 BLE/clones ignoran las peticiones
        // múltiples y solo responden cuando se pide un PID cada vez, como Car Scanner.
        val v = mutableMapOf<Int, List<Int>>()
        for (pid in pidOrder) {
            val comando = "01" + "%02X".format(pid).uppercase(Locale.ROOT)
            // Se pide un PID por orden, pero si un clon responde con un paquete
            // completo se aprovechan todos los valores devueltos.
            parsear(transport.send(comando)).forEach { (pidRecibido, bytes) ->
                v[pidRecibido] = bytes
            }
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
        val aceite = byteA(v[0x5C])?.minus(40.0)
        val desdeBorrado = wordAB(v[0x31])?.toDouble()
        val odometro = dword(v[0xA6])?.div(10.0)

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
            Metric("aceite", "Aceite motor", aceite?.let { entero(it) + " °C" } ?: sinDato,
                MetricSource.OBD, Umbrales.nivel("aceite", aceite)),
            Metric("distanciaBorrado", "Distancia desde borrado DTC",
                desdeBorrado?.let { entero(it) + " km" } ?: sinDato,
                MetricSource.OBD, AlertLevel.UNKNOWN),
            Metric("odometro", "Odómetro OBD", odometro?.let { dec(it) + " km" } ?: sinDato,
                MetricSource.OBD, AlertLevel.UNKNOWN),
            Metric("power", "Potencia (MAF)", potencia?.let { dec(it) + " kW" } ?: sinDato,
                MetricSource.CALC, AlertLevel.UNKNOWN),
            Metric("atf", "ATF CVT", sinDato, MetricSource.OBD, AlertLevel.UNKNOWN),
            Metric("altitud", "Altitud", altitud ?: sinDato, MetricSource.GPS, AlertLevel.UNKNOWN)
        )

        // Sensores adicionales declarados por la ECU, con la misma escala que usa Car Scanner
        // para los PID estándar. Si el PID no responde, se marca como sin dato.
        val metricasCompletas = metricas.toMutableList()
        // Las respuestas pueden traer PID adicionales aunque no estuvieran en la
        // lista consultada (clones que contestan con un paquete completo). Se
        // muestran todos los que llegaron con datos, sin duplicar los básicos.
        for (pid in v.keys.sorted()) {
            if (pid in BASE) continue
            val valor = PidCatalog.valor(pid, v[pid]) ?: continue
            metricasCompletas.add(
                Metric(
                    "pid_%02X".format(Locale.ROOT, pid),
                    PidCatalog.describe(pid),
                    valor.texto,
                    MetricSource.OBD,
                    Umbrales.nivel(valor.nivelId, valor.numero)
                )
            )
        }

        return LiveSnapshot(origen, metricasCompletas)
    }

    private fun trim(bytes: List<Int>?): Double? =
        byteA(bytes)?.let { (it - 128) * 100.0 / 128.0 }

    private fun byteA(v: List<Int>?): Int? = v?.getOrNull(0)

    private fun wordAB(v: List<Int>?): Int? = v?.let {
        if (it.size >= 2) (it[0] shl 8) or it[1] else null
    }

    private fun dword(v: List<Int>?): Long? = v?.let {
        if (it.size >= 4) {
            ((it[0].toLong() and 0xFF) shl 24) or
                ((it[1].toLong() and 0xFF) shl 16) or
                ((it[2].toLong() and 0xFF) shl 8) or
                (it[3].toLong() and 0xFF)
        } else null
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
        // Respuesta de un solo PID: "41 05 80" se transforma en la forma anterior.
        if (salida.isEmpty() && hex.startsWith("41") && hex.length >= 6) {
            val pid = hex.substring(2, 4).toIntOrNull(16)
            val bytes = longitudes[pid]?.let { n ->
                (0 until n).mapNotNull { hex.substring(4 + it * 2, 6 + it * 2).toIntOrNull(16) }
            }
            if (pid != null && bytes != null && bytes.size == longitudes[pid]) salida[pid] = bytes
        }
        return salida
    }

    private fun entero(v: Double): String = String.format(es, "%,.0f", v)

    private fun dec(v: Double, digits: Int = 1): String =
        String.format(es, "%." + digits + "f", v)

    private fun conSigno(v: Double): String =
        (if (v >= 0) "+" else "−") + dec(kotlin.math.abs(v)) + " %"
}
