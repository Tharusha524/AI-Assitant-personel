package com.lifepilot.feature.roboface

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.agent.Choice
import com.lifepilot.agent.presence.Presence
import com.lifepilot.agent.presence.PresenceSnapshot
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.voice.CheckInKind
import com.lifepilot.domain.voice.ListenResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val Ink = Color(0xFFDDF4FF)
private val InkSoft = Color(0xFF8FB8CC)
private val Accent = Color(0xFF3FA9F5)

@Composable
fun RoboFaceScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onPlanDay: (LocalDate) -> Unit,
    viewModel: RoboFaceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.talk() else viewModel.showProblem(ListenResult.NoPermission)
    }
    val needsMic = state.presence.presence !in setOf(Presence.LISTENING, Presence.THINKING, Presence.SPEAKING)

    // The face is meant to be looked at: keep the screen on while it is open.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // The background is dark in both themes, so the clock and battery icons must be light.
    DisposableEffect(view) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) bars.isAppearanceLightStatusBars = before }
    }

    RoboFaceContent(
        state = state,
        onBack = onBack,
        onTalk = {
            if (needsMic && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                askMic.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                viewModel.talk()
            }
        },
        onCancelListening = viewModel::cancelListening,
        onConfirm = viewModel::confirm,
        onDecline = viewModel::decline,
        onChoose = viewModel::choose,
        onProblemShown = viewModel::clearProblem,
        onOpenSettings = onOpenSettings,
        onReminderDone = viewModel::completeReminder,
        onReminderLater = viewModel::snoozeReminder,
        onOpenTask = onOpenTask,
        onPlan = { onPlanDay(viewModel.dayToPlan(it)) },
    )
}

/** The screen without the view model, so it can be tested; [animate] off stops the face moving. */
@Composable
internal fun RoboFaceContent(
    state: RoboFaceUiState,
    onBack: () -> Unit,
    onTalk: () -> Unit,
    onCancelListening: () -> Unit,
    onConfirm: () -> Unit,
    onDecline: () -> Unit,
    onChoose: (Choice) -> Unit,
    onProblemShown: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onReminderDone: () -> Unit = {},
    onReminderLater: () -> Unit = {},
    onOpenTask: (Long) -> Unit = {},
    onPlan: (CheckInKind) -> Unit = {},
    animate: Boolean = true,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val message = state.problem?.let { problemMessage(it) }
    LaunchedEffect(message) {
        if (message != null) {
            onProblemShown()
            scope.launch { snackbar.showSnackbar(message) }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        FaceView(state.presence, animate, Modifier.fillMaxSize())

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_roboface_back), tint = Ink)
            }
            Text(
                state.name,
                color = InkSoft,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).testTag("roboface_title"),
            )
            IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("roboface_settings")) {
                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.feature_roboface_settings), tint = Ink)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f), Color.Black)))
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Spacer(Modifier.height(32.dp))
            state.reminder?.let { task ->
                ReminderCard(task, onDone = onReminderDone, onLater = onReminderLater, onOpen = { onOpenTask(task.id) })
                Spacer(Modifier.height(12.dp))
            }
            state.heard?.let {
                Text(
                    it,
                    color = InkSoft,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("roboface_heard"),
                )
                Spacer(Modifier.height(8.dp))
            }
            val reply = state.reply?.takeIf { it.isNotBlank() }
            if (reply != null) {
                Text(
                    // The end of a long answer is what is being said; show that part.
                    if (reply.length > 220) "…" + reply.takeLast(220).substringAfter(' ') else reply,
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("roboface_reply"),
                )
                state.source?.let {
                    Text(it, color = InkSoft, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.testTag("roboface_source"))
                }
                Spacer(Modifier.height(12.dp))
            }
            state.checkIn?.let { kind ->
                OutlinedButton(onClick = { onPlan(kind) }, modifier = Modifier.testTag("roboface_plan")) {
                    Text(stringResource(if (kind == CheckInKind.MORNING) R.string.feature_roboface_plan_today else R.string.feature_roboface_plan_tomorrow), color = Ink)
                }
                Spacer(Modifier.height(12.dp))
            }
            if (state.pending != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = Accent), modifier = Modifier.testTag("roboface_confirm")) {
                        Text(stringResource(R.string.feature_roboface_yes))
                    }
                    OutlinedButton(onClick = onDecline, modifier = Modifier.testTag("roboface_decline")) {
                        Text(stringResource(R.string.feature_roboface_no), color = Ink)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            state.choices.forEachIndexed { i, choice ->
                OutlinedButton(onClick = { onChoose(choice) }, modifier = Modifier.fillMaxWidth().testTag("roboface_choice_$i")) {
                    Text(choice.label, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (state.choices.isNotEmpty()) Spacer(Modifier.height(12.dp))

            Text(
                stringResource(statusText(state.presence.presence)),
                color = InkSoft,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.testTag("roboface_status"),
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val listening = state.presence.presence == Presence.LISTENING
                if (listening) {
                    IconButton(onClick = onCancelListening, modifier = Modifier.testTag("roboface_cancel")) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_roboface_cancel), tint = Ink)
                    }
                    Spacer(Modifier.width(16.dp))
                }
                val (icon, label) = when (state.presence.presence) {
                    Presence.LISTENING -> Icons.Outlined.Check to R.string.feature_roboface_done
                    Presence.THINKING -> Icons.Outlined.Stop to R.string.feature_roboface_stop
                    Presence.SPEAKING -> Icons.AutoMirrored.Outlined.VolumeOff to R.string.feature_roboface_quiet
                    else -> Icons.Outlined.Mic to R.string.feature_roboface_talk
                }
                FilledIconButton(
                    onClick = onTalk,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Accent, contentColor = Color.White),
                    modifier = Modifier.size(72.dp).testTag("roboface_talk"),
                ) {
                    Icon(icon, contentDescription = stringResource(label), modifier = Modifier.size(32.dp))
                }
                if (listening) Spacer(Modifier.width(64.dp))
            }
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 120.dp))
    }
}

