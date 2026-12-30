package com.example.core.motion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.core.model.AnimationMode
import com.example.core.model.BrowserSettings

/**
 * Профиль анимаций EugeneW 1.3 «Живой браузер»:
 * учитывает выбранный режим («Максимум» / «Спокойно» / «Выкл»), системную настройку
 * «Уменьшить движение» (ANIMATOR_DURATION_SCALE) и режим экономии батареи.
 */
val LocalEffectiveAnimationMode = compositionLocalOf { AnimationMode.MAXIMUM }

fun readSystemMotionReduction(context: Context): Pair<Boolean, Boolean> {
    val animatorScale = try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    } catch (_: Exception) {
        1f
    }
    val powerSave = try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isPowerSaveMode == true
    } catch (_: Exception) {
        false
    }
    val reduceMotion = animatorScale <= 0.05f
    return reduceMotion to powerSave
}

fun resolveEffectiveAnimationMode(
    settings: BrowserSettings,
    systemReduceMotion: Boolean,
    powerSaveMode: Boolean,
): AnimationMode {
    if (!settings.animationsEnabled || settings.animationMode == AnimationMode.OFF) {
        return AnimationMode.OFF
    }
    if (settings.respectSystemMotion) {
        if (systemReduceMotion) return AnimationMode.OFF
        if (powerSaveMode && settings.animationMode == AnimationMode.MAXIMUM) {
            return AnimationMode.CALM
        }
    }
    return settings.animationMode
}

@Composable
fun rememberEffectiveAnimationMode(settings: BrowserSettings): AnimationMode {
    val context = LocalContext.current
    var sysFlags by remember(context) { mutableStateOf(readSystemMotionReduction(context)) }

    DisposableEffect(context, settings.respectSystemMotion) {
        if (!settings.respectSystemMotion) {
            return@DisposableEffect onDispose { }
        }
        val refresh = { sysFlags = readSystemMotionReduction(context) }
        refresh()

        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                refresh()
            }
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                refresh()
            }
        }
        try {
            context.registerReceiver(
                powerReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            )
        } catch (_: Exception) {
        }
        try {
            context.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                observer,
            )
        } catch (_: Exception) {
        }

        onDispose {
            try {
                context.unregisterReceiver(powerReceiver)
            } catch (_: Exception) {
            }
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
            }
        }
    }

    return remember(settings.animationsEnabled, settings.animationMode, settings.respectSystemMotion, sysFlags) {
        resolveEffectiveAnimationMode(settings, sysFlags.first, sysFlags.second)
    }
}

object MotionProfile {
    fun durationScale(mode: AnimationMode): Float = when (mode) {
        AnimationMode.MAXIMUM -> 1f
        AnimationMode.CALM -> 0.72f
        AnimationMode.OFF -> 0f
    }

    fun allowParticles(mode: AnimationMode): Boolean = mode == AnimationMode.MAXIMUM

    fun allowAmbientMotion(mode: AnimationMode): Boolean = mode != AnimationMode.OFF
}
