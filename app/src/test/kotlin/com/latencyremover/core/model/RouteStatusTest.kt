package com.latencyremover.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteStatusTest {

    private fun route(
        id: Int,
        name: String,
        transport: RouteTransport,
    ) = AudioRoute(
        deviceId = id,
        displayName = name,
        transport = transport,
        presence = RoutePresence.PRESENT,
        supportedSampleRatesHz = emptyList(),
        isCommunicationRoute = false,
    )

    @Test
    fun `no devices gives an empty status`() {
        val status = RouteStatus.from(emptyList(), null, null, null)
        assertNull(status.mediaRouteName)
        assertNull(status.earbudsName)
        assertNull(status.communicationDeviceName)
        assertFalse(status.hasEarbuds)
        assertFalse(status.communicationIsBluetooth)
    }

    @Test
    fun `connected earbuds are reported as the likely media route`() {
        val routes = listOf(
            route(1, "Phone speaker", RouteTransport.BUILT_IN),
            route(2, "Buds", RouteTransport.BLUETOOTH_A2DP),
        )
        val status = RouteStatus.from(routes, null, null, null)
        assertEquals("Buds", status.mediaRouteName)
        assertEquals(RouteTransport.BLUETOOTH_A2DP, status.mediaTransport)
        assertEquals("Buds", status.earbudsName)
        assertTrue(status.hasEarbuds)
        assertFalse(status.communicationIsBluetooth)
    }

    @Test
    fun `bluetooth communication device is reported as bluetooth call link`() {
        val routes = listOf(
            route(1, "Phone speaker", RouteTransport.BUILT_IN),
            route(5, "Buds", RouteTransport.BLUETOOTH_SCO),
        )
        val status = RouteStatus.from(
            routes = routes,
            communicationId = 5,
            communicationTransport = RouteTransport.BLUETOOTH_SCO,
            communicationName = "Buds",
        )
        assertEquals("Buds", status.communicationDeviceName)
        assertTrue(status.communicationIsBluetooth)
    }

    @Test
    fun `phone earpiece communication device is not bluetooth`() {
        val routes = listOf(route(1, "Phone earpiece", RouteTransport.BUILT_IN))
        val status = RouteStatus.from(
            routes = routes,
            communicationId = 1,
            communicationTransport = RouteTransport.BUILT_IN,
            communicationName = "Phone earpiece",
        )
        assertEquals("Phone earpiece", status.communicationDeviceName)
        assertFalse(status.communicationIsBluetooth)
    }
}
