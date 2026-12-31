package com.egron.lampan

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.media.projection.MediaProjectionManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.egron.lampan.audio.ChannelMode
import com.egron.lampan.audio.playChannelTestTone
import com.egron.lampan.raop.AirPlayDevice
import com.egron.lampan.raop.AirPlay2Client
import com.egron.lampan.raop.AirPlay2WrongCodeException
import com.egron.lampan.raop.AirPlayDiscovery
import com.egron.lampan.raop.AirPlayProtocol
import com.egron.lampan.raop.AirPlayReceiverProbe
import com.egron.lampan.ui.theme.LampanTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val preferences = remember { PreferencesManager(this@MainActivity) }
            var isDarkTheme by rememberSaveable {
                mutableStateOf(preferences.isDarkThemeEnabled())
            }
            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { isDarkTheme },
                    navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { isDarkTheme },
                )
            }
            LampanTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = {
                            isDarkTheme = !isDarkTheme
                            preferences.saveDarkThemeEnabled(isDarkTheme)
                        }
                    )
                }
            }
        }
    }
}

// Helper to get current WiFi SSID
private fun getCurrentSsid(context: Context): String {
    val rawSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork
        val capabilities = connectivityManager.getNetworkCapabilities(network)
        val transportInfo = capabilities?.transportInfo
        if (transportInfo is WifiInfo) {
            transportInfo.ssid
        } else {
            "<unknown ssid>"
        }
    } else {
        val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val info = wifiManager.connectionInfo
        info.ssid
    }
    // ssid returns with quotes, e.g. "MyNetwork", or <unknown ssid>
    return rawSsid.replace("\"", "")
}

private fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

private fun requestMediaProjection(
    context: Context,
    launcher: androidx.activity.result.ActivityResultLauncher<Intent>
) {
    val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    launcher.launch(mgr.createScreenCaptureIntent())
}

private enum class ReceiverReachability {
    NONE,
    CHECKING,
    REACHABLE,
    VERIFIED,
    DIFFERENT_RECEIVER,
    UNREACHABLE,
}

private data class AddDeviceReturnState(
    val device: AirPlayDevice?,
    val receiverAddresses: Set<String>,
    val protocol: AirPlayProtocol,
    val ipAddress: String,
)

internal data class GroupTimingReceiver(
    val address: String,
    val key: String,
    val name: String,
)

private const val REACHABILITY_REFRESH_MS = 10_000L
private val RECEIVER_AVAILABLE_COLOR = Color(0xFF4CAF50)

private fun aggregateReceiverReachability(
    addresses: Set<String>,
    statuses: Map<String, ReceiverReachability>,
): ReceiverReachability {
    if (addresses.isEmpty()) return ReceiverReachability.NONE
    val selectedStatuses = addresses.map { statuses[it] ?: ReceiverReachability.CHECKING }
    return when {
        ReceiverReachability.DIFFERENT_RECEIVER in selectedStatuses ->
            ReceiverReachability.DIFFERENT_RECEIVER
        ReceiverReachability.UNREACHABLE in selectedStatuses -> ReceiverReachability.UNREACHABLE
        ReceiverReachability.CHECKING in selectedStatuses -> ReceiverReachability.CHECKING
        selectedStatuses.all { it == ReceiverReachability.VERIFIED } ->
            ReceiverReachability.VERIFIED
        else -> ReceiverReachability.REACHABLE
    }
}

private fun normalizedReceiverAddress(rawAddress: String): String {
    val (host, port) = parseIpAndPort(rawAddress)
    return if (host.isEmpty()) "" else "$host:$port"
}

private fun preferredReceiverAddress(device: AirPlayDevice): String {
    val port = requireNotNull(device.portFor(device.preferredProtocol))
    return "${device.ip}:$port"
}

