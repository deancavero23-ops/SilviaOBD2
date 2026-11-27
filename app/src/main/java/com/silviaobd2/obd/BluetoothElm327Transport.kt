package com.silviaobd2.obd

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** Transporte Bluetooth SPP real. Requiere permisos concedidos y un adaptador ELM327. */
class BluetoothElm327Transport(private val device: BluetoothDevice) : ObdTransport {

    private val uuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    override var isConnected: Boolean = false
        private set

    @Throws(SecurityException::class)
    override fun open() {
        if (BluetoothAdapter.getDefaultAdapter()?.isEnabled != true) {
            throw ObdException("Bluetooth desactivado")
        }
        val s = device.createRfcommSocketToServiceRecord(uuid)
        socket = s
        s.connect()
        input = s.inputStream
        output = s.outputStream
        isConnected = true
    }

    override fun send(command: String): String {
        val out = output ?: throw ObdException("Adaptador no conectado")
        val inp = input ?: throw ObdException("Adaptador no conectado")

        out.write((command.trim() + "\r").toByteArray())
        out.flush()

        val buffer = ByteArray(1024)
        val respuesta = StringBuilder()
        val limite = System.currentTimeMillis() + 3000

        while (System.currentTimeMillis() < limite) {
            if (inp.available() > 0) {
                val n = inp.read(buffer)
                if (n > 0) {
                    respuesta.append(String(buffer, 0, n))
                    if (respuesta.contains('>')) break
                }
            } else {
                Thread.sleep(20)
            }
        }
        if (!respuesta.contains('>')) throw ObdException("Sin respuesta del adaptador")
        return respuesta.toString()
    }

    override fun close() {
        isConnected = false
        try {
            socket?.close()
        } catch (e: Exception) {
            // El adaptador puede haberse desconectado solo.
        }
        socket = null
        input = null
        output = null
    }
}
