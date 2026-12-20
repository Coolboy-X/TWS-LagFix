package com.latencyremover.callmode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.latencyremover.MainActivity
import com.latencyremover.R
import com.latencyremover.TwsLagFixApp
import com.latencyremover.audio.AudioRouteReader
import com.latencyremover.core.model.RouteTransport
import com.latencyremover.core.permission.AppPermissions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Holds the earbuds' communication route open while call mode is on.
 *
 * How it works: Android keeps a Bluetooth headset's call link (SCO, or the LE
 * Audio call profile) alive while an app is capturing with the communication
 * audio source. This service therefore selects the earbuds' communication
 * endpoint, opens a `VOICE_COMMUNICATION` capture and discards every sample it
 * reads. Nothing is recorded, written, logged or sent anywhere.
 *
 * From Android 12 the endpoint is chosen with `setCommunicationDevice` and
 * confirmed by reading `getCommunicationDevice` back. On Android 8 to 11 the
 * legacy `startBluetoothSco` path is used and confirmed by waiting for the
 * platform to publish a Bluetooth SCO output. "Active" is only reported after
 * that confirmation and a running capture; any refusal becomes a typed failure.
 *
 * If the earbuds disconnect, the audio device callback stops the session, the
 * route and microphone are released in `finally`, and the service ends itself.
 */
class CallModeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var controller: CallModeController
    private lateinit var audioManager: AudioManager
    private lateinit var routeReader: AudioRouteReader

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var stopRequested = false

    /** Only touched on the main thread. */
    private var sessionActive = false

    /**
     * Written on the worker thread when something fails, read on the main
     * thread by [completeSession] after resources are released. Reporting the
     * failure only then keeps the screen from offering a retry while the
     * previous session is still tearing down.
     */
    @Volatile
    private var failureReason: CallModeFailure? = null

    @Volatile
    private var stopCause = StopCause.USER

    @Volatile
    private var communicationRouteRequested = false

    @Volatile
    private var legacyScoRequested = false

    @Volatile
    private var modeChanged = false

    /** Written on the worker thread, read on the main thread by callbacks. */
    @Volatile
    private var endpointDeviceId = -1

    /** Only touched on the main thread. */
    private var callbackRegistered = false

    /** Latest start id, so a pending stopSelf never kills a newer start. */
    private var lastStartId = 0

    /** Guards the final teardown so it runs at most once per session. */
    private val finishStarted = AtomicBoolean(false)

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = checkEndpointStillAvailable()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = checkEndpointStillAvailable()
    }

    override fun onCreate() {
        super.onCreate()
        controller = (application as TwsLagFixApp).container.callModeController
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        routeReader = AudioRouteReader(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_START -> handleStart()
            ACTION_STOP -> handleStop()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun handleStart() {
        if (sessionActive) return

        // Only a start accepted by the shared controller is real. A stale
        // intent (for example a cancel that arrived first) may still have
        // been started through startForegroundService, so satisfy the
        // foreground promotion before tearing it down.
        if (controller.state.value !is CallModeState.Starting) {
            if (promoteToForeground()) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            controller.onSessionEnded(StopCause.USER)
            stopSelf(lastStartId)
            return
        }

        if (!AppPermissions.hasMicrophoneAccess(this)) {
            controller.onFailed(CallModeFailure.MIC_PERMISSION)
            stopSelf(lastStartId)
            return
        }

        if (!promoteToForeground()) {
            controller.onFailed(CallModeFailure.SERVICE_UNAVAILABLE)
            stopSelf(lastStartId)
            return
        }

        sessionActive = true
        failureReason = null
        stopRequested = false
        stopCause = StopCause.USER
        communicationRouteRequested = false
        legacyScoRequested = false
        modeChanged = false
        endpointDeviceId = -1
        finishStarted.set(false)

        scope.launch { runSession() }
    }

    /** Posts the ongoing notification and enters the foreground. */
    private fun promoteToForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        true
    } catch (error: RuntimeException) {
        false
    }

    private fun handleStop() {
        controller.onStopRequested()
        if (!sessionActive) {
            // No session is running on this service instance. Finalise a
            // pending Starting/Stopping state so the UI cannot get stuck.
            controller.onSessionEnded(StopCause.USER)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf(lastStartId)
            return
        }
        requestStop(StopCause.USER)
    }

    private fun requestStop(cause: StopCause) {
        // All callers are on the main thread; the first stop cause wins so a
        // disconnect during a manual stop does not rewrite the user's choice.
        if (!stopRequested) stopCause = cause
        stopRequested = true
        audioRecord?.let { record -> runCatching { record.stop() } }
    }

    private suspend fun runSession() {
        var endpointChosen = false
        try {
            val endpoint = selectEndpoint()
            if (endpoint == null) {
                if (!stopRequested) fail(CallModeFailure.NO_EARBUDS)
                return
            }
            if (stopRequested) return
            endpointChosen = true

            val record = openRecord()
            audioRecord = record
            if (stopRequested) return

            startCapture(record)
            if (stopRequested) return
            endpointDeviceId = endpoint.deviceId
            withContext(Dispatchers.Main) { registerDeviceCallback() }
            if (stopRequested) return

            withContext(Dispatchers.Main) { updateNotification(active = true) }
            controller.onEndpointReady(endpoint.displayName)

            val buffer = ShortArray(CAPTURE_BUFFER_SHORTS)
            while (!stopRequested) {
                val read = record.read(buffer, 0, buffer.size)
                if (read < 0) {
                    if (!stopRequested) fail(CallModeFailure.MIC_UNAVAILABLE)
                    break
                }
                // Samples are deliberately discarded: call mode only needs the
                // capture to stay open so the platform keeps the call link.
            }
        } catch (error: SetupFailure) {
            if (!stopRequested) fail(error.reason)
        } catch (error: CancellationException) {
            throw error
        } catch (error: SecurityException) {
            if (!stopRequested) fail(CallModeFailure.MIC_PERMISSION)
        } catch (error: RuntimeException) {
            // Any unexpected platform failure is still reported as a typed
            // reason instead of leaving the screen on Starting or Active.
            if (!stopRequested) {
                fail(
                    if (endpointChosen) {
                        CallModeFailure.MIC_UNAVAILABLE
                    } else {
                        CallModeFailure.ROUTING_REFUSED
                    },
                )
            }
        } finally {
            releaseSessionResources()
            // NonCancellable so the service always publishes the final state
            // and removes its notification even if the scope was cancelled.
            withContext(NonCancellable + Dispatchers.Main) { completeSession() }
        }
    }

    private fun fail(reason: CallModeFailure) {
        if (failureReason != null) return
        failureReason = reason
    }

    /**
     * Selects the earbuds' communication endpoint and waits for Android to
     * confirm the switch. Returns null when there is no Bluetooth endpoint to
     * try, or when the session was asked to stop while waiting.
     */
    @Suppress("DEPRECATION")
    private suspend fun selectEndpoint(): SelectedEndpoint? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val available = try {
                audioManager.availableCommunicationDevices
            } catch (error: RuntimeException) {
                emptyList()
            }
            val candidates = available.map { info ->
                CallEndpointCandidate(
                    deviceId = info.id,
                    displayName = AudioRouteReader.displayNameOf(info),
                    transport = AudioRouteReader.transportOf(info.type),
                )
            }
            val chosen = CommunicationEndpointSelector.selectBluetoothEndpoint(candidates) ?: return null
            val device = available.firstOrNull { it.id == chosen.deviceId } ?: return null

            val accepted = try {
                // Holding MODE_IN_COMMUNICATION gives this app priority over
                // other apps' communication-device requests, as the platform
                // docs describe.
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                modeChanged = true
                audioManager.setCommunicationDevice(device)
            } catch (error: SecurityException) {
                throw SetupFailure(CallModeFailure.ROUTING_REFUSED)
            } catch (error: RuntimeException) {
                throw SetupFailure(CallModeFailure.ROUTING_REFUSED)
            }
            if (!accepted) throw SetupFailure(CallModeFailure.ROUTING_REFUSED)
            communicationRouteRequested = true

            if (!awaitCommunicationDevice(device.id)) {
                if (stopRequested) return null
                throw SetupFailure(CallModeFailure.ROUTING_REFUSED)
            }
            return SelectedEndpoint(displayName = chosen.displayName, deviceId = chosen.deviceId)
        }

        // Android 8 to 11: legacy Bluetooth SCO request.
        val hasBluetooth = try {
            routeReader.readRoutes().any { it.transport.isBluetooth }
        } catch (error: RuntimeException) {
            false
        }
        if (!hasBluetooth) return null

        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            modeChanged = true
            audioManager.isBluetoothScoOn = true
            audioManager.startBluetoothSco()
            legacyScoRequested = true
        } catch (error: SecurityException) {
            throw SetupFailure(CallModeFailure.ROUTING_REFUSED)
        } catch (error: RuntimeException) {
            throw SetupFailure(CallModeFailure.ROUTING_REFUSED)
        }

        val deadline = SystemClock.elapsedRealtime() + LEGACY_CONFIRM_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (stopRequested) return null
            val scoRoute = try {
                routeReader.readRoutes().firstOrNull { it.transport == RouteTransport.BLUETOOTH_SCO }
            } catch (error: RuntimeException) {
                null
            }
            if (scoRoute != null) {
                return SelectedEndpoint(displayName = scoRoute.displayName, deviceId = scoRoute.deviceId)
            }
            delay(CONFIRM_POLL_MS)
        }
        if (stopRequested) return null
        throw SetupFailure(CallModeFailure.ROUTING_REFUSED)
    }

    private suspend fun awaitCommunicationDevice(deviceId: Int): Boolean {
        val deadline = SystemClock.elapsedRealtime() + CONFIRM_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (stopRequested) return false
            if (currentCommunicationDeviceId() == deviceId) return true
            delay(CONFIRM_POLL_MS)
        }
        if (stopRequested) return false
        return currentCommunicationDeviceId() == deviceId
    }

    private fun currentCommunicationDeviceId(): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return try {
            audioManager.communicationDevice?.id
        } catch (error: RuntimeException) {
            null
        }
    }

    private fun openRecord(): AudioRecord {
        val minBuffer = try {
            AudioRecord.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        } catch (error: RuntimeException) {
            throw SetupFailure(CallModeFailure.MIC_UNAVAILABLE)
        }
        if (minBuffer <= 0) throw SetupFailure(CallModeFailure.MIC_UNAVAILABLE)

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, CAPTURE_BUFFER_SHORTS * 2),
            )
        } catch (error: SecurityException) {
            throw SetupFailure(CallModeFailure.MIC_PERMISSION)
        } catch (error: IllegalArgumentException) {
            throw SetupFailure(CallModeFailure.MIC_UNAVAILABLE)
        } catch (error: UnsupportedOperationException) {
            throw SetupFailure(CallModeFailure.MIC_UNAVAILABLE)
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw SetupFailure(CallModeFailure.MIC_UNAVAILABLE)
        }
        return record
    }

    private fun startCapture(record: AudioRecord) {
        try {
            record.startRecording()
        } catch (error: SecurityException) {
            throw SetupFailure(CallModeFailure.MIC_PERMISSION)
        } catch (error: IllegalStateException) {
            throw SetupFailure(CallModeFailure.MIC_UNAVAILABLE)
        }
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            throw SetupFailure(CallModeFailure.MIC_UNAVAILABLE)
        }
    }

    /** Runs on the main thread, as required for audio device callbacks. */
    private fun registerDeviceCallback() {
        if (callbackRegistered) return
        try {
            audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
            callbackRegistered = true
        } catch (error: SecurityException) {
            callbackRegistered = false
        }
    }

    /**
     * Registration callbacks also fire for our own routing change, so this
     * only ends the session when the active Bluetooth endpoint is really gone.
     */
    @Suppress("DEPRECATION")
    private fun checkEndpointStillAvailable() {
        if (!sessionActive || stopRequested) return

        val stillAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val currentId = currentCommunicationDeviceId()
            val offered = try {
                audioManager.availableCommunicationDevices
            } catch (error: SecurityException) {
                emptyList()
            }
            currentId != null &&
                currentId == endpointDeviceId &&
                offered.any {
                    it.id == endpointDeviceId && AudioRouteReader.transportOf(it.type).isBluetooth
                }
        } else {
            try {
                routeReader.readRoutes().any { it.transport == RouteTransport.BLUETOOTH_SCO }
            } catch (error: SecurityException) {
                false
            }
        }

        if (!stillAvailable) {
            controller.onStopRequested()
            requestStop(StopCause.EARBUDS_DISCONNECTED)
        }
    }

    @Suppress("DEPRECATION")
    private fun releaseSessionResources() {
        val record = audioRecord
        audioRecord = null
        if (record != null) {
            runCatching {
                if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    record.stop()
                }
            }
            runCatching { record.release() }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (communicationRouteRequested) {
                runCatching { audioManager.clearCommunicationDevice() }
            }
        } else if (legacyScoRequested) {
            runCatching { audioManager.isBluetoothScoOn = false }
            runCatching { audioManager.stopBluetoothSco() }
        }
        if (modeChanged) {
            runCatching { audioManager.mode = AudioManager.MODE_NORMAL }
        }
        communicationRouteRequested = false
        legacyScoRequested = false
        modeChanged = false
    }

    /** Runs on the main thread once the session resources are released. */
    private fun completeSession() {
        if (callbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
            callbackRegistered = false
        }
        if (!finishStarted.compareAndSet(false, true)) return

        val failure = failureReason
        val cause = stopCause
        sessionActive = false
        if (failure != null) {
            controller.onFailed(failure)
        } else {
            controller.onSessionEnded(cause)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    override fun onDestroy() {
        if (sessionActive) {
            // System-initiated destruction while active: stop capture so the
            // worker's finally block can release the route and microphone.
            requestStop(StopCause.USER)
        } else {
            scope.cancel()
        }
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        // Create every time so an existing install picks up the channel's new
        // "Low latency mode" name/description; other user channel settings stay.
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * Refreshes the ongoing notification after the endpoint is confirmed so
     * the collapsed and expanded text match the real state. Skipped when a
     * stop is already underway or notifications are not allowed.
     */
    private fun updateNotification(active: Boolean) {
        if (!sessionActive || stopRequested) return
        if (!AppPermissions.hasNotificationAccess(this)) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(active)) }
    }

    private fun buildNotification(active: Boolean = false): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = getString(
            if (active) R.string.notification_text else R.string.notification_text_starting,
        )
        val bigText = getString(
            if (active) R.string.notification_big_text else R.string.notification_big_text_starting,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_mode)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setColor(getColor(R.color.ds_primary))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSilent(true)
            .setLocalOnly(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                R.drawable.ic_notification_stop,
                getString(R.string.notification_stop),
                stopPendingIntent,
            )
            .build()
    }

    private data class SelectedEndpoint(
        val displayName: String,
        val deviceId: Int,
    )

    private class SetupFailure(val reason: CallModeFailure) : Exception()

    companion object {
        private const val ACTION_START = "com.latencyremover.callmode.action.START"
        private const val ACTION_STOP = "com.latencyremover.callmode.action.STOP"
        private const val CHANNEL_ID = "call_mode"
        private const val NOTIFICATION_ID = 1001
        private const val SAMPLE_RATE_HZ = 16_000
        private const val CAPTURE_BUFFER_SHORTS = 1024
        private const val CONFIRM_POLL_MS = 50L
        private const val CONFIRM_TIMEOUT_MS = 1_200L
        private const val LEGACY_CONFIRM_TIMEOUT_MS = 2_000L

        fun startIntent(context: Context): Intent =
            Intent(context, CallModeService::class.java).setAction(ACTION_START)

        fun stopIntent(context: Context): Intent =
            Intent(context, CallModeService::class.java).setAction(ACTION_STOP)
    }
}
