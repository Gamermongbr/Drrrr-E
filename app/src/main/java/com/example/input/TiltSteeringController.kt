package com.example.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.atan2

class TiltSteeringController(
    private val context: Context,
    private val onSteerChanged: (Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var active = false
    private var zeroOffsetRad = 0f
    private var lastRawTiltRad = 0f
    private var sensitivity = 1.15f
    private var filteredSteer = 0f

    fun setSensitivity(value: Float) {
        sensitivity = value.coerceIn(0.6f, 2.0f)
    }

    fun calibrateCenter() {
        zeroOffsetRad = lastRawTiltRad
    }

    fun start() {
        if (active || sensorManager == null || accelSensor == null) return
        active = true
        sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        if (!active) return
        active = false
        sensorManager?.unregisterListener(this)
        filteredSteer = 0f
        onSteerChanged(0f)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!active || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]

        val rotation = getDisplayRotation()
        // Map gravity vector into steering tilt angle based on screen orientation
        val rawTilt = when (rotation) {
            Surface.ROTATION_90 -> atan2(ay.toDouble(), kotlin.math.hypot(ax.toDouble(), az.toDouble())).toFloat()
            Surface.ROTATION_270 -> atan2(-ay.toDouble(), kotlin.math.hypot(ax.toDouble(), az.toDouble())).toFloat()
            Surface.ROTATION_180 -> atan2(ax.toDouble(), kotlin.math.hypot(ay.toDouble(), az.toDouble())).toFloat()
            else -> atan2(-ax.toDouble(), kotlin.math.hypot(ay.toDouble(), az.toDouble())).toFloat()
        }
        lastRawTiltRad = rawTilt

        val delta = rawTilt - zeroOffsetRad
        // ~35 degrees (0.61 rad) full lock divided by sensitivity
        val maxAngle = 0.62f / sensitivity
        var norm = (delta / maxAngle).coerceIn(-1f, 1f)
        // Subtle 4% center deadzone to hold straight line effortlessly
        if (abs(norm) < 0.045f) norm = 0f
        else norm = ((abs(norm) - 0.045f) / 0.955f) * if (norm > 0) 1f else -1f

        filteredSteer += (norm - filteredSteer) * 0.35f
        onSteerChanged(filteredSteer)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @Suppress("DEPRECATION")
    private fun getDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.rotation ?: Surface.ROTATION_0
        } else {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
    }
}
