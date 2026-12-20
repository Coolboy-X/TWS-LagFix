package com.latencyremover.callmode

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Process
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.latencyremover.MainActivity
import com.latencyremover.R
import com.latencyremover.TwsLagFixApp
import com.latencyremover.core.permission.AppPermissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings tile for low latency mode.
 *
 * Tapping the tile while a session is starting or active stops it directly.
 * Starting always brings the app forward first: Android 14+ refuses to create
 * a microphone foreground service from a background tile tap, so the start
 * must come from the visible activity. When the app was not already visible,
 * the activity returns to the previous app once the session is Active.
 */
class CallModeTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listeningJob: Job? = null

    private val controller: CallModeController
        get() = (application as TwsLagFixApp).container.callModeController

    override fun onStartListening() {
        super.onStartListening()
        listeningJob?.cancel()
        listeningJob = scope.launch {
            controller.state.collect { state -> refreshTile(state) }
        }
    }

    override fun onStopListening() {
        listeningJob?.cancel()
        listeningJob = null
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val state = controller.state.value
        when (tileTapActionFor(state)) {
            TileTapAction.STOP -> {
                controller.requestStop()
                refreshTile(controller.state.value)
            }
            TileTapAction.OPEN_APP -> openAppToStart()
            TileTapAction.IGNORE -> refreshTile(state)
        }
    }

    private fun refreshTile(state: CallModeState) {
        val tile = qsTile ?: return
        val visual = tileVisualStateFor(state, AppPermissions.hasMicrophoneAccess(this))
        val label = getString(R.string.tile_label)
        val subtitle = getString(
            when (visual) {
                TileVisualState.OFF -> R.string.tile_state_off
                TileVisualState.MIC_NEEDED -> R.string.tile_state_mic_needed
                TileVisualState.STARTING -> R.string.tile_state_starting
                TileVisualState.ACTIVE -> R.string.tile_state_active
                TileVisualState.STOPPING -> R.string.tile_state_stopping
                TileVisualState.FAILED_NO_EARBUDS -> R.string.tile_state_no_earbuds
                TileVisualState.FAILED_ROUTING -> R.string.tile_state_route_refused
                TileVisualState.FAILED_MIC_UNAVAILABLE -> R.string.tile_state_mic_unavailable
                TileVisualState.FAILED_SERVICE -> R.string.tile_state_unavailable
            },
        )
        tile.label = label
        tile.state = if (visual.isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_low_latency)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitle
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.contentDescription = label
            tile.stateDescription = subtitle
        } else {
            tile.contentDescription = getString(R.string.tile_content_description, label, subtitle)
        }
        tile.updateTile()
    }

    private fun openAppToStart() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_TILE_START, true)
            putExtra(MainActivity.EXTRA_TILE_START_AUTO_MINIMIZE, !isAppVisible())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_CODE_START,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    /** True when one of this app's activities is the foreground UI. */
    private fun isAppVisible(): Boolean {
        val activityManager = getSystemService(ActivityManager::class.java) ?: return false
        val importance = try {
            activityManager.runningAppProcesses
                ?.firstOrNull { it.pid == Process.myPid() }
                ?.importance
        } catch (error: RuntimeException) {
            null
        }
        return importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    companion object {
        private const val REQUEST_CODE_START = 2
    }
}
