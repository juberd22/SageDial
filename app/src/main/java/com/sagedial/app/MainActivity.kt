package com.sagedial.app

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sagedial.app.data.BlockedEntry
import com.sagedial.app.data.BlockedNumbersRepository
import com.sagedial.app.call.CallNotificationManager
import com.sagedial.app.data.CallLogRepository
import com.sagedial.app.data.ContactsRepository
import com.sagedial.app.data.CountryCode
import com.sagedial.app.data.DeviceContact
import com.sagedial.app.data.PreferencesRepository
import com.sagedial.app.data.RecentCall
import com.sagedial.app.data.UserSettings
import com.sagedial.app.ui.components.BlockedNumbersSheet
import com.sagedial.app.ui.components.CountryPickerSheet
import com.sagedial.app.ui.components.SimChooserSheet
import com.sagedial.app.ui.components.SpeedDialSheet
import com.sagedial.app.ui.components.WhatsAppChooserSheet
import com.sagedial.app.ui.screens.CallDetailsScreen
import com.sagedial.app.ui.screens.ContactsScreen
import com.sagedial.app.ui.screens.CreateContactScreen
import com.sagedial.app.ui.screens.KeypadScreen
import com.sagedial.app.ui.screens.RecentsScreen
import com.sagedial.app.ui.screens.SettingsScreen
import com.sagedial.app.ui.theme.SageDialTheme
import com.sagedial.app.util.IntentHelper
import com.sagedial.app.util.PhoneNumberUtils
import com.sagedial.app.util.SimAccount
import kotlinx.coroutines.launch

