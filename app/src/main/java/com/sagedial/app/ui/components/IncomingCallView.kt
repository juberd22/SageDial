package com.sagedial.app.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sagedial.app.call.ActiveCallUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private val DeepBgTop = Color(0xFF0C140E)
private val DeepBgMid = Color(0xFF16251A)
private val DeepBgBottom = Color(0xFF0A0F0C)
private val SageRing = Color(0xFF7FA886)
private val SageAnswer = Color(0xFF3FA362)
private val SageAnswerSoft = Color(0xFF21402B)
private val ClayDecline = Color(0xFFC9554B)
private val ClayDeclineSoft = Color(0xFF3D1F1D)
private val WarmWhite = Color(0xFFF3F1EA)
private val MutedSand = Color(0xFFB4B9AE)

private val QuickRejectMessages = listOf(
    "Can't talk right now.",
    "I'll call you back shortly.",
    "I'm busy. Please message me.",
    "Can I call you later?"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomingCallView(
    uiState: ActiveCallUiState,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onDeclineWithMessage: (String) -> Unit,
    onSilenceRinger: () -> Unit
) {
    val context = LocalContext.current
    var showReplySheet by remember { mutableStateOf(false) }
    var isSilenced by remember { mutableStateOf(false) }
    var actionTriggered by remember { mutableStateOf(false) }
    var customMessage by remember { mutableStateOf("") }
    var photoBitmap by remember(uiState.callerPhotoUri) { mutableStateOf<ImageBitmap?>(null) }

    // Decode contact photo off the main thread with bounded resolution (<= 256px)
    LaunchedEffect(uiState.callerPhotoUri) {
        val uriStr = uiState.callerPhotoUri ?: run {
            photoBitmap = null
            return@LaunchedEffect
        }
        photoBitmap = withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(uriStr)
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
                val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                var sample = 1
                while (maxDim / sample > 256) sample *= 2
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)?.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    val safeAnswer: () -> Unit = {
        if (!actionTriggered) {
            actionTriggered = true
            onAnswer()
        }
    }
    val safeDecline: () -> Unit = {
        if (!actionTriggered) {
            actionTriggered = true
            onDecline()
        }
    }

    // Lightweight GPU-only pulse (graphicsLayer — no layout/recomposition cost)
    val infiniteTransition = rememberInfiniteTransition(label = "incoming_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )
    val chevronOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "chevron_offset"
    )

    val hasSavedName = !uiState.callerName.isNullOrBlank()
    val primaryTitle = if (hasSavedName) uiState.callerName.orEmpty() else uiState.number.ifBlank { "Unknown caller" }
    val secondaryNumber = if (hasSavedName && uiState.number.isNotBlank()) uiState.number else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepBgTop, DeepBgMid, DeepBgBottom)
                )
            )
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top badges: Incoming indicator + optional SIM pill
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF213426)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .graphicsLayer {
                                        alpha = 0.45f + (pulseAlpha * 1.1f).coerceAtMost(0.55f)
                                    }
                                    .clip(CircleShape)
                                    .background(SageRing)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "INCOMING CALL",
                                style = MaterialTheme.typography.labelMedium,
                                color = WarmWhite,
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    uiState.simLabel?.let { sim ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF2A2621)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SimCard,
                                    contentDescription = "SIM",
                                    tint = MutedSand,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = sim,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MutedSand,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(42.dp))

                // Avatar with subtle pulsing ring
                Box(
                    modifier = Modifier.size(164.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(124.dp)
                            .graphicsLayer {
                                scaleX = pulseScale
                                scaleY = pulseScale
                                alpha = pulseAlpha
                            }
                            .border(2.dp, SageRing, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(124.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF24382A))
                            .border(2.dp, SageRing.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = photoBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = primaryTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (hasSavedName) {
                            Text(
                                text = primaryTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "#",
                                fontSize = 46.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WarmWhite
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = SageRing,
                                modifier = Modifier.size(58.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = primaryTitle,
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = WarmWhite,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (secondaryNumber != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = secondaryNumber,
                        fontSize = 18.sp,
                        color = MutedSand,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF2E2A20)
                    ) {
                        Text(
                            text = "Unsaved number",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFD9C398),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Bottom section: Secondary pills + Dual Swipe-Up / Tap controls
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                ) {
                    SecondaryIncomingPill(
                        icon = Icons.AutoMirrored.Rounded.Message,
                        label = "Reply with message",
                        active = false,
                        onClick = { showReplySheet = true }
                    )
                    SecondaryIncomingPill(
                        icon = Icons.Rounded.NotificationsOff,
                        label = if (isSilenced) "Silenced" else "Silence",
                        active = isSilenced,
                        onClick = {
                            if (!isSilenced) {
                                isSilenced = true
                                onSilenceRinger()
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    SwipeCallControl(
                        icon = Icons.Rounded.CallEnd,
                        label = "DECLINE",
                        contentDesc = "Decline call. Tap or swipe up.",
                        circleColor = ClayDecline,
                        trackColor = ClayDeclineSoft,
                        chevronOffset = chevronOffset,
                        enabled = !actionTriggered,
                        onTrigger = safeDecline
                    )

                    SwipeCallControl(
                        icon = Icons.Rounded.Call,
                        label = "ANSWER",
                        contentDesc = "Answer call. Tap or swipe up.",
                        circleColor = SageAnswer,
                        trackColor = SageAnswerSoft,
                        chevronOffset = chevronOffset,
                        enabled = !actionTriggered,
                        onTrigger = safeAnswer
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Swipe up or tap to respond",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSand.copy(alpha = 0.72f)
                )
            }
        }
    }

    if (showReplySheet) {
        ModalBottomSheet(
            onDismissRequest = { showReplySheet = false },
            containerColor = Color(0xFF1A221C),
            contentColor = WarmWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Reply with message",
                    style = MaterialTheme.typography.titleLarge,
                    color = WarmWhite
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (uiState.canRespondViaText) {
                        "Declines the call and sends your reply via your carrier."
                    } else {
                        "Your carrier may not support quick-reply rejection; the call will still be declined."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSand
                )
                Spacer(modifier = Modifier.height(14.dp))

                QuickRejectMessages.forEach { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                showReplySheet = false
                                if (!actionTriggered) {
                                    actionTriggered = true
                                    onDeclineWithMessage(msg)
                                }
                            }
                            .padding(vertical = 13.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Message,
                            contentDescription = null,
                            tint = SageRing,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyLarge,
                            color = WarmWhite
                        )
                    }
                    HorizontalDivider(color = Color(0xFF2B352D))
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customMessage,
                        onValueChange = { customMessage = it },
                        placeholder = { Text("Custom message", color = MutedSand.copy(alpha = 0.7f)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SageRing,
                            unfocusedBorderColor = Color(0xFF39463B),
                            focusedTextColor = WarmWhite,
                            unfocusedTextColor = WarmWhite
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val trimmed = customMessage.trim()
                            if (trimmed.isNotEmpty()) {
                                showReplySheet = false
                                if (!actionTriggered) {
                                    actionTriggered = true
                                    onDeclineWithMessage(trimmed)
                                }
                            }
                        },
                        enabled = customMessage.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SageAnswer,
                            contentColor = WarmWhite
                        )
                    ) {
                        Text("Send")
                    }
                }
            }
        }
    }
}

@Composable
private fun SecondaryIncomingPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) Color(0xFF2D4233) else Color(0xFF1F2B22),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) SageRing else WarmWhite,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) SageRing else WarmWhite,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SwipeCallControl(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    circleColor: Color,
    trackColor: Color,
    chevronOffset: Float,
    enabled: Boolean,
    onTrigger: () -> Unit
) {
    val density = LocalDensity.current
    val maxDragPx = with(density) { 86.dp.toPx() }
    val triggerThresholdPx = maxDragPx * 0.65f

    var rawOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedOffsetY by animateFloatAsState(
        targetValue = rawOffsetY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "swipe_offset"
    )
    val progress = (abs(animatedOffsetY) / maxDragPx).coerceIn(0f, 1f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics {
            contentDescription = contentDesc
            role = Role.Button
        }
    ) {
        // Vertical gesture capsule
        Box(
            modifier = Modifier
                .width(80.dp)
                .height(166.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor.copy(alpha = 0.45f + progress * 0.45f))
                .border(
                    width = 1.dp,
                    color = circleColor.copy(alpha = 0.25f + progress * 0.55f),
                    shape = RoundedCornerShape(50)
                )
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (abs(rawOffsetY) >= triggerThresholdPx) {
                                onTrigger()
                            } else {
                                rawOffsetY = 0f
                            }
                        },
                        onDragCancel = { rawOffsetY = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            rawOffsetY = (rawOffsetY + dragAmount).coerceIn(-maxDragPx, 0f)
                        }
                    )
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            // Subtle upward chevron hints
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
                    .graphicsLayer {
                        translationY = chevronOffset
                        alpha = (1f - progress * 1.4f).coerceIn(0f, 0.7f)
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = circleColor,
                    modifier = Modifier.size(22.dp)
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = circleColor.copy(alpha = 0.55f),
                    modifier = Modifier
                        .size(22.dp)
                        .offset(y = (-10).dp)
                )
            }

            // Draggable + Tappable circular action puck
            Box(
                modifier = Modifier
                    .padding(bottom = 5.dp)
                    .offset { IntOffset(0, animatedOffsetY.roundToInt()) }
                    .size(70.dp)
                    .clip(CircleShape)
                    .background(circleColor)
                    .clickable(enabled = enabled, onClick = onTrigger),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = WarmWhite,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = WarmWhite
        )
    }
}
