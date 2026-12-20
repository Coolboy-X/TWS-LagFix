package com.latencyremover.callmode

/** The state shown on the low latency mode Quick Settings tile. */
enum class TileVisualState(val isActive: Boolean) {
    OFF(isActive = false),
    MIC_NEEDED(isActive = false),
    STARTING(isActive = true),
    ACTIVE(isActive = true),
    STOPPING(isActive = false),
    FAILED_NO_EARBUDS(isActive = false),
    FAILED_ROUTING(isActive = false),
    FAILED_MIC_UNAVAILABLE(isActive = false),
    FAILED_SERVICE(isActive = false),
}

/** What a Quick Settings tile tap should do for the current state. */
enum class TileTapAction {
    /** Bring the app forward so it can start from a visible activity. */
    OPEN_APP,

    /** Stop the starting or active session directly. */
    STOP,

    /** A stop is already running; the tap changes nothing. */
    IGNORE,
}

internal fun tileVisualStateFor(
    state: CallModeState,
    hasMicrophoneAccess: Boolean,
): TileVisualState = when (state) {
    is CallModeState.Starting -> TileVisualState.STARTING
    is CallModeState.Active -> TileVisualState.ACTIVE
    is CallModeState.Stopping -> TileVisualState.STOPPING
    is CallModeState.Idle -> if (hasMicrophoneAccess) {
        TileVisualState.OFF
    } else {
        TileVisualState.MIC_NEEDED
    }
    is CallModeState.Failed -> when (state.reason) {
        CallModeFailure.NO_EARBUDS -> TileVisualState.FAILED_NO_EARBUDS
        CallModeFailure.MIC_PERMISSION -> TileVisualState.MIC_NEEDED
        CallModeFailure.ROUTING_REFUSED -> TileVisualState.FAILED_ROUTING
        CallModeFailure.MIC_UNAVAILABLE -> TileVisualState.FAILED_MIC_UNAVAILABLE
        CallModeFailure.SERVICE_UNAVAILABLE -> TileVisualState.FAILED_SERVICE
    }
}

internal fun tileTapActionFor(state: CallModeState): TileTapAction = when (state) {
    is CallModeState.Starting, is CallModeState.Active -> TileTapAction.STOP
    is CallModeState.Stopping -> TileTapAction.IGNORE
    is CallModeState.Idle, is CallModeState.Failed -> TileTapAction.OPEN_APP
}
