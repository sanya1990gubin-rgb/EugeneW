package com.example.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import com.example.core.model.DeviceLayoutMode

enum class DeviceFormFactor {
    PHONE,
    TABLET,
}

@Immutable
data class DeviceLayoutInfo(
    val detectedType: DeviceFormFactor = DeviceFormFactor.PHONE,
    val effectiveType: DeviceFormFactor = DeviceFormFactor.PHONE,
    val mode: DeviceLayoutMode = DeviceLayoutMode.AUTO,
    val smallestWidthDp: Int = 412,
    val windowWidthDp: Int = 412,
    val windowHeightDp: Int = 915,
) {
    val isTablet: Boolean get() = effectiveType == DeviceFormFactor.TABLET
    val isLandscape: Boolean get() = windowWidthDp > windowHeightDp
    val isTabletPortrait: Boolean get() = isTablet && !isLandscape
    val isTabletLandscape: Boolean get() = isTablet && isLandscape
    val detectionLabelRu: String
        get() = when (detectedType) {
            DeviceFormFactor.TABLET -> "Планшет (${smallestWidthDp} dp)"
            DeviceFormFactor.PHONE -> "Телефон (${smallestWidthDp} dp)"
        }
}

val LocalDeviceLayoutInfo = staticCompositionLocalOf { DeviceLayoutInfo() }

/**
 * Определяет тип устройства (телефон / планшет) по наименьшей ширине экрана и размерам окна,
 * с поддержкой складных устройств и ручного переопределения в настройках.
 */
fun detectDeviceFormFactor(
    smallestScreenWidthDp: Int,
    screenWidthDp: Int,
    screenHeightDp: Int,
): DeviceFormFactor {
    val minDim = minOf(screenWidthDp, screenHeightDp)
    val maxDim = maxOf(screenWidthDp, screenHeightDp)
    return if (smallestScreenWidthDp >= 600 || (minDim >= 600 && maxDim >= 720)) {
        DeviceFormFactor.TABLET
    } else {
        DeviceFormFactor.PHONE
    }
}

fun resolveEffectiveDeviceFormFactor(
    detected: DeviceFormFactor,
    mode: DeviceLayoutMode,
): DeviceFormFactor = when (mode) {
    DeviceLayoutMode.AUTO -> detected
    DeviceLayoutMode.PHONE -> DeviceFormFactor.PHONE
    DeviceLayoutMode.TABLET -> DeviceFormFactor.TABLET
}

@Composable
fun rememberDeviceLayoutInfo(mode: DeviceLayoutMode): DeviceLayoutInfo {
    val config = LocalConfiguration.current
    val sw = config.smallestScreenWidthDp
    val w = config.screenWidthDp
    val h = config.screenHeightDp
    return remember(sw, w, h, mode) {
        val detected = detectDeviceFormFactor(
            smallestScreenWidthDp = sw,
            screenWidthDp = w,
            screenHeightDp = h,
        )
        val effective = resolveEffectiveDeviceFormFactor(detected, mode)
        DeviceLayoutInfo(
            detectedType = detected,
            effectiveType = effective,
            mode = mode,
            smallestWidthDp = sw,
            windowWidthDp = w,
            windowHeightDp = h,
        )
    }
}
