package com.latencyremover.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.latencyremover.R
import com.latencyremover.audio.SettingsIntents
import com.latencyremover.ui.components.IconBadge
import com.latencyremover.ui.components.InfoBanner
import com.latencyremover.ui.components.NumberedStep
import com.latencyremover.ui.components.PrimaryActionButton
import com.latencyremover.ui.components.SectionCard
import com.latencyremover.ui.theme.LocalMotionScale
import com.latencyremover.ui.theme.LocalStatusColors

private const val STEP_COUNT = 3

/**
 * Three short steps shown on first run: what call mode does and its trade-off,
 * connecting earbuds, and how to use it. No permission is requested here;
 * microphone access is asked for only when the user taps Start.
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val motion = LocalMotionScale.current
    val fadeSpec: FiniteAnimationSpec<Float> = if (motion > 0f) tween(220) else snap()
    val status = LocalStatusColors.current

    BackHandler(enabled = step > 0) {
        step -= 1
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.onboarding_step_of, step + 1, STEP_COUNT),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OnboardingProgress(step = step)
            }

            Crossfade(
                targetState = step,
                animationSpec = fadeSpec,
                label = "onboardingStep",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { current ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (current) {
                        0 -> item {
                            OnboardingCard(
                                icon = Icons.Rounded.BluetoothAudio,
                                title = stringResource(R.string.onboarding_title_what),
                            ) {
                                StepBody(stringResource(R.string.onboarding_body_what))
                                InfoBanner(
                                    text = stringResource(R.string.onboarding_body_tradeoff),
                                    icon = Icons.Rounded.Info,
                                    containerColor = status.warningContainer,
                                    contentColor = status.warningText,
                                )
                            }
                        }

                        1 -> item {
                            OnboardingCard(
                                icon = Icons.Rounded.Headset,
                                title = stringResource(R.string.onboarding_title_connect),
                            ) {
                                StepBody(stringResource(R.string.onboarding_body_connect))
                                val intent = SettingsIntents.bluetoothSettings()
                                if (SettingsIntents.canResolve(context, intent)) {
                                    OutlinedButton(
                                        onClick = { context.startActivity(intent) },
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.action_open_settings),
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.padding(start = 8.dp),
                                        )
                                    }
                                }
                            }
                        }

                        else -> item {
                            OnboardingCard(
                                icon = Icons.Rounded.PlayArrow,
                                title = stringResource(R.string.onboarding_title_use),
                            ) {
                                StepBody(stringResource(R.string.onboarding_body_use))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NumberedStep(
                                        index = 1,
                                        text = stringResource(R.string.onboarding_step_start),
                                    )
                                    NumberedStep(
                                        index = 2,
                                        text = stringResource(R.string.onboarding_step_open),
                                    )
                                    NumberedStep(
                                        index = 3,
                                        text = stringResource(R.string.onboarding_step_stop),
                                    )
                                }
                                InfoBanner(
                                    text = stringResource(R.string.onboarding_note_auto_stop),
                                    icon = Icons.Rounded.Info,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step -= 1 },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.action_back),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
                PrimaryActionButton(
                    text = stringResource(
                        if (step < STEP_COUNT - 1) R.string.action_continue else R.string.action_done,
                    ),
                    icon = if (step < STEP_COUNT - 1) {
                        Icons.AutoMirrored.Rounded.ArrowForward
                    } else {
                        Icons.Rounded.Check
                    },
                    onClick = {
                        if (step < STEP_COUNT - 1) step += 1 else onFinished()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun OnboardingProgress(step: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(STEP_COUNT) { index ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(
                        if (index <= step) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
            )
        }
    }
}

@Composable
private fun OnboardingCard(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(
                icon = icon,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun StepBody(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
