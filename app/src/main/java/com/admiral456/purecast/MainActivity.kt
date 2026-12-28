package com.admiral456.purecast

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.admiral456.purecast.device.ReceiverBrandClassifier
import com.admiral456.purecast.device.SenderDeviceInfo
import com.admiral456.purecast.dlna.DlnaController
import com.admiral456.purecast.dlna.DlnaPlaybackTargetPolicy
import com.admiral456.purecast.dlna.DlnaCompatibility
import com.admiral456.purecast.dlna.MediaCompatibility
import com.admiral456.purecast.dlna.DlnaDevice
import com.admiral456.purecast.dlna.SavedTvLogic
import com.admiral456.purecast.dlna.SavedTvStore
import com.admiral456.purecast.dlna.DlnaDiscovery
import com.admiral456.purecast.dlna.DlnaTransportInfo
import com.admiral456.purecast.dlna.DlnaPositionInfo
import com.admiral456.purecast.dlna.UpnpTime
import com.admiral456.purecast.webos.WebOsController
import com.admiral456.purecast.webos.WebOsTv
import com.admiral456.purecast.media.MediaFile
import com.admiral456.purecast.media.TvCompatibleVideoCopy
import com.admiral456.purecast.media.MediaInspector
import com.admiral456.purecast.media.AmbientPresentationPlan
import com.admiral456.purecast.media.MediaImportPolicy
import com.admiral456.purecast.media.MediaGalleryTile
import com.admiral456.purecast.media.MediaKindFilter
import com.admiral456.purecast.media.MediaLibraryFilter
import com.admiral456.purecast.media.MediaLibrarySort
import com.admiral456.purecast.media.MediaThumbnailLoader
import com.admiral456.purecast.media.MediaThumbnailPolicy
import com.admiral456.purecast.media.MediaStoreGallery
import com.admiral456.purecast.media.AmbientDisplayStyle
import com.admiral456.purecast.media.AmbientMediaMode
import com.admiral456.purecast.media.AmbientMediaModePolicy
import com.admiral456.purecast.media.AmbientVideoCompletionPolicy
import com.admiral456.purecast.media.PhotoCollageLayout
import com.admiral456.purecast.media.PhotoCollageRenderer
import com.admiral456.purecast.permissions.GalleryAccessPolicy
import com.admiral456.purecast.group.GroupQueueClient
import com.admiral456.purecast.group.GroupQueueCredentials
import com.admiral456.purecast.group.GroupQueueEntry
import com.admiral456.purecast.group.GroupQueueLogic
import com.admiral456.purecast.group.GroupQueueServer
import com.admiral456.purecast.group.GroupQueueSnapshot
import com.admiral456.purecast.playback.PlaybackQueueLogic
import com.admiral456.purecast.playback.PureCastPlaybackService
import com.admiral456.purecast.playback.PureCastRuntime
import com.admiral456.purecast.server.TvPairingResult
import com.admiral456.purecast.server.TvRemoteAction
import com.admiral456.purecast.server.TvPairingDeepLink
import com.admiral456.purecast.server.TvPairingLaunch
import com.admiral456.purecast.settings.AppearanceMode
import com.admiral456.purecast.settings.PureCastPreferences
import com.admiral456.purecast.update.PureCastUpdateInfo
import com.admiral456.purecast.update.PureCastUpdateManager
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_SELECTED_MEDIA = 150
private const val MAX_AMBIENT_STATUS_FAILURES = 4
private const val MAX_AMBIENT_VIDEO_START_POLLS = 12
private const val AMBIENT_STATUS_POLL_INTERVAL_MS = 1_500L

