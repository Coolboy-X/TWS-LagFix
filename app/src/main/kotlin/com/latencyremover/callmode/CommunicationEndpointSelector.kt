package com.latencyremover.callmode

import com.latencyremover.core.model.RouteTransport

/**
 * One device the platform offers for communication.
 *
 * Kept free of Android framework types so the choice can be unit tested.
 */
data class CallEndpointCandidate(
    val deviceId: Int,
    val displayName: String,
    val transport: RouteTransport,
)

/**
 * Picks which communication endpoint call mode should ask for.
 *
 * The platform's communication device list also contains the phone earpiece
 * and speaker. Only Bluetooth endpoints are acceptable, because the whole
 * point is to move audio onto the earbuds' call link. LE Audio is preferred
 * over classic SCO when both are offered; nothing is ever chosen from a
 * non-Bluetooth transport.
 */
object CommunicationEndpointSelector {

    private val PREFERENCE = listOf(
        RouteTransport.BLUETOOTH_LE,
        RouteTransport.BLUETOOTH_SCO,
        RouteTransport.BLUETOOTH_A2DP,
    )

    fun selectBluetoothEndpoint(candidates: List<CallEndpointCandidate>): CallEndpointCandidate? {
        for (transport in PREFERENCE) {
            val match = candidates.firstOrNull { it.transport == transport }
            if (match != null) return match
        }
        return null
    }
}
