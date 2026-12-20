package com.latencyremover.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.latencyremover.R
import com.latencyremover.TileStartRequest
import com.latencyremover.audio.SettingsIntents
import com.latencyremover.callmode.CallModeFailure
import com.latencyremover.callmode.CallModeState
import com.latencyremover.callmode.StopCause
import com.latencyremover.core.model.RouteStatus
import com.latencyremover.core.permission.AppPermissions
import com.latencyremover.ui.LagFixViewModel
import com.latencyremover.ui.NotificationPromptState
import com.latencyremover.ui.components.ErrorState
import com.latencyremover.ui.components.IconBadge
import com.latencyremover.ui.components.InfoBanner
import com.latencyremover.ui.components.PrimaryActionButton
import com.latencyremover.ui.components.RouteRow
import com.latencyremover.ui.components.SectionCard
import com.latencyremover.ui.components.SectionHeader
import com.latencyremover.ui.components.StatusChip
import com.latencyremover.ui.theme.LocalHairlineColor
import com.latencyremover.ui.theme.LocalMotionScale
import com.latencyremover.ui.theme.LocalStatusColors
import kotlinx.coroutines.flow.StateFlow

/**
 * The one main screen: current call-mode state, one Start/Stop action, the
 * route Android reports, and the trade-offs stated up front.
 *
 * Notification permission is requested once per process when the app opens
 * (see `LagFixApp`) on Android 13+. Microphone permission is requested on the
 * Start tap. A declined notification permission does not block call mode; the
 * screen says the status-bar Stop button is hidden and links to the system
 * setting instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallModeScreen(
    viewModel: LagFixViewModel,
    onOpenSettings: () -> Unit,
    tileStartRequest: StateFlow<TileStartRequest?>,
    onTileStartHandled: () -> Unit,
) {
    val state by viewModel.callModeState.collectAsStateWithLifecycle()
    val route by viewModel.routeStatus.collectAsStateWithLifecycle()
    val notificationPrompt by viewModel.notificationPrompt.collectAsStateWithLifecycle()
    val tileRequest by tileStartRequest.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var micDenied by rememberSaveable { mutableStateOf(false) }
    var autoMinimizeOnActive by rememberSaveable { mutableStateOf(false) }
    var permissionTick by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    permissionTick += 1
                    // Clear the stale denial after the user grants access in the
                    // system settings screen and comes back.
                    if (AppPermissions.hasMicrophoneAccess(context)) micDenied = false
                }
                Lifecycle.Event.ON_STOP -> {
                    // The app left the screen before the session became Active,
                    // so a later return must not send the user straight back out.
                    autoMinimizeOnActive = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val hasNotificationAccess = remember(permissionTick) {
        AppPermissions.hasNotificationAccess(context)
    }

    val microphoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micDenied = !granted
        if (granted) {
            viewModel.startCallMode()
        } else {
            autoMinimizeOnActive = false
        }
    }

    fun beginStart() {
        micDenied = false
        if (!AppPermissions.hasMicrophoneAccess(context)) {
            microphoneLauncher.launch(AppPermissions.microphonePermission)
            return
        }
        viewModel.startCallMode()
    }

    // A Quick Settings tile start arrives after the app was brought forward.
    // Wait for the open-time notification prompt to settle so the two
    // permission dialogs never overlap.
    LaunchedEffect(tileRequest?.id, notificationPrompt, state) {
        val request = tileRequest ?: return@LaunchedEffect
        if (viewModel.notificationPrompt.value != NotificationPromptState.DONE) return@LaunchedEffect
        when (viewModel.callModeState.value) {
            is CallModeState.Active -> {
                if (request.autoMinimize) {
                    autoMinimizeOnActive = false
                    (context as? Activity)?.moveTaskToBack(true)
                }
            }
            is CallModeState.Starting -> Unit
            is CallModeState.Stopping -> return@LaunchedEffect
            is CallModeState.Idle, is CallModeState.Failed -> {
                autoMinimizeOnActive = request.autoMinimize
                beginStart()
            }
        }
        onTileStartHandled()
    }

    // After a tile start, return to the previous app once the session is
    // really Active. While a microphone permission dialog is pending the
    // state is still Idle, so Idle alone must not clear the pending return.
    LaunchedEffect(state, autoMinimizeOnActive) {
        when {
            autoMinimizeOnActive && state is CallModeState.Active -> {
                autoMinimizeOnActive = false
                (context as? Activity)?.moveTaskToBack(true)
            }
            autoMinimizeOnActive && (state is CallModeState.Failed || state is CallModeState.Stopping) -> {
                autoMinimizeOnActive = false
            }
        }
    }

    val status = LocalStatusColors.current
    val motion = LocalMotionScale.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.call_title)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.settings_title),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CallModeHero(state = state, motion = motion)

                    if (micDenied) {
                        val appSettingsIntent = SettingsIntents.appDetailsSettings(context)
                        val openAppSettings: (@Composable () -> Unit)? = if (
                            SettingsIntents.canResolve(context, appSettingsIntent)
                        ) {
                            {
                                OutlinedButton(
                                    onClick = { context.startActivity(appSettingsIntent) },
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.action_open_app_settings))
                                }
                            }
                        } else {
                            null
                        }
                        ErrorState(
                            title = stringResource(R.string.call_mic_denied_title),
                            description = stringResource(R.string.call_mic_denied_body),
                            action = openAppSettings,
                        )
                    }

                    if (state is CallModeState.Active && !hasNotificationAccess) {
                        InfoBanner(
                            text = stringResource(R.string.call_notification_warning),
                            icon = Icons.Rounded.NotificationsOff,
                            containerColor = status.warningContainer,
                            contentColor = status.warningText,
                        )
                        val intent = SettingsIntents.notificationSettings(context)
                        if (SettingsIntents.canResolve(context, intent)) {
                            OutlinedButton(
                                onClick = { context.startActivity(intent) },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.settings_open_notification_settings))
                            }
                        }
                    }
                }
            }

            item {
                RouteSection(route = route)
            }

            item {
                CallModeAction(
                    state = state,
                    onStart = { beginStart() },
                    onStop = viewModel::stopCallMode,
                )
            }

            item {
                InfoBanner(
                    text = stringResource(R.string.call_tradeoffs_body),
                    icon = Icons.Rounded.Info,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The hero status card. Idle sits on the normal surface; Active tints toward
 * the success container and Failed toward the danger container. Colour is
 * paired with an icon and the state text, and changes crossfade between
 * states (or snap when the system animation scale is zero). The card is a
 * polite live region so screen readers announce state changes.
 */
