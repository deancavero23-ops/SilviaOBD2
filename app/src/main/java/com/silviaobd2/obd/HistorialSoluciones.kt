package com.silviaobd2.obd

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SolucionEntry(
    val timestamp: Long,
    val codigo: String,
    val causas: List<String>,
    val resultado: String
)

/**
 * Historial local de causas confirmadas en el modo técnico.
 * No envía nada fuera del teléfono y nunca modifica la ECU.
 */
class HistorialSoluciones(serializado: String = "") {

    private val entradas = mutableListOf<SolucionEntry>()

    init {
        serializado.lines().filter { it.isNotBlank() }.forEach { linea ->
            val partes = linea.split("|", limit = 4)
            if (partes.size == 4) {
                entradas.add(
                    SolucionEntry(
                        timestamp = partes[0].toLongOrNull() ?: 0L,
                        codigo = partes[1],
                        causas = partes[2].split("~").filter { it.isNotBlank() },
                        resultado = partes[3]
                    )
                )
            }
        }
    }

    fun registrar(
        codigo: String,
        causas: List<String>,
        resultado: String,
        timestamp: Long = System.currentTimeMillis()
    ): SolucionEntry {
        val entrada = SolucionEntry(timestamp, codigo, causas.filter { it.isNotBlank() }, resultado)
        entradas.add(entrada)
        return entrada
    }

    fun todas(): List<SolucionEntry> = entradas.toList()

    fun paraCodigo(codigo: String): List<SolucionEntry> =
        entradas.filter { it.codigo.equals(codigo, ignoreCase = true) }

    fun serializar(): String = entradas.joinToString("\n") {
        "${it.timestamp}|${it.codigo}|${it.causas.joinToString("~")}|${it.resultado}"
    }

    fun formato(codigo: String? = null, sinRegistros: String = "Sin soluciones registradas"): String {
        val lista = if (codigo == null) entradas.toList() else paraCodigo(codigo)
        if (lista.isEmpty()) return sinRegistros
        val fecha = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        return lista.asReversed().joinToString("\n") {
            val cuando = fecha.format(Date(it.timestamp))
            val causas = it.causas.joinToString(" + ").ifBlank { "—" }
            "$cuando · ${it.codigo} · $causas → ${it.resultado}"
        }
    }
}
