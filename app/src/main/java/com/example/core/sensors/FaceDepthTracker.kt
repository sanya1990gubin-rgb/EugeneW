package com.example.core.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Display
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Смещение точки обзора пользователя ([-1f..1f] по X/Y и относительная глубина [0f..1f])
 * для эффекта объёмного интерфейса «окна вглубь экрана».
 */
@Immutable
data class DepthParallaxState(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val depth: Float = 0.5f,
    val isFaceDetected: Boolean = false,
)

val LocalDepthParallax = compositionLocalOf { DepthParallaxState() }

private data class FaceDetectionResult(
    val normX: Float, // -1 (лево) .. +1 (право)
    val normY: Float, // -1 (верх) .. +1 (низ)
    val scale: Float, // 0 (далеко) .. 1 (близко)
    val confidence: Float,
)

/**
 * Собственный офлайн-алгоритм отслеживания положения лица по фронтальной камере (Camera2 + YCbCr):
 * 1. Берёт миниатюрные YUV_420_888 кадры на фоновом потоке без сохранения и отправки куда-либо.
 * 2. Строит сетку плотности тона кожи (YCbCr с компенсацией яркости) + локального контраста
 *    черт лица (глаза/брови/рот) + оценки горизонтальной симметрии.
 * 3. Находит устойчивый центр лица и его размер (приближение/отдаление),
 *    а затем плавно сглаживает координаты адаптивным фильтром.
 */
