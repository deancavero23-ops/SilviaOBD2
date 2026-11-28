package com.silviaobd2.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PidCatalogTest {

    @Test
    fun mascaraBe1fa813DecodificaRefrigeranteYRpm() {
        val pids = PidCatalog.decode("BE1FA813", 0x01)
        assertEquals(listOf(1, 3, 4, 5, 6, 7, 12, 13, 14, 15, 16, 17, 19, 21, 28, 31, 32), pids)
        assertTrue(PidCatalog.soporta(0x05, pids))
        assertTrue(PidCatalog.soporta(0x0C, pids))
        assertTrue(PidCatalog.resumen(pids).contains("05 Refrigerante"))
    }

    @Test
    fun mascaraVaciaNoInventaSensores() {
        assertTrue(PidCatalog.decode("00000000", 0x21).isEmpty())
        assertTrue(PidCatalog.decode("BE1F", 0x01).isEmpty())
    }
}
