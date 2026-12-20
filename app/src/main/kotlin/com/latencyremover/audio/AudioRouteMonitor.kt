package com.latencyremover.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Watches for audio route changes.
 *
 * The platform callback is event driven, so the app never polls the audio
 * stack. It also needs no permission, which keeps the route signal working
 * even when the user has declined Bluetooth access.
 */
class AudioRouteMonitor(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val handler = Handler(Looper.getMainLooper())

    private val _changes = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Emits whenever the platform's set of audio devices changes. */
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = notifyChanged()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = notifyChanged()
    }

    private var registered = false

    @Synchronized
    fun start() {
        if (registered) return
        val manager = audioManager ?: return
        try {
            manager.registerAudioDeviceCallback(callback, handler)
            registered = true
        } catch (error: SecurityException) {
            registered = false
        }
    }

    @Synchronized
    fun stop() {
        if (!registered) return
        val manager = audioManager ?: return
        try {
            manager.unregisterAudioDeviceCallback(callback)
        } catch (error: SecurityException) {
            // The callback was never registered, so there is nothing to undo.
        } finally {
            registered = false
        }
    }

    private fun notifyChanged() {
        _changes.tryEmit(Unit)
    }
}