@Composable
fun MainScreen(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val prefsManager = remember { PreferencesManager(context) }
    val airPlay2CredentialStore = remember { AirPlay2CredentialStore(context) }
    val uiScope = rememberCoroutineScope()
    val currentSsid = remember { getCurrentSsid(context) }

    val initialIpAddress = remember(currentSsid) {
        val networkAddress = prefsManager.getIpForSsid(currentSsid)
        if (currentSsid.isUsableNetworkName()) {
            networkAddress
        } else {
            networkAddress.ifEmpty { prefsManager.getLastUsedIp() }
        }
    }
    val initialDevice = remember(initialIpAddress) {
        val receiver = normalizedReceiverAddress(initialIpAddress)
        val remembered = receiver
            .takeIf { it.isNotEmpty() }
            ?.let(prefsManager::getAirPlayCapabilities)
        remembered ?: receiver.takeIf { it.isNotEmpty() }?.let {
            val (host, port) = parseIpAndPort(initialIpAddress)
            if (
                airPlay2CredentialStore.contains(it) ||
                airPlay2CredentialStore.containsPassword(it)
            ) {
                AirPlayDevice(
                    name = host,
                    ip = host,
                    airPlay2Port = port,
                    airPlay2RequiresPassword = true,
                )
            } else {
                null
            }
        }
    }
    var ipAddress by remember { mutableStateOf(initialIpAddress) }

    // Function to update IP and save to prefs
    val updateIpAddress = { newIp: String ->
        ipAddress = newIp
        if (currentSsid.isNotEmpty() && currentSsid != "<unknown ssid>") {
            prefsManager.saveIpForSsid(currentSsid, newIp)
        }
        prefsManager.saveLastUsedIp(newIp)
    }

    val focusManager = LocalFocusManager.current
    var isConnected by remember { mutableStateOf(false) }
    var isConnecting by remember { mutableStateOf(false) }
    var receiverProtocol by rememberSaveable {
        mutableStateOf(initialDevice?.preferredProtocol ?: AirPlayProtocol.AIRPLAY_1)
    }
    var selectedDevice by remember { mutableStateOf(initialDevice) }
    var knownDevices by remember {
        mutableStateOf(
            (prefsManager.getKnownAirPlayDevices(currentSsid) + listOfNotNull(initialDevice))
                .distinctBy { it.ip }
                .sortedBy { it.name.lowercase() },
        )
    }
    var selectedReceiverAddresses by remember {
        mutableStateOf(initialDevice?.let(::preferredReceiverAddress)?.let(::setOf).orEmpty())
    }
    var pendingReceiverAddresses by remember { mutableStateOf(emptySet<String>()) }
    var isAddingDevice by remember { mutableStateOf(initialDevice == null) }
    var addDeviceReturnState by remember { mutableStateOf<AddDeviceReturnState?>(null) }
    var receiverReachabilityByAddress by remember {
        mutableStateOf(emptyMap<String, ReceiverReachability>())
    }
    var airPlay2Password by remember { mutableStateOf("") }
    var airPlay2PasswordDrafts by remember {
        mutableStateOf(emptyMap<String, String>())
    }
    var hasSavedAirPlay2Pairing by remember { mutableStateOf(false) }
    var hasSavedAirPlay2Password by remember { mutableStateOf(false) }
    var confirmForgetAirPlay2Pairing by remember { mutableStateOf(false) }
    var receiverPendingRemoval by remember { mutableStateOf<AirPlayDevice?>(null) }
    var channelRevision by remember { mutableStateOf(0) }
    val receiverChannels = remember(knownDevices, channelRevision) {
        knownDevices.associate { device ->
            val address = preferredReceiverAddress(device)
            address to prefsManager.getReceiverChannel(address)
        }
    }
    var channelSheetAddress by remember { mutableStateOf<String?>(null) }
    var volume by remember { mutableStateOf(prefsManager.getVolume()) }
    var mutePhoneMediaEnabled by remember { mutableStateOf(prefsManager.isPhoneMediaMuteEnabled()) }
    var phoneMediaMuted by remember { mutableStateOf(false) }
    var receiverVolumes by remember { mutableStateOf(emptyMap<String, Int>()) }
    var volumeRevision by remember { mutableStateOf(0) }
    var volumeAcknowledgement by remember { mutableStateOf(0L) }
    var volumeRequestId by remember { mutableStateOf(System.nanoTime()) }
    var showDebugInformation by remember {
        mutableStateOf(prefsManager.isDebugInformationEnabled())
    }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    val nowPlaying by NowPlayingRepository.info.collectAsState()
    var showManualEntry by rememberSaveable { mutableStateOf(initialIpAddress.isNotBlank() && initialDevice == null) }
    var showReceiverOptions by rememberSaveable { mutableStateOf(false) }
    var nowPlayingInformationEnabled by remember {
        mutableStateOf(prefsManager.isNowPlayingInformationEnabled())
    }
    var nowPlayingTipDismissed by remember { mutableStateOf(prefsManager.isNowPlayingTipDismissed()) }
    var nowPlayingAccessEnabled by remember {
        mutableStateOf(isNowPlayingAccessEnabled(context))
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Use a list for logs
    var statusLogs by remember { mutableStateOf(listOf("Ready.")) }
    val listState = rememberLazyListState()
    val appendLog: (String) -> Unit = { message ->
        uiScope.launch {
            statusLogs = (statusLogs + message).takeLast(100)
        }
    }

    // Discovery State
    var isScanning by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var discoveredDevices by remember { mutableStateOf(emptyList<AirPlayDevice>()) }
    val discovery = remember { AirPlayDiscovery(context) }

    // Stereo pair suggestion. "Not now" hides it until the app restarts;
    // after "Use as pair" a confirmation with undo replaces it.
    var pairTipHidden by remember { mutableStateOf(emptySet<Set<String>>()) }
    var pairConfirmation by remember { mutableStateOf<Map<String, ChannelMode>?>(null) }
    val pairNames = knownDevices
        .filter { preferredReceiverAddress(it) in selectedReceiverAddresses }
        .associate { preferredReceiverAddress(it) to it.name }
    val pairRoles = stereoPairRoles(pairNames)?.takeIf { roles ->
        val (first, second) = roles.keys.toList()
        roles.keys.all { receiverChannels[it] == ChannelMode.STEREO } &&
            !prefsManager.isSameSpeaker(first, second) &&
            roles.keys !in pairTipHidden
    }
    val showPairTip = pairRoles != null && !isAddingDevice && pairConfirmation == null
    val showPairConfirmation = pairConfirmation != null && !isAddingDevice

    var discoveredSelection by remember { mutableStateOf(emptySet<String>()) }

    /**
     * Saves the chosen nearby speakers and selects them. While streaming, a
     * single speaker joins the stream live; several are saved so they can be
     * ticked in the list, since live joins happen one at a time.
     */
    fun addDiscoveredSpeakers(devices: List<AirPlayDevice>) {
        if (devices.isEmpty()) return
        val added = devices.map { device ->
            val rememberedPreference = knownDevices
                .firstOrNull { it.ip == device.ip }
                ?.protocolPreference
            device.copy(protocolPreference = rememberedPreference).also {
                prefsManager.saveAirPlayCapabilities(it, currentSsid)
            }
        }
        knownDevices = prefsManager.getKnownAirPlayDevices(currentSsid)
        discoveredSelection = emptySet()
        val first = added.first()
        selectedDevice = first
        receiverProtocol = first.preferredProtocol
        isAddingDevice = false
        addDeviceReturnState = null
        isScanning = false
        updateIpAddress(preferredReceiverAddress(first))
        if (!isConnected) {
            selectedReceiverAddresses = added.map(::preferredReceiverAddress).toSet()
        } else if (added.size == 1) {
            val address = preferredReceiverAddress(first)
            val missingAccess = first.preferredProtocol == AirPlayProtocol.AIRPLAY_2 &&
                first.airPlay2RequiresPassword != false &&
                !airPlay2CredentialStore.contains(address) &&
                !airPlay2CredentialStore.containsPassword(address)
            when {
                address in selectedReceiverAddresses -> Unit
                missingAccess -> errorMessage =
                    resources.getString(R.string.main_connect_alone_live, first.name)
                pendingReceiverAddresses.isEmpty() -> {
                    pendingReceiverAddresses = setOf(address)
                    addReceiverToStream(context, address)
                }
            }
        }
    }

    // Pairing with a code shown on the TV. The open pairing holds the
    // connection that requested the code; closing it discards that code.
    var savedAccessRevision by remember { mutableStateOf(0) }
    var codePairing by remember { mutableStateOf<AirPlay2Client.AirPlay2CodePairing?>(null) }
    var codePairingReceiver by remember { mutableStateOf("") }
    var codePairingName by remember { mutableStateOf("") }
    var codeEntry by remember { mutableStateOf("") }
    var codeRejected by remember { mutableStateOf(false) }
    var codePairingBusy by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { codePairing?.close() } }

    fun startCodePairing() {
        val (host, port) = parseIpAndPort(ipAddress)
        codePairingReceiver = normalizedReceiverAddress(ipAddress)
        codePairingName = selectedDevice?.name ?: host
        codeEntry = ""
        codeRejected = false
        isConnecting = true
        uiScope.launch {
            try {
                codePairing = withContext(Dispatchers.IO) {
                    AirPlay2Client(host, port, appendLog).startCodePairing()
                }
            } catch (error: Exception) {
                errorMessage = resources.getString(R.string.main_couldn_t_ask_the_receiver_for_a_code)
                appendLog("[AP2] Code request failed: ${error.message}")
            } finally {
                isConnecting = false
            }
        }
    }

    fun closeCodePairing() {
        codePairing?.let { pairing -> uiScope.launch(Dispatchers.IO) { pairing.close() } }
        codePairing = null
        codeRejected = false
    }

    fun finishCodePairing() {
        val pairing = codePairing ?: return
        codePairingBusy = true
        uiScope.launch {
            try {
                val credentials = withContext(Dispatchers.IO) { pairing.finish(codeEntry) }
                airPlay2CredentialStore.save(codePairingReceiver, credentials)
                // The pairing replaces any older password for this receiver.
                runCatching { airPlay2CredentialStore.removePassword(codePairingReceiver) }
                hasSavedAirPlay2Pairing = true
                hasSavedAirPlay2Password = false
                appendLog("[AP2] Paired with $codePairingName; future connections need no code")
                closeCodePairing()
            } catch (error: AirPlay2WrongCodeException) {
                // This attempt is spent; a new code is needed to try again.
                withContext(Dispatchers.IO) { pairing.close() }
                codePairing = null
                codeRejected = true
            } catch (error: Exception) {
                errorMessage = resources.getString(R.string.main_pairing_failed, codePairingName)
                appendLog("[AP2] Code pairing failed: ${error.message}")
                closeCodePairing()
            } finally {
                codePairingBusy = false
            }
        }
    }

    fun setChannel(address: String, mode: ChannelMode) {
        prefsManager.saveReceiverChannel(address, mode)
        channelRevision++
        // The service ignores speakers that aren't part of the current stream.
        if (isConnected) setReceiverChannel(context, address, mode)
    }

    val rememberCurrentCapabilities: () -> Unit = {
        val (host, port) = parseIpAndPort(ipAddress)
        if (host.isNotEmpty()) {
            val current = selectedDevice
            val remembered = AirPlayDevice(
                name = current?.name ?: host,
                ip = host,
                airPlay1Port = current?.airPlay1Port
                    ?: port.takeIf { receiverProtocol == AirPlayProtocol.AIRPLAY_1 },
                airPlay2Port = current?.airPlay2Port
                    ?: port.takeIf { receiverProtocol == AirPlayProtocol.AIRPLAY_2 },
                airPlay2RequiresPassword = current?.airPlay2RequiresPassword
                    ?: true.takeIf { receiverProtocol == AirPlayProtocol.AIRPLAY_2 },
                receiverId = current?.receiverId,
                protocolPreference = current?.protocolPreference,
            )
            prefsManager.saveAirPlayCapabilities(remembered, currentSsid)
            selectedDevice = remembered
            knownDevices = prefsManager.getKnownAirPlayDevices(currentSsid)
            if (selectedReceiverAddresses.isEmpty()) {
                selectedReceiverAddresses = setOf(preferredReceiverAddress(remembered))
            }
            isAddingDevice = false
            addDeviceReturnState = null
        }
    }

    LaunchedEffect(ipAddress, savedAccessRevision) {
        val (host, port) = parseIpAndPort(ipAddress)
        if (host.isEmpty()) {
            hasSavedAirPlay2Pairing = false
            hasSavedAirPlay2Password = false
            airPlay2Password = ""
        } else {
            val receiver = "$host:$port"
            try {
                val (hasPairing, savedPassword) = withContext(Dispatchers.IO) {
                    airPlay2CredentialStore.contains(receiver) to
                        airPlay2CredentialStore.loadPassword(receiver)
                }
                hasSavedAirPlay2Pairing = hasPairing
                hasSavedAirPlay2Password = savedPassword != null
                airPlay2Password = airPlay2PasswordDrafts[receiver]
                    ?: savedPassword.orEmpty()
            } catch (error: AirPlay2CredentialStoreException) {
                hasSavedAirPlay2Password = false
                airPlay2Password = airPlay2PasswordDrafts[receiver].orEmpty()
                appendLog("[AP2] ${error.message}")
            }
        }
    }

    val currentReceiverAddress = normalizedReceiverAddress(ipAddress)
    val activeReceiverAddresses = selectedReceiverAddresses.ifEmpty {
        setOf(currentReceiverAddress).filter(String::isNotEmpty).toSet()
    }
    val groupTimingReceivers = selectedReceiverAddresses.map { address ->
        val device = knownDevices.firstOrNull {
            preferredReceiverAddress(it) == address
        }
        GroupTimingReceiver(
            address = address,
            key = device?.let(::receiverSyncKey) ?: address,
            name = device?.name ?: address,
        )
    }.sortedBy { it.name.lowercase() }
    val groupTimingKeys = groupTimingReceivers.map(GroupTimingReceiver::key)
    val timingGroupIdentity = groupSyncIdentity(groupTimingKeys)
    var showCalibration by remember(timingGroupIdentity, isConnected) { mutableStateOf(false) }
    var groupSyncProfile by remember(timingGroupIdentity) {
        mutableStateOf(
            if (groupTimingKeys.distinct().size > 1) {
                prefsManager.getGroupSyncProfile(groupTimingKeys)
            } else {
                null
            },
        )
    }
    val receiverDelaysMs = groupSyncProfile?.let { profile ->
        groupTimingReceivers.associate { receiver ->
            receiver.address to (profile.delaysMs[receiver.key] ?: 0)
        }
    }.orEmpty()
    val receiverReachability = aggregateReceiverReachability(
        activeReceiverAddresses,
        receiverReachabilityByAddress,
    )

    LaunchedEffect(ipAddress, isConnected, selectedReceiverAddresses, knownDevices) {
        val targets = (selectedReceiverAddresses + currentReceiverAddress)
            .filter(String::isNotEmpty)
            .toSet()
        if (targets.isEmpty()) {
            return@LaunchedEffect
        }
        if (isConnected) {
            receiverReachabilityByAddress = receiverReachabilityByAddress + targets.associateWith {
                receiverReachabilityByAddress[it]
                    ?.takeIf { status -> status == ReceiverReachability.VERIFIED }
                    ?: ReceiverReachability.REACHABLE
            }
            return@LaunchedEffect
        }
        while (true) {
            receiverReachabilityByAddress = receiverReachabilityByAddress +
                targets.associateWith { ReceiverReachability.CHECKING }
            val results = coroutineScope {
                targets.map { address ->
                    async(Dispatchers.IO) {
                        val (host, port) = parseIpAndPort(address)
                        address to runCatching {
                            AirPlayReceiverProbe(host, port).getInfo()
                        }.getOrNull()
                    }
                }.awaitAll().toMap()
            }
            var capabilitiesChanged = false
            val statuses = results.mapValues { (address, info) ->
                if (info == null) {
                    ReceiverReachability.UNREACHABLE
                } else {
                    val remembered = selectedDevice
                        ?.takeIf { preferredReceiverAddress(it) == address }
                        ?: prefsManager.getAirPlayCapabilities(address)
                    val rememberedId = remembered?.receiverId
                    val receivedId = info.receiverId
                    if (
                        rememberedId != null &&
                        info.receiverIds.isNotEmpty() &&
                        rememberedId !in info.receiverIds
                    ) {
                        ReceiverReachability.DIFFERENT_RECEIVER
                    } else if (receivedId != null && remembered != null) {
                        if (rememberedId != receivedId) {
                            val identified = remembered.copy(
                                name = info.name ?: remembered.name,
                                receiverId = receivedId,
                            )
                            prefsManager.saveAirPlayCapabilities(identified, currentSsid)
                            if (selectedDevice?.let(::preferredReceiverAddress) == address) {
                                selectedDevice = identified
                            }
                            capabilitiesChanged = true
                        }
                        ReceiverReachability.VERIFIED
                    } else {
                        ReceiverReachability.REACHABLE
                    }
                }
            }
            receiverReachabilityByAddress = receiverReachabilityByAddress + statuses
            if (capabilitiesChanged) {
                knownDevices = prefsManager.getKnownAirPlayDevices(currentSsid)
            }
            delay(REACHABILITY_REFRESH_MS)
        }
    }

    // Listen for errors and status from Service
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "com.egron.lampan.ERROR") {
                    val error = intent.getStringExtra("ERROR_MSG")
                    if (error != null) {
                        savedAccessRevision++
                        errorMessage = error
                        isConnected = false
                        showPlayer = false
                        val detail = intent.getStringExtra("ERROR_LOG_MSG") ?: error
                        statusLogs = statusLogs + "Error: $detail"
                    }
                } else if (intent?.action == "com.egron.lampan.STATUS") {
                    val status = intent.getStringExtra("STATUS_MSG")
                    if (status != null) {
                        if (status == "[AP2] Pairing identity saved") {
                            hasSavedAirPlay2Pairing = true
                        }
                        if (status == "[AP2] Receiver password saved securely") {
                            hasSavedAirPlay2Password = true
                        }
                        if (status == "Connected. Starting capture...") {
                            receiverReachabilityByAddress = receiverReachabilityByAddress +
                                activeReceiverAddresses.associateWith { address ->
                                    receiverReachabilityByAddress[address]
                                        ?.takeIf {
                                            it == ReceiverReachability.VERIFIED
                                        }
                                        ?: ReceiverReachability.REACHABLE
                                }
                            rememberCurrentCapabilities()
                        }
                        statusLogs = (statusLogs + status).takeLast(100)
                    }
                } else if (intent?.action == AudioCaptureService.ACTION_RECEIVER_STATE) {
                    val active = intent.getStringArrayListExtra(
                        AudioCaptureService.EXTRA_ACTIVE_RECEIVERS,
                    ).orEmpty().toSet()
                    val streamActive = intent.getBooleanExtra(
                        AudioCaptureService.EXTRA_IS_STREAMING,
                        active.isNotEmpty(),
                    )
                    val receiverError = intent.getStringExtra(
                        AudioCaptureService.EXTRA_RECEIVER_ERROR,
                    )
                    isConnected = streamActive
                    // Close the player only on the service's word: right after a
                    // configuration change isConnected is briefly false.
                    if (!streamActive) showPlayer = false
                    phoneMediaMuted = intent.getBooleanExtra(AudioCaptureService.EXTRA_PHONE_MEDIA_MUTED, false)
                    isConnecting = false
                    if (streamActive && active.isNotEmpty()) {
                        selectedReceiverAddresses = active
                        volume = intent.getFloatExtra(
                            AudioCaptureService.EXTRA_CURRENT_VOLUME,
                            volume,
                        )
                        receiverVolumes = intent.getStringArrayListExtra(
                            AudioCaptureService.EXTRA_VOLUME_RECEIVERS,
                        ).orEmpty().zip(intent.getIntegerArrayListExtra(
                            AudioCaptureService.EXTRA_RECEIVER_VOLUMES,
                        ).orEmpty()).toMap()
                        volumeRevision++
                        volumeAcknowledgement = maxOf(volumeAcknowledgement, intent.getLongExtra(
                            AudioCaptureService.EXTRA_VOLUME_REQUEST_ID, 0,
                        ))
                    }
                    pendingReceiverAddresses = emptySet()
                    receiverError?.let { errorMessage = it }

                    val focusedAddress = selectedDevice?.let(::preferredReceiverAddress)
                    if (active.isNotEmpty() && focusedAddress !in active) {
                        knownDevices.firstOrNull {
                            preferredReceiverAddress(it) in active
                        }?.let { next ->
                            selectedDevice = next
                            receiverProtocol = next.preferredProtocol
                            updateIpAddress(preferredReceiverAddress(next))
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction("com.egron.lampan.ERROR")
            addAction("com.egron.lampan.STATUS")
            addAction(AudioCaptureService.ACTION_RECEIVER_STATE)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        context.startService(
            Intent(context, AudioCaptureService::class.java).apply {
                action = AudioCaptureService.ACTION_QUERY_STATE
            },
        )
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text(stringResource(R.string.main_error)) },
            text = { Text(errorMessage ?: stringResource(R.string.main_unknown_error)) },
            confirmButton = {
                TextButton(onClick = { errorMessage = null }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }

    if (confirmForgetAirPlay2Pairing) {
        AlertDialog(
            onDismissRequest = { confirmForgetAirPlay2Pairing = false },
            title = { Text(stringResource(R.string.main_forget_saved_airplay_2_access)) },
            text = {
                Text(
                    stringResource(R.string.main_forget_access_explanation),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val (host, port) = parseIpAndPort(ipAddress)
                        val receiver = "$host:$port"
                        airPlay2CredentialStore.remove(receiver)
                        airPlay2CredentialStore.removePassword(receiver)
                        hasSavedAirPlay2Pairing = false
                        hasSavedAirPlay2Password = false
                        airPlay2Password = ""
                        airPlay2PasswordDrafts = airPlay2PasswordDrafts - receiver
                        confirmForgetAirPlay2Pairing = false
                        appendLog("[AP2] Saved AirPlay 2 access removed from this phone")
                    },
                ) {
                    Text(stringResource(R.string.main_forget))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForgetAirPlay2Pairing = false }) {
                    Text(stringResource(R.string.main_cancel))
                }
            },
        )
    }

    if (codePairing != null || codeRejected) {
        AlertDialog(
            onDismissRequest = { if (!codePairingBusy) closeCodePairing() },
            title = { Text(if (codeRejected) stringResource(R.string.main_code_didn_t_match) else stringResource(R.string.main_enter_the_code)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (codeRejected) {
                            stringResource(R.string.main_new_code_retry, codePairingName)
                        } else {
                            stringResource(R.string.main_type_code, codePairingName)
                        },
                    )
                    if (!codeRejected) {
                        OutlinedTextField(
                            value = codeEntry,
                            onValueChange = { codeEntry = it.take(16) },
                            label = { Text(stringResource(R.string.main_code)) },
                            singleLine = true,
                            enabled = !codePairingBusy,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { if (codeEntry.isNotBlank()) finishCodePairing() },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                if (codeRejected) {
                    TextButton(onClick = { startCodePairing() }, enabled = !isConnecting) {
                        Text(stringResource(R.string.main_show_new_code))
                    }
                } else {
                    TextButton(
                        onClick = { finishCodePairing() },
                        enabled = codeEntry.isNotBlank() && !codePairingBusy,
                    ) { Text(if (codePairingBusy) stringResource(R.string.main_pairing) else stringResource(R.string.main_pair)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { closeCodePairing() }, enabled = !codePairingBusy) {
                    Text(stringResource(R.string.main_cancel))
                }
            },
        )
    }

    channelSheetAddress?.let { address ->
        SpeakerChannelSheet(
            speakerName = knownDevices.firstOrNull { preferredReceiverAddress(it) == address }?.name
                ?: prefsManager.getAirPlayCapabilities(address)?.name
                ?: address,
            mode = receiverChannels[address] ?: prefsManager.getReceiverChannel(address),
            streaming = isConnected,
            onSelect = { mode -> setChannel(address, mode) },
            onDismiss = { channelSheetAddress = null },
        )
    }

    receiverPendingRemoval?.let { removing ->
        val removingAddress = preferredReceiverAddress(removing)
        val removingActiveReceiver = removingAddress in selectedReceiverAddresses
        AlertDialog(
            onDismissRequest = { receiverPendingRemoval = null },
            title = { Text(stringResource(R.string.main_remove_name, removing.name)) },
            text = {
                Text(
                    when {
                        currentSsid.isUsableNetworkName() && isConnected && removingActiveReceiver ->
                            stringResource(R.string.main_remove_network_active, currentSsid)
                        currentSsid.isUsableNetworkName() ->
                            stringResource(R.string.main_remove_network, currentSsid)
                        isConnected && removingActiveReceiver ->
                            stringResource(R.string.main_remove_remembered_active)
                        else -> stringResource(R.string.main_remove_remembered)
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (removingActiveReceiver && (isConnected || isConnecting)) {
                            if (isConnected && selectedReceiverAddresses.size > 1) {
                                pendingReceiverAddresses = setOf(removingAddress)
                                removeReceiverFromStream(context, removingAddress)
                            } else {
                                stopService(context)
                                pendingReceiverAddresses = emptySet()
                                isConnected = false
                                isConnecting = false
                            }
                        }
                        prefsManager.removeAirPlayDeviceFromNetwork(removing, currentSsid)
                        val remainingKnown = prefsManager.getKnownAirPlayDevices(currentSsid)
                        knownDevices = remainingKnown
                        val remainingSelected = selectedReceiverAddresses.filterTo(mutableSetOf()) {
                            parseIpAndPort(it).first != removing.ip
                        }
                        val focusedAddress = selectedDevice?.let(::preferredReceiverAddress)
                        val next = remainingKnown.firstOrNull {
                            preferredReceiverAddress(it) == focusedAddress &&
                                focusedAddress in remainingSelected
                        } ?: remainingKnown.firstOrNull {
                            preferredReceiverAddress(it) in remainingSelected
                        } ?: remainingKnown.firstOrNull()
                        selectedDevice = next
                        selectedReceiverAddresses = if (remainingSelected.isNotEmpty()) {
                            remainingSelected
                        } else {
                            next?.let(::preferredReceiverAddress)?.let(::setOf).orEmpty()
                        }
                        receiverReachabilityByAddress = receiverReachabilityByAddress.filterKeys {
                            parseIpAndPort(it).first != removing.ip
                        }
                        if (next != null) {
                            receiverProtocol = next.preferredProtocol
                            updateIpAddress(preferredReceiverAddress(next))
                            isAddingDevice = false
                        } else {
                            receiverProtocol = AirPlayProtocol.AIRPLAY_1
                            updateIpAddress("")
                            isAddingDevice = true
                        }
                        receiverPendingRemoval = null
                    },
                ) {
                    Text(
                        if (isConnected && removingActiveReceiver) {
                            stringResource(R.string.main_disconnect_and_remove)
                        } else {
                            stringResource(R.string.main_remove)
                        },
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { receiverPendingRemoval = null }) {
                    Text(stringResource(R.string.main_cancel))
                }
            },
        )
    }

    // Auto-scroll to bottom
    LaunchedEffect(statusLogs.size) {
        listState.animateScrollToItem(statusLogs.size - 1)
    }

    LaunchedEffect(isScanning) {
        if (isScanning) {
            hasSearched = true
            discoveredSelection = emptySet()
            discovery.discoverDevices().collect {
                discoveredDevices = it
                receiverReachabilityByAddress = receiverReachabilityByAddress +
                    it.associate { device ->
                        preferredReceiverAddress(device) to ReceiverReachability.REACHABLE
                    }
            }
        }
    }

    LaunchedEffect(isScanning) {
        if (isScanning) {
            delay(15_000)
            isScanning = false
        }
    }

    // Older versions knew receivers globally. Attach only receivers that are
    // reachable on this Wi-Fi and still report the remembered stable identity.
    LaunchedEffect(currentSsid) {
        if (!currentSsid.isUsableNetworkName()) return@LaunchedEffect
        val scopedIps = prefsManager.getKnownAirPlayDevices(currentSsid)
            .map(AirPlayDevice::ip)
            .toSet()
        val candidates = prefsManager.getKnownAirPlayDevices()
            .filterNot { it.ip in scopedIps }
            .filterNot { prefsManager.isAirPlayDeviceRemovedFromNetwork(it, currentSsid) }
        if (candidates.isEmpty()) return@LaunchedEffect

        val reachable = coroutineScope {
            candidates.map { device ->
                async(Dispatchers.IO) {
                    val (host, port) = parseIpAndPort(preferredReceiverAddress(device))
                    val info = runCatching {
                        AirPlayReceiverProbe(host, port).getInfo()
                    }.getOrNull()
                    val identityMatches = info != null && (
                        device.receiverId == null || device.receiverId in info.receiverIds
                    )
                    device to info?.takeIf { identityMatches }
                }
            }.awaitAll()
        }
        var changed = false
        reachable.forEach { (device, info) ->
            if (info != null) {
                prefsManager.saveAirPlayCapabilities(
                    device.copy(
                        name = info.name ?: device.name,
                        receiverId = info.receiverId ?: device.receiverId,
                    ),
                    currentSsid,
                )
                changed = true
            }
        }
        if (changed) {
            knownDevices = prefsManager.getKnownAirPlayDevices(currentSsid)
        }
    }

    // MediaProjection Launcher
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            startService(
                context = context,
                resultCode = result.resultCode,
                data = result.data!!,
                rawIp = ipAddress,
                volume = volume,
                useAirPlay2 = receiverProtocol == AirPlayProtocol.AIRPLAY_2,
                useTransientAirPlay2 = receiverProtocol == AirPlayProtocol.AIRPLAY_2 &&
                    selectedDevice?.airPlay2RequiresPassword == false,
                airPlay2Password = airPlay2Password.takeIf { it.isNotEmpty() },
                receiverAddresses = selectedReceiverAddresses.toList(),
                receiverDelaysMs = receiverDelaysMs,
            )
            isConnected = true
            isConnecting = false
        } else {
            isConnecting = false
            Toast.makeText(context, resources.getString(R.string.main_mediaprojection_denied), Toast.LENGTH_SHORT).show()
        }
    }

    // Permissions Launcher
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = permissions[android.Manifest.permission.RECORD_AUDIO]
            ?: hasPermission(context, android.Manifest.permission.RECORD_AUDIO)
        if (audioGranted) {
            requestMediaProjection(context, launcher)
        } else {
            isConnecting = false
            Toast.makeText(
                context,
                resources.getString(R.string.main_playback_capture_permission_is_required_by_android),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val scanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            isScanning = true
        } else {
            Toast.makeText(context, resources.getString(R.string.main_nearby_devices_permission_required), Toast.LENGTH_SHORT).show()
        }
    }

    val notificationAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        nowPlayingAccessEnabled = isNowPlayingAccessEnabled(context)
        context.startService(
            Intent(context, AudioCaptureService::class.java).apply {
                action = AudioCaptureService.ACTION_REFRESH_NOW_PLAYING
            },
        )
    }

    val findReceivers: () -> Unit = {
        if (!isAddingDevice && knownDevices.isNotEmpty()) {
            addDeviceReturnState = AddDeviceReturnState(
                device = selectedDevice,
                receiverAddresses = selectedReceiverAddresses,
                protocol = receiverProtocol,
                ipAddress = ipAddress,
            )
            if (!isConnected) {
                selectedDevice = null
                selectedReceiverAddresses = emptySet()
                receiverProtocol = AirPlayProtocol.AIRPLAY_1
                ipAddress = ""
            }
            showManualEntry = false
            showReceiverOptions = false
            isAddingDevice = true
        } else if (isScanning) {
            isScanning = false
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                scanPermissionLauncher.launch(android.Manifest.permission.NEARBY_WIFI_DEVICES)
            } else {
                isScanning = true
            }
        }
    }

    val backgroundBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
        )
    )

    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    val streamingSpeakerNames = remember(selectedReceiverAddresses, knownDevices) {
        val names = knownDevices.associate { preferredReceiverAddress(it) to it.name }
        selectedReceiverAddresses.map { names[it] ?: it }.sorted()
    }
    // Sets one speaker's volume, or the group's when address is null.
    val sendSpeakerVolume: (String?, Int) -> Long = { address, percent ->
        val requestId = ++volumeRequestId
        val intent = Intent(context, AudioCaptureService::class.java).apply {
            action = "SET_VOLUME"
            putExtra("VOLUME", percent / 100f)
            putExtra(AudioCaptureService.EXTRA_VOLUME_REQUEST_ID, requestId)
            address?.let { putExtra(AudioCaptureService.EXTRA_VOLUME_RECEIVER, it) }
        }
        context.startService(intent)
        requestId
    }
    val stopStreaming = {
        stopService(context)
        pendingReceiverAddresses = emptySet()
        isConnected = false
        showPlayer = false
    }

    // Hoisted so closing the player returns to the same scroll position.
    val mainScrollState = rememberScrollState()

    if (showPlayer) {
        BackHandler { showPlayer = false }
        NowPlayingScreen(
            info = nowPlaying,
            speakerNames = streamingSpeakerNames,
            isDarkTheme = isDarkTheme,
            volumePercent = (volume * 100).roundToInt(),
            onVolumeChange = { percent ->
                volume = percent / 100f
                sendSpeakerVolume(null, percent)
            },
            onCommand = NowPlayingRepository::send,
            onStop = stopStreaming,
            onClose = { showPlayer = false },
            speakerVolumes = {
                SpeakerVolumeCard(
                    groupPercent = (volume * 100).roundToInt(),
                    levels = receiverVolumes,
                    revision = volumeRevision,
                    acknowledgement = volumeAcknowledgement,
                    names = receiverVolumes.keys.associateWith { address ->
                        prefsManager.getAirPlayCapabilities(address)?.name ?: address
                    },
                    onChange = sendSpeakerVolume,
                    startExpanded = true,
                )
            },
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        if (showSettings) {
            SettingsScreen(
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                showDebugInformation = showDebugInformation,
                onShowDebugInformationChanged = { enabled ->
                    showDebugInformation = enabled
                    prefsManager.saveDebugInformationEnabled(enabled)
                },
                nowPlayingInformationEnabled = nowPlayingInformationEnabled,
                mutePhoneMediaEnabled = mutePhoneMediaEnabled,
                phoneMediaMuted = phoneMediaMuted,
                onMutePhoneMediaChanged = { enabled ->
                    mutePhoneMediaEnabled = enabled
                    prefsManager.savePhoneMediaMuteEnabled(enabled)
                    context.startService(Intent(context, AudioCaptureService::class.java).apply {
                        action = AudioCaptureService.ACTION_REFRESH_PHONE_MUTE
                    })
                },
                nowPlayingAccessEnabled = nowPlayingAccessEnabled,
                onNowPlayingInformationChanged = { enabled ->
                    nowPlayingInformationEnabled = enabled
                    prefsManager.saveNowPlayingInformationEnabled(enabled)
                    context.startService(
                        Intent(context, AudioCaptureService::class.java).apply {
                            action = AudioCaptureService.ACTION_REFRESH_NOW_PLAYING
                        },
                    )
                    if (enabled && !nowPlayingAccessEnabled) {
                        notificationAccessLauncher.launch(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                        )
                    }
                },
                onManageNowPlayingAccess = {
                    notificationAccessLauncher.launch(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                    )
                },
                isStreaming = isConnected,
                onBack = { showSettings = false },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(mainScrollState),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            HeaderCard(
                title = stringResource(R.string.app_name),
                subtitle = stringResource(R.string.main_your_audio_any_room),
                isConnected = isConnected,
                currentSsid = currentSsid,
                onOpenSettings = { showSettings = true },
            )

            if (isConnected) {
                NowPlayingBar(
                    info = nowPlaying,
                    speakerNames = streamingSpeakerNames,
                    onOpen = { showPlayer = true },
                    onCommand = NowPlayingRepository::send,
                )
            }

            SectionCard(title = if (isAddingDevice || knownDevices.isEmpty()) stringResource(R.string.main_find_a_speaker) else stringResource(R.string.main_choose_speakers)) {
                if (knownDevices.isNotEmpty() && !isAddingDevice) {
                    Text(
                        text = stringResource(R.string.main_select_one_or_more_to_play_together),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    // Show every known speaker. A fixed-height inner list hid
                    // speakers past the third with no sign that it scrolled.
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        knownDevices.forEach { device ->
                            androidx.compose.runtime.key(preferredReceiverAddress(device)) {
                                val deviceAddress = preferredReceiverAddress(device)
                                DeviceRow(
                                    device = device,
                                    selected = deviceAddress in selectedReceiverAddresses &&
                                        (!isAddingDevice || isConnected),
                                    status = if (deviceAddress in pendingReceiverAddresses) {
                                        ReceiverReachability.CHECKING
                                    } else {
                                        receiverReachabilityByAddress[deviceAddress]
                                    },
                                    channel = receiverChannels[deviceAddress] ?: ChannelMode.STEREO,
                                    onChannel = { channelSheetAddress = deviceAddress },
                                    // Only offer connection options when there's a protocol
                                    // to choose; the picker is hidden for single-protocol
                                    // speakers and during group playback.
                                    onConfigure = if (
                                        device.airPlay1Port == null || device.airPlay2Port == null ||
                                        selectedReceiverAddresses.size > 1
                                    ) null else ({
                                        showReceiverOptions = true
                                        selectedDevice = device
                                        receiverProtocol = device.preferredProtocol
                                        isAddingDevice = false
                                        addDeviceReturnState = null
                                        isScanning = false
                                        updateIpAddress(deviceAddress)
                                    }),
                                    onRemove = { receiverPendingRemoval = device },
                                ) {
                                    val protocol = device.preferredProtocol
                                    val port = requireNotNull(device.portFor(protocol))
                                    val alreadySelected = deviceAddress in selectedReceiverAddresses
                                    if (alreadySelected && selectedReceiverAddresses.size > 1) {
                                        if (isConnected) {
                                            if (pendingReceiverAddresses.isEmpty()) {
                                                pendingReceiverAddresses = setOf(deviceAddress)
                                                removeReceiverFromStream(context, deviceAddress)
                                            }
                                        } else {
                                            val remaining = selectedReceiverAddresses - deviceAddress
                                            selectedReceiverAddresses = remaining
                                            val next = knownDevices.firstOrNull {
                                                preferredReceiverAddress(it) in remaining
                                            }
                                            if (next != null) {
                                                selectedDevice = next
                                                receiverProtocol = next.preferredProtocol
                                                updateIpAddress(preferredReceiverAddress(next))
                                            }
                                        }
                                    } else if (!alreadySelected) {
                                        selectedDevice = device
                                        receiverProtocol = protocol
                                        isAddingDevice = false
                                        addDeviceReturnState = null
                                        isScanning = false
                                        updateIpAddress("${device.ip}:$port")
                                        if (isConnected) {
                                            val passwordDraft = airPlay2PasswordDrafts[deviceAddress]
                                            val missingAccess = protocol == AirPlayProtocol.AIRPLAY_2 &&
                                                device.airPlay2RequiresPassword != false &&
                                                !airPlay2CredentialStore.contains(deviceAddress) &&
                                                !airPlay2CredentialStore.containsPassword(deviceAddress) &&
                                                passwordDraft.isNullOrEmpty()
                                            when {
                                                missingAccess -> errorMessage =
                                                    resources.getString(R.string.main_connect_alone_live, device.name)
                                                pendingReceiverAddresses.isEmpty() -> {
                                                    pendingReceiverAddresses = setOf(deviceAddress)
                                                    addReceiverToStream(
                                                        context,
                                                        deviceAddress,
                                                        passwordDraft,
                                                    )
                                                }
                                            }
                                        } else {
                                            selectedReceiverAddresses =
                                                selectedReceiverAddresses + deviceAddress
                                        }
                                    } else if (!isConnected) {
                                        selectedReceiverAddresses = emptySet()
                                        selectedDevice = null
                                        showReceiverOptions = false
                                        updateIpAddress("")
                                    }
                                }
                            }
                            }
                    }
                    val activeChannels = receiverVolumes.keys.associateWith { address ->
                        receiverChannels[address] ?: prefsManager.getReceiverChannel(address)
                    }
                    val channelNotice = if (isConnected) missingChannelNotice(context, activeChannels.values) else null
                    if (channelNotice != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        MissingChannelWarning(
                            notice = channelNotice,
                            onFix = {
                                channelSheetAddress = speakerToFixChannel(
                                    activeChannels,
                                    activeChannels.keys.associateWith { address ->
                                        prefsManager.getAirPlayCapabilities(address)?.name.orEmpty()
                                    },
                                )
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (isAddingDevice || knownDevices.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.main_connect_over_wi_fi), style = MaterialTheme.typography.titleSmall)
                        if (addDeviceReturnState != null) {
                            TextButton(
                                onClick = {
                                    val previous = addDeviceReturnState
                                    isScanning = false
                                    discoveredDevices = emptyList()
                                    isAddingDevice = false
                                    addDeviceReturnState = null
                                    if (previous != null) {
                                        selectedDevice = previous.device
                                        selectedReceiverAddresses = previous.receiverAddresses
                                        receiverProtocol = previous.protocol
                                        updateIpAddress(previous.ipAddress)
                                    }
                                    focusManager.clearFocus()
                                },
                            ) {
                                Text(stringResource(R.string.main_cancel))
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.main_wifi_network_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = findReceivers,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(if (isScanning) stringResource(R.string.main_stop_search) else stringResource(R.string.main_find_speakers))
                    }
                    if (isScanning) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(stringResource(R.string.main_looking_for_airplay_speakers), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            stringResource(R.string.main_discovery_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (
                        (isAddingDevice || knownDevices.isEmpty()) &&
                        discoveredDevices.isNotEmpty()
                    ) {
                        // Speakers already in the list aren't offered again.
                        val newDevices = discoveredDevices.filter { found ->
                            knownDevices.none { it.ip == found.ip }
                        }
                        val hiddenCount = discoveredDevices.size - newDevices.size
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.main_nearby_speakers),
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (newDevices.isEmpty()) {
                            Text(
                                stringResource(R.string.main_all_nearby_speakers_are_already_in_your_list),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                if (hiddenCount == 0) {
                                    stringResource(R.string.main_select_the_speakers_to_add)
                                } else {
                                    pluralStringResource(R.plurals.main_add_hidden, hiddenCount, hiddenCount)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            newDevices.forEach { device ->
                                val address = preferredReceiverAddress(device)
                                DeviceRow(
                                    device = device,
                                    selected = address in discoveredSelection,
                                    status = ReceiverReachability.REACHABLE,
                                ) {
                                    discoveredSelection = if (address in discoveredSelection) {
                                        discoveredSelection - address
                                    } else {
                                        discoveredSelection + address
                                    }
                                }
                            }
                        }
                        val chosen = newDevices.filter { preferredReceiverAddress(it) in discoveredSelection }
                        if (newDevices.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { addDiscoveredSpeakers(chosen) },
                                enabled = chosen.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            ) {
                                Text(
                                    when (chosen.size) {
                                        0 -> stringResource(R.string.main_select_speakers_to_add)
                                        else -> pluralStringResource(R.plurals.main_add_count, chosen.size, chosen.size)
                                    },
                                )
                            }
                        }
                    }

                    if (hasSearched && !isScanning && discoveredDevices.isEmpty()) {
                        Text(stringResource(R.string.main_no_speakers_found), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.main_no_speaker_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { showManualEntry = !showManualEntry }) {
                        Text(if (showManualEntry) stringResource(R.string.main_hide_manual_setup) else stringResource(R.string.main_enter_address_manually))
                    }
                    if (showManualEntry) {
                        OutlinedTextField(
                            value = ipAddress,
                            onValueChange = {
                                val remembered = normalizedReceiverAddress(it)
                                    .takeIf(String::isNotEmpty)
                                    ?.let(prefsManager::getAirPlayCapabilities)
                                selectedDevice = remembered
                                if (remembered != null) {
                                    receiverProtocol = remembered.preferredProtocol
                                    selectedReceiverAddresses =
                                        setOf(preferredReceiverAddress(remembered))
                                    isAddingDevice = false
                                    addDeviceReturnState = null
                                } else {
                                    selectedReceiverAddresses = emptySet()
                                }
                                updateIpAddress(it)
                            },
                            label = { Text(stringResource(R.string.main_ip_address_and_port)) },
                            placeholder = { Text(stringResource(R.string.main_address_example)) },
                            supportingText = { Text(stringResource(R.string.main_find_the_address_in_your_speaker_s_network_settings)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() }
                            ),
                            enabled = !isConnected
                        )
                    }
                }

                if (receiverReachability != ReceiverReachability.NONE) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val reachabilityColor = when (receiverReachability) {
                        ReceiverReachability.VERIFIED,
                        ReceiverReachability.REACHABLE -> RECEIVER_AVAILABLE_COLOR
                        ReceiverReachability.DIFFERENT_RECEIVER,
                        ReceiverReachability.UNREACHABLE -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val reachabilityText = when (receiverReachability) {
                        ReceiverReachability.CHECKING -> stringResource(R.string.main_checking_connection)
                        ReceiverReachability.VERIFIED -> stringResource(R.string.main_ready_to_stream)
                        ReceiverReachability.REACHABLE -> stringResource(R.string.main_ready_to_stream)
                        ReceiverReachability.DIFFERENT_RECEIVER -> if (
                            activeReceiverAddresses.size > 1
                        ) {
                            stringResource(R.string.main_a_selected_address_belongs_to_a_different_receiver)
                        } else {
                            stringResource(R.string.main_different_receiver_found_at_this_address)
                        }
                        ReceiverReachability.UNREACHABLE -> if (
                            activeReceiverAddresses.size > 1
                        ) {
                            stringResource(R.string.main_a_selected_airplay_receiver_is_unavailable)
                        } else {
                            stringResource(R.string.main_speaker_unavailable_check_its_wi_fi)
                        }
                        ReceiverReachability.NONE -> ""
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (receiverReachability == ReceiverReachability.CHECKING) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Box(modifier = Modifier.size(8.dp).background(reachabilityColor, MaterialTheme.shapes.small))
                        }
                        Text(
                            text = reachabilityText,
                            style = MaterialTheme.typography.bodySmall,
                            color = reachabilityColor,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (selectedDevice != null) {
                    Text(
                        text = if (selectedReceiverAddresses.size > 1) {
                            pluralStringResource(R.plurals.main_play_count, selectedReceiverAddresses.size, selectedReceiverAddresses.size)
                        } else {
                            stringResource(R.string.main_play_name, selectedDevice?.name.orEmpty())
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (showReceiverOptions) {
                        Text(stringResource(R.string.main_receiver_address_protocol, selectedDevice?.ip.orEmpty(), selectedDevice?.protocolLabel.orEmpty()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { showReceiverOptions = false }) { Text(stringResource(R.string.main_hide_connection_options)) }
                    }
                    val selectableDevice = selectedDevice
                    if (
                        showReceiverOptions && selectableDevice?.airPlay1Port != null &&
                        selectableDevice.airPlay2Port != null &&
                        selectedReceiverAddresses.size <= 1
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.main_streaming_protocol),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                AirPlayProtocol.AIRPLAY_1 to stringResource(R.string.main_airplay_1),
                                AirPlayProtocol.AIRPLAY_2 to stringResource(R.string.main_airplay_2),
                            ).forEach { (protocol, label) ->
                                val chooseProtocol = {
                                    val oldAddress = preferredReceiverAddress(selectableDevice)
                                    val updated = selectableDevice.copy(
                                        protocolPreference = protocol,
                                    )
                                    val newAddress = preferredReceiverAddress(updated)
                                    prefsManager.saveAirPlayCapabilities(updated, currentSsid)
                                    knownDevices = prefsManager.getKnownAirPlayDevices(currentSsid)
                                    selectedDevice = updated
                                    receiverProtocol = protocol
                                    selectedReceiverAddresses = if (
                                        oldAddress in selectedReceiverAddresses
                                    ) {
                                        selectedReceiverAddresses - oldAddress + newAddress
                                    } else {
                                        setOf(newAddress)
                                    }
                                    updateIpAddress(newAddress)
                                }
                                if (receiverProtocol == protocol) {
                                    Button(
                                        onClick = {},
                                        modifier = Modifier.weight(1f),
                                        enabled = !isConnected && !isConnecting,
                                    ) { Text(label) }
                                } else {
                                    OutlinedButton(
                                        onClick = chooseProtocol,
                                        modifier = Modifier.weight(1f),
                                        enabled = !isConnected && !isConnecting,
                                    ) { Text(label) }
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.main_protocol_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (showManualEntry && (isAddingDevice || knownDevices.isEmpty())) {
                    Text(stringResource(R.string.main_connection_type), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val airPlay1Selected = receiverProtocol == AirPlayProtocol.AIRPLAY_1
                        if (airPlay1Selected) {
                            Button(
                                onClick = {},
                                modifier = Modifier.weight(1f),
                                enabled = !isConnected && !isConnecting,
                            ) { Text(stringResource(R.string.main_airplay_1)) }
                        } else {
                            OutlinedButton(
                                onClick = { receiverProtocol = AirPlayProtocol.AIRPLAY_1 },
                                modifier = Modifier.weight(1f),
                                enabled = !isConnected && !isConnecting,
                            ) { Text(stringResource(R.string.main_airplay_1)) }
                        }

                        if (!airPlay1Selected) {
                            Button(
                                onClick = {},
                                modifier = Modifier.weight(1f),
                                enabled = !isConnected && !isConnecting,
                            ) { Text(stringResource(R.string.main_airplay_2)) }
                        } else {
                            OutlinedButton(
                                onClick = { receiverProtocol = AirPlayProtocol.AIRPLAY_2 },
                                modifier = Modifier.weight(1f),
                                enabled = !isConnected && !isConnecting,
                            ) { Text(stringResource(R.string.main_airplay_2)) }
                        }
                    }
                }

                if (receiverProtocol == AirPlayProtocol.AIRPLAY_2 && !isConnected && (selectedDevice != null || showManualEntry)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val needsPassword = selectedDevice?.airPlay2RequiresPassword != false
                    if (hasSavedAirPlay2Password) {
                        Text(
                            text = stringResource(R.string.main_airplay_password_saved_securely),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (hasSavedAirPlay2Pairing) {
                        Text(
                            text = stringResource(R.string.main_airplay_pairing_saved_securely),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (needsPassword) {
                        OutlinedTextField(
                            value = airPlay2Password,
                            onValueChange = { password ->
                                airPlay2Password = password
                                val receiver = normalizedReceiverAddress(ipAddress)
                                if (receiver.isNotEmpty()) {
                                    airPlay2PasswordDrafts =
                                        airPlay2PasswordDrafts + (receiver to password)
                                }
                            },
                            label = { Text(stringResource(R.string.main_airplay_password_or_setup_code)) },
                            supportingText = {
                                Text(
                                    stringResource(R.string.main_password_optional),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() },
                            ),
                            enabled = !isConnecting,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.main_this_receiver_does_not_require_an_airplay_password),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!hasSavedAirPlay2Pairing && !hasSavedAirPlay2Password) {
                        Text(
                            text = stringResource(R.string.main_lampan_saves_access_securely_after_you_connect),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Offered even with a saved password: a TV switched from password
                    // to code mode would otherwise need its password forgotten first.
                    if (needsPassword && !hasSavedAirPlay2Pairing) {
                        OutlinedButton(
                            onClick = {
                                if (parseIpAndPort(ipAddress).first.isEmpty()) {
                                    errorMessage = resources.getString(R.string.main_enter_a_receiver_ip_address_first)
                                } else {
                                    startCodePairing()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isConnecting,
                        ) {
                            Text(stringResource(R.string.main_show_code_on_speaker_or_tv))
                        }
                    }
                    if (
                        needsPassword &&
                        (hasSavedAirPlay2Pairing || hasSavedAirPlay2Password)
                    ) {
                        TextButton(
                            onClick = { confirmForgetAirPlay2Pairing = true },
                            enabled = !isConnecting,
                        ) {
                            Text(stringResource(R.string.main_forget_saved_airplay_2_access_action))
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if ((!isAddingDevice || showManualEntry) && !isConnected) Button(
                        onClick = {
                            val (host, _) = parseIpAndPort(ipAddress)
                            val missingGroupAccess = if (selectedReceiverAddresses.size > 1) {
                                knownDevices.firstOrNull { device ->
                                    val address = preferredReceiverAddress(device)
                                    address in selectedReceiverAddresses &&
                                        device.preferredProtocol == AirPlayProtocol.AIRPLAY_2 &&
                                        device.airPlay2RequiresPassword != false &&
                                        !airPlay2CredentialStore.contains(address) &&
                                        !airPlay2CredentialStore.containsPassword(address) &&
                                        !(address == normalizedReceiverAddress(ipAddress) &&
                                            airPlay2Password.isNotEmpty())
                                }
                            } else {
                                null
                            }
                            when {
                                host.isEmpty() -> {
                                    errorMessage = resources.getString(R.string.main_enter_a_receiver_ip_address_first)
                                }
                                receiverReachability == ReceiverReachability.DIFFERENT_RECEIVER -> {
                                    errorMessage =
                                        resources.getString(R.string.main_receiver_address_conflict)
                                }
                                missingGroupAccess != null -> {
                                    errorMessage =
                                        resources.getString(R.string.main_connect_alone_group, missingGroupAccess.name)
                                }
                                else -> {
                                    errorMessage = null
                                    isConnecting = true
                                    val perms = mutableListOf<String>()
                                    if (!hasPermission(
                                            context,
                                            android.Manifest.permission.RECORD_AUDIO,
                                        )
                                    ) {
                                        perms.add(android.Manifest.permission.RECORD_AUDIO)
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !hasPermission(
                                            context,
                                            android.Manifest.permission.POST_NOTIFICATIONS,
                                        )
                                    ) {
                                        perms.add(android.Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    if (perms.isEmpty()) {
                                        requestMediaProjection(context, launcher)
                                    } else {
                                        permissionsLauncher.launch(perms.toTypedArray())
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        enabled = !isConnected && !isConnecting && ipAddress.isNotBlank(),
                    ) {
                        Text(
                            when {
                                isConnecting -> stringResource(R.string.main_connecting)
                                receiverReachability == ReceiverReachability.UNREACHABLE -> stringResource(R.string.main_retry_connection)
                                selectedReceiverAddresses.size > 1 ->
                                    pluralStringResource(R.plurals.main_stream_count, selectedReceiverAddresses.size, selectedReceiverAddresses.size)
                                else -> stringResource(R.string.main_start_streaming)
                            },
                        )
                    }
                }

                if (!isAddingDevice && knownDevices.isNotEmpty()) {
                    TextButton(onClick = findReceivers, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.main_add_speaker))
                    }
                }

                if (isConnected) {
                    Spacer(modifier = Modifier.height(12.dp))
                    // Same outlined error style as Stop in the player.
                    OutlinedButton(
                        onClick = stopStreaming,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(stringResource(R.string.main_stop_streaming))
                    }
                }

                if (showPairTip) {
                    val roles = requireNotNull(pairRoles)
                    Spacer(modifier = Modifier.height(8.dp))
                    StereoPairTip(
                        onUsePair = {
                            roles.forEach { (address, mode) -> setChannel(address, mode) }
                            pairConfirmation = roles
                        },
                        onNotNow = { pairTipHidden = pairTipHidden + setOf(roles.keys) },
                    )
                }
                pairConfirmation?.takeIf { showPairConfirmation }?.let { applied ->
                    val names = knownDevices.associate { preferredReceiverAddress(it) to it.name }
                    fun nameFor(mode: ChannelMode) =
                        applied.entries.firstOrNull { it.value == mode }?.key?.let(names::get).orEmpty()
                    Spacer(modifier = Modifier.height(8.dp))
                    StereoPairConfirmation(
                        leftName = nameFor(ChannelMode.LEFT),
                        rightName = nameFor(ChannelMode.RIGHT),
                        streaming = isConnected,
                        onUndo = {
                            applied.keys.forEach { address -> setChannel(address, ChannelMode.STEREO) }
                            pairConfirmation = null
                            // Undo shouldn't immediately re-offer the same pair.
                            pairTipHidden = pairTipHidden + setOf(applied.keys)
                        },
                        onPlayTest = { playChannelTestTone() },
                        onDone = { pairConfirmation = null },
                    )
                }
            }

            if (knownDevices.isEmpty() && !showManualEntry && !isScanning) {
                Column(modifier = Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.main_your_music_out_loud), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.main_onboarding_connect),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(stringResource(R.string.main_onboarding_audio_sharing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (
                BuildConfig.NOW_PLAYING_ENABLED && isConnected && nowPlayingInformationEnabled &&
                !nowPlayingAccessEnabled && !nowPlayingTipDismissed &&
                !showPairTip && !showPairConfirmation
            ) {
                InlineTip(
                    title = stringResource(R.string.main_show_song_info_on_your_speakers),
                    body = stringResource(R.string.main_now_playing_tip),
                    actions = listOf(
                        TipAction(stringResource(R.string.main_no_thanks)) {
                            prefsManager.dismissNowPlayingTip()
                            nowPlayingTipDismissed = true
                        },
                        TipAction(stringResource(R.string.main_allow)) {
                            notificationAccessLauncher.launch(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                            )
                        },
                    ),
                )
            }

            if (isConnected && receiverVolumes.isNotEmpty()) {
                SpeakerVolumeCard(
                    groupPercent = (volume * 100).roundToInt(),
                    levels = receiverVolumes,
                    revision = volumeRevision,
                    acknowledgement = volumeAcknowledgement,
                    names = receiverVolumes.keys.associateWith { address ->
                        prefsManager.getAirPlayCapabilities(address)?.name ?: address
                    },
                    onChange = sendSpeakerVolume,
                )
            }

            if (groupTimingReceivers.size > 1 && groupSyncProfile != null) {
                val profile = requireNotNull(groupSyncProfile)
                if (showCalibration && isConnected) {
                    CalibrationDialog(
                        receivers = groupTimingReceivers,
                        onSaved = { updated ->
                            groupSyncProfile = updated
                            prefsManager.saveGroupSyncProfile(groupTimingKeys, updated)
                        },
                        onDismiss = { showCalibration = false },
                    )
                }
                SpeakerTimingCard(
                    receivers = groupTimingReceivers,
                    profile = profile,
                    isConnected = isConnected,
                    onCalibrate = { showCalibration = true },
                    onSelectReference = { receiverKey ->
                        val updated = profile.selectReference(groupTimingKeys, receiverKey)
                        groupSyncProfile = updated
                        prefsManager.saveGroupSyncProfile(groupTimingKeys, updated)
                        if (isConnected) {
                            setGroupReceiverDelays(
                                context = context,
                                delaysMs = groupTimingReceivers.associate { receiver ->
                                    receiver.address to (updated.delaysMs[receiver.key] ?: 0)
                                },
                            )
                        }
                    },
                    onDelayChange = { receiverKey, delayMs ->
                        groupSyncProfile = profile.withDelay(
                            receiverKeys = groupTimingKeys,
                            receiverKey = receiverKey,
                            delayMs = delayMs,
                        )
                    },
                    onDelayChangeFinished = { receiverKey, delayMs ->
                        val updated = (groupSyncProfile ?: profile).withDelay(
                            receiverKeys = groupTimingKeys,
                            receiverKey = receiverKey,
                            delayMs = delayMs,
                        )
                        groupSyncProfile = updated
                        prefsManager.saveGroupSyncProfile(groupTimingKeys, updated)
                        if (isConnected) {
                            groupTimingReceivers.firstOrNull { it.key == receiverKey }
                                ?.let { receiver ->
                                    setReceiverDelay(
                                        context = context,
                                        receiver = receiver.address,
                                        delayMs = updated.delaysMs[receiver.key] ?: 0,
                                    )
                                }
                        }
                    },
                )
            }

            if (showDebugInformation) SectionCard(title = stringResource(R.string.main_logs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.main_session_output),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Lampan Logs", statusLogs.joinToString("\n"))
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, resources.getString(R.string.main_logs_copied_to_clipboard), Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text(stringResource(R.string.main_copy))
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))

                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        items(statusLogs) { log ->
                            Text(
                                text = log,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace
                                )
                            )
                        }
                    }
                }
            }

            }
        }
    }
}

@Composable
private fun SettingsScreen(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    showDebugInformation: Boolean,
    onShowDebugInformationChanged: (Boolean) -> Unit,
    nowPlayingInformationEnabled: Boolean,
    mutePhoneMediaEnabled: Boolean,
    phoneMediaMuted: Boolean,
    onMutePhoneMediaChanged: (Boolean) -> Unit,
    nowPlayingAccessEnabled: Boolean,
    onNowPlayingInformationChanged: (Boolean) -> Unit,
    onManageNowPlayingAccess: () -> Unit,
    isStreaming: Boolean,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.main_back),
                    )
                }
                Column(modifier = Modifier.padding(start = 4.dp)) {
                    Text(stringResource(R.string.main_settings), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        stringResource(R.string.main_configure_lampan),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (BuildConfig.NOW_PLAYING_ENABLED) {
            SectionCard(title = stringResource(R.string.main_now_playing)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.main_send_now_playing_information),
                    description = stringResource(R.string.main_share_media_details),
                    checked = nowPlayingInformationEnabled,
                    onCheckedChange = onNowPlayingInformationChanged,
                )
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (nowPlayingAccessEnabled) {
                        stringResource(R.string.main_android_notification_access_is_granted)
                    } else {
                        stringResource(R.string.main_notification_access_needed)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (nowPlayingAccessEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onManageNowPlayingAccess,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.main_manage_notification_access))
                }
            }
        }

        SectionCard(title = stringResource(R.string.main_streaming)) {
            SettingsSwitchRow(
                title = stringResource(R.string.main_mute_phone_while_streaming),
                description = stringResource(R.string.main_restore_media_sound_when_streaming_stops),
                checked = mutePhoneMediaEnabled,
                onCheckedChange = onMutePhoneMediaChanged,
            )
        }

        SectionCard(title = stringResource(R.string.language_title)) { LanguageSettings() }

        SectionCard(title = stringResource(R.string.main_appearance)) {
            SettingsSwitchRow(
                title = stringResource(R.string.main_dark_theme),
                description = stringResource(R.string.main_use_lampan_s_dark_colour_scheme),
                checked = isDarkTheme,
                onCheckedChange = { enabled ->
                    if (enabled != isDarkTheme) onToggleTheme()
                },
            )
        }

        SectionCard(title = stringResource(R.string.main_diagnostics)) {
            SettingsSwitchRow(
                title = stringResource(R.string.main_show_debug_information),
                description = stringResource(R.string.main_display_protocol_and_session_logs_on_the_streaming_screen),
                checked = showDebugInformation,
                onCheckedChange = onShowDebugInformationChanged,
            )
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.main_local_output_test),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    ToneGenerator(AudioManager.STREAM_MUSIC, 60).startTone(
                        ToneGenerator.TONE_CDMA_PIP,
                        350,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !phoneMediaMuted,
            ) {
                Text(if (phoneMediaMuted) stringResource(R.string.main_phone_media_is_muted) else stringResource(R.string.main_play_local_test_sound))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.main_channel_test_explanation),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = { playChannelTestTone() },
                modifier = Modifier.fillMaxWidth(),
                enabled = isStreaming,
            ) {
                Text(if (isStreaming) stringResource(R.string.main_play_left_right_test) else stringResource(R.string.main_start_streaming_to_test_channels))
            }
        }

        SectionCard(title = stringResource(R.string.main_about)) {
            AboutRow(stringResource(R.string.main_version), stringResource(R.string.main_version_value, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
            AboutRow(
                stringResource(R.string.main_variant),
                if (BuildConfig.NOW_PLAYING_ENABLED) stringResource(R.string.main_now_playing_action) else stringResource(R.string.main_standard),
            )
            AboutRow(stringResource(R.string.main_build_type), BuildConfig.BUILD_TYPE)
            AboutRow(
                stringResource(R.string.main_source_revision),
                formattedBuildTime(BuildConfig.SOURCE_REVISION_TIME_UTC),
            )
            AboutRow(stringResource(R.string.main_package), BuildConfig.APPLICATION_ID)
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(
            value = checked, role = Role.Switch, onValueChange = onCheckedChange,
        ).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

private fun formattedBuildTime(value: String): String = runCatching {
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z")
        .format(Instant.parse(value).atZone(ZoneId.systemDefault()))
}.getOrDefault(value)

@Composable
private fun HeaderCard(
    title: String,
    subtitle: String,
    isConnected: Boolean,
    currentSsid: String,
    onOpenSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineLarge)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.main_open_settings))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusPill(isConnected)
            if (currentSsid.isNotEmpty() && currentSsid != "<unknown ssid>") {
                Text(currentSsid, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatusPill(isConnected: Boolean) {
    val color = if (isConnected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = if (isConnected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = color,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = if (isConnected) stringResource(R.string.main_streaming) else stringResource(R.string.main_not_streaming),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = textColor
        )
    }
}

@Composable
private fun SectionCard(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = {
                if (title != null) {
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                }
                content()
            }
        )
    }
}

@Composable
private fun SpeakerTimingCard(
    receivers: List<GroupTimingReceiver>,
    profile: GroupSyncProfile,
    isConnected: Boolean,
    onCalibrate: () -> Unit,
    onSelectReference: (String) -> Unit,
    onDelayChange: (String, Int) -> Unit,
    onDelayChangeFinished: (String, Int) -> Unit,
) {
    val referenceName = receivers.firstOrNull { it.key == profile.referenceKey }?.name
        ?: receivers.first().name
    SectionCard(title = stringResource(R.string.main_speaker_timing)) {
        OutlinedButton(onClick = onCalibrate, enabled = isConnected) {
            Text(stringResource(R.string.main_calibrate_with_phone_microphone))
        }
        Text(
            text = if (isConnected) {
                stringResource(R.string.main_timing_help_active)
            } else {
                stringResource(R.string.main_timing_help_inactive)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))

        receivers.forEachIndexed { index, receiver ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
            }
            val isReference = receiver.key == profile.referenceKey
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(receiver.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (isReference) {
                            stringResource(R.string.main_reference_receiver)
                        } else {
                            stringResource(R.string.main_delay_relative, referenceName)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isReference) {
                    Text(
                        stringResource(R.string.main_reference),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    TextButton(onClick = { onSelectReference(receiver.key) }) {
                        Text(stringResource(R.string.main_set_reference))
                    }
                }
            }

            if (!isReference) {
                val delayMs = profile.delaysMs[receiver.key] ?: 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Slider(
                        value = delayMs.toFloat(),
                        onValueChange = { value ->
                            val stepped = (
                                value / RECEIVER_DELAY_STEP_MS
                            ).roundToInt() * RECEIVER_DELAY_STEP_MS
                            onDelayChange(receiver.key, stepped)
                        },
                        onValueChangeFinished = {
                            onDelayChangeFinished(receiver.key, delayMs)
                        },
                        modifier = Modifier.weight(1f),
                        valueRange = 0f..MAX_RECEIVER_DELAY_MS.toFloat(),
                        steps = MAX_RECEIVER_DELAY_MS / RECEIVER_DELAY_STEP_MS - 1,
                    )
                    Text(
                        stringResource(R.string.main_delay_ms, delayMs),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            onDelayChange(
                                receiver.key,
                                delayMs - RECEIVER_DELAY_STEP_MS,
                            )
                            onDelayChangeFinished(
                                receiver.key,
                                delayMs - RECEIVER_DELAY_STEP_MS,
                            )
                        },
                        enabled = delayMs > 0,
                    ) {
                        Text(stringResource(R.string.main_minus_5_ms))
                    }
                    TextButton(
                        onClick = {
                            onDelayChange(receiver.key, 0)
                            onDelayChangeFinished(receiver.key, 0)
                        },
                        enabled = delayMs != 0,
                    ) {
                        Text(stringResource(R.string.main_reset))
                    }
                    TextButton(
                        onClick = {
                            onDelayChange(
                                receiver.key,
                                delayMs + RECEIVER_DELAY_STEP_MS,
                            )
                            onDelayChangeFinished(
                                receiver.key,
                                delayMs + RECEIVER_DELAY_STEP_MS,
                            )
                        },
                        enabled = delayMs < MAX_RECEIVER_DELAY_MS,
                    ) {
                        Text(stringResource(R.string.main_plus_5_ms))
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(
    device: AirPlayDevice,
    selected: Boolean = false,
    status: ReceiverReachability? = null,
    channel: ChannelMode = ChannelMode.STEREO,
    onChannel: (() -> Unit)? = null,
    onConfigure: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    var showDeviceMenu by remember { mutableStateOf(false) }
    val hasMenu = onChannel != null || onConfigure != null || onRemove != null
    val context = LocalContext.current
    val selection = if (selected) stringResource(R.string.main_selected) else stringResource(R.string.main_not_selected)
    val selectionDescription = if (channel != ChannelMode.STEREO) {
        stringResource(R.string.main_selected_channel, selection, channel.spokenLabel(context))
    } else selection
    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    this.selected = selected
                    stateDescription = selectionDescription
                }
                .combinedClickable(
                    role = Role.Checkbox,
                    onClick = onClick,
                    onLongClick = if (hasMenu) {
                        { showDeviceMenu = true }
                    } else {
                        null
                    },
                ),
            shape = MaterialTheme.shapes.medium,
            color = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = selected, onCheckedChange = null)
                Spacer(modifier = Modifier.size(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = device.name, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = deviceStatusText(
                            context = context,
                            baseStatus = when (status) {
                                ReceiverReachability.CHECKING -> device.protocolLabel
                                ReceiverReachability.UNREACHABLE -> stringResource(R.string.main_unavailable)
                                ReceiverReachability.DIFFERENT_RECEIVER -> stringResource(R.string.main_address_changed)
                                ReceiverReachability.VERIFIED, ReceiverReachability.REACHABLE -> stringResource(R.string.main_available)
                                else -> device.protocolLabel
                            },
                            selected = selected,
                            channel = channel,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasMenu) {
                    IconButton(onClick = { showDeviceMenu = true }) {
                        Icon(painterResource(R.drawable.ic_more_vert),
                            contentDescription = stringResource(R.string.main_device_options, device.name))
                    }
                }
            }
        }
        DropdownMenu(
            expanded = showDeviceMenu,
            onDismissRequest = { showDeviceMenu = false },
        ) {
            onChannel?.let { chooseChannel ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.main_audio_channel)) },
                    onClick = {
                        showDeviceMenu = false
                        chooseChannel()
                    },
                )
            }
            onConfigure?.let { configure ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.main_connection_options)) },
                    onClick = {
                        showDeviceMenu = false
                        configure()
                    },
                )
            }
            onRemove?.let { remove ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.main_remove)) },
                    onClick = {
                        showDeviceMenu = false
                        remove()
                    },
                )
            }
        }
    }
}

fun startService(
    context: Context,
    resultCode: Int,
    data: Intent,
    rawIp: String,
    volume: Float,
    useAirPlay2: Boolean = false,
    useTransientAirPlay2: Boolean = false,
    airPlay2Password: String? = null,
    receiverAddresses: List<String> = emptyList(),
    receiverDelaysMs: Map<String, Int> = emptyMap(),
) {
    val (host, port) = parseIpAndPort(rawIp)
    val intent = Intent(context, AudioCaptureService::class.java).apply {
        action = "START"
        putExtra("RESULT_CODE", resultCode)
        putExtra("DATA", data)
        putExtra("HOST", host)
        putExtra("PORT", port)
        putExtra("INITIAL_VOLUME", volume)
        putExtra("AIRPLAY2", useAirPlay2)
        putExtra("AIRPLAY2_TRANSIENT", useTransientAirPlay2)
        airPlay2Password?.let { putExtra("AIRPLAY2_PASSWORD", it) }
        putStringArrayListExtra("RECEIVERS", ArrayList(receiverAddresses))
        putStringArrayListExtra(
            AudioCaptureService.EXTRA_DELAY_RECEIVERS,
            ArrayList(receiverDelaysMs.keys),
        )
        putIntegerArrayListExtra(
            AudioCaptureService.EXTRA_RECEIVER_DELAYS_MS,
            ArrayList(receiverDelaysMs.values),
        )
    }
    ContextCompat.startForegroundService(context, intent)
}

fun stopService(context: Context) {
    val intent = Intent(context, AudioCaptureService::class.java).apply {
        action = "STOP"
    }
    context.startService(intent)
}

private fun addReceiverToStream(
    context: Context,
    receiver: String,
    airPlay2Password: String? = null,
) {
    val intent = Intent(context, AudioCaptureService::class.java).apply {
        action = "ADD_RECEIVER"
        putExtra("RECEIVER", receiver)
        airPlay2Password?.let { putExtra("AIRPLAY2_PASSWORD", it) }
    }
    context.startService(intent)
}

private fun removeReceiverFromStream(context: Context, receiver: String) {
    val intent = Intent(context, AudioCaptureService::class.java).apply {
        action = "REMOVE_RECEIVER"
        putExtra("RECEIVER", receiver)
    }
    context.startService(intent)
}

private fun setReceiverChannel(context: Context, receiver: String, mode: ChannelMode) {
    val intent = Intent(context, AudioCaptureService::class.java).apply {
        action = AudioCaptureService.ACTION_SET_RECEIVER_CHANNEL
        putExtra(AudioCaptureService.EXTRA_CHANNEL_RECEIVER, receiver)
        putExtra(AudioCaptureService.EXTRA_CHANNEL_MODE, mode.name)
    }
    context.startService(intent)
}

private fun setReceiverDelay(context: Context, receiver: String, delayMs: Int) {
    val intent = Intent(context, AudioCaptureService::class.java).apply {
        action = AudioCaptureService.ACTION_SET_RECEIVER_DELAY
        putExtra(AudioCaptureService.EXTRA_DELAY_RECEIVER, receiver)
        putExtra(AudioCaptureService.EXTRA_RECEIVER_DELAY_MS, delayMs)
    }
    context.startService(intent)
}

private fun setGroupReceiverDelays(context: Context, delaysMs: Map<String, Int>) {
    val intent = Intent(context, AudioCaptureService::class.java).apply {
        action = AudioCaptureService.ACTION_SET_GROUP_DELAYS
        putStringArrayListExtra(
            AudioCaptureService.EXTRA_DELAY_RECEIVERS,
            ArrayList(delaysMs.keys),
        )
        putIntegerArrayListExtra(
            AudioCaptureService.EXTRA_RECEIVER_DELAYS_MS,
            ArrayList(delaysMs.values),
        )
    }
    context.startService(intent)
}

// parseIpAndPort lives in ReceiverAddress.kt so it can be unit tested.
