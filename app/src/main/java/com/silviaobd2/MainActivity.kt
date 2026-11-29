package com.silviaobd2

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.EditText
import android.widget.ArrayAdapter
import android.widget.HorizontalScrollView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.silviaobd2.obd.AlertLevel
import com.silviaobd2.obd.Bitacora
import com.silviaobd2.obd.BleElm327Transport
import com.silviaobd2.obd.CilindroLectura
import com.silviaobd2.obd.Cilindros
import com.silviaobd2.obd.BluetoothElm327Transport
import com.silviaobd2.obd.Comparacion
import com.silviaobd2.obd.ComparadorReferencia
import com.silviaobd2.obd.DiagnosticReport
import com.silviaobd2.obd.DtcCatalog
import com.silviaobd2.obd.DtcStatus
import com.silviaobd2.obd.Elm327Protocol
import com.silviaobd2.obd.Garages
import com.silviaobd2.obd.GarageProfile
import com.silviaobd2.obd.HistorialSoluciones
import com.silviaobd2.obd.LiveSnapshot
import com.silviaobd2.obd.PidCatalog
import com.silviaobd2.obd.Mode01Reader
import com.silviaobd2.obd.ObdException
import com.silviaobd2.obd.ObdTransport
import com.silviaobd2.obd.Profiles
import com.silviaobd2.obd.Referencias
import com.silviaobd2.obd.SimulatedTransport
import com.silviaobd2.obd.UmbralConfig
import com.silviaobd2.obd.WifiElm327Transport
import com.silviaobd2.obd.Umbrales
import com.silviaobd2.voice.VoiceAlerts
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Silvia OBD2 v0.3.0: navegación completa (17 pantallas + menú), datos en vivo por
 * Bluetooth SPP, Bluetooth BLE o WiFi/TCP, y datos ilustrativos cuando no hay enlace.
 * Toda operación sensible pasa por try/catch y queda registrada en bitácora.
 */
