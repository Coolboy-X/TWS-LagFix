package com.latencyremover.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioRouteSelectorTest {

    private fun route(
        id: Int,
        name: String,
        transport: RouteTransport,
        presence: RoutePresence = RoutePresence.PRESENT,
    ) = AudioRoute(
        deviceId = id,
        displayName = name,
        transport = transport,
        presence = presence,
        supportedSampleRatesHz = emptyList(),
        isCommunicationRoute = false,
    )

    @Test
    fun `a bluetooth headset wins over the built in speaker`() {
        val routes = listOf(
            route(1, "Phone speaker", RouteTransport.BUILT_IN),
            route(2, "Headset", RouteTransport.BLUETOOTH_A2DP),
        )
        assertEquals("Headset", AudioRouteSelector.selectMediaRoute(routes).displayName)
    }

    @Test
    fun `a bluetooth le headset wins over classic bluetooth`() {
        val routes = listOf(
            route(1, "Classic", RouteTransport.BLUETOOTH_A2DP),
            route(2, "LE", RouteTransport.BLUETOOTH_LE),
        )
        assertEquals("LE", AudioRouteSelector.selectMediaRoute(routes).displayName)
    }

    @Test
    fun `bluetooth calls are not treated as a media route`() {
        val routes = listOf(
            route(1, "Calls", RouteTransport.BLUETOOTH_SCO),
            route(2, "Speaker", RouteTransport.BUILT_IN),
        )
        assertEquals("Speaker", AudioRouteSelector.selectMediaRoute(routes).displayName)
    }

    @Test
    fun `the built in speaker is used when nothing else is present`() {
        val routes = listOf(route(1, "Phone speaker", RouteTransport.BUILT_IN))
        assertEquals("Phone speaker", AudioRouteSelector.selectMediaRoute(routes).displayName)
    }

    @Test
    fun `no routes at all gives an unknown route`() {
        assertEquals(RouteTransport.UNKNOWN, AudioRouteSelector.selectMediaRoute(emptyList()).transport)
    }
}