@Composable
private fun CallModeHero(
    state: CallModeState,
    motion: Float,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val status = LocalStatusColors.current

    val containerTarget = when (state) {
        is CallModeState.Active -> status.successContainer
        is CallModeState.Failed -> status.dangerContainer
        else -> scheme.surface
    }
    val borderTarget = when (state) {
        is CallModeState.Active -> status.successBorder
        is CallModeState.Failed -> status.dangerBorder
        else -> scheme.outline
    }
    val colorSpec: AnimationSpec<Color> = if (motion > 0f) tween(220) else snap()
    val container by animateColorAsState(
        targetValue = containerTarget,
        animationSpec = colorSpec,
        label = "heroContainer",
    )
    val border by animateColorAsState(
        targetValue = borderTarget,
        animationSpec = colorSpec,
        label = "heroBorder",
    )
    val fadeSpec: FiniteAnimationSpec<Float> = if (motion > 0f) tween(220) else snap()

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container),
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Crossfade(
            targetState = state,
            animationSpec = fadeSpec,
            label = "callModeHeroContent",
            modifier = Modifier.fillMaxWidth(),
        ) { target ->
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeroContent(state = target)
            }
        }
    }
}

@Composable
private fun HeroContent(state: CallModeState) {
    val scheme = MaterialTheme.colorScheme
    val status = LocalStatusColors.current
    when (state) {
        is CallModeState.Idle -> {
            HeroHeader(
                icon = Icons.Rounded.BluetoothAudio,
                title = stringResource(R.string.call_state_idle_title),
                titleColor = scheme.onSurface,
                badgeContainer = scheme.primaryContainer,
                badgeContent = scheme.onPrimaryContainer,
                detail = null,
            )
            Text(
                text = stringResource(R.string.call_state_idle_body),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )
            if (state.lastStop == StopCause.EARBUDS_DISCONNECTED) {
                InfoBanner(
                    text = stringResource(R.string.call_stopped_disconnected),
                    icon = Icons.Rounded.Info,
                )
            }
        }

        is CallModeState.Starting -> {
            HeroHeader(
                icon = null,
                loading = true,
                title = stringResource(R.string.call_state_starting_title),
                titleColor = scheme.onSurface,
                badgeContainer = scheme.surfaceVariant,
                badgeContent = scheme.onSurfaceVariant,
                detail = null,
            )
            Text(
                text = stringResource(R.string.call_state_starting_body),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )
        }

        is CallModeState.Active -> {
            HeroHeader(
                icon = Icons.Rounded.CheckCircle,
                title = stringResource(R.string.call_state_active_title),
                titleColor = scheme.onSurface,
                badgeContainer = scheme.surface,
                badgeContent = status.successText,
                detail = state.endpointName,
            )
            Text(
                text = stringResource(R.string.call_state_active_body),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurface,
            )
        }

        is CallModeState.Stopping -> {
            HeroHeader(
                icon = null,
                loading = true,
                title = stringResource(R.string.call_state_stopping_title),
                titleColor = scheme.onSurface,
                badgeContainer = scheme.surfaceVariant,
                badgeContent = scheme.onSurfaceVariant,
                detail = null,
            )
            Text(
                text = stringResource(R.string.call_state_stopping_body),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )
        }

        is CallModeState.Failed -> {
            HeroHeader(
                icon = Icons.Rounded.ErrorOutline,
                title = stringResource(R.string.call_state_failed_title),
                titleColor = status.dangerText,
                badgeContainer = scheme.surface,
                badgeContent = status.dangerText,
                detail = null,
            )
            Text(
                text = failureText(state.reason),
                style = MaterialTheme.typography.bodyLarge,
                color = status.dangerText,
            )
        }
    }
}

