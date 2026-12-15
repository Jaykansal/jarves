package com.jarvis.s25ultra.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.sqrt

data class RobotSensorSnapshot(
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val lightLux: Float = 120f,
    val isCovered: Boolean = false
)

class RobotSensorCore(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    private val _snapshot = MutableStateFlow(RobotSensorSnapshot())
    val snapshot: StateFlow<RobotSensorSnapshot> = _snapshot.asStateFlow()

    private var onShakeCallback: (() -> Unit)? = null
    private var lastShakeTimeMs = 0L

    fun start(onShake: (() -> Unit)? = null) {
        onShakeCallback = onShake
        accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        lightSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        proximitySensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        onShakeCallback = null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                // Normalize subtle tilt (-1..1) for holographic parallax
                val tx = (-ax / 6.5f).coerceIn(-1f, 1f)
                val ty = ((ay - 5f) / 6.5f).coerceIn(-1f, 1f)
                _snapshot.update { it.copy(tiltX = tx, tiltY = ty) }

                val mag = sqrt(ax * ax + ay * ay + az * az)
                if (mag > 20.5f) {
                    val now = System.currentTimeMillis()
                    if (now - lastShakeTimeMs > 2500L) {
                        lastShakeTimeMs = now
                        onShakeCallback?.invoke()
                    }
                }
            }
            Sensor.TYPE_LIGHT -> {
                _snapshot.update { it.copy(lightLux = event.values[0]) }
            }
            Sensor.TYPE_PROXIMITY -> {
                val maxRange = event.sensor.maximumRange
                val near = event.values[0] < maxRange && event.values[0] < 4f
                _snapshot.update { it.copy(isCovered = near) }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun pulseHaptic(durationMs: Long = 24L, amplitude: Int = 150) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        }
    }

    fun readFullHardwareDiagnostics(): String {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val availRamGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)

        val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val tempC = tempTenths / 10.0
        val s = _snapshot.value

        return "RAM: %.1f/%.1f GB free | Temp: %.1f°C | Ambient Light: %.0f lux".format(
            availRamGb, totalRamGb, tempC, s.lightLux
        )
    }
}
