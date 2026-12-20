package com.latencyremover

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.latencyremover.ui.LagFixApp
import com.latencyremover.ui.theme.TwsLagFixTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {

    private val _tileStartRequest = MutableStateFlow<TileStartRequest?>(null)
    private val tileStartRequest: StateFlow<TileStartRequest?> = _tileStartRequest.asStateFlow()

    private var tileRequestCounter = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            tileRequestCounter = savedInstanceState.getLong(KEY_TILE_REQUEST_COUNTER, 0L)
            if (savedInstanceState.getBoolean(KEY_TILE_START_PENDING, false)) {
                _tileStartRequest.value = TileStartRequest(
                    id = tileRequestCounter,
                    autoMinimize = savedInstanceState.getBoolean(KEY_TILE_START_AUTO_MINIMIZE, true),
                )
            }
        } else {
            consumeTileStartIntent(intent)
        }
        enableEdgeToEdge()
        setContent {
            TwsLagFixTheme {
                LagFixApp(
                    tileStartRequest = tileStartRequest,
                    onTileStartHandled = { _tileStartRequest.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeTileStartIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_TILE_REQUEST_COUNTER, tileRequestCounter)
        val pending = _tileStartRequest.value
        outState.putBoolean(KEY_TILE_START_PENDING, pending != null)
        if (pending != null) {
            outState.putBoolean(KEY_TILE_START_AUTO_MINIMIZE, pending.autoMinimize)
        }
    }

    /**
     * Turns a Quick Settings tile launch into a one-shot start request for
     * the main screen. The extra is removed so a recreated activity does not
     * start a second session from the same intent.
     */
    private fun consumeTileStartIntent(intent: Intent?) {
        if (intent == null) return
        if (!intent.getBooleanExtra(EXTRA_TILE_START, false)) return
        intent.removeExtra(EXTRA_TILE_START)
        val autoMinimize = intent.getBooleanExtra(EXTRA_TILE_START_AUTO_MINIMIZE, true)
        intent.removeExtra(EXTRA_TILE_START_AUTO_MINIMIZE)
        tileRequestCounter += 1
        _tileStartRequest.value = TileStartRequest(
            id = tileRequestCounter,
            autoMinimize = autoMinimize,
        )
    }

    companion object {
        const val EXTRA_TILE_START = "com.latencyremover.extra.TILE_START"
        const val EXTRA_TILE_START_AUTO_MINIMIZE =
            "com.latencyremover.extra.TILE_START_AUTO_MINIMIZE"
        private const val KEY_TILE_REQUEST_COUNTER = "tile_request_counter"
        private const val KEY_TILE_START_PENDING = "tile_start_pending"
        private const val KEY_TILE_START_AUTO_MINIMIZE = "tile_start_auto_minimize"
    }
}

/**
 * A one-shot request from the Quick Settings tile to start low latency mode.
 * [autoMinimize] is true when the app was in the background and should return
 * to the previous app once the session is Active.
 */
data class TileStartRequest(
    val id: Long,
    val autoMinimize: Boolean,
)
