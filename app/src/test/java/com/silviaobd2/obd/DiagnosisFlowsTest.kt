package com.silviaobd2.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosisFlowsTest {

    @Test
    fun p0171TieneCausasMarcables() {
        val causas = DtcCatalog.causas("P0171")
        assertEquals(6, causas.size)
        assertTrue(causas.any { it.contains("MAF") })
        assertTrue(causas.any { it.contains("Inyector") })
        assertTrue(DtcCatalog.causas("P0302").any { it.contains("Bujía") })
        assertTrue(DtcCatalog.causas("P9999").isNotEmpty())
    }

    @Test
    fun nombreEcuNoInventaFabricante() {
        assertEquals("ECU motor / PCM", DtcCatalog.nombreEcu("7E8"))
        assertEquals("TCM / caja (si responde OBD)", DtcCatalog.nombreEcu("7E9"))
        assertTrue(DtcCatalog.nombreEcu("18DAF110").startsWith("18DA"))
    }

    @Test
    fun historialGuardaSolucionesYCodigo() {
        val historial = HistorialSoluciones()
        historial.registrar("P0171", listOf("MAF sucio", "Fuga de vacío"), "resuelto", 1000L)
        historial.registrar("P0301", listOf("Bujía"), "pendiente", 2000L)
        val serializado = historial.serializar()
        val restaurado = HistorialSoluciones(serializado)

        assertEquals(2, restaurado.todas().size)
        assertEquals(1, restaurado.paraCodigo("P0171").size)
        assertTrue(restaurado.formato("P0171").contains("MAF sucio"))
        assertFalse(restaurado.formato("P0171").contains("Bujía"))
        assertTrue(restaurado.formato("P0171", "sin datos").contains("P0171"))
    }

    @Test
    fun referenciasSeComparanConTolerancia() {
        val referencias = Referencias("rpm=2000;stft=5.0")
        assertEquals(2000.0, referencias.valor("rpm")!!, 0.001)
        referencias.poner("coolant", 90.0)
        referencias.quitar("stft")
        assertFalse(referencias.estaVacio())
        assertTrue(referencias.serializar().contains("coolant=90.0"))

        val cerca = ComparadorReferencia.comparar("rpm", 2020.0, 2000.0, AlertLevel.OK)
        assertTrue(cerca.dentro)
        val lejos = ComparadorReferencia.comparar("rpm", 2300.0, 2000.0, AlertLevel.OK)
        assertFalse(lejos.dentro)
        val trim = ComparadorReferencia.comparar("stft", 8.0, 5.0, AlertLevel.OK)
        assertTrue(trim.dentro)
        val critico = ComparadorReferencia.comparar("coolant", 91.0, 90.0, AlertLevel.CRIT)
        assertFalse(critico.dentro)
    }
}
