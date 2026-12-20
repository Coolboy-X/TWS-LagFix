package com.latencyremover.callmode

import android.content.Context
import androidx.core.content.ContextCompat
import com.latencyremover.core.permission.AppPermissions
import kotlinx.coroutines.flow.StateFlow

/**
 * The single owner of call-mode state for the process.
 *
 * The UI and the foreground service share one instance from the app container.
 * [requestStart] and [requestStop] only translate a user decision into a
 * service intent; the actual "Active" state is reported back by the service
 * after Android confirmed the route, so the screen can never show a success
 * that did not happen.
 */
class CallModeController(private val appContext: Context) {

    private val machine = CallModeStateMachine()

    val state: StateFlow<CallModeState> = machine.state

    fun requestStart() {
        if (!machine.onStartRequested()) return
        if (!AppPermissions.hasMicrophoneAccess(appContext)) {
            machine.onFailed(CallModeFailure.MIC_PERMISSION)
            return
        }
        try {
            ContextCompat.startForegroundService(appContext, CallModeService.startIntent(appContext))
        } catch (error: RuntimeException) {
            machine.onFailed(CallModeFailure.SERVICE_UNAVAILABLE)
        }
    }

    fun requestStop() {
        if (!machine.onStopRequested()) return
        try {
            appContext.startService(CallModeService.stopIntent(appContext))
        } catch (error: RuntimeException) {
            machine.onSessionEnded(StopCause.USER)
        }
    }

    internal fun onEndpointReady(endpointName: String) = machine.onEndpointReady(endpointName)

    internal fun onFailed(reason: CallModeFailure) = machine.onFailed(reason)

    internal fun onStopRequested() = machine.onStopRequested()

    internal fun onSessionEnded(cause: StopCause) = machine.onSessionEnded(cause)
}
