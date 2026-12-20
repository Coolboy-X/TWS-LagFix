package com.latencyremover.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Android settings screens the app can send the user to, plus the check that
 * the screen actually exists on this build before offering a button.
 */
object SettingsIntents {

    fun bluetoothSettings(): Intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)

    fun notificationSettings(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun appDetailsSettings(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        )

    /**
     * Whether the device actually offers this screen. Some builds omit it.
     */
    fun canResolve(context: Context, intent: Intent): Boolean =
        try {
            context.packageManager.resolveActivity(intent, 0) != null
        } catch (error: RuntimeException) {
            false
        }
}
