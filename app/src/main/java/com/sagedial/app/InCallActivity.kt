package com.sagedial.app

import android.os.Bundle
import android.telecom.Call
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddIcCall
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.sagedial.app.call.ActiveCallUiState
import com.sagedial.app.call.CallManager
import com.sagedial.app.call.ConferenceParticipantUi
import com.sagedial.app.data.PreferencesRepository
import com.sagedial.app.data.UserSettings
import com.sagedial.app.ui.components.IncomingCallView
import com.sagedial.app.ui.theme.SageDialTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class InCallActivity : ComponentActivity() {

    private var isFinishingSafely = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Immediately discard stale launches or restorations when no live call exists.
        if (!CallManager.hasAnyLiveCall()) {
            finishAndRemoveTaskSafely()
            return
        }

        enableEdgeToEdge()
        val prefsRepository = PreferencesRepository(applicationContext)

        // Observe close events, state, and errors across CREATED..DESTROYED
        // so backgrounding or locking the phone never misses call termination.
        lifecycleScope.launch {
            CallManager.closeUiEvents.collect {
                if (!CallManager.hasAnyLiveCall()) {
                    finishAndRemoveTaskSafely()
                }
            }
        }
        lifecycleScope.launch {
            CallManager.uiState.collect { state ->
                if (!state.hasCall && !CallManager.hasAnyLiveCall()) {
                    finishAndRemoveTaskSafely()
                }
            }
        }
        lifecycleScope.launch {
            CallManager.errorEvents.collect { message ->
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            }
        }

        setContent {
            val settings by prefsRepository.settings.collectAsStateWithLifecycle(
                initialValue = UserSettings()
            )
            val callState by CallManager.uiState.collectAsStateWithLifecycle()

            SageDialTheme(
                themeMode = settings.themeMode,
                useDynamicColor = settings.useDynamicColor
            ) {
                if (callState.callState == Call.STATE_RINGING) {
                    IncomingCallView(
                        uiState = callState,
                        onAnswer = { CallManager.answer() },
                        onDecline = { CallManager.hangUp() },
                        onDeclineWithMessage = { msg -> CallManager.rejectWithMessage(msg) },
                        onSilenceRinger = { CallManager.silenceRinger() }
                    )
                } else {
                    InCallScreen(
                        uiState = callState,
                        onAnswer = { CallManager.answer() },
                        onHangUp = { CallManager.hangUp() },
                        onToggleMute = { CallManager.toggleMute() },
                        onToggleSpeaker = { CallManager.toggleSpeaker() },
                        onToggleHold = { CallManager.toggleHold() },
                        onAddCall = { CallManager.openAddCallDialer() },
                        onSwapCalls = { CallManager.swapCalls() },
                        onMergeCalls = { CallManager.mergeCalls() },
                        onDisconnectParticipant = { id -> CallManager.disconnectParticipant(id) },
                        onSeparateParticipant = { id -> CallManager.separateParticipant(id) }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!CallManager.hasAnyLiveCall()) {
            finishAndRemoveTaskSafely()
            return
        }
        CallManager.onActivityStarted()
    }

    override fun onResume() {
        super.onResume()
        if (!CallManager.hasAnyLiveCall()) {
            finishAndRemoveTaskSafely()
        }
    }

    override fun onStop() {
        CallManager.onActivityStopped()
        super.onStop()
    }

    private fun finishAndRemoveTaskSafely() {
        if (isFinishingSafely || isFinishing || isDestroyed) return
        isFinishingSafely = true
        CallManager.onActivityStopped()
        try {
            finishAndRemoveTask()
        } catch (_: Exception) {
            finish()
        }
    }
}

private fun stateLabel(state: Int, elapsedSec: Long = 0L): String = when (state) {
    Call.STATE_RINGING -> "Incoming call"
    Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
    Call.STATE_ACTIVE -> {
        val mins = elapsedSec / 60
        val secs = elapsedSec % 60
        String.format("%02d:%02d", mins, secs)
    }
    Call.STATE_HOLDING -> "On hold"
    Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> "Call ended"
    else -> "Connecting…"
}

@Composable
private fun InCallScreen(
    uiState: ActiveCallUiState,
    onAnswer: () -> Unit,
    onHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onAddCall: () -> Unit,
    onSwapCalls: () -> Unit,
    onMergeCalls: () -> Unit,
    onDisconnectParticipant: (String) -> Unit,
    onSeparateParticipant: (String) -> Unit
) {
    var elapsedSec by remember { mutableLongStateOf(0L) }

    LaunchedEffect(uiState.callState, uiState.connectTimeMillis) {
        while (uiState.callState == Call.STATE_ACTIVE && uiState.connectTimeMillis > 0L) {
            elapsedSec = ((System.currentTimeMillis() - uiState.connectTimeMillis) / 1000L)
                .coerceAtLeast(0L)
            delay(1000L)
        }
    }

    val callerTitle = uiState.callerName ?: uiState.number.ifBlank { "Unknown" }
    val subtitleNumber = if (!uiState.isConference && !uiState.callerName.isNullOrBlank()) {
        uiState.number
    } else {
        null
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top section: secondary call banner + primary call header + optional conference participants
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                uiState.secondaryCall?.let { secondary ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = uiState.canSwap, onClick = onSwapCalls)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (secondary.isConference) Icons.Rounded.Groups else Icons.Rounded.Pause,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = secondary.displayTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stateLabel(secondary.state),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (uiState.canSwap) {
                                Text(
                                    text = "Swap",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                Text(
                    text = stateLabel(uiState.callState, elapsedSec),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (uiState.isConference) Icons.Rounded.Groups else Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(44.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = callerTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                if (!subtitleNumber.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitleNumber,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (uiState.isConference && uiState.participants.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(uiState.participants, key = { it.id }) { participant ->
                            ParticipantRow(
                                participant = participant,
                                onSeparate = { onSeparateParticipant(participant.id) },
                                onDisconnect = { onDisconnectParticipant(participant.id) }
                            )
                        }
                    }
                }
            }

            // Bottom section: capability-driven action grid + Answer / End call buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (uiState.callState != Call.STATE_RINGING) {
                    // Row 1: Mute, Speaker, Hold/Resume
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CallControlButton(
                            icon = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = if (uiState.isMuted) "Muted" else "Mute",
                            active = uiState.isMuted,
                            enabled = true,
                            onClick = onToggleMute
                        )
                        CallControlButton(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            label = "Speaker",
                            active = uiState.isSpeaker,
                            enabled = true,
                            onClick = onToggleSpeaker
                        )
                        CallControlButton(
                            icon = if (uiState.isOnHold) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            label = if (uiState.isOnHold) "Resume" else "Hold",
                            active = uiState.isOnHold,
                            enabled = uiState.canHold || uiState.canUnhold,
                            onClick = onToggleHold
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Row 2: Add Call, Swap (when 2+ calls), Merge (only when Telecom reports mergeable)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CallControlButton(
                            icon = Icons.Rounded.AddIcCall,
                            label = "Add call",
                            active = false,
                            enabled = true,
                            onClick = onAddCall
                        )
                        if (uiState.canSwap) {
                            CallControlButton(
                                icon = Icons.Rounded.SwapCalls,
                                label = "Swap",
                                active = false,
                                enabled = true,
                                onClick = onSwapCalls
                            )
                        }
                        if (uiState.canMerge) {
                            CallControlButton(
                                icon = Icons.AutoMirrored.Rounded.MergeType,
                                label = "Merge",
                                active = false,
                                enabled = true,
                                onClick = onMergeCalls
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (uiState.callState == Call.STATE_RINGING) {
                        Arrangement.SpaceEvenly
                    } else {
                        Arrangement.Center
                    }
                ) {
                    if (uiState.callState == Call.STATE_RINGING) {
                        IconButton(
                            onClick = onAnswer,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Answer",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onHangUp,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End call",
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val bgColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerLow
        active -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val tintColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(bgColor)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tintColor
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
    }
}

@Composable
private fun ParticipantRow(
    participant: ConferenceParticipantUi,
    onSeparate: () -> Unit,
    onDisconnect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = participant.displayTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = participant.subtitleNumber ?: stateLabel(participant.state),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (participant.canSeparate) {
                IconButton(
                    onClick = onSeparate,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.CallSplit,
                        contentDescription = "Split from conference",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (participant.canDisconnect) {
                IconButton(
                    onClick = onDisconnect,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "Remove participant",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
