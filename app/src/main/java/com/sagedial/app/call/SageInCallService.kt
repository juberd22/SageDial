package com.sagedial.app.call

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import com.sagedial.app.InCallActivity
import com.sagedial.app.MainActivity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

data class ConferenceParticipantUi(
    val id: String,
    val displayTitle: String,
    val subtitleNumber: String?,
    val state: Int,
    val canDisconnect: Boolean,
    val canSeparate: Boolean
)

data class SecondaryCallUi(
    val displayTitle: String,
    val state: Int,
    val isConference: Boolean
)

data class ActiveCallUiState(
    val hasCall: Boolean = false,
    val number: String = "",
    val callerName: String? = null,
    val callerPhotoUri: String? = null,
    val simLabel: String? = null,
    val canRespondViaText: Boolean = false,
    val callState: Int = Call.STATE_DISCONNECTED,
    val connectTimeMillis: Long = 0L,
    val isMuted: Boolean = false,
    val isSpeaker: Boolean = false,
    val isConference: Boolean = false,
    val canHold: Boolean = false,
    val canUnhold: Boolean = false,
    val isOnHold: Boolean = false,
    val canSwap: Boolean = false,
    val canMerge: Boolean = false,
    val activeCallCount: Int = 0,
    val secondaryCall: SecondaryCallUi? = null,
    val participants: List<ConferenceParticipantUi> = emptyList()
)

object CallManager {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lookupExecutor = Executors.newSingleThreadExecutor()

    private var service: SageInCallService? = null
    private val trackedCalls = LinkedHashSet<Call>()
    private val participantCallsById = LinkedHashMap<String, Call>()
    private val lookupCache = HashMap<String, Pair<String?, String?>>() // number -> (name, photoUri)
    private val pendingLookups = HashSet<String>()
    private var primaryCall: Call? = null
    private var secondaryCallRef: Call? = null

    private var isInCallActivityVisible: Boolean = false

    private val _uiState = MutableStateFlow(ActiveCallUiState())
    val uiState: StateFlow<ActiveCallUiState> = _uiState.asStateFlow()

    private val _closeUiEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val closeUiEvents: SharedFlow<Unit> = _closeUiEvents.asSharedFlow()

