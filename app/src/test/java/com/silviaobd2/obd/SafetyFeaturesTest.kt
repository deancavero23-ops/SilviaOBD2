package com.silviaobd2.obd

import com.silviaobd2.voice.VoiceText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyFeaturesTest {

    @Test
    fun vozNoLeeEmojiNiIconos() {
        val limpio = VoiceText.limpiar("⛔ FALLO CRÍTICO: C1 42 · ATF 124 °C")
        assertFalse(limpio.contains("⛔"))
        assertFalse(limpio.contains("°"))
        assertTrue(limpio.startsWith("Atención, FALLO CRÍTICO"))
        assertTrue(limpio.contains("124 grados C"))
    }

    @Test
    fun vozConservaAcentosYNumeros() {
        assertEquals(
            "Agua 88 grados C, +6,3 %",
            VoiceText.limpiar("Agua 88 °C · +6,3 %")
        )
    }

    @Test
    fun vozQuitaIconosDeBoton() {
        assertEquals("Escanear", VoiceText.limpiar("▶ Escanear ↻"))
    }

    @Test
    fun bitacoraRegistraBorradoDeDtc() {
        val bitacora = Bitacora()
        bitacora.registrar(
            accion = "Borrar DTC",
            codigos = listOf("P0301", "P0171", "P0455"),
            resultado = "OK",
            timestamp = 1_700_000_000_000L
        )
        assertEquals(1, bitacora.todas().size)
        assertTrue(bitacora.formato().contains("Borrar DTC"))
        assertTrue(bitacora.formato().contains("P0301"))
        assertTrue(bitacora.formato().contains("OK"))
    }

    @Test
    fun bitacoraSobreviveSerializacion() {
        val original = Bitacora()
        original.registrar("Borrar DTC", listOf("P0455"), "OK", 1_700_000_000_000L)
        val restaurada = Bitacora(original.serializar())
        assertEquals(1, restaurada.todas().size)
        assertEquals(listOf("P0455"), restaurada.todas().first().codigos)
        assertEquals(original.serializar(), restaurada.serializar())
    }

    @Test
    fun bitacoraVaciaDaMensajeExplicito() {
        assertEquals("Sin registros todavía", Bitacora().formato())
    }

    @Test
    fun sinDatoNoSePresentaComoTodoCorrecto() {
        val snap = LiveSnapshot("SIMULADO", listOf(Metric("rpm", "RPM", "sin dato", MetricSource.OBD, AlertLevel.UNKNOWN)))
        assertEquals(AlertLevel.UNKNOWN, snap.nivelGeneral())
        assertTrue(snap.aviso().contains("Sin datos suficientes"))
    }

    @Test
    fun alertaCriticaGanaSobreAviso() {
        val snap = LiveSnapshot("SIMULADO", listOf(
            Metric("coolant", "Agua", "150 °C", MetricSource.OBD, AlertLevel.CRIT),
            Metric("stft", "STFT", "+25 %", MetricSource.OBD, AlertLevel.WARN)
        ))
        assertEquals(AlertLevel.CRIT, snap.nivelGeneral())
        assertTrue(snap.aviso().contains("FALLO CRÍTICO"))
    }
}
