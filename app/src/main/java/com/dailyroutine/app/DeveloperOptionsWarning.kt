package com.dailyroutine.app

import android.content.Context
import android.provider.Settings

internal object DeveloperOptionsWarning {
    private const val PREFS_APP = "app_prefs"
    private const val KEY_DISMISSED = "dev_options_warning_dismissed"

    fun areEnabled(context: Context): Boolean = runCatching {
        Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
            0
        ) != 0
    }.getOrDefault(false)

    fun isDismissed(context: Context): Boolean =
        context.getSharedPreferences(PREFS_APP, Context.MODE_PRIVATE).getBoolean(KEY_DISMISSED, false)

    fun dismiss(context: Context) {
        context.getSharedPreferences(PREFS_APP, Context.MODE_PRIVATE).edit().putBoolean(KEY_DISMISSED, true).apply()
    }
}
