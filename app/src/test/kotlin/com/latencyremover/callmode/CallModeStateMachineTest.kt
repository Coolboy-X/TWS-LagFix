package com.latencyremover.callmode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallModeStateMachineTest {

    @Test
    fun `idle start request enters starting`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        assertEquals(CallModeState.Starting, machine.state.value)
    }

    @Test
    fun `active is only entered from starting once endpoint is ready`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onEndpointReady("Buds")
        assertEquals(CallModeState.Active("Buds"), machine.state.value)
    }

    @Test
    fun `idle ignores endpoint ready failed and stop events`() {
        val machine = CallModeStateMachine()
        machine.onEndpointReady("Buds")
        machine.onFailed(CallModeFailure.NO_EARBUDS)
        machine.onStopRequested()
        assertEquals(CallModeState.Idle(), machine.state.value)
    }

    @Test
    fun `manual stop goes through stopping before idle`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onEndpointReady("Buds")
        machine.onStopRequested()
        assertEquals(CallModeState.Stopping, machine.state.value)
        machine.onSessionEnded(StopCause.USER)
        assertEquals(CallModeState.Idle(lastStop = StopCause.USER), machine.state.value)
    }

    @Test
    fun `cancelling while starting ends idle as a user stop`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onStopRequested()
        assertEquals(CallModeState.Stopping, machine.state.value)
        machine.onSessionEnded(StopCause.USER)
        assertEquals(CallModeState.Idle(lastStop = StopCause.USER), machine.state.value)
    }

    @Test
    fun `disconnect while active ends idle and records the cause`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onEndpointReady("Buds")
        machine.onSessionEnded(StopCause.EARBUDS_DISCONNECTED)
        assertEquals(CallModeState.Idle(lastStop = StopCause.EARBUDS_DISCONNECTED), machine.state.value)
    }

    @Test
    fun `failure while starting is reported with its reason`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onFailed(CallModeFailure.ROUTING_REFUSED)
        assertEquals(CallModeState.Failed(CallModeFailure.ROUTING_REFUSED), machine.state.value)
    }

    @Test
    fun `session ended after a failure never erases the failure`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onFailed(CallModeFailure.NO_EARBUDS)
        machine.onSessionEnded(StopCause.USER)
        assertEquals(CallModeState.Failed(CallModeFailure.NO_EARBUDS), machine.state.value)
    }

    @Test
    fun `mid session failure moves active to failed`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onEndpointReady("Buds")
        machine.onFailed(CallModeFailure.MIC_UNAVAILABLE)
        assertEquals(CallModeState.Failed(CallModeFailure.MIC_UNAVAILABLE), machine.state.value)
    }

    @Test
    fun `retry from failed enters starting and clears the failure`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onFailed(CallModeFailure.MIC_PERMISSION)
        machine.onStartRequested()
        assertEquals(CallModeState.Starting, machine.state.value)
    }

    @Test
    fun `start request while active or stopping is ignored`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onEndpointReady("Buds")
        machine.onStartRequested()
        assertEquals(CallModeState.Active("Buds"), machine.state.value)
        machine.onStopRequested()
        machine.onStartRequested()
        assertEquals(CallModeState.Stopping, machine.state.value)
    }

    @Test
    fun `endpoint ready is ignored once stopping`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onStopRequested()
        machine.onEndpointReady("Buds")
        assertEquals(CallModeState.Stopping, machine.state.value)
        assertTrue(machine.state.value !is CallModeState.Active)
    }

    @Test
    fun `failure during stopping replaces stopping with the reason`() {
        val machine = CallModeStateMachine()
        machine.onStartRequested()
        machine.onStopRequested()
        machine.onFailed(CallModeFailure.MIC_UNAVAILABLE)
        assertEquals(CallModeState.Failed(CallModeFailure.MIC_UNAVAILABLE), machine.state.value)
    }

    @Test
    fun `requests are only accepted in states that allow them`() {
        val machine = CallModeStateMachine()
        assertEquals(true, machine.onStartRequested())
        assertEquals(false, machine.onStartRequested())
        assertEquals(true, machine.onStopRequested())
        assertEquals(CallModeState.Stopping, machine.state.value)
        assertEquals(false, machine.onStopRequested())
    }
}
