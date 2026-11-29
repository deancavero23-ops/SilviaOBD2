package com.silviaobd2.obd

/**
 * Datos reales disponibles por cilindro. OBD2 estándar solo expone contadores
 * de fallo de encendido (Mode 06, MID 01, TID 01-04). No expone mezcla por
 * cilindro: STFT/LTFT son por banco, no por inyector.
 */
data class CilindroLectura(
    val cilindro: Int,
    val fallos: Int,
    val delta: Int,
    val nivel: AlertLevel
)

object Cilindros {

    /** -1 significa «sin dato en esta ECU» y nunca se resume como cero fallos. */
    fun desdeMode06(
        resultados: List<Mode06Result>,
        anteriores: Map<Int, Int> = emptyMap()
    ): List<CilindroLectura> = (1..4).map { cilindro ->
        val resultado = resultados.firstOrNull { it.mid == 1 && it.tid == cilindro }
        if (resultado == null) {
            CilindroLectura(cilindro, -1, 0, AlertLevel.UNKNOWN)
        } else {
            val antes = anteriores[cilindro]
            val delta = if (antes == null) 0 else (resultado.value - antes).coerceAtLeast(0)
            val nivel = when {
                resultado.max > 0 && resultado.value > resultado.max -> AlertLevel.CRIT
                resultado.value > 0 || delta > 0 -> AlertLevel.WARN
                else -> AlertLevel.OK
            }
            CilindroLectura(cilindro, resultado.value, delta, nivel)
        }
    }

    fun formato(lecturas: List<CilindroLectura>, sinDato: String): String =
        lecturas.joinToString("\n") { lectura ->
            if (lectura.fallos < 0) {
                "Cil ${lectura.cilindro}: $sinDato"
            } else {
                val estado = when (lectura.nivel) {
                    AlertLevel.CRIT -> "crítico"
                    AlertLevel.WARN -> "revisar"
                    AlertLevel.OK -> "correcto"
                    AlertLevel.UNKNOWN -> sinDato
                }
                val subida = if (lectura.delta > 0) " (+${lectura.delta} desde la lectura anterior)" else ""
                "Cil ${lectura.cilindro}: ${lectura.fallos} fallos · $estado$subida"
            }
        }
}
