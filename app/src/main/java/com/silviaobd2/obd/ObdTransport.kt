package com.silviaobd2.obd

/** Capa de transporte. Permite cambiar Bluetooth por un simulador sin tocar el protocolo. */
interface ObdTransport {
    val isConnected: Boolean
    fun open()
    fun send(command: String): String
    fun close()
}
