package com.silviaobd2

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import com.silviaobd2.obd.AlertLevel
import com.silviaobd2.obd.Bitacora
import com.silviaobd2.obd.BluetoothElm327Transport
import com.silviaobd2.obd.DiagnosticReport
import com.silviaobd2.obd.Elm327Protocol
import com.silviaobd2.obd.Mode01Reader
import com.silviaobd2.obd.ObdTransport
import com.silviaobd2.obd.Profiles
import com.silviaobd2.obd.SimulatedTransport
import com.silviaobd2.voice.VoiceAlerts

/**
 * Scaffold ejecutable: interfaz propia, actualización automática y avisos por color.
 * Los datos son SIMULADOS; el núcleo ELM327 se implementará en la siguiente capa.
 */
class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var auto = true
    private var frecuencia = 2 // Hz, configurable entre 1 y 5

    private lateinit var datos: TextView
    private lateinit var aviso: TextView
    private lateinit var btnAuto: Button
    private lateinit var btnFreq: Button
    private lateinit var diagStatus: TextView
    private lateinit var diagResult: TextView
    private lateinit var btStatus: TextView
    private lateinit var btSpinner: Spinner
    private lateinit var btnClear: Button
    private lateinit var btnLog: Button
    private lateinit var logText: TextView
    private lateinit var voz: VoiceAlerts
    private lateinit var bitacora: Bitacora
    private var logVisible = false
    private var ultimoNivel: AlertLevel? = null
    private var dispositivos: List<BluetoothDevice> = emptyList()
    private val btRequestCode = 1001

    private val verde = Color.parseColor("#39FF14")
    private val amarillo = Color.parseColor("#FFD400")
    private val rojo = Color.parseColor("#FF2D2D")
    private val gris = Color.parseColor("#9AA0A6")
    private val blanco = Color.parseColor("#FFFFFF")
    private val fondo = Color.parseColor("#0B0B0C")
    private val panel = Color.parseColor("#141518")

    private val tick = object : Runnable {
        override fun run() {
            if (auto) actualizarEnVivo()
            handler.postDelayed(this, 1000L / frecuencia)
        }
    }

    /** Los valores vienen del decodificador Mode 01, no de cadenas escritas a mano. */
    private fun actualizarEnVivo() {
        try {
            val snap = Mode01Reader(SimulatedTransport()).readLive()
            val nivel = snap.nivelGeneral()
            val color = when (nivel) {
                AlertLevel.CRIT -> rojo
                AlertLevel.WARN -> amarillo
                AlertLevel.OK -> verde
                AlertLevel.UNKNOWN -> gris
            }
            datos.text = snap.resumen()
            datos.setTextColor(color)
            aviso.text = snap.aviso()
            aviso.setTextColor(color)

            if (nivel != ultimoNivel) {
                if (nivel != AlertLevel.UNKNOWN) voz.anunciar(snap.aviso(), nivel)
                ultimoNivel = nivel
            }
        } catch (e: Exception) {
            datos.text = getString(R.string.live_error) + " " +
                (e.message ?: e::class.java.simpleName)
            datos.setTextColor(gris)
            aviso.text = ""
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voz = VoiceAlerts(this)
        val guardado = getPreferences(MODE_PRIVATE).getString("bitacora", "").orEmpty()
        bitacora = Bitacora(guardado)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(fondo)
            setPadding(28, 32, 28, 28)
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(fondo)
            addView(
                root,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        root.addView(
            TextView(this).apply {
                text = getString(R.string.app_name)
                textSize = 26f
                setTextColor(verde)
                gravity = Gravity.CENTER
            },
            lp()
        )
        root.addView(
            TextView(this).apply {
                text = getString(R.string.subtitle)
                textSize = 12f
                setTextColor(gris)
                gravity = Gravity.CENTER
            },
            lp()
        )
        root.addView(
            TextView(this).apply {
                text = getString(R.string.status_demo)
                textSize = 13f
                setTextColor(amarillo)
                gravity = Gravity.CENTER
            },
            lp(top = 18)
        )

        val tarjetaDatos = tarjeta().apply {
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.live_title)
                textSize = 15f
                setTextColor(blanco)
            })
            datos = TextView(this@MainActivity).apply {
                text = getString(R.string.live_wait)
                textSize = 13f
                setTextColor(verde)
                setPadding(0, 10, 0, 0)
            }
            addView(datos)
            aviso = TextView(this@MainActivity).apply {
                text = ""
                textSize = 12f
                setTextColor(verde)
                setPadding(0, 10, 0, 0)
            }
            addView(aviso)
        }
        root.addView(tarjetaDatos, lp(top = 16))

        btnAuto = Button(this).apply {
            text = getString(R.string.auto_on)
            setTextColor(verde)
            setOnClickListener {
                auto = !auto
                text = if (auto) getString(R.string.auto_on) else getString(R.string.auto_off)
            }
        }
        root.addView(btnAuto, lp(top = 14))

        btnFreq = Button(this).apply {
            text = getString(R.string.freq, frecuencia)
            setTextColor(gris)
            setOnClickListener {
                frecuencia = if (frecuencia >= 5) 1 else frecuencia + 1
                text = getString(R.string.freq, frecuencia)
            }
        }
        root.addView(btnFreq, lp(top = 8))

        root.addView(
            Button(this).apply {
                text = getString(R.string.scan_demo)
                setBackgroundColor(verde)
                setTextColor(fondo)
                setOnClickListener {
                    auto = false
                    btnAuto.text = getString(R.string.auto_off)
                    datos.text = "P0301 · URGENTE · encendido C1\nP0171 · REVISAR · mezcla pobre B1\nP0455 · REVISAR · fuga EVAP grande"
                    datos.setTextColor(rojo)
                    aviso.text = getString(R.string.scan_done)
                    aviso.setTextColor(amarillo)
                }
            },
            lp(top = 8)
        )

        val tarjetaDiag = tarjeta().apply {
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.diag_result_title)
                textSize = 15f
                setTextColor(blanco)
            })
            diagStatus = TextView(this@MainActivity).apply {
                text = ""
                textSize = 12f
                setTextColor(amarillo)
                setPadding(0, 8, 0, 0)
            }
            addView(diagStatus)
            diagResult = TextView(this@MainActivity).apply {
                text = ""
                textSize = 12f
                setTextColor(verde)
                setPadding(0, 8, 0, 0)
            }
            addView(diagResult)
        }
        root.addView(tarjetaDiag, lp(top = 14))

        root.addView(
            Button(this).apply {
                text = getString(R.string.diag_full)
                setBackgroundColor(amarillo)
                setTextColor(fondo)
                setOnClickListener { runFullScan() }
            },
            lp(top = 8)
        )

        val tarjetaBt = tarjeta().apply {
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.bt_title)
                textSize = 15f
                setTextColor(blanco)
            })
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.bt_hint)
                textSize = 11f
                setTextColor(gris)
                setPadding(0, 6, 0, 0)
            })
            btSpinner = Spinner(this@MainActivity)
            addView(btSpinner)
            btStatus = TextView(this@MainActivity).apply {
                text = getString(R.string.bt_status_idle)
                textSize = 12f
                setTextColor(amarillo)
                setPadding(0, 8, 0, 0)
            }
            addView(btStatus)
        }
        root.addView(tarjetaBt, lp(top = 14))

        root.addView(
            Button(this).apply {
                text = getString(R.string.bt_refresh)
                setOnClickListener { actualizarDispositivos() }
            },
            lp(top = 8)
        )
        root.addView(
            Button(this).apply {
                text = getString(R.string.bt_test)
                setOnClickListener { probarAdaptador() }
            },
            lp(top = 8)
        )
        root.addView(
            Button(this).apply {
                text = getString(R.string.bt_scan)
                setBackgroundColor(verde)
                setTextColor(fondo)
                setOnClickListener { escanearBluetooth() }
            },
            lp(top = 8)
        )

        root.addView(
            TextView(this).apply {
                text = getString(R.string.voice_hint)
                textSize = 11f
                setTextColor(gris)
                setPadding(0, 14, 0, 0)
            },
            lp(top = 8)
        )

        btnClear = Button(this).apply {
            text = getString(R.string.clear_dtc)
            setBackgroundColor(rojo)
            setTextColor(blanco)
            setOnClickListener { confirmarBorrado() }
        }
        root.addView(btnClear, lp(top = 8))

        btnLog = Button(this).apply {
            text = getString(R.string.log_toggle)
            setTextColor(amarillo)
            setOnClickListener {
                logVisible = !logVisible
                logText.visibility = if (logVisible) View.VISIBLE else View.GONE
                text = if (logVisible) getString(R.string.log_hide) else getString(R.string.log_toggle)
            }
        }
        root.addView(btnLog, lp(top = 8))

        logText = TextView(this).apply {
            text = bitacora.formato()
            textSize = 11f
            setTextColor(gris)
            visibility = View.GONE
            setPadding(0, 8, 0, 0)
        }
        root.addView(logText, lp(top = 4))

        root.addView(
            TextView(this).apply {
                text = getString(R.string.limits_demo)
                textSize = 11f
                setTextColor(gris)
                setPadding(0, 18, 0, 0)
            },
            lp(top = 8)
        )

        setContentView(scroll)
        actualizarEnVivo()
        actualizarDispositivos()
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        voz.cerrar()
        super.onDestroy()
    }

    private fun confirmarBorrado() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.clear_confirm_title))
            .setMessage(getString(R.string.clear_confirm_msg))
            .setPositiveButton(getString(R.string.clear_yes)) { _, _ -> ejecutarBorrado() }
            .setNegativeButton(getString(R.string.clear_no), null)
            .show()
    }

    /** Borrado siempre confirmado y registrado. Nunca se ejecuta sin diálogo previo. */
    private fun ejecutarBorrado() {
        btnClear.isEnabled = false
        diagStatus.text = getString(R.string.clear_running)
        Thread {
            var resultado = "ERROR"
            try {
                val transporte = SimulatedTransport()
                val protocolo = Elm327Protocol(transporte)
                protocolo.initialize()
                val borrado = protocolo.clearDtc()
                transporte.close()
                resultado = if (borrado) "OK" else "SIN CONFIRMACIÓN"
            } catch (e: Exception) {
                resultado = e.message ?: e::class.java.simpleName
            }
            bitacora.registrar(
                accion = getString(R.string.log_clear_action),
                codigos = listOf("P0301", "P0171", "P0455"),
                resultado = resultado
            )
            runOnUiThread {
                btnClear.isEnabled = true
                diagStatus.text = getString(R.string.clear_done)
                refrescarBitacora()
                voz.anunciar(getString(R.string.clear_done), AlertLevel.UNKNOWN)
            }
        }.start()
    }

    private fun refrescarBitacora() {
        logText.text = bitacora.formato()
        getPreferences(MODE_PRIVATE).edit()
            .putString("bitacora", bitacora.serializar())
            .apply()
    }

    private fun runFullScan() {
        ejecutarScan(SimulatedTransport())
    }

    private fun ejecutarScan(transport: ObdTransport) {
        diagStatus.text = getString(R.string.diag_running)
        diagResult.text = ""
        Thread {
            try {
                val informe = Elm327Protocol(transport).fullScan()
                runOnUiThread {
                    diagStatus.text = getString(R.string.diag_done)
                    diagResult.text = formatReport(informe)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    diagStatus.text = getString(R.string.diag_error) + " " +
                        (e.message ?: e::class.java.simpleName)
                    diagResult.text = ""
                }
            }
        }.start()
    }

    private fun escanearBluetooth() {
        if (!asegurarPermisoBt()) return
        val dispositivo = dispositivoSeleccionado()
        if (dispositivo == null) {
            btStatus.text = getString(R.string.bt_none)
            return
        }
        ejecutarScan(BluetoothElm327Transport(dispositivo))
    }

    private fun probarAdaptador() {
        if (!asegurarPermisoBt()) return
        val dispositivo = dispositivoSeleccionado()
        if (dispositivo == null) {
            btStatus.text = getString(R.string.bt_none)
            return
        }
        btStatus.text = getString(R.string.bt_testing)
        Thread {
            val transporte = BluetoothElm327Transport(dispositivo)
            try {
                transporte.open()
                val id = transporte.send("ATZ").replace('\r', ' ').replace('\n', ' ').trim()
                transporte.close()
                runOnUiThread { btStatus.text = getString(R.string.bt_ok) + " " + id }
            } catch (e: Exception) {
                transporte.close()
                runOnUiThread {
                    btStatus.text = getString(R.string.bt_fail) + " " +
                        (e.message ?: e::class.java.simpleName)
                }
            }
        }.start()
    }

    private fun dispositivoSeleccionado(): BluetoothDevice? =
        dispositivos.getOrNull(btSpinner.selectedItemPosition)

    private fun asegurarPermisoBt(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), btRequestCode)
            return false
        }
        return true
    }

    private fun actualizarDispositivos() {
        if (!asegurarPermisoBt()) {
            btStatus.text = getString(R.string.bt_permission)
            return
        }
        val lista = mutableListOf<BluetoothDevice>()
        try {
            BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.let { lista.addAll(it) }
        } catch (e: SecurityException) {
            btStatus.text = getString(R.string.bt_permission)
            return
        }
        dispositivos = lista
        val nombres = if (lista.isEmpty()) {
            listOf(getString(R.string.bt_none))
        } else {
            lista.map { (it.name ?: "ELM327") + " · " + it.address }
        }
        btSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, nombres)
        btStatus.text = getString(R.string.bt_ready) + " " + lista.size
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == btRequestCode) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                actualizarDispositivos()
            } else {
                btStatus.text = getString(R.string.bt_permission)
            }
        }
    }

    private fun formatReport(informe: DiagnosticReport): String {
        val sb = StringBuilder()
        sb.append("VIN: ${informe.vin ?: "sin dato en esta ECU"}\n")
        sb.append("Perfil: ${Profiles.SENTRA_2011.motor}\n")
        informe.dtcs.forEach { sb.append("• ${it.code} · ${it.description} [${it.status}]\n") }

        val f = informe.freezeFrame
        sb.append("\nFreeze frame: ")
        if (f == null) {
            sb.append("sin dato en esta ECU")
        } else {
            sb.append("RPM ${f.rpm ?: "—"} · ${f.speedKph ?: "—"} km/h · ")
            sb.append("agua ${f.coolantC ?: "—"} °C · carga ${f.loadPct ?: "—"} %\n")
            sb.append("TPS ${f.tpsPct ?: "—"} % · nivel ${f.fuelPct ?: "—"} % · ${f.voltage ?: "—"} V")
        }

        sb.append("\n\nMode 06 · misfire: ")
        val cilindros = informe.mode06.filter { it.mid == 1 && it.tid in 1..4 }
        if (cilindros.isEmpty()) sb.append("sin dato en esta ECU")
        else cilindros.forEach { sb.append("C${it.tid}=${it.value} ") }
        return sb.toString()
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
}
