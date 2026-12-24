package com.admiral456.purecast

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.admiral456.purecast.device.ReceiverBrandClassifier
import com.admiral456.purecast.device.SenderDeviceInfo
import com.admiral456.purecast.dlna.DlnaController
import com.admiral456.purecast.dlna.DlnaCompatibility
import com.admiral456.purecast.dlna.MediaCompatibility
import com.admiral456.purecast.dlna.DlnaDevice
import com.admiral456.purecast.dlna.DlnaDiscovery
import com.admiral456.purecast.dlna.DlnaTransportInfo
import com.admiral456.purecast.dlna.DlnaPositionInfo
import com.admiral456.purecast.dlna.UpnpTime
import com.admiral456.purecast.media.MediaFile
import com.admiral456.purecast.media.MediaImportPolicy
import com.admiral456.purecast.media.MediaKindFilter
import com.admiral456.purecast.media.MediaLibraryFilter
import com.admiral456.purecast.media.MediaLibrarySort
import com.admiral456.purecast.media.MediaThumbnailLoader
import com.admiral456.purecast.media.MediaThumbnailPolicy
import com.admiral456.purecast.media.MediaStoreGallery
import com.admiral456.purecast.permissions.GalleryAccessPolicy
import com.admiral456.purecast.group.GroupQueueClient
import com.admiral456.purecast.group.GroupQueueCredentials
import com.admiral456.purecast.group.GroupQueueEntry
import com.admiral456.purecast.group.GroupQueueParticipant
import com.admiral456.purecast.group.GroupQueueLogic
import com.admiral456.purecast.group.GroupQueueServer
import com.admiral456.purecast.group.GroupQueueSnapshot
import com.admiral456.purecast.playback.PlaybackQueueLogic
import com.admiral456.purecast.playback.PlaybackConnectionHealth
import com.admiral456.purecast.playback.PlaybackConnectionHealthPolicy
import com.admiral456.purecast.playback.PlaybackControlAvailability
import com.admiral456.purecast.playback.PureCastPlaybackService
import com.admiral456.purecast.playback.PureCastRuntime
import com.admiral456.purecast.server.TransferMetricsSnapshot
import com.admiral456.purecast.settings.AppearanceMode
import com.admiral456.purecast.settings.PureCastPreferences
import com.admiral456.purecast.update.PureCastUpdateInfo
import com.admiral456.purecast.update.PureCastUpdateManager
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_SELECTED_MEDIA = 150

private enum class PureCastTab(val label: String, val glyph: String) {
    CONNECT("Připojit", "TV"),
    GALLERY("Galerie", "▦"),
    QUEUE("Fronta", "≡"),
    PLAYBACK("Přehrávač", "▶"),
    SETTINGS("Nastavení", "⚙")
}
private const val MAX_GALLERY_SCAN_ITEMS = 250

private val PureCastLight = lightColorScheme(
    primary = Color(0xFF4059D6),
    onPrimary = Color.White,
    secondary = Color(0xFF007F78),
    background = Color(0xFFF4F6FB),
    surface = Color.White,
    surfaceVariant = Color(0xFFE9EDF6),
    onSurface = Color(0xFF182033),
    onSurfaceVariant = Color(0xFF667085)
)

private val PureCastDark = darkColorScheme(
    primary = Color(0xFFB8C4FF),
    onPrimary = Color(0xFF17265C),
    secondary = Color(0xFF78D8CD),
    background = Color(0xFF0D1220),
    surface = Color(0xFF171E2E),
    surfaceVariant = Color(0xFF242D40),
    onSurface = Color(0xFFF3F5FA),
    onSurfaceVariant = Color(0xFFB0B9CA)
)

