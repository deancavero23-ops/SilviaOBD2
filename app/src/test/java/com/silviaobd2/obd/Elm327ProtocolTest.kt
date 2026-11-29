package com.silviaobd2.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327ProtocolTest {

    private fun protocolo(): Elm327Protocol {
        val p = Elm327Protocol(SimulatedTransport())
        p.initialize()
        return p
    }

    @Test
    fun decodificaTresDtcSimulados() {
        val dtcs = protocolo().readDtc()
        assertEquals(listOf("P0301", "P0171", "P0455"), dtcs.map { it.code })
        assertEquals("Fallo de encendido cilindro 1", dtcs[0].description)
        assertEquals("Mezcla pobre B1", dtcs[1].description)
        assertEquals("Fuga evaporativa grande (EVAP)", dtcs[2].description)
    }

    @Test
    fun leeDtcConCabeceraCanYcodigosPendientes() {
        val p = Elm327Protocol(SimulatedTransport(canFrames = true))
        p.initialize()
        val todos = p.readAllDtc()
        assertEquals(listOf("P0301", "P0171", "P0455", "P0420"), todos.map { it.code })
        assertEquals(DtcStatus.AMBOS, todos.first { it.code == "P0171" }.status)
        assertEquals(DtcStatus.CONFIRMADO, todos.first { it.code == "P0301" }.status)
        assertEquals(DtcStatus.PENDIENTE, todos.first { it.code == "P0420" }.status)
        assertEquals(listOf("P0171", "P0420"), p.readPendingDtc().map { it.code })
    }

    @Test
    fun detectaEcuQueRespondeConCabeceras() {
        val p = Elm327Protocol(SimulatedTransport(canFrames = true))
        p.initialize()
        assertEquals(listOf("7E8", "7E9"), p.readEcuHeaders())
    }

    @Test
    fun multiFrameIsoTpNoPierdeDtc() {
        val transporte = object : ObdTransport {
            override var isConnected: Boolean = true
            override fun open() = Unit
            override fun close() = Unit
            override fun send(command: String): String = when (command) {
                "ATH1", "ATH0" -> "OK\r>"
                "03" -> "7E8 10 14 43 03 01 01 71 04 55\r\n" +
                    "7E8 21 01 71 00 00 00 00\r>"
                "07" -> "NO DATA\r>"
                else -> "NO DATA\r>"
            }
        }
        val p = Elm327Protocol(transporte)
        assertEquals(listOf("P0301", "P0171", "P0455"), p.readAllDtc().map { it.code })
    }

    @Test
    fun decodificaFreezeFrame() {
        val f = protocolo().readFreezeFrame()!!
        assertEquals(2140, f.rpm)
        assertEquals(64, f.speedKph)
        assertEquals(88, f.coolantC)
        assertEquals(38, f.loadPct)
        assertEquals(21, f.tpsPct)
        assertEquals(45, f.fuelPct)
        assertEquals(14.1, f.voltage!!, 0.001)
    }

    @Test
    fun decodificaContadoresMode06() {
        val resultados = protocolo().readMode06()
        val cilindro1 = resultados.first { it.mid == 1 && it.tid == 1 }
        val cilindro4 = resultados.first { it.mid == 1 && it.tid == 4 }
        val catalizador = resultados.first { it.mid == 4 && it.tid == 1 }
        assertEquals(200, catalizador.value)
        assertEquals(6, resultados.size)
        assertEquals(42, cilindro1.value)
        assertEquals(0, cilindro1.min)
        assertEquals(255, cilindro1.max)
        assertEquals(30, cilindro4.value)
        assertEquals(0, resultados.first { it.mid == 2 && it.tid == 1 }.value)
    }

    @Test
    fun modo06ExtremoMarcaFueraDeRango() {
        val p = Elm327Protocol(SimulatedTransport(extremo = true))
        p.initialize()
        val resultados = p.readMode06()
        assertEquals(8, resultados.size)
        val primero = resultados.first()
        assertEquals(255, primero.value)
        assertEquals(100, primero.max)
        assertTrue(primero.value > primero.max)
    }

    @Test
    fun borrarDtcSimuladoDevuelveConfirmacion() {
        assertTrue(protocolo().clearDtc())
    }

    @Test
    fun fullScanCierraTransporte() {
        val transporte = SimulatedTransport()
        val informe = Elm327Protocol(transporte).fullScan()
        assertEquals(3, informe.dtcs.size)
        assertEquals("3N1AB6AP0BL123456", informe.vin)
        assertEquals("BE1FA813", informe.pids)
        assertTrue(informe.pidInfo!!.refrigeranteSoportado)
        assertTrue(informe.pidInfo!!.detalle.contains("05 Refrigerante"))
        assertTrue(informe.readiness!!.contains("MIL OFF"))
        assertFalse(transporte.isConnected)
    }

    @Test
    fun readPidInfoDescubreRangosSinInventarLosQueNoResponden() {
        val info = protocolo().readPidInfo()!!
        assertEquals("BE1FA813", info.mascara01)
        assertTrue(info.soportados.contains(0x05))
        assertTrue(info.soportados.contains(0x0C))
        assertFalse(info.soportados.contains(0x2F))
        assertFalse(info.soportados.any { it >= 0x21 })
    }

    @Test
    fun garagesIncluyenModeloConIntervalos() {
        assertTrue(Garages.lista.any { it.nombre.contains("Sentra") })
        assertTrue(Garages.lista.all { it.aceiteKm > 0 && it.atfKm > 0 && it.atfMeses > 0 })
    }

    @Test
    fun perfilSentraQuedaProvisional() {
        val perfil = Profiles.SENTRA_2011
        assertFalse(perfil.motorConfirmado)
        assertTrue(perfil.motor.contains("MR20DE"))
        assertTrue(perfil.nota.contains("16 válvulas"))
    }
}