    private val _errorEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val errorEvents: SharedFlow<String> = _errorEvents.asSharedFlow()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            runOnMain {
                handleCallStateChanged(call, state)
            }
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            runOnMain {
                val state = readCallState(call, details)
                handleCallStateChanged(call, state)
            }
        }

        override fun onChildrenChanged(call: Call, children: MutableList<Call>) {
            runOnMain {
                children.forEach { child ->
                    if (!isTerminalState(readCallState(child))) {
                        registerAndTrackCall(child)
                    }
                }
                reconcileAndEmit(notifyCloseIfEmpty = false)
            }
        }

        override fun onParentChanged(call: Call, parent: Call?) {
            runOnMain {
                if (parent != null && !isTerminalState(readCallState(parent))) {
                    registerAndTrackCall(parent)
                }
                reconcileAndEmit(notifyCloseIfEmpty = false)
            }
        }

        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>) {
            runOnMain {
                reconcileAndEmit(notifyCloseIfEmpty = false)
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun readCallState(call: Call, details: Call.Details? = call.details): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            details?.state ?: Call.STATE_NEW
        } else {
            @Suppress("DEPRECATION")
            call.state
        }
    }

    private fun isTerminalState(state: Int): Boolean = state == Call.STATE_DISCONNECTED

    private fun isConferenceCall(call: Call): Boolean {
        val props = call.details?.callProperties ?: 0
        return (props and Call.Details.PROPERTY_CONFERENCE) != 0
    }

    private fun hasCapability(call: Call, capability: Int): Boolean {
        val caps = call.details?.callCapabilities ?: 0
        return (caps and capability) != 0
    }

    private fun topLevelCalls(): List<Call> {
        return trackedCalls.filter { it.parent == null && !isTerminalState(readCallState(it)) }
    }

    private fun formatDisconnectReason(call: Call): String? {
        val cause = call.details?.disconnectCause ?: return null
        val label = cause.label?.toString()?.takeIf { it.isNotBlank() }
        return when (cause.code) {
            DisconnectCause.BUSY -> label ?: "Line is busy"
            DisconnectCause.ERROR -> label ?: "Call failed to connect"
            DisconnectCause.RESTRICTED -> label ?: "Call restricted by carrier"
            DisconnectCause.CONNECTION_MANAGER_NOT_SUPPORTED -> "Calling account not supported"
            DisconnectCause.OTHER -> label?.takeIf { !it.equals("Normal", ignoreCase = true) }
            else -> null
        }
    }

    private fun callIdFor(call: Call): String = System.identityHashCode(call).toString()

    private fun lookupCacheKey(rawNumber: String): String {
        val cleaned = rawNumber.filter { it.isDigit() }
        return if (cleaned.length >= 10) cleaned.takeLast(10) else rawNumber.trim()
    }

    private fun resolveDisplayName(rawNumber: String, telecomDisplayName: String?): String? {
        val cachedName = if (rawNumber.isNotBlank()) lookupCache[lookupCacheKey(rawNumber)]?.first else null
        return cachedName?.takeIf { it.isNotBlank() }
            ?: telecomDisplayName?.takeIf { it.isNotBlank() }
    }

    private fun displayTitleFor(call: Call): String {
        val details = call.details
        val number = details?.handle?.schemeSpecificPart.orEmpty()
        val resolved = resolveDisplayName(number, details?.callerDisplayName)
        return when {
            isConferenceCall(call) -> "Conference call"
            resolved != null -> resolved
            number.isNotBlank() -> number
            else -> "Unknown"
        }
    }

    fun attachService(inCallService: SageInCallService) {
        runOnMain {
            service = inCallService
            CallNotificationManager.ensureChannels(inCallService)
            inCallService.calls?.forEach { existingCall ->
                if (!isTerminalState(readCallState(existingCall))) {
                    registerAndTrackCall(existingCall)
                }
            }
            reconcileAndEmit(notifyCloseIfEmpty = false)
        }
    }

    fun detachService(inCallService: SageInCallService) {
        runOnMain {
            if (service === inCallService) {
                clearAllTrackedCalls()
                lookupCache.clear()
                pendingLookups.clear()
                CallNotificationManager.cancelAll(inCallService)
                service = null
                _uiState.value = ActiveCallUiState(hasCall = false, callState = Call.STATE_DISCONNECTED)
                _closeUiEvents.tryEmit(Unit)
            }
        }
    }

    fun onActivityStarted() {
        isInCallActivityVisible = true
    }

    fun onActivityStopped() {
        isInCallActivityVisible = false
    }

    fun hasAnyLiveCall(): Boolean {
        val hasTrackedLive = trackedCalls.any { !isTerminalState(readCallState(it)) }
        if (hasTrackedLive) return true
        return service?.calls?.any { !isTerminalState(readCallState(it)) } == true
    }

    fun onCallAdded(call: Call) {
        runOnMain {
            val state = readCallState(call)
            if (isTerminalState(state)) {
                formatDisconnectReason(call)?.let { _errorEvents.tryEmit(it) }
                untrackCall(call)
                reconcileAndEmit(notifyCloseIfEmpty = true)
                return@runOnMain
            }

            registerAndTrackCall(call)
            // Also register any children already present on a newly added conference call.
            call.children?.forEach { child ->
                if (!isTerminalState(readCallState(child))) {
                    registerAndTrackCall(child)
                }
            }
            reconcileAndEmit(notifyCloseIfEmpty = false)

            val svc = service
            if (svc != null && hasAnyLiveCall() && !isInCallActivityVisible) {
                val isIncomingRinging = state == Call.STATE_RINGING
                val shouldLaunchFullScreen = when {
                    // Outgoing calls initiated by the user always open the call screen.
                    !isIncomingRinging -> true
                    // Incoming calls: launch full-screen ONLY when device is idle/locked AND Android permits it.
                    CallNotificationManager.isDeviceIdleOrLocked(svc) &&
                        CallNotificationManager.canUseFullScreenIntent(svc) -> true
                    // Device is actively in use OR full-screen intent is restricted: rely on heads-up notification.
                    !CallNotificationManager.hasNotificationPermission(svc) -> {
                        // Graceful fallback if notifications are denied so the user isn't blinded to calls.
                        CallNotificationManager.isDeviceIdleOrLocked(svc)
                    }
                    else -> false
                }

                if (shouldLaunchFullScreen) {
                    val intent = Intent(svc, InCallActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                        )
                    }
                    try {
                        svc.startActivity(intent)
                    } catch (_: Exception) {
                        // Notification remains available as fallback
                    }
                }
            }
        }
    }

    fun onCallRemoved(call: Call) {
        runOnMain {
            formatDisconnectReason(call)?.let { _errorEvents.tryEmit(it) }
            untrackCall(call)
            reconcileAndEmit(notifyCloseIfEmpty = true)
        }
    }

    fun onAudioStateChanged(audioState: CallAudioState) {
        runOnMain {
            if (_uiState.value.hasCall) {
                _uiState.value = _uiState.value.copy(
                    isMuted = audioState.isMuted,
                    isSpeaker = audioState.route == CallAudioState.ROUTE_SPEAKER
                )
            }
        }
    }

    private fun handleCallStateChanged(call: Call, state: Int) {
        if (isTerminalState(state)) {
            formatDisconnectReason(call)?.let { _errorEvents.tryEmit(it) }
            untrackCall(call)
            reconcileAndEmit(notifyCloseIfEmpty = true)
        } else {
            if (!trackedCalls.contains(call)) {
                registerAndTrackCall(call)
            }
            reconcileAndEmit(notifyCloseIfEmpty = false)
        }
    }

    private fun registerAndTrackCall(call: Call) {
        if (trackedCalls.add(call)) {
            call.registerCallback(callCallback, mainHandler)
        }
    }

    private fun untrackCall(call: Call) {
        try {
            call.unregisterCallback(callCallback)
        } catch (_: Exception) {
            // Already unregistered by framework.
        }
        trackedCalls.remove(call)
        if (primaryCall === call) primaryCall = null
        if (secondaryCallRef === call) secondaryCallRef = null
    }

    private fun clearAllTrackedCalls() {
        trackedCalls.toList().forEach { call ->
            try {
                call.unregisterCallback(callCallback)
            } catch (_: Exception) {
                // Ignore
            }
        }
        trackedCalls.clear()
        participantCallsById.clear()
        primaryCall = null
        secondaryCallRef = null
    }

    private fun pruneDisconnectedCalls() {
        val toRemove = trackedCalls.filter { isTerminalState(readCallState(it)) }
        toRemove.forEach { untrackCall(it) }

        val telecomCalls = service?.calls
        if (telecomCalls != null) {
            val staleCalls = trackedCalls.filter { !telecomCalls.contains(it) }
            staleCalls.forEach { untrackCall(it) }
        }
    }

    private fun selectOrderedTopLevelCalls(): List<Call> {
        val priority = mapOf(
            Call.STATE_RINGING to 0,
            Call.STATE_ACTIVE to 1,
            Call.STATE_DIALING to 2,
            Call.STATE_CONNECTING to 3,
            Call.STATE_SELECT_PHONE_ACCOUNT to 4,
            Call.STATE_HOLDING to 5,
            Call.STATE_NEW to 6,
            Call.STATE_DISCONNECTING to 7
        )
        return topLevelCalls().sortedBy { call ->
            priority[readCallState(call)] ?: 99
        }
    }

    private fun canMergeTopLevelCalls(primary: Call, others: List<Call>): Boolean {
        if (hasCapability(primary, Call.Details.CAPABILITY_MERGE_CONFERENCE)) {
            return true
        }
        val conferenceable = primary.conferenceableCalls.orEmpty()
        if (conferenceable.any { !isTerminalState(readCallState(it)) }) {
            return true
        }
        return others.any { other ->
            hasCapability(other, Call.Details.CAPABILITY_MERGE_CONFERENCE) ||
                other.conferenceableCalls.orEmpty().contains(primary)
        }
    }

    private fun reconcileAndEmit(notifyCloseIfEmpty: Boolean) {
        pruneDisconnectedCalls()

        val ordered = selectOrderedTopLevelCalls()
        val selected = ordered.firstOrNull()
        val secondary = ordered.getOrNull(1)

        primaryCall = selected
        secondaryCallRef = secondary
        participantCallsById.clear()

        if (selected == null) {
            lookupCache.clear()
            pendingLookups.clear()
            _uiState.value = ActiveCallUiState(
                hasCall = false,
                callState = Call.STATE_DISCONNECTED,
                activeCallCount = 0
            )
            service?.applicationContext?.let { appCtx ->
                lookupExecutor.execute {
                    CallNotificationManager.cancelAll(appCtx)
                }
            }
            if (notifyCloseIfEmpty) {
                _closeUiEvents.tryEmit(Unit)
            }
            return
        }

        val details = selected.details
        val state = readCallState(selected, details)
        val isConf = isConferenceCall(selected)
        val number = details?.handle?.schemeSpecificPart.orEmpty()
        val cacheKey = if (number.isNotBlank()) lookupCacheKey(number) else ""
        val cachedLookup = if (!isConf && cacheKey.isNotEmpty()) lookupCache[cacheKey] else null
        // Priority: 1) Saved local contact name, 2) Telecom CNAP / callerDisplayName (incl. intl label), 3) phone number
        val callerName = resolveDisplayName(number, details?.callerDisplayName)
        val callerPhotoUri = cachedLookup?.second
        val simLabel = resolveSimLabel(details)
        val canRespondViaText = hasCapability(selected, Call.Details.CAPABILITY_RESPOND_VIA_TEXT)

        if (!isConf && number.isNotBlank() && !lookupCache.containsKey(cacheKey)) {
            triggerBackgroundLookup(number)
        }
        // Also resolve secondary call contact name off the main thread so swap banner matches.
        if (secondary != null && !isConferenceCall(secondary)) {
            val secNum = secondary.details?.handle?.schemeSpecificPart.orEmpty()
            if (secNum.isNotBlank() && !lookupCache.containsKey(lookupCacheKey(secNum))) {
                triggerBackgroundLookup(secNum)
            }
        }

        val isOnHold = state == Call.STATE_HOLDING
        val supportsHoldCap = hasCapability(selected, Call.Details.CAPABILITY_HOLD) ||
            hasCapability(selected, Call.Details.CAPABILITY_SUPPORT_HOLD)
        val canHold = !isOnHold && state == Call.STATE_ACTIVE && supportsHoldCap
        val canUnhold = isOnHold && supportsHoldCap

        val canSwap = secondary != null &&
            readCallState(secondary) != Call.STATE_RINGING &&
            (state == Call.STATE_ACTIVE || state == Call.STATE_HOLDING) &&
            (readCallState(secondary) == Call.STATE_HOLDING || readCallState(secondary) == Call.STATE_ACTIVE) &&
            (supportsHoldCap || hasCapability(secondary, Call.Details.CAPABILITY_HOLD))

        val canMerge = canMergeTopLevelCalls(selected, ordered.drop(1))

        val participants = if (isConf) {
            selected.children.orEmpty()
                .filter { !isTerminalState(readCallState(it)) }
                .map { child ->
                    val id = callIdFor(child)
                    participantCallsById[id] = child
                    val cDetails = child.details
                    val cNumber = cDetails?.handle?.schemeSpecificPart.orEmpty()
                    if (cNumber.isNotBlank() && !lookupCache.containsKey(lookupCacheKey(cNumber))) {
                        triggerBackgroundLookup(cNumber)
                    }
                    val cName = resolveDisplayName(cNumber, cDetails?.callerDisplayName)
                    ConferenceParticipantUi(
                        id = id,
                        displayTitle = cName ?: cNumber.ifBlank { "Participant" },
                        subtitleNumber = if (cName != null && cNumber.isNotBlank()) cNumber else null,
                        state = readCallState(child, cDetails),
                        canDisconnect = hasCapability(
                            child,
                            Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE
                        ),
                        canSeparate = hasCapability(
                            child,
                            Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE
                        )
                    )
                }
        } else {
            emptyList()
        }

        val secondaryUi = secondary?.let {
            SecondaryCallUi(
                displayTitle = displayTitleFor(it),
                state = readCallState(it),
                isConference = isConferenceCall(it)
            )
        }

        @Suppress("DEPRECATION")
        val audioState = service?.callAudioState

        val newState = ActiveCallUiState(
            hasCall = true,
            number = number,
            callerName = if (isConf) "Conference call (${participants.size.coerceAtLeast(2)})" else callerName,
            callerPhotoUri = callerPhotoUri,
            simLabel = simLabel,
            canRespondViaText = canRespondViaText,
            callState = state,
            connectTimeMillis = details?.connectTimeMillis ?: 0L,
            isMuted = audioState?.isMuted ?: false,
            isSpeaker = audioState?.route == CallAudioState.ROUTE_SPEAKER,
            isConference = isConf,
            canHold = canHold,
            canUnhold = canUnhold,
            isOnHold = isOnHold,
            canSwap = canSwap,
            canMerge = canMerge,
            activeCallCount = ordered.size,
            secondaryCall = secondaryUi,
            participants = participants
        )
        _uiState.value = newState

        // Update incoming/ongoing notification off the main thread to avoid blocking UI on avatar decode.
        service?.applicationContext?.let { appCtx ->
            lookupExecutor.execute {
                CallNotificationManager.showOrUpdateNotification(appCtx, newState)
            }
        }
    }

    private fun resolveSimLabel(details: Call.Details?): String? {
        val svc = service ?: return null
        val handle = details?.accountHandle ?: return null
        return try {
            val tm = svc.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return null
            val account = tm.getPhoneAccount(handle)
            account?.label?.toString()?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildLookupCandidates(rawNumber: String): List<String> {
        val candidates = linkedSetOf<String>()
        val trimmed = rawNumber.trim()
        if (trimmed.isNotEmpty()) candidates.add(trimmed)

        val digitsOnly = trimmed.filter { it.isDigit() }
        val hasPlus = trimmed.startsWith("+")
        if (digitsOnly.isNotEmpty()) {
            candidates.add(if (hasPlus) "+$digitsOnly" else digitsOnly)
        }
        // Handle common Indian domestic / +91 / 91 / trunk-0 variants via exact PhoneLookup
        if (digitsOnly.length == 10) {
            candidates.add("+91$digitsOnly")
            candidates.add("0$digitsOnly")
        } else if (digitsOnly.length == 12 && digitsOnly.startsWith("91")) {
            val local10 = digitsOnly.substring(2)
            candidates.add("+$digitsOnly")
            candidates.add(local10)
            candidates.add("0$local10")
        } else if (digitsOnly.length == 11 && digitsOnly.startsWith("0")) {
            val local10 = digitsOnly.substring(1)
            candidates.add(local10)
            candidates.add("+91$local10")
        }
        return candidates.toList()
    }

    private fun triggerBackgroundLookup(number: String) {
        val svc = service ?: return
        val cacheKey = lookupCacheKey(number)
        if (cacheKey.isEmpty() || !pendingLookups.add(cacheKey)) return
        val appContext = svc.applicationContext
        val hasReadContacts = androidx.core.content.ContextCompat.checkSelfPermission(
            appContext,
            android.Manifest.permission.READ_CONTACTS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasReadContacts) {
            pendingLookups.remove(cacheKey)
            return
        }

        lookupExecutor.execute {
            var resolved: Pair<String?, String?> = null to null
            for (candidate in buildLookupCandidates(number)) {
                val match = try {
                    val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon()
                        .appendPath(candidate)
                        .build()
                    appContext.contentResolver.query(
                        uri,
                        arrayOf(
                            ContactsContract.PhoneLookup.DISPLAY_NAME,
                            ContactsContract.PhoneLookup.PHOTO_URI
                        ),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            cursor.getString(0) to cursor.getString(1)
                        } else {
                            null
                        }
                    }
                } catch (_: SecurityException) {
                    null
                } catch (_: Exception) {
                    null
                }
                if (match != null && !match.first.isNullOrBlank()) {
                    resolved = match
                    break
                }
            }

            runOnMain {
                pendingLookups.remove(cacheKey)
                // Only cache & re-emit if a live call is still active (never retain after call ends).
                if (!hasAnyLiveCall()) return@runOnMain
                lookupCache[cacheKey] = resolved
                val needsUpdate = trackedCalls.any {
                    val callNum = it.details?.handle?.schemeSpecificPart.orEmpty()
                    callNum.isNotBlank() && lookupCacheKey(callNum) == cacheKey
                }
                if (needsUpdate) {
                    reconcileAndEmit(notifyCloseIfEmpty = false)
                }
            }
        }
    }

    fun answer() {
        runOnMain {
            val target = trackedCalls.firstOrNull { readCallState(it) == Call.STATE_RINGING }
                ?: primaryCall
            target?.answer(VideoProfile.STATE_AUDIO_ONLY)
        }
    }

    fun hangUp() {
        runOnMain {
            val call = primaryCall ?: topLevelCalls().firstOrNull() ?: return@runOnMain
            when (readCallState(call)) {
                Call.STATE_RINGING -> call.reject(false, null)
                Call.STATE_DISCONNECTED -> {
                    untrackCall(call)
                    reconcileAndEmit(notifyCloseIfEmpty = true)
                }
                else -> call.disconnect()
            }
        }
    }

    /**
     * Rejects an incoming call with a text message via Android Telecom's native
     * Call.reject(true, message) API without requesting SEND_SMS.
     */
    fun rejectWithMessage(message: String) {
        runOnMain {
            val target = trackedCalls.firstOrNull { readCallState(it) == Call.STATE_RINGING }
                ?: primaryCall
                ?: return@runOnMain
            val trimmed = message.trim()
            if (trimmed.isEmpty()) {
                target.reject(false, null)
                return@runOnMain
            }
            val supportsTextReject = hasCapability(target, Call.Details.CAPABILITY_RESPOND_VIA_TEXT)
            try {
                if (supportsTextReject) {
                    target.reject(true, trimmed)
                } else {
                    target.reject(false, null)
                    _errorEvents.tryEmit("Carrier does not support rejecting with a message")
                }
            } catch (_: Exception) {
                try {
                    target.reject(false, null)
                } catch (_: Exception) {
                    // Ignore
                }
                _errorEvents.tryEmit("Could not send rejection message on this device")
            }
        }
    }

    /**
     * Silences the incoming ringtone via TelecomManager.
     */
    fun silenceRinger() {
        runOnMain {
            val svc = service ?: return@runOnMain
            try {
                val tm = svc.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                tm?.silenceRinger()
            } catch (_: Exception) {
                _errorEvents.tryEmit("Unable to silence ringer")
            }
        }
    }

    fun toggleHold() {
        runOnMain {
            val call = primaryCall ?: return@runOnMain
            val state = readCallState(call)
            val supportsHold = hasCapability(call, Call.Details.CAPABILITY_HOLD) ||
                hasCapability(call, Call.Details.CAPABILITY_SUPPORT_HOLD)
            if (!supportsHold) {
                _errorEvents.tryEmit("Hold is not supported for this call")
                return@runOnMain
            }
            try {
                when (state) {
                    Call.STATE_ACTIVE -> call.hold()
                    Call.STATE_HOLDING -> call.unhold()
                    else -> _errorEvents.tryEmit("Call cannot be held right now")
                }
            } catch (_: Exception) {
                _errorEvents.tryEmit("Unable to change hold state")
            }
        }
    }

    fun swapCalls() {
        runOnMain {
            val primary = primaryCall
            val secondary = secondaryCallRef
            if (primary == null || secondary == null) {
                _errorEvents.tryEmit("No second call to swap")
                return@runOnMain
            }

            try {
                val pState = readCallState(primary)
                val sState = readCallState(secondary)
                when {
                    sState == Call.STATE_HOLDING -> secondary.unhold()
                    pState == Call.STATE_ACTIVE -> primary.hold()
                    else -> _errorEvents.tryEmit("Swap is not available right now")
                }
            } catch (_: Exception) {
                _errorEvents.tryEmit("Unable to swap calls on this carrier")
            }
        }
    }

    fun mergeCalls() {
        runOnMain {
            val primary = primaryCall ?: return@runOnMain
            val secondary = secondaryCallRef

            try {
                when {
                    hasCapability(primary, Call.Details.CAPABILITY_MERGE_CONFERENCE) -> {
                        primary.mergeConference()
                    }
                    secondary != null && hasCapability(secondary, Call.Details.CAPABILITY_MERGE_CONFERENCE) -> {
                        secondary.mergeConference()
                    }
                    primary.conferenceableCalls.orEmpty().isNotEmpty() -> {
                        val target = primary.conferenceableCalls.first {
                            !isTerminalState(readCallState(it))
                        }
                        primary.conference(target)
                    }
                    secondary != null && secondary.conferenceableCalls.orEmpty().contains(primary) -> {
                        secondary.conference(primary)
                    }
                    else -> {
                        _errorEvents.tryEmit("Carrier does not support conference merging for these calls")
                    }
                }
            } catch (_: Exception) {
                _errorEvents.tryEmit("Merge rejected by carrier or network")
            }
        }
    }

    fun disconnectParticipant(participantId: String) {
        runOnMain {
            val participant = participantCallsById[participantId] ?: return@runOnMain
            if (!hasCapability(participant, Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE)) {
                _errorEvents.tryEmit("Removing this participant is not supported")
                return@runOnMain
            }
            try {
                participant.disconnect()
            } catch (_: Exception) {
                _errorEvents.tryEmit("Could not disconnect participant")
            }
        }
    }

    fun separateParticipant(participantId: String) {
        runOnMain {
            val participant = participantCallsById[participantId] ?: return@runOnMain
            if (!hasCapability(participant, Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)) {
                _errorEvents.tryEmit("Splitting this participant is not supported")
                return@runOnMain
            }
            try {
                participant.splitFromConference()
            } catch (_: Exception) {
                _errorEvents.tryEmit("Could not split participant from conference")
            }
        }
    }

    fun openAddCallDialer() {
        runOnMain {
            val svc = service ?: return@runOnMain
            val intent = Intent(svc, MainActivity::class.java).apply {
                action = Intent.ACTION_DIAL
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            }
            try {
                svc.startActivity(intent)
            } catch (_: Exception) {
                _errorEvents.tryEmit("Unable to open dialer to add a call")
            }
        }
    }

    fun toggleMute() {
        runOnMain {
            val svc = service ?: return@runOnMain
            @Suppress("DEPRECATION")
            val currentlyMuted = svc.callAudioState?.isMuted ?: false
            svc.setMuted(!currentlyMuted)
        }
    }

    fun toggleSpeaker() {
        runOnMain {
            val svc = service ?: return@runOnMain
            @Suppress("DEPRECATION")
            val currentlySpeaker = svc.callAudioState?.route == CallAudioState.ROUTE_SPEAKER
            val target = if (currentlySpeaker) {
                CallAudioState.ROUTE_EARPIECE
            } else {
                CallAudioState.ROUTE_SPEAKER
            }
            @Suppress("DEPRECATION")
            svc.setAudioRoute(target)
        }
    }

    fun sendDtmf(digit: Char) {
        runOnMain {
            val call = primaryCall ?: return@runOnMain
            call.playDtmfTone(digit)
            call.stopDtmfTone()
        }
    }
}

class SageInCallService : InCallService() {

    override fun onCreate() {
        super.onCreate()
        CallManager.attachService(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        CallManager.detachService(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        CallManager.detachService(this)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.onCallAdded(call)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.onCallRemoved(call)
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        CallManager.onAudioStateChanged(audioState)
    }
}
