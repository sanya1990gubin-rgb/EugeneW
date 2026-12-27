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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

@Immutable
data class DeviceTiltState(
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val twistDeg: Float = 0f,
)

/**
 * Хранилище углов наклона для отложенного чтения строго внутри `graphicsLayer { ... }`:
 * обновление гироскопа на 100–200 Гц вызывает **0 рекомпозиций** главного экрана.
 */
@Stable
class DeviceTiltStateHolder {
    var pitchDeg by mutableFloatStateOf(0f)
        internal set
    var rollDeg by mutableFloatStateOf(0f)
        internal set
    var twistDeg by mutableFloatStateOf(0f)
        internal set

    internal fun reset() {
        pitchDeg = 0f
        rollDeg = 0f
        twistDeg = 0f
    }
}

private const val RAD_TO_DEG = (180.0 / PI).toFloat()

/**
 * Высокоточный 3D-трекер наклона устройства без gimbal lock (в том числе при вертикальном
 * положении ~60–95° и диагональных углах, оптимально для Poco F6 / HyperOS 120 Гц):
 *
 * 1. Приоритет отдаётся TYPE_GAME_ROTATION_VECTOR (аппаратный гироскоп + акселерометр без
 *    магнитного дрейфа в помещениях), затем TYPE_ROTATION_VECTOR, TYPE_GRAVITY и TYPE_ACCELEROMETER.
 * 2. Вместо углов Эйлера (getOrientation), которые «ломаются» при вертикальном удержании,
 *    вычисляется точная относительная матрица R_rel = R0^T * R_cur и логарифмическое
 *    отображение Родрига (ось-угол) непосредственно в координатах экрана.
 * 3. Сглаживание нормировано по реальному времени dt (event.timestamp), поэтому отклик
 *    одинаково плавный на 60 Гц, 100 Гц и 200 Гц IMU.
 */
@Composable
fun rememberDeviceTiltState(enabled: Boolean): DeviceTiltState {
    val holder = rememberDeviceTiltHolder(enabled)
    return DeviceTiltState(
        pitchDeg = holder.pitchDeg,
        rollDeg = holder.rollDeg,
        twistDeg = holder.twistDeg,
    )
}