/** The reminder that opened RoboFace, with what can be done about it. */
@Composable
private fun ReminderCard(task: Task, onDone: () -> Unit, onLater: () -> Unit, onOpen: () -> Unit) {
    Text(stringResource(R.string.feature_roboface_reminder), color = InkSoft, style = MaterialTheme.typography.labelLarge)
    Text(
        task.title,
        color = Ink,
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("roboface_reminder"),
    )
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        Button(onClick = onDone, colors = ButtonDefaults.buttonColors(containerColor = Accent), modifier = Modifier.testTag("roboface_reminder_done")) {
            Text(stringResource(R.string.feature_roboface_reminder_done))
        }
        OutlinedButton(onClick = onLater, modifier = Modifier.testTag("roboface_reminder_later")) {
            Text(stringResource(R.string.feature_roboface_reminder_later), color = Ink)
        }
        OutlinedButton(onClick = onOpen, modifier = Modifier.testTag("roboface_reminder_open")) {
            Text(stringResource(R.string.feature_roboface_reminder_open), color = Ink)
        }
    }
}

/** The moving face. Drawn every frame while [animate] is on. */
@Composable
private fun FaceView(presence: PresenceSnapshot, animate: Boolean, modifier: Modifier) {
    val motion = remember { FaceMotion() }
    val density = LocalDensity.current.density
    // Painting the head's skin takes a moment, so it is done off the main thread.
    val renderer by produceState<FaceRenderer?>(null, density) {
        value = withContext(Dispatchers.Default) { FaceRenderer.get(density).also { it.prepareNet() } }
    }
    val current by rememberUpdatedState(presence)
    var nanos by remember { mutableLongStateOf(0L) }
    if (animate) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { nanos = it - start }
        }
    }
    val shown by animateFloatAsState(if (renderer == null) 0f else 1f, tween(500), label = "face")
    Canvas(modifier.testTag("roboface_face").graphicsLayer { alpha = shown }) {
        val seconds = nanos / 1e9
        motion.update(seconds, current)
        drawIntoCanvas { renderer?.draw(it.nativeCanvas, size.width, size.height, seconds, motion) }
    }
}

private fun statusText(presence: Presence): Int = when (presence) {
    Presence.LISTENING -> R.string.feature_roboface_status_listening
    Presence.THINKING -> R.string.feature_roboface_status_thinking
    Presence.SPEAKING -> R.string.feature_roboface_status_speaking
    Presence.HAPPY -> R.string.feature_roboface_status_done
    Presence.SORRY -> R.string.feature_roboface_status_sorry
    Presence.IDLE -> R.string.feature_roboface_status_idle
}

@Composable
private fun problemMessage(problem: ListenResult): String? = when (problem) {
    ListenResult.NothingHeard -> stringResource(R.string.feature_roboface_listen_nothing)
    ListenResult.NoModel -> stringResource(R.string.feature_roboface_listen_no_model)
    ListenResult.NoPermission -> stringResource(R.string.feature_roboface_listen_no_permission)
    ListenResult.MicBusy -> stringResource(R.string.feature_roboface_listen_mic_busy)
    ListenResult.Failed -> stringResource(R.string.feature_roboface_listen_failed)
    is ListenResult.Heard, ListenResult.Cancelled -> null
}
