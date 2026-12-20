package com.latencyremover.core.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * The runtime permissions the call-mode flow can ask for.
 *
 * Microphone access is required before call mode can start. Notification
 * access is optional on Android 13 and later: without it call mode still
 * runs, but the platform hides the Stop action from the status bar.
 */
object AppPermissions {

    val notificationIsRuntimePermission: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun hasMicrophoneAccess(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    fun hasNotificationAccess(context: Context): Boolean {
        if (!notificationIsRuntimePermission) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    val microphonePermission: String
        get() = Manifest.permission.RECORD_AUDIO

    val notificationPermission: String
        get() = Manifest.permission.POST_NOTIFICATIONS
}
