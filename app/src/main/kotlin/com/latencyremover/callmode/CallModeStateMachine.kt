package com.latencyremover.callmode

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The call-mode state machine.
 *
 * Pure Kotlin with no Android dependency, so every transition can be checked
 * on a plain JVM. Events arrive from the UI thread (user requests) and from
 * the service worker thread (platform results); methods are synchronized so
 * the state never sees a half-applied transition.
 */
class CallModeStateMachine(initial: CallModeState = CallModeState.Idle()) {

    private val _state = MutableStateFlow(initial)
    val state: StateFlow<CallModeState> = _state.asStateFlow()

    /**
     * A start was requested from off or after a failure. Returns true when
     * the request was accepted, so the controller only launches the service
     * for a real state change.
     */
    @Synchronized
    fun onStartRequested(): Boolean {
        val current = _state.value
        if (current is CallModeState.Starting ||
            current is CallModeState.Active ||
            current is CallModeState.Stopping
        ) {
            return false
        }
        _state.value = CallModeState.Starting
        return true
    }

    /** Android confirmed the earbuds' call route and capture is running. */
    @Synchronized
    fun onEndpointReady(endpointName: String) {
        if (_state.value !is CallModeState.Starting) return
        _state.value = CallModeState.Active(endpointName)
    }

    /**
     * The session could not start or failed while active. A failure that
     * surfaces while teardown is already running (state [CallModeState.Stopping])
     * still replaces Stopping, so the screen shows the reason instead of
     * remaining stuck on "Stopping…".
     */
    @Synchronized
    fun onFailed(reason: CallModeFailure) {
        val current = _state.value
        if (current !is CallModeState.Starting &&
            current !is CallModeState.Active &&
            current !is CallModeState.Stopping
        ) {
            return
        }
        _state.value = CallModeState.Failed(reason)
    }

    /**
     * The user asked to stop an active or starting session. Returns true when
     * the request was accepted.
     */
    @Synchronized
    fun onStopRequested(): Boolean {
        val current = _state.value
        if (current !is CallModeState.Starting && current !is CallModeState.Active) return false
        _state.value = CallModeState.Stopping
        return true
    }

    /**
     * The service finished releasing the route and microphone. Only sessions
     * that were starting, active or stopping are finalised; a failure already
     * reported through [onFailed] is kept on screen.
     */
    @Synchronized
    fun onSessionEnded(cause: StopCause) {
        val current = _state.value
        if (current !is CallModeState.Starting &&
            current !is CallModeState.Active &&
            current !is CallModeState.Stopping
        ) {
            return
        }
        _state.value = CallModeState.Idle(lastStop = cause)
    }
}
