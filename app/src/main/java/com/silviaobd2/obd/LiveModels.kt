package com.silviaobd2.obd

import kotlin.math.abs

/** Origen declarado de cada lectura, tal como exige la spec: OBD / CALC / GPS. */
enum class MetricSource { OBD, CALC, GPS }

enum class AlertLevel { UNKNOWN, OK, WARN, CRIT }

data class Metric(
    val id: String,
    val label: String,
    val value: String,
    val source: MetricSource,
    val level: AlertLevel = AlertLevel.UNKNOWN
)

data class LiveSnapshot(
    val origin: String,
    val metrics: List<Metric>
) {
    val alertas: List<Metric>
        get() = metrics.filter { it.level == AlertLevel.WARN || it.level == AlertLevel.CRIT }

    fun nivelGeneral(): AlertLevel = when {
        metrics.any { it.level == AlertLevel.CRIT } -> AlertLevel.CRIT
        metrics.any { it.level == AlertLevel.WARN } -> AlertLevel.WARN
        metrics.any { it.level == AlertLevel.UNKNOWN } -> AlertLevel.UNKNOWN
        else -> AlertLevel.OK
    }

    private fun valor(id: String): String =
        metrics.firstOrNull { it.id == id }?.value ?: SIN_DATO

    fun resumen(): String =
        "RPM ${valor("rpm")} · carga ${valor("load")}\n" +
            "MAF ${valor("maf")} · STFT ${valor("stft")} / LTFT ${valor("ltft")}\n" +
            "Agua ${valor("coolant")} · TPS ${valor("tps")} · ${valor("voltage")}\n" +
            "ATF ${valor("atf")} · ${valor("altitud")}"

    fun aviso(): String {
        val crit = metrics.filter { it.level == AlertLevel.CRIT }
        val warn = metrics.filter { it.level == AlertLevel.WARN }
        return when {
            crit.isNotEmpty() -> "⛔ FALLO CRÍTICO: " +
                crit.joinToString(", ") { "${it.label} ${it.value}" }
            warn.isNotEmpty() -> "⚠ POSIBLE FALLA: " +
                warn.joinToString(", ") { "${it.label} ${it.value}" }
            metrics.any { it.level == AlertLevel.UNKNOWN } ->
                "Sin datos suficientes para evaluar todos los parámetros"
            else -> "✔ Todos los parámetros dentro de rango"
        }
    }

    companion object {
        const val SIN_DATO = "sin dato en esta ECU"
    }
}

/** Umbrales configurables por id de métrica. Verde / amarillo / rojo / gris. */
data class UmbralConfig(
    var rpmWarn: Double = 4500.0,
    var rpmCrit: Double = 6000.0,
    var coolantWarn: Double = 100.0,
    var coolantCrit: Double = 110.0,
    var voltWarn: Double = 12.5,
    var voltCrit: Double = 11.5,
    var trimWarn: Double = 10.0,
    var trimCrit: Double = 20.0,
    var rendimiento: Double = 0.28
)

object Umbrales {

    private var config = UmbralConfig()

    fun configurar(nueva: UmbralConfig) {
        config = nueva.copy()
    }

    fun actual(): UmbralConfig = config.copy()

    fun nivel(id: String, v: Double?): AlertLevel = when {
        v == null -> AlertLevel.UNKNOWN
        id == "rpm" -> when {
            v > config.rpmCrit -> AlertLevel.CRIT
            v > config.rpmWarn -> AlertLevel.WARN
            else -> AlertLevel.OK
        }
        id == "coolant" -> when {
            v > config.coolantCrit -> AlertLevel.CRIT
            v > config.coolantWarn -> AlertLevel.WARN
            else -> AlertLevel.OK
        }
        id == "voltage" -> when {
            v < config.voltCrit -> AlertLevel.CRIT
            v < config.voltWarn -> AlertLevel.WARN
            else -> AlertLevel.OK
        }
        id == "stft" || id == "ltft" -> when {
            abs(v) > config.trimCrit -> AlertLevel.CRIT
            abs(v) > config.trimWarn -> AlertLevel.WARN
            else -> AlertLevel.OK
        }
        id == "maf" -> when {
            v < 0.5 -> AlertLevel.CRIT
            v < 2.0 || v > 60 -> AlertLevel.WARN
            else -> AlertLevel.OK
        }
        id == "load" -> when {
            v > 95 -> AlertLevel.CRIT
            v > 80 -> AlertLevel.WARN
            else -> AlertLevel.OK
        }
        id == "tps" -> if (v > 90) AlertLevel.WARN else AlertLevel.OK
        id == "o2" -> if (v in 0.1..0.9) AlertLevel.OK else AlertLevel.WARN
        id == "aceite" -> when {
            v > 120 -> AlertLevel.CRIT
            v > 105 -> AlertLevel.WARN
            else -> AlertLevel.OK
        }
        id == "intake" -> if (v > 60) AlertLevel.WARN else AlertLevel.OK
        id == "cattemp" -> if (v > 900) AlertLevel.WARN else AlertLevel.OK
        id == "fuelpressure" -> if (v < 200) AlertLevel.WARN else AlertLevel.OK
        id == "map" -> if (v < 20 || v > 250) AlertLevel.WARN else AlertLevel.OK
        else -> AlertLevel.OK
    }
}
