package com.sagedial.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sagedial.app.data.CallDirection
import com.sagedial.app.data.CallLogRepository
import com.sagedial.app.data.RecentCall
import kotlinx.coroutines.launch

private enum class RecentsFilter(val label: String) {
    ALL("All"),
    UNSAVED("Unsaved"),
    MISSED("Missed"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing")
}

@Composable
fun RecentsScreen(
    calls: List<RecentCall>,
    isLoading: Boolean,
    hasCallLogPermission: Boolean,
    onRefresh: () -> Unit,
    onPermissionsUpdated: (callLog: Boolean, contacts: Boolean) -> Unit,
    onOpenCallDetails: (RecentCall) -> Unit,
    onCallNumber: (String) -> Unit,
    onSmsNumber: (String) -> Unit,
    onWhatsAppNumber: (String) -> Unit,
    onSaveNumberAsContact: (String) -> Unit,
    onCopyNumber: (String) -> Unit
) {
    var activeFilter by remember { mutableStateOf(RecentsFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val callLog = results[Manifest.permission.READ_CALL_LOG] == true
        val contacts = results[Manifest.permission.READ_CONTACTS] == true
        onPermissionsUpdated(callLog, contacts)
    }

    val filterCounts = remember(calls) {
        mapOf(
            RecentsFilter.ALL to calls.size,
            RecentsFilter.UNSAVED to calls.count { !it.isSaved },
            RecentsFilter.MISSED to calls.count {
                it.direction == CallDirection.MISSED || it.direction == CallDirection.REJECTED
            },
            RecentsFilter.INCOMING to calls.count { it.direction == CallDirection.INCOMING },
            RecentsFilter.OUTGOING to calls.count { it.direction == CallDirection.OUTGOING }
        )
    }

    val displayedCalls = remember(calls, activeFilter, searchQuery) {
        val byFilter = when (activeFilter) {
            RecentsFilter.ALL -> calls
            RecentsFilter.UNSAVED -> calls.filter { !it.isSaved }
            RecentsFilter.MISSED -> calls.filter {
                it.direction == CallDirection.MISSED || it.direction == CallDirection.REJECTED
            }
            RecentsFilter.INCOMING -> calls.filter { it.direction == CallDirection.INCOMING }
            RecentsFilter.OUTGOING -> calls.filter { it.direction == CallDirection.OUTGOING }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            byFilter
        } else {
            val lower = q.lowercase()
            val digits = q.filter { it.isDigit() }
            byFilter.filter { call ->
                (call.cachedName?.lowercase()?.contains(lower) == true) ||
                    call.number.lowercase().contains(lower) ||
                    (digits.isNotEmpty() && call.number.filter { it.isDigit() }.contains(digits))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Recents",
                style = MaterialTheme.typography.headlineSmall
            )
            if (hasCallLogPermission) {
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh call log",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!hasCallLogPermission) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "See recent unsaved callers",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Grant call log access so you can send a WhatsApp message to anyone who just called — without saving their number.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_CALL_LOG,
                                        Manifest.permission.READ_CONTACTS
                                    )
                                )
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("Allow Access")
                        }
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search recents") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecentsFilter.entries.forEach { filter ->
                    val selected = activeFilter == filter
                    val count = filterCounts[filter] ?: 0
                    FilterChip(
                        selected = selected,
                        onClick = { activeFilter = filter },
                        label = { Text("${filter.label} ($count)") },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = when (filter) {
                                RecentsFilter.UNSAVED -> MaterialTheme.colorScheme.tertiaryContainer
                                RecentsFilter.MISSED -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.primaryContainer
                            },
                            selectedLabelColor = when (filter) {
                                RecentsFilter.UNSAVED -> MaterialTheme.colorScheme.onTertiaryContainer
                                RecentsFilter.MISSED -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                displayedCalls.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matches found" else "No calls in this filter",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(
                            items = displayedCalls,
                            key = { it.id },
                            contentType = { "recent_call_row" }
                        ) { call ->
                            RecentCallItem(
                                call = call,
                                onRowClick = { onOpenCallDetails(call) },
                                onCallClick = { onCallNumber(call.number) },
                                onSmsClick = { onSmsNumber(call.number) },
                                onWhatsAppClick = { onWhatsAppNumber(call.number) },
                                onSaveContactClick = { onSaveNumberAsContact(call.number) },
                                onCopyClick = { onCopyNumber(call.number) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentCallItem(
    call: RecentCall,
    onRowClick: () -> Unit,
    onCallClick: () -> Unit,
    onSmsClick: () -> Unit,
    onWhatsAppClick: () -> Unit,
    onSaveContactClick: () -> Unit,
    onCopyClick: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val relativeTime = call.relativeTimeLabel

    val directionIcon = when (call.direction) {
        CallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
        CallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
        CallDirection.MISSED, CallDirection.REJECTED, CallDirection.BLOCKED ->
            Icons.AutoMirrored.Rounded.CallMissed
        CallDirection.OTHER -> Icons.Rounded.Call
    }

    val directionTint = when (call.direction) {
        CallDirection.MISSED, CallDirection.REJECTED, CallDirection.BLOCKED ->
            MaterialTheme.colorScheme.error
        CallDirection.OUTGOING -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .combinedClickable(
                    onClick = onRowClick,
                    onLongClick = { showMenu = true }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = call.displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (!call.isSaved) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!call.isSaved) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = "Unsaved",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = directionIcon,
                            contentDescription = null,
                            tint = directionTint,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = buildString {
                                if (call.isSaved) {
                                    append(call.number)
                                    if (relativeTime.isNotEmpty()) append(" · ")
                                }
                                append(relativeTime)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onCallClick,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onSmsClick,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Sms,
                                contentDescription = "SMS",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onWhatsAppClick,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Chat,
                                contentDescription = "WhatsApp",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showMenu) {
            DropdownMenu(
                expanded = true,
                onDismissRequest = { showMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Call details") },
                    onClick = {
                        showMenu = false
                        onRowClick()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Send SMS") },
                    onClick = {
                        showMenu = false
                        onSmsClick()
                    }
                )
                if (!call.isSaved) {
                    DropdownMenuItem(
                        text = { Text("Save as new contact") },
                        onClick = {
                            showMenu = false
                            onSaveContactClick()
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Copy number") },
                    onClick = {
                        showMenu = false
                        onCopyClick()
                    }
                )
            }
        }
    }
}
