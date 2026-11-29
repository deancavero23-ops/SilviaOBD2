package com.silviaobd2.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Mode01ReaderTest {

    private class TransporteSinDatos : ObdTransport {
        override var isConnected: Boolean = false
        override fun open() { isConnected = true }
        override fun send(command: String): String = "NO DATA\r>"
        override fun close() { isConnected = false }
    }

    private fun valor(snap: LiveSnapshot, id: String): String =
        snap.metrics.first { it.id == id }.value

    @Test
    fun mode01DecodificaPidsSimulados() {
        val snap = Mode01Reader(SimulatedTransport()).readLive()
        assertEquals("2.140 rpm", valor(snap, "rpm"))
        assertEquals("64 km/h", valor(snap, "speed"))
        assertEquals("88 °C", valor(snap, "coolant"))
        assertEquals("+6,3 %", valor(snap, "stft"))
        assertEquals("+15,6 %", valor(snap, "ltft"))
        assertEquals("4,8 g/s", valor(snap, "maf"))
        assertEquals("14,1 V", valor(snap, "voltage"))
        assertEquals("0,21 V", valor(snap, "o2"))
    }

    @Test
    fun mode01EtiquetaOrigenObdCalcGps() {
        val snap = Mode01Reader(SimulatedTransport()).readLive()
        assertTrue(snap.metrics.any { it.source == MetricSource.OBD })
        assertTrue(snap.metrics.any { it.source == MetricSource.CALC })
        assertTrue(snap.metrics.any { it.source == MetricSource.GPS })
        assertEquals("4,0 kW", valor(snap, "power"))
    }

    @Test
    fun mode01ConsultaCadaPidPorSeparado() {
        val transporte = object : ObdTransport {
            override var isConnected: Boolean = false
            val comandos = mutableListOf<String>()
            private val simulado = SimulatedTransport()

            override fun open() {
                isConnected = true
                simulado.open()
            }

            override fun send(command: String): String {
                comandos.add(command)
                return simulado.send(command)
            }

            override fun close() {
                isConnected = false
                simulado.close()
            }
        }
        val snap = Mode01Reader(transporte).readLive()
        assertTrue(transporte.comandos.size > 10)
        assertTrue(transporte.comandos.all { it.length == 4 })
        assertTrue(transporte.comandos.contains("010C"))
        assertTrue(transporte.comandos.contains("015C"))
        assertTrue(transporte.comandos.contains("0131"))
        assertTrue(transporte.comandos.contains("01A6"))
        assertEquals("86 °C", valor(snap, "aceite"))
        assertEquals("1.000 km", valor(snap, "distanciaBorrado"))
        assertEquals("71996,0 km", valor(snap, "odometro"))
    }

    @Test
    fun mode01SinRespuestaMarcaSinDato() {
        val snap = Mode01Reader(TransporteSinDatos()).readLive()
        assertEquals(LiveSnapshot.SIN_DATO, valor(snap, "rpm"))
        assertTrue(snap.metrics.all { it.level == AlertLevel.UNKNOWN })
        assertTrue(snap.resumen().contains(LiveSnapshot.SIN_DATO))
    }

    @Test
    fun umbralesClasificanVerdeAmarilloRojoGris() {
        assertEquals(AlertLevel.CRIT, Umbrales.nivel("rpm", 6950.0))
        assertEquals(AlertLevel.WARN, Umbrales.nivel("rpm", 5000.0))
        assertEquals(AlertLevel.OK, Umbrales.nivel("rpm", 2140.0))
        assertEquals(AlertLevel.CRIT, Umbrales.nivel("voltage", 11.2))
        assertEquals(AlertLevel.WARN, Umbrales.nivel("ltft", 15.6))
        assertEquals(AlertLevel.UNKNOWN, Umbrales.nivel("atf", null))
    }

    @Test
    fun avisoPriorizaCriticoSobrePrevencion() {
        val snap = LiveSnapshot("SIMULADO", listOf(
            Metric("rpm", "RPM", "6.950 rpm", MetricSource.OBD, AlertLevel.CRIT),
            Metric("ltft", "LTFT B1", "+15,6 %", MetricSource.OBD, AlertLevel.WARN)
        ))
        assertTrue(snap.aviso().startsWith("⛔ FALLO CRÍTICO"))
        assertEquals(AlertLevel.CRIT, snap.nivelGeneral())
        assertEquals(2, snap.alertas.size)
    }

    @Test
    fun resumenDeclaraAtfSinDatoEnEstaEcu() {
        val snap = Mode01Reader(SimulatedTransport()).readLive()
        assertTrue(snap.resumen().contains("ATF sin dato en esta ECU"))
    }

    @Test
    fun demoExtremaDisparaCriticosYOtrosPid() {
        val snap = Mode01Reader(SimulatedTransport(extremo = true)).readLive()
        assertEquals(AlertLevel.CRIT, snap.metrics.first { it.id == "coolant" }.level)
        assertEquals(AlertLevel.CRIT, snap.metrics.first { it.id == "voltage" }.level)
        assertEquals(AlertLevel.CRIT, snap.metrics.first { it.id == "rpm" }.level)
        assertEquals(AlertLevel.CRIT, snap.nivelGeneral())
        val ids = snap.metrics.map { it.id }.toString()
        assertTrue("Falta pid_3C en $ids", snap.metrics.any { it.id == "pid_3C" })
        assertTrue("Falta pid_44 en $ids", snap.metrics.any { it.id == "pid_44" })
        assertTrue("Falta pid_45 en $ids", snap.metrics.any { it.id == "pid_45" })
        assertTrue("Falta pid_46 en $ids", snap.metrics.any { it.id == "pid_46" })
    }

    @Test
    fun conScanSePidenSoloPidsDeclarados() {
        val transporte = object : ObdTransport {
            override var isConnected: Boolean = false
            val comandos = mutableListOf<String>()
            private val simulado = SimulatedTransport()

            override fun open() {
                isConnected = true
                simulado.open()
            }

            override fun send(command: String): String {
                comandos.add(command)
                return simulado.send(command)
            }

            override fun close() {
                isConnected = false
                simulado.close()
            }
        }
        val pidInfo = PidInfo(
            mascara01 = "BE1FA813",
            soportados = listOf(0x04, 0x05, 0x0D, 0x0F, 0x11, 0x42),
            detalle = "04,05,0D,0F,11,42",
            refrigeranteSoportado = true
        )
        val snap = Mode01Reader(transporte, pidInfo = pidInfo).readLive()
        assertEquals(listOf("0104", "0105", "010D", "010F", "0111", "0142"), transporte.comandos)
        assertEquals("30 °C", valor(snap, "pid_0F"))
    }
}
