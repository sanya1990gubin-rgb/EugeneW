package com.example.features.settings

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Проверка статуса браузера по умолчанию и запуск системного окна выбора (RoleManager / Settings).
 */
object DefaultBrowserHelper {

    fun isDefaultBrowser(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                    return roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
                }
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            val resolveInfo = context.packageManager.resolveActivity(
                intent,
                PackageManager.MATCH_DEFAULT_ONLY,
            )
            resolveInfo?.activityInfo?.packageName == context.packageName
        } catch (_: Exception) {
            false
        }
    }

    fun createDefaultBrowserChooserIntent(context: Context): Intent? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null &&
                    roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER) &&
                    !roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
                ) {
                    return roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
                }
            }
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        } catch (_: Exception) {
            try {
                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            } catch (_: Exception) {
                null
            }
        }
    }

    fun createFallbackSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
}