class MainActivity : Activity() {

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val IDIOMA_ES = "es"
        private const val IDIOMA_EN = "en"
        private const val IDIOMA_IT = "it"
        private const val PREFS_IDIOMA = "silvia_prefs"
        private const val MODO_AUTO = "auto"
        private const val MODO_SPP = "spp"
        private const val MODO_BLE = "ble"
        private const val MODO_WIFI = "wifi"
    }

    private val handler = Handler(Looper.getMainLooper())
    private val bloqueo = Any()

    private var auto = true
    private var frecuencia = 2
    private var pantalla = "tablero"
    private var modoReal = false
    private var demoExtremo = false
    private var transporteReal: ObdTransport? = null
    private var modoConexion = MODO_AUTO
    private var dispositivos: List<BluetoothDevice> = emptyList()
    private var btSpinner: Spinner? = null
    private var escaneandoBt = false
    @Volatile private var conectando = false
    @Volatile private var leyendo = false
    private var addrSeleccionada: String? = null
    private val dispositivosVistos = LinkedHashMap<String, BluetoothDevice>()
    private val sppUuids = mutableMapOf<String, Boolean>()
    private val uuidConsultados = mutableSetOf<String>()

    private var bleDevices: List<BluetoothDevice> = emptyList()
    private var bleSpinner: Spinner? = null
    private var escaneandoBle = false
    private var addrBleSeleccionada: String? = null
    private val nombresBle = mutableMapOf<String, String>()

    private var wifiHost = "192.168.0.10"
    private var wifiPort = 35000
    private var wifiHostEdit: EditText? = null
    private var wifiPortEdit: EditText? = null

    private val receptorBt = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val encontrado: BluetoothDevice? =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(
                                BluetoothDevice.EXTRA_DEVICE,
                                BluetoothDevice::class.java
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        }
                    if (encontrado != null && !dispositivosVistos.containsKey(encontrado.address)) {
                        dispositivosVistos[encontrado.address] = encontrado
                        sincronizarLista(s("bt_ready"))
                    }
                    if (encontrado != null) consultarUuids(encontrado)
                }
                BluetoothDevice.ACTION_UUID -> {
                    val encontrado: BluetoothDevice? =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(
                                BluetoothDevice.EXTRA_DEVICE,
                                BluetoothDevice::class.java
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        }
                    if (encontrado != null) {
                        @Suppress("DEPRECATION")
                        val uuids = intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID)
                        sppUuids[encontrado.address] = uuids?.any {
                            (it as? ParcelUuid)?.uuid == SPP_UUID
                        } == true
                        sincronizarLista(s("bt_ready"))
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    escaneandoBt = false
                    sincronizarLista(s("bt_ready"))
                }
            }
        }
    }

    private var estadoConexion = ""
    private var ultimoErrorAtz = ""
    private var estadoScan = ""
    private var estadoGrabacion = ""
    private var rutaGrabacion = ""
    private var grabando = false
    private var ultimoInforme: DiagnosticReport? = null
    private var codigoTecnico: String? = null
    private val causasMarcadas = mutableSetOf<String>()
    private val inyResultados = mutableMapOf<String, Int>()
    private lateinit var historial: HistorialSoluciones
    private lateinit var referencias: Referencias
    private var ultimoSnap: LiveSnapshot? = null
    private var lecturasCilindros: List<CilindroLectura> = emptyList()
    private var estadoCilindros: String = ""
    private var odometroObd: String = LiveSnapshot.SIN_DATO
    private var verificacionKm: String? = null
    private var ultimoNivel: AlertLevel? = null
    private val registros = mutableListOf<String>()

    private var garageIndex = 0
    private var kmActual = ""
    private var kmServicio = 0
    private var fechaServicio = ""

    private lateinit var scrollRoot: ScrollView
    private lateinit var contenedor: LinearLayout
    private lateinit var estadoGeneral: TextView
    private lateinit var voz: VoiceAlerts
    private lateinit var bitacora: Bitacora

    private var actualizador: ((LiveSnapshot) -> Unit)? = null
    private var vistaEstadoLectura: TextView? = null
    private var ultimaLecturaEstado = ""

    private val btRequestCode = 1001
    private val gpsRequestCode = 1002

    private var altitudGps: String? = null
    private var umbrales = UmbralConfig()
    private var fallosConsecutivos = 0

    private val locationManager: LocationManager? by lazy {
        getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }
    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            altitudGps = try {
                if (location.hasAccuracy() || location.altitude != 0.0) {
                    String.format(Locale("es", "ES"), "%,.0f m", location.altitude)
                } else null
            } catch (e: Exception) {
                null
            }
        }

        override fun onProviderDisabled(provider: String) {
            altitudGps = null
        }

        override fun onProviderEnabled(provider: String) = Unit

        @Deprecated("Obsoleto desde API 29; se mantiene por compatibilidad")
        override fun onStatusChanged(provider: String, status: Int, extras: Bundle) = Unit
    }

    private val verde = Color.parseColor("#39FF14")
    private val amarillo = Color.parseColor("#FFD400")
    private val rojo = Color.parseColor("#FF2D2D")
    private val gris = Color.parseColor("#9AA0A6")
    private val blanco = Color.parseColor("#FFFFFF")
    private val fondo = Color.parseColor("#0B0B0C")
    private val panel = Color.parseColor("#141518")

    private val tick = object : Runnable {
        override fun run() {
            if (auto) leerYMostrar()
            handler.postDelayed(this, 1000L / frecuencia)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val codigo = newBase.getSharedPreferences(PREFS_IDIOMA, Context.MODE_PRIVATE)
            .getString("idioma", IDIOMA_ES) ?: IDIOMA_ES
        val locale = when (codigo) {
            IDIOMA_EN -> Locale("en")
            IDIOMA_IT -> Locale("it")
            else -> Locale("es", "ES")
        }
        Locale.setDefault(locale)
        val config = newBase.resources.configuration
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    private fun idiomaActual(): String =
        getSharedPreferences(PREFS_IDIOMA, Context.MODE_PRIVATE)
            .getString("idioma", IDIOMA_ES) ?: IDIOMA_ES

    private fun cambiarIdioma(codigo: String) {
        getSharedPreferences(PREFS_IDIOMA, Context.MODE_PRIVATE).edit()
            .putString("idioma", codigo)
            .apply()
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        estadoConexion = s("status_demo2")
        estadoScan = s("status_no_report")
        estadoGrabacion = s("btn_record")

        val prefs = getPreferences(MODE_PRIVATE)
        val guardado = prefs.getString("bitacora", "").orEmpty()
        bitacora = Bitacora(guardado)
        historial = HistorialSoluciones(prefs.getString("soluciones", "").orEmpty())
        referencias = Referencias(prefs.getString("referencias", "").orEmpty())
        cargarMarcas(prefs)
        umbrales = cargarUmbrales(prefs)
        Umbrales.configurar(umbrales)
        modoConexion = prefs.getString("modo_conexion", MODO_AUTO) ?: MODO_AUTO
        addrSeleccionada = prefs.getString("spp_mac", null)
        addrBleSeleccionada = prefs.getString("ble_mac", null)
        wifiHost = prefs.getString("wifi_host", wifiHost) ?: wifiHost
        wifiPort = prefs.getInt("wifi_port", wifiPort)
        garageIndex = prefs.getInt("garage_index", 0).coerceIn(0, Garages.lista.lastIndex)
        kmActual = prefs.getString("km_actual", "").orEmpty()
        kmServicio = prefs.getInt("km_servicio", 0)
        fechaServicio = prefs.getString("fecha_servicio", "").orEmpty()
        voz = VoiceAlerts(this, idiomaActual())
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            activarGps()
        } else {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                gpsRequestCode
            )
        }

        val scroll = ScrollView(this).also { scrollRoot = it }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 20, 22, 28)
        }
        scroll.addView(
            root,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        root.addView(tv(s("app_name"), 27f, verde, true))
        root.addView(tv(s("subtitle"), 12f, gris))
        estadoGeneral = tv(estadoConexion, 13f, amarillo)
        root.addView(estadoGeneral, lp(14))

        contenedor = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(contenedor, lp(14))

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val navItems = listOf(
            "tablero" to "◉ " + s("screen_tablero"),
            "dtc" to "⚠ " + s("screen_dtc"),
            "menu" to "☰ " + s("screen_menu"),
            "inyectores" to "⛽ " + s("screen_inyectores"),
            "informe" to "▤ " + s("screen_informe")
        )
        navItems.forEach { (id, texto) ->
            nav.addView(
                boton(
                    texto,
                    { mostrarPantalla(id) },
                    if (id == "menu") verde else null,
                    if (id == "menu") fondo else blanco
                )
            )
        }
        val navScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = true
            addView(
                nav,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        root.addView(
            navScroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 18, 0, 0) }
        )

        setContentView(scroll)
        mostrarPantalla("tablero")
        handler.post(tick)
    }

    override fun onStart() {
        super.onStart()
        val filtro = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_UUID)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receptorBt, filtro, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(receptorBt, filtro)
            }
        } catch (e: Exception) {
            // Si el receptor ya estaba registrado, se reutiliza el existente.
        }
        if (modoConexion != MODO_WIFI) actualizarDispositivos(false)
    }

    override fun onStop() {
        try {
            unregisterReceiver(receptorBt)
        } catch (e: Exception) {
            // El receptor pudo desregistrarse antes o no estar registrado.
        }
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (e: Exception) {
            // El proveedor pudo desactivarse antes de cerrar la actividad.
        }
        synchronized(bloqueo) {
            transporteReal?.close()
            transporteReal = null
        }
        try {
            BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery()
        } catch (e: Exception) {
            // El adaptador pudo desactivarse antes de cerrar la actividad.
        }
        voz.cerrar()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == btRequestCode) {
            if (grantResults.isNotEmpty() &&
                grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            ) {
                actualizarDispositivos()
            } else {
                estadoConexion = s("bt_permission")
                refrescarPantalla()
            }
        } else if (requestCode == gpsRequestCode) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                activarGps()
            }
        }
    }

    // ---------- Navegación ----------

    private fun s(nombre: String, vararg args: Any?): String {
        val id = resources.getIdentifier(nombre, "string", packageName)
        val texto = if (id != 0) getString(id) else nombre
        return if (args.isEmpty()) texto else String.format(texto, *args)
    }

    private fun mostrarPantalla(id: String) {
        guardarCamposWifi()
        pantalla = id
        contenedor.removeAllViews()
        actualizador = null
        vistaEstadoLectura = null
        btSpinner = null
        bleSpinner = null
        wifiHostEdit = null
        wifiPortEdit = null

        agregar(s("screen_$id"), 21f, verde, true, 0)
        if (id != "menu") {
            agregarBoton(s("btn_back"), { mostrarPantalla("menu") }, top = 8)
        }

        when (id) {
            "tablero" -> pantallaTablero()
            "tiempo" -> pantallaTiempo()
            "sensores" -> pantallaSensores()
            "dtc" -> pantallaDtc()
            "freeze" -> pantallaFreeze()
            "modo06" -> pantallaModo06()
            "coches" -> pantallaCoches()
            "config" -> pantallaConfig()
            "ecu" -> pantallaEcu()
            "grabacion" -> pantallaGrabacion()
            "aceleracion" -> pantallaAceleracion()
            "emisiones" -> pantallaEmisiones()
            "kilometraje" -> pantallaKilometraje()
            "inyectores" -> pantallaInyectores()
            "service" -> pantallaService()
            "tecnico" -> pantallaTecnico()
            "informe" -> pantallaInforme()
            "menu" -> pantallaMenu()
            else -> pantallaTablero()
        }
        estadoGeneral.text = estadoConexion
        estadoGeneral.setTextColor(if (modoReal) verde else amarillo)
    }

    private fun refrescarPantalla() {
        val y = if (::scrollRoot.isInitialized) scrollRoot.scrollY else 0
        mostrarPantalla(pantalla)
        if (::scrollRoot.isInitialized) {
            scrollRoot.post { scrollRoot.scrollY = y }
        }
    }

    private fun pantallaMenu() {
        val ids = listOf(
            "tablero", "tiempo", "sensores", "dtc", "freeze", "modo06",
            "coches", "config", "ecu", "grabacion", "aceleracion", "emisiones",
            "kilometraje", "inyectores", "service", "tecnico", "informe"
        )
        val card = tarjeta()
        ids.forEachIndexed { i, id ->
            card.addView(
                boton("${i + 1}. " + s("screen_$id"), { mostrarPantalla(id) }),
                lp(if (i == 0) 0 else 8)
            )
        }
        contenedor.addView(card, lp(10))
        agregar(s("note_ev"), 12f, gris, top = 12)
    }

    private fun pantallaTablero() {
        val card = tarjeta()

        // Reloj digital principal: velocidad del vehículo.
        val vel = relojDigital(card, s("gauge_velocidad"), s("dash_speed_unit"), 60f)
        val origen = tv(
            s("label_origen") + ": " + s("live_wait"), 11f, gris, true
        ).apply { gravity = Gravity.CENTER }
        card.addView(origen, lp(4))

        fun filaRelojes(vararg relojes: Pair<String, String>): List<TextView> {
            val filaVistas = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val resultado = mutableListOf<TextView>()
            relojes.forEachIndexed { index, (etiqueta, unidad) ->
                val caja = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                resultado.add(relojDigital(caja, etiqueta, unidad, 28f))
                filaVistas.addView(
                    caja,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(if (index == 0) 0 else 6, 0, 0, 0)
                    }
                )
            }
            card.addView(filaVistas, lp(10))
            return resultado
        }

        val fila1 = filaRelojes(s("dash_bar_rpm") to "rpm", s("label_agua") to "°C")
        val fila2 = filaRelojes(s("label_volt") to "V", s("dash_bar_fuel") to "%")
        val fila3 = filaRelojes(s("gauge_carga") to "%", s("gauge_tps") to "%")
        val fila4 = filaRelojes(s("gauge_maf") to "g/s", s("gauge_caudal") to "L/h")
        val rpm = fila1[0]
        val agua = fila1[1]
        val voltaje = fila2[0]
        val nivel = fila2[1]
        val carga = fila3[0]
        val tps = fila3[1]
        val maf = fila4[0]
        val caudal = fila4[1]

        fun barra(label: String): TextView {
            val filaBarra = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            filaBarra.addView(tv(label, 11f, gris))
            val vista = tv("", 13f, verde, true)
            vista.typeface = Typeface.MONOSPACE
            filaBarra.addView(vista, lp(2))
            card.addView(filaBarra, lp(8))
            return vista
        }
        val barraRpm = barra(s("dash_bar_rpm"))
        val barraComb = barra(s("dash_bar_fuel"))
        val barraTemp = barra(s("dash_bar_temp"))

        val estado = tv(
            if (modoReal) s("dash_status_real") else s("dash_status_demo"),
            12f,
            if (modoReal) verde else amarillo
        )
        card.addView(estado, lp(12))
        card.addView(tv(garaje().nombre + " · " + garaje().caja, 10f, gris), lp(4))
        val detalle = tv(if (modoReal && auto) s("live_wait") else "", 11f, gris)
        card.addView(detalle, lp(6))
        val comparacion = tv(s("cmp_sin_ref"), 12f, gris).apply { gravity = Gravity.CENTER }
        card.addView(comparacion, lp(8))
        contenedor.addView(card, lp(12))

        actualizador = { snap ->
            vel.text = digitos(numero("speed", snap), 3)
            vel.setTextColor(colorMetrico(snap, "speed"))
            origen.text = s("label_origen") + ": " + snap.origin +
                " · " + ultimaLecturaEstado.ifBlank { s("live_wait") }

            rpm.text = digitos(numero("rpm", snap), 4)
            rpm.setTextColor(colorMetrico(snap, "rpm"))
            agua.text = digitos(numero("coolant", snap), 3)
            agua.setTextColor(colorMetrico(snap, "coolant"))
            voltaje.text = decimal(numero("voltage", snap))
            voltaje.setTextColor(colorMetrico(snap, "voltage"))
            nivel.text = digitos(numero("fuel", snap), 3)
            nivel.setTextColor(verde)
            carga.text = digitos(numero("load", snap), 3)
            carga.setTextColor(colorMetrico(snap, "load"))
            tps.text = digitos(numero("tps", snap), 3)
            tps.setTextColor(colorMetrico(snap, "tps"))
            maf.text = decimal(numero("maf", snap))
            maf.setTextColor(colorMetrico(snap, "maf"))
            caudal.text = digitos(numero("fuelrate", snap), 3)
            caudal.setTextColor(colorMetrico(snap, "fuelrate"))

            val color = colorPorNivel(snap)
            dibujarBarra(barraRpm, numero("rpm", snap), 0.0, 7000.0, color)
            dibujarBarra(barraComb, numero("fuel", snap), 0.0, 100.0, verde)
            dibujarBarra(barraTemp, numero("coolant", snap), 40.0, 120.0, amarillo)
            estado.text = if (modoReal) s("dash_status_real") else s("dash_status_demo")
            detalle.text = "${snap.origin}\n${snap.resumen()}"
            comparacion.text = resumenComparacion(snap)
            comparacion.setTextColor(colorComparacion(snap))
        }

        agregarBoton(s("btn_tiempo_real"), { mostrarPantalla("tiempo") }, verde, fondo, 12)
        agregarBoton(s("btn_ver_17"), { mostrarPantalla("menu") }, top = 8)
        agregarBoton(s("btn_connect"), { conectarAdaptador() }, top = 8)
        agregarBoton(s("btn_disconnect"), { desconectarAdaptador() }, gris, blanco, 8)
        agregarBoton(s("btn_auto_real") + " · " + s(if (auto) "auto_on" else "auto_off"), { alternarAuto() }, top = 8)
        agregarBoton(s("btn_freq2", frecuencia), { cambiarFrecuencia() }, top = 8)
        agregarBoton(s("btn_scan_real"), { escanear(true) }, top = 8)
        agregarBoton(s("btn_comparar"), { pedirReferencias() }, amarillo, fondo, 8)
        agregar(estadoConexion, 12f, if (modoReal) verde else amarillo, top = 10)
    }

    private fun pantallaTiempo() {
        val datos = agregar(s("live_wait"), 14f, verde, top = 12)
        val aviso = agregar("", 13f, verde, top = 8)
        val comparacion = agregar(s("cmp_sin_ref"), 13f, gris, top = 6)
        val estadoLectura = agregar(
            ultimaLecturaEstado.ifBlank { s("live_wait") }, 12f, amarillo, top = 6
        )
        vistaEstadoLectura = estadoLectura
        val contenedorFilas = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contenedor.addView(contenedorFilas, lp(10))
        val filas = mutableMapOf<String, TextView>()

        actualizador = { snap ->
            datos.text = s("label_origen") + ": " + snap.origin
            datos.setTextColor(when (snap.origin) {
                "SIMULADO" -> amarillo
                else -> verde
            })
            actualizarFilasMetricas(filas, contenedorFilas, snap, true)
            aviso.text = snap.aviso()
            val color = colorPorNivel(snap)
            aviso.setTextColor(color)
            comparacion.text = resumenComparacion(snap)
            comparacion.setTextColor(colorComparacion(snap))
            ultimaLecturaEstado = s("live_ok", snap.origin)
            estadoLectura.text = ultimaLecturaEstado
            estadoLectura.setTextColor(verde)
        }
        agregarBoton(s("btn_auto_real") + " · " + s(if (auto) "auto_on" else "auto_off"), { alternarAuto() }, top = 12)
        agregarBoton(s("btn_freq2", frecuencia), { cambiarFrecuencia() }, top = 8)
        agregarBoton(s("btn_comparar"), { pedirReferencias() }, amarillo, fondo, 8)
        agregar(if (modoReal) s("note_real") else s("note_demo"), 12f, gris, top = 10)
        agregar(s("cmp_nota"), 11f, gris, top = 6)
        agregar(s("note_colores"), 11f, gris, top = 6)
    }

    private fun pantallaSensores() {
        val origen = agregar(s("live_wait"), 13f, verde, top = 12)
        val contenedorFilas = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contenedor.addView(contenedorFilas, lp(8))
        val filas = mutableMapOf<String, TextView>()
        actualizador = { snap ->
            origen.text = s("label_origen") + ": " + snap.origin
            actualizarFilasMetricas(filas, contenedorFilas, snap, true)
        }
        agregar(s("legend_fuentes"), 12f, gris, top = 10)
        agregarBoton(s("btn_comparar"), { pedirReferencias() }, amarillo, fondo, 8)
        agregar(s("cmp_nota"), 11f, gris, top = 6)
        agregar(s("label_ac_check"), 12f, amarillo, top = 10)
        agregar(s("label_bobinas_check"), 12f, amarillo, top = 4)
        agregar(s("label_inyectores_check"), 12f, amarillo, top = 4)
        agregar(s("note_colores"), 11f, gris, top = 6)
        agregar(s("note_ac"), 11f, gris, top = 6)
        agregar(s("note_bobinas"), 11f, gris, top = 6)
        agregar(s("note_sensor_demo"), 11f, if (demoExtremo) rojo else gris, top = 8)
    }

    private fun pantallaDtc() {
        agregar(estadoScan, 13f, amarillo, top = 12)
        val informe = ultimoInforme
        if (informe == null) {
            agregar(s("status_no_report"), 13f, blanco, top = 10)
        } else {
            agregar(s("dtc_titulo"), 15f, verde, true, 12)
            if (informe.dtcs.isEmpty()) {
                agregar(s("dtc_sin_datos"), 13f, gris, top = 8)
            } else {
                informe.dtcs.forEach { dtc ->
                    val critico = dtc.status == DtcStatus.CONFIRMADO ||
                        dtc.status == DtcStatus.AMBOS
                    agregar(
                        "• ${dtc.code} · ${dtc.description} [${dtc.status}]",
                        14f,
                        if (critico) rojo else amarillo,
                        true,
                        6
                    )
                    agregarBoton(s("btn_ver_tecnico_code", dtc.code), {
                        codigoTecnico = dtc.code
                        mostrarPantalla("tecnico")
                    }, amarillo, fondo, 2)
                    agregarBoton(s("btn_buscar_info_dtc", dtc.code), {
                        abrirBusquedaDtc(dtc.code)
                    }, gris, blanco, 2)
                }
            }
            agregar(formatearReporte(informe), 12f, blanco, top = 12).typeface =
                Typeface.MONOSPACE
        }

        agregarBoton(s("btn_scan_real"), { escanear(true) }, verde, fondo, 12)
        agregarBoton(s("btn_scan_demo2"), { escanear(false) }, gris, blanco, 8)
        agregarBoton(s("btn_ver_ecu"), { mostrarPantalla("ecu") }, gris, blanco, 8)
        agregarBoton(s("btn_clear2"), { confirmarBorrado() }, rojo, blanco, 8)
        agregarBoton(s("btn_log2"), { alternarBitacora() }, amarillo, fondo, 8)
        agregar(bitacora.formato(), 11f, gris, top = 8)
        agregar(s("note_clear"), 12f, gris, top = 10)
    }

    private fun pantallaFreeze() {
        val informe = ultimoInforme
        val f = informe?.freezeFrame
        val texto = if (f == null) {
            s("status_no_report") + "\n" + LiveSnapshot.SIN_DATO
        } else {
            s("freeze_line1", f.rpm ?: "—", f.speedKph ?: "—") + "\n" +
                s("freeze_line2", f.coolantC ?: "—", f.loadPct ?: "—") + "\n" +
                s("freeze_line3", f.tpsPct ?: "—", f.fuelPct ?: "—", f.voltage ?: "—")
        }
        agregar(texto, 14f, blanco, top = 12)
        agregarBoton(s("btn_scan_real"), { escanear(true) }, top = 12)
        agregar(s("note_ev"), 12f, gris, top = 10)
    }

    private fun pantallaModo06() {
        val informe = ultimoInforme
        val cilindros = informe?.mode06?.filter { it.mid == 1 && it.tid in 1..4 }.orEmpty()
        val texto = if (cilindros.isEmpty()) {
            LiveSnapshot.SIN_DATO
        } else {
            cilindros.joinToString("\n") { "C${it.tid} = ${it.value} eventos" }
        }
        agregar(texto, 14f, blanco, top = 12)
        agregarBoton(s("btn_scan_real"), { escanear(true) }, top = 12)
        agregar(s("note_ev"), 12f, gris, top = 10)
    }

    private fun pantallaCoches() {
        val g = garaje()
        val p = Profiles.SENTRA_2011
        agregar("${s("label_perfil")}: ${g.nombre}", 16f, blanco, true, 12)
        agregar(s("label_motor") + " " + g.motor, 14f, amarillo, top = 8)
        agregar(s("label_caja") + " " + g.caja, 14f, blanco, top = 6)
        agregar(g.nota, 12f, gris, top = 10)
        agregar(s("label_intervalo", g.aceiteKm, g.atfKm, g.atfMeses), 12f, gris, top = 8)
        agregar("${s("label_vin")}: ${ultimoInforme?.vin ?: LiveSnapshot.SIN_DATO}", 13f, verde, top = 10)
        agregar(p.nota, 11f, gris, top = 8)
        agregar(s("note_ev"), 12f, gris, top = 12)
        agregarBoton(s("label_garaje"), { mostrarPantalla("config") }, top = 10)
    }

    private fun pantallaConfig() {
        agregar(s("label_idioma"), 14f, amarillo, true, 12)
        val filaIdioma = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val idioma = idiomaActual()
        listOf(
            IDIOMA_ES to s("btn_idioma_es"),
            IDIOMA_EN to s("btn_idioma_en"),
            IDIOMA_IT to s("btn_idioma_it")
        ).forEach { (codigo, etiqueta) ->
            val seleccionado = codigo == idioma
            filaIdioma.addView(
                boton(
                    if (seleccionado) "✓ $etiqueta" else etiqueta,
                    { if (!seleccionado) cambiarIdioma(codigo) },
                    if (seleccionado) verde else gris,
                    if (seleccionado) fondo else blanco
                ),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        contenedor.addView(filaIdioma, lp(8))

        agregar(s("label_garaje"), 14f, amarillo, true, 12)
        Garages.lista.forEachIndexed { indice, perfil ->
            val seleccionado = indice == garageIndex
            agregarBoton(
                (if (seleccionado) "✓ " else "") + perfil.nombre,
                {
                    garageIndex = indice
                    guardarGaraje()
                    refrescarPantalla()
                },
                if (seleccionado) verde else null,
                if (seleccionado) fondo else blanco,
                8
            )
        }
        agregar(s("note_garaje"), 11f, gris, top = 6)

        agregar(s("label_conn_tipo"), 14f, amarillo, true, 12)
        val filaModo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            MODO_AUTO to s("conn_auto"),
            MODO_SPP to s("conn_spp"),
            MODO_BLE to s("conn_ble"),
            MODO_WIFI to s("conn_wifi")
        ).forEach { (codigo, etiqueta) ->
            val seleccionado = codigo == modoConexion
            filaModo.addView(
                boton(
                    if (seleccionado) "✓ $etiqueta" else etiqueta,
                    { if (!seleccionado) seleccionarModo(codigo) },
                    if (seleccionado) verde else gris,
                    if (seleccionado) fondo else blanco
                ),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        contenedor.addView(filaModo, lp(8))
        agregar(s("conn_hint"), 11f, gris, top = 4)
        agregarBoton(s("btn_diag_conn"), { mostrarDiagnosticoBt() }, gris, blanco, 10)

        if (modoConexion == MODO_AUTO || modoConexion == MODO_SPP) {
            agregar(s("bt_hint"), 13f, gris, top = 12)
            contenedor.addView(spinnerDispositivos(), lp(10))
            agregarBoton(
                s("bt_find"),
                {
                    actualizarDispositivos(true)
                    Toast.makeText(this, estadoConexion, Toast.LENGTH_SHORT).show()
                },
                verde,
                fondo,
                8
            )
            agregarBoton(
                s("bt_refresh"),
                {
                    actualizarDispositivos(false)
                    Toast.makeText(this, estadoConexion, Toast.LENGTH_SHORT).show()
                },
                gris,
                blanco,
                8
            )
        }

        if (modoConexion == MODO_AUTO || modoConexion == MODO_BLE) {
            agregar(s("ble_hint"), 12f, gris, top = 12)
            contenedor.addView(spinnerBle(), lp(10))
            agregarBoton(
                s("btn_ble_scan"),
                {
                    escanearBle()
                    Toast.makeText(this, estadoConexion, Toast.LENGTH_SHORT).show()
                },
                gris,
                blanco,
                8
            )
        }

        if (modoConexion == MODO_AUTO || modoConexion == MODO_WIFI) {
            agregar(s("wifi_hint"), 12f, gris, top = 12)
            val filaWifi = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val campoIp = EditText(this).apply {
                hint = s("wifi_ip_hint")
                setText(wifiHost)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                minHeight = 56
                textSize = 14f
            }
            val campoPuerto = EditText(this).apply {
                hint = s("wifi_port_hint")
                setText(wifiPort.toString())
                inputType = InputType.TYPE_CLASS_NUMBER
                minHeight = 56
                textSize = 14f
            }
            wifiHostEdit = campoIp
            wifiPortEdit = campoPuerto
            filaWifi.addView(
                campoIp,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f)
            )
            filaWifi.addView(
                campoPuerto,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            contenedor.addView(filaWifi, lp(8))
            agregarBoton(
                s("wifi_save"),
                {
                    guardarCamposWifi()
                    Toast.makeText(this, s("wifi_saved"), Toast.LENGTH_SHORT).show()
                },
                gris,
                blanco,
                8
            )
        }

        agregarBoton(
            s("btn_connect"),
            {
                conectarAdaptador()
                Toast.makeText(this, estadoConexion, Toast.LENGTH_SHORT).show()
            },
            verde,
            fondo,
            10
        )
        agregarBoton(s("btn_disconnect"), { desconectarAdaptador() }, gris, blanco, 8)
        agregarBoton(s("btn_auto_real") + " · " + s(if (auto) "auto_on" else "auto_off"), { alternarAuto() }, top = 8)
        agregarBoton(s("btn_freq2", frecuencia), { cambiarFrecuencia() }, top = 8)
        agregar(estadoConexion, 12f, if (modoReal) verde else amarillo, top = 10)
        agregar(s("voice_hint"), 12f, gris, top = 10)

        agregar(s("note_umbrales"), 14f, amarillo, true, 14)
        agregarBoton(s("umbral_rpm_warn", fmt(umbrales.rpmWarn)), { ajustarUmbral("rpmWarn") }, top = 8)
        agregarBoton(s("umbral_rpm_crit", fmt(umbrales.rpmCrit)), { ajustarUmbral("rpmCrit") }, top = 8)
        agregarBoton(s("umbral_coolant_warn", fmt(umbrales.coolantWarn)), { ajustarUmbral("coolantWarn") }, top = 8)
        agregarBoton(s("umbral_coolant_crit", fmt(umbrales.coolantCrit)), { ajustarUmbral("coolantCrit") }, top = 8)
        agregarBoton(s("umbral_volt_warn", fmt(umbrales.voltWarn)), { ajustarUmbral("voltWarn") }, top = 8)
        agregarBoton(s("umbral_volt_crit", fmt(umbrales.voltCrit)), { ajustarUmbral("voltCrit") }, top = 8)
        agregarBoton(s("umbral_trim_warn", fmt(umbrales.trimWarn)), { ajustarUmbral("trimWarn") }, top = 8)
        agregarBoton(s("umbral_trim_crit", fmt(umbrales.trimCrit)), { ajustarUmbral("trimCrit") }, top = 8)
        agregarBoton(
            s("umbral_rendimiento", fmt(umbrales.rendimiento * 100)),
            { cambiarRendimiento() },
            top = 8
        )

        agregar(s("label_gps") + " " + (altitudGps ?: LiveSnapshot.SIN_DATO), 12f, gris, top = 12)
        agregarBoton(s("btn_gps"), { activarGps(true) }, top = 8)
        agregar(s("label_demo"), 13f, amarillo, true, 14)
        agregarBoton(
            s(if (demoExtremo) "btn_demo_extremo_on" else "btn_demo_extremo_off"),
            {
                demoExtremo = !demoExtremo
                refrescarPantalla()
            },
            if (demoExtremo) rojo else gris,
            if (demoExtremo) blanco else fondo,
            8
        )
        agregar(s("note_demo_extremo"), 11f, gris, top = 6)
        agregar(s("note_colores"), 11f, gris, top = 10)
    }

    private fun pantallaEcu() {
        val informe = ultimoInforme
        agregar(s("label_capacidades"), 15f, verde, true, 12)
        agregar("${s("label_vin")}: ${informe?.vin ?: LiveSnapshot.SIN_DATO}", 14f, blanco, top = 10)
        agregar("${s("label_pids")}: ${informe?.pids ?: LiveSnapshot.SIN_DATO}", 13f, blanco, top = 8)
        agregar("${s("label_readiness")}: ${informe?.readiness ?: LiveSnapshot.SIN_DATO}", 13f, gris, top = 6)

        agregar(s("label_cvt_ecu"), 14f, amarillo, true, 12)
        val ecus = informe?.ecus.orEmpty()
        val tcmDetectada = ecus.any {
            it.equals("7E9", ignoreCase = true) ||
                (it.startsWith("18DA", ignoreCase = true) && !it.equals("18DAF110", ignoreCase = true))
        }
        agregar(
            s("label_ecus_detectadas", if (ecus.isEmpty()) LiveSnapshot.SIN_DATO else ecus.joinToString(", ")),
            12f, blanco, top = 6
        )
        agregar(
            s("cvt_estado", s(if (tcmDetectada) "cvt_ecu_si" else "cvt_ecu_no")),
            13f, if (tcmDetectada) verde else gris, true, 6
        )
        agregar(s("note_cvt"), 11f, gris, top = 8)

        agregar(s("label_sensores_ecu", sensoresSoportados()), 13f, verde, true, 14)
        val sensores = agregar(sensoresSoportados(), 12f, blanco, top = 6)
        sensores.typeface = Typeface.MONOSPACE
        agregar(
            s("label_coolant_check", metrica("coolant"), estadoPid(0x05)),
            14f, amarillo, true, 12
        )
        agregar(s("note_coolant"), 11f, gris, top = 6)
        agregar(s("label_ac_check"), 13f, amarillo, true, 12)
        agregar(s("note_ac"), 11f, gris, top = 6)
        agregar(s("label_bobinas_check"), 13f, amarillo, top = 6)
        agregar(s("label_inyectores_check"), 13f, amarillo, top = 4)
        agregar(s("note_bobinas"), 11f, gris, top = 6)
        agregar(s("label_perfil_short") + " " + garaje().motor, 12f, gris, top = 10)
        agregarBoton(s("btn_scan_real"), { escanear(true) }, verde, fondo, 12)
        agregarBoton(s("btn_sensores"), { mostrarPantalla("sensores") }, top = 8)
    }

    private fun pantallaGrabacion() {
        val estado = agregar(estadoGrabacion, 14f, amarillo, top = 12)
        val detalle = agregar("${s("label_registros")}: ${registros.size}", 13f, blanco, top = 8)
        if (rutaGrabacion.isNotBlank()) {
            agregar("${s("label_ruta")}: $rutaGrabacion", 11f, gris, top = 6)
        }
        actualizador = { detalle.text = "${s("label_registros")}: ${registros.size}" }
        agregarBoton(s("btn_record"), {
            grabando = !grabando
            estadoGrabacion = if (grabando) s("grabando") else s("btn_record")
            if (!grabando) guardarGrabacion()
            refrescarPantalla()
        }, if (grabando) rojo else verde, if (grabando) blanco else fondo, 12)
        agregar(s("note_grabacion"), 12f, gris, top = 10)
    }

    private fun pantallaAceleracion() {
        val texto = agregar("", 16f, verde, true, 12)
        actualizador = { snap ->
            val vel = snap.metrics.firstOrNull { it.id == "speed" }?.value ?: LiveSnapshot.SIN_DATO
            texto.text = s("acel_line1", vel) + "\n" + s("acel_line2")
        }
        agregar(s("note_ev"), 12f, gris, top = 10)
    }

    private fun pantallaEmisiones() {
        agregar(s("note_emisiones"), 13f, amarillo, top = 12)
        val informe = ultimoInforme
        agregar("${s("label_pids")}: ${informe?.pids ?: LiveSnapshot.SIN_DATO}", 13f, blanco, top = 10)
        agregar("${s("label_readiness")}: ${informe?.readiness ?: LiveSnapshot.SIN_DATO}", 13f, verde, top = 8)
        agregar(s("label_coolant_check", metrica("coolant"), estadoPid(0x05)), 13f, amarillo, top = 10)
        agregar(s("label_sensores_ecu", sensoresSoportados()), 12f, blanco, top = 6)

        agregar(s("label_modo06"), 13f, amarillo, true, 14)
        val resultados = informe?.mode06.orEmpty()
        if (resultados.isEmpty()) {
            agregar(LiveSnapshot.SIN_DATO, 13f, gris, top = 8)
        } else {
            agregar(s("mode06_resumen", resultados.size, resultados.groupBy { it.mid }.size), 12f, verde, top = 6)
            resultados.groupBy { it.mid }.forEach { (mid, lista) ->
                agregar(PidCatalog.midNombre(mid), 13f, amarillo, true, 12)
                lista.forEach { r ->
                    val fuera = r.max > 0 && r.value > r.max || r.min > 0 && r.value < r.min
                    val f = agregar(
                        s("mode06_fila", r.tid, r.value, r.min, r.max, s(if (fuera) "mode06_fuera" else "mode06_dentro")),
                        12f,
                        if (fuera) rojo else verde,
                        top = 4
                    )
                    f.typeface = Typeface.MONOSPACE
                }
            }
        }
        agregar(s("note_mode06"), 11f, gris, top = 10)
        agregarBoton(s("btn_scan_real"), { escanear(true) }, verde, fondo, 12)
        agregarBoton(s("btn_sensores"), { mostrarPantalla("sensores") }, top = 8)
    }

    private fun pantallaKilometraje() {
        agregar("${s("label_vin")}: ${ultimoInforme?.vin ?: LiveSnapshot.SIN_DATO}", 14f, blanco, top = 12)
        val odometro = if (odometroObd == LiveSnapshot.SIN_DATO) {
            metrica("odometro")
        } else odometroObd
        agregar(
            s("odometro_obd", odometro),
            15f,
            if (odometro == LiveSnapshot.SIN_DATO) gris else verde,
            true,
            10
        )
        agregarBoton(s("btn_leer_odometro"), { leerOdometroObd() }, amarillo, fondo, 6)
        val desdeBorrado = metrica("distanciaBorrado")
        agregar(
            s("label_distancia_borrado", desdeBorrado),
            12f,
            if (desdeBorrado == LiveSnapshot.SIN_DATO) gris else blanco,
            top = 4
        )
        agregar(s("km_nota_borrado"), 11f, gris, top = 2)
        agregar(
            s("label_km_actual") + ": " +
                if (kmActual.isBlank()) LiveSnapshot.SIN_DATO else "$kmActual km · MANUAL",
            14f, blanco, top = 8
        )
        agregarBoton(s("btn_verificar_km"), { verificarKilometraje() }, verde, fondo, 6)
        agregar(
            verificacionKm ?: s("km_sin_verificar"),
            13f,
            when {
                verificacionKm?.contains(s("km_coincide")) == true -> verde
                verificacionKm?.contains(s("km_difiere")) == true -> rojo
                else -> gris
            },
            true,
            4
        )
        agregar(s("km_nota_verificacion"), 11f, gris, top = 6)
        agregar(
            s("label_km_servicio") + ": " +
                if (kmServicio > 0) fmt(kmServicio.toDouble()) else LiveSnapshot.SIN_DATO,
            13f, blanco, top = 6
        )
        agregar(
            s("label_fecha_servicio") + ": " + fechaServicio.ifBlank { LiveSnapshot.SIN_DATO },
            13f, blanco, top = 6
        )
        agregar(s("km_para_cambio", kmRestantes()), 14f, amarillo, true, 10)
        agregar(s("meses_para_cambio", mesesRestantes()), 13f, amarillo, top = 6)
        agregar(s("note_km"), 12f, gris, top = 10)
        agregarBoton(s("btn_guardar_km"), {
            pedirTexto(s("label_km_actual"), kmActual, true) { texto ->
                kmActual = texto.filter { it.isDigit() }
                guardarGaraje()
                refrescarPantalla()
            }
        }, verde, fondo, 12)
        agregarBoton(s("btn_guardar_servicio"), {
            pedirTexto(s("label_km_servicio"), kmServicio.toString(), true) { texto ->
                kmServicio = texto.toIntOrNull() ?: kmServicio
                guardarGaraje()
                pedirTexto(s("label_fecha_servicio"), fechaServicio.ifBlank { "yyyy-MM-dd" }) { fecha ->
                    fechaServicio = fecha
                    guardarGaraje()
                    refrescarPantalla()
                }
            }
        }, top = 8)
        agregarBoton(s("btn_registrar_cambio"), { registrarCambio() }, amarillo, fondo, 8)
        agregar(s("note_reset_local"), 11f, gris, top = 8)
    }

    private fun pantallaInyectores() {
        agregar(s("note_inyectores"), 13f, amarillo, top = 12)
        agregar(s("iny_misfire_title"), 13f, verde, true, 10)
        val cilindros = ultimoInforme?.mode06?.filter { it.mid == 1 && it.tid in 1..4 }.orEmpty()
        val texto = if (cilindros.isEmpty()) {
            s("iny_general", LiveSnapshot.SIN_DATO)
        } else {
            cilindros.joinToString("\n") { s("iny_cilindro", it.tid, it.value) }
        }
        val vista = agregar(texto, 13f, blanco, top = 6)
        vista.typeface = Typeface.MONOSPACE

        agregar(s("cil_titulo"), 13f, verde, true, 12)
        val textoCilindros = if (lecturasCilindros.isEmpty()) {
            s("cil_sin_lectura")
        } else {
            Cilindros.formato(lecturasCilindros, LiveSnapshot.SIN_DATO)
        }
        val vistaCilindros = agregar(textoCilindros, 13f, blanco, top = 6)
        vistaCilindros.typeface = Typeface.MONOSPACE
        vistaCilindros.setTextColor(when {
            lecturasCilindros.any { it.nivel == AlertLevel.CRIT } -> rojo
            lecturasCilindros.any { it.nivel == AlertLevel.WARN } -> amarillo
            lecturasCilindros.isNotEmpty() -> verde
            else -> gris
        })
        agregarBoton(s("btn_leer_cilindros"), { leerCilindros() }, amarillo, fondo, 6)
        agregar(estadoCilindros, 11f, gris, top = 4)
        agregar(s("cil_nota"), 11f, gris, top = 8)

        val codigos = ultimoInforme?.dtcs?.filter { it.code.startsWith("P03") }.orEmpty()
        agregar(s("iny_dtc_title"), 13f, verde, true, 12)
        agregar(
            codigos.joinToString(" · ") { "${it.code} (${it.description})" }
                .ifBlank { s("sin_codigos") },
            12f, if (codigos.isEmpty()) gris else rojo, top = 6
        )

        agregar(s("label_bobinas_check"), 13f, amarillo, true, 14)
        agregar(s("label_inyectores_check"), 13f, amarillo, top = 4)
        agregar(s("note_bobinas"), 11f, gris, top = 6)

        agregar(s("iny_steps_title"), 13f, verde, true, 14)
        recursosStringArray("iny_pasos").forEachIndexed { indice, paso ->
            val clave = indice.toString()
            val estado = inyResultados[clave] ?: 0
            val simbolo = when (estado) {
                1 -> "✓"
                2 -> "✗"
                else -> "○"
            }
            agregarBoton(
                "$simbolo ${indice + 1}. $paso",
                {
                    inyResultados[clave] = (estado + 1) % 3
                    guardarMarcas()
                    refrescarPantalla()
                },
                when (estado) {
                    1 -> verde
                    2 -> rojo
                    else -> gris
                },
                if (estado == 0) blanco else fondo,
                2
            )
        }
        agregarBoton(s("btn_registrar_iny"), { registrarPruebaInyectores() }, verde, fondo, 12)
        agregar(s("note_iny_check"), 11f, gris, top = 6)
        agregar(s("note_iny_seguridad"), 11f, rojo, top = 8)
        agregarBoton(s("btn_scan_real"), { escanear(true) }, amarillo, fondo, 12)
        agregarBoton(s("btn_sensores"), { mostrarPantalla("sensores") }, gris, blanco, 8)
    }

    private fun pantallaService() {
        val g = garaje()
        val texto = agregar(
            s("atf_obd", metrica("atf")) + "\n" + s("aceite_motor", metrica("aceite")),
            14f, amarillo, true, 12
        )
        actualizador = { snap ->
            val atf = snap.metrics.firstOrNull { it.id == "atf" }?.value ?: LiveSnapshot.SIN_DATO
            val aceite = snap.metrics.firstOrNull { it.id == "aceite" }?.value ?: LiveSnapshot.SIN_DATO
            texto.text = s("atf_obd", atf) + "\n" + s("aceite_motor", aceite)
            texto.setTextColor(when (snap.nivelGeneral()) {
                AlertLevel.CRIT -> rojo
                AlertLevel.WARN -> amarillo
                AlertLevel.OK -> verde
                AlertLevel.UNKNOWN -> gris
            })
        }
        agregar(s("label_intervalo", g.aceiteKm, g.atfKm, g.atfMeses), 13f, blanco, top = 10)
        agregar(s("km_para_cambio", kmRestantes()), 14f, amarillo, true, 8)
        agregar(s("meses_para_cambio", mesesRestantes()), 13f, amarillo, top = 6)
        agregar(s("note_service"), 12f, gris, top = 10)
        agregar(s("note_reset_local"), 11f, gris, top = 6)
        agregarBoton(s("btn_registrar_cambio"), { registrarCambio() }, verde, fondo, 12)
        agregarBoton(s("btn_guardar_km"), {
            pedirTexto(s("label_km_actual"), kmActual, true) { valor ->
                kmActual = valor.filter { it.isDigit() }
                guardarGaraje()
                refrescarPantalla()
            }
        }, top = 8)
    }

    private fun abrirBusquedaDtc(code: String) {
        val seguro = code.filter { it.isLetterOrDigit() }.take(12)
        val consulta = Uri.encode(s("query_buscar_dtc", seguro))
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=$consulta"))
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, s("toast_sin_navegador"), Toast.LENGTH_LONG).show()
        }
    }

    private fun pantallaTecnico() {
        val disponibles = ultimoInforme?.dtcs.orEmpty()
        val codigo = codigoTecnico?.takeIf { it != LiveSnapshot.SIN_DATO }
            ?: disponibles.firstOrNull()?.code
        agregar(s("note_tecnico"), 12f, gris, top = 12)

        if (disponibles.isNotEmpty() && codigo != null) {
            val fila = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            disponibles.forEach { dtc ->
                val seleccionado = dtc.code == codigo
                fila.addView(
                    boton(
                        if (seleccionado) "✓ ${dtc.code}" else dtc.code,
                        {
                            codigoTecnico = dtc.code
                            refrescarPantalla()
                        },
                        if (seleccionado) verde else gris,
                        if (seleccionado) fondo else blanco
                    )
                )
            }
            contenedor.addView(fila, lp(8))
        }

        if (codigo == null) {
            agregar(s("tech_sin_codigo"), 13f, amarillo, top = 10)
            agregarBoton(s("btn_scan_real"), { escanear(true) }, verde, fondo, 12)
            agregarBoton(s("btn_historial_soluciones"), { mostrarHistorial(null) }, gris, blanco, 8)
            return
        }

        val dtc = disponibles.firstOrNull { it.code == codigo }
        agregar(s("tech_codigo", codigo), 18f, rojo, true, 10)
        agregar(dtc?.description ?: DtcCatalog.describe(codigo), 14f, blanco, top = 4)
        agregar("${s("label_estado")}: ${dtc?.status ?: DtcStatus.CONFIRMADO}", 12f, amarillo, top = 4)
        agregarBoton(s("btn_buscar_info_dtc", codigo), { abrirBusquedaDtc(codigo) }, amarillo, fondo, 8)
        agregar(s("note_buscar_dtc"), 11f, gris, top = 4)

        agregar(s("tech_causas_titulo"), 13f, verde, true, 14)
        DtcCatalog.causas(codigo).forEachIndexed { indice, causa ->
            val clave = "$codigo|$causa"
            val marcada = causasMarcadas.contains(clave)
            agregarBoton(
                "${if (marcada) "✓" else "○"} ${indice + 1}. $causa",
                {
                    if (marcada) causasMarcadas.remove(clave) else causasMarcadas.add(clave)
                    guardarMarcas()
                    refrescarPantalla()
                },
                if (marcada) verde else gris,
                if (marcada) fondo else blanco,
                2
            )
        }
        agregar(s("tech_marcar_ayuda"), 11f, gris, top = 8)
        agregar(s("tech_pasos"), 12f, blanco, top = 10)
        agregar(s("tech_esquema"), 11f, gris, top = 6)
        agregar(s("tech_recomendacion"), 12f, amarillo, top = 6)

        agregarBoton(s("btn_sol_resuelto"), { guardarSolucion(codigo, true) }, verde, fondo, 12)
        agregarBoton(s("btn_sol_pendiente"), { guardarSolucion(codigo, false) }, amarillo, fondo, 8)
        agregarBoton(s("btn_historial_soluciones"), { mostrarHistorial(codigo) }, gris, blanco, 8)
        agregar(historial.formato(codigo, s("sol_sin_historial")), 11f, gris, top = 8)
    }

    private fun pantallaInforme() {
        agregar(s("note_informe"), 12f, gris, top = 12)
        val texto = agregar(formatearInforme(), 12f, blanco, top = 10)
        texto.typeface = Typeface.MONOSPACE
        agregarBoton(s("btn_share"), { compartirInforme() }, verde, fondo, 12)
        agregarBoton(s("btn_log2"), { alternarBitacora() }, amarillo, fondo, 8)
        agregar(bitacora.formato(), 11f, gris, top = 8)
    }

    // ---------- Datos en vivo y Bluetooth ----------

    private fun colorPorNivel(snap: LiveSnapshot): Int = when (snap.nivelGeneral()) {
        AlertLevel.CRIT -> rojo
        AlertLevel.WARN -> amarillo
        AlertLevel.OK -> verde
        AlertLevel.UNKNOWN -> gris
    }

    private fun numero(id: String, snap: LiveSnapshot): Double? {
        val texto = snap.metrics.firstOrNull { it.id == id }?.value ?: return null
        if (texto == LiveSnapshot.SIN_DATO) return null
        val limpio = texto.replace(".", "").replace(',', '.')
        return Regex("[0-9]+(?:\\.[0-9]+)?").find(limpio)?.value?.toDoubleOrNull()
    }

    // ---------- Cilindros y cotejo de kilometraje ----------

    /** Mode 06, MID 01: contadores reales de fallo por cilindro. Nunca mezcla por cilindro. */
    private fun leerCilindros() {
        val real = synchronized(bloqueo) { modoReal && transporteReal != null }
        estadoCilindros = s("status_scanning")
        refrescarPantalla()

        Thread {
            var demo: SimulatedTransport? = null
            try {
                val transporte: ObdTransport = if (real) {
                    synchronized(bloqueo) {
                        transporteReal ?: throw ObdException("Adaptador desconectado")
                    }
                } else {
                    SimulatedTransport(demoExtremo).also { demo = it }
                }
                val resultados = synchronized(bloqueo) {
                    val protocolo = Elm327Protocol(transporte)
                    protocolo.initialize()
                    protocolo.readMode06().filter { it.mid == 1 && it.tid in 1..4 }
                }
                val anteriores = lecturasCilindros
                    .associate { it.cilindro to it.fallos }
                    .filter { it.value >= 0 }
                lecturasCilindros = Cilindros.desdeMode06(resultados, anteriores)
                estadoCilindros = s("cil_leido", s(if (real) "cil_real" else "cil_demo"))
            } catch (e: Exception) {
                estadoCilindros = s("status_error", e.message ?: e::class.java.simpleName)
            } finally {
                demo?.close()
            }
            runOnUiThread { refrescarPantalla() }
        }.start()
    }

    /** PID 01 A6 es lo que informa la ECU; el valor del tablero lo escribe el usuario. */
    private fun leerOdometroObd() {
        val real = synchronized(bloqueo) { modoReal && transporteReal != null }
        odometroObd = s("km_leyendo")
        verificacionKm = null
        refrescarPantalla()

        Thread {
            var demo: SimulatedTransport? = null
            try {
                val transporte: ObdTransport = if (real) {
                    synchronized(bloqueo) {
                        transporteReal ?: throw ObdException("Adaptador desconectado")
                    }
                } else {
                    SimulatedTransport(demoExtremo).also { demo = it }
                }
                val snap = synchronized(bloqueo) {
                    Mode01Reader(
                        transporte,
                        if (real) nombreModo() else "SIMULADO",
                        null,
                        0.28,
                        ultimoInforme?.pidInfo
                    ).readLive()
                }
                odometroObd = snap.metrics.firstOrNull { it.id == "odometro" }?.value
                    ?: LiveSnapshot.SIN_DATO
                ultimoSnap = snap
            } catch (e: Exception) {
                odometroObd = LiveSnapshot.SIN_DATO
                verificacionKm = s("status_error", e.message ?: e::class.java.simpleName)
            } finally {
                demo?.close()
            }
            runOnUiThread { refrescarPantalla() }
        }.start()
    }

    private fun verificarKilometraje() {
        val textoObd = if (odometroObd == LiveSnapshot.SIN_DATO) {
            metrica("odometro")
        } else odometroObd
        val obd = numeroDeTexto(textoObd)
        val tablero = numeroDeTexto(kmActual)
        val vin = ultimoInforme?.vin ?: LiveSnapshot.SIN_DATO

        verificacionKm = when {
            obd == null -> s("km_obd_sin_dato")
            tablero == null -> s("km_tablero_sin_dato")
            else -> {
                val diferencia = kotlin.math.abs(obd - tablero)
                val estado = if (diferencia <= 50) s("km_coincide") else s("km_difiere")
                val detalle = s(
                    "km_resultado",
                    fmtCmp(obd),
                    fmtCmp(tablero),
                    fmtCmp(diferencia),
                    estado
                )
                bitacora.registrar(s("log_km_action"), listOf(vin), detalle)
                guardarBitacora()
                detalle
            }
        }
        refrescarPantalla()
    }

    // ---------- Comparación con valores de referencia ----------

    /** Acepta "2140", "2.140", "14,1" y "14.1" sin depender del teclado del usuario. */
    private fun numeroDeTexto(texto: String): Double? {
        val t = texto.trim()
        val coma = t.lastIndexOf(',')
        val punto = t.lastIndexOf('.')
        val normalizado = when {
            coma >= 0 && punto >= 0 ->
                if (coma > punto) t.replace(".", "").replace(',', '.') else t.replace(",", "")
            coma >= 0 -> t.replace(',', '.')
            punto >= 0 && t.length - punto == 4 -> t.replace(".", "")
            else -> t
        }
        return Regex("-?[0-9]+(?:\\.[0-9]+)?").find(normalizado)?.value?.toDoubleOrNull()
    }

    private fun fmtCmp(valor: Double): String =
        String.format(Locale("es", "ES"), "%.1f", valor)

    private fun comparaciones(snap: LiveSnapshot): List<Pair<String, Comparacion>> =
        snap.metrics.mapNotNull { metrica ->
            val referencia = referencias.valor(metrica.id) ?: return@mapNotNull null
            val valor = numeroDeTexto(metrica.value) ?: return@mapNotNull null
            metrica.id to ComparadorReferencia.comparar(
                metrica.id, valor, referencia, metrica.level
            )
        }

    private fun resumenComparacion(snap: LiveSnapshot): String {
        if (referencias.estaVacio()) return s("cmp_sin_ref")
        val lista = comparaciones(snap)
        if (lista.isEmpty()) return s("cmp_sin_valor")
        val fuera = lista.count { !it.second.dentro }
        return if (fuera == 0) {
            s("cmp_dentro", lista.size)
        } else {
            s("cmp_fuera", fuera, lista.size)
        }
    }

    private fun colorComparacion(snap: LiveSnapshot): Int {
        if (referencias.estaVacio()) return gris
        val lista = comparaciones(snap)
        return when {
            lista.isEmpty() -> gris
            lista.any { !it.second.dentro } -> amarillo
            else -> verde
        }
    }

    private fun pedirReferencias() {
        val ids = listOf("rpm", "speed", "coolant", "voltage", "load", "tps", "maf", "stft", "ltft")
        val campos = linkedMapOf<String, EditText>()
        val caja = ScrollView(this)
        val filas = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 12, 24, 12)
        }
        ids.forEach { id ->
            val metrica = ultimoSnap?.metrics?.firstOrNull { it.id == id }
            filas.addView(
                tv("${metrica?.label ?: id} · ${s("label_origen")}: ${metrica?.value ?: LiveSnapshot.SIN_DATO}", 13f, blanco),
                lp(8)
            )
            val campo = EditText(this).apply {
                hint = s("cmp_hint")
                setText(referencias.valor(id)?.let { fmtCmp(it) } ?: "")
                inputType = InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL or
                    InputType.TYPE_NUMBER_FLAG_SIGNED
                minHeight = 56
            }
            campos[id] = campo
            filas.addView(campo, lp(2))
        }
        caja.addView(filas)
        AlertDialog.Builder(this)
            .setTitle(s("cmp_titulo"))
            .setView(caja)
            .setPositiveButton(s("btn_guardar")) { _, _ ->
                campos.forEach { (id, campo) ->
                    val valor = numeroDeTexto(campo.text.toString())
                    if (valor == null) referencias.quitar(id) else referencias.poner(id, valor)
                }
                guardarReferencias()
                refrescarPantalla()
            }
            .setNeutralButton(s("cmp_borrar")) { _, _ ->
                referencias.limpiar()
                guardarReferencias()
                refrescarPantalla()
            }
            .setNegativeButton(s("clear_no"), null)
            .show()
    }

    private fun pedirReferenciaUnica(id: String, etiqueta: String) {
        pedirTexto(s("cmp_titulo") + " · $etiqueta", referencias.valor(id)?.let { fmtCmp(it) } ?: "") { texto ->
            val valor = numeroDeTexto(texto)
            if (valor == null) referencias.quitar(id) else referencias.poner(id, valor)
            guardarReferencias()
            refrescarPantalla()
        }
    }

    private fun dibujarBarra(vista: TextView, valor: Double?, min: Double, max: Double, color: Int) {
        val llenos = if (valor == null) {
            -1
        } else {
            (((valor - min) / (max - min)) * 10).toInt().coerceIn(0, 10)
        }
        vista.text = if (llenos < 0) {
            "▱".repeat(10)
        } else {
            "▰".repeat(llenos) + "▱".repeat(10 - llenos)
        }
        vista.setTextColor(color)
    }

    private fun leerYMostrar() {
        if (conectando || leyendo) return
        leyendo = true

        Thread {
            var snap: LiveSnapshot? = null
            var error: Exception? = null
            try {
                synchronized(bloqueo) {
                    val transporte = if (modoReal && transporteReal?.isConnected == true) {
                        transporteReal!!
                    } else {
                        SimulatedTransport(demoExtremo)
                    }
                    val origen = when (transporte) {
                        is BluetoothElm327Transport -> "BLUETOOTH"
                        is BleElm327Transport -> "BLE"
                        is WifiElm327Transport -> "WIFI"
                        else -> "SIMULADO"
                    }
                    snap = Mode01Reader(
                        transporte,
                        origen,
                        altitudGps,
                        umbrales.rendimiento,
                        ultimoInforme?.pidInfo
                    ).readLive()
                }
            } catch (e: Exception) {
                error = e
            } finally {
                leyendo = false
            }

            runOnUiThread {
                if (error != null) {
                    fallosConsecutivos++
                    val mensaje = error?.message ?: "sin respuesta OBD"
                    ultimaLecturaEstado = s("live_error") + " " + mensaje
                    vistaEstadoLectura?.text = ultimaLecturaEstado
                    vistaEstadoLectura?.setTextColor(rojo)
                    if (modoReal && fallosConsecutivos >= 3) {
                        desconectarAdaptador()
                        estadoConexion = s("status_error", mensaje)
                        refrescarPantalla()
                    }
                    return@runOnUiThread
                }

                fallosConsecutivos = 0
                val lectura = snap ?: return@runOnUiThread
                ultimoSnap = lectura
                actualizador?.invoke(lectura)
                val nivel = lectura.nivelGeneral()
                if (nivel != ultimoNivel) {
                    if (nivel != AlertLevel.UNKNOWN) voz.anunciar(lectura.aviso(), nivel)
                    ultimoNivel = nivel
                }
                if (grabando) {
                    registros.add(
                        lectura.origin + ";" + System.currentTimeMillis() + ";" +
                            lectura.resumen().replace('\n', '|')
                    )
                }
            }
        }.start()
    }

    private fun alternarAuto() {
        auto = !auto
        refrescarPantalla()
    }

    private fun cambiarFrecuencia() {
        frecuencia = if (frecuencia >= 5) 1 else frecuencia + 1
        refrescarPantalla()
    }

    private fun fmt(v: Double): String {
        val locale = Locale("es", "ES")
        return if (v % 1.0 == 0.0) {
            String.format(locale, "%,.0f", v)
        } else {
            String.format(locale, "%,.1f", v)
        }
    }

    private fun ajustarUmbral(clave: String) {
        when (clave) {
            "rpmWarn" -> umbrales.rpmWarn = ciclo(umbrales.rpmWarn, 3500.0, 6000.0, 250.0)
            "rpmCrit" -> umbrales.rpmCrit = ciclo(umbrales.rpmCrit, 5000.0, 8000.0, 250.0)
            "coolantWarn" -> umbrales.coolantWarn = ciclo(umbrales.coolantWarn, 90.0, 110.0, 2.0)
            "coolantCrit" -> umbrales.coolantCrit = ciclo(umbrales.coolantCrit, 100.0, 125.0, 2.0)
            "voltWarn" -> umbrales.voltWarn = ciclo(umbrales.voltWarn, 11.8, 13.5, 0.2)
            "voltCrit" -> umbrales.voltCrit = ciclo(umbrales.voltCrit, 10.5, 12.0, 0.2)
            "trimWarn" -> umbrales.trimWarn = ciclo(umbrales.trimWarn, 5.0, 20.0, 1.0)
            "trimCrit" -> umbrales.trimCrit = ciclo(umbrales.trimCrit, 10.0, 35.0, 1.0)
        }
        if (umbrales.rpmCrit <= umbrales.rpmWarn) umbrales.rpmCrit = umbrales.rpmWarn + 250
        if (umbrales.coolantCrit <= umbrales.coolantWarn) {
            umbrales.coolantCrit = umbrales.coolantWarn + 2
        }
        if (umbrales.voltCrit >= umbrales.voltWarn) umbrales.voltCrit = umbrales.voltWarn - 0.2
        if (umbrales.trimCrit <= umbrales.trimWarn) umbrales.trimCrit = umbrales.trimWarn + 1
        Umbrales.configurar(umbrales)
        guardarUmbrales()
        refrescarPantalla()
    }

    private fun ciclo(actual: Double, min: Double, max: Double, paso: Double): Double {
        val siguiente = actual + paso
        return if (siguiente > max) min else siguiente
    }

    private fun cambiarRendimiento() {
        umbrales.rendimiento = ciclo(umbrales.rendimiento, 0.20, 0.40, 0.02)
        Umbrales.configurar(umbrales)
        guardarUmbrales()
        refrescarPantalla()
    }

    private fun cargarUmbrales(prefs: android.content.SharedPreferences): UmbralConfig {
        val guardado = prefs.getString("umbrales", "").orEmpty()
        val valores = guardado.split(",").mapNotNull { it.toDoubleOrNull() }
        return if (valores.size == 9) {
            UmbralConfig(
                valores[0], valores[1], valores[2], valores[3], valores[4],
                valores[5], valores[6], valores[7], valores[8]
            )
        } else UmbralConfig()
    }

    private fun guardarUmbrales() {
        try {
            val c = umbrales
            getPreferences(MODE_PRIVATE).edit()
                .putString(
                    "umbrales",
                    listOf(
                        c.rpmWarn, c.rpmCrit, c.coolantWarn, c.coolantCrit, c.voltWarn,
                        c.voltCrit, c.trimWarn, c.trimCrit, c.rendimiento
                    ).joinToString(",")
                ).apply()
        } catch (e: Exception) {
            // Si falla el almacenamiento, los umbrales siguen activos en memoria.
        }
    }

    // ---------- Perfil del garaje y service ----------

    private fun garaje(): GarageProfile =
        Garages.lista.getOrNull(garageIndex) ?: Garages.lista.first()

    private fun guardarGaraje() {
        try {
            getPreferences(MODE_PRIVATE).edit()
                .putInt("garage_index", garageIndex)
                .putString("km_actual", kmActual)
                .putInt("km_servicio", kmServicio)
                .putString("fecha_servicio", fechaServicio)
                .apply()
        } catch (e: Exception) {
            // Preferencia local: la sesión actual conserva los valores en memoria.
        }
    }

    private fun metrica(id: String): String =
        ultimoSnap?.metrics?.firstOrNull { it.id == id }?.value ?: LiveSnapshot.SIN_DATO

    private fun estadoPid(pid: Int): String {
        val info = ultimoInforme?.pidInfo ?: return s("pid_sin_confirmar")
        return s(if (PidCatalog.soporta(pid, info.soportados)) "pid_si" else "pid_no")
    }

    private fun sensoresSoportados(): String =
        ultimoInforme?.pidInfo?.detalle?.takeIf { it.isNotBlank() }
            ?: LiveSnapshot.SIN_DATO

    private fun pedirTexto(
        titulo: String,
        valor: String,
        numerico: Boolean = false,
        alGuardar: (String) -> Unit
    ) {
        val campo = EditText(this).apply {
            setText(valor)
            inputType = if (numerico) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
            minHeight = 56
            textSize = 16f
        }
        AlertDialog.Builder(this)
            .setTitle(titulo)
            .setView(campo)
            .setPositiveButton(s("btn_guardar")) { _, _ -> alGuardar(campo.text.toString().trim()) }
            .setNegativeButton(s("clear_no"), null)
            .show()
    }

    private fun kmRestantes(): String {
        val actual = kmActual.toIntOrNull() ?: return LiveSnapshot.SIN_DATO
        val restantes = kmServicio + garaje().atfKm - actual
        return if (restantes < 0) s("km_vencidos", fmt((-restantes).toDouble()))
        else fmt(restantes.toDouble())
    }

    private fun mesesRestantes(): String {
        val partes = fechaServicio.split("-").mapNotNull { it.toIntOrNull() }
        if (partes.size != 3 || fechaServicio.isBlank()) return LiveSnapshot.SIN_DATO
        val inicio = Calendar.getInstance().apply {
            set(partes[0], partes[1] - 1, partes[2])
        }
        inicio.add(Calendar.MONTH, garaje().atfMeses)
        val dias = (inicio.timeInMillis - System.currentTimeMillis()) / 86_400_000L
        val meses = (dias / 30.44).toInt()
        return if (meses < 0) s("meses_vencidos", -meses) else meses.toString()
    }

    private fun registrarCambio() {
        val km = kmActual.toIntOrNull()
        if (km == null) {
            Toast.makeText(this, s("km_requerido"), Toast.LENGTH_LONG).show()
            return
        }
        kmServicio = km
        fechaServicio = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        guardarGaraje()
        bitacora.registrar(s("log_service_action"), listOf("km=$km"), "OK")
        guardarBitacora()
        Toast.makeText(this, s("cambio_registrado"), Toast.LENGTH_LONG).show()
        refrescarPantalla()
    }

    private fun nivelTexto(nivel: AlertLevel): String = when (nivel) {
        AlertLevel.OK -> s("nivel_ok")
        AlertLevel.WARN -> s("nivel_aviso")
        AlertLevel.CRIT -> s("nivel_critico")
        AlertLevel.UNKNOWN -> s("nivel_sin_dato")
    }

    private fun nombreModo(): String = when (modoConexion) {
        MODO_SPP -> s("conn_spp")
        MODO_BLE -> s("conn_ble")
        MODO_WIFI -> s("conn_wifi")
        else -> s("conn_auto")
    }

    private fun seleccionarModo(codigo: String) {
        guardarCamposWifi()
        modoConexion = codigo
        guardarConexion()
        estadoConexion = s("conn_mode_set", nombreModo())
        refrescarPantalla()
        Toast.makeText(this, estadoConexion, Toast.LENGTH_SHORT).show()
    }

    private fun guardarCamposWifi() {
        val host = wifiHostEdit?.text?.toString()?.trim().orEmpty()
        if (host.isNotEmpty()) wifiHost = host
        val puerto = wifiPortEdit?.text?.toString()?.trim()?.toIntOrNull()
        if (puerto != null && puerto in 1..65535) wifiPort = puerto
    }

    private fun guardarConexion() {
        guardarCamposWifi()
        try {
            getPreferences(MODE_PRIVATE).edit()
                .putString("modo_conexion", modoConexion)
                .putString("spp_mac", addrSeleccionada)
                .putString("ble_mac", addrBleSeleccionada)
                .putString("wifi_host", wifiHost)
                .putInt("wifi_port", wifiPort)
                .apply()
        } catch (e: Exception) {
            // La preferencia no es crítica: la sesión actual sigue usando los valores en memoria.
        }
    }

    private fun activarGps(solicitar: Boolean = false) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            if (solicitar) {
                requestPermissions(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                    gpsRequestCode
                )
            }
            return
        }
        try {
            locationManager?.removeUpdates(locationListener)
            locationManager?.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                2000L,
                5f,
                locationListener
            )
            if (solicitar) {
                Toast.makeText(this, s("gps_activado"), Toast.LENGTH_SHORT).show()
            }
        } catch (e: SecurityException) {
            if (solicitar) {
                Toast.makeText(this, s("status_error", "permiso GPS"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun asegurarPermisoBt(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val faltan = mutableListOf<String>()
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                faltan.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                faltan.add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (faltan.isNotEmpty()) {
                requestPermissions(faltan.toTypedArray(), btRequestCode)
                return false
            }
        }
        return true
    }

    private fun nombreDispositivo(dispositivo: BluetoothDevice): String = try {
        dispositivo.name ?: "ELM327"
    } catch (e: SecurityException) {
        "ELM327"
    }

    private fun esSpp(dispositivo: BluetoothDevice): Boolean =
        sppUuids[dispositivo.address] == true

    private fun esAudio(dispositivo: BluetoothDevice): Boolean = try {
        dispositivo.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
    } catch (e: SecurityException) {
        false
    }

    private fun tipoDispositivo(dispositivo: BluetoothDevice): String = when {
        esSpp(dispositivo) -> s("bt_type_spp")
        esAudio(dispositivo) -> s("bt_type_audio")
        else -> s("bt_type_unknown")
    }

    private fun consultarUuids(dispositivo: BluetoothDevice) {
        if (!uuidConsultados.add(dispositivo.address)) return
        try {
            val cached = dispositivo.uuids
            if (cached != null && cached.any { it.uuid == SPP_UUID }) {
                sppUuids[dispositivo.address] = true
            } else {
                dispositivo.fetchUuidsWithSdp()
            }
        } catch (e: Exception) {
            // Sin UUIDs no se descarta el dispositivo: la prueba ATZ decidirá.
        }
    }

    private fun spinnerDispositivos(): Spinner {
        val sp = Spinner(this)
        val nombres = if (dispositivos.isEmpty()) {
            listOf(s("bt_none"))
        } else {
            dispositivos.map {
                nombreDispositivo(it) + " · " + it.address + " · " + tipoDispositivo(it)
            }
        }
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, nombres)
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>,
                view: android.view.View?,
                position: Int,
                id: Long
            ) {
                addrSeleccionada = dispositivos.getOrNull(position)?.address
                guardarConexion()
            }

            override fun onNothingSelected(parent: AdapterView<*>) = Unit
        }
        btSpinner = sp
        return sp
    }

    private fun dispositivoSeleccionado(): BluetoothDevice? =
        btSpinner?.selectedItemPosition?.let { dispositivos.getOrNull(it) }
            ?: addrSeleccionada?.let { addr -> dispositivos.firstOrNull { it.address == addr } }

    private fun nombreBle(dispositivo: BluetoothDevice): String =
        nombresBle[dispositivo.address]
            ?: try {
                dispositivo.name ?: s("ble_unknown")
            } catch (e: SecurityException) {
                s("ble_unknown")
            }

    private fun esProbablePorNombre(nombre: String): Boolean {
        val texto = nombre.uppercase(Locale.ROOT)
        return listOf("OBD", "ELM", "BLT", "VLINK", "V-LINK", "VGATE", "CARPU")
            .any { texto.contains(it) }
    }

    private fun esProbableObdBle(dispositivo: BluetoothDevice): Boolean =
        esProbablePorNombre(nombreBle(dispositivo))

    private fun spinnerBle(): Spinner {
        val sp = Spinner(this)
        val nombres = if (bleDevices.isEmpty()) {
            listOf(s("ble_unknown"))
        } else {
            bleDevices.map { nombreBle(it) + " · " + it.address }
        }
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, nombres)
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>,
                view: android.view.View?,
                position: Int,
                id: Long
            ) {
                addrBleSeleccionada = bleDevices.getOrNull(position)?.address
                guardarConexion()
            }

            override fun onNothingSelected(parent: AdapterView<*>) = Unit
        }
        bleSpinner = sp
        val idx = bleDevices.indexOfFirst { it.address == addrBleSeleccionada }
        if (idx >= 0) sp.setSelection(idx)
        return sp
    }

    private fun dispositivoBleSeleccionado(): BluetoothDevice? =
        bleSpinner?.selectedItemPosition?.let { bleDevices.getOrNull(it) }
            ?: addrBleSeleccionada?.let { addr -> bleDevices.firstOrNull { it.address == addr } }

    private fun sincronizarBle(etiqueta: String) {
        val addr = dispositivoBleSeleccionado()?.address ?: addrBleSeleccionada
        bleDevices = bleDevices.sortedWith(
            compareBy<BluetoothDevice> { !esProbableObdBle(it) }
                .thenBy { nombreBle(it) }
        )
        estadoConexion = etiqueta + " " + bleDevices.size
        refrescarPantalla()
        val idx = bleDevices.indexOfFirst { it.address == addr }
        if (idx >= 0) {
            bleSpinner?.setSelection(idx)
            addrBleSeleccionada = addr
            guardarConexion()
        }
    }

    private fun escanearBle() {
        if (!asegurarPermisoBt()) {
            estadoConexion = s("bt_permission")
            refrescarPantalla()
            return
        }
        val scanner = BluetoothAdapter.getDefaultAdapter()?.bluetoothLeScanner
        if (scanner == null) {
            estadoConexion = s("ble_no_hw")
            refrescarPantalla()
            return
        }
        if (escaneandoBle) return
        escaneandoBle = true
        estadoConexion = s("ble_scanning")
        refrescarPantalla()
        val vistos = LinkedHashMap<String, BluetoothDevice>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val encontrado = result.device
                val nombre = result.scanRecord?.deviceName
                    ?: try {
                        encontrado.name
                    } catch (e: SecurityException) {
                        null
                    }
                if (!nombre.isNullOrBlank()) nombresBle[encontrado.address] = nombre
                if (!vistos.containsKey(encontrado.address) && !nombre.isNullOrBlank()) {
                    vistos[encontrado.address] = encontrado
                    bleDevices = vistos.values.toList()
                    runOnUiThread { sincronizarBle(s("ble_found")) }
                }
            }

            override fun onScanFailed(errorCode: Int) {
                escaneandoBle = false
                runOnUiThread {
                    estadoConexion = s("ble_scan_fail", errorCode)
                    refrescarPantalla()
                }
            }
        }
        try {
            scanner.startScan(callback)
        } catch (e: SecurityException) {
            escaneandoBle = false
            estadoConexion = s("bt_permission")
            refrescarPantalla()
            return
        }
        handler.postDelayed({
            try {
                scanner.stopScan(callback)
            } catch (e: Exception) {
                // El escáner pudo detenerse solo.
            }
            escaneandoBle = false
            runOnUiThread { sincronizarBle(s("ble_ready")) }
        }, 12000L)
    }

    private fun buscarBleSincronico(duracionMs: Long = 9000L): List<BluetoothDevice> {
        val scanner = BluetoothAdapter.getDefaultAdapter()?.bluetoothLeScanner ?: return emptyList()
        val encontrados = LinkedHashMap<String, BluetoothDevice>()
        val latch = CountDownLatch(1)
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val d = result.device
                val nombre = result.scanRecord?.deviceName
                    ?: try {
                        d.name
                    } catch (e: SecurityException) {
                        null
                    }
                if (!nombre.isNullOrBlank()) nombresBle[d.address] = nombre
                encontrados[d.address] = d
            }

            override fun onScanFailed(errorCode: Int) {
                latch.countDown()
            }
        }
        try {
            scanner.startScan(callback)
        } catch (e: SecurityException) {
            return emptyList()
        }
        handler.postDelayed({
            try {
                scanner.stopScan(callback)
            } catch (e: Exception) {
                // El escáner pudo detenerse solo.
            }
            latch.countDown()
        }, duracionMs)
        try {
            latch.await(duracionMs + 2000L, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        return encontrados.values.toList()
    }

    private fun sincronizarLista(etiqueta: String) {
        val addr = dispositivoSeleccionado()?.address ?: addrSeleccionada

        dispositivos = dispositivosVistos.values
            .filter { !esAudio(it) }
            .sortedWith(
                compareBy<BluetoothDevice> { !esSpp(it) }
                    .thenBy { nombreDispositivo(it) }
            )

        estadoConexion = etiqueta + " " + dispositivos.size
        refrescarPantalla()

        val idx = dispositivos.indexOfFirst { it.address == addr }
        if (idx >= 0) {
            btSpinner?.setSelection(idx)
            addrSeleccionada = addr
            guardarConexion()
        }
    }

    private fun iniciarBusquedaBt(adapter: BluetoothAdapter) {
        if (escaneandoBt) return
        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            escaneandoBt = adapter.startDiscovery()
            if (escaneandoBt) {
                estadoConexion = s("bt_scanning") + " " + dispositivos.size
                refrescarPantalla()
            }
        } catch (e: SecurityException) {
            estadoConexion = s("bt_permission")
            refrescarPantalla()
        }
    }

    private fun actualizarDispositivos(buscar: Boolean = true) {
        if (!asegurarPermisoBt()) {
            estadoConexion = s("bt_permission")
            refrescarPantalla()
            return
        }
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null || !adapter.isEnabled) {
            estadoConexion = s("bt_disabled")
            refrescarPantalla()
            return
        }
        dispositivosVistos.clear()
        try {
            adapter.bondedDevices.forEach {
                dispositivosVistos[it.address] = it
                consultarUuids(it)
            }
        } catch (e: SecurityException) {
            estadoConexion = s("bt_permission")
            refrescarPantalla()
            return
        }
        sincronizarLista(s("bt_ready"))
        if (buscar) iniciarBusquedaBt(adapter)
    }

    private fun mostrarDiagnosticoBt() {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        val connectOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val scanOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val locationOk = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val vinculados = try {
            adapter?.bondedDevices?.size ?: -1
        } catch (e: SecurityException) {
            -2
        }
        val seleccionado = dispositivoSeleccionado()?.let {
            nombreDispositivo(it) + " · " + it.address + " · " + tipoDispositivo(it)
        } ?: s("status_no_bt")

        val texto = buildString {
            append(s("diag_mode")).append(": ").append(nombreModo()).append('\n')
            append(s("diag_wifi")).append(": ").append(wifiHost).append(':').append(wifiPort).append('\n')
            append(s("diag_ble")).append(": ").append(bleDevices.size).append('\n')
            append("Bluetooth: ").append(if (adapter != null) "OK" else "NO").append('\n')
            append("Activo: ").append(if (adapter?.isEnabled == true) "OK" else "NO").append('\n')
            append("Permiso CONNECT: ").append(if (connectOk) "OK" else "NO").append('\n')
            append("Permiso SCAN: ").append(if (scanOk) "OK" else "NO").append('\n')
            append("Permiso Ubicación: ").append(if (locationOk) "OK" else "NO").append('\n')
            append(s("diag_vinculados")).append(": ").append(vinculados).append('\n')
            append(s("diag_lista")).append(": ").append(dispositivos.size).append('\n')
            append("Descubriendo: ").append(if (adapter?.isDiscovering == true) "OK" else "NO").append('\n')
            append("Escaneando app: ").append(if (escaneandoBt) "OK" else "NO").append('\n')
            append("Conectando: ").append(if (conectando) "OK" else "NO").append('\n')
            append("Modo real: ").append(if (modoReal) "OK" else "NO").append('\n')
            append(s("diag_seleccionado")).append(": ").append(seleccionado).append('\n')
            append(s("diag_estado")).append(": ").append(estadoConexion).append('\n')
            append(s("diag_atz")).append(": ")
                .append(ultimoErrorAtz.ifBlank { "—" })
        }
        AlertDialog.Builder(this)
            .setTitle(s("diag_title_full"))
            .setMessage(texto)
            .setPositiveButton(getString(android.R.string.ok), null)
            .show()
    }

    private fun conectarAdaptador() {
        if (conectando) return
        when (modoConexion) {
            MODO_WIFI -> conectarWifi()
            MODO_BLE -> conectarBle()
            MODO_SPP -> conectarSpp()
            else -> conectarAuto()
        }
    }

    private fun enviarInit(transporte: ObdTransport, comando: String): String =
        when (transporte) {
            is BluetoothElm327Transport -> transporte.send(comando, 3000L)
            is BleElm327Transport -> transporte.send(comando, 3000L)
            is WifiElm327Transport -> transporte.send(comando, 3000L)
            else -> transporte.send(comando)
        }

    private fun validarATZ(transporte: ObdTransport) {
        val id = enviarInit(transporte, "ATZ")
            .replace('\r', ' ')
            .replace('\n', ' ')
            .trim()
        if (id.isBlank() || (id.contains("ERROR", true) && !id.contains("ELM327", true))) {
            throw ObdException(id.ifBlank { "sin respuesta ATZ" })
        }
        enviarInit(transporte, "ATE0")
        enviarInit(transporte, "ATL0")
        enviarInit(transporte, "ATS0")
        enviarInit(transporte, "ATH0")
        enviarInit(transporte, "ATSP0")
    }

    private fun instalarTransporte(transporte: ObdTransport, etiqueta: String) {
        synchronized(bloqueo) {
            transporteReal?.close()
            transporteReal = transporte
            modoReal = true
        }
        ultimoErrorAtz = ""
        runOnUiThread {
            estadoConexion = etiqueta + " · " + s("status_connected")
            refrescarPantalla()
            Toast.makeText(this, estadoConexion, Toast.LENGTH_SHORT).show()
        }
    }

    private fun fallarConexion(transporte: ObdTransport?, error: Exception, modo: String) {
        transporte?.close()
        ultimoErrorAtz = error.message ?: error::class.java.simpleName
        runOnUiThread {
            estadoConexion = modo + " · " + s("conn_fail") + " " + ultimoErrorAtz
            refrescarPantalla()
            Toast.makeText(this, estadoConexion, Toast.LENGTH_LONG).show()
        }
    }

    private fun candidatosSpp(): List<BluetoothDevice> {
        val mapa = LinkedHashMap<String, BluetoothDevice>()
        dispositivos.forEach { mapa[it.address] = it }
        try {
            BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.forEach {
                mapa[it.address] = it
            }
        } catch (e: SecurityException) {
            // Sin permiso no hay vinculados que añadir.
        }
        val limpios = mapa.values.filter { !esAudio(it) }
        val elegido = addrSeleccionada?.let { addr -> limpios.firstOrNull { it.address == addr } }
        return if (elegido == null) {
            limpios
        } else {
            listOf(elegido) + limpios.filter { it.address != elegido.address }
        }
    }

    private fun probarSpp(dispositivo: BluetoothDevice): ObdTransport {
        val temporal = BluetoothElm327Transport(dispositivo)
        try {
            temporal.open()
            validarATZ(temporal)
            return temporal
        } catch (e: Exception) {
            temporal.close()
            throw e
        }
    }

    private fun conectarSpp() {
        if (!asegurarPermisoBt()) return
        val dispositivo = dispositivoSeleccionado() ?: candidatosSpp().firstOrNull()
        if (dispositivo == null) {
            estadoConexion = s("conn_no_spp")
            refrescarPantalla()
            Toast.makeText(this, estadoConexion, Toast.LENGTH_LONG).show()
            return
        }
        if (esAudio(dispositivo)) {
            estadoConexion = s("bt_no_spp")
            refrescarPantalla()
            return
        }
        conectando = true
        val etiquetaOk = s("bt_ok") + " " + nombreDispositivo(dispositivo)
        val etiquetaModo = nombreModo()
        estadoConexion = s("conn_trying_spp")
        refrescarPantalla()

        Thread {
            var temporal: ObdTransport? = null
            try {
                temporal = probarSpp(dispositivo)
                instalarTransporte(temporal, etiquetaOk)
            } catch (e: Exception) {
                fallarConexion(temporal, e, etiquetaModo)
            } finally {
                conectando = false
            }
        }.start()
    }

    private fun conectarBle() {
        if (!asegurarPermisoBt()) return
        conectando = true
        val etiquetaOk = s("ble_ok")
        val etiquetaModo = nombreModo()
        val mensajeSinDispositivo = s("ble_none")
        estadoConexion = s("conn_trying_ble")
        refrescarPantalla()

        Thread {
            var temporal: ObdTransport? = null
            try {
                var dispositivo = dispositivoBleSeleccionado() ?: bleDevices.firstOrNull()
                if (dispositivo == null) {
                    bleDevices = buscarBleSincronico()
                    dispositivo = bleDevices.firstOrNull { esProbableObdBle(it) }
                        ?: bleDevices.firstOrNull()
                }
                if (dispositivo == null) throw ObdException(mensajeSinDispositivo)
                val nombre = nombreBle(dispositivo)
                addrBleSeleccionada = dispositivo.address
                runOnUiThread { sincronizarBle(s("ble_ready")) }
                temporal = BleElm327Transport(this, dispositivo)
                temporal.open()
                validarATZ(temporal)
                instalarTransporte(temporal, "$etiquetaOk $nombre")
            } catch (e: Exception) {
                fallarConexion(temporal, e, etiquetaModo)
            } finally {
                conectando = false
            }
        }.start()
    }

    private fun conectarWifi() {
        guardarCamposWifi()
        guardarConexion()
        if (wifiHost.isBlank()) {
            estadoConexion = s("conn_fail") + " " + s("wifi_ip_hint")
            refrescarPantalla()
            return
        }
        conectando = true
        val host = wifiHost
        val puerto = wifiPort
        val etiquetaOk = s("wifi_ok")
        val etiquetaModo = nombreModo()
        estadoConexion = s("conn_trying_wifi")
        refrescarPantalla()

        Thread {
            var temporal: ObdTransport? = null
            try {
                temporal = WifiElm327Transport(host, puerto)
                temporal.open()
                validarATZ(temporal)
                instalarTransporte(temporal, "$etiquetaOk $host:$puerto")
            } catch (e: Exception) {
                fallarConexion(temporal, e, etiquetaModo)
            } finally {
                conectando = false
            }
        }.start()
    }

    private fun conectarAuto() {
        if (!asegurarPermisoBt()) {
            estadoConexion = s("bt_permission")
            refrescarPantalla()
            return
        }
        conectando = true
        val etiquetaSpp = s("bt_ok")
        val etiquetaBle = s("ble_ok")
        val etiquetaWifi = s("wifi_ok")
        val mensajeFinal = s("conn_all_fail")
        val host = wifiHost
        val puerto = wifiPort
        estadoConexion = s("conn_trying_auto")
        refrescarPantalla()

        Thread {
            val errores = mutableListOf<String>()
            var conectado = false

            for (dispositivo in candidatosSpp()) {
                var temporal: ObdTransport? = null
                try {
                    val nombre = nombreDispositivo(dispositivo)
                    temporal = probarSpp(dispositivo)
                    instalarTransporte(temporal, "$etiquetaSpp $nombre")
                    conectado = true
                    break
                } catch (e: Exception) {
                    temporal?.close()
                    errores.add("SPP " + nombreDispositivo(dispositivo) + ": " +
                        (e.message ?: e::class.java.simpleName))
                }
            }

            if (!conectado) {
                val candidatos = dispositivoBleSeleccionado()?.let { listOf(it) }
                    ?: bleDevices.takeIf { it.isNotEmpty() }
                    ?: buscarBleSincronico()
                val ordenados = candidatos.sortedBy {
                    if (esProbablePorNombre(nombresBle[it.address] ?: "")) 0 else 1
                }
                for (dispositivo in ordenados) {
                    var temporal: ObdTransport? = null
                    try {
                        val nombre = nombreBle(dispositivo)
                        temporal = BleElm327Transport(this, dispositivo)
                        temporal.open()
                        validarATZ(temporal)
                        addrBleSeleccionada = dispositivo.address
                        instalarTransporte(temporal, "$etiquetaBle $nombre")
                        conectado = true
                        break
                    } catch (e: Exception) {
                        temporal?.close()
                        errores.add("BLE " + nombreBle(dispositivo) + ": " +
                            (e.message ?: e::class.java.simpleName))
                    }
                }
            }

            if (!conectado) {
                var temporal: ObdTransport? = null
                try {
                    temporal = WifiElm327Transport(host, puerto)
                    temporal.open()
                    validarATZ(temporal)
                    instalarTransporte(temporal, "$etiquetaWifi $host:$puerto")
                    conectado = true
                } catch (e: Exception) {
                    temporal?.close()
                    errores.add("WiFi $host:$puerto: " +
                        (e.message ?: e::class.java.simpleName))
                }
            }

            if (!conectado) {
                val detalle = errores.joinToString(" | ").ifBlank { "sin candidatos" }
                ultimoErrorAtz = detalle
                runOnUiThread {
                    estadoConexion = "$mensajeFinal $detalle"
                    refrescarPantalla()
                    Toast.makeText(this, estadoConexion, Toast.LENGTH_LONG).show()
                }
            }
            conectando = false
        }.start()
    }

    private fun desconectarAdaptador() {
        synchronized(bloqueo) {
            transporteReal?.close()
            transporteReal = null
            modoReal = false
        }
        estadoConexion = s("status_demo2")
        refrescarPantalla()
    }

    // ---------- Diagnóstico y operaciones sensibles ----------

    private fun escanear(real: Boolean) {
        if (real && !modoReal) {
            estadoConexion = s("status_no_bt")
            refrescarPantalla()
            return
        }
        estadoScan = s("status_scanning")
        refrescarPantalla()

        Thread {
            try {
                val transporte: ObdTransport = if (real) {
                    synchronized(bloqueo) {
                        transporteReal ?: throw ObdException("Adaptador desconectado")
                    }
                } else {
                    SimulatedTransport(demoExtremo)
                }
                val informe = synchronized(bloqueo) {
                    Elm327Protocol(transporte).fullScan(closeTransport = !real)
                }
                ultimoInforme = informe
                estadoScan = s("status_scan_done")
            } catch (e: Exception) {
                ultimoInforme = null
                estadoScan = s("status_error", e.message ?: e::class.java.simpleName)
            }
            runOnUiThread { refrescarPantalla() }
        }.start()
    }

    private fun confirmarBorrado() {
        val codigos = ultimosCodigos().joinToString(" · ")
            .ifBlank { s("sin_codigos") }
        AlertDialog.Builder(this)
            .setTitle(s("clear_confirm_title"))
            .setMessage(s("clear_confirm_dyn", codigos) + "\n" + s("note_clear"))
            .setPositiveButton(s("clear_yes")) { _, _ -> ejecutarBorrado() }
            .setNegativeButton(s("clear_no"), null)
            .show()
    }

    private fun ejecutarBorrado() {
        val real = synchronized(bloqueo) { modoReal && transporteReal != null }
        val codigos = ultimosCodigos()

        Thread {
            var resultado = "ERROR"
            var codigosDespues: List<com.silviaobd2.obd.Dtc>? = null
            var transporteDemo: SimulatedTransport? = null
            try {
                val transporte: ObdTransport = if (real) {
                    synchronized(bloqueo) {
                        transporteReal ?: throw ObdException("Adaptador desconectado")
                    }
                } else {
                    SimulatedTransport(demoExtremo).also { transporteDemo = it }
                }
                resultado = synchronized(bloqueo) {
                    val protocolo = Elm327Protocol(transporte)
                    protocolo.initialize()
                    val confirmado = protocolo.clearDtc()
                    codigosDespues = try {
                        protocolo.readAllDtc()
                    } catch (e: Exception) {
                        null
                    }
                    if (confirmado) "OK" else "SIN CONFIRMACIÓN"
                }
            } catch (e: Exception) {
                resultado = e.message ?: e::class.java.simpleName
            } finally {
                transporteDemo?.close()
            }
            bitacora.registrar(s("log_clear_action"), codigos, resultado)
            guardarBitacora()
            runOnUiThread {
                codigosDespues?.let { nuevos ->
                    ultimoInforme = ultimoInforme?.copy(dtcs = nuevos)
                }
                if (resultado == "OK") {
                    estadoScan = resultado
                } else {
                    estadoScan = s("status_error", resultado)
                }
                refrescarPantalla()
                voz.anunciar(resultado, AlertLevel.UNKNOWN)
            }
        }.start()
    }

    private fun ultimosCodigos(): List<String> =
        ultimoInforme?.dtcs?.map { it.code }.orEmpty()

    private fun alternarBitacora() {
        AlertDialog.Builder(this)
            .setTitle(s("btn_log2"))
            .setMessage(bitacora.formato())
            .setPositiveButton(s("btn_back"), null)
            .show()
    }

    private fun guardarBitacora() {
        try {
            getPreferences(MODE_PRIVATE).edit()
                .putString("bitacora", bitacora.serializar())
                .apply()
        } catch (e: Exception) {
            // La bitácora es local; si falla el almacenamiento, se mantiene en memoria.
        }
    }

    private fun guardarHistorial() {
        try {
            getPreferences(MODE_PRIVATE).edit()
                .putString("soluciones", historial.serializar())
                .apply()
        } catch (e: Exception) {
            // El historial se mantiene en memoria si falla el almacenamiento local.
        }
    }

    private fun guardarReferencias() {
        try {
            getPreferences(MODE_PRIVATE).edit()
                .putString("referencias", referencias.serializar())
                .apply()
        } catch (e: Exception) {
            // Las referencias se mantienen en memoria si falla el almacenamiento local.
        }
    }

    private fun cargarMarcas(prefs: android.content.SharedPreferences) {
        causasMarcadas.clear()
        prefs.getString("causas_marcadas", "").orEmpty()
            .split(";").filter { it.isNotBlank() }.forEach { causasMarcadas.add(it) }
        inyResultados.clear()
        prefs.getString("iny_resultados", "").orEmpty()
            .split(";").filter { it.isNotBlank() }.forEach { parte ->
                val valores = parte.split(":", limit = 2)
                val estado = valores.getOrNull(1)?.toIntOrNull()
                if (estado != null) inyResultados[valores[0]] = estado
            }
    }

    private fun guardarMarcas() {
        try {
            getPreferences(MODE_PRIVATE).edit()
                .putString("causas_marcadas", causasMarcadas.joinToString(";"))
                .putString(
                    "iny_resultados",
                    inyResultados.map { "${it.key}:${it.value}" }.joinToString(";")
                )
                .apply()
        } catch (e: Exception) {
            // Las marcas se conservan en memoria durante la sesión.
        }
    }

    private fun recursosStringArray(nombre: String): Array<String> {
        val id = resources.getIdentifier(nombre, "array", packageName)
        return if (id != 0) resources.getStringArray(id) else emptyArray()
    }

    private fun registrarPruebaInyectores() {
        val resumen = recursosStringArray("iny_pasos").mapIndexed { indice, _ ->
            val estado = inyResultados[indice.toString()] ?: 0
            "${indice + 1}=" + when (estado) {
                1 -> "OK"
                2 -> "REVISAR"
                else -> "—"
            }
        }.joinToString(" · ")
        val codigos = ultimosCodigos().filter {
            it.startsWith("P03") || it.startsWith("P017")
        }
        bitacora.registrar(s("log_iny_action"), codigos, resumen)
        guardarBitacora()
        Toast.makeText(this, s("iny_registrado"), Toast.LENGTH_LONG).show()
        refrescarPantalla()
    }

    private fun guardarSolucion(codigo: String, resuelto: Boolean) {
        val causas = DtcCatalog.causas(codigo).filter {
            causasMarcadas.contains("$codigo|$it")
        }
        val resultado = s(if (resuelto) "sol_resuelto" else "sol_pendiente")
        historial.registrar(codigo, causas, resultado)
        bitacora.registrar(
            s("log_solucion_action"),
            listOf(codigo),
            causas.joinToString(" + ").ifBlank { "—" } + " → " + resultado
        )
        guardarHistorial()
        guardarBitacora()
        refrescarPantalla()
        voz.anunciar(resultado, AlertLevel.UNKNOWN)
    }

    private fun mostrarHistorial(codigo: String?) {
        AlertDialog.Builder(this)
            .setTitle(s("btn_historial_soluciones"))
            .setMessage(historial.formato(codigo, s("sol_sin_historial")))
            .setPositiveButton(s("btn_back"), null)
            .show()
    }

    private fun guardarGrabacion() {
        if (registros.isEmpty()) return
        try {
            val dir = getExternalFilesDir("silvia") ?: return
            val archivo = File(dir, "registro.csv")
            archivo.writeText(
                "origen;timestamp;resumen\n" + registros.joinToString("\n"),
                Charsets.UTF_8
            )
            rutaGrabacion = archivo.absolutePath
        } catch (e: Exception) {
            rutaGrabacion = s("status_error", e.message ?: e::class.java.simpleName)
        }
    }

    private fun compartirInforme() {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Silvia OBD2 · informe")
                putExtra(Intent.EXTRA_TEXT, formatearInforme())
            }
            startActivity(Intent.createChooser(intent, s("btn_share")))
        } catch (e: Exception) {
            Toast.makeText(this, s("status_error", e.message ?: "sin app"), Toast.LENGTH_LONG).show()
        }
    }

    private fun formatearInforme(): String {
        val p = Profiles.SENTRA_2011
        val sb = StringBuilder()
        sb.append(s("informe_titulo", s("screen_informe"))).append('\n')
        sb.append("${s("label_perfil")}: ${p.nombre}\n")
        sb.append("${s("label_vin")}: ${ultimoInforme?.vin ?: LiveSnapshot.SIN_DATO}\n\n")
        val informe = ultimoInforme
        if (informe == null) {
            sb.append(s("status_no_report")).append('\n')
        } else {
            sb.append(formatearReporte(informe)).append("\n\n")
        }
        sb.append(s("informe_bitacora")).append('\n').append(bitacora.formato()).append('\n')
        sb.append(s("note_ev"))
        return sb.toString()
    }

    private fun formatearReporte(informe: DiagnosticReport): String {
        val sb = StringBuilder()
        if (informe.dtcs.isEmpty()) {
            sb.append(s("dtc_sin_datos")).append('\n')
        } else {
            informe.dtcs.forEach { sb.append("• ${it.code} · ${it.description} [${it.status}]\n") }
        }
        val f = informe.freezeFrame
        sb.append("\nFreeze frame: ")
        if (f == null) {
            sb.append(LiveSnapshot.SIN_DATO)
        } else {
            sb.append("RPM ${f.rpm ?: "—"} · ${f.speedKph ?: "—"} km/h · ")
            sb.append("agua ${f.coolantC ?: "—"} °C · carga ${f.loadPct ?: "—"} %\n")
            sb.append("TPS ${f.tpsPct ?: "—"} % · nivel ${f.fuelPct ?: "—"} % · ${f.voltage ?: "—"} V")
        }
        sb.append("\n\nMode 06 · misfire: ")
        val cilindros = informe.mode06.filter { it.mid == 1 && it.tid in 1..4 }
        if (cilindros.isEmpty()) sb.append(LiveSnapshot.SIN_DATO)
        else cilindros.forEach { sb.append("C${it.tid}=${it.value} ") }
        return sb.toString()
    }

    // ---------- Helpers de UI ----------

    /** Marco de reloj digital: número monoespaciado, etiqueta y unidad. */
    private fun relojDigital(
        padre: LinearLayout,
        etiqueta: String,
        unidad: String,
        tamano: Float
    ): TextView {
        val marco = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(panel)
                setStroke(2, gris)
                cornerRadius = 14f
            }
            setPadding(10, 10, 10, 10)
        }
        marco.addView(tv(etiqueta, 10f, gris, true).apply { gravity = Gravity.CENTER })
        val valor = tv("---", tamano, verde, true).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.MONOSPACE
            includeFontPadding = false
        }
        marco.addView(valor, lp(6))
        marco.addView(tv(unidad, 10f, gris, true).apply { gravity = Gravity.CENTER }, lp(2))
        padre.addView(marco, lp(0))
        return valor
    }

    private fun digitos(valor: Double?, cantidad: Int): String {
        if (valor == null) return "-".repeat(cantidad)
        val tope = if (cantidad == 4) 9999 else 999
        return String.format(
            Locale.ROOT, "%0" + cantidad + "d", valor.toInt().coerceIn(0, tope)
        )
    }

    private fun decimal(valor: Double?): String =
        if (valor == null) "--,-" else String.format(Locale("es", "ES"), "%.1f", valor)

    private fun colorMetrico(snap: LiveSnapshot, id: String): Int =
        when (snap.metrics.firstOrNull { it.id == id }?.level) {
            AlertLevel.CRIT -> rojo
            AlertLevel.WARN -> amarillo
            AlertLevel.OK -> verde
            else -> gris
        }

    private fun actualizarFilasMetricas(
        filas: MutableMap<String, TextView>,
        padre: LinearLayout,
        snap: LiveSnapshot,
        conFuente: Boolean
    ) {
        if (filas.isEmpty()) {
            snap.metrics.forEach { metrica ->
                val vista = tv("", 13f, gris, true)
                vista.typeface = Typeface.MONOSPACE
                vista.setOnClickListener { pedirReferenciaUnica(metrica.id, metrica.label) }
                padre.addView(vista, lp(4))
                filas[metrica.id] = vista
            }
        }
        snap.metrics.forEach { metrica ->
            val vista = filas[metrica.id] ?: return@forEach
            val estado = nivelTexto(metrica.level)
            val base = if (conFuente) {
                "${metrica.label.padEnd(16)} ${metrica.value.padEnd(22)} " +
                    "${metrica.source} · $estado"
            } else {
                "${metrica.label.padEnd(16)} ${metrica.value.padEnd(22)} $estado"
            }
            val referencia = referencias.valor(metrica.id)
            val valorSilvia = numeroDeTexto(metrica.value)
            val cmp = if (referencia != null && valorSilvia != null) {
                ComparadorReferencia.comparar(metrica.id, valorSilvia, referencia, metrica.level)
            } else null
            val textoCmp = when {
                referencia == null -> ""
                cmp == null -> " · " + s("cmp_sin_valor")
                else -> " · " + s(
                    "cmp_fila",
                    fmtCmp(referencia!!),
                    (if (cmp.delta >= 0) "+" else "") + fmtCmp(cmp.delta),
                    s(if (cmp.dentro) "cmp_estado_dentro" else "cmp_estado_fuera")
                )
            }
            vista.text = base + textoCmp
            vista.setTextColor(when {
                cmp != null && !cmp.dentro ->
                    if (kotlin.math.abs(cmp.delta) > cmp.tolerancia * 2) rojo else amarillo
                else -> when (metrica.level) {
                    AlertLevel.CRIT -> rojo
                    AlertLevel.WARN -> amarillo
                    AlertLevel.OK -> verde
                    AlertLevel.UNKNOWN -> gris
                }
            })
        }
    }

    private fun tv(
        texto: String,
        size: Float = 14f,
        color: Int = blanco,
        negrita: Boolean = false
    ): TextView = TextView(this).apply {
        this.text = texto
        textSize = size
        setTextColor(color)
        if (negrita) setTypeface(typeface, Typeface.BOLD)
    }

    private fun boton(
        texto: String,
        onClick: () -> Unit,
        fondoBoton: Int? = null,
        colorTexto: Int = blanco
    ): Button = Button(this).apply {
        this.text = texto
        textSize = 16f
        isAllCaps = false
        minHeight = 56
        if (fondoBoton != null) {
            setBackgroundColor(fondoBoton)
            setTextColor(colorTexto)
        }
        setOnClickListener { onClick() }
    }

    private fun tarjeta(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(panel)
        setPadding(18, 16, 18, 16)
    }

    private fun lp(top: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, top, 0, 0) }

    private fun agregar(
        texto: String,
        size: Float = 14f,
        color: Int = blanco,
        negrita: Boolean = false,
        top: Int = 6
    ): TextView {
        val vista = tv(texto, size, color, negrita)
        contenedor.addView(vista, lp(top))
        return vista
    }

    private fun agregarBoton(
        texto: String,
        onClick: () -> Unit,
        fondoBoton: Int? = null,
        colorTexto: Int = blanco,
        top: Int = 8
    ): Button {
        val vista = boton(texto, onClick, fondoBoton, colorTexto)
        contenedor.addView(vista, lp(top))
        return vista
    }
}
