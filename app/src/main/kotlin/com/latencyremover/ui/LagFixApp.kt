package com.latencyremover.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.latencyremover.TileStartRequest
import com.latencyremover.core.permission.AppPermissions
import com.latencyremover.ui.screens.CallModeScreen
import com.latencyremover.ui.screens.OnboardingScreen
import com.latencyremover.ui.screens.SettingsScreen
import kotlinx.coroutines.flow.StateFlow

/**
 * The app has one main screen plus an introduction on first run and a
 * Settings overlay. There is no bottom navigation: settings is opened from
 * the top bar and closes back to low latency mode.
 *
 * On Android 13+ the optional notification permission is requested once per
 * process as soon as the app opens. It is never a precondition: declining it
 * leaves low latency mode working and only hides the status-bar Stop action.
 *
 * A start tapped on the Quick Settings tile is handed in as
 * [tileStartRequest]; the main screen consumes it after the open-time
 * notification prompt has settled.
 */
@Composable
fun LagFixApp(
    viewModel: LagFixViewModel = viewModel(factory = LagFixViewModel.Factory),
    tileStartRequest: StateFlow<TileStartRequest?>,
    onTileStartHandled: () -> Unit,
) {
    val onboardingComplete by viewModel.onboardingComplete.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // The result is read from the permission state by the screens; call
        // mode is not started or blocked by this prompt. Marking the prompt
        // settled releases a waiting Quick Settings tile start.
        viewModel.onNotificationPromptSettled()
    }

    LaunchedEffect(onboardingComplete) {
        if (onboardingComplete == null) return@LaunchedEffect
        if (viewModel.notificationsRequested) {
            // An activity recreated while the prompt is in flight keeps the
            // prompt state until the re-registered launcher delivers its
            // result, so a waiting tile start cannot open a second dialog.
            if (viewModel.notificationPrompt.value != NotificationPromptState.SHOWING) {
                viewModel.onNotificationPromptSettled()
            }
            return@LaunchedEffect
        }
        if (AppPermissions.notificationIsRuntimePermission &&
            !AppPermissions.hasNotificationAccess(context)
        ) {
            viewModel.markNotificationsRequested()
            viewModel.onNotificationPromptShowing()
            notificationLauncher.launch(AppPermissions.notificationPermission)
        } else {
            viewModel.onNotificationPromptSettled()
        }
    }

    when (onboardingComplete) {
        null -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }

        false -> OnboardingScreen(
            onFinished = viewModel::completeOnboarding,
        )

        true -> MainContent(
            viewModel = viewModel,
            tileStartRequest = tileStartRequest,
            onTileStartHandled = onTileStartHandled,
        )
    }
}

@Composable
private fun MainContent(
    viewModel: LagFixViewModel,
    tileStartRequest: StateFlow<TileStartRequest?>,
    onTileStartHandled: () -> Unit,
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val tileRequest by tileStartRequest.collectAsStateWithLifecycle()

    // A tile start always lands on the main screen, even if Settings was open.
    LaunchedEffect(tileRequest?.id) {
        if (tileRequest != null) showSettings = false
    }

    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    if (showSettings) {
        SettingsScreen(
            viewModel = viewModel,
            onBack = { showSettings = false },
        )
    } else {
        CallModeScreen(
            viewModel = viewModel,
            onOpenSettings = { showSettings = true },
            tileStartRequest = tileStartRequest,
            onTileStartHandled = onTileStartHandled,
        )
    }
}