@Composable
private fun HeroHeader(
    icon: ImageVector?,
    title: String,
    titleColor: Color,
    badgeContainer: Color,
    badgeContent: Color,
    detail: String?,
    loading: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconBadge(
            icon = icon,
            loading = loading,
            containerColor = badgeContainer,
            contentColor = badgeContent,
            size = 48.dp,
            iconSize = 24.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = titleColor,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * The route card separates what Android confirms (the selected call link)
 * from what is only inferred (the most likely media output). Each pill still
 * carries its meaning in text.
 */
@Composable
private fun RouteSection(
    route: RouteStatus,
    modifier: Modifier = Modifier,
) {
    val status = LocalStatusColors.current
    SectionCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionHeader(
                text = stringResource(R.string.call_route_section),
                icon = Icons.Rounded.GraphicEq,
            )
            RouteRow(
                icon = Icons.Rounded.Headset,
                label = stringResource(R.string.call_route_earbuds),
                value = route.earbudsName
                    ?: stringResource(R.string.call_route_earbuds_none),
            )
            HorizontalDivider(thickness = 1.dp, color = LocalHairlineColor.current)
            RouteRow(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                label = stringResource(R.string.call_route_media),
                value = route.mediaRouteName?.let { name ->
                    route.mediaTransport?.let { "$name · ${it.displayName}" } ?: name
                } ?: stringResource(R.string.call_route_media_none),
                hint = stringResource(R.string.call_route_media_hint),
                badge = if (route.mediaRouteName != null) {
                    {
                        StatusChip(
                            text = stringResource(R.string.call_route_chip_likely),
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                } else {
                    null
                },
            )
            HorizontalDivider(thickness = 1.dp, color = LocalHairlineColor.current)
            RouteRow(
                icon = Icons.Rounded.Call,
                label = stringResource(R.string.call_route_call_link),
                value = route.communicationDeviceName?.let { name ->
                    route.communicationTransport?.let {
                        "$name · ${it.displayName}"
                    } ?: name
                } ?: stringResource(R.string.call_route_call_link_none),
                hint = stringResource(R.string.call_route_call_link_hint),
                badge = if (route.communicationDeviceName != null &&
                    route.communicationIsBluetooth
                ) {
                    {
                        StatusChip(
                            text = stringResource(R.string.call_route_chip_confirmed),
                            container = status.successContainer,
                            content = MaterialTheme.colorScheme.onSurface,
                            leadingIcon = Icons.Rounded.CheckCircle,
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun CallModeAction(
    state: CallModeState,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val label = when (state) {
        is CallModeState.Idle, is CallModeState.Failed -> R.string.call_action_start
        is CallModeState.Starting -> R.string.call_action_cancel_start
        is CallModeState.Active -> R.string.call_action_stop
        is CallModeState.Stopping -> R.string.call_stopping_label
    }
    val icon = when (state) {
        is CallModeState.Idle, is CallModeState.Failed -> Icons.Rounded.PlayArrow
        is CallModeState.Starting -> Icons.Rounded.Close
        is CallModeState.Active -> Icons.Rounded.Stop
        is CallModeState.Stopping -> Icons.Rounded.Stop
    }
    val active = state is CallModeState.Active
    PrimaryActionButton(
        text = stringResource(label),
        icon = icon,
        onClick = {
            when (state) {
                is CallModeState.Active, is CallModeState.Starting -> onStop()
                else -> onStart()
            }
        },
        enabled = state !is CallModeState.Stopping,
        containerColor = if (active) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        },
        contentColor = if (active) {
            MaterialTheme.colorScheme.onError
        } else {
            MaterialTheme.colorScheme.onPrimary
        },
    )
}

@Composable
private fun failureText(reason: CallModeFailure): String = stringResource(
    when (reason) {
        CallModeFailure.NO_EARBUDS -> R.string.call_failed_no_earbuds
        CallModeFailure.MIC_PERMISSION -> R.string.call_failed_mic_permission
        CallModeFailure.ROUTING_REFUSED -> R.string.call_failed_routing_refused
        CallModeFailure.MIC_UNAVAILABLE -> R.string.call_failed_mic_unavailable
        CallModeFailure.SERVICE_UNAVAILABLE -> R.string.call_failed_service_unavailable
    },
)
