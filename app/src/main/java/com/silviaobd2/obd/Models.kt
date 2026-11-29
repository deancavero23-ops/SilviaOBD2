package com.silviaobd2.obd

object DtcStatus {
    const val CONFIRMADO = "CONFIRMADO"
    const val PENDIENTE = "PENDIENTE"
    const val AMBOS = "CONFIRMADO + PENDIENTE"
}

data class Dtc(
    val code: String,
    val description: String,
    val status: String = DtcStatus.CONFIRMADO,
    /** Dirección CAN que respondió, cuando el adaptador expone cabeceras (7E8, 7E9…). */
    val ecu: String = ""
)

data class FreezeFrame(
    val rpm: Int?,
    val speedKph: Int?,
    val coolantC: Int?,
    val loadPct: Int?,
    val tpsPct: Int?,
    val fuelPct: Int?,
    val voltage: Double?
)

/** Resultado de monitor Mode 06: valor medido y límites que reporta la ECU. */
data class Mode06Result(
    val mid: Int,
    val tid: Int,
    val value: Int,
    val min: Int = 0,
    val max: Int = 0
)

/** Capacidades reales declaradas por la ECU en Mode 01 PID 00/20/40/60. */
data class PidInfo(
    val mascara01: String,
    val soportados: List<Int>,
    val detalle: String,
    val refrigeranteSoportado: Boolean
)

data class DiagnosticReport(
    val dtcs: List<Dtc>,
    val freezeFrame: FreezeFrame?,
    val mode06: List<Mode06Result>,
    val vin: String? = null,
    val pids: String? = null,
    val readiness: String? = null,
    val pidInfo: PidInfo? = null,
    /** ECU que respondieron en OBD al leer DTC con cabeceras visibles. */
    val ecus: List<String> = emptyList()
)

data class VehicleProfile(
    val nombre: String,
    val marca: String,
    val anio: Int,
    val motor: String,
    val caja: String,
    val motorConfirmado: Boolean,
    val nota: String
)

object Profiles {
    val SENTRA_2011 = VehicleProfile(
        nombre = "Nissan Sentra 2011 2.0 CVT",
        marca = "Nissan",
        anio = 2011,
        motor = "MR20DE (provisional · 2.0 16V)",
        caja = "JATCO JF011E / RE0F10A",
        motorConfirmado = false,
        nota = "El usuario confirmó 2.0 de 16 válvulas. El código exacto se coteja con VIN/ECU al conectar el ELM327 Bluetooth."
    )
}

/** Perfil de referencia elegido por el usuario. Los intervalos son orientativos y editables. */
data class GarageProfile(
    val nombre: String,
    val motor: String,
    val caja: String,
    val aceiteKm: Int,
    val atfKm: Int,
    val atfMeses: Int,
    val nota: String
)

object Garages {
    val lista = listOf(
        GarageProfile(
            "Nissan Sentra 2011 · MR20DE",
            "MR20DE provisional · 2.0 16V",
            "JATCO JF011E / RE0F10A",
            10000, 60000, 60,
            "Referencia provisional. Coteja VIN y código de motor antes de usar los intervalos."
        ),
        GarageProfile(
            "Gasolina genérico",
            "Gasolina · perfil manual",
            "Por definir",
            10000, 60000, 60,
            "Valores genéricos. Ajusta kilómetros y fechas según tu coche."
        ),
        GarageProfile(
            "Otro · entrada manual",
            "Introduce tus datos",
            "Introduce tus datos",
            10000, 60000, 60,
            "Perfil manual: guarda kilómetros y fechas desde Configuración."
        )
    )
}

object DtcCatalog {
    private val descripciones = mapOf(
        "P0300" to "Fallo de encendido aleatorio / múltiple",
        "P0301" to "Fallo de encendido cilindro 1",
        "P0302" to "Fallo de encendido cilindro 2",
        "P0303" to "Fallo de encendido cilindro 3",
        "P0304" to "Fallo de encendido cilindro 4",
        "P0101" to "Flujo de masa de aire (MAF) fuera de rango",
        "P0171" to "Mezcla pobre B1",
        "P0172" to "Mezcla rica B1",
        "P0420" to "Eficiencia del catalizador B1 por debajo del umbral",
        "P0455" to "Fuga evaporativa grande (EVAP)"
    )

    fun describe(code: String): String =
        descripciones[code] ?: "Descripción no disponible en base local"

    /** Causas orientativas que se pueden marcar una a una en el modo técnico. */
    fun causas(code: String): List<String> = when {
        code == "P0101" -> listOf(
            "Sensor MAF sucio o con la rejilla obstruida",
            "MAF desconectado o con el conector suelto",
            "Filtro de aire obstruido o mal colocado",
            "Fuga de vacío o toma de aire sin sellar después del MAF",
            "Arnés del MAF con humedad, óxido o masa defectuosa",
            "Admisión modificada o sensor MAF no compatible con el motor"
        )
        code == "P0171" || code == "P0172" -> listOf(
            "Fuga de vacío / manguera suelta",
            "MAF sucio o mal conectado",
            "Presión de combustible baja (bomba o filtro)",
            "Inyector obstruido o con pulso irregular",
            "Sensor O2 B1S1 con lectura lenta",
            "Fuga de escape antes del sensor O2"
        )
        code.startsWith("P030") -> listOf(
            "Bujía desgastada o con holgura incorrecta",
            "Bobina / cable de encendido del cilindro",
            "Inyector obstruido o con resistencia fuera de rango",
            "Compresión baja en ese cilindro",
            "Fuga de vacío o admisión sucia"
        )
        code == "P0420" -> listOf(
            "Catalizador con eficiencia baja",
            "Sensor O2 B1S2 envejecido",
            "Fuga de escape antes del catalizador",
            "Consumo de aceite o mezcla rica prolongada"
        )
        code == "P0455" -> listOf(
            "Tapa del depósito mal cerrada",
            "Manguera EVAP desconectada o rota",
            "Válvula de purga atascada",
            "Cánister saturado"
        )
        else -> listOf(
            "Conector o masa del componente implicado",
            "Sensor asociado fuera de rango",
            "Arnés con resistencia o humedad",
            "Causa no catalogada: revisar DTC y freeze frame"
        )
    }

    /** Nombre orientativo de una dirección CAN OBD; nunca afirma fabricante sin cabecera real. */
    fun nombreEcu(direccion: String): String = when (direccion.uppercase()) {
        "7E8" -> "ECU motor / PCM"
        "7E9" -> "TCM / caja (si responde OBD)"
        "7EA", "7EB", "7EC", "7ED", "7EF" -> "ECU adicional $direccion"
        else -> direccion
    }
}

class ObdException(message: String) : Exception(message)
