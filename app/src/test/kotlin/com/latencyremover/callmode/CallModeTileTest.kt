package com.latencyremover.callmode

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random

class CallModeTileTest {

    @Test
    fun `idle tile asks for microphone access only when it is missing`() {
        assertEquals(
            TileVisualState.OFF,
            tileVisualStateFor(CallModeState.Idle(), hasMicrophoneAccess = true),
        )
        assertEquals(
            TileVisualState.MIC_NEEDED,
            tileVisualStateFor(CallModeState.Idle(), hasMicrophoneAccess = false),
        )
    }

    @Test
    fun `failed states keep their honest reason on the tile regardless of permission state`() {
        val expected = mapOf(
            CallModeFailure.NO_EARBUDS to TileVisualState.FAILED_NO_EARBUDS,
            CallModeFailure.MIC_PERMISSION to TileVisualState.MIC_NEEDED,
            CallModeFailure.ROUTING_REFUSED to TileVisualState.FAILED_ROUTING,
            CallModeFailure.MIC_UNAVAILABLE to TileVisualState.FAILED_MIC_UNAVAILABLE,
            CallModeFailure.SERVICE_UNAVAILABLE to TileVisualState.FAILED_SERVICE,
        )
        assertEquals(CallModeFailure.entries.toSet(), expected.keys)
        CallModeFailure.entries.forEach { reason ->
            val state = CallModeState.Failed(reason)
            assertEquals(
                expected.getValue(reason),
                tileVisualStateFor(state, hasMicrophoneAccess = true),
            )
            assertEquals(
                expected.getValue(reason),
                tileVisualStateFor(state, hasMicrophoneAccess = false),
            )
        }
    }

    @Test
    fun `starting and active stop on tap while stopping ignores taps`() {
        assertEquals(TileTapAction.STOP, tileTapActionFor(CallModeState.Starting))
        assertEquals(TileTapAction.STOP, tileTapActionFor(CallModeState.Active("Buds")))
        assertEquals(TileTapAction.IGNORE, tileTapActionFor(CallModeState.Stopping))
        assertEquals(TileTapAction.OPEN_APP, tileTapActionFor(CallModeState.Idle()))
        CallModeFailure.entries.forEach { reason ->
            assertEquals(
                TileTapAction.OPEN_APP,
                tileTapActionFor(CallModeState.Failed(reason)),
            )
        }
    }

    @Test
    fun `only starting and active are shown as active on the tile`() {
        assertEquals(
            true,
            tileVisualStateFor(CallModeState.Starting, hasMicrophoneAccess = true).isActive,
        )
        assertEquals(
            true,
            tileVisualStateFor(CallModeState.Active("Buds"), hasMicrophoneAccess = false).isActive,
        )
        assertEquals(
            false,
            tileVisualStateFor(CallModeState.Stopping, hasMicrophoneAccess = true).isActive,
        )
        assertEquals(
            false,
            tileVisualStateFor(CallModeState.Idle(), hasMicrophoneAccess = true).isActive,
        )
        CallModeFailure.entries.forEach { reason ->
            assertEquals(
                false,
                tileVisualStateFor(CallModeState.Failed(reason), hasMicrophoneAccess = true).isActive,
            )
        }
    }

    @Test
    fun `every state reachable from the state machine has one consistent tile action`() {
        val random = Random(42L)
        val reasons = CallModeFailure.entries
        val stopCauses = StopCause.entries
        repeat(200) {
            val machine = CallModeStateMachine()
            repeat(20) {
                when (random.nextInt(6)) {
                    0 -> machine.onStartRequested()
                    1 -> machine.onStopRequested()
                    2 -> machine.onEndpointReady("Buds")
                    3 -> machine.onFailed(reasons[random.nextInt(reasons.size)])
                    4 -> machine.onSessionEnded(stopCauses[random.nextInt(stopCauses.size)])
                    else -> Unit
                }
                val state = machine.state.value
                val visual = tileVisualStateFor(state, hasMicrophoneAccess = random.nextBoolean())
                val action = tileTapActionFor(state)
                assertEquals(visual.isActive, action == TileTapAction.STOP)
                assertEquals(visual.isActive, state is CallModeState.Starting || state is CallModeState.Active)
            }
        }
    }
}
