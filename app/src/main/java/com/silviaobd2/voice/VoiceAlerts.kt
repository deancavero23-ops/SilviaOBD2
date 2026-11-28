package com.silviaobd2.voice

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import com.silviaobd2.obd.AlertLevel
import java.util.Locale

/** Voz femenina del idioma elegido en la app (Lia en italiano) + vibración. Sin leer emoji. */
class VoiceAlerts(
    private val context: Context,
    private val idioma: String = "es"
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var listo = false
    private var ultimoUtterance = 0L

    override fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) return

        val codigo = when (idioma) {
            "en" -> "en"
            "it" -> "it"
            else -> "es"
        }
        val locale = Locale(codigo)
        val voces = engine.voices.orEmpty()
        val candidatas = voces.filter {
            it.locale.language.equals(codigo, ignoreCase = true)
        }
        val femenina = candidatas.firstOrNull { esFemenina(it.name) }
        val elegida = femenina ?: candidatas.firstOrNull()
        if (elegida != null) {
            engine.voice = elegida
        } else {
            engine.language = locale
        }
        listo = true
    }

    private fun esFemenina(nombre: String): Boolean {
        val n = nombre.lowercase(Locale.ROOT)
        return listOf(
            "lia", "female", "femenina", "donna", "mujer", "woman",
            "samantha", "zira", "karen", "serena", "victoria"
        ).any { n.contains(it) }
    }

    fun anunciar(texto: String, nivel: AlertLevel) {
        vibrar(nivel)
        if (!listo) return
        val limpio = VoiceText.limpiar(texto)
        if (limpio.isBlank()) return
        ultimoUtterance++
        tts?.speak(
            limpio,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "silvia_alerta_$ultimoUtterance"
        )
    }

    private fun vibrar(nivel: AlertLevel) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            ?: return
        if (!vibrator.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val efecto = when (nivel) {
                AlertLevel.CRIT -> VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 180), -1)
                AlertLevel.WARN -> VibrationEffect.createWaveform(longArrayOf(0, 90, 80, 90), -1)
                else -> null
            }
            if (efecto != null) vibrator.vibrate(efecto)
        } else {
            @Suppress("DEPRECATION")
            val patron = when (nivel) {
                AlertLevel.CRIT -> longArrayOf(0, 180, 100, 180)
                AlertLevel.WARN -> longArrayOf(0, 90, 80, 90)
                else -> null
            }
            if (patron != null) vibrator.vibrate(patron, -1)
        }
    }

    fun cerrar() {
        tts?.shutdown()
        tts = null
        listo = false
    }
}
