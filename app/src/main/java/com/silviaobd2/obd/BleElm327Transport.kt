package com.silviaobd2.obd

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Transporte ELM327 sobre Bluetooth Low Energy (GATT UART).
 * Soporta los módulos típicos Nordic (6e400001…) y HM-10/FFE0, además de
 * cualquier servicio con una característica de escritura y otra de notificación.
 */
class BleElm327Transport(
    private val context: Context,
    private val device: BluetoothDevice
) : ObdTransport {

    companion object {
        private val UART_SERVICE = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        private val UART_WRITE = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
        private val UART_NOTIFY = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
        private val FFE_SERVICE = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        private val FFE_WRITE = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
        private val FFE_NOTIFY = UUID.fromString("0000ffe2-0000-1000-8000-00805f9b34fb")
        private val CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private var gatt: BluetoothGatt? = null
    private var escritura: BluetoothGattCharacteristic? = null
    private var notificacion: BluetoothGattCharacteristic? = null
    private val cerrojo = java.lang.Object()
    private val respuesta = StringBuilder()

    private var latchConexion = CountDownLatch(1)
    private var latchServicios = CountDownLatch(1)
    private var latchNotificacion = CountDownLatch(1)
    @Volatile private var error: String? = null

    @Volatile override var isConnected: Boolean = false
        private set

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                try {
                    if (!g.discoverServices()) {
                        fallar("No se pudo iniciar el descubrimiento BLE")
                    }
                } catch (e: Exception) {
                    fallar(e.message ?: "Error al descubrir servicios BLE")
                }
                latchConexion.countDown()
                return
            }
            fallar("GATT status=$status state=$newState")
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                fallar("Descubrimiento GATT falló: $status")
                return
            }
            val par = elegirCaracteristicas(g)
            val escribir = par.first
            val notificar = par.second
            if (escribir == null || notificar == null) {
                fallar("El dispositivo no expone UART de escritura y notificación")
                return
            }
            escritura = escribir
            notificacion = notificar
            try {
                g.setCharacteristicNotification(notificar, true)
                val cccd = notificar.getDescriptor(CCCD)
                if (cccd != null) {
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        g.writeDescriptor(
                            cccd,
                            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        ) == BluetoothGatt.GATT_SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        g.writeDescriptor(cccd)
                        true
                    }
                    if (!ok) fallar("No se pudo activar notificaciones BLE")
                } else {
                    latchNotificacion.countDown()
                }
            } catch (e: Exception) {
                fallar(e.message ?: "Error al activar notificaciones BLE")
            }
            latchServicios.countDown()
        }

        override fun onDescriptorWrite(
            g: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                fallar("CCD BLE rechazado: $status")
            }
            latchNotificacion.countDown()
        }

        @Deprecated("Obsoleto desde API 33; se mantiene por compatibilidad")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val valor = characteristic.value ?: return
            agregar(valor)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            agregar(value)
        }
    }

    private fun fallar(mensaje: String) {
        if (error == null) error = mensaje
        latchConexion.countDown()
        latchServicios.countDown()
        latchNotificacion.countDown()
    }

    private fun agregar(valor: ByteArray) {
        synchronized(cerrojo) {
            respuesta.append(String(valor, Charsets.US_ASCII))
            cerrojo.notifyAll()
        }
    }

    override fun open() {
        if (isConnected) return
        error = null
        latchConexion = CountDownLatch(1)
        latchServicios = CountDownLatch(1)
        latchNotificacion = CountDownLatch(1)
        synchronized(cerrojo) { respuesta.setLength(0) }

        val g = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        gatt = g

        if (!latchConexion.await(12, TimeUnit.SECONDS)) {
            close()
            throw ObdException("Timeout al conectar BLE")
        }
        error?.let { close(); throw ObdException(it) }
        if (!latchServicios.await(10, TimeUnit.SECONDS)) {
            close()
            throw ObdException("Timeout al descubrir servicios BLE")
        }
        error?.let { close(); throw ObdException(it) }
        if (!latchNotificacion.await(6, TimeUnit.SECONDS)) {
            close()
            throw ObdException("Timeout al activar notificaciones BLE")
        }
        error?.let { close(); throw ObdException(it) }
        isConnected = true
    }

    override fun send(command: String): String = send(command, 8000L)

    fun send(command: String, timeoutMs: Long): String {
        val g = gatt ?: throw ObdException("Adaptador BLE no conectado")
        val c = escritura ?: throw ObdException("UART BLE no disponible")
        if (!isConnected) throw ObdException("Adaptador BLE no conectado")

        synchronized(cerrojo) { respuesta.setLength(0) }
        try {
            c.value = (command.trim() + "\r").toByteArray(Charsets.US_ASCII)
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(
                    c,
                    c.value,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                ) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                g.writeCharacteristic(c)
                true
            }
            if (!ok) throw ObdException("No se pudo escribir en BLE")
        } catch (e: ObdException) {
            throw e
        } catch (e: Exception) {
            throw ObdException("Error al enviar BLE: " + (e.message ?: e::class.java.simpleName))
        }

        synchronized(cerrojo) {
            val limite = System.currentTimeMillis() + timeoutMs
            while (!respuesta.contains('>') && System.currentTimeMillis() < limite) {
                try {
                    cerrojo.wait(60)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw ObdException("Lectura BLE interrumpida")
                }
            }
            val salida = respuesta.toString()
            if (!salida.contains('>')) {
                throw ObdException("Sin respuesta BLE ($timeoutMs ms)")
            }
            return salida
        }
    }

    override fun close() {
        isConnected = false
        try {
            gatt?.disconnect()
        } catch (_: Exception) {
            // El enlace pudo caer antes de desconectar.
        }
        try {
            gatt?.close()
        } catch (_: Exception) {
            // El GATT pudo cerrarse en el callback.
        }
        gatt = null
        escritura = null
        notificacion = null
        latchConexion.countDown()
        latchServicios.countDown()
        latchNotificacion.countDown()
        synchronized(cerrojo) { cerrojo.notifyAll() }
    }

    private fun elegirCaracteristicas(
        g: BluetoothGatt
    ): Pair<BluetoothGattCharacteristic?, BluetoothGattCharacteristic?> {
        val servicios = g.services.orEmpty()
        val known = listOf(
            Triple(UART_SERVICE, UART_WRITE, UART_NOTIFY),
            Triple(FFE_SERVICE, FFE_WRITE, FFE_NOTIFY)
        )
        for ((servicio, escribir, notificar) in known) {
            val s = servicios.firstOrNull { it.uuid == servicio } ?: continue
            val w = s.characteristics.firstOrNull { it.uuid == escribir }
            val n = s.characteristics.firstOrNull { it.uuid == notificar }
            if (w != null && n != null) return w to n
        }
        for (s in servicios) {
            var w: BluetoothGattCharacteristic? = null
            var n: BluetoothGattCharacteristic? = null
            for (c in s.characteristics) {
                val p = c.properties
                if (w == null && ((p and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                            (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0)
                ) {
                    w = c
                }
                if (n == null && ((p and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                            (p and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0)
                ) {
                    n = c
                }
            }
            if (w != null && n != null) return w to n
        }
        for (s in servicios) {
            for (c in s.characteristics) {
                val p = c.properties
                val puedeEscribir = (p and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                    (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                val puedeNotificar = (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                    (p and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                if (puedeEscribir && puedeNotificar) return c to c
            }
        }
        return null to null
    }
}
