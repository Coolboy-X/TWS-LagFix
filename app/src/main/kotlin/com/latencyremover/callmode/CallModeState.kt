package com.latencyremover.callmode

/**
 * What call mode is doing right now.
 *
 * [Active] is only entered after Android confirmed the earbuds' communication
 * route was selected and the microphone capture started. Every failure carries
 * a typed reason so the screen can explain what actually went wrong.
 */
sealed interface CallModeState {

    /** Off. [lastStop] records why the last session ended, when it was not manual. */
    data class Idle(val lastStop: StopCause? = null) : CallModeState

    /** A start was requested and the service is waiting for the platform. */
    data object Starting : CallModeState

    /** Android confirmed the communication route and capture is running. */
    data class Active(val endpointName: String) : CallModeState

    /** A stop was requested and the service is releasing the route and mic. */
    data object Stopping : CallModeState

    /** Call mode could not start or continue; [reason] says why. */
    data class Failed(val reason: CallModeFailure) : CallModeState
}

/** Why a call-mode session ended. */
enum class StopCause {
    /** The user tapped Stop or the notification action. */
    USER,

    /** The earbuds disconnected, so the call link disappeared. */
    EARBUDS_DISCONNECTED,
}

/** Typed reasons a session could not start or had to stop. */
enum class CallModeFailure {
    /** No Bluetooth earbuds are available for communication. */
    NO_EARBUDS,

    /** Microphone permission is missing. */
    MIC_PERMISSION,

    /** The platform did not accept or confirm the earbuds' call route. */
    ROUTING_REFUSED,

    /** A microphone capture could not be opened or failed while running. */
    MIC_UNAVAILABLE,

    /** The foreground service could not be started by the platform. */
    SERVICE_UNAVAILABLE,
}
