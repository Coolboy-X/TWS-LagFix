package com.latencyremover.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.latencyremover.audio.AudioRouteReader
import com.latencyremover.callmode.CallModeState
import com.latencyremover.core.model.RouteStatus
import com.latencyremover.data.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The state behind the app: onboarding, call-mode status and the audio route.
 *
 * Call-mode actions are delegated to the process-wide controller; the state
 * comes from the controller's state flow, so a recreated activity still sees
 * an active session correctly.
 */
class LagFixViewModel(private val container: AppContainer) : ViewModel() {

    private val _onboardingComplete = MutableStateFlow<Boolean?>(null)
    val onboardingComplete: StateFlow<Boolean?> = _onboardingComplete.asStateFlow()

    val callModeState: StateFlow<CallModeState> = container.callModeController.state

    private val _routeStatus = MutableStateFlow(RouteStatus.UNKNOWN)
    val routeStatus: StateFlow<RouteStatus> = _routeStatus.asStateFlow()

    /**
     * Whether the optional Android 13+ notification permission prompt has
     * already been offered in this process, so it is only asked once even if
     * the screen leaves and re-enters composition.
     */
    var notificationsRequested: Boolean = false
        private set

    private val _notificationPrompt = MutableStateFlow(NotificationPromptState.PENDING)
    val notificationPrompt: StateFlow<NotificationPromptState> = _notificationPrompt.asStateFlow()

    init {
        container.routeMonitor.start()
        viewModelScope.launch {
            container.preferences.onboardingComplete.collect { complete ->
                _onboardingComplete.value = complete
            }
        }
        viewModelScope.launch {
            container.routeMonitor.changes.collect { refreshRouteStatus() }
        }
        viewModelScope.launch {
            container.callModeController.state.collect { refreshRouteStatus() }
        }
        refreshRouteStatus()
    }

    fun startCallMode() {
        container.callModeController.requestStart()
    }

    fun stopCallMode() {
        container.callModeController.requestStop()
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.preferences.setOnboardingComplete(true)
        }
    }

    fun resetOnboarding() {
        viewModelScope.launch {
            container.preferences.setOnboardingComplete(false)
        }
    }

    fun markNotificationsRequested() {
        notificationsRequested = true
    }

    fun onNotificationPromptShowing() {
        _notificationPrompt.value = NotificationPromptState.SHOWING
    }

    fun onNotificationPromptSettled() {
        _notificationPrompt.value = NotificationPromptState.DONE
    }

    private fun refreshRouteStatus() {
        viewModelScope.launch {
            val status = withContext(Dispatchers.Default) {
                val routes = container.routeReader.readRoutes()
                val communication = container.routeReader.readCommunicationDevice()
                RouteStatus.from(
                    routes = routes,
                    communicationId = communication?.id,
                    communicationTransport = communication?.let {
                        AudioRouteReader.transportOf(it.type)
                    },
                    communicationName = communication?.let { AudioRouteReader.displayNameOf(it) },
                )
            }
            _routeStatus.value = status
        }
    }

    override fun onCleared() {
        container.routeMonitor.stop()
        super.onCleared()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as com.latencyremover.TwsLagFixApp
                LagFixViewModel(application.container)
            }
        }
    }
}

/**
 * Progress of the optional open-time notification permission prompt. A Quick
 * Settings tile start waits for [DONE] so the notification and microphone
 * permission dialogs are never launched at the same time.
 */
enum class NotificationPromptState {
    PENDING,
    SHOWING,
    DONE,
}