@Composable
fun rememberFaceDepthTracker(
    enabled: Boolean,
    hasCameraPermission: Boolean,
): DepthParallaxState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var parallaxState by remember { mutableStateOf(DepthParallaxState()) }

    DisposableEffect(context, lifecycleOwner, enabled, hasCameraPermission) {
        if (!enabled || !hasCameraPermission) {
            parallaxState = DepthParallaxState()
            return@DisposableEffect onDispose { }
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            parallaxState = DepthParallaxState()
            return@DisposableEffect onDispose { }
        }

        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val displayManager = context.getSystemService(DisplayManager::class.java)
        if (cameraManager == null) {
            return@DisposableEffect onDispose { }
        }

        val thread = HandlerThread("ew_face_depth_tracker").apply { start() }
        val bgHandler = Handler(thread.looper)
        val mainHandler = Handler(Looper.getMainLooper())

        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var imageReader: ImageReader? = null
        var isClosed = false

        var sensorOrientation = 270
        var smoothX = 0f
        var smoothY = 0f
        var smoothDepth = 0.5f
        var lastSeenNanos = 0L
        var lastAnalysisNanos = 0L

        val detector = CustomFaceRegionDetector()

        fun findFrontCameraId(): String? {
            return try {
                cameraManager.cameraIdList.firstOrNull { id ->
                    val chars = cameraManager.getCameraCharacteristics(id)
                    chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
                }
            } catch (_: Exception) {
                null
            }
        }

        fun closeCamera() {
            try {
                captureSession?.stopRepeating()
            } catch (_: Exception) {
            }
            try {
                captureSession?.close()
            } catch (_: Exception) {
            }
            captureSession = null
            try {
                cameraDevice?.close()
            } catch (_: Exception) {
            }
            cameraDevice = null
            try {
                imageReader?.close()
            } catch (_: Exception) {
            }
            imageReader = null
        }

        @SuppressLint("MissingPermission")
        fun openCamera() {
            if (isClosed || cameraDevice != null) return
            val frontId = findFrontCameraId() ?: return
            try {
                val chars = cameraManager.getCameraCharacteristics(frontId)
                sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
                val configMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val sizes = configMap?.getOutputSizes(ImageFormat.YUV_420_888)
                val chosenSize = sizes
                    ?.filter { it.width >= 160 && it.height >= 120 }
                    ?.minByOrNull { it.width * it.height }
                    ?: sizes?.minByOrNull { it.width * it.height }
                    ?: return

                val reader = ImageReader.newInstance(
                    chosenSize.width,
                    chosenSize.height,
                    ImageFormat.YUV_420_888,
                    2,
                )
                imageReader = reader

                reader.setOnImageAvailableListener({ r ->
                    val image = try {
                        r.acquireLatestImage()
                    } catch (_: Exception) {
                        null
                    } ?: return@setOnImageAvailableListener

                    try {
                        val now = System.nanoTime()
                        // Анализируем ~12–15 раз в секунду: плавно и экономично для батареи
                        if (now - lastAnalysisNanos < 66_000_000L) {
                            return@setOnImageAvailableListener
                        }
                        lastAnalysisNanos = now

                        val displayRotationDeg = when (
                            displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
                        ) {
                            Surface.ROTATION_90 -> 90
                            Surface.ROTATION_180 -> 180
                            Surface.ROTATION_270 -> 270
                            else -> 0
                        }
                        val totalRot = (sensorOrientation - displayRotationDeg + 360) % 360

                        val det = detector.detect(image, totalRot)
                        if (det != null) {
                            lastSeenNanos = now
                            // Адаптивное сглаживание: в покое убирает микрошум, при движении реагирует быстро
                            val dx = abs(det.normX - smoothX)
                            val dy = abs(det.normY - smoothY)
                            val alpha = (0.18f + (dx + dy) * 0.42f).coerceIn(0.18f, 0.52f)
                            smoothX += (det.normX - smoothX) * alpha
                            smoothY += (det.normY - smoothY) * alpha
                            smoothDepth += (det.scale - smoothDepth) * 0.16f
                            val nextState = DepthParallaxState(
                                offsetX = smoothX.coerceIn(-1f, 1f),
                                offsetY = smoothY.coerceIn(-1f, 1f),
                                depth = smoothDepth.coerceIn(0f, 1f),
                                isFaceDetected = true,
                            )
                            mainHandler.post { if (!isClosed) parallaxState = nextState }
                        } else if (now - lastSeenNanos > 900_000_000L) {
                            smoothX *= 0.88f
                            smoothY *= 0.88f
                            smoothDepth += (0.5f - smoothDepth) * 0.12f
                            val nextState = DepthParallaxState(
                                offsetX = smoothX,
                                offsetY = smoothY,
                                depth = smoothDepth,
                                isFaceDetected = false,
                            )
                            mainHandler.post { if (!isClosed) parallaxState = nextState }
                        }
                    } finally {
                        image.close()
                    }
                }, bgHandler)

                cameraManager.openCamera(
                    frontId,
                    object : CameraDevice.StateCallback() {
                        override fun onOpened(device: CameraDevice) {
                            if (isClosed) {
                                device.close()
                                return
                            }
                            cameraDevice = device
                            val surface = reader.surface
                            try {
                                @Suppress("DEPRECATION")
                                device.createCaptureSession(
                                    listOf(surface),
                                    object : CameraCaptureSession.StateCallback() {
                                        override fun onConfigured(session: CameraCaptureSession) {
                                            if (isClosed) {
                                                session.close()
                                                return
                                            }
                                            captureSession = session
                                            try {
                                                val req = device.createCaptureRequest(
                                                    CameraDevice.TEMPLATE_PREVIEW,
                                                ).apply {
                                                    addTarget(surface)
                                                    set(
                                                        CaptureRequest.CONTROL_AF_MODE,
                                                        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                                                    )
                                                }
                                                session.setRepeatingRequest(req.build(), null, bgHandler)
                                            } catch (_: Exception) {
                                            }
                                        }

                                        override fun onConfigureFailed(session: CameraCaptureSession) = Unit
                                    },
                                    bgHandler,
                                )
                            } catch (_: Exception) {
                                closeCamera()
                            }
                        }

                        override fun onDisconnected(device: CameraDevice) {
                            device.close()
                            cameraDevice = null
                        }

                        override fun onError(device: CameraDevice, error: Int) {
                            device.close()
                            cameraDevice = null
                        }
                    },
                    bgHandler,
                )
            } catch (_: Exception) {
                closeCamera()
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> bgHandler.post { openCamera() }
                Lifecycle.Event.ON_PAUSE -> bgHandler.post { closeCamera() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            bgHandler.post { openCamera() }
        }

        onDispose {
            isClosed = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            bgHandler.post {
                closeCamera()
                thread.quitSafely()
            }
            parallaxState = DepthParallaxState()
        }
    }

    return parallaxState
}

/**
 * Компактный собственный детектор лица по сетке YCbCr:
 * - Комбинирует вероятность цвета кожи + внутренний контраст черт (глаза/брови/рот) +
 *   горизонтальную симметрию вокруг кандидата, отсеивая однотонные стены и блики.
 */
private class CustomFaceRegionDetector {
    private val gridW = 32
    private val gridH = 24
    private val luma = FloatArray(gridW * gridH)
    private val skin = FloatArray(gridW * gridH)
    private val edge = FloatArray(gridW * gridH)

    fun detect(image: Image, rotationDeg: Int): FaceDetectionResult? {
        val planes = image.planes
        if (planes.size < 3) return null
        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer
        val yRowStride = planes[0].rowStride
        val yPixStride = planes[0].pixelStride
        val uRowStride = planes[1].rowStride
        val uPixStride = planes[1].pixelStride
        val vRowStride = planes[2].rowStride
        val vPixStride = planes[2].pixelStride
        val srcW = image.width
        val srcH = image.height
        if (srcW < 8 || srcH < 8) return null

        // 1. Субсэмплинг в рабочую сетку с поворотом и зеркалированием фронтальной камеры
        var meanY = 0f
        for (gy in 0 until gridH) {
            val ny = (gy + 0.5f) / gridH
            for (gx in 0 until gridW) {
                // Зеркалим X, чтобы движение головы вправо соответствовало X > 0
                val nx = 1f - (gx + 0.5f) / gridW
                val (snx, sny) = when (rotationDeg) {
                    90 -> snyTo90(nx, ny)
                    180 -> (1f - nx) to (1f - ny)
                    270 -> snyTo270(nx, ny)
                    else -> nx to ny
                }
                val sx = (snx * (srcW - 1)).toInt().coerceIn(0, srcW - 1)
                val sy = (sny * (srcH - 1)).toInt().coerceIn(0, srcH - 1)
                val yIdx = sy * yRowStride + sx * yPixStride
                val uvx = sx / 2
                val uvy = sy / 2
                val uIdx = uvy * uRowStride + uvx * uPixStride
                val vIdx = uvy * vRowStride + uvx * vPixStride

                if (yIdx >= yBuf.limit() || uIdx >= uBuf.limit() || vIdx >= vBuf.limit()) {
                    luma[gy * gridW + gx] = 0f
                    skin[gy * gridW + gx] = 0f
                    continue
                }

                val yVal = (yBuf.get(yIdx).toInt() and 0xFF)
                val cb = (uBuf.get(uIdx).toInt() and 0xFF)
                val cr = (vBuf.get(vIdx).toInt() and 0xFF)
                val idx = gy * gridW + gx
                luma[idx] = yVal / 255f
                meanY += luma[idx]

                // Устойчивая YCbCr-модель кожи (адаптируется к тёплому и холодному свету)
                val cbDist = (cb - 104f) / 26f
                val crDist = (cr - 152f) / 24f
                val colorDistSq = cbDist * cbDist + crDist * crDist
                val lumaOk = yVal in 38..248
                skin[idx] = if (lumaOk && colorDistSq < 1.35f) {
                    (1f - colorDistSq / 1.35f).coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
        }
        meanY /= (gridW * gridH)

        // 2. Карта локального контраста (глаза/брови/нос/рот дают выраженные градиенты)
        for (gy in 1 until gridH - 1) {
            for (gx in 1 until gridW - 1) {
                val idx = gy * gridW + gx
                val dx = abs(luma[idx + 1] - luma[idx - 1])
                val dy = abs(luma[idx + gridW] - luma[idx - gridW])
                edge[idx] = (dx + dy).coerceIn(0f, 1f)
            }
        }

        // 3. Поиск окна лица с лучшей комбинацией кожи, контраста черт и симметрии
        val winHalfW = 3
        val winHalfH = 4
        var bestScore = 0f
        var bestGx = gridW / 2
        var bestGy = gridH / 2
        val minSkinThreshold = if (meanY < 0.25f) 0.16f else 0.22f

        for (cy in winHalfH until gridH - winHalfH) {
            for (cx in winHalfW until gridW - winHalfW) {
                var skinSum = 0f
                var edgeSum = 0f
                var symDiff = 0f
                var samples = 0
                for (oy in -winHalfH..winHalfH) {
                    val rowOff = (cy + oy) * gridW
                    for (ox in -winHalfW..winHalfW) {
                        val idx = rowOff + cx + ox
                        skinSum += skin[idx]
                        edgeSum += edge[idx] * (0.35f + 0.65f * skin[idx])
                        samples++
                    }
                    // Сравниваем левую и правую половины окна (лицо симметрично)
                    for (ox in 1..winHalfW) {
                        val left = luma[rowOff + cx - ox]
                        val right = luma[rowOff + cx + ox]
                        symDiff += abs(left - right)
                    }
                }
                val avgSkin = skinSum / samples
                if (avgSkin < minSkinThreshold) continue
                val avgEdge = edgeSum / samples
                val avgSymDiff = symDiff / (winHalfW * (winHalfH * 2 + 1))
                val symmetryBonus = (1f - avgSymDiff * 2.2f).coerceIn(0.25f, 1f)
                // Небольшой приоритет центру кадра
                val centerBias = 1f - 0.14f * (abs(cx - gridW / 2f) / (gridW / 2f))
                val score = avgSkin * (0.45f + avgEdge * 2.4f) * symmetryBonus * centerBias
                if (score > bestScore) {
                    bestScore = score
                    bestGx = cx
                    bestGy = cy
                }
            }
        }

        if (bestScore < 0.08f) return null

        // 4. Уточняем центр тяжести и масштаб (глубину) вокруг найденного пика
        var wSum = 0f
        var xSum = 0f
        var ySum = 0f
        var spreadSum = 0f
        val refineR = 6
        val minY = (bestGy - refineR).coerceAtLeast(0)
        val maxY = (bestGy + refineR).coerceAtMost(gridH - 1)
        val minX = (bestGx - refineR).coerceAtLeast(0)
        val maxX = (bestGx + refineR).coerceAtMost(gridW - 1)

        for (y in minY..maxY) {
            for (x in minX..maxX) {
                val w = skin[y * gridW + x]
                if (w > 0.15f) {
                    wSum += w
                    xSum += x * w
                    ySum += y * w
                    val dx = x - bestGx
                    val dy = y - bestGy
                    spreadSum += sqrt((dx * dx + dy * dy).toFloat()) * w
                }
            }
        }
        if (wSum < 1.2f) return null

        val fx = xSum / wSum
        val fy = ySum / wSum
        val normX = ((fx / (gridW - 1f)) * 2f - 1f).coerceIn(-1f, 1f)
        val normY = ((fy / (gridH - 1f)) * 2f - 1f).coerceIn(-1f, 1f)
        val avgSpread = spreadSum / wSum
        val scale = ((avgSpread - 1.5f) / 3.6f).coerceIn(0f, 1f)

        return FaceDetectionResult(
            normX = normX,
            normY = normY,
            scale = scale,
            confidence = bestScore.coerceIn(0f, 1f),
        )
    }

    private fun snyTo90(nx: Float, ny: Float): Pair<Float, Float> = ny to (1f - nx)
    private fun snyTo270(nx: Float, ny: Float): Pair<Float, Float> = (1f - ny) to nx
}
