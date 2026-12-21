package com.sagedial.app.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sagedial.app.data.CallDirection
import com.sagedial.app.data.RecentCall
import com.sagedial.app.util.SimAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date

@Composable
fun CallDetailsScreen(
    call: RecentCall,
    simAccounts: List<SimAccount>,
    canBlockNumbers: Boolean,
    onBack: () -> Unit,
    onCallBack: () -> Unit,
    onSendSms: () -> Unit,
    onWhatsApp: () -> Unit,
    onCopyNumber: () -> Unit,
    onSaveNewContact: () -> Unit,
    onAddToExistingContact: () -> Unit,
    onEditContact: () -> Unit,
    onBlockNumber: () -> Unit
) {
    val context = LocalContext.current
    var photoBitmap by remember(call.photoUri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(call.photoUri) {
        val uriStr = call.photoUri ?: return@LaunchedEffect
        photoBitmap = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    val dateTimeText = remember(call.timestampMillis) {
        if (call.timestampMillis > 0L) {
            val date = Date(call.timestampMillis)
            val datePart = DateFormat.getMediumDateFormat(context).format(date)
            val timePart = DateFormat.getTimeFormat(context).format(date)
            "$datePart · $timePart"
        } else {
            "Unavailable"
        }
    }

    val durationText = remember(call.durationSeconds, call.direction) {
        when (call.direction) {
            CallDirection.MISSED -> "Missed (not answered)"
            CallDirection.REJECTED -> "Rejected"
            CallDirection.BLOCKED -> "Blocked"
            else -> when {
                call.durationSeconds <= 0L -> "0s"
                call.durationSeconds < 60L -> "${call.durationSeconds}s"
                call.durationSeconds < 3600L -> "${call.durationSeconds / 60}m ${call.durationSeconds % 60}s"
                else -> "${call.durationSeconds / 3600}h ${(call.durationSeconds % 3600) / 60}m"
            }
        }
    }

    val typeLabel = when (call.direction) {
        CallDirection.INCOMING -> "Incoming call"
        CallDirection.OUTGOING -> "Outgoing call"
        CallDirection.MISSED -> "Missed call"
        CallDirection.REJECTED -> "Rejected call"
        CallDirection.BLOCKED -> "Blocked call"
        CallDirection.OTHER -> "Call"
    }

    val matchedSim = remember(call.phoneAccountId, simAccounts) {
        val id = call.phoneAccountId ?: return@remember null
        simAccounts.find { it.id == id || it.handle.id == id }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Text(
                text = "Call details",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Contact Photo / Avatar
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(
                        if (call.isSaved) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.tertiaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                val bmp = photoBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = call.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (call.isSaved) {
                    Text(
                        text = call.displayTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "#",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = call.displayTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            if (call.isSaved) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = call.number,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "Unsaved number",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Primary quick actions row: Call, SMS, WhatsApp, Copy
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                QuickCircleAction(
                    icon = Icons.Rounded.Call,
                    label = "Call",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = onCallBack
                )
                QuickCircleAction(
                    icon = Icons.Rounded.Sms,
                    label = "SMS",
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = onSendSms
                )
                QuickCircleAction(
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    label = "WhatsApp",
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = onWhatsApp
                )
                QuickCircleAction(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Copy",
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurface,
                    onClick = onCopyNumber
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Call Info Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    InfoRow(Icons.Rounded.History, "Call type", typeLabel)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(Icons.Rounded.Schedule, "Date & time", dateTimeText)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(Icons.Rounded.Call, "Duration", durationText)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(
                        Icons.Rounded.Tag,
                        "Calls in history",
                        if (call.callCountForNumber == 1) "1 call" else "${call.callCountForNumber} calls"
                    )
                    if (matchedSim != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        InfoRow(
                            Icons.Rounded.SimCard,
                            "SIM used",
                            "${matchedSim.label} (${matchedSim.carrierName})"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Contact & Management Actions Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    if (!call.isSaved) {
                        ActionRow(
                            icon = Icons.Rounded.PersonAdd,
                            label = "Save as new contact",
                            subtitle = "Create a local or synced contact",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onSaveNewContact
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        ActionRow(
                            icon = Icons.Rounded.Person,
                            label = "Add to existing contact",
                            subtitle = "Attach this number to a saved contact",
                            tint = MaterialTheme.colorScheme.secondary,
                            onClick = onAddToExistingContact
                        )
                    } else if (!call.contactLookupUri.isNullOrBlank()) {
                        ActionRow(
                            icon = Icons.Rounded.Edit,
                            label = "Edit contact",
                            subtitle = "Open in your Contacts app",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onEditContact
                        )
                    }

                    if (canBlockNumbers) {
                        if (!call.isSaved || !call.contactLookupUri.isNullOrBlank()) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        ActionRow(
                            icon = Icons.Rounded.Block,
                            label = "Block number",
                            subtitle = "Add to system blocked callers list",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = onBlockNumber
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCircleAction(
    icon: ImageVector,
    label: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(container)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = content,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
