package com.example.core.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Разрешения, используемые браузером.
 * Широкие разрешения к хранилищу/медиа намеренно не используются —
 * загрузка файлов работает через встроенный Photo Picker / SAF (Play Policy).
 */
enum class BrowserPermissionType(val androidPermission: String?) {
    CAMERA(Manifest.permission.CAMERA),
    MICROPHONE(Manifest.permission.RECORD_AUDIO),
    LOCATION(Manifest.permission.ACCESS_COARSE_LOCATION),
    NOTIFICATIONS(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        },
    ),
    FILES_SAFE_PICKER(null),
}

object BrowserPermissionsHelper {
    fun isGranted(context: Context, type: BrowserPermissionType): Boolean {
        val perm = type.androidPermission ?: return true
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun snapshotStatuses(context: Context): Map<BrowserPermissionType, Boolean> =
        BrowserPermissionType.entries.associateWith { isGranted(context, it) }

    fun createAppSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