private enum class PureCastTab { GALLERY, TELEVISION, PLAYBACK, SHARED, SETTINGS }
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
    private var pairingLaunch by mutableStateOf<TvPairingLaunch?>(null)
    private var appearanceMode by mutableStateOf(AppearanceMode.SYSTEM)
    private val preferences by lazy { PureCastPreferences(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appearanceMode = preferences.appearanceMode()
        pairingLaunch = TvPairingDeepLink.parse(intent?.dataString)
        setContent {
            val useDarkColors = appearanceMode.usesDarkColors(isSystemInDarkTheme())
            MaterialTheme(colorScheme = if (useDarkColors) PureCastDark else PureCastLight) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    PureCastScreen(
                        initialPairing = pairingLaunch,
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pairingLaunch = TvPairingDeepLink.parse(intent.dataString)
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
    initialPairing: com.admiral456.purecast.server.TvPairingLaunch? = null,
    appearanceMode: AppearanceMode,
    onAppearanceModeChange: (AppearanceMode) -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val appVersion = remember(appContext) {
        runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Neznámá"
    }
    var selectedTab by remember { mutableStateOf(if (initialPairing == null) PureCastTab.GALLERY else PureCastTab.PLAYBACK) }
    val discovery = remember { DlnaDiscovery(appContext) }
    val controller = remember { DlnaController(appContext) }
    val webOsController = remember { WebOsController(appContext) }
    val senderInfo = remember { SenderDeviceInfo.current() }
    val dlnaMediaServer = remember { PureCastRuntime.getDlnaMediaServer(appContext) }
    var isDlnaLibrarySharing by remember { mutableStateOf(dlnaMediaServer.isRunning) }
    var dlnaLibraryBaseUrl by remember { mutableStateOf(dlnaMediaServer.baseUrl.orEmpty()) }

    var devices by remember { mutableStateOf<List<DlnaDevice>>(emptyList()) }
    var webOsDevices by remember { mutableStateOf<List<WebOsTv>>(emptyList()) }
    var selectedWebOsHost by remember { mutableStateOf<String?>(null) }
    val savedTvStore = remember { SavedTvStore(appContext) }
    var savedTvs by remember { mutableStateOf(savedTvStore.load()) }
    var selectedDeviceId by remember { mutableStateOf<String?>(null) }
    val selectedFiles = remember { mutableStateListOf<MediaFile>() }
    var tvCopySourceUri by remember { mutableStateOf<Uri?>(null) }
    var tvCopyProgress by remember { mutableStateOf(0) }
    val playbackQueue = remember { mutableStateListOf<MediaFile>() }
    var queueCurrentIndex by remember { mutableStateOf(-1) }
    var groupServer by remember { mutableStateOf<GroupQueueServer?>(null) }
    var sharedCredentials by remember { mutableStateOf<GroupQueueCredentials?>(null) }
    var sharedSnapshot by remember { mutableStateOf<GroupQueueSnapshot?>(null) }
    var groupAddressInput by remember { mutableStateOf("") }
    var groupCodeInput by remember { mutableStateOf("") }
    var groupFingerprintInput by remember { mutableStateOf("") }
    var sharedBusy by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<PureCastUpdateInfo?>(null) }
    var updateStatus by remember { mutableStateOf("Zkontroluj dostupnost stabilních aktualizací.") }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var pendingUpdateApk by remember { mutableStateOf<File?>(null) }
    var updateStatusIsError by remember { mutableStateOf(false) }
    var sharedSyncError by remember { mutableStateOf<String?>(null) }
    var mediaImportJob by remember { mutableStateOf<Job?>(null) }
    var mediaSearchQuery by remember { mutableStateOf("") }
    var mediaKindFilter by remember { mutableStateOf(MediaKindFilter.ALL) }
    var mediaSort by remember { mutableStateOf(MediaLibrarySort.NEWEST) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    val availableAlbums = MediaLibraryFilter.albums(selectedFiles)
    val photoCount = selectedFiles.count { it.isImage }
    val videoCount = selectedFiles.count { it.isVideo }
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
    var playingTitle by remember { mutableStateOf(initialPairing?.let { "TV prohlížeč – vzdálené ovládání" }) }
    var playingSharedEntryId by remember { mutableStateOf<String?>(null) }
    var browserUrl by remember { mutableStateOf<String?>(initialPairing?.browserUrl) }
    var browserPairingInput by remember { mutableStateOf(initialPairing?.code.orEmpty()) }
    var browserPairingError by remember { mutableStateOf<String?>(null) }
    var browserPaired by remember { mutableStateOf(false) }
    var transportInfo by remember { mutableStateOf<DlnaTransportInfo?>(null) }
    var positionInfo by remember { mutableStateOf<DlnaPositionInfo?>(null) }
    var seekPreviewSeconds by remember { mutableStateOf(0f) }
    var showAmbientDialog by remember { mutableStateOf(false) }
    var showCollageDialog by remember { mutableStateOf(false) }
    var ambientIntervalSeconds by remember { mutableStateOf(5f) }
    var ambientRepeat by remember { mutableStateOf(true) }
    var ambientShuffle by remember { mutableStateOf(false) }
    var ambientStyle by remember { mutableStateOf(AmbientDisplayStyle.MINIMAL) }
    var ambientMediaMode by remember { mutableStateOf(AmbientMediaMode.PHOTOS) }
    var ambientActive by remember { mutableStateOf(false) }
    var ambientPaused by remember { mutableStateOf(false) }
    var ambientJob by remember { mutableStateOf<Job?>(null) }
    var collageLayout by remember { mutableStateOf(PhotoCollageLayout.AUTO) }
    var generatedCollageFile by remember { mutableStateOf<File?>(null) }
    val currentAmbientJob by rememberUpdatedState(ambientJob)

    DisposableEffect(Unit) {
        onDispose { currentAmbientJob?.cancel() }
    }

    val activeDevice = devices.firstOrNull { it.id == selectedDeviceId }
    val selectedWebOsDevice = webOsDevices.firstOrNull { it.host == selectedWebOsHost }
    // A selected LG webOS endpoint must be paired with the MediaRenderer on the
    // same host. Never fall back to an unrelated DLNA device: that can make the
    // selected TV appear connected while playback is sent somewhere else.
    val directPlaybackDevice = DlnaPlaybackTargetPolicy.select(
        selectedWebOsHost = selectedWebOsDevice?.host,
        selectedDlnaDevice = activeDevice,
        discoveredDevices = devices
    )
    DisposableEffect(groupServer) {
        onDispose { groupServer?.close() }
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
                sharedSyncError = error.message ?: "Spojení se sdílenou frontou bylo přerušeno."
            }
            delay(2_000)
        }
    }

    fun importMediaUris(uris: List<Uri>, appendToLibrary: Boolean) {
        if (uris.isEmpty()) return

        // Apply the 150-item limit before querying Android's providers. OpenMultipleDocuments
        // can return hundreds of URIs even though the in-app library has a strict size cap.
        val existingUriKeys = if (appendToLibrary) {
            selectedFiles.map { it.uri.toString() }.toSet()
        } else {
            emptySet()
        }
        val importPlan = MediaImportPolicy.plan(
            selectedUriKeys = uris.map { it.toString() },
            existingUriKeys = existingUriKeys,
            currentItemCount = selectedFiles.size,
            maxItems = MAX_SELECTED_MEDIA,
            appendToLibrary = appendToLibrary
        )
        val allowedKeys = importPlan.acceptedUriKeys.toHashSet()
        val candidateUris = uris.distinctBy { it.toString() }
            .filter { it.toString() in allowedKeys }

        if (candidateUris.isEmpty()) {
            isError = importPlan.skippedByLimit > 0
            status = when {
                importPlan.skippedByLimit > 0 ->
                    "Knihovna už obsahuje maximum $MAX_SELECTED_MEDIA souborů."
                importPlan.alreadyPresentCount > 0 ->
                    "Vybrané obrázky a videa už v knihovně jsou."
                else -> "Nebyl vybrán žádný nový soubor."
            }
            return
        }

        mediaImportJob?.cancel()
        mediaImportJob = scope.launch {
            var readFailures = 0
            val importedFiles = withContext(Dispatchers.IO) {
                candidateUris.forEach { uri ->
                    currentCoroutineContext().ensureActive()
                    try {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: Exception) {
                        // Photo Picker and some providers grant temporary access only.
                    }
                }
                buildList {
                    for (uri in candidateUris) {
                        currentCoroutineContext().ensureActive()
                        val result = runCatching { MediaFile.fromUri(appContext, uri) }
                        if (result.isFailure) readFailures++
                        result.getOrNull()?.let(::add)
                    }
                }
            }
            val mediaFiles = importedFiles.filter { it.isPlayableMedia }
            val canReplaceCurrentLibrary = !appendToLibrary && mediaFiles.isNotEmpty()
            if (canReplaceCurrentLibrary) {
                selectedFiles.clear()
                selectedAlbum = null
            }

            val existingUris = selectedFiles.map { it.uri }.toSet()
            val availableSlots = (MAX_SELECTED_MEDIA - selectedFiles.size).coerceAtLeast(0)
            val uniqueFiles = mediaFiles.filterNot { it.uri in existingUris }
            val files = uniqueFiles.take(availableSlots)
            val skippedNonMedia = importedFiles.size - mediaFiles.size
            selectedFiles.addAll(files)
            mediaSearchQuery = ""
            mediaKindFilter = MediaKindFilter.ALL
            isError = importedFiles.isEmpty() || mediaFiles.isEmpty() ||
                (files.isEmpty() && availableSlots == 0)
            status = when {
                importedFiles.isEmpty() && readFailures > 0 ->
                    "Android nedokázal otevřít vybrané soubory. Zkontroluj jejich oprávnění nebo je vyber znovu."
                importedFiles.isEmpty() ->
                    "Vybrané soubory se nepodařilo načíst."
                mediaFiles.isEmpty() ->
                    "Výběr neobsahuje rozpoznané obrázky ani videa. Ostatní dokumenty PureCast nepřehrává."
                files.isEmpty() && availableSlots == 0 ->
                    "Knihovna už obsahuje maximum $MAX_SELECTED_MEDIA souborů."
                files.isEmpty() ->
                    "Vybrané obrázky a videa už v knihovně jsou."
                importPlan.skippedByLimit > 0 ->
                    "Přidáno ${files.size} médií. Dalších ${importPlan.skippedByLimit} položek bylo přeskočeno kvůli limitu $MAX_SELECTED_MEDIA."
                readFailures > 0 ->
                    "Přidáno ${files.size} médií. ${readFailures} vybraných souborů se nepodařilo otevřít."
                skippedNonMedia > 0 ->
                    "Načteno ${files.size} obrázků a videí. Ostatní dokumenty byly přeskočeny."
                else ->
                    "Načteno ${files.size} souborů. Náhledy se připravují; technické údaje načteš tlačítkem Info u položky."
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

    suspend fun playOnNow(device: DlnaDevice, file: MediaFile, waitForImageDelivery: Boolean = false): Boolean {
        val existingQueueIndex = playbackQueue.indexOfFirst { it.uri == file.uri }
        if (existingQueueIndex < 0) {
            playbackQueue.add(file)
            queueCurrentIndex = playbackQueue.lastIndex
        } else {
            queueCurrentIndex = existingQueueIndex
        }
        busyLabel = file.displayName
        isError = false
        var compatibilityNote = "Kompatibilitu formátu se nepodařilo ověřit."
        status = "Připravuji přímý přenos: ${file.displayName}"
        return try {
            val sinkProfiles = try {
                controller.getSinkProtocolInfo(device)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            compatibilityNote = when (DlnaCompatibility.evaluate(file.mimeType, sinkProfiles)) {
                MediaCompatibility.SUPPORTED_MIME_TYPE ->
                    "Televize deklaruje podporu MIME typu ${file.mimeType}; kodek, FPS a HDR tím nejsou ověřené."
                MediaCompatibility.MIME_TYPE_NOT_ADVERTISED ->
                    "Televize tento MIME typ neuvádí mezi podporovanými. Zkouším Direct Play bez převodu."
                MediaCompatibility.UNKNOWN ->
                    "Televize neposkytla seznam formátů; kompatibilita zůstává neověřená."
            }
            PureCastPlaybackService.start(appContext)
            val mediaServer = PureCastRuntime.getMediaServer(appContext)
            val streamUrl = withContext(Dispatchers.IO) {
                mediaServer.publish(file)
            }
            playingDevice = device
            playingFile = file
            playingTitle = file.displayName
            playingSharedEntryId = null
            browserUrl = PureCastRuntime.getMediaServer(appContext).browserPlayerUrl(streamUrl)
            browserPairingInput = ""
            browserPairingError = null
            browserPaired = false
            transportInfo = null
            positionInfo = null
            seekPreviewSeconds = 0f
            controller.play(device, streamUrl, file)
            if (waitForImageDelivery && file.isImage) {
                status = "Televizor načítá fotografii: ${file.displayName}"
                val delivered = mediaServer.awaitMediaDelivered(streamUrl)
                if (!delivered) {
                    isError = true
                    status = "Televizor nestáhl celou fotografii v časovém limitu. Prezentaci jsem zastavil, aby snímek nepřeskočil dříve, než se zobrazí."
                    return false
                }
            }
            status = "Příkaz k přehrání byl odeslán do ${device.friendlyName}. " + compatibilityNote
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            playingDevice = null
            playingFile = null
            playingTitle = null
            playingSharedEntryId = null
            isError = true
            status = (error.message ?: "Přehrávání se nepodařilo.") +
                " " + compatibilityNote + " Zkontroluj, zda má televizor povolené DLNA přehrávání."
            false
        } finally {
            busyLabel = null
        }
    }

    fun playOn(device: DlnaDevice, file: MediaFile) {
        if (ambientActive) {
            ambientJob?.cancel()
            ambientJob = null
            ambientActive = false
            ambientPaused = false
        }
        scope.launch { playOnNow(device, file) }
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

    fun stopAmbientMode() {
        val device = playingDevice
        val activeJob = ambientJob
        activeJob?.cancel()
        ambientJob = null
        ambientActive = false
        ambientPaused = false
        scope.launch {
            // Wait for any in-flight SetAVTransportURI/Play request to finish before
            // issuing Stop, otherwise a late Play can restart the presentation.
            activeJob?.join()
            if (device != null) {
                runCatching { controller.stop(device) }
            }
            PureCastPlaybackService.stop(appContext)
            playingDevice = null
            playingFile = null
            playingTitle = null
            browserUrl = null
            transportInfo = null
            positionInfo = null
            status = "Ambient prezentace byla ukončena."
        }
    }

    fun toggleAmbientPause() {
        val pauseNow = !ambientPaused
        ambientPaused = pauseNow
        val device = playingDevice
        if (device != null && playingFile?.isVideo == true) {
            scope.launch {
                try {
                    if (pauseNow) controller.pause(device) else controller.resume(device)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    isError = true
                    status = error.message ?: "Stav videa se nepodařilo změnit."
                }
            }
        }
        status = if (pauseNow) "Ambient prezentace pozastavena." else "Ambient prezentace pokračuje."
    }

    suspend fun waitForAmbientVideo(device: DlnaDevice, media: MediaFile): Boolean {
        // Read duration from the original local file. Older TV renderers may report
        // PLAYING but omit TrackDuration and never send a final STOPPED state.
        val localDurationMillis = withContext(Dispatchers.IO) {
            MediaInspector.inspect(appContext, media)?.durationMillis?.takeIf { it > 0L }
        }
        var playbackWasObserved = false
        var consecutiveFailures = 0
        var pollCount = 0
        var activeElapsedMillis = 0L
        var lastTick = SystemClock.elapsedRealtime()
        var nextPollAt = lastTick
        var latestState: String? = null
        status = "Přehrávám video v prezentaci: ${media.displayName}"

        while (true) {
            if (ambientPaused) {
                delay(200L)
                // Time spent paused must never count toward the video's duration.
                lastTick = SystemClock.elapsedRealtime()
                continue
            }

            delay(200L)
            val now = SystemClock.elapsedRealtime()
            activeElapsedMillis = AmbientPresentationPlan.accumulateActiveTime(
                currentMillis = activeElapsedMillis,
                elapsedSinceLastTickMillis = now - lastTick,
                isPaused = ambientPaused
            )
            lastTick = now

            if (now < nextPollAt) {
                if (AmbientVideoCompletionPolicy.isCompleteByLocalDuration(
                        activeElapsedMillis = activeElapsedMillis,
                        localDurationMillis = localDurationMillis,
                        playbackWasObserved = playbackWasObserved,
                        isPaused = ambientPaused
                    )
                ) {
                    status = "Video dokončeno podle délky originálního souboru."
                    return true
                }
                continue
            }
            nextPollAt = now + AMBIENT_STATUS_POLL_INTERVAL_MS
            pollCount += 1

            val position = try {
                controller.getPositionInfo(device)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val transport = if (pollCount % 2 == 1) {
                try {
                    controller.getTransportInfo(device)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }

            latestState = transport?.state?.trim()?.uppercase() ?: latestState
            if (AmbientVideoCompletionPolicy.hasObservedPlayback(
                    transportState = latestState,
                    positionSeconds = position?.positionSeconds
                )
            ) {
                playbackWasObserved = true
            }

            if (AmbientVideoCompletionPolicy.isComplete(
                    positionSeconds = position?.positionSeconds,
                    durationSeconds = position?.durationSeconds,
                    transportState = latestState,
                    playbackWasObserved = playbackWasObserved
                )
            ) {
                return true
            }

            if (AmbientVideoCompletionPolicy.isCompleteByLocalDuration(
                    activeElapsedMillis = activeElapsedMillis,
                    localDurationMillis = localDurationMillis,
                    playbackWasObserved = playbackWasObserved,
                    isPaused = ambientPaused
                )
            ) {
                status = "Video dokončeno podle délky originálního souboru."
                return true
            }

            if (position == null && transport == null) {
                consecutiveFailures += 1
            } else {
                consecutiveFailures = 0
            }
            if (consecutiveFailures >= MAX_AMBIENT_STATUS_FAILURES) {
                isError = true
                status = "Televizor neposkytuje stav ani délku videa. Automatické pokračování by mohlo video uříznout, proto prezentaci pozastavuji."
                return false
            }
            if (pollCount >= MAX_AMBIENT_VIDEO_START_POLLS &&
                !playbackWasObserved &&
                latestState != "TRANSITIONING" &&
                position?.positionSeconds == null
            ) {
                isError = true
                status = "Televizor nepotvrdil spuštění videa ani neposkytl jeho pozici. Zkontroluj podporu formátu; další položku automaticky nepřeskočím."
                return false
            }
        }
    }


    fun startAmbientOnDlna() {
        val media = selectedFiles.filter {
            AmbientMediaModePolicy.includes(it.isImage, it.isVideo, ambientMediaMode)
        }.take(MAX_SELECTED_MEDIA)
        val device = directPlaybackDevice
        if (media.isEmpty()) {
            isError = true
            status = "Ve zvoleném režimu nejsou žádné fotografie ani videa."
            return
        }
        if (device == null || busyLabel != null) {
            isError = true
            status = "Nejdříve vyber dostupný DLNA televizor."
            return
        }

        ambientJob?.cancel()
        ambientPaused = false
        ambientActive = true
        selectedTab = PureCastTab.PLAYBACK
        val intervalMillis = AmbientPresentationPlan.intervalMillis(ambientIntervalSeconds)
        val repeat = ambientRepeat
        val shuffle = ambientShuffle
        ambientJob = scope.launch {
            try {
                var order = AmbientPresentationPlan.initialOrder(media.size, shuffle)
                var position = 0
                while (true) {
                    while (ambientPaused) delay(200L)
                    val item = media[order[position]]
                    if (!playOnNow(device, item, waitForImageDelivery = item.isImage)) break

                    val completed = if (item.isVideo) {
                        waitForAmbientVideo(device, item)
                    } else {
                        var activeElapsedMillis = 0L
                        var lastTick = SystemClock.elapsedRealtime()
                        while (activeElapsedMillis < intervalMillis) {
                            delay(200L)
                            val now = SystemClock.elapsedRealtime()
                            activeElapsedMillis = AmbientPresentationPlan.accumulateActiveTime(
                                currentMillis = activeElapsedMillis,
                                elapsedSinceLastTickMillis = now - lastTick,
                                isPaused = ambientPaused
                            )
                            lastTick = now
                        }
                        true
                    }
                    if (!completed) break

                    val previousLastIndex = order.lastOrNull()
                    val nextPosition = AmbientPresentationPlan.nextPosition(
                        currentPosition = position,
                        orderSize = order.size,
                        repeat = repeat
                    ) ?: break
                    if (nextPosition == 0) {
                        order = AmbientPresentationPlan.nextOrder(
                            itemCount = media.size,
                            shuffle = shuffle,
                            previousLastIndex = previousLastIndex
                        )
                    }
                    position = nextPosition
                }
            } catch (_: CancellationException) {
                // User stopped the presentation or replaced it with another media action.
            } finally {
                ambientActive = false
                ambientPaused = false
                ambientJob = null
                if (!isError) status = "Automatická prezentace skončila."
            }
        }
        status = "Ambient Mode spuštěn. Fotografie se střídají podle intervalu; videa se přepnou po dokončení."
        isError = false
    }

    fun prepareAmbientBrowser() {
        val media = selectedFiles.filter {
            AmbientMediaModePolicy.includes(it.isImage, it.isVideo, ambientMediaMode)
        }.take(MAX_SELECTED_MEDIA)
        if (media.isEmpty() || busyLabel != null) {
            isError = true
            status = "Ve zvoleném režimu nejsou žádné fotografie ani videa."
            return
        }
        ambientJob?.cancel()
        ambientJob = null
        ambientActive = false
        ambientPaused = false
        scope.launch {
            busyLabel = "Ambient Mode"
            isError = false
            status = "Připravuji automatickou prezentaci pro televizní prohlížeč…"
            try {
                PureCastPlaybackService.start(appContext)
                val url = withContext(Dispatchers.IO) {
                    PureCastRuntime.getMediaServer(appContext).publishAmbientSlideshow(
                        media = media,
                        intervalSeconds = ambientIntervalSeconds.roundToInt().coerceIn(3, 60),
                        repeat = ambientRepeat,
                        shuffle = ambientShuffle,
                        style = ambientStyle.serverKey
                    )
                }
                browserUrl = url
                browserPairingInput = ""
                browserPairingError = null
                browserPaired = false
                playingDevice = null
                playingFile = null
                playingTitle = "Ambient Mode – automatická prezentace"
                playingSharedEntryId = null
                transportInfo = null
                positionInfo = null
                selectedTab = PureCastTab.PLAYBACK
                val targetTv = selectedWebOsDevice
                if (targetTv != null) {
                    status = if (webOsController.isPaired(targetTv)) {
                        "Otevírám Ambient Mode na ${targetTv.displayName}…"
                    } else {
                        "Na televizi potvrď první připojení PureCastu…"
                    }
                    webOsController.openBrowser(targetTv, url)
                    status = "Ambient Mode byl otevřen na ${targetTv.displayName}."
                } else {
                    status = "Automatická prezentace je připravena. Otevři zobrazený odkaz v prohlížeči televize."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                isError = true
                status = if (selectedWebOsDevice != null && browserUrl != null) {
                    "Automatické otevření LG televize selhalo: ${error.message ?: "neznámá chyba"} Odkaz prezentace zůstává připravený pro ruční otevření."
                } else {
                    error.message ?: "Ambient prezentaci pro televizní prohlížeč se nepodařilo připravit."
                }
            } finally {
                busyLabel = null
            }
        }
    }

    fun createPhotoCollage() {
        val photos = selectedFiles.filter { it.isImage }.take(collageLayout.maxPhotos)
        if (photos.size < 2) {
            isError = true
            status = "Pro vytvoření koláže vyber alespoň dvě fotografie."
            return
        }
        if (busyLabel != null) return
        scope.launch {
            busyLabel = "Vytvářím foto koláž…"
            isError = false
            status = "Vykresluji koláž z ${photos.size} fotografií…"
            var newCollage: MediaFile? = null
            try {
                val device = directPlaybackDevice
                if (device == null) {
                    isError = true
                    status = "Pro zobrazení koláže na celé obrazovce je potřeba přímý DLNA přijímač. Televizor teď nebyl nalezen jako DLNA zařízení; znovu ho vyhledej v části Televize."
                    return@launch
                }
                val collage = PhotoCollageRenderer.create(appContext, photos, collageLayout)
                newCollage = collage
                generatedCollageFile?.delete()
                generatedCollageFile = collage.uri.path?.let(::File)

                if (!playOnNow(device, collage)) {
                    status = "Koláž byla vytvořena, ale televizor ji odmítl přes DLNA. $status"
                    isError = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                newCollage?.uri?.path?.let(::File)?.delete()
                generatedCollageFile = null
                isError = true
                status = error.message ?: "Foto koláž se nepodařilo vytvořit."
            } finally {
                busyLabel = null
            }
        }
    }

    fun prepareBrowser(file: MediaFile) {
        // If a DLNA renderer is available, all normal playback stays on the native
        // TV player. The browser route is only an explicit fallback when DLNA is absent.
        directPlaybackDevice?.let { device ->
            playOn(device, file)
            return
        }
        ambientJob?.cancel()
        ambientJob = null
        ambientActive = false
        ambientPaused = false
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
                val playerUrl = PureCastRuntime.getMediaServer(appContext).browserPlayerUrl(streamUrl)
                browserUrl = playerUrl
                browserPairingInput = ""
                browserPairingError = null
                browserPaired = false
                playingDevice = null
                playingFile = file
                playingTitle = file.displayName
                playingSharedEntryId = null
                transportInfo = null
                positionInfo = null
                val targetTv = selectedWebOsDevice
                if (targetTv != null) {
                    status = if (webOsController.isPaired(targetTv)) {
                        "Otevírám PureCast na ${targetTv.displayName}…"
                    } else {
                        "Na televizi potvrď první připojení PureCastu…"
                    }
                    webOsController.openBrowser(targetTv, playerUrl)
                    status = "PureCast byl otevřen na ${targetTv.displayName}. Média se přehrávají v původní kvalitě."
                } else {
                    status = "Odkaz pro TV prohlížeč je připraven. Otevři jej přímo na televizi."
                }
            } catch (error: Exception) {
                isError = true
                status = if (selectedWebOsDevice != null && browserUrl != null) {
                    "Automatické otevření LG televize selhalo: ${error.message ?: "neznámá chyba"} Odkaz zůstává připravený pro ruční otevření."
                } else {
                    error.message ?: "Odkaz pro televizi se nepodařilo připravit."
                }
            } finally {
                busyLabel = null
            }
        }
    }

    fun pairBrowserSession() {
        val url = browserUrl ?: return
        if (browserPairingInput.length != 6) {
            browserPairingError = "Zadej šestimístný kód z obrazovky televizoru."
            return
        }
        scope.launch {
            browserPairingError = null
            try {
                val result = withContext(Dispatchers.IO) {
                    PureCastRuntime.getMediaServer(appContext).verifyBrowserPairing(url, browserPairingInput)
                }
                when (result) {
                    TvPairingResult.PAIRED, TvPairingResult.ALREADY_PAIRED -> {
                        browserPaired = true
                        browserPairingError = null
                        status = "Televizní prohlížeč je spárovaný. Můžeš ho ovládat z telefonu."
                    }
                    TvPairingResult.INVALID_CODE ->
                        browserPairingError = "Kód nesouhlasí. Zkontroluj číslice na televizoru."
                    TvPairingResult.EXPIRED ->
                        browserPairingError = "Kód vypršel. Znovu odešli video do televizoru a použij nový kód."
                    TvPairingResult.LOCKED ->
                        browserPairingError = "Příliš mnoho chybných pokusů. Vytvoř nový odkaz pro televizor."
                    TvPairingResult.NOT_FOUND ->
                        browserPairingError = "Párovací relace už není dostupná. Vytvoř nový odkaz."
                }
            } catch (error: Exception) {
                browserPairingError = error.message ?: "Párování televizoru se nezdařilo."
            }
        }
    }

    LaunchedEffect(initialPairing) {
        if (initialPairing != null) {
            selectedTab = PureCastTab.PLAYBACK
            browserUrl = initialPairing.browserUrl
            browserPairingInput = initialPairing.code
            browserPairingError = null
            browserPaired = false
            playingDevice = null
            playingFile = null
            playingSharedEntryId = null
            transportInfo = null
            positionInfo = null
            seekPreviewSeconds = 0f
            playingTitle = "TV prohlížeč – vzdálené ovládání"
            status = "QR kód načten. Ověřuji jednorázové párování televizoru…"
            pairBrowserSession()
        }
    }

    fun sendBrowserCommand(action: TvRemoteAction, positionSeconds: Long? = null) {
        val url = browserUrl ?: return
        scope.launch {
            try {
                val accepted = withContext(Dispatchers.IO) {
                    PureCastRuntime.getMediaServer(appContext).queueBrowserCommand(url, action, positionSeconds)
                }
                if (!accepted) {
                    browserPaired = false
                    browserPairingError = "Televizor už není spárovaný nebo je mimo síť."
                    status = "Ovládání TV není dostupné. Znovu spáruj televizní prohlížeč."
                } else {
                    status = when (action) {
                        TvRemoteAction.PLAY -> "Odeslán příkaz Přehrát."
                        TvRemoteAction.PAUSE -> "Odeslán příkaz Pozastavit."
                        TvRemoteAction.STOP -> "Odeslán příkaz Zastavit."
                        TvRemoteAction.SEEK -> "Odeslán příkaz pro posun videa."
                    }
                }
            } catch (error: Exception) {
                browserPairingError = error.message ?: "Příkaz se nepodařilo odeslat."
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

    fun runPlaybackAction(label: String, action: suspend (DlnaDevice) -> Unit) {
        val device = playingDevice ?: return
        scope.launch {
            busyLabel = label
            isError = false
            try {
                action(device)
                status = label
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

    if (showAmbientDialog) {
        val availablePhotoCount = selectedFiles.count { it.isImage }
        val availableVideoCount = selectedFiles.count { it.isVideo }
        val ambientMediaCount = selectedFiles.count {
            AmbientMediaModePolicy.includes(it.isImage, it.isVideo, ambientMediaMode)
        }
        AlertDialog(
            onDismissRequest = { showAmbientDialog = false },
            title = { Text("Ambient Mode") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Automatická prezentace fotografií a videí na televizoru.")
                    Text("V knihovně: $availablePhotoCount fotografií · $availableVideoCount videí")
                    Text("Co zařadit do prezentace", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AmbientMediaMode.values().toList()) { mode ->
                            FilterChip(
                                selected = ambientMediaMode == mode,
                                onClick = { ambientMediaMode = mode },
                                label = { Text(mode.title) }
                            )
                        }
                    }
                    Text("Vybráno do prezentace: $ambientMediaCount", style = MaterialTheme.typography.labelMedium)
                    if (ambientMediaMode != AmbientMediaMode.VIDEOS) {
                        Text("Doba zobrazení fotografie: ${ambientIntervalSeconds.roundToInt()} sekund", style = MaterialTheme.typography.labelLarge)
                        Slider(value = ambientIntervalSeconds, onValueChange = { ambientIntervalSeconds = it }, valueRange = 3f..60f, steps = 18)
                    } else {
                        Text(
                            "Video se přehraje celé a další položka začne až po jeho dokončení.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        if (directPlaybackDevice != null) {
                            "Fotografie a videa se odešlou přímo do nativního DLNA přehrávače televize. Webový prohlížeč se nepoužije."
                        } else {
                            "Pro prezentaci přes celou obrazovku nebyl nalezen DLNA přijímač této televize. Znovu vyhledej televizory; automatické otevření webového prohlížeče je vypnuté."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = ambientRepeat, onClick = { ambientRepeat = !ambientRepeat }, label = { Text("Opakovat") })
                        FilterChip(selected = ambientShuffle, onClick = { ambientShuffle = !ambientShuffle }, label = { Text("Náhodně") })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAmbientDialog = false
                        if (directPlaybackDevice != null) {
                            startAmbientOnDlna()
                        } else {
                            isError = true
                            status = "Nejdříve vyhledej DLNA přijímač televize. Prezentace se automaticky přes webový prohlížeč nespustí."
                        }
                    },
                    enabled = ambientMediaCount > 0 && busyLabel == null && directPlaybackDevice != null
                ) { Text("Spustit přes DLNA") }
            },
            dismissButton = { TextButton(onClick = { showAmbientDialog = false }) { Text("Zrušit") } }
        )
    }

    if (showCollageDialog) {
        val availablePhotoCount = selectedFiles.count { it.isImage }
        AlertDialog(
            onDismissRequest = { showCollageDialog = false },
            title = { Text("Foto koláž") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Vyber rozložení pro dvě až šest fotografií.")
                    Text("Ve výběru je $availablePhotoCount fotografií.")
                    Column(modifier = Modifier.selectableGroup()) {
                        PhotoCollageLayout.values()
                            .filter { availablePhotoCount >= it.minPhotos }
                            .forEach { layout ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .selectable(
                                            selected = collageLayout == layout,
                                            onClick = { collageLayout = layout },
                                            role = Role.RadioButton
                                        ).padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = collageLayout == layout, onClick = null)
                                    Column(modifier = Modifier.padding(start = 4.dp)) {
                                        Text(layout.title, style = MaterialTheme.typography.bodyMedium)
                                        Text("Použije až ${layout.maxPhotos} fotografií", style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                    }
                    Text(
                        "Výsledná koláž bude samostatný dočasný obrázek. Původní fotografie zůstanou beze změny.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showCollageDialog = false; createPhotoCollage() },
                    enabled = availablePhotoCount >= 2 && busyLabel == null) { Text("Vytvořit koláž") }
            },
            dismissButton = { TextButton(onClick = { showCollageDialog = false }) { Text("Zrušit") } }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
    fun installPreparedUpdate(apkFile: File) {
        if (!PureCastUpdateManager.canInstallPackages(appContext)) {
            updateStatus = "Nejdříve povol instalaci aplikací z PureCast v nastavení Androidu."
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(settingsIntent)
            return
        }
        runCatching { PureCastUpdateManager.launchInstaller(appContext, apkFile) }
            .onFailure {
                updateStatus = it.message ?: "Instalátor aktualizace se nepodařilo otevřít."
                updateStatusIsError = true
            }
    }

    fun checkForAppUpdates() {
        if (isCheckingUpdate || isDownloadingUpdate) return
        scope.launch {
            isCheckingUpdate = true
            updateStatusIsError = false
            updateStatus = "Kontroluji oficiální stabilní vydání…"
            try {
                val latest = withContext(Dispatchers.IO) {
                    PureCastUpdateManager.checkForUpdate(appContext.packageName, BuildConfig.VERSION_CODE)
                }
                updateInfo = latest
                updateStatus = if (latest == null) {
                    "Není dostupná novější oficiální stabilní verze."
                } else {
                    "Je dostupná verze ${latest.versionName}."
                }
            } catch (error: Exception) {
                updateStatus = error.message ?: "Kontrola aktualizací selhala."
                updateStatusIsError = true
            } finally {
                isCheckingUpdate = false
            }
        }
    }

    fun downloadAndInstallAppUpdate() {
        val update = updateInfo ?: return
        if (isCheckingUpdate || isDownloadingUpdate) return
        scope.launch {
            isDownloadingUpdate = true
            updateStatusIsError = false
            updateStatus = "Stahuji a ověřuji aktualizaci…"
            try {
                val apkFile = withContext(Dispatchers.IO) {
                    PureCastUpdateManager.downloadAndVerify(appContext, update)
                }
                pendingUpdateApk = apkFile
                updateStatus = "APK prošla kontrolou SHA-256, verze i podpisu. Připravuji instalaci…"
                installPreparedUpdate(apkFile)
            } catch (error: Exception) {
                updateStatus = error.message ?: "Stažení aktualizace selhalo."
                updateStatusIsError = true
            } finally {
                isDownloadingUpdate = false
            }
        }
    }
    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (selectedTab == PureCastTab.GALLERY) item {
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

        if (selectedTab == PureCastTab.TELEVISION) item {
            SectionTitle("Televize", "Přenášej originální soubory přes DLNA. PureCast umí také nabídnout knihovnu, kterou si TV sama prohlédne.")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sdílet knihovnu do TV", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Telefon bude fungovat jako DLNA MediaServer. Televize si sama zobrazí seznam fotografií a videí a vybraný originální soubor si stáhne přímo z telefonu. Bez cloudu, webového prohlížeče, zrcadlení a překódování.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Knihovna připravená ke sdílení: ${selectedFiles.count { it.isImage }} fotografií · ${selectedFiles.count { it.isVideo }} videí",
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (isDlnaLibrarySharing) {
                        StatusMessage(
                            text = "Sdílení je zapnuté. Síťová adresa: $dlnaLibraryBaseUrl",
                            error = false
                        )
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    busyLabel = "Zastavuji sdílení knihovny…"
                                    try {
                                        withContext(Dispatchers.IO) { dlnaMediaServer.stop() }
                                        isDlnaLibrarySharing = false
                                        dlnaLibraryBaseUrl = ""
                                        isError = false
                                        status = "Sdílení knihovny do TV bylo zastaveno."
                                    } catch (error: Exception) {
                                        isError = true
                                        status = error.message ?: "Sdílení knihovny se nepodařilo zastavit."
                                    } finally {
                                        busyLabel = null
                                    }
                                }
                            },
                            enabled = busyLabel == null,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Zastavit sdílení knihovny") }
                        OutlinedButton(
                            onClick = {
                                val dlnaReport = dlnaMediaServer.diagnosticsText()
                                val crashReport = PureCastCrashReport.read(appContext)
                                val report = buildString {
                                    append(dlnaReport)
                                    append("\n\n--- Poslední pád aplikace ---\n")
                                    append(
                                        crashReport
                                            ?: "Není uložený žádný zachycený pád Java/Kotlin. Pokud Android ukončil proces kvůli nedostatku paměti, tento záznam nemusí vzniknout."
                                    )
                                }
                                appContext.getSystemService(ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("PureCast DLNA a crash", report))
                                status = "Diagnostika DLNA a poslední pád aplikace jsou zkopírované."
                                isError = false
                            },
                            enabled = busyLabel == null,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Zkopírovat diagnostiku DLNA") }
                        Text(
                            "Diagnostika nyní obsahuje i poslední zachycenou chybu, pokud Android aplikaci ukončil výjimkou.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Button(
                            onClick = {
                                val librarySnapshot = selectedFiles.toList().filter { it.isPlayableMedia }
                                scope.launch {
                                    busyLabel = "Spouštím DLNA MediaServer…"
                                    isError = false
                                    try {
                                        PureCastPlaybackService.start(appContext)
                                        val address = withContext(Dispatchers.IO) {
                                            dlnaMediaServer.start(librarySnapshot)
                                        }
                                        dlnaLibraryBaseUrl = address
                                        isDlnaLibrarySharing = true
                                        status = "Knihovna je sdílena v místní síti. Na TV otevři Konektor zařízení → Chytrý telefon → Sdílení obsahu → Kabelová síť LAN / Wi-Fi."
                                    } catch (error: Exception) {
                                        isError = true
                                        status = error.message ?: "DLNA MediaServer se nepodařilo spustit."
                                    } finally {
                                        busyLabel = null
                                    }
                                }
                            },
                            enabled = selectedFiles.any { it.isPlayableMedia } && busyLabel == null,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (busyLabel == "Spouštím DLNA MediaServer…") {
                                CircularProgressIndicator(
                                    modifier = Modifier.width(18.dp).height(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Text("Spustit DLNA MediaServer")
                        }
                        Text(
                            "Na LG: Home → Konektor zařízení → Chytrý telefon → Sdílení obsahu → Kabelová síť LAN / Wi-Fi. Pokud jsi do PureCast ještě nenačetl galerii, nejdříve ji načti na kartě Fotky a videa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PureCastCrashReport.read(appContext)?.let { previousCrash ->
                            OutlinedButton(
                                onClick = {
                                    appContext.getSystemService(ClipboardManager::class.java)
                                        .setPrimaryClip(
                                            ClipData.newPlainText(
                                                "PureCast poslední pád",
                                                previousCrash
                                            )
                                        )
                                    status = "Záznam posledního pádu PureCast je zkopírovaný."
                                    isError = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) { Text("Zkopírovat záznam posledního pádu") }
                        }
                    }
                }
            }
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
                                status = "Vyhledávám DLNA / UPnP MediaRenderer…"
                                try {
                                    // Primary discovery is DLNA-only. webOS is an explicit fallback.
                                    val dlnaResult = runCatching { discovery.discover() }
                                    val found = dlnaResult.getOrDefault(emptyList())
                                    savedTvs = SavedTvLogic.refreshProfiles(savedTvs, found)
                                    savedTvStore.save(savedTvs)
                                    devices = found
                                    webOsDevices = emptyList()
                                    selectedWebOsHost = null
                                    selectedDeviceId = SavedTvLogic.preferredDeviceId(
                                        selectedDeviceId,
                                        found,
                                        savedTvs
                                    )
                                    val warning = dlnaResult.exceptionOrNull()?.message
                                    isError = found.isEmpty()
                                    val scanSummary = if (found.isNotEmpty()) {
                                        "Nalezeno ${found.size} DLNA / UPnP MediaRenderer zařízení. Přehrávání používá přímé DLNA."
                                    } else {
                                        "DLNA / UPnP zatím nenašlo žádný MediaRenderer. Zkontroluj, že je televize zapnutá, obě zařízení jsou ve stejné místní Wi-Fi a TV má povolené DLNA přehrávání. LG webOS lze vyhledat zvlášť jako záložní možnost."
                                    }
                                    status = if (warning == null) scanSummary
                                    else scanSummary + "\nChyba DLNA vyhledávání: " + warning
                                } catch (error: Exception) {
                                    isError = true
                                    status = error.message ?: "Vyhledávání DLNA televizorů selhalo."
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
                            Text("Vyhledat DLNA televizory")
                        }
                    }

                    StatusMessage(text = status, error = isError)
                    if (savedTvs.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Moje televizory",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            savedTvs.forEach { saved ->
                                val liveDevice = devices.firstOrNull { it.udn == saved.udn }
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (liveDevice != null)
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(saved.friendlyName, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                listOfNotNull(saved.manufacturer, saved.modelName)
                                                    .filter { it.isNotBlank() }.distinct().joinToString(" · ")
                                                    .ifBlank { "Uložený UPnP televizor" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                if (liveDevice == null) "Teď nenalezen – zkus znovu vyhledat"
                                                else if (liveDevice.id == selectedDeviceId) "Připojený · vybraný"
                                                else "Připojený v této síti",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (liveDevice == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        if (liveDevice != null && liveDevice.id != selectedDeviceId) {
                                            TextButton(onClick = { selectedWebOsHost = null; selectedDeviceId = liveDevice.id }) { Text("Vybrat") }
                                        }
                                        TextButton(onClick = {
                                            savedTvs = savedTvs.filterNot { it.udn == saved.udn }
                                            savedTvStore.save(savedTvs)
                                        }) { Text("Odebrat") }
                                    }
                                }
                            }
                        }
                    }
                    Text("DLNA / UPnP přehrávače", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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
                                            TextButton(onClick = {
                                            selectedWebOsHost = null
                                            selectedDeviceId = device.id
                                        }) { Text("Vybrat") }
                                        }
                                    }
                                    Text(
                                        "${receiverBrand.displayName} · ${receiverBrand.platformName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text("UPnP AVTransport · Direct Play", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    if (device.udn != null) {
                                        val isSaved = savedTvs.any { it.udn == device.udn }
                                        TextButton(
                                            onClick = {
                                                savedTvs = SavedTvLogic.toggle(savedTvs, device)
                                                savedTvStore.save(savedTvs)
                                            },
                                            modifier = Modifier.align(Alignment.End)
                                        ) {
                                            Text(if (isSaved) "★ Uložený televizor" else "☆ Uložit televizor")
                                        }
                                    } else {
                                        Text(
                                            "Toto zařízení neposkytuje stabilní ID, proto ho nelze uložit do seznamu.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else if (savedTvs.isNotEmpty()) {
                        Text(
                            "Uložené televizory jsou v seznamu výše. Vyhledej síť znovu, až budou zapnuté a připojené k Wi-Fi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isScanning = true
                                isError = false
                                status = "Vyhledávám LG webOS jako záložní možnost…"
                                try {
                                    val result = runCatching { webOsController.discover() }
                                    webOsDevices = result.getOrDefault(emptyList())
                                    selectedWebOsHost = null
                                    isError = webOsDevices.isEmpty()
                                    val summary = if (webOsDevices.isEmpty()) {
                                        "LG webOS nebylo nalezeno. Hlavní cestou zůstává DLNA / UPnP."
                                    } else {
                                        "Nalezeno ${webOsDevices.size} LG webOS zařízení jako záložní cesta. Pokud má stejná televize také DLNA MediaRenderer, PureCast použije DLNA."
                                    }
                                    status = result.exceptionOrNull()?.message?.let { summary + "\nChyba webOS vyhledávání: " + it } ?: summary
                                } finally {
                                    isScanning = false
                                }
                            }
                        },
                        enabled = !isScanning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Vyhledat LG webOS jako záložní možnost") }
                    if (webOsDevices.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("LG webOS – záložní možnost", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Tato cesta nepředstavuje DLNA přehrávání. Pokud je na stejné televizi dostupný DLNA MediaRenderer, PureCast použije přednostně DLNA; webOS prohlížeč je jen záloha.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            webOsDevices.forEach { tv ->
                                val selected = selectedWebOsHost == tv.host
                                val paired = webOsController.isPaired(tv)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(tv.displayName, fontWeight = FontWeight.SemiBold)
                                            Text(tv.host, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                if (paired) "Spárováno · záložní webOS přístup" else "Při prvním použití může TV vyžadovat potvrzení",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        if (selected) StatusTag("Záložní cíl", MaterialTheme.colorScheme.primary)
                                        else TextButton(onClick = {
                                            selectedWebOsHost = tv.host
                                            selectedDeviceId = devices.firstOrNull { device ->
                                                Uri.parse(device.location).host?.equals(tv.host, ignoreCase = true) == true
                                            }?.id
                                        }) { Text("Použít zálohu") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedTab == PureCastTab.GALLERY) item {
            SectionTitle("Fotky a videa", "Vyber originální soubory z telefonu. PureCast je nebude převádět.")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Přístup k galerii", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    StatusMessage(
                        text = galleryAccess.label,
                        error = !galleryAccess.hasAnyAccess
                    )
                    Text(
                        when (galleryAccess.kind) {
                            com.admiral456.purecast.permissions.GalleryAccessKind.FULL ->
                                "PureCast může zobrazit fotky a videa z galerie."
                            com.admiral456.purecast.permissions.GalleryAccessKind.SELECTED ->
                                "Android zpřístupní pouze fotky a videa, které jsi vybral. Přístup můžeš kdykoliv změnit."
                            com.admiral456.purecast.permissions.GalleryAccessKind.IMAGES_ONLY ->
                                "Přístup je povolen pouze k fotografiím."
                            com.admiral456.purecast.permissions.GalleryAccessKind.VIDEOS_ONLY ->
                                "Přístup je povolen pouze k videím."
                            com.admiral456.purecast.permissions.GalleryAccessKind.NONE ->
                                "Povol přístup, aby PureCast mohl nabídnout obsah galerie. Bez něj můžeš dál vybírat jednotlivé soubory ručně."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showGalleryAccessExplanation = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Text(if (galleryAccess.hasAnyAccess) "Změnit přístup" else "Povolit přístup")
                        }
                        OutlinedButton(
                            onClick = { openGalleryAppSettings() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Text("Nastavení")
                        }
                    }
                    Button(
                        onClick = { loadDeviceGallery() },
                        enabled = galleryAccess.hasAnyAccess && !isLoadingDeviceGallery,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isLoadingDeviceGallery) {
                            CircularProgressIndicator(
                                modifier = Modifier.width(18.dp).height(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Načítám galerii…")
                        } else {
                            Text("Načíst fotky a videa z galerie")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("＋  Vybrat fotky a videa")
                    }
                    OutlinedButton(
                        onClick = {
                            documentPicker.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("＋  Procházet soubory a další formáty")
                    }
                    Text(
                        "Rozpoznáváme JPG/JPEG, PNG, GIF, WebP, HEIC/HEIF, AVIF, JPEG XL, TIFF, BMP, SVG, JPEG 2000, RAW, FITS, OpenEXR, DDS a KTX. Náhled závisí na Androidu a zobrazení na podpoře televize; originál nijak neupravujeme.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Mediální knihovna", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        StatusTag("${selectedFiles.size} / $MAX_SELECTED_MEDIA", MaterialTheme.colorScheme.secondary)
                    }
                    if (selectedFiles.isEmpty()) {
                        EmptyState(
                            "Galerie je zatím prázdná",
                            "Načti obsah telefonu nebo vyber fotky a videa. Původní soubory zůstanou beze změny."
                        )
                    } else {
                        OutlinedTextField(
                            value = mediaSearchQuery,
                            onValueChange = { mediaSearchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Hledat v galerii") },
                            placeholder = { Text("Název fotografie nebo videa") }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            FilterChip(
                                selected = mediaKindFilter == MediaKindFilter.ALL,
                                onClick = { mediaKindFilter = MediaKindFilter.ALL },
                                modifier = Modifier.weight(1f),
                                label = { Text("Vše ${selectedFiles.size}", maxLines = 1) }
                            )
                            FilterChip(
                                selected = mediaKindFilter == MediaKindFilter.PHOTOS,
                                onClick = { mediaKindFilter = MediaKindFilter.PHOTOS },
                                modifier = Modifier.weight(1f),
                                label = { Text("Fotky $photoCount", maxLines = 1) }
                            )
                            FilterChip(
                                selected = mediaKindFilter == MediaKindFilter.VIDEOS,
                                onClick = { mediaKindFilter = MediaKindFilter.VIDEOS },
                                modifier = Modifier.weight(1f),
                                label = { Text("Videa $videoCount", maxLines = 1) }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Seřadit:", style = MaterialTheme.typography.labelLarge)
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
                                "${visibleFiles.size} z ${selectedFiles.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (availableAlbums.isNotEmpty()) {
                            Text("Alba", style = MaterialTheme.typography.labelLarge)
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
                        if (visibleFiles.isEmpty()) {
                            val filterLabel = when (mediaKindFilter) {
                                MediaKindFilter.ALL -> "žádná média"
                                MediaKindFilter.PHOTOS -> "žádné fotografie"
                                MediaKindFilter.VIDEOS -> "žádná videa"
                            }
                            EmptyState(
                                "Nenalezeno: $filterLabel",
                                if (mediaSearchQuery.isBlank()) {
                                    "Změň typ média nebo vyber jiné album."
                                } else {
                                    "Zkus upravit hledaný název nebo přepnout na jiný typ média."
                                }
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 148.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(max = 680.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                gridItems(visibleFiles, key = { it.uri.toString() }) { file ->
                                    val isQueued = playbackQueue.any { it.uri == file.uri }
                                    MediaGalleryTile(
                                        file = file,
                                        sizeLabel = formatSize(file.sizeBytes),
                                        isBusy = busyLabel == file.displayName,
                                        isQueued = isQueued,
                                        canPlayDlna = directPlaybackDevice != null && busyLabel == null && tvCopySourceUri == null && file.isPlayableMedia,
                                        canPlayBrowser = directPlaybackDevice == null && busyLabel == null && tvCopySourceUri == null && file.isPlayableMedia,
                                        canAddToQueue = file.isPlayableMedia && !isQueued && tvCopySourceUri == null,
                                        hasSharedQueue = sharedCredentials != null,
                                        canAddToSharedQueue = sharedCredentials != null && !sharedBusy && tvCopySourceUri == null && file.isPlayableMedia,
                                        canCreateTvCopy = file.isVideo && tvCopySourceUri == null && busyLabel == null,
                                        isCreatingTvCopy = tvCopySourceUri == file.uri,
                                        tvCopyProgress = if (tvCopySourceUri == file.uri) tvCopyProgress else 0,
                                        onCreateTvCopy = {
                                            if (tvCopySourceUri == null && file.isVideo) {
                                                tvCopySourceUri = file.uri
                                                tvCopyProgress = 0
                                                isError = false
                                                status = "Připravuji kompatibilní kopii pro LG TV…"
                                                scope.launch {
                                                    try {
                                                        val compatibleCopy = TvCompatibleVideoCopy.create(appContext, file) { progress ->
                                                            tvCopyProgress = progress
                                                        }
                                                        if (selectedFiles.none { it.uri == compatibleCopy.uri }) {
                                                            selectedFiles.add(compatibleCopy)
                                                        }
                                                        isError = false
                                                        status = "Kompatibilní kopie uložena: ${compatibleCopy.displayName}. Originální video zůstalo beze změny."
                                                    } catch (cancelled: CancellationException) {
                                                        throw cancelled
                                                    } catch (error: Exception) {
                                                        isError = true
                                                        status = error.message ?: "Kompatibilní kopii videa se nepodařilo vytvořit."
                                                    } finally {
                                                        tvCopySourceUri = null
                                                        tvCopyProgress = 0
                                                    }
                                                }
                                            }
                                        },
                                        onRemove = {
                                            selectedFiles.remove(file)
                                            val queuedIndex = playbackQueue.indexOfFirst { it.uri == file.uri }
                                            if (queuedIndex >= 0) removeFromQueue(queuedIndex)
                                        },
                                        onPlayDlna = {
                                             val device = directPlaybackDevice
                                             if (device == null) {
                                                 isError = true
                                                 status = "Nejdříve vyber nebo vyhledej televizor podporující DLNA."
                                            } else {
                                                playOn(device, file)
                                            }
                                        },
                                        onPlayBrowser = { prepareBrowser(file) },
                                        onAddToQueue = { addToQueue(file) },
                                        onAddToSharedQueue = { addToSharedQueue(file) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedTab == PureCastTab.GALLERY) item {
            SectionTitle("Zážitky na televizoru", "Proměň fotografie a videa v automatickou prezentaci nebo vytvoř foto koláž.")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ambient Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Automaticky střídej fotografie a přehrávej videa až do jejich konce. Můžeš použít jen jeden typ médií nebo jejich kombinaci.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Fotografie: ${selectedFiles.count { it.isImage }} · Videa: ${selectedFiles.count { it.isVideo }}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = { showAmbientDialog = true },
                            enabled = selectedFiles.any { it.isPlayableMedia } && busyLabel == null && !ambientActive,
                            modifier = Modifier.weight(1f)) { Text("Prezentace") }
                        OutlinedButton(onClick = { showCollageDialog = true },
                            enabled = selectedFiles.count { it.isImage } >= 2 && busyLabel == null && !ambientActive,
                            modifier = Modifier.weight(1f)) { Text("Foto koláž") }
                    }
                    if (ambientActive) {
                        StatusMessage(
                            if (ambientPaused) "Ambient prezentace je pozastavená." else "Fotky: ${ambientIntervalSeconds.roundToInt()} s · videa: celé přehrání",
                            error = false
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { toggleAmbientPause() }, modifier = Modifier.weight(1f)) {
                                Text(if (ambientPaused) "Pokračovat" else "Pozastavit")
                            }
                            Button(onClick = { stopAmbientMode() }, modifier = Modifier.weight(1f)) { Text("Ukončit") }
                        }
                    }
                }
            }
        }

        if (selectedTab == PureCastTab.PLAYBACK && playbackQueue.isNotEmpty()) {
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
        }

        if (selectedTab == PureCastTab.PLAYBACK && playbackQueue.isEmpty() && playingTitle == null) {
            item { EmptyState("Zatím nic nepřehráváš", "Přidej fotografie nebo videa do fronty v galerii.") }
        }

        if (selectedTab == PureCastTab.SHARED) item {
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
                            "Jeden telefon založí zabezpečenou skupinu přes HTTPS. Pro připojení je nutná adresa, pozvánkový kód a ověření SHA-256 otisku certifikátu hostitele.",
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
                            onValueChange = { groupFingerprintInput = it.filter { ch -> ch.isLetterOrDigit() || ch == ':' }.take(95) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("SHA-256 otisk certifikátu hostitele") },
                            placeholder = { Text("AA:BB:CC:…") }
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
                                enabled = !sharedBusy && groupAddressInput.isNotBlank() &&
                                    groupCodeInput.length == 8 && groupFingerprintInput.isNotBlank(),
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
                            Text("Adresa: ${credentials.baseUrl}", style = MaterialTheme.typography.bodySmall)
                            Text("Pozvánkový kód: ${credentials.inviteCode}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "SHA-256 otisk certifikátu: ${credentials.certificateFingerprint}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                onClick = {
                                    val clipboard = appContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(
                                        ClipData.newPlainText(
                                            "PureCast zabezpečená pozvánka",
                                            "${credentials.baseUrl}\n${credentials.inviteCode}\n${credentials.certificateFingerprint}"
                                        )
                                    )
                                    Toast.makeText(appContext, "Pozvánka zkopírována.", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Kopírovat adresu a kód") }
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
                        "Poznámka: oba telefony i televize musí být ve stejné neizolované Wi-Fi síti. Hostitelská aplikace musí zůstat spuštěná. Přenos je pouze v místní síti a nepoužívá šifrování TLS.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (selectedTab == PureCastTab.PLAYBACK && playingTitle != null) {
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
                        if (ambientActive) {
                            StatusMessage(
                                if (ambientPaused) "Ambient prezentace je pozastavená." else "Ambient prezentace automaticky střídá fotografie.",
                                error = false
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = { toggleAmbientPause() }, modifier = Modifier.weight(1f)) {
                                    Text(if (ambientPaused) "Pokračovat" else "Pozastavit")
                                }
                                Button(onClick = { stopAmbientMode() }, modifier = Modifier.weight(1f)) {
                                    Text("Ukončit prezentaci")
                                }
                            }
                        }
                        if (playingDevice != null) {
                        if (playingSharedEntryId != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { playPreviousSharedEntry() },
                                    enabled = busyLabel == null && !ambientActive && sharedSnapshot?.let {
                                        GroupQueueLogic.previousEntry(it.entries, playingSharedEntryId) != null
                                    } == true,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) { Text("Předchozí ve sdílené frontě") }
                                OutlinedButton(
                                    onClick = { playNextSharedEntry() },
                                    enabled = busyLabel == null && !ambientActive && sharedSnapshot?.let {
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
                                enabled = busyLabel == null && !ambientActive && queueCurrentIndex > 0,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Předchozí") }
                            OutlinedButton(
                                onClick = { playNextQueueItem() },
                                enabled = busyLabel == null && !ambientActive && queueCurrentIndex < playbackQueue.lastIndex,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Další") }
                        }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { runPlaybackAction("Přehrávání pozastaveno.") { controller.pause(it) } },
                                enabled = busyLabel == null && !ambientActive,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Pozastavit") }
                            OutlinedButton(
                                onClick = { runPlaybackAction("Pokračuji v přehrávání.") { controller.resume(it) } },
                                enabled = busyLabel == null && !ambientActive,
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
                                enabled = busyLabel == null && !ambientActive,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Zastavit") }
                        }
                        OutlinedButton(
                            onClick = {
                                runPlaybackAction("Stahuji stav z televize…") {
                                    transportInfo = controller.getTransportInfo(it)
                                    positionInfo = controller.getPositionInfo(it)
                                    seekPreviewSeconds = positionInfo?.positionSeconds?.toFloat() ?: 0f
                                    status = "Stav televize byl aktualizován."
                                }
                            },
                            enabled = busyLabel == null && !ambientActive,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Obnovit stav přehrávání") }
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
                                    onValueChange = { seekPreviewSeconds = it },
                                    valueRange = 0f..maxPosition,
                                    enabled = busyLabel == null && !ambientActive,
                                    onValueChangeFinished = {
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
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Připojení televizoru", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (playingTitle?.startsWith("Ambient Mode") == true) {
                                        "Otevři odkaz přímo v internetovém prohlížeči televizoru. Fotografie se budou střídat a videa se přehrají do konce."
                                    } else {
                                        "Otevři odkaz v prohlížeči televize. U videa můžeš naskenovat QR kód fotoaparátem telefonu nebo ručně zadat jednorázový kód."
                                    },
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
                                if (playingFile?.isVideo == true || initialPairing != null) {
                                    if (!browserPaired) {
                                        OutlinedTextField(
                                            value = browserPairingInput,
                                            onValueChange = { value ->
                                                browserPairingInput = value.filter(Char::isDigit).take(6)
                                                browserPairingError = null
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            label = { Text("Kód z televizoru") },
                                            placeholder = { Text("000000") },
                                            supportingText = {
                                                Text(browserPairingError ?: "Kód je jednorázový a platí 5 minut.")
                                            },
                                            isError = browserPairingError != null
                                        )
                                        Button(
                                            onClick = { pairBrowserSession() },
                                            enabled = browserPairingInput.length == 6,
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("Spárovat televizor") }
                                    } else {
                                        StatusMessage("Televizor je spárovaný a připojený přes Wi-Fi.", error = false)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(
                                                onClick = { sendBrowserCommand(TvRemoteAction.PLAY) },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Přehrát") }
                                            OutlinedButton(
                                                onClick = { sendBrowserCommand(TvRemoteAction.PAUSE) },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Pauza") }
                                            OutlinedButton(
                                                onClick = { sendBrowserCommand(TvRemoteAction.STOP) },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Stop") }
                                        }
                                        Text(
                                            "Ovládání funguje, když je TV prohlížeč otevřený a obě zařízení jsou ve stejné Wi-Fi síti.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    browserPairingError?.let { StatusMessage(it, error = true) }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedTab == PureCastTab.GALLERY) item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Originál zůstává nedotčený", fontWeight = FontWeight.SemiBold)
                    Text(
                        "PureCast posílá originály bez automatické komprese. Když televizor nezvládne kodek nebo FPS, můžeš u videa ručně vytvořit samostatnou kompatibilní kopii pro TV. Původní soubor se nikdy nepřepisuje.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (selectedTab == PureCastTab.SETTINGS) item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Nastavení", "Uprav vzhled a zkontroluj informace o aplikaci.")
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

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Přístup ke galerii", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            galleryAccess.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Povolení můžeš kdykoli změnit v nastavení Androidu. Systémový výběr fotek a správce souborů zůstávají dostupné i bez přístupu k celé galerii.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { openGalleryAppSettings() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Otevřít oprávnění aplikace") }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("O aplikaci", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("PureCast · verze $appVersion", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Média se přenášejí přímo přes místní Wi-Fi. PureCast je automaticky nekomprimuje ani nepřevádí.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Aktualizace PureCast", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "PureCast instaluje pouze oficiální APK. Před instalací kontroluje zdroj, SHA-256, identitu aplikace, verzi a shodu podpisového certifikátu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            updateStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        updateInfo?.let { available ->
                            Text("Verze ${available.versionName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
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
                                enabled = !isCheckingUpdate && !isDownloadingUpdate,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (isDownloadingUpdate) "Stahuji a ověřuji…" else "Stáhnout a nainstalovat") }
                        }
                        if (pendingUpdateApk != null && !isDownloadingUpdate) {
                            OutlinedButton(
                                onClick = { pendingUpdateApk?.let { installPreparedUpdate(it) } },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Pokračovat v instalaci") }
                        }
                        OutlinedButton(
                            onClick = { checkForAppUpdates() },
                            enabled = !isCheckingUpdate && !isDownloadingUpdate,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Zkontrolovat aktualizace") }
                    }
                }
            }
        }
    }
    NavigationBar {
        NavigationBarItem(
            selected = selectedTab == PureCastTab.GALLERY,
            onClick = { selectedTab = PureCastTab.GALLERY },
            icon = { Text("▦") },
            label = { Text("Galerie", maxLines = 1) }
        )
        NavigationBarItem(
            selected = selectedTab == PureCastTab.TELEVISION,
            onClick = { selectedTab = PureCastTab.TELEVISION },
            icon = { Text("TV") },
            label = { Text("Televize", maxLines = 1) }
        )
        NavigationBarItem(
            selected = selectedTab == PureCastTab.PLAYBACK,
            onClick = { selectedTab = PureCastTab.PLAYBACK },
            icon = { Text("▶") },
            label = { Text("Přehrávání", maxLines = 1) }
        )
        NavigationBarItem(
            selected = selectedTab == PureCastTab.SHARED,
            onClick = { selectedTab = PureCastTab.SHARED },
            icon = { Text("⇄") },
            label = { Text("Sdílení", maxLines = 1) }
        )
        NavigationBarItem(
            selected = selectedTab == PureCastTab.SETTINGS,
            onClick = { selectedTab = PureCastTab.SETTINGS },
            icon = { Text("⚙") },
            label = { Text("Nastavení", maxLines = 1) }
        )
    }
    }
}

@Composable
private fun MediaThumbnail(media: MediaFile) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = media.uri) {
        value = MediaThumbnailLoader.loadLimited(context, media)
    }
    Box(
        modifier = Modifier
            .size(82.dp)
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

