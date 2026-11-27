package com.silviaobd2.voice

/**
 * Limpieza determinista del texto antes de pasarlo a la voz Lia.
 * Los emoji y los iconos de botón NUNCA se leen en voz alta.
 */
object VoiceText {

    private val reemplazos = listOf(
        "⛔" to "Atención, ",
        "⚠" to "Precaución, ",
        "✔" to "Confirmado, ",
        "↻" to "",
        "▶" to "",
        "⏸" to "",
        "⏱" to "",
        "·" to ", ",
        "°" to " grados ",
        "−" to " menos "
    )

    fun limpiar(texto: String): String {
        var s = texto
        reemplazos.forEach { (icono, palabra) -> s = s.replace(icono, palabra) }

        val permitidos = ".,;:!?+-%/"
        val sb = StringBuilder()
        for (c in s) {
            when {
                c.isLetterOrDigit() || c.isWhitespace() || c in permitidos -> sb.append(c)
                else -> Unit // emoji, pictogramas y símbolos raros se descartan
            }
        }
        val sinEspacioAntesDePuntuacion =
            sb.toString().replace(Regex("\\s+([,.;:!?])")) { it.groupValues[1] }
        return sinEspacioAntesDePuntuacion.replace(Regex("\\s+"), " ").trim()
    }
}
