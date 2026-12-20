package com.latencyremover.callmode

import com.latencyremover.core.model.RouteTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommunicationEndpointSelectorTest {

    private fun candidate(id: Int, name: String, transport: RouteTransport) =
        CallEndpointCandidate(deviceId = id, displayName = name, transport = transport)

    @Test
    fun `no candidates gives no endpoint`() {
        assertNull(CommunicationEndpointSelector.selectBluetoothEndpoint(emptyList()))
    }

    @Test
    fun `phone speaker earpiece wired and usb are never chosen`() {
        val candidates = listOf(
            candidate(1, "Speaker", RouteTransport.BUILT_IN),
            candidate(2, "Wired", RouteTransport.WIRED),
            candidate(3, "USB", RouteTransport.USB),
        )
        assertNull(CommunicationEndpointSelector.selectBluetoothEndpoint(candidates))
    }

    @Test
    fun `bluetooth sco earbuds beat the phone speaker`() {
        val candidates = listOf(
            candidate(1, "Speaker", RouteTransport.BUILT_IN),
            candidate(2, "Buds", RouteTransport.BLUETOOTH_SCO),
        )
        assertEquals(
            "Buds",
            CommunicationEndpointSelector.selectBluetoothEndpoint(candidates)?.displayName,
        )
    }

    @Test
    fun `le audio is preferred over classic sco`() {
        val candidates = listOf(
            candidate(1, "Speaker", RouteTransport.BUILT_IN),
            candidate(2, "Classic", RouteTransport.BLUETOOTH_SCO),
            candidate(3, "LE", RouteTransport.BLUETOOTH_LE),
        )
        assertEquals(
            "LE",
            CommunicationEndpointSelector.selectBluetoothEndpoint(candidates)?.displayName,
        )
    }

    @Test
    fun `first matching bluetooth device of the preferred transport wins`() {
        val candidates = listOf(
            candidate(1, "First buds", RouteTransport.BLUETOOTH_SCO),
            candidate(2, "Second buds", RouteTransport.BLUETOOTH_SCO),
        )
        assertEquals(
            "First buds",
            CommunicationEndpointSelector.selectBluetoothEndpoint(candidates)?.deviceId,
        )
    }
}
