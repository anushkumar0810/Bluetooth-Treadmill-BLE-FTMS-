package com.example.ftmsbluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.ftmsbluetooth.databinding.ActivityMainBinding
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

@SuppressLint("MissingPermission")
class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var bluetoothLeScanner: BluetoothLeScanner
    private var bluetoothGatt: BluetoothGatt? = null
    private var controlPointCharacteristic: BluetoothGattCharacteristic? = null
    private var fitnessMachineStatusCharacteristic: BluetoothGattCharacteristic? = null
    private lateinit var deviceAdapter: DeviceAdapter
    private val REQUEST_BLUETOOTH_PERMISSION = 1
    private var deviceToConnect: BluetoothDevice? = null
    private val deviceList = mutableListOf<BluetoothDevice>()
    private var currentSpeed = 1.0f
    private var currentheight = 0
    private var minSpeed: Float = 0.0f
    private var maxSpeed: Float = 0.0f
    private var minIncline = 0
    private var maxIncline = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        deviceAdapter = DeviceAdapter(deviceList, { device -> connectToDevice(device) })
        binding.deviceRecView.layoutManager = LinearLayoutManager(this)
        binding.deviceRecView.adapter = deviceAdapter

        initializeBluetooth()

        binding.increaseSpeed.setOnClickListener {
            adjustSpeed(0.1f)
        }

        binding.decreaseSpeed.setOnClickListener {
            adjustSpeed(-0.1f)
        }

        binding.buttonIncline.setOnClickListener {
            incline()
        }

        binding.buttonDecline.setOnClickListener {
            decline()
        }

        binding.startButton.setOnClickListener {
            startWorkout()
        }

        binding.stopButton.setOnClickListener {
            stopWorkout()
        }

        binding.pauseButton.setOnClickListener {
            pauseWorkout()
        }

        binding.resumeButton.setOnClickListener {
            resumeWorkout()
        }

        binding.scanDevice.setOnClickListener {
            if (ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_SCAN
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                startScanning()
            } else {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ),
                    REQUEST_BLUETOOTH_PERMISSION
                )
            }
        }

        binding.disconnectDevice.setOnClickListener {
            disconnectDevice()
        }
    }

    private fun initializeBluetooth() {
        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter
        bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner

        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            Log.e("Bluetooth", "Bluetooth is not available or not enabled.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED ||
                ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_SCAN
                ) != PackageManager.PERMISSION_GRANTED ||
                ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ),
                    REQUEST_BLUETOOTH_PERMISSION
                )
            } else {
                startScanning()
            }

        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED ||
                ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ),
                    REQUEST_BLUETOOTH_PERMISSION
                )
            } else {
                startScanning()
            }
        } else {
            if (ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                    REQUEST_BLUETOOTH_PERMISSION
                )
            } else {
                startScanning()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQUEST_BLUETOOTH_PERMISSION) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED &&
                grantResults[1] == PackageManager.PERMISSION_GRANTED
            ) {
                startScanning()
            } else {
                Toast.makeText(
                    this,
                    "Bluetooth permissions are required to use this feature",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun startScanning() {
        bluetoothLeScanner.startScan(scanCallback)
        binding.connectionStatusTextView.text = "Scanning for devices..."
        Log.d("Bluetooth", "Started scanning for Bluetooth devices")
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            result?.device?.let {
                Log.d("Bluetooth", "Found device: ${it.name}")
                if (it.name != null && !deviceList.contains(it)) {
                    deviceList.add(it)
                    deviceAdapter.notifyDataSetChanged()
                }
            }
        }
    }

    private fun connectToDevice(device: BluetoothDevice) {
        bluetoothGatt = device.connectGatt(this, false, gattCallback)
        binding.connectionStatusTextView.text = "Connecting to ${device.name}..."
        Log.d("Bluetooth", "Connecting to device: ${device.name}")
        deviceToConnect = device
    }

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothGatt.STATE_CONNECTED) {
                Log.d("Bluetooth", "Connected to device")
                runOnUiThread {
                    binding.connectionStatusTextView.text = "Connected to ${gatt.device.name}"
                    binding.disconnectDevice.visibility = View.VISIBLE
                    binding.deviceRecView.visibility = View.GONE
                    binding.deviceName.text = "Device name: ${gatt.device.name}"
                }
                bluetoothGatt?.discoverServices()
            } else if (newState == BluetoothGatt.STATE_DISCONNECTED) {
                Log.d("Bluetooth", "Disconnected from device")
                runOnUiThread {
                    binding.connectionStatusTextView.text = "Disconnected"
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                for (service in gatt.services) {
                    if (service.uuid.toString() == "00001826-0000-1000-8000-00805f9b34fb") {
                        controlPointCharacteristic =
                            service.getCharacteristic(UUID.fromString("00002AD9-0000-1000-8000-00805f9b34fb"))
                        fitnessMachineStatusCharacteristic =
                            service.getCharacteristic(UUID.fromString("00002ADA-0000-1000-8000-00805f9b34fb"))

                        val liveDataCharacteristic =
                            service.getCharacteristic(UUID.fromString("00002ACD-0000-1000-8000-00805f9b34fb"))
                        bluetoothGatt?.setCharacteristicNotification(liveDataCharacteristic, true)

                        val descriptor =
                            liveDataCharacteristic.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        bluetoothGatt?.writeDescriptor(descriptor)

                        Handler(Looper.getMainLooper()).postDelayed({
                            val speedRangeCharacteristic =
                                service.getCharacteristic(UUID.fromString("00002AD4-0000-1000-8000-00805f9b34fb"))
                            bluetoothGatt?.readCharacteristic(speedRangeCharacteristic)
                            Log.d("Bluetooth", "Re-attempting to read speed range characteristic.")
                        }, 500)

                        Handler(Looper.getMainLooper()).postDelayed({
                            val inclineRangeCharacteristic =
                                service.getCharacteristic(UUID.fromString("00002AD5-0000-1000-8000-00805f9b34fb"))
                            if (inclineRangeCharacteristic != null) {
                                bluetoothGatt?.readCharacteristic(inclineRangeCharacteristic)
                                Log.d("Bluetooth", "Getting Reading incline range characteristic.")
                            } else {
                                Log.e(
                                    "Bluetooth",
                                    "Getting Reading Incline Range characteristic not found."
                                )
                            }
                        }, 1000)

                        Handler(Looper.getMainLooper()).postDelayed({
                            val declineRangeCharacteristic =
                                service.getCharacteristic(UUID.fromString("00002AD6-0000-1000-8000-00805f9b34fb"))
                            if (declineRangeCharacteristic != null) {
                                bluetoothGatt?.readCharacteristic(declineRangeCharacteristic)
                                Log.d("Bluetooth", "Getting Reading decline range characteristic.")
                            } else {
                                Log.e(
                                    "Bluetooth",
                                    "Getting Reading Decline Range characteristic not found."
                                )
                            }
                        }, 1500)
                    }
                }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            super.onCharacteristicRead(gatt, characteristic, status)

            Log.d("Bluetooth", "onCharacteristicRead triggered. Status: $status")

            if (characteristic.uuid == UUID.fromString("00002AD4-0000-1000-8000-00805f9b34fb")) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    val data = characteristic.value
                    Log.d("Bluetooth", "Received speed range data: ${data.joinToString(", ")}")

                    val (minSpeedValue, maxSpeedValue) = parseSupportedSpeedRange(data)

                    minSpeed = minSpeedValue
                    maxSpeed = maxSpeedValue

                    updateSpeedRange(minSpeed, maxSpeed)
                } else {
                    Log.e("Bluetooth", "Failed to read speed range characteristic. Status: $status")
                }
            } else {
                Log.d(
                    "Bluetooth",
                    "Characteristic UUID does not match. UUID: ${characteristic.uuid}"
                )
            }

            if (characteristic.uuid == UUID.fromString("00002AD5-0000-1000-8000-00805f9b34fb")) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    val data = characteristic.value
                    Log.d("Bluetooth", "Received incline range data: ${data.joinToString(", ")}")

                    val (minInclineValue, maxInclineValue) = parseSupportedInclineRange(data)

                    minIncline = minInclineValue / 10
                    maxIncline = maxInclineValue / 10

                    updateInclineRange(minIncline, maxIncline)
                } else {
                    Log.e(
                        "Bluetooth",
                        "Failed to read incline range characteristic. Status: $status"
                    )
                }
            } else {
                Log.d(
                    "Bluetooth",
                    "Characteristic UUID does not match. UUID: ${characteristic.uuid}"
                )
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            super.onCharacteristicChanged(gatt, characteristic)

            if (characteristic.uuid == UUID.fromString("00002ACD-0000-1000-8000-00805f9b34fb")) {
                val data = characteristic.value
                val liveMetrics = handleTreadmillData(data)

                updateLiveData(liveMetrics)
            }
        }
    }

    private fun parseSupportedInclineRange(data: ByteArray): Pair<Int, Int> {
        val minIncline = (data[0].toInt() and 0xFF or (data[1].toInt() shl 8))
        val maxIncline = (data[2].toInt() and 0xFF or (data[3].toInt() shl 8))
        return Pair(minIncline, maxIncline)
    }

    private fun updateInclineRange(minIncline: Int, maxIncline: Int) {
        runOnUiThread {
            binding.minDeclineTextView.text = "Min Incline: $minIncline"
            binding.maxInclineTextView.text = "Max Incline: $maxIncline"
        }
    }

    private fun parseSupportedSpeedRange(data: ByteArray): Pair<Float, Float> {
        val minSpeed = (data[0].toInt() and 0xFF or (data[1].toInt() shl 8)).toFloat() / 100
        val maxSpeed = (data[2].toInt() and 0xFF or (data[3].toInt() shl 8)).toFloat() / 100
        return Pair(minSpeed, maxSpeed)
    }

    private fun updateSpeedRange(minSpeed: Float, maxSpeed: Float) {
        runOnUiThread {
            binding.minSpeedTextView.text = "Min Speed: ${String.format("%.2f", minSpeed)} km/h"
            binding.maxSpeedTextView.text = "Max Speed: ${String.format("%.2f", maxSpeed)} km/h"
        }
    }

    private fun updateLiveData(liveMetrics: FitnessMetrics) {
        runOnUiThread {
            binding.liveSpeed.text = "Speed:\n${String.format("%.1f", liveMetrics.speed)} km/h"
            binding.liveDistance.text = "Distance:\n${String.format("%.1f", liveMetrics.distance)} meters"
            binding.liveCalories.text = "Calories:\n${liveMetrics.calories} kcal"
            binding.liveIncline.text = "Elevation:\n${liveMetrics.incline / 10 ?: "N/A"}"
            binding.liveHeartRate.text = "Heart Rate:\n${liveMetrics.heartRate ?: "N/A"} BPM"
            binding.liveTime.text = "Run Time:\n${formatSecondsToMMSS(liveMetrics.runTime)}"
        }
    }

    private fun setSpeed(speed: Float) {
        val bd = BigDecimal(speed.toString())
        val display = bd.setScale(1, RoundingMode.HALF_UP)
        binding.speedTextView.text = "Speed: ${display.toPlainString()} km/h"

        val hundredths = bd
            .setScale(2, RoundingMode.HALF_UP)
            .multiply(BigDecimal(100))
            .toInt()

        controlPointCharacteristic?.let {
            val lowerByte = (hundredths and 0xFF).toByte()
            val upperByte = ((hundredths ushr 8) and 0xFF).toByte()
            it.setValue(byteArrayOf(0x02.toByte(), lowerByte, upperByte))
            bluetoothGatt?.writeCharacteristic(it)
        }
    }

    private fun setHeight(incline: Int) {
        if (incline in minIncline..maxIncline) {
            currentheight = incline
            binding.angleTextView.text = "Height: $currentheight"
            controlPointCharacteristic?.let {
                val inclineInTenths = incline * 10
                val lowerByte = (inclineInTenths and 0xFF).toByte()
                val upperByte = ((inclineInTenths shr 8) and 0xFF).toByte()
                it.setValue(byteArrayOf(0x03, lowerByte, upperByte))
                bluetoothGatt?.writeCharacteristic(it)
            }
        } else {
            Log.e("Incline", "Incline value out of bounds: $incline")
        }
    }


    private fun adjustSpeed(increment: Float) {
        val newSpeed = currentSpeed + increment
        if (newSpeed in minSpeed..maxSpeed) {
            currentSpeed = newSpeed
            setSpeed(currentSpeed)
        } else {
            Log.e("Speed", "Speed out of bounds: $newSpeed")
        }
    }

    private fun incline() {
        if (currentheight < maxIncline) {
            currentheight += 1
            setHeight(currentheight)
        }
    }

    private fun decline() {
        if (currentheight > minIncline) {
            currentheight -= 1
            setHeight(currentheight)
        }
    }

    private fun startWorkout() {
        controlPointCharacteristic?.let {
            val data = byteArrayOf(0x07)
            it.setValue(data)
            bluetoothGatt?.writeCharacteristic(it)
        }
    }

    private fun stopWorkout() {
        controlPointCharacteristic?.let {
            val data = byteArrayOf(0x08)
            it.setValue(data)
            bluetoothGatt?.writeCharacteristic(it)
        }
    }

    private fun pauseWorkout() {
        controlPointCharacteristic?.let {
            // Ensure that the characteristic is writable
            if (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
                val data = byteArrayOf(0x09) // Assuming 0x09 is the pause command
                it.setValue(data)
                val success = bluetoothGatt?.writeCharacteristic(it) ?: false
                if (success) {
                    Log.d("Bluetooth", "Pause command sent")
                } else {
                    Log.e("Bluetooth", "Failed to send pause command")
                }
            } else {
                Log.e("Bluetooth", "Characteristic is not writable for pause")
            }
        }
    }

    private fun resumeWorkout() {
        controlPointCharacteristic?.let {
            if (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
                val data = byteArrayOf(0x0A)
                it.setValue(data)
                val success = bluetoothGatt?.writeCharacteristic(it) ?: false
                if (success) {
                    Log.d("Bluetooth", "Resume command sent")
                } else {
                    Log.e("Bluetooth", "Failed to send resume command")
                }
            } else {
                Log.e("Bluetooth", "Characteristic is not writable for resume")
            }
        }
    }

    private fun disconnectDevice() {
        bluetoothGatt?.let {
            stopWorkout()
            it.disconnect()
            it.close()
            binding.disconnectDevice.visibility = View.GONE
            binding.deviceRecView.visibility = View.VISIBLE
            Log.d("Bluetooth", "Device disconnected successfully.")
            binding.connectionStatusTextView.text = "Disconnected"
            binding.deviceName.text = "Device not connected"
        }
    }

    data class FitnessMetrics(
        var speed: Double = 0.0,
        var incline: Int = 0,
        var distance: Double = 0.0,
        var calories: Int = 0,
        var runTime: Int = 0,
        var cadence: Double? = null,
        var heartRate: Int? = null
    )

    fun handleTreadmillData(data: ByteArray): FitnessMetrics {
        val flags = (data[0].toInt() and 0xFF or (data[1].toInt() shl 8 and 0xFF00)).toUShort()

        var nextPosition = 4
        var posInclination: Int? = null
        var posTotDistance: Int? = null
        var posCalories: Int? = null
        var posHeartRate: Int? = null

        if ((flags.toInt() and (1 shl 2)) != 0) {
            posTotDistance = nextPosition; nextPosition += 3
        }
        if ((flags.toInt() and (1 shl 3)) != 0) {
            posInclination = nextPosition; nextPosition += 4
        }
        if ((flags.toInt() and (1 shl 7)) != 0) {
            posCalories = nextPosition; nextPosition += 2
        }
        if ((flags.toInt() and (1 shl 10)) != 0) {
            nextPosition += 2
        }
        if ((flags.toInt() and (1 shl 11)) != 0) {
            posHeartRate = nextPosition;
        }
        val speedValue = (data[2].toInt() and 0xFF or (data[3].toInt() shl 8 and 0xFF00)).toUShort()
        val speed = speedValue.toDouble() / 100.0

        var distance = 0.0
        posTotDistance?.let {
            val distanceLow =
                (data[it].toInt() and 0xFF or (data[it + 1].toInt() shl 8 and 0xFF00)).toUShort()
            val distanceHigh = (data[it + 2].toInt() shl 16)
            val distanceValue = (distanceLow.toInt() + distanceHigh)
            distance = distanceValue.toDouble()
        }

        var incline = 0
        posInclination?.let {
            val inclineValue =
                (data[it].toInt() and 0xFF or (data[it + 1].toInt() shl 8 and 0xFF00)).toShort()
            incline = inclineValue.toInt()
        }

        var calories = 0
        posCalories?.let {
            val caloriesValue =
                (data[it].toInt() and 0xFF or (data[it + 1].toInt() shl 8 and 0xFF00)).toUShort()
            calories = caloriesValue.toInt()
        }

        val flagsInt = flags.toInt()
        val runTimeStd = readElapsedTimeSecondsStandard(data, flagsInt)
        val runTime = if (runTimeStd != 0) runTimeStd else readElapsedTimeSecondsVendorLegacy(data, flagsInt)


        var heartRate: Int? = null
        posHeartRate?.let {
            heartRate = data[it].toInt() and 0xFF
        }

        return FitnessMetrics(speed, incline, distance, calories, runTime, null, heartRate)
    }

    private fun formatSecondsToMMSS(seconds: Int): String =
        String.format("%02d:%02d", seconds / 60, seconds % 60)

    private fun has(flags: Int, bit: Int) = (flags and (1 shl bit)) != 0
    private fun u16(lo: Byte, hi: Byte) = (lo.toInt() and 0xFF) or ((hi.toInt() and 0xFF) shl 8)

    // Reads Elapsed Time (seconds) from FTMS Treadmill Data without affecting your other offsets.
    private fun readElapsedTimeSecondsStandard(data: ByteArray, flags: Int): Int {
        // If More Data bit (bit 0) == 1, Instantaneous Speed might be omitted in this notification.
        var idx = if (has(flags, 0)) 2 else 4  // 2 for flags + [optional] 2 for speed
        if (has(flags, 1)) idx += 2   // Average Speed
        if (has(flags, 2)) idx += 3   // Total Distance (24-bit)
        if (has(flags, 3)) idx += 4   // Incline + Ramp Angle
        if (has(flags, 4)) idx += 4   // Elevation Gain
        if (has(flags, 5)) idx += 2   // Instantaneous Pace
        if (has(flags, 6)) idx += 2   // Average Pace
        if (has(flags, 7)) idx += 2   // Total Energy
        if (has(flags, 8)) idx += 2   // Energy per Hour
        if (has(flags, 9)) idx += 1   // Energy per Minute
        if (has(flags,10)) idx += 1   // Heart Rate
        if (has(flags,11)) idx += 1   // METs

        return if (has(flags,12) && idx + 1 < data.size) {
            u16(data[idx], data[idx + 1]).coerceIn(0, 24 * 60 * 60)
        } else 0
    }

    // Fallback for non-compliant treadmills that put "runtime" at bit 10 right after calories (your old layout)
    private fun readElapsedTimeSecondsVendorLegacy(data: ByteArray, flags: Int): Int {
        var idx = 4 // flags(2) + speed(2)
        if (has(flags, 2)) idx += 3 // Total Distance
        if (has(flags, 3)) idx += 4 // Incline + Ramp
        if (has(flags, 7)) idx += 2 // Calories (Total Energy)
        return if (has(flags,10) && idx + 1 < data.size) {
            u16(data[idx], data[idx + 1]).coerceIn(0, 24 * 60 * 60)
        } else 0
    }


}