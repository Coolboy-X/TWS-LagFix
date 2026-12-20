package com.latencyremover.core.model

/**
 * Picks the route that media playback is using.
 *
 * Android does not publish the selected output device, so the choice is made
 * from the set of devices the platform reports. The order follows what the
 * platform itself routes media to in practice, and the result is reported as
 * "present" rather than "selected" unless the platform confirmed it.
 */
object AudioRouteSelector {

    private val MEDIA_PREFERENCE = listOf(
        RouteTransport.BLUETOOTH_LE,
        RouteTransport.BLUETOOTH_A2DP,
        RouteTransport.USB,
        RouteTransport.WIRED,
        RouteTransport.BUILT_IN,
    )

    fun selectMediaRoute(routes: List<AudioRoute>): AudioRoute {
        for (transport in MEDIA_PREFERENCE) {
            val match = routes.firstOrNull { it.transport == transport }
            if (match != null) return match
        }
        return routes.firstOrNull() ?: AudioRoute.NONE
    }
}