private enum class DialerTab(val label: String, val icon: ImageVector) {
    KEYPAD("Keypad", Icons.Rounded.Dialpad),
    RECENTS("Recents", Icons.Rounded.History),
    CONTACTS("Contacts", Icons.Rounded.Contacts),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {

    private var pendingIncomingNumber by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CallNotificationManager.ensureChannels(applicationContext)
        pendingIncomingNumber = extractNumberFromIntent(intent)

        val prefsRepository = PreferencesRepository(applicationContext)

        setContent {
            val settings by prefsRepository.settings.collectAsStateWithLifecycle(
                initialValue = UserSettings()
            )
            SageDialTheme(
                themeMode = settings.themeMode,
                useDynamicColor = settings.useDynamicColor
            ) {
                SageDialApp(
                    settings = settings,
                    prefsRepository = prefsRepository,
                    incomingNumber = pendingIncomingNumber,
                    onConsumeIncomingNumber = { pendingIncomingNumber = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNumberFromIntent(intent)?.let { pendingIncomingNumber = it }
    }

    private fun extractNumberFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_DIAL, Intent.ACTION_VIEW -> {
                intent.data?.schemeSpecificPart?.let { PhoneNumberUtils.sanitizeInput(it) }
                    ?.takeIf { it.isNotBlank() }
            }
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                PhoneNumberUtils.extractPhoneNumber(sharedText)
            }
            else -> null
        }
    }
}

@Composable
private fun SageDialApp(
    settings: UserSettings,
    prefsRepository: PreferencesRepository,
    incomingNumber: String?,
    onConsumeIncomingNumber: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentTab by remember { mutableStateOf(DialerTab.KEYPAD) }
    var numberInput by remember { mutableStateOf("") }
    var selectedCountryOverride by remember { mutableStateOf<CountryCode?>(null) }
    var selectedTemplate by remember { mutableStateOf<String?>(null) }
    var clipboardSuggestion by remember { mutableStateOf<String?>(null) }
    var dismissedClipboardNumber by remember { mutableStateOf<String?>(null) }

    var showCountryPickerForKeypad by remember { mutableStateOf(false) }
    var showCountryPickerForDefault by remember { mutableStateOf(false) }
    var showSpeedDialSheet by remember { mutableStateOf(false) }
    var showBlockedNumbersSheet by remember { mutableStateOf(false) }
    var activeCallDetails by remember { mutableStateOf<RecentCall?>(null) }
    var createContactInitialNumber by remember { mutableStateOf<String?>(null) }
    var recentsRefreshTrigger by remember { mutableStateOf(0) }
    var blockedNumbers by remember { mutableStateOf<List<BlockedEntry>>(emptyList()) }
    var canBlockNumbers by remember {
        mutableStateOf(BlockedNumbersRepository.canManageBlockedNumbers(context))
    }
    var pendingWhatsAppLaunch by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var pendingSimChoiceNumber by remember { mutableStateOf<String?>(null) }
    var pendingDirectCallNumber by remember { mutableStateOf<String?>(null) }

    var isDefaultDialer by remember { mutableStateOf(IntentHelper.isDefaultDialer(context)) }
    var hasNotificationPermission by remember {
        mutableStateOf(CallNotificationManager.hasNotificationPermission(context))
    }
    var canUseFullScreenIntent by remember {
        mutableStateOf(CallNotificationManager.canUseFullScreenIntent(context))
    }
    var hasPhoneStatePermission by remember {
        mutableStateOf(IntentHelper.hasReadPhoneStatePermission(context))
    }
    var hasContactsPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var hasWriteContactsPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_CONTACTS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var contacts by remember { mutableStateOf<List<DeviceContact>>(emptyList()) }
    var isLoadingContacts by remember { mutableStateOf(false) }
    var hasCallLogPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CALL_LOG
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var recentCalls by remember { mutableStateOf<List<RecentCall>>(emptyList()) }
    var isLoadingRecents by remember { mutableStateOf(false) }
    var simAccounts by remember {
        mutableStateOf(IntentHelper.getAvailableSimAccounts(context))
    }

    val activeCountry = selectedCountryOverride ?: settings.defaultCountry

    val t9Matches = remember(contacts, numberInput, hasContactsPermission) {
        if (hasContactsPermission && numberInput.isNotEmpty()) {
            ContactsRepository.searchT9(contacts, numberInput, limit = 5)
        } else {
            emptyList()
        }
    }

    fun loadContactsIfPermitted() {
        if (!hasContactsPermission) return
        scope.launch {
            isLoadingContacts = true
            contacts = ContactsRepository.loadContacts(context)
            isLoadingContacts = false
        }
    }

    fun loadRecentsIfPermitted() {
        if (!hasCallLogPermission) return
        scope.launch {
            isLoadingRecents = true
            recentCalls = CallLogRepository.loadRecentCalls(context, hasContactsPermission)
            isLoadingRecents = false
        }
    }

    fun refreshBlockedNumbers() {
        canBlockNumbers = BlockedNumbersRepository.canManageBlockedNumbers(context)
        if (canBlockNumbers) {
            scope.launch {
                blockedNumbers = BlockedNumbersRepository.loadBlockedNumbers(context)
            }
        } else {
            blockedNumbers = emptyList()
        }
    }

    fun refreshDeviceState() {
        isDefaultDialer = IntentHelper.isDefaultDialer(context)
        hasNotificationPermission = CallNotificationManager.hasNotificationPermission(context)
        canUseFullScreenIntent = CallNotificationManager.canUseFullScreenIntent(context)
        hasPhoneStatePermission = IntentHelper.hasReadPhoneStatePermission(context)
        hasCallLogPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        hasContactsPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        hasWriteContactsPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CONTACTS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        simAccounts = if (hasPhoneStatePermission) {
            IntentHelper.getAvailableSimAccounts(context)
        } else {
            emptyList()
        }
        if (hasContactsPermission && contacts.isEmpty()) {
            loadContactsIfPermitted()
        }
        if (hasCallLogPermission && recentCalls.isEmpty()) {
            loadRecentsIfPermitted()
        }
        refreshBlockedNumbers()
    }

    fun proceedWithDirectCall(dialable: String) {
        val currentSims = if (IntentHelper.hasReadPhoneStatePermission(context)) {
            IntentHelper.getAvailableSimAccounts(context).also { simAccounts = it }
        } else {
            emptyList()
        }

        if (currentSims.size <= 1) {
            IntentHelper.placeDirectCall(context, dialable, currentSims.firstOrNull())
        } else {
            val savedSim = settings.defaultSimId?.let { id -> currentSims.find { it.id == id } }
            if (savedSim != null) {
                IntentHelper.placeDirectCall(context, dialable, savedSim)
            } else {
                pendingSimChoiceNumber = dialable
            }
        }
    }

    val callPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasPhoneStatePermission = results[Manifest.permission.READ_PHONE_STATE] == true ||
            IntentHelper.hasReadPhoneStatePermission(context)
        val canCall = results[Manifest.permission.CALL_PHONE] == true ||
            IntentHelper.hasCallPhonePermission(context)
        refreshDeviceState()

        val numberToCall = pendingDirectCallNumber
        pendingDirectCallNumber = null
        if (numberToCall != null) {
            if (canCall) {
                proceedWithDirectCall(numberToCall)
            } else {
                Toast.makeText(
                    context,
                    "Call permission denied — opening system dialer",
                    Toast.LENGTH_SHORT
                ).show()
                IntentHelper.openSystemDialer(context, numberToCall)
            }
        }
    }

