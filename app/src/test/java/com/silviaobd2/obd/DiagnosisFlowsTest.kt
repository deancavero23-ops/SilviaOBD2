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
    fun p0101TieneCausasMarcables() {
        val causas = DtcCatalog.causas("P0101")
        assertEquals(6, causas.size)
        assertTrue(causas.any { it.contains("MAF") })
        assertTrue(causas.any { it.contains("Filtro de aire") })
        assertTrue(DtcCatalog.describe("P0101").contains("MAF"))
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
    fun cilindrosUsanSoloContadoresMode06Reales() {
        val resultados = listOf(
            Mode06Result(1, 1, 42, 0, 255),
            Mode06Result(1, 2, 0, 0, 20),
            Mode06Result(1, 3, 25, 0, 20)
        )
        val lecturas = Cilindros.desdeMode06(resultados, mapOf(1 to 40, 2 to 0))

        assertEquals(4, lecturas.size)
        assertEquals(2, lecturas[0].delta)
        assertEquals(AlertLevel.WARN, lecturas[0].nivel)
        assertEquals(0, lecturas[1].fallos)
        assertEquals(AlertLevel.OK, lecturas[1].nivel)
        assertEquals(AlertLevel.CRIT, lecturas[2].nivel)
        assertEquals(AlertLevel.UNKNOWN, lecturas[3].nivel)
        assertTrue(Cilindros.formato(lecturas, "sin dato").contains("Cil 4: sin dato"))
        assertTrue(Cilindros.formato(lecturas, "sin dato").contains("+2"))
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
        assertFalse(trim.dentro)
        val trimCerca = ComparadorReferencia.comparar("stft", 6.5, 5.0, AlertLevel.OK)
        assertTrue(trimCerca.dentro)
        val critico = ComparadorReferencia.comparar("coolant", 91.0, 90.0, AlertLevel.CRIT)
        assertFalse(critico.dentro)
    }
}
