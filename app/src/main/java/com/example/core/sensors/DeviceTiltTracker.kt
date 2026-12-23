package com.example.core.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

@Immutable
data class DeviceTiltState(
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
)

/**
 * Отслеживает наклон телефона через гироскоп / вектор вращения.
 * При запуске (или включении) фиксирует стартовое положение устройства и
 * отдаёт плавный относительный угол, чтобы логотип мог поворачиваться «лицом» к пользователю.
 */
@Composable
fun rememberDeviceTiltState(enabled: Boolean): DeviceTiltState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var state by remember { mutableStateOf(DeviceTiltState()) }

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            state = DeviceTiltState()
            return@DisposableEffect onDispose { }
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val accelSensor = if (rotationSensor == null) {
            sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        } else {
            null
        }
        val activeSensor = rotationSensor ?: accelSensor
        if (sensorManager == null || activeSensor == null) {
            return@DisposableEffect onDispose { }
        }

        var hasBaseline = false
        var basePitch = 0f
        var baseRoll = 0f
        var smoothPitch = 0f
        var smoothRoll = 0f
        var registered = false

        val rotMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)

        fun normalizeAngleDeg(deg: Float): Float {
            var d = deg
            while (d > 180f) d -= 360f
            while (d < -180f) d += 360f
            return d
        }

        fun updateFromAngles(pitchDeg: Float, rollDeg: Float) {
            if (!hasBaseline) {
                hasBaseline = true
                basePitch = pitchDeg
                baseRoll = rollDeg
                smoothPitch = 0f
                smoothRoll = 0f
                return
            }
            val rawDPitch = normalizeAngleDeg(pitchDeg - basePitch)
            val rawDRoll = normalizeAngleDeg(rollDeg - baseRoll)
            // Небольшая мёртвая зона устраняет дрожание в покое
            val targetPitch = if (abs(rawDPitch) < 0.8f) 0f else rawDPitch.coerceIn(-30f, 30f)
            val targetRoll = if (abs(rawDRoll) < 0.8f) 0f else rawDRoll.coerceIn(-30f, 30f)

            smoothPitch += (targetPitch - smoothPitch) * 0.14f
            smoothRoll += (targetRoll - smoothRoll) * 0.14f
            state = DeviceTiltState(pitchDeg = smoothPitch, rollDeg = smoothRoll)
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                    ?: Surface.ROTATION_0
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR ||
                    event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR
                ) {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    val (axisX, axisY) = when (rotation) {
                        Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                        Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                        Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                    }
                    SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remappedMatrix)
                    SensorManager.getOrientation(remappedMatrix, orientationAngles)
                    val pitchDeg = (orientationAngles[1] * 180f / PI.toFloat())
                    val rollDeg = (orientationAngles[2] * 180f / PI.toFloat())
                    updateFromAngles(pitchDeg, rollDeg)
                } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    val (rx, ry) = when (rotation) {
                        Surface.ROTATION_90 -> -ay to ax
                        Surface.ROTATION_180 -> -ax to -ay
                        Surface.ROTATION_270 -> ay to -ax
                        else -> ax to ay
                    }
                    val pitchDeg = atan2(ry, hypot(rx, az)) * 180f / PI.toFloat()
                    val rollDeg = atan2(-rx, hypot(ry, az)) * 180f / PI.toFloat()
                    updateFromAngles(pitchDeg, rollDeg)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun startListening() {
            if (!registered) {
                hasBaseline = false
                sensorManager.registerListener(listener, activeSensor, SensorManager.SENSOR_DELAY_GAME)
                registered = true
            }
        }

        fun stopListening() {
            if (registered) {
                sensorManager.unregisterListener(listener)
                registered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> startListening()
                Lifecycle.Event.ON_PAUSE -> stopListening()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            startListening()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopListening()
            state = DeviceTiltState()
        }
    }

    return state
}