class MainActivity : ComponentActivity() {
    private var appearanceMode by mutableStateOf(AppearanceMode.SYSTEM)
    private val preferences by lazy { PureCastPreferences(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appearanceMode = preferences.appearanceMode()
        setContent {
            val useDarkColors = appearanceMode.usesDarkColors(isSystemInDarkTheme())
            MaterialTheme(colorScheme = if (useDarkColors) PureCastDark else PureCastLight) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    PureCastScreen(
                        appearanceMode = appearanceMode,
                        onAppearanceModeChange = { mode ->
                            appearanceMode = mode
                            preferences.setAppearanceMode(mode)
                        }
                    )
                }
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        MediaThumbnailLoader.clearCache()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (MediaThumbnailPolicy.shouldClearCacheOnTrim(level)) {
            MediaThumbnailLoader.clearCache()
        }
    }
}

@Composable
private fun PureCastScreen(
    appearanceMode: AppearanceMode,
    onAppearanceModeChange: (AppearanceMode) -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val discovery = remember { DlnaDiscovery(appContext) }
    val controller = remember { DlnaController(appContext) }
    val senderInfo = remember { SenderDeviceInfo.current() }

    var devices by remember { mutableStateOf<List<DlnaDevice>>(emptyList()) }
    var selectedTab by remember { mutableStateOf(PureCastTab.CONNECT) }
    var selectedDeviceId by remember { mutableStateOf<String?>(null) }
    val selectedFiles = remember { mutableStateListOf<MediaFile>() }
    val playbackQueue = remember { mutableStateListOf<MediaFile>() }
    var queueCurrentIndex by remember { mutableStateOf(-1) }
    var groupServer by remember { mutableStateOf<GroupQueueServer?>(null) }
    var sharedCredentials by remember { mutableStateOf<GroupQueueCredentials?>(null) }
    var sharedSnapshot by remember { mutableStateOf<GroupQueueSnapshot?>(null) }
    var groupAddressInput by remember { mutableStateOf("") }
    var groupCodeInput by remember { mutableStateOf("") }
    var groupFingerprintInput by remember { mutableStateOf("") }
    var sharedBusy by remember { mutableStateOf(false) }
    var sharedSyncError by remember { mutableStateOf<String?>(null) }
    var participantPendingRemoval by remember { mutableStateOf<GroupQueueParticipant?>(null) }
    var isImportingMedia by remember { mutableStateOf(false) }
    var mediaSearchQuery by remember { mutableStateOf("") }
    var mediaKindFilter by remember { mutableStateOf(MediaKindFilter.ALL) }
    var mediaSort by remember { mutableStateOf(MediaLibrarySort.NEWEST) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    val availableAlbums = MediaLibraryFilter.albums(selectedFiles)
    val visibleFiles = MediaLibraryFilter.apply(
        selectedFiles,
        mediaSearchQuery,
        mediaKindFilter,
        mediaSort,
        selectedAlbum
    )
    var isScanning by remember { mutableStateOf(false) }
    var galleryAccess by remember { mutableStateOf(GalleryAccessPolicy.read(appContext)) }
    var showGalleryAccessExplanation by remember { mutableStateOf(false) }
    var isLoadingDeviceGallery by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Připoj telefon a televizi ke stejné Wi-Fi síti.") }
    var isError by remember { mutableStateOf(false) }
    var playingDevice by remember { mutableStateOf<DlnaDevice?>(null) }
    var playingFile by remember { mutableStateOf<MediaFile?>(null) }
    var playingTitle by remember { mutableStateOf<String?>(null) }
    var playingSharedEntryId by remember { mutableStateOf<String?>(null) }
    var browserUrl by remember { mutableStateOf<String?>(null) }
    var transportInfo by remember { mutableStateOf<DlnaTransportInfo?>(null) }
    var positionInfo by remember { mutableStateOf<DlnaPositionInfo?>(null) }
    var seekPreviewSeconds by remember { mutableStateOf(0f) }
    var isSeekingPlayback by remember { mutableStateOf(false) }
    var playbackHealth by remember { mutableStateOf(PlaybackConnectionHealth()) }
    var transferStats by remember { mutableStateOf(TransferMetricsSnapshot()) }
    var appUpdateInfo by remember { mutableStateOf<PureCastUpdateInfo?>(null) }
    var updateStatusMessage by remember { mutableStateOf("Kontroluji dostupnost aktualizací…") }
    var isCheckingAppUpdate by remember { mutableStateOf(false) }
    var isDownloadingAppUpdate by remember { mutableStateOf(false) }
    var pendingUpdateApk by remember { mutableStateOf<File?>(null) }
    var updateStatusIsError by remember { mutableStateOf(false) }

    val updateInstallPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val apkFile = pendingUpdateApk
        if (apkFile != null) {
            if (PureCastUpdateManager.canInstallPackages(appContext)) {
                runCatching { PureCastUpdateManager.launchInstaller(appContext, apkFile) }
                    .onFailure {
                        updateStatusMessage = it.message ?: "Instalátor aktualizace se nepodařilo otevřít."
                        updateStatusIsError = true
                    }
            } else {
                updateStatusMessage = "Instalace nebyla povolena. Povol PureCast instalovat neznámé aplikace a zkus pokračovat znovu."
                updateStatusIsError = true
            }
        }
    }

    fun installDownloadedUpdate(apkFile: File) {
        pendingUpdateApk = apkFile
        if (PureCastUpdateManager.canInstallPackages(appContext)) {
            runCatching { PureCastUpdateManager.launchInstaller(appContext, apkFile) }
                .onFailure {
                    updateStatusMessage = it.message ?: "Instalátor aktualizace se nepodařilo otevřít."
                    updateStatusIsError = true
                }
        } else {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
            updateInstallPermissionLauncher.launch(settingsIntent)
        }
    }

    fun checkForAppUpdates() {
        if (isCheckingAppUpdate || isDownloadingAppUpdate) return
        scope.launch {
            isCheckingAppUpdate = true
            updateStatusIsError = false
            updateStatusMessage = "Kontroluji GitHub releases…"
            try {
                appUpdateInfo = withContext(Dispatchers.IO) {
                    PureCastUpdateManager.checkForUpdate(context.packageName, BuildConfig.VERSION_CODE)
                }
                updateStatusMessage = if (appUpdateInfo == null) {
                    "Zatím není zveřejněna novější stabilní verze PureCast."
                } else {
                    "Je dostupná nová verze PureCast ${appUpdateInfo!!.versionName}."
                }
            } catch (error: Exception) {
                updateStatusMessage = error.message ?: "Kontrola aktualizací se nezdařila."
                updateStatusIsError = true
            } finally {
                isCheckingAppUpdate = false
            }
        }
    }

    fun downloadAndInstallAppUpdate() {
        val update = appUpdateInfo ?: return
        if (isDownloadingAppUpdate || isCheckingAppUpdate) return
        scope.launch {
            isDownloadingAppUpdate = true
            pendingUpdateApk = null
            updateStatusIsError = false
            updateStatusMessage = "Stahuji aktualizaci a ověřuji její SHA-256 a podpis…"
            try {
                val apkFile = withContext(Dispatchers.IO) {
                    PureCastUpdateManager.downloadAndVerify(appContext, update)
                }
                updateStatusMessage = "APK byla ověřena. Předávám ji instalačnímu programu Androidu…"
                installDownloadedUpdate(apkFile)
            } catch (error: Exception) {
                updateStatusMessage = error.message ?: "Aktualizaci se nepodařilo bezpečně stáhnout."
                updateStatusIsError = true
            } finally {
                isDownloadingAppUpdate = false
            }
        }
    }

    val activeDevice = devices.firstOrNull { it.id == selectedDeviceId }
    LaunchedEffect(Unit) {
        checkForAppUpdates()
    }

    DisposableEffect(groupServer) {
        onDispose { groupServer?.close() }
    }

    LaunchedEffect(playingTitle) {
        if (playingTitle == null) return@LaunchedEffect
        val mediaServer = PureCastRuntime.getMediaServer(appContext)
        while (true) {
            transferStats = mediaServer.transferStats()
            delay(1_000)
        }
    }

    LaunchedEffect(sharedCredentials, groupServer) {
        val credentials = sharedCredentials ?: return@LaunchedEffect
        while (true) {
            try {
                val latest = if (credentials.isHost) {
                    groupServer?.snapshot()
                } else {
                    withContext(Dispatchers.IO) { GroupQueueClient.getState(credentials, appContext) }
                }
                if (latest != null) sharedSnapshot = latest
                sharedSyncError = null
            } catch (error: Exception) {
                val message = error.message ?: "Spojení se sdílenou frontou bylo přerušeno."
                sharedSyncError = message
                if (!credentials.isHost &&
                    (message.contains("Přístupový token", ignoreCase = true) ||
                        message.contains("Účastník už není", ignoreCase = true))
                ) {
                    sharedCredentials = null
                    sharedSnapshot = null
                    sharedSyncError = null
                    groupAddressInput = credentials.baseUrl
                    groupCodeInput = ""
                    status = "Hostitel tě odebral ze sdílené skupiny. Adresa hostitele zůstala uložená; pro nové připojení potřebuješ aktuální kód."
                    isError = true
                }
            }
            delay(2_000)
        }
    }

    LaunchedEffect(playingDevice) {
        val device = playingDevice ?: return@LaunchedEffect
        playbackHealth = PlaybackConnectionHealth()
        while (true) {
            delay(3_000)
            val latestTransport = try {
                controller.getTransportInfo(device)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            playbackHealth = if (latestTransport != null) {
                PlaybackConnectionHealthPolicy.transportSucceeded(playbackHealth)
            } else {
                PlaybackConnectionHealthPolicy.transportFailed(playbackHealth)
            }
            if (latestTransport != null) transportInfo = latestTransport

            val latestPosition = try {
                controller.getPositionInfo(device)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            playbackHealth = if (latestPosition != null) {
                PlaybackConnectionHealthPolicy.positionSucceeded(playbackHealth)
            } else {
                PlaybackConnectionHealthPolicy.positionFailed(playbackHealth)
            }
            if (latestPosition != null) {
                positionInfo = latestPosition
                if (!isSeekingPlayback) {
                    seekPreviewSeconds = latestPosition.positionSeconds?.toFloat() ?: 0f
                }
            } else if (playbackHealth.isPositionUnavailable) {
                // Do not leave an old timeline visible as though it were current.
                positionInfo = null
                isSeekingPlayback = false
            }
        }
    }

    fun importMediaUris(uris: List<Uri>, appendToLibrary: Boolean) {
        if (uris.isEmpty()) return
        if (isImportingMedia) {
            status = "Předchozí výběr se ještě zpracovává."
            return
        }

        val candidateUris = MediaImportPolicy.boundedDistinct(
            items = uris,
            maxItems = MAX_SELECTED_MEDIA,
            keyOf = { it.toString() }
        )
        if (candidateUris.isEmpty()) return

        scope.launch {
            isImportingMedia = true
            isError = false
            try {
                val importedFiles = withContext(Dispatchers.IO) {
                    candidateUris.mapNotNull { uri ->
                        runCatching {
                            appContext.contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                        runCatching { MediaFile.fromUri(appContext, uri) }.getOrNull()
                    }
                }
                val mediaFiles = importedFiles.filter { it.isPlayableMedia }
                val replaceCurrentLibrary = !appendToLibrary && mediaFiles.isNotEmpty()
                val existingUris = if (appendToLibrary) selectedFiles.map { it.uri }.toSet() else emptySet()
                val uniqueFiles = mediaFiles.filterNot { it.uri in existingUris }
                val currentCount = if (replaceCurrentLibrary) 0 else selectedFiles.size
                val availableSlots = MediaImportPolicy.availableSlots(currentCount, MAX_SELECTED_MEDIA)
                val files = uniqueFiles.take(availableSlots)
                val skippedNonMedia = importedFiles.size - mediaFiles.size

                if (replaceCurrentLibrary) {
                    selectedFiles.clear()
                    selectedAlbum = null
                }
                selectedFiles.addAll(files)
                if (files.isNotEmpty()) selectedAlbum = null
                mediaSearchQuery = ""
                mediaKindFilter = MediaKindFilter.ALL
                isError = importedFiles.isEmpty() || mediaFiles.isEmpty() ||
                    (files.isEmpty() && availableSlots == 0)
                status = when {
                    importedFiles.isEmpty() -> "Android neposkytl přístup k vybraným souborům. Zkus výběr zopakovat."
                    mediaFiles.isEmpty() -> "Výběr neobsahuje rozpoznané fotografie ani videa. Původní knihovna zůstala zachována."
                    files.isEmpty() && availableSlots == 0 -> "Knihovna už obsahuje maximum $MAX_SELECTED_MEDIA souborů."
                    files.isEmpty() -> "Vybrané fotografie a videa už v knihovně jsou."
                    candidateUris.size < uris.distinctBy { it.toString() }.size -> "Načteno ${files.size} médií. Kvůli stabilitě lze najednou zpracovat nejvýše $MAX_SELECTED_MEDIA položek."
                    skippedNonMedia > 0 -> "Načteno ${files.size} fotografií a videí. Ostatní dokumenty byly přeskočeny."
                    else -> "Načteno ${files.size} médií. Náhledy se připravují postupně."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                isError = true
                status = error.message ?: "Vybraná média se nepodařilo bezpečně načíst."
            } finally {
                isImportingMedia = false
            }
        }
    }

    fun loadDeviceGallery() {
        val currentAccess = GalleryAccessPolicy.read(appContext)
        galleryAccess = currentAccess
        if (!currentAccess.hasAnyAccess) {
            status = "Přístup ke galerii není povolen. Stále můžeš použít výběr fotek nebo správce souborů."
            isError = true
            return
        }
        scope.launch {
            isLoadingDeviceGallery = true
            isError = false
            try {
                val mediaUris = MediaStoreGallery.latestMediaUris(
                    context = appContext,
                    includeImages = currentAccess.canQueryImages,
                    includeVideos = currentAccess.canQueryVideos,
                    limit = MAX_GALLERY_SCAN_ITEMS
                )
                if (mediaUris.isEmpty()) {
                    status = "V galerii nejsou žádné fotky ani videa dostupné pro aktuální oprávnění."
                } else {
                    importMediaUris(mediaUris, appendToLibrary = true)
                }
            } catch (_: SecurityException) {
                galleryAccess = GalleryAccessPolicy.read(appContext)
                isError = true
                status = "Android změnil přístup ke galerii. Zkontroluj oprávnění a zkus to znovu."
            } catch (error: Exception) {
                isError = true
                status = error.message ?: "Galerii telefonu se nepodařilo načíst."
            } finally {
                isLoadingDeviceGallery = false
            }
        }
    }

    val galleryPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        galleryAccess = GalleryAccessPolicy.read(appContext)
        status = if (galleryAccess.hasAnyAccess) {
            "Oprávnění aktualizováno: ${galleryAccess.label.lowercase(Locale.getDefault())}."
        } else {
            "Přístup ke galerii nebyl povolen. Výběr fotek a správce souborů můžeš používat dál."
        }
        isError = !galleryAccess.hasAnyAccess
    }

    val gallerySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        galleryAccess = GalleryAccessPolicy.read(appContext)
        status = galleryAccess.label
    }

    fun openGalleryAppSettings() {
        val settingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        gallerySettingsLauncher.launch(settingsIntent)
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_SELECTED_MEDIA)
    ) { uris ->
        importMediaUris(uris, appendToLibrary = false)
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        importMediaUris(uris, appendToLibrary = true)
    }

    fun playOn(device: DlnaDevice, file: MediaFile) {
        val existingQueueIndex = playbackQueue.indexOfFirst { it.uri == file.uri }
        if (existingQueueIndex < 0) {
            playbackQueue.add(file)
            queueCurrentIndex = playbackQueue.lastIndex
        } else {
            queueCurrentIndex = existingQueueIndex
        }
        scope.launch {
            busyLabel = file.displayName
            isError = false
            var compatibilityNote = "Kompatibilitu formátu se nepodařilo ověřit."
            status = "Připravuji přímý přenos: ${file.displayName}"
            try {
                val sinkProfiles = runCatching { controller.getSinkProtocolInfo(device) }.getOrNull()
                compatibilityNote = when (DlnaCompatibility.evaluate(file.mimeType, sinkProfiles)) {
                    MediaCompatibility.SUPPORTED_MIME_TYPE ->
                        "Televize deklaruje podporu MIME typu ${file.mimeType}; kodek, FPS a HDR tím nejsou ověřené."
                    MediaCompatibility.MIME_TYPE_NOT_ADVERTISED ->
                        "Televize tento MIME typ neuvádí mezi podporovanými. Zkouším Direct Play bez převodu."
                    MediaCompatibility.UNKNOWN ->
                        "Televize neposkytla seznam formátů; kompatibilita zůstává neověřená."
                }
                PureCastPlaybackService.start(appContext)
                val streamUrl = withContext(Dispatchers.IO) {
                    PureCastRuntime.getMediaServer(appContext).publish(file)
                }
                playingDevice = device
                playingFile = file
                playingTitle = file.displayName
                playingSharedEntryId = null
                browserUrl = PureCastRuntime.getMediaServer(appContext).browserPlayerUrl(streamUrl)
                transportInfo = null
                positionInfo = null
                seekPreviewSeconds = 0f
                controller.play(device, streamUrl, file)
                selectedTab = PureCastTab.PLAYBACK
                status = "Příkaz k přehrání byl odeslán do ${device.friendlyName}. " + compatibilityNote
            } catch (error: Exception) {
                playingDevice = null
                playingFile = null
                playingTitle = null
                playingSharedEntryId = null
                isError = true
                status = (error.message ?: "Přehrávání se nepodařilo.") +
                    " " + compatibilityNote + " Můžeš zkusit přehrávač v prohlížeči televize níže."
            } finally {
                busyLabel = null
            }
        }
    }

    fun addToQueue(file: MediaFile) {
        if (playbackQueue.any { it.uri == file.uri }) {
            status = "${file.displayName} už ve frontě je."
            return
        }
        playbackQueue.add(file)
        status = "Přidáno do fronty: ${file.displayName}"
        isError = false
    }

    fun removeFromQueue(index: Int) {
        if (index !in playbackQueue.indices) return
        playbackQueue.removeAt(index)
        queueCurrentIndex = PlaybackQueueLogic.indexAfterRemoval(
            queueCurrentIndex,
            index,
            playbackQueue.size
        )
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in playbackQueue.indices || toIndex !in playbackQueue.indices || fromIndex == toIndex) return
        val item = playbackQueue.removeAt(fromIndex)
        playbackQueue.add(toIndex, item)
        queueCurrentIndex = PlaybackQueueLogic.indexAfterMove(
            queueCurrentIndex,
            fromIndex,
            toIndex,
            playbackQueue.size
        )
    }

    fun playQueueItem(index: Int) {
        val file = playbackQueue.getOrNull(index) ?: return
        val device = activeDevice
        if (device == null) {
            isError = true
            status = "Pro přehrání fronty nejdříve vyber DLNA televizor."
            return
        }
        queueCurrentIndex = index
        playOn(device, file)
    }

    fun playNextQueueItem() {
        val nextIndex = PlaybackQueueLogic.nextIndex(queueCurrentIndex, playbackQueue.size)
        if (nextIndex == null) {
            status = if (playbackQueue.isEmpty()) "Fronta přehrávání je prázdná." else "Dosáhl jsi poslední položky fronty."
            return
        }
        playQueueItem(nextIndex)
    }

    fun playPreviousQueueItem() {
        val previousIndex = PlaybackQueueLogic.previousIndex(queueCurrentIndex, playbackQueue.size)
        if (previousIndex == null) {
            status = if (playbackQueue.isEmpty()) "Fronta přehrávání je prázdná." else "Jsi na začátku fronty."
            return
        }
        playQueueItem(previousIndex)
    }

    fun prepareBrowser(file: MediaFile) {
        val existingQueueIndex = playbackQueue.indexOfFirst { it.uri == file.uri }
        if (existingQueueIndex < 0) {
            playbackQueue.add(file)
            queueCurrentIndex = playbackQueue.lastIndex
        } else {
            queueCurrentIndex = existingQueueIndex
        }
        scope.launch {
            busyLabel = file.displayName
            isError = false
            status = "Připravuji odkaz pro prohlížeč televize…"
            try {
                PureCastPlaybackService.start(appContext)
                val streamUrl = withContext(Dispatchers.IO) {
                    PureCastRuntime.getMediaServer(appContext).publish(file)
                }
                browserUrl = PureCastRuntime.getMediaServer(appContext).browserPlayerUrl(streamUrl)
                playingDevice = null
                playingFile = file
                playingTitle = file.displayName
                playingSharedEntryId = null
                transportInfo = null
                positionInfo = null
                selectedTab = PureCastTab.PLAYBACK
                status = "Odkaz pro TV prohlížeč je připraven. Otevři jej přímo na televizi."
            } catch (error: Exception) {
                isError = true
                status = error.message ?: "Odkaz pro televizi se nepodařilo připravit."
            } finally {
                busyLabel = null
            }
        }
    }

    fun createSharedGroup() {
        if (sharedCredentials != null || sharedBusy) return
        scope.launch {
            sharedBusy = true
            sharedSyncError = null
            try {
                val server = withContext(Dispatchers.IO) {
                    GroupQueueServer(
                        appContext,
                        "${senderInfo.brand.displayName} ${senderInfo.model}"
                    ).also { it.start() }
                }
                groupServer = server
                PureCastPlaybackService.start(appContext)
                val credentials = server.hostCredentials()
                sharedCredentials = credentials
                sharedSnapshot = server.snapshot()
                groupAddressInput = credentials.baseUrl
                groupCodeInput = credentials.inviteCode.orEmpty()
                groupFingerprintInput = credentials.certificateFingerprint
                status = "Sdílená skupina byla založena. Ostatní telefony připoj přes adresu a pozvánkový kód."
                isError = false
            } catch (error: Exception) {
                isError = true
                status = error.message ?: "Sdílenou skupinu se nepodařilo založit."
            } finally {
                sharedBusy = false
            }
        }
    }

    fun joinSharedGroup() {
        if (sharedCredentials != null || sharedBusy) return
        scope.launch {
            sharedBusy = true
            sharedSyncError = null
            try {
                val joined = withContext(Dispatchers.IO) {
                    GroupQueueClient.join(
                        groupAddressInput,
                        groupCodeInput,
                        "${senderInfo.brand.displayName} ${senderInfo.model}",
                        groupFingerprintInput,
                        appContext
                    )
                }
                sharedCredentials = joined.credentials
                sharedSnapshot = joined.snapshot
                status = "Telefon je připojený ke sdílené frontě."
                isError = false
            } catch (error: Exception) {
                isError = true
                status = error.message ?: "Připojení ke sdílené frontě selhalo."
            } finally {
                sharedBusy = false
            }
        }
    }

    fun leaveSharedGroup() {
        val credentials = sharedCredentials
        if (credentials != null && !credentials.isHost) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { GroupQueueClient.leave(credentials, appContext) }
                }
            }
        }
        groupServer?.close()
        groupServer = null
        sharedCredentials = null
        sharedSnapshot = null
        sharedSyncError = null
        if (playingFile == null) {
            PureCastPlaybackService.stop(appContext)
        }
        status = "Odpojil ses od sdílené fronty."
    }

    fun addToSharedQueue(file: MediaFile) {
        val credentials = sharedCredentials ?: return
        if (sharedBusy) return
        scope.launch {
            sharedBusy = true
            try {
                PureCastPlaybackService.start(appContext)
                val mediaUrl = withContext(Dispatchers.IO) {
                    PureCastRuntime.getMediaServer(appContext).publish(file)
                }
                val latest = withContext(Dispatchers.IO) {
                    GroupQueueClient.add(credentials, file.displayName, file.mimeType, mediaUrl, file.sizeBytes, appContext)
                }
                sharedSnapshot = latest
                status = "Přidáno do sdílené fronty: ${file.displayName}"
                isError = false
            } catch (error: Exception) {
                isError = true
                status = error.message ?: "Položku se nepodařilo přidat do sdílené fronty."
            } finally {
                sharedBusy = false
            }
        }
    }

    fun playSharedEntry(entry: GroupQueueEntry) {
        val credentials = sharedCredentials
        val device = activeDevice
        if (credentials == null || !credentials.isHost) {
            status = "Přehrávání sdílené fronty řídí hostitel."
            return
        }
        if (device == null) {
            isError = true
            status = "Hostitel musí nejdříve vybrat DLNA televizor."
            return
        }
        if (busyLabel != null) return
        scope.launch {
            busyLabel = entry.title
            isError = false
            try {
                PureCastPlaybackService.start(appContext)
                controller.play(device, entry.mediaUrl, entry.title, entry.mimeType)
                playingDevice = device
                playingFile = null
                playingTitle = entry.title
                selectedTab = PureCastTab.PLAYBACK
                playingSharedEntryId = entry.id
                browserUrl = null
                transportInfo = null
                positionInfo = null
                seekPreviewSeconds = 0f
                val latest = withContext(Dispatchers.IO) {
                    GroupQueueClient.setCurrent(credentials, entry.id, appContext)
                }
                sharedSnapshot = latest
                status = "Do televize byl odeslán originální soubor „${entry.title}“ od ${entry.senderName}."
            } catch (error: Exception) {
                isError = true
                status = error.message ?: "Položku sdílené fronty se nepodařilo přehrát."
            } finally {
                busyLabel = null
            }
        }
    }

    fun moveSharedEntry(fromIndex: Int, toIndex: Int) {
        val credentials = sharedCredentials ?: return
        if (!credentials.isHost || sharedBusy) return
        scope.launch {
            sharedBusy = true
            try {
                sharedSnapshot = withContext(Dispatchers.IO) {
                    GroupQueueClient.move(credentials, fromIndex, toIndex, appContext)
                }
            } catch (error: Exception) {
                sharedSyncError = error.message ?: "Pořadí sdílené fronty se nepodařilo změnit."
            } finally {
                sharedBusy = false
            }
        }
    }

    fun removeSharedEntry(entry: GroupQueueEntry) {
        val credentials = sharedCredentials ?: return
        if (!credentials.isHost || sharedBusy) return
        scope.launch {
            sharedBusy = true
            try {
                sharedSnapshot = withContext(Dispatchers.IO) {
                    GroupQueueClient.remove(credentials, entry.id, appContext)
                }
            } catch (error: Exception) {
                sharedSyncError = error.message ?: "Položku sdílené fronty se nepodařilo odebrat."
            } finally {
                sharedBusy = false
            }
        }
    }

    fun removeSharedParticipant(participant: GroupQueueParticipant) {
        val credentials = sharedCredentials ?: return
        if (!credentials.isHost || sharedBusy || participant.isHost) return
        scope.launch {
            sharedBusy = true
            try {
                val wasPlaying = sharedSnapshot?.entries?.firstOrNull {
                    it.id == playingSharedEntryId
                }?.senderParticipantId == participant.id
                val latest = withContext(Dispatchers.IO) {
                    GroupQueueClient.removeParticipant(credentials, participant.id, appContext)
                }
                sharedSnapshot = latest
                sharedSyncError = null
                if (wasPlaying) {
                    val tvStopConfirmed = playingDevice?.let { device ->
                        try {
                            controller.stop(device)
                            true
                        } catch (_: Exception) {
                            false
                        }
                    } ?: false
                    playingDevice = null
                    playingFile = null
                    playingTitle = null
                    playingSharedEntryId = null
                    browserUrl = null
                    transportInfo = null
                    positionInfo = null
                    status = if (tvStopConfirmed) {
                        "Telefon ${participant.displayName} byl odebrán. Jeho položky byly odstraněny a TV potvrdila zastavení přehrávání."
                    } else {
                        "Telefon ${participant.displayName} byl odebrán a jeho položky byly odstraněny. Zastavení na TV se nepodařilo potvrdit; ověř přehrávání přímo na televizi."
                    }
                } else {
                    status = "Telefon ${participant.displayName} byl odebrán ze skupiny. Jeho položky byly odstraněny."
                }
                isError = false
            } catch (error: Exception) {
                sharedSyncError = error.message ?: "Telefon se nepodařilo odebrat ze skupiny."
            } finally {
                sharedBusy = false
            }
        }
    }

    fun playNextSharedEntry() {
        val snapshot = sharedSnapshot ?: return
        val next = GroupQueueLogic.nextEntry(
            snapshot.entries,
            playingSharedEntryId ?: snapshot.currentEntryId
        )
        if (next == null) {
            status = "Ve sdílené frontě už není další položka."
        } else {
            playSharedEntry(next)
        }
    }

    fun playPreviousSharedEntry() {
        val snapshot = sharedSnapshot ?: return
        val previous = GroupQueueLogic.previousEntry(
            snapshot.entries,
            playingSharedEntryId ?: snapshot.currentEntryId
        )
        if (previous == null) {
            status = "Ve sdílené frontě už není předchozí položka."
        } else {
            playSharedEntry(previous)
        }
    }

    fun runPlaybackAction(
        label: String,
        successMessage: String = label,
        action: suspend (DlnaDevice) -> Unit
    ) {
        val device = playingDevice ?: return
        scope.launch {
            busyLabel = label
            isError = false
            try {
                action(device)
                status = successMessage
            } catch (error: Exception) {
                isError = true
                status = error.message ?: "Příkaz se nepodařil."
            } finally {
                busyLabel = null
            }
        }
    }

    if (showGalleryAccessExplanation) {
        AlertDialog(
            onDismissRequest = { showGalleryAccessExplanation = false },
            title = { Text("Povolit přístup k fotkám a videím?") },
            text = {
                Text(
                    "PureCast chce zobrazit fotografie a videa v galerii, abys je mohl rychle vybrat a odeslat do televize. " +
                        "Android může nabídnout úplný přístup, přístup jen k vybraným položkám nebo zamítnutí. " +
                        "Soubory se nepřevádějí a bez tohoto oprávnění můžeš dál používat samostatný výběr fotek a správce souborů."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showGalleryAccessExplanation = false
                        galleryPermissionLauncher.launch(
                            GalleryAccessPolicy.permissionsForSdk(android.os.Build.VERSION.SDK_INT)
                        )
                    }
                ) { Text("Pokračovat") }
            },
            dismissButton = {
                TextButton(onClick = { showGalleryAccessExplanation = false }) {
                    Text("Teď ne")
                }
            }
        )
    }

    participantPendingRemoval?.let { participant ->
        AlertDialog(
            onDismissRequest = { participantPendingRemoval = null },
            title = { Text("Odebrat telefon ze skupiny?") },
            text = {
                Text(
                    "Přístupový token ke sdílené frontě bude zrušen a všechny jeho položky budou odstraněny. " +
                        "Dříve vydané přímé odkazy na soubory ale mohou zůstat platné až šest hodin. " +
                        "Pokud se právě přehrává jeho soubor, PureCast se pokusí přehrávání zastavit."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        participantPendingRemoval = null
                        removeSharedParticipant(participant)
                    },
                    enabled = !sharedBusy
                ) { Text("Odebrat telefon") }
            },
            dismissButton = {
                TextButton(onClick = { participantPendingRemoval = null }) {
                    Text("Zrušit")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 5.dp
            ) {
                PureCastTab.values().forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = {
                            Text(
                                tab.glyph,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        label = { Text(tab.label, maxLines = 1) },
                        alwaysShowLabel = true
                    )
                }
            }
        }
    ) { scaffoldPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(scaffoldPadding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        if (selectedTab == PureCastTab.CONNECT) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF192B63), Color(0xFF4059D6), Color(0xFF087F8C))))
                    .padding(22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = Color.White.copy(alpha = 0.16f), shape = CircleShape) {
                            Text("PC", modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("PURECAST", color = Color.White.copy(alpha = 0.84f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Surface(color = Color.White.copy(alpha = 0.14f), shape = CircleShape) {
                            Text("DIRECT PLAY", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("Tvoje média.\nNa velké obrazovce.", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Přenášej fotky a videa přes domácí Wi-Fi bez automatické komprese.",
                        color = Color.White.copy(alpha = 0.86f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Telefon: ${senderInfo.brand.displayName} · ${senderInfo.model} · Android ${senderInfo.androidVersion}",
                        color = Color.White.copy(alpha = 0.80f),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeaderTag("Bez cloudu")
                        HeaderTag("Bez převodu")
                        HeaderTag("Lokální síť")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Aktualizace PureCast", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Nainstalovaná verze ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isCheckingAppUpdate || isDownloadingAppUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    }
                    Text(
                        updateStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (updateStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    appUpdateInfo?.let { available ->
                        Text(
                            "Dostupná verze ${available.versionName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (available.releaseNotes.isNotBlank()) {
                            Text(
                                available.releaseNotes.take(700),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { downloadAndInstallAppUpdate() },
                            enabled = !isCheckingAppUpdate && !isDownloadingAppUpdate,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Text(if (isDownloadingAppUpdate) "Stahuji a ověřuji…" else "Stáhnout a nainstalovat")
                        }
                    }
                    if (pendingUpdateApk != null && !isDownloadingAppUpdate) {
                        OutlinedButton(
                            onClick = { pendingUpdateApk?.let { installDownloadedUpdate(it) } },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(13.dp)
                        ) { Text("Pokračovat v instalaci") }
                    }
                    OutlinedButton(
                        onClick = { checkForAppUpdates() },
                        enabled = !isCheckingAppUpdate && !isDownloadingAppUpdate,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(13.dp)
                    ) { Text("Zkontrolovat aktualizace") }
                }
            }
        }

        item {
            SectionTitle("Televize", "Vyhledej DLNA přehrávače v domácí síti.")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                isScanning = true
                                isError = false
                                status = "Prohledávám síť přes UPnP / SSDP…"
                                try {
                                    val found = discovery.discover()
                                    devices = found
                                    if (selectedDeviceId == null || found.none { it.id == selectedDeviceId }) {
                                        selectedDeviceId = found.firstOrNull()?.id
                                    }
                                    status = if (found.isEmpty()) {
                                        "Nenalezen žádný ovladatelný DLNA přehrávač. Zkus režim prohlížeče televize níže."
                                    } else {
                                        "Nalezeno ${found.size} kompatibilních přehrávačů."
                                    }
                                } catch (error: Exception) {
                                    isError = true
                                    status = error.message ?: "Vyhledávání televizí selhalo."
                                } finally {
                                    isScanning = false
                                }
                            }
                        },
                        enabled = !isScanning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.width(18.dp).height(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Vyhledávám…")
                        } else {
                            Text("Vyhledat televizory")
                        }
                    }

                    StatusMessage(text = status, error = isError)
                    if (devices.isNotEmpty()) {
                        devices.forEach { device ->
                            val isSelected = device.id == selectedDeviceId
                            val receiverBrand = ReceiverBrandClassifier.classify(
                                device.manufacturer,
                                device.modelName,
                                device.friendlyName
                            )
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                )
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(device.friendlyName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                listOfNotNull(device.manufacturer, device.modelName).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                                                    .ifBlank { device.location.substringAfter("://").substringBefore('/') },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isSelected) {
                                            StatusTag("Vybráno", MaterialTheme.colorScheme.primary)
                                        } else {
                                            TextButton(onClick = { selectedDeviceId = device.id }) { Text("Vybrat") }
                                        }
                                    }
                                    Text(
                                        "${receiverBrand.displayName} · ${receiverBrand.platformName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text("UPnP AVTransport · Direct Play", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        if (selectedTab == PureCastTab.GALLERY) {
            item {
                SectionTitle(
                    "Galerie",
                    "Vybraná média na jednom místě. Originální soubory zůstávají beze změny."
                )
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Přístup k médiím",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.weight(1f))
                            StatusTag(
                                when (galleryAccess.kind) {
                                    com.admiral456.purecast.permissions.GalleryAccessKind.FULL -> "PLNÝ PŘÍSTUP"
                                    com.admiral456.purecast.permissions.GalleryAccessKind.SELECTED -> "VYBRANÁ MÉDIA"
                                    com.admiral456.purecast.permissions.GalleryAccessKind.IMAGES_ONLY -> "JEN FOTKY"
                                    com.admiral456.purecast.permissions.GalleryAccessKind.VIDEOS_ONLY -> "JEN VIDEA"
                                    com.admiral456.purecast.permissions.GalleryAccessKind.NONE -> "NEPOVOLENO"
                                },
                                if (galleryAccess.hasAnyAccess) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            when (galleryAccess.kind) {
                                com.admiral456.purecast.permissions.GalleryAccessKind.FULL ->
                                    "PureCast může zobrazit dostupné fotografie a videa."
                                com.admiral456.purecast.permissions.GalleryAccessKind.SELECTED ->
                                    "Zpřístupněna jsou pouze média, která jsi vybral v Androidu."
                                com.admiral456.purecast.permissions.GalleryAccessKind.IMAGES_ONLY ->
                                    "Přístup je povolen pouze k fotografiím."
                                com.admiral456.purecast.permissions.GalleryAccessKind.VIDEOS_ONLY ->
                                    "Přístup je povolen pouze k videím."
                                com.admiral456.purecast.permissions.GalleryAccessKind.NONE ->
                                    "Můžeš povolit přístup ke galerii, nebo vybrat jednotlivé soubory bez něj."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    mediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                enabled = !isImportingMedia,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 11.dp)
                            ) {
                                Text("Vybrat média")
                            }
                            OutlinedButton(
                                onClick = { documentPicker.launch(arrayOf("*/*")) },
                                enabled = !isImportingMedia,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 11.dp)
                            ) {
                                Text("Soubory")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            OutlinedButton(
                                onClick = { loadDeviceGallery() },
                                enabled = galleryAccess.hasAnyAccess && !isLoadingDeviceGallery && !isImportingMedia,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 9.dp)
                            ) {
                                if (isLoadingDeviceGallery) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(5.dp))
                                }
                                Text(if (isLoadingDeviceGallery) "Načítám…" else "Načíst galerii")
                            }
                            OutlinedButton(
                                onClick = { showGalleryAccessExplanation = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 9.dp)
                            ) {
                                Text(if (galleryAccess.hasAnyAccess) "Oprávnění" else "Povolit")
                            }
                            OutlinedButton(
                                onClick = { openGalleryAppSettings() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 9.dp)
                            ) {
                                Text("Nastavení")
                            }
                        }
                        if (isImportingMedia || isLoadingDeviceGallery) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(17.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    if (isLoadingDeviceGallery) "Procházím dostupná média…"
                                    else "Bezpečně načítám vybraná média…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (status != "Připoj telefon a televizi ke stejné Wi-Fi síti.") {
                            StatusMessage(status, isError)
                        }
                        Text(
                            "Náhledy slouží jen k orientaci. Do televize se předává původní soubor bez překódování.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Moje knihovna",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${selectedFiles.count { it.isImage }} fotek · ${selectedFiles.count { it.isVideo }} videí",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusTag(
                            "${selectedFiles.size} / $MAX_SELECTED_MEDIA",
                            MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (selectedFiles.isNotEmpty()) {
                        OutlinedTextField(
                            value = mediaSearchQuery,
                            onValueChange = { mediaSearchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Hledat v knihovně") },
                            placeholder = { Text("Název fotografie nebo videa") }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            FilterChip(
                                selected = mediaKindFilter == MediaKindFilter.ALL,
                                onClick = { mediaKindFilter = MediaKindFilter.ALL },
                                label = { Text("Vše") }
                            )
                            FilterChip(
                                selected = mediaKindFilter == MediaKindFilter.PHOTOS,
                                onClick = { mediaKindFilter = MediaKindFilter.PHOTOS },
                                label = { Text("Fotky") }
                            )
                            FilterChip(
                                selected = mediaKindFilter == MediaKindFilter.VIDEOS,
                                onClick = { mediaKindFilter = MediaKindFilter.VIDEOS },
                                label = { Text("Videa") }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Řazení",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box {
                                TextButton(onClick = { showSortMenu = true }) {
                                    Text(mediaSort.label)
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    MediaLibrarySort.values().forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option.label) },
                                            onClick = {
                                                mediaSort = option
                                                showSortMenu = false
                                            },
                                            trailingIcon = {
                                                if (mediaSort == option) {
                                                    Text("✓", color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${visibleFiles.size} položek",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (availableAlbums.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item(key = "__all_albums__") {
                                    FilterChip(
                                        selected = selectedAlbum == null,
                                        onClick = { selectedAlbum = null },
                                        label = { Text("Všechna alba") }
                                    )
                                }
                                items(availableAlbums, key = { it.lowercase() }) { album ->
                                    FilterChip(
                                        selected = selectedAlbum.equals(album, ignoreCase = true),
                                        onClick = { selectedAlbum = album },
                                        label = { Text(album, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (selectedFiles.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        EmptyState(
                            "Knihovna je zatím prázdná",
                            "Vyber fotky nebo videa. Po načtení se zobrazí přehledně v mřížce."
                        )
                    }
                }
            } else if (visibleFiles.isEmpty()) {
                item {
                    EmptyState(
                        "Nic nenalezeno",
                        "Uprav hledaný název, filtr typu média nebo výběr alba."
                    )
                }
            } else {
                items(
                    visibleFiles.chunked(2),
                    key = { row -> row.joinToString("|") { it.uri.toString() } }
                ) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { file ->
                            MediaGalleryTile(
                                media = file,
                                modifier = Modifier.weight(1f),
                                canPlayOnTv = activeDevice != null,
                                isBusy = busyLabel != null || isImportingMedia,
                                isQueued = playbackQueue.any { it.uri == file.uri },
                                canAddToSharedQueue = sharedCredentials != null,
                                onPlay = {
                                    val device = activeDevice
                                    if (device == null) {
                                        status = "Nejdříve připoj televizi v části Připojit."
                                        isError = true
                                        selectedTab = PureCastTab.CONNECT
                                    } else {
                                        playOn(device, file)
                                    }
                                },
                                onPlayInBrowser = { prepareBrowser(file) },
                                onQueue = { addToQueue(file) },
                                onShare = { addToSharedQueue(file) },
                                onRemove = {
                                    selectedFiles.remove(file)
                                    selectedAlbum = MediaLibraryFilter.retainAvailableAlbumSelection(
                                        selectedFiles,
                                        selectedAlbum
                                    ) { it.albumName }
                                    val queuedIndex = playbackQueue.indexOfFirst { it.uri == file.uri }
                                    if (queuedIndex >= 0) removeFromQueue(queuedIndex)
                                }
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        if (selectedTab == PureCastTab.QUEUE) {
        if (playbackQueue.isNotEmpty()) {
            item {
                SectionTitle("Fronta přehrávání", "Připrav si pořadí médií a přepínej mezi nimi bez nového výběru.")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${playbackQueue.size} položek",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                playbackQueue.clear()
                                queueCurrentIndex = -1
                            }) { Text("Vymazat frontu") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { playQueueItem(0) },
                                enabled = activeDevice != null && busyLabel == null,
                                modifier = Modifier.weight(1f)
                            ) { Text("Přehrát od začátku") }
                            OutlinedButton(
                                onClick = { playNextQueueItem() },
                                enabled = activeDevice != null && busyLabel == null && queueCurrentIndex < playbackQueue.lastIndex,
                                modifier = Modifier.weight(1f)
                            ) { Text("Další") }
                        }
                        playbackQueue.forEachIndexed { index, queuedFile ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (index == queueCurrentIndex)
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        StatusTag((index + 1).toString(), MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                queuedFile.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                if (index == queueCurrentIndex) "Právě vybráno k přehrávání" else
                                                    "${queuedFile.mimeType} · ${formatSize(queuedFile.sizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(
                                            onClick = { playQueueItem(index) },
                                            enabled = activeDevice != null && busyLabel == null,
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) { Text("Přehrát") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = { moveQueueItem(index, index - 1) },
                                            enabled = index > 0
                                        ) { Text("↑ Nahoru") }
                                        TextButton(
                                            onClick = { moveQueueItem(index, index + 1) },
                                            enabled = index < playbackQueue.lastIndex
                                        ) { Text("↓ Dolů") }
                                        Spacer(Modifier.weight(1f))
                                        TextButton(onClick = { removeFromQueue(index) }) { Text("Odebrat") }
                                    }
                                }
                            }
                        }
                        if (playingDevice == null && playingFile != null) {
                            Text(
                                "Přehrávání přes TV prohlížeč nelze z telefonu dálkově přepínat. Frontu můžeš připravit, ale pro ovládání Další/Předchozí použij DLNA režim.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            item {
                SectionTitle("Fronta přehrávání", "Zde najdeš média, která chceš přehrát za sebou.")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    EmptyState(
                        "Fronta je prázdná",
                        "Otevři galerii, vyber fotky nebo videa a přidej je do fronty."
                    )
                }
            }
        }

        item {
            SectionTitle(
                "Sdílená fronta",
                "Spoj několik Android telefonů přes stejnou Wi-Fi. Originální soubory zůstávají v telefonech odesílatelů."
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (sharedCredentials == null) {
                        Text(
                            "Jeden telefon založí skupinu. Ostatní se připojí pomocí HTTPS adresy, pozvánkového kódu a ověřeného SHA-256 otisku certifikátu hostitele.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = groupAddressInput,
                            onValueChange = { groupAddressInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Adresa hostitele") },
                            placeholder = { Text("https://192.168.1.20:49152") }
                        )
                        OutlinedTextField(
                            value = groupCodeInput,
                            onValueChange = { groupCodeInput = it.filter { ch -> ch.isLetterOrDigit() }.take(8).uppercase() },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Pozvánkový kód") },
                            placeholder = { Text("8 znaků") }
                        )
                        OutlinedTextField(
                            value = groupFingerprintInput,
                            onValueChange = {
                                groupFingerprintInput = it.filter { ch ->
                                    ch in '0'..'9' || ch.lowercaseChar() in 'a'..'f'
                                }.take(64).uppercase()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("SHA-256 otisk certifikátu hostitele") },
                            placeholder = { Text("64 hex znaků") },
                            supportingText = {
                                Text("Opiš otisk z hostitelského telefonu. Bez přesné shody se připojení odmítne.")
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { createSharedGroup() },
                                enabled = !sharedBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (sharedBusy) "Pracuji…" else "Založit skupinu")
                            }
                            OutlinedButton(
                                onClick = { joinSharedGroup() },
                                enabled = !sharedBusy && groupAddressInput.isNotBlank() && groupCodeInput.length == 8 && groupFingerprintInput.length == 64,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Připojit se")
                            }
                        }
                    } else {
                        val credentials = sharedCredentials!!
                        val snapshot = sharedSnapshot
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusTag(if (credentials.isHost) "HOSTITEL" else "PŘIPOJENO", MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { leaveSharedGroup() }) { Text("Odpojit") }
                        }
                        Text(
                            "Účastníci: ${snapshot?.participants?.size ?: 1} · Položky: ${snapshot?.entries?.size ?: 0}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (credentials.isHost) {
                            val connectedPhones = snapshot?.participants?.filterNot { it.isHost }.orEmpty()
                            Text("Připojené telefony", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            if (connectedPhones.isEmpty()) {
                                Text(
                                    "Zatím není připojený žádný další telefon.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                connectedPhones.forEach { participant ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(participant.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text("Připojený účastník", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(
                                            onClick = { participantPendingRemoval = participant },
                                            enabled = !sharedBusy
                                        ) { Text("Odebrat") }
                                    }
                                }
                            }
                        }
                        if (credentials.isHost) {
                            Text("Adresa: ${credentials.baseUrl}", style = MaterialTheme.typography.bodySmall)
                            Text("Pozvánkový kód: ${credentials.inviteCode}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("SHA-256 otisk certifikátu:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text(credentials.certificateFingerprint, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                onClick = {
                                    val clipboard = appContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(
                                        ClipData.newPlainText(
                                            "PureCast pozvánka",
                                            "${credentials.baseUrl}\n${credentials.inviteCode}\n${credentials.certificateFingerprint}"
                                        )
                                    )
                                    Toast.makeText(appContext, "Pozvánka zkopírována.", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Kopírovat pozvánku včetně otisku") }
                        } else {
                            Text(
                                "Přidávat položky může každý účastník. Přehrávání, odebírání a změnu pořadí řídí hostitel.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (snapshot?.entries.isNullOrEmpty()) {
                            EmptyState("Sdílená fronta je prázdná", "Vyber média v galerii a přidej je do sdílené fronty.")
                        } else {
                            snapshot?.entries?.forEachIndexed { index, entry ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (entry.id == snapshot.currentEntryId)
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            StatusTag((index + 1).toString(), MaterialTheme.colorScheme.secondary)
                                            Spacer(Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(entry.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${entry.senderName} · ${entry.mimeType} · ${formatSize(entry.sizeBytes)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (entry.id == snapshot.currentEntryId) {
                                                StatusTag("PŘEHRÁVÁ SE", MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        if (credentials.isHost) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                TextButton(
                                                    onClick = { playSharedEntry(entry) },
                                                    enabled = activeDevice != null && busyLabel == null && !sharedBusy
                                                ) { Text("Přehrát") }
                                                TextButton(onClick = { moveSharedEntry(index, index - 1) }, enabled = index > 0 && !sharedBusy) { Text("↑") }
                                                TextButton(onClick = { moveSharedEntry(index, index + 1) }, enabled = index < snapshot.entries.lastIndex && !sharedBusy) { Text("↓") }
                                                Spacer(Modifier.weight(1f))
                                                TextButton(onClick = { removeSharedEntry(entry) }, enabled = !sharedBusy) { Text("Odebrat") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (credentials.isHost && !snapshot?.entries.isNullOrEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { playPreviousSharedEntry() },
                                    enabled = activeDevice != null && busyLabel == null && !sharedBusy &&
                                        GroupQueueLogic.previousEntry(snapshot!!.entries, snapshot!!.currentEntryId) != null,
                                    modifier = Modifier.weight(1f)
                                ) { Text("Předchozí") }
                                OutlinedButton(
                                    onClick = { playNextSharedEntry() },
                                    enabled = activeDevice != null && busyLabel == null && !sharedBusy &&
                                        GroupQueueLogic.nextEntry(snapshot!!.entries, snapshot!!.currentEntryId) != null,
                                    modifier = Modifier.weight(1f)
                                ) { Text("Další") }
                            }
                        }
                    }
                    sharedSyncError?.let {
                        StatusMessage(it, true)
                    }
                    Text(
                        "Poznámka: oba telefony i televize musí být ve stejné neizolované Wi-Fi síti. Hostitelská aplikace musí zůstat spuštěná. Ovládání sdílené fronty mezi telefony je šifrováno TLS 1.2/1.3 a ověřuje certifikát hostitele pomocí SHA-256 otisku. Samotné streamování médií v místní síti používá přístupové tokeny přes HTTP.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        }

        if (selectedTab == PureCastTab.PLAYBACK) {
        if (playingTitle != null) {
            item {
                SectionTitle("Přehrávání", "Vyber režim přehrávání podle možností své televize.")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(playingTitle.orEmpty(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(playingDevice?.friendlyName ?: "Režim prohlížeče televize", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Živý přenos dat", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                StatusTag(
                                    if (transferStats.activeTransfers > 0) "PŘENÁŠÍ SE" else "BEZ AKTIVNÍHO PŘENOSU",
                                    if (transferStats.activeTransfers > 0) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Aktuální odesílání", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    formatTransferSpeed(transferStats.currentBytesPerSecond),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "Odesláno od spuštění serveru: ${formatSize(transferStats.totalBytesSent)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Současná spojení: ${transferStats.activeTransfers} · maximum: ${transferStats.peakConcurrentTransfers}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Dokončeno: ${transferStats.completedTransfers} · přerušeno: ${transferStats.interruptedTransfers}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Rychlost měří data předaná výstupu aplikace. Není to zaručená rychlost Wi-Fi ani potvrzení, že televize video dekóduje.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (playingDevice != null) {
                        if (playingSharedEntryId != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { playPreviousSharedEntry() },
                                    enabled = busyLabel == null && sharedSnapshot?.let {
                                        GroupQueueLogic.previousEntry(it.entries, playingSharedEntryId) != null
                                    } == true,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) { Text("Předchozí ve sdílené frontě") }
                                OutlinedButton(
                                    onClick = { playNextSharedEntry() },
                                    enabled = busyLabel == null && sharedSnapshot?.let {
                                        GroupQueueLogic.nextEntry(it.entries, playingSharedEntryId) != null
                                    } == true,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) { Text("Další ve sdílené frontě") }
                            }
                        } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { playPreviousQueueItem() },
                                enabled = busyLabel == null && queueCurrentIndex > 0,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Předchozí") }
                            OutlinedButton(
                                onClick = { playNextQueueItem() },
                                enabled = busyLabel == null && queueCurrentIndex < playbackQueue.lastIndex,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Další") }
                        }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { runPlaybackAction("Přehrávání pozastaveno.") { controller.pause(it) } },
                                enabled = busyLabel == null && !playbackHealth.isTransportUnresponsive && PlaybackControlAvailability.canPause(transportInfo?.state),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Pozastavit") }
                            OutlinedButton(
                                onClick = { runPlaybackAction("Pokračuji v přehrávání.") { controller.resume(it) } },
                                enabled = busyLabel == null && !playbackHealth.isTransportUnresponsive && PlaybackControlAvailability.canResume(transportInfo?.state),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Pokračovat") }
                            OutlinedButton(
                                onClick = {
                                    runPlaybackAction("Přehrávání zastaveno.") {
                                        controller.stop(it)
                                        if (sharedCredentials == null) PureCastPlaybackService.stop(appContext)
                                        playingFile = null
                                        playingTitle = null
                                        playingSharedEntryId = null
                                        playingDevice = null
                                        browserUrl = null
                                        transportInfo = null
                                        positionInfo = null
                                    }
                                },
                                enabled = busyLabel == null && !playbackHealth.isTransportUnresponsive && PlaybackControlAvailability.canStop(transportInfo?.state),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Zastavit") }
                        }
                        OutlinedButton(
                            onClick = {
                                runPlaybackAction(
                                    "Aktualizuji stav televize…",
                                    "Stav televize byl aktualizován."
                                ) {
                                    transportInfo = controller.getTransportInfo(it)
                                    playbackHealth = PlaybackConnectionHealthPolicy.transportSucceeded(playbackHealth)
                                    positionInfo = controller.getPositionInfo(it)
                                    playbackHealth = PlaybackConnectionHealthPolicy.positionSucceeded(playbackHealth)
                                    seekPreviewSeconds = positionInfo?.positionSeconds?.toFloat() ?: 0f
                                    isSeekingPlayback = false
                                }
                            },
                            enabled = busyLabel == null,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Aktualizovat stav teď") }
                        Text(
                            "Stav televize a čas videa se obnovují automaticky přibližně každé 3 sekundy.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        playbackHealth.warningMessage?.let { warning ->
                            StatusMessage(warning, error = true)
                        }
                        transportInfo?.let {
                            StatusMessage(
                                text = "Stav: ${it.state.replace('_', ' ')} · ${it.status}",
                                error = it.status != "OK" && it.status != "UNKNOWN"
                            )
                        }
                        positionInfo?.let { position ->
                            val duration = position.durationSeconds
                            if (duration != null && duration > 0L) {
                                val maxPosition = duration.toFloat().coerceAtLeast(1f)
                                Text(
                                    formatPlaybackTime(position.positionSeconds) + " / " + formatPlaybackTime(duration),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Slider(
                                    value = seekPreviewSeconds.coerceIn(0f, maxPosition),
                                    onValueChange = {
                                        seekPreviewSeconds = it
                                        isSeekingPlayback = true
                                    },
                                    valueRange = 0f..maxPosition,
                                    enabled = busyLabel == null && !playbackHealth.isPositionUnavailable,
                                    onValueChangeFinished = {
                                        isSeekingPlayback = false
                                        val target = seekPreviewSeconds.toLong().coerceIn(0L, duration)
                                        runPlaybackAction("Posouvám video na " + formatPlaybackTime(target)) {
                                            controller.seekToSeconds(it, target)
                                            positionInfo = positionInfo?.copy(positionSeconds = target)
                                        }
                                    }
                                )
                            } else {
                                Text(
                                    "Televize neposkytla délku ani pozici videa.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    PureCastPlaybackService.stop(appContext)
                                    playingFile = null
                                    playingTitle = null
                                    playingSharedEntryId = null
                                    playingDevice = null
                                    browserUrl = null
                                    transportInfo = null
                                    positionInfo = null
                                    status = "Přenos ukončen."
                                    isError = false
                                },
                                enabled = busyLabel == null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Ukončit přenos")
                            }
                        }
                        browserUrl?.let { url ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Záložní režim přes prohlížeč TV", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Pokud DLNA ovládání televize nefunguje, otevři na televizi webový prohlížeč a zadej tuto adresu:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                OutlinedButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                                        clipboard?.setPrimaryClip(ClipData.newPlainText("PureCast TV přehrávač", url))
                                        Toast.makeText(context, "Adresa zkopírována", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Zkopírovat adresu přehrávače") }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                SectionTitle("Přehrávání", "Tady najdeš stav přenosu a ovládání vybraného média.")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EmptyState(
                            "Zatím se nic nepřehrává",
                            "Nejprve vyber média a připoj televizi. Stav přenosu se zobrazí právě tady."
                        )
                        Button(
                            onClick = { selectedTab = PureCastTab.GALLERY },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Otevřít galerii") }
                    }
                }
            }
        }
        }

        if (selectedTab == PureCastTab.CONNECT) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Původní kvalita je priorita", fontWeight = FontWeight.SemiBold)
                    Text(
                        "PureCast neposílá soubory přes cloud a nepřevádí je. Televizor ale musí sám podporovat daný formát, kodek, rozlišení, FPS a HDR. Když ho nepodporuje, aplikace kvalitu potichu nesníží.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (selectedTab == PureCastTab.SETTINGS) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SectionTitle("Nastavení", "Uprav vzhled aplikace PureCast.")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Vzhled", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Zvol, jestli má PureCast sledovat nastavení telefonu, nebo používat pevné světlé či tmavé barvy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.selectableGroup()) {
                                AppearanceMode.entries.forEach { mode ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .selectable(
                                                selected = appearanceMode == mode,
                                                onClick = { onAppearanceModeChange(mode) },
                                                role = Role.RadioButton
                                            )
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = appearanceMode == mode, onClick = null)
                                        Text(mode.title, style = MaterialTheme.typography.bodyLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

}

private val mediaThumbnailDispatcher = Dispatchers.IO.limitedParallelism(1)

@Composable
private fun MediaGalleryTile(
    media: MediaFile,
    modifier: Modifier = Modifier,
    canPlayOnTv: Boolean,
    isBusy: Boolean,
    isQueued: Boolean,
    canAddToSharedQueue: Boolean,
    onPlay: () -> Unit,
    onPlayInBrowser: () -> Unit,
    onQueue: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit
) {
    var menuExpanded by remember(media.uri) { mutableStateOf(false) }
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box {
                MediaThumbnail(
                    media = media,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                )
                Box(modifier = Modifier.align(Alignment.TopStart).padding(7.dp)) {
                    StatusTag(
                        if (media.isVideo) "VIDEO" else "FOTO",
                        MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                media.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${media.mimeType.substringAfter('/', media.mimeType)} · ${formatSize(media.sizeBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Button(
                onClick = onPlay,
                enabled = !isBusy && media.isPlayableMedia,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
            ) {
                Text(if (canPlayOnTv) "Přehrát na TV" else "Připojit TV")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onQueue,
                    enabled = !isQueued && media.isPlayableMedia && !isBusy,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 3.dp)
                ) {
                    Text(if (isQueued) "Ve frontě" else "+ Fronta", maxLines = 1)
                }
                Box {
                    TextButton(
                        onClick = { menuExpanded = true },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 3.dp)
                    ) {
                        Text("Další")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Přehrát v prohlížeči TV") },
                            onClick = {
                                menuExpanded = false
                                onPlayInBrowser()
                            },
                            enabled = media.isPlayableMedia && !isBusy
                        )
                        if (canAddToSharedQueue) {
                            DropdownMenuItem(
                                text = { Text("Přidat do sdílené fronty") },
                                onClick = {
                                    menuExpanded = false
                                    onShare()
                                },
                                enabled = media.isPlayableMedia && !isBusy
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Odebrat z knihovny") },
                            onClick = {
                                menuExpanded = false
                                onRemove()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaThumbnail(media: MediaFile, modifier: Modifier = Modifier.size(82.dp)) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = media.uri) {
        value = withContext(mediaThumbnailDispatcher) {
            MediaThumbnailLoader.load(context, media)
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = media.displayName,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                if (media.isVideo) "VIDEO" else if (media.isImage) "FOTO" else "SOUBOR",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun HeaderTag(text: String) {
    Surface(color = Color.White.copy(alpha = 0.14f), shape = CircleShape) {
        Text(text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(modifier = Modifier.padding(start = 2.dp, bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (subtitle.isNotBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatusTag(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.12f), shape = CircleShape) {
        Text(text, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StatusMessage(text: String, error: Boolean) {
    val tint = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
    Surface(color = tint.copy(alpha = 0.09f), shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth()) {
        Text(text, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun EmptyState(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatPlaybackTime(seconds: Long?): String =
    seconds?.let(UpnpTime::formatSeconds) ?: "--:--:--"

private fun formatTransferSpeed(bytesPerSecond: Long): String {
    val megabits = bytesPerSecond.coerceAtLeast(0L) * 8.0 / 1_000_000.0
    val mebibytes = bytesPerSecond.coerceAtLeast(0L) / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f Mb/s · %.1f MiB/s", megabits, mebibytes)
}

private fun formatBitrate(bitsPerSecond: Long): String {
    val megabits = bitsPerSecond / 1_000_000.0
    return String.format(Locale.US, "%.1f Mbps", megabits)
}

private fun formatSize(bytes: Long?): String {
    if (bytes == null || bytes < 0L) return "Velikost neznámá"
    if (bytes < 1024L) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return String.format(Locale.getDefault(), "%.1f %s", value, units[unit])
}