    val simPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshDeviceState()
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission = granted
        if (granted) loadContactsIfPermitted()
    }

    val writeContactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasWriteContactsPermission = granted
        if (!granted) {
            Toast.makeText(
                context,
                "Write contacts permission is needed to save contacts",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshDeviceState()
    }

    val defaultDialerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshDeviceState()
    }

    // Handle incoming tel: / share intents
    LaunchedEffect(incomingNumber) {
        if (!incomingNumber.isNullOrBlank()) {
            numberInput = incomingNumber
            currentTab = DialerTab.KEYPAD
            onConsumeIncomingNumber()
        }
    }

    // Check clipboard and default dialer / SIM status when app resumes
    fun checkClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        val candidate = PhoneNumberUtils.extractPhoneNumber(text)
        clipboardSuggestion = if (candidate != null && candidate != dismissedClipboardNumber) {
            candidate
        } else {
            null
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checkClipboard()
                refreshDeviceState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun launchWhatsApp(rawNumber: String, message: String?) {
        val waNumber = PhoneNumberUtils.toWhatsAppNumber(rawNumber, activeCountry)
        if (waNumber == null) {
            Toast.makeText(context, "Please enter a valid mobile number", Toast.LENGTH_SHORT).show()
            return
        }
        val (targetApp, shouldAsk) = IntentHelper.resolveWhatsAppAction(
            context = context,
            preference = settings.whatsAppPreference
        )
        if (shouldAsk) {
            pendingWhatsAppLaunch = waNumber to message
        } else {
            IntentHelper.openWhatsAppChat(context, waNumber, message, targetApp)
        }
    }

    fun launchCall(rawNumber: String) {
        val dialable = PhoneNumberUtils.toDialableNumber(rawNumber, activeCountry)
        if (dialable.isBlank()) {
            Toast.makeText(context, "Please enter a phone number", Toast.LENGTH_SHORT).show()
            return
        }
        if (!settings.directCallEnabled) {
            IntentHelper.openSystemDialer(context, dialable)
            return
        }

        val hasCall = IntentHelper.hasCallPhonePermission(context)
        val hasPhoneState = IntentHelper.hasReadPhoneStatePermission(context)
        if (!hasCall || !hasPhoneState) {
            pendingDirectCallNumber = dialable
            callPermissionsLauncher.launch(
                arrayOf(
                    Manifest.permission.CALL_PHONE,
                    Manifest.permission.READ_PHONE_STATE
                )
            )
            return
        }

        proceedWithDirectCall(dialable)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                DialerTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onBackground,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                DialerTab.KEYPAD -> KeypadScreen(
                    numberInput = numberInput,
                    selectedCountry = activeCountry,
                    templates = settings.templates,
                    selectedTemplate = selectedTemplate,
                    t9Matches = t9Matches,
                    clipboardSuggestion = clipboardSuggestion,
                    hapticsEnabled = settings.hapticsEnabled,
                    soundEnabled = settings.soundEnabled,
                    onDigitPress = { digit ->
                        if (numberInput.length < 18) numberInput += digit
                    },
                    onPlusLongPress = {
                        if (numberInput.isEmpty()) numberInput = "+"
                    },
                    onSpeedDialLongPress = { slot ->
                        val assigned = settings.speedDial[slot]
                        if (assigned.isNullOrBlank()) {
                            Toast.makeText(
                                context,
                                "No contact assigned to speed dial $slot (configure in Settings)",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            launchCall(assigned)
                        }
                    },
                    onBackspace = {
                        if (numberInput.isNotEmpty()) numberInput = numberInput.dropLast(1)
                    },
                    onClear = { numberInput = "" },
                    onPasteFromClipboard = {
                        val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val text =
                            clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        val extracted = PhoneNumberUtils.extractPhoneNumber(text)
                        if (extracted != null) {
                            numberInput = extracted
                        } else {
                            Toast.makeText(
                                context,
                                "No phone number found in clipboard",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onUseClipboardSuggestion = {
                        clipboardSuggestion?.let { numberInput = it }
                    },
                    onDismissClipboardSuggestion = {
                        dismissedClipboardNumber = clipboardSuggestion
                        clipboardSuggestion = null
                    },
                    onOpenCountryPicker = { showCountryPickerForKeypad = true },
                    onSelectTemplate = { selectedTemplate = it },
                    onT9ContactTap = { contact ->
                        numberInput = PhoneNumberUtils.sanitizeInput(contact.number)
                    },
                    onT9ContactCall = { contact ->
                        launchCall(contact.number)
                    },
                    onT9ContactSms = { contact ->
                        IntentHelper.openSms(context, contact.number)
                    },
                    onT9ContactWhatsApp = { contact ->
                        launchWhatsApp(contact.number, selectedTemplate)
                    },
                    onSmsClick = {
                        IntentHelper.openSms(context, numberInput)
                    },
                    onSaveContactClick = {
                        createContactInitialNumber = numberInput
                    },
                    onCallClick = { launchCall(numberInput) },
                    onWhatsAppClick = { launchWhatsApp(numberInput, selectedTemplate) }
                )

                DialerTab.RECENTS -> RecentsScreen(
                    calls = recentCalls,
                    isLoading = isLoadingRecents,
                    hasCallLogPermission = hasCallLogPermission,
                    onRefresh = { loadRecentsIfPermitted() },
                    onPermissionsUpdated = { callLog, contactsGranted ->
                        hasCallLogPermission = callLog
                        hasContactsPermission = contactsGranted
                        if (callLog) loadRecentsIfPermitted()
                        if (contactsGranted && contacts.isEmpty()) loadContactsIfPermitted()
                    },
                    onOpenCallDetails = { call ->
                        activeCallDetails = call
                    },
                    onCallNumber = { num -> launchCall(num) },
                    onSmsNumber = { num -> IntentHelper.openSms(context, num) },
                    onWhatsAppNumber = { num -> launchWhatsApp(num, selectedTemplate) },
                    onSaveNumberAsContact = { num ->
                        createContactInitialNumber = num
                    },
                    onCopyNumber = { num ->
                        IntentHelper.copyPhoneNumber(context, num)
                    }
                )

                DialerTab.CONTACTS -> ContactsScreen(
                    contacts = contacts,
                    favouriteNumbers = settings.favouriteNumbers,
                    hasContactsPermission = hasContactsPermission,
                    isLoading = isLoadingContacts,
                    onRequestPermission = {
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onRefresh = { loadContactsIfPermitted() },
                    onCreateContact = {
                        createContactInitialNumber = ""
                    },
                    onToggleFavourite = { digits ->
                        scope.launch { prefsRepository.toggleFavourite(digits) }
                    },
                    onSelectNumberForKeypad = { num ->
                        numberInput = PhoneNumberUtils.sanitizeInput(num)
                        currentTab = DialerTab.KEYPAD
                    },
                    onCallNumber = { num -> launchCall(num) },
                    onSmsNumber = { num -> IntentHelper.openSms(context, num) },
                    onWhatsAppNumber = { num -> launchWhatsApp(num, selectedTemplate) }
                )

                DialerTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    isDefaultDialer = isDefaultDialer,
                    hasNotificationPermission = hasNotificationPermission,
                    canUseFullScreenIntent = canUseFullScreenIntent,
                    simAccounts = simAccounts,
                    hasPhoneStatePermission = hasPhoneStatePermission,
                    onRequestSetDefaultDialer = {
                        if (isDefaultDialer) {
                            IntentHelper.openDefaultAppsSettings(context)
                        } else {
                            val reqIntent = IntentHelper.createDefaultDialerRequestIntent(context)
                            if (reqIntent != null) {
                                defaultDialerLauncher.launch(reqIntent)
                            } else {
                                IntentHelper.openDefaultAppsSettings(context)
                            }
                        }
                    },
                    onOpenCallNotificationsSettings = {
                        if (!hasNotificationPermission &&
                            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else if (!canUseFullScreenIntent) {
                            IntentHelper.openFullScreenIntentSettings(context)
                        } else {
                            IntentHelper.openAppNotificationSettings(context)
                        }
                    },
                    onDirectCallChange = { enabled ->
                        scope.launch { prefsRepository.setDirectCallEnabled(enabled) }
                    },
                    onDefaultSimChange = { simId ->
                        scope.launch { prefsRepository.setDefaultSimId(simId) }
                    },
                    onRequestSimPermission = {
                        simPermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                    },
                    onOpenSpeedDial = { showSpeedDialSheet = true },
                    onOpenBlockedNumbers = {
                        refreshBlockedNumbers()
                        showBlockedNumbersSheet = true
                    },
                    onOpenCountryPicker = { showCountryPickerForDefault = true },
                    onWhatsAppPrefChange = { pref ->
                        scope.launch { prefsRepository.setWhatsAppPreference(pref) }
                    },
                    onThemeModeChange = { mode ->
                        scope.launch { prefsRepository.setThemeMode(mode) }
                    },
                    onDynamicColorChange = { enabled ->
                        scope.launch { prefsRepository.setUseDynamicColor(enabled) }
                    },
                    onHapticsChange = { enabled ->
                        scope.launch { prefsRepository.setHapticsEnabled(enabled) }
                    },
                    onSoundChange = { enabled ->
                        scope.launch { prefsRepository.setSoundEnabled(enabled) }
                    },
                    onAddTemplate = { text ->
                        scope.launch { prefsRepository.addTemplate(text) }
                    },
                    onRemoveTemplate = { text ->
                        if (selectedTemplate == text) selectedTemplate = null
                        scope.launch { prefsRepository.removeTemplate(text) }
                    },
                    onOpenDefaultLinksSettings = {
                        IntentHelper.openAppDefaultLinksSettings(context)
                    }
                )
            }
        }
    }

    if (showCountryPickerForKeypad) {
        CountryPickerSheet(
            selectedCountry = activeCountry,
            onSelect = { selectedCountryOverride = it },
            onDismiss = { showCountryPickerForKeypad = false }
        )
    }

    if (showCountryPickerForDefault) {
        CountryPickerSheet(
            selectedCountry = settings.defaultCountry,
            onSelect = { country ->
                selectedCountryOverride = null
                scope.launch { prefsRepository.setDefaultCountry(country.iso) }
            },
            onDismiss = { showCountryPickerForDefault = false }
        )
    }

    pendingWhatsAppLaunch?.let { (waDigits, message) ->
        WhatsAppChooserSheet(
            numberDisplay = "+$waDigits",
            onChoose = { app ->
                IntentHelper.openWhatsAppChat(context, waDigits, message, app)
            },
            onDismiss = { pendingWhatsAppLaunch = null }
        )
    }

    pendingSimChoiceNumber?.let { dialable ->
        SimChooserSheet(
            numberDisplay = PhoneNumberUtils.formatForDisplay(dialable),
            simAccounts = simAccounts,
            onChoose = { sim: SimAccount ->
                IntentHelper.placeDirectCall(context, dialable, sim)
            },
            onDismiss = { pendingSimChoiceNumber = null }
        )
    }

    if (showSpeedDialSheet) {
        SpeedDialSheet(
            speedDial = settings.speedDial,
            contacts = contacts,
            onSetSlot = { slot, number ->
                scope.launch { prefsRepository.setSpeedDial(slot, number) }
            },
            onDismiss = { showSpeedDialSheet = false }
        )
    }

    if (showBlockedNumbersSheet) {
        BlockedNumbersSheet(
            canManage = canBlockNumbers,
            blockedNumbers = blockedNumbers,
            onAddBlockedNumber = { number ->
                scope.launch {
                    val ok = BlockedNumbersRepository.blockNumber(context, number)
                    Toast.makeText(
                        context,
                        if (ok) "Blocked $number" else "Could not block number",
                        Toast.LENGTH_SHORT
                    ).show()
                    refreshBlockedNumbers()
                }
            },
            onUnblockNumber = { number ->
                scope.launch {
                    val ok = BlockedNumbersRepository.unblockNumber(context, number)
                    Toast.makeText(
                        context,
                        if (ok) "Unblocked $number" else "Could not unblock number",
                        Toast.LENGTH_SHORT
                    ).show()
                    refreshBlockedNumbers()
                }
            },
            onRequestSetDefaultDialer = {
                val reqIntent = IntentHelper.createDefaultDialerRequestIntent(context)
                if (reqIntent != null) {
                    defaultDialerLauncher.launch(reqIntent)
                } else {
                    IntentHelper.openDefaultAppsSettings(context)
                }
            },
            onDismiss = { showBlockedNumbersSheet = false }
        )
    }

    // Full-screen Call Details overlay
    activeCallDetails?.let { call ->
        BackHandler { activeCallDetails = null }
        CallDetailsScreen(
            call = call,
            simAccounts = simAccounts,
            canBlockNumbers = canBlockNumbers,
            onBack = { activeCallDetails = null },
            onCallBack = { launchCall(call.number) },
            onSendSms = { IntentHelper.openSms(context, call.number) },
            onWhatsApp = { launchWhatsApp(call.number, selectedTemplate) },
            onCopyNumber = { IntentHelper.copyPhoneNumber(context, call.number) },
            onSaveNewContact = {
                activeCallDetails = null
                createContactInitialNumber = call.number
            },
            onAddToExistingContact = {
                IntentHelper.openAddToExistingContact(context, call.number)
            },
            onEditContact = {
                call.contactLookupUri?.let { IntentHelper.openEditContact(context, it) }
            },
            onBlockNumber = {
                scope.launch {
                    val ok = BlockedNumbersRepository.blockNumber(context, call.number)
                    Toast.makeText(
                        context,
                        if (ok) "Blocked ${call.number}" else "Could not block number",
                        Toast.LENGTH_SHORT
                    ).show()
                    refreshBlockedNumbers()
                }
            }
        )
    }

    // Full-screen Create / Save Contact overlay
    createContactInitialNumber?.let { initialNum ->
        BackHandler { createContactInitialNumber = null }
        CreateContactScreen(
            initialPhoneNumber = initialNum,
            hasWriteContactsPermission = hasWriteContactsPermission,
            onRequestWritePermission = {
                writeContactsPermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)
            },
            onCancel = { createContactInitialNumber = null },
            onSaved = {
                createContactInitialNumber = null
                Toast.makeText(context, "Contact saved", Toast.LENGTH_SHORT).show()
                if (hasContactsPermission) {
                    loadContactsIfPermitted()
                }
                if (hasCallLogPermission) {
                    loadRecentsIfPermitted()
                }
                recentsRefreshTrigger++
            }
        )
    }
}