@Composable
fun rememberDeviceTiltHolder(enabled: Boolean): DeviceTiltStateHolder {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { DeviceTiltStateHolder() }

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            holder.reset()
            return@DisposableEffect onDispose { }
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val gravitySensor = if (rotationSensor == null) {
            sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        } else {
            null
        }
        val activeSensor = rotationSensor ?: gravitySensor
        if (sensorManager == null || activeSensor == null) {
            return@DisposableEffect onDispose { }
        }

        var hasBaseline = false
        var baselineSamples = 0
        val baseMatrix = FloatArray(9)
        var baseGx = 0f
        var baseGy = 0f
        var baseGz = 1f

        var smoothPitch = 0f
        var smoothRoll = 0f
        var smoothTwist = 0f
        var lastTimestampNanos = 0L
        var lastRotation = -1
        var registered = false

        val rotMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val relMatrix = FloatArray(9)

        fun applySmoothedAngles(
            rawPitchDeg: Float,
            rawRollDeg: Float,
            rawTwistDeg: Float,
            timestampNanos: Long,
        ) {
            val dtSec = if (lastTimestampNanos > 0L && timestampNanos > lastTimestampNanos) {
                ((timestampNanos - lastTimestampNanos) * 1e-9f).coerceIn(0.002f, 0.1f)
            } else {
                0.016f
            }
            lastTimestampNanos = timestampNanos

            // Плавная субградусная мёртвая зона без резкого «щелчка» у нуля
            fun applySoftDeadzoneAndLimit(angleDeg: Float, deadzone: Float, linearLimit: Float, maxLimit: Float): Float {
                val a = abs(angleDeg)
                if (a <= deadzone) return 0f
                val shifted = a - deadzone
                val clamped = if (shifted <= linearLimit) {
                    shifted
                } else {
                    val knee = (maxLimit - linearLimit).coerceAtLeast(1f)
                    linearLimit + knee * tanh((shifted - linearLimit) / knee)
                }
                return clamped * sign(angleDeg)
            }

            // Точное 1:1 отслеживание поворота телефона вплоть до 62° по осям X/Y (мягкий предел 76°)
            // и до 40° по оси Z (мягкий предел 52°), чтобы логотип не исчезал «ребром» на 90°.
            val targetPitch = applySoftDeadzoneAndLimit(rawPitchDeg, deadzone = 0.25f, linearLimit = 62f, maxLimit = 76f)
            val targetRoll = applySoftDeadzoneAndLimit(rawRollDeg, deadzone = 0.25f, linearLimit = 62f, maxLimit = 76f)
            val targetTwist = applySoftDeadzoneAndLimit(rawTwistDeg, deadzone = 0.35f, linearLimit = 40f, maxLimit = 52f)

            // Быстрая, но бархатная постоянная времени ~38 мс — логотип словно «приклеен» к взгляду на 120 Гц
            val alpha = (1f - exp(-dtSec / 0.038f)).coerceIn(0.06f, 0.78f)
            smoothPitch += (targetPitch - smoothPitch) * alpha
            smoothRoll += (targetRoll - smoothRoll) * alpha
            smoothTwist += (targetTwist - smoothTwist) * alpha

            // Обновляем только при заметном изменении угла (чтение строго в graphicsLayer -> 0 рекомпозиций)
            if (abs(smoothPitch - holder.pitchDeg) > 0.03f ||
                abs(smoothRoll - holder.rollDeg) > 0.03f ||
                abs(smoothTwist - holder.twistDeg) > 0.03f
            ) {
                holder.pitchDeg = smoothPitch
                holder.rollDeg = smoothRoll
                holder.twistDeg = smoothTwist
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                    ?: Surface.ROTATION_0
                if (lastRotation != -1 && lastRotation != rotation) {
                    // При повороте экрана автоматически переснимаем базовую точку отсчёта
                    hasBaseline = false
                    baselineSamples = 0
                }
                lastRotation = rotation

                if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR ||
                    event.sensor.type == Sensor.TYPE_ROTATION_VECTOR
                ) {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    val (axisX, axisY) = when (rotation) {
                        Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                        Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                        Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                    }
                    SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remappedMatrix)

                    if (!hasBaseline) {
                        System.arraycopy(remappedMatrix, 0, baseMatrix, 0, 9)
                        hasBaseline = true
                        baselineSamples = 1
                        lastTimestampNanos = event.timestamp
                        return
                    }

                    // Вычисляем точную относительную матрицу R_rel = R0^T * R_cur в осях экрана
                    // (без угла Эйлера — нет gimbal lock даже строго вертикально на 90°!)
                    for (r in 0..2) {
                        val b0 = baseMatrix[r]
                        val b1 = baseMatrix[3 + r]
                        val b2 = baseMatrix[6 + r]
                        for (c in 0..2) {
                            relMatrix[r * 3 + c] =
                                b0 * remappedMatrix[c] +
                                    b1 * remappedMatrix[3 + c] +
                                    b2 * remappedMatrix[6 + c]
                        }
                    }

                    val m00 = relMatrix[0]
                    val m01 = relMatrix[1]
                    val m02 = relMatrix[2]
                    val m10 = relMatrix[3]
                    val m11 = relMatrix[4]
                    val m12 = relMatrix[5]
                    val m20 = relMatrix[6]
                    val m21 = relMatrix[7]
                    val m22 = relMatrix[8]

                    val trace = (m00 + m11 + m22).coerceIn(-1f, 3f)
                    val cosTheta = ((trace - 1f) * 0.5f).coerceIn(-1f, 1f)
                    val theta = acos(cosTheta)
                    val sinTheta = sin(theta)
                    val logScale = when {
                        theta < 1e-4f -> 0.5f
                        abs(sinTheta) < 1e-3f -> 0f
                        else -> theta / (2f * sinTheta)
                    }

                    val rxDeg = (m21 - m12) * logScale * RAD_TO_DEG
                    val ryDeg = (m02 - m20) * logScale * RAD_TO_DEG
                    val rzDeg = (m10 - m01) * logScale * RAD_TO_DEG

                    // Стабилизируем стартовую точку по первым 3 кадрам, если рука ещё чуть дрогнула
                    if (baselineSamples < 3) {
                        baselineSamples++
                        if (abs(theta * RAD_TO_DEG) < 6f) {
                            System.arraycopy(remappedMatrix, 0, baseMatrix, 0, 9)
                            lastTimestampNanos = event.timestamp
                            return
                        }
                    }

                    applySmoothedAngles(
                        rawPitchDeg = rxDeg,
                        rawRollDeg = ryDeg,
                        rawTwistDeg = rzDeg,
                        timestampNanos = event.timestamp,
                    )
                } else {
                    // Векторный fallback без gimbal lock по гравитации/акселерометру
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    val (gxRaw, gyRaw) = when (rotation) {
                        Surface.ROTATION_90 -> -ay to ax
                        Surface.ROTATION_180 -> -ax to -ay
                        Surface.ROTATION_270 -> ay to -ax
                        else -> ax to ay
                    }
                    val norm = sqrt(gxRaw * gxRaw + gyRaw * gyRaw + az * az)
                    if (norm < 1e-3f) return
                    val gx = gxRaw / norm
                    val gy = gyRaw / norm
                    val gz = az / norm

                    if (!hasBaseline) {
                        baseGx = gx
                        baseGy = gy
                        baseGz = gz
                        hasBaseline = true
                        lastTimestampNanos = event.timestamp
                        return
                    }

                    // Ось-угол между базовой гравитацией и текущей (корректно работает и вертикально)
                    val cx = baseGy * gz - baseGz * gy
                    val cy = baseGz * gx - baseGx * gz
                    val cz = baseGx * gy - baseGy * gx
                    val crossLen = sqrt(cx * cx + cy * cy + cz * cz)
                    val dot = (baseGx * gx + baseGy * gy + baseGz * gz).coerceIn(-1f, 1f)
                    val angle = atan2(crossLen, dot)
                    val factor = if (crossLen > 1e-5f) (angle / crossLen) * RAD_TO_DEG else 0f

                    applySmoothedAngles(
                        rawPitchDeg = -cx * factor,
                        rawRollDeg = -cy * factor,
                        rawTwistDeg = -cz * factor,
                        timestampNanos = event.timestamp,
                    )
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun startListening() {
            if (!registered) {
                hasBaseline = false
                baselineSamples = 0
                lastTimestampNanos = 0L
                smoothPitch = 0f
                smoothRoll = 0f
                smoothTwist = 0f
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
            holder.reset()
        }
    }

    return holder
}
