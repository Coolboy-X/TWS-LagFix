package com.latencyremover.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.latencyremover.core.model.AudioRoute
import com.latencyremover.core.model.AudioRouteSelector
import com.latencyremover.core.model.RoutePresence
import com.latencyremover.core.model.RouteTransport

/**
 * Reads the audio devices Android currently reports.
 *
 * Only public [AudioManager] calls are used. Android does not publish which
 * output device carries media, so a device on the output list is reported as
 * present, never as confirmed selected. The communication device is the one
 * exception: the platform publishes it from API 31 and the app reads it back
 * to confirm a call-mode switch really happened.
 */
class AudioRouteReader(context: Context) {

    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    /**
     * Every output device the platform currently knows about.
     */
    fun readRoutes(): List<AudioRoute> {
        val manager = audioManager ?: return emptyList()
        val devices = try {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        } catch (error: SecurityException) {
            emptyArray()
        }
        val communicationId = communicationDeviceId()

        return devices.map { info ->
            val transport = transportOf(info.type)
            AudioRoute(
                deviceId = info.id,
                displayName = displayNameOf(info),
                transport = transport,
                presence = RoutePresence.PRESENT,
                supportedSampleRatesHz = info.sampleRates?.filter { it > 0 }?.sorted() ?: emptyList(),
                isCommunicationRoute = communicationId != null && communicationId == info.id,
            )
        }
    }

    /**
     * The output route media playback is most likely using.
     */
    fun readMediaRoute(): AudioRoute = AudioRouteSelector.selectMediaRoute(readRoutes())

    /**
     * The communication device currently selected by the platform, or null
     * when none is selected or the platform does not publish one.
     */
    fun readCommunicationDevice(): AudioDeviceInfo? {
        val manager = audioManager ?: return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return try {
            manager.communicationDevice
        } catch (error: SecurityException) {
            null
        }
    }

    private fun communicationDeviceId(): Int? = readCommunicationDevice()?.id

    companion object {
        /**
         * A display name for a platform audio device, falling back to an
         * identifier when the product name is blank.
         */
        fun displayNameOf(info: AudioDeviceInfo): String =
            info.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: "Audio device ${info.id}"

        /**
         * Maps a platform device type to a transport.
         *
         * A Bluetooth LE headset is reported as LE rather than as LE Audio,
         * because the platform does not tell ordinary apps whether the link is
         * LE Audio with LC3 or classic Bluetooth LE.
         */
        fun transportOf(type: Int): RouteTransport = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            -> RouteTransport.BUILT_IN

            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE,
            -> RouteTransport.WIRED

            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_DOCK,
            -> RouteTransport.USB

            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> RouteTransport.BLUETOOTH_A2DP
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> RouteTransport.BLUETOOTH_SCO

            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_HEARING_AID,
            -> RouteTransport.BLUETOOTH_LE

            AudioDeviceInfo.TYPE_UNKNOWN -> RouteTransport.UNKNOWN
            else -> RouteTransport.OTHER
        }
    }
}
