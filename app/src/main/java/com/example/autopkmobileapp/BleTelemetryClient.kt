package com.example.autopkmobileapp

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * Scans for [SERVICE_UUID], connects over GATT, enables NOTIFY on [CHAR_UUID].
 * Payload: **binary** `0xA5 0x01` + float32 LE + uint8 battery, or legacy JSON.
 */
class BleTelemetryClient(
    context: Context,
    private val mainHandler: Handler = Handler(Looper.getMainLooper()),
    private val onConnectionState: (connected: Boolean) -> Unit,
    private val onTelemetry: (speed: Float, battery: Int) -> Unit,
) {
    private val appContext = context.applicationContext
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter get() = bluetoothManager.adapter

    private var scanner: BluetoothLeScanner? = null
    private var gatt: BluetoothGatt? = null
    private var scanning = false

    private val scanTimeout = Runnable {
        stopScanInternal()
        runOnMain { onConnectionState(false) }
    }

    companion object {
        private const val TAG = "BleTelemetry"
        private const val SCAN_TIMEOUT_MS = 30_000L

        val SERVICE_UUID: UUID = UUID.fromString("12345678-1234-1234-1234-1234567890ab")
        val CHAR_UUID: UUID = UUID.fromString("abcdefab-1234-1234-1234-abcdefabcdef")
        private val CCCD_UUID: UUID =
            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private const val BINARY_MAGIC: Byte = 0xA5.toByte()
        private const val BINARY_VER: Byte = 0x01
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else mainHandler.post(block)
    }

    fun connect() {
        val ad = adapter ?: run {
            runOnMain { onConnectionState(false) }
            return
        }
        if (!ad.isEnabled) {
            runOnMain { onConnectionState(false) }
            return
        }
        disconnectGattOnly()
        stopScanInternal()
        scanning = true
        scanner = ad.bluetoothLeScanner
        mainHandler.postDelayed(scanTimeout, SCAN_TIMEOUT_MS)
        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner?.startScan(listOf(filter), settings, scanCallback)
        } catch (e: SecurityException) {
            Log.e(TAG, "startScan", e)
            stopScanInternal()
            runOnMain { onConnectionState(false) }
        }
    }

    fun disconnect() {
        stopScanInternal()
        val g = gatt
        if (g != null) {
            try {
                g.disconnect()
            } catch (e: SecurityException) {
                Log.e(TAG, "disconnect", e)
            }
        } else {
            runOnMain { onConnectionState(false) }
        }
    }

    fun release() {
        stopScanInternal()
        val g = gatt
        gatt = null
        if (g != null) {
            try {
                g.disconnect()
            } catch (_: SecurityException) {
            }
            g.close()
        }
        runOnMain { onConnectionState(false) }
    }

    private fun disconnectGattOnly() {
        val g = gatt
        gatt = null
        if (g != null) {
            try {
                g.disconnect()
            } catch (_: SecurityException) {
            }
            g.close()
        }
    }

    private fun stopScanInternal() {
        mainHandler.removeCallbacks(scanTimeout)
        if (!scanning) return
        scanning = false
        try {
            scanner?.stopScan(scanCallback)
        } catch (_: SecurityException) {
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!scanning) return
            val device = result.device ?: return
            stopScanInternal()
            try {
                gatt = device.connectGatt(
                    appContext,
                    false,
                    gattCallback,
                    BluetoothDevice.TRANSPORT_LE
                )
            } catch (e: SecurityException) {
                Log.e(TAG, "connectGatt", e)
                runOnMain { onConnectionState(false) }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "onScanFailed $errorCode")
            stopScanInternal()
            runOnMain { onConnectionState(false) }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    runOnMain { onConnectionState(true) }
                    try {
                        gatt.discoverServices()
                    } catch (e: SecurityException) {
                        Log.e(TAG, "discoverServices", e)
                        runOnMain { disconnect() }
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    val wasThis = this@BleTelemetryClient.gatt
                    if (wasThis == gatt) {
                        this@BleTelemetryClient.gatt = null
                    }
                    try {
                        gatt.close()
                    } catch (_: Exception) {
                    }
                    runOnMain { onConnectionState(false) }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                runOnMain { disconnect() }
                return
            }
            val service = gatt.getService(SERVICE_UUID) ?: run {
                runOnMain { disconnect() }
                return
            }
            val char = service.getCharacteristic(CHAR_UUID) ?: run {
                runOnMain { disconnect() }
                return
            }
            if (char.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY == 0) {
                Log.e(TAG, "Characteristic missing PROPERTY_NOTIFY")
                runOnMain { disconnect() }
                return
            }
            try {
                gatt.setCharacteristicNotification(char, true)
            } catch (e: SecurityException) {
                Log.e(TAG, "setCharacteristicNotification", e)
                runOnMain { disconnect() }
                return
            }
            val cccd = char.getDescriptor(CCCD_UUID) ?: run {
                Log.e(TAG, "Missing CCCD descriptor")
                runOnMain { disconnect() }
                return
            }
            val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            if (Build.VERSION.SDK_INT >= 33) {
                val result = gatt.writeDescriptor(cccd, enable)
                if (result != BluetoothGatt.GATT_SUCCESS) {
                    Log.e(TAG, "writeDescriptor queue failed: $result")
                    runOnMain { disconnect() }
                }
            } else {
                @Suppress("DEPRECATION")
                cccd.value = enable
                @Suppress("DEPRECATION")
                if (!gatt.writeDescriptor(cccd)) {
                    Log.e(TAG, "writeDescriptor returned false")
                    runOnMain { disconnect() }
                }
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (descriptor.uuid != CCCD_UUID) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.e(TAG, "onDescriptorWrite failed status=$status")
                runOnMain { disconnect() }
                return
            }
            // Do not call readCharacteristic here: on many devices a pending read blocks or
            // suppresses repeated onCharacteristicChanged for NOTIFY on the same characteristic.
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            if (characteristic.uuid != CHAR_UUID) return
            if (status != BluetoothGatt.GATT_SUCCESS) return
            parseAndDispatch(value.copyOf())
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (Build.VERSION.SDK_INT >= 33) return
            if (characteristic.uuid != CHAR_UUID) return
            if (status != BluetoothGatt.GATT_SUCCESS) return
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            parseAndDispatch(value.copyOf())
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid != CHAR_UUID) return
            parseAndDispatch(value.copyOf())
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value
            if (characteristic.uuid != CHAR_UUID) return
            if (value != null && value.isNotEmpty()) {
                parseAndDispatch(value.copyOf())
            }
        }
    }

    /**
     * NimBLE/Android often leave stale bytes or NUL padding after the JSON; strict JSONObject
     * parsing fails on trailing garbage. Also handle API levels that only populate [BluetoothGattCharacteristic.value].
     */
    private fun parseAndDispatch(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        try {
            if (bytes.size >= 7 &&
                bytes[0] == BINARY_MAGIC &&
                bytes[1] == BINARY_VER
            ) {
                val speed = ByteBuffer.wrap(bytes, 2, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .float
                val battery = bytes[6].toInt() and 0xFF
                runOnMain { onTelemetry(speed, battery) }
                return
            }

            val end = bytes.indexOfFirst { it == 0.toByte() }
            val effective = if (end >= 0) bytes.copyOf(end) else bytes
            var text = String(effective, Charsets.UTF_8).trim()
            val start = text.indexOf('{')
            val last = text.lastIndexOf('}')
            if (start >= 0 && last > start) {
                text = text.substring(start, last + 1)
            }
            val o = JSONObject(text)
            if (!o.has("speed") || !o.has("battery")) return
            val speed = o.getDouble("speed").toFloat()
            val battery = o.getInt("battery")
            runOnMain { onTelemetry(speed, battery) }
        } catch (e: Exception) {
            Log.w(TAG, "parse telemetry: ${e.message}")
        }
    }
}
