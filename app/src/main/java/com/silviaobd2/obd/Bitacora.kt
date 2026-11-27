package com.silviaobd2.obd

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BitacoraEntry(
    val timestamp: Long,
    val accion: String,
    val codigos: List<String>,
    val resultado: String
)

/** Bitácora local de operaciones sensibles, especialmente borrado de DTC. */
class Bitacora(serializado: String = "") {

    private val entradas = mutableListOf<BitacoraEntry>()

    init {
        serializado.lines().filter { it.isNotBlank() }.forEach { linea ->
            val partes = linea.split("|", limit = 4)
            if (partes.size == 4) {
                entradas.add(
                    BitacoraEntry(
                        timestamp = partes[0].toLongOrNull() ?: 0L,
                        accion = partes[1],
                        codigos = if (partes[2].isBlank()) emptyList() else partes[2].split(","),
                        resultado = partes[3]
                    )
                )
            }
        }
    }

    fun registrar(
        accion: String,
        codigos: List<String> = emptyList(),
        resultado: String = "OK",
        timestamp: Long = System.currentTimeMillis()
    ): BitacoraEntry {
        val entrada = BitacoraEntry(timestamp, accion, codigos, resultado)
        entradas.add(entrada)
        return entrada
    }

    fun todas(): List<BitacoraEntry> = entradas.toList()

    fun serializar(): String = entradas.joinToString("\n") {
        "${it.timestamp}|${it.accion}|${it.codigos.joinToString(",")}|${it.resultado}"
    }

    fun formato(): String {
        if (entradas.isEmpty()) return "Sin registros todavía"
        val fecha = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        return entradas.asReversed().joinToString("\n") {
            val cuando = fecha.format(Date(it.timestamp))
            val codes = if (it.codigos.isEmpty()) "—" else it.codigos.joinToString(", ")
            "$cuando · ${it.accion} · $codes → ${it.resultado}"
        }
    }
}
