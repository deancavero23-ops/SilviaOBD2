package com.silviaobd2.obd

import kotlin.math.abs

data class Comparacion(
    val delta: Double,
    val dentro: Boolean,
    val tolerancia: Double
)

/**
 * Valores de referencia escritos a mano desde Car Scanner u otro escáner.
 * El adaptador OBD solo atiende una conexión: Silvia no puede leer los dos a la vez.
 */
class Referencias(serializado: String = "") {

    private val valores = linkedMapOf<String, Double>()

    init {
        serializado.split(";").filter { it.isNotBlank() }.forEach { parte ->
            val par = parte.split("=", limit = 2)
            if (par.size == 2) {
                par[1].toDoubleOrNull()?.let { valores[par[0]] = it }
            }
        }
    }

    fun poner(id: String, valor: Double) {
        valores[id] = valor
    }

    fun quitar(id: String) {
        valores.remove(id)
    }

    fun valor(id: String): Double? = valores[id]

    fun limpiar() {
        valores.clear()
    }

    fun estaVacio(): Boolean = valores.isEmpty()

    fun serializar(): String = valores.map { "${it.key}=${it.value}" }.joinToString(";")
}

object ComparadorReferencia {

    /**
     * Compara el valor que ve Silvia con la referencia introducida. El nivel de
     * alerta propio de Silvia manda: si ya está en amarillo/rojo, se marca fuera
     * de parámetro aunque la diferencia con la referencia sea pequeña.
     */
    fun comparar(
        id: String,
        valor: Double,
        referencia: Double,
        nivel: AlertLevel = AlertLevel.UNKNOWN
    ): Comparacion {
        val tolerancia = when (id) {
            "stft", "ltft" -> 2.0
            "o2" -> 0.05
            "voltage" -> 0.3
            "coolant", "aceite" -> 3.0
            else -> maxOf(1.0, abs(referencia) * 0.05)
        }
        val delta = valor - referencia
        val dentro = abs(delta) <= tolerancia &&
            nivel != AlertLevel.WARN && nivel != AlertLevel.CRIT
        return Comparacion(delta, dentro, tolerancia)
    }
}
