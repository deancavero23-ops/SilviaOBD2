package com.silviaobd2.obd

import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

/** Transporte ELM327 sobre WiFi/TCP. El dongle actúa como punto de acceso. */
class WifiElm327Transport(
    private val host: String,
    private val port: Int
) : ObdTransport {

    private var socket: Socket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    override var isConnected: Boolean = false
        private set

    override fun open() {
        if (isConnected) return
        val s = Socket()
        try {
            s.connect(InetSocketAddress(host, port), 6000)
        } catch (e: Exception) {
            try { s.close() } catch (_: Exception) {}
            throw ObdException(
                "No se pudo conectar a $host:$port: " +
                    (e.message ?: e::class.java.simpleName)
            )
        }
        socket = s
        input = s.getInputStream()
        output = s.getOutputStream()
        isConnected = true
        try {
            if (input!!.available() > 0) {
                val basura = ByteArray(512)
                input!!.read(basura)
            }
        } catch (_: Exception) {
            // Banner inicial no fatal.
        }
    }

    override fun send(command: String): String = send(command, 8000L)

    fun send(command: String, timeoutMs: Long): String {
        val out = output ?: throw ObdException("Adaptador WiFi no conectado")
        val inp = input ?: throw ObdException("Adaptador WiFi no conectado")
        try {
            out.write((command.trim() + "\r").toByteArray(Charsets.US_ASCII))
            out.flush()
        } catch (e: Exception) {
            throw ObdException("Error al enviar: " + (e.message ?: e::class.java.simpleName))
        }

        val buffer = ByteArray(2048)
        val respuesta = StringBuilder()
        val limite = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < limite) {
            try {
                if (inp.available() > 0) {
                    val n = inp.read(buffer)
                    if (n > 0) {
                        respuesta.append(String(buffer, 0, n, Charsets.US_ASCII))
                        if (respuesta.contains('>')) break
                    } else if (n < 0) {
                        throw ObdException("Adaptador WiFi desconectado")
                    }
                } else {
                    Thread.sleep(15)
                }
            } catch (e: ObdException) {
                throw e
            } catch (e: Exception) {
                throw ObdException("Error de lectura WiFi: " + (e.message ?: e::class.java.simpleName))
            }
        }
        if (!respuesta.contains('>')) {
            throw ObdException("Sin respuesta del adaptador WiFi ($timeoutMs ms)")
        }
        return respuesta.toString()
    }

    override fun close() {
        isConnected = false
        try {
            socket?.close()
        } catch (_: Exception) {
            // El adaptador pudo cerrar el socket.
        }
        socket = null
        input = null
        output = null
    }
}
