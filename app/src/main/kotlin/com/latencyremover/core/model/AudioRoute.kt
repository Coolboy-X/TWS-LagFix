package com.latencyremover.core.model

import androidx.compose.runtime.Immutable

/**
 * How the audio reaches the phone's output device.
 *
 * The labels are technical proper nouns (profile and bus names) rather than
 * prose, so they are safe to keep next to the model.
 */
@Immutable
enum class RouteTransport(val displayName: String) {
    BUILT_IN("Built-in speaker"),
    WIRED("Wired output"),
    USB("USB output"),
    BLUETOOTH_A2DP("Bluetooth A2DP"),
    BLUETOOTH_LE("Bluetooth LE headset"),
    BLUETOOTH_SCO("Bluetooth calls"),
    OTHER("Other output"),
    UNKNOWN("Unknown output"),
    ;

    val isBluetooth: Boolean
        get() = this == BLUETOOTH_A2DP || this == BLUETOOTH_LE || this == BLUETOOTH_SCO
}

/**
 * How strongly the route was observed.
 *
 * Android does not publish which output device is currently selected for
 * media playback. A device on the output list is therefore reported as
 * [PRESENT]: it is connected, but the app does not claim it is the selected
 * route.
 */
@Immutable
enum class RoutePresence {
    /** The device appears on the platform's output list. */
    PRESENT,

    UNKNOWN,
}

/**
 * A single audio output device the platform knows about.
 */
@Immutable
data class AudioRoute(
    val deviceId: Int,
    val displayName: String,
    val transport: RouteTransport,
    val presence: RoutePresence,
    val supportedSampleRatesHz: List<Int>,
    val isCommunicationRoute: Boolean,
) {
    companion object {
        val NONE = AudioRoute(
            deviceId = -1,
            displayName = "",
            transport = RouteTransport.UNKNOWN,
            presence = RoutePresence.UNKNOWN,
            supportedSampleRatesHz = emptyList(),
            isCommunicationRoute = false,
        )
    }
}
