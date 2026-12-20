package com.latencyremover.core.model

import androidx.compose.runtime.Immutable

/**
 * What the phone currently reports about the audio route.
 *
 * Built from the platform's output device list and the active communication
 * device. A media route is still "most likely" because Android does not
 * publish the selected media device; the communication device is the one the
 * platform confirms for API 31 and later.
 */
@Immutable
data class RouteStatus(
    val mediaRouteName: String?,
    val mediaTransport: RouteTransport?,
    val earbudsName: String?,
    val communicationDeviceName: String?,
    val communicationTransport: RouteTransport?,
) {
    val hasEarbuds: Boolean
        get() = earbudsName != null

    val communicationIsBluetooth: Boolean
        get() = communicationTransport?.isBluetooth == true

    companion object {
        val UNKNOWN = RouteStatus(
            mediaRouteName = null,
            mediaTransport = null,
            earbudsName = null,
            communicationDeviceName = null,
            communicationTransport = null,
        )

        /**
         * @param communicationId device id of the selected communication
         *   device, or null when the platform reports none.
         */
        fun from(
            routes: List<AudioRoute>,
            communicationId: Int?,
            communicationTransport: RouteTransport?,
            communicationName: String?,
        ): RouteStatus {
            val media = AudioRouteSelector.selectMediaRoute(routes)
            val hasMedia = media.transport != RouteTransport.UNKNOWN
            val earbuds = routes.firstOrNull { it.transport.isBluetooth }
            val communicationRoute = routes.firstOrNull {
                communicationId != null && it.deviceId == communicationId
            }
            return RouteStatus(
                mediaRouteName = if (hasMedia) media.displayName else null,
                mediaTransport = if (hasMedia) media.transport else null,
                earbudsName = earbuds?.displayName,
                communicationDeviceName = communicationName ?: communicationRoute?.displayName,
                communicationTransport = communicationTransport ?: communicationRoute?.transport,
            )
        }
    }
}
