package com.latencyremover.data

import android.content.Context
import com.latencyremover.audio.AudioRouteMonitor
import com.latencyremover.audio.AudioRouteReader
import com.latencyremover.callmode.CallModeController

/**
 * The app's object graph.
 *
 * Everything is created lazily and lives for the life of the process. The
 * call-mode controller is shared by the UI and the foreground service so both
 * observe and publish the same state.
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val routeReader: AudioRouteReader by lazy { AudioRouteReader(appContext) }

    val routeMonitor: AudioRouteMonitor by lazy { AudioRouteMonitor(appContext) }

    val callModeController: CallModeController by lazy { CallModeController(appContext) }

    val preferences: PreferencesRepository by lazy {
        PreferencesRepository(appContext.settingsDataStore)
    }
}
