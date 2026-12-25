package com.admiral456.purecast.webos

import android.content.Context
import android.net.wifi.WifiManager
import com.admiral456.purecast.network.WifiNetworkResolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

data class WebOsMediaViewerSession(
    val appId: String?,
    val sessionId: String?
)

/**
 * Discovers and controls LG webOS televisions over the local network.
 *
 * The TV asks the user to approve PureCast on the first connection. The resulting
 * client key is stored in the app's private preferences and reused for later playback.
 */
class WebOsController(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun isPaired(tv: WebOsTv): Boolean = !preferences.getString(keyFor(tv), null).isNullOrBlank()

    suspend fun discover(timeoutMs: Long = DEFAULT_DISCOVERY_TIMEOUT_MS): List<WebOsTv> =
        withContext(Dispatchers.IO) {
            val localIpv4 = WifiNetworkResolver.localLanIpv4(appContext)
            // Prefer the Android Network whose route contains the selected LAN address.
            // If Android does not expose a matching Network (some hotspot implementations),
            // bind the multicast socket directly to the local interface instead.
            val wifiNetwork = if (localIpv4 != null) {
                WifiNetworkResolver.networkForAddress(appContext, localIpv4)
            } else {
                WifiNetworkResolver.activeWifiNetwork(appContext)
            }
            if (wifiNetwork == null && localIpv4 == null) {
                throw IllegalStateException(
                    "Pro vyhledání LG televizoru není dostupná místní Wi-Fi ani hotspot. Připoj telefon a televizor ke stejné síti."
                )
            }

            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val multicastLock = wifi.createMulticastLock("PureCast-webOS-SSDP").apply {
                setReferenceCounted(false)
                acquire()
            }
            val found = linkedSetOf<String>()
            try {
                MulticastSocket(null).use { socket ->
                    socket.reuseAddress = true
                    if (localIpv4 != null) {
                        runCatching { NetworkInterface.getByInetAddress(localIpv4) }
                            .getOrNull()?.let { networkInterface ->
                                runCatching { socket.networkInterface = networkInterface }
                            }
                    }
                    if (wifiNetwork != null) {
                        try {
                            wifiNetwork.bindSocket(socket)
                        } catch (error: Exception) {
                            throw IllegalStateException(
                                "Vyhledávání LG televizoru se nepodařilo navázat na místní Wi-Fi síť.",
                                error
                            )
                        }
                    } else {
                        val localAddress = localIpv4
                            ?: throw IllegalStateException("Není dostupná místní IPv4 adresa pro vyhledání LG televizoru.")
                        try {
                            socket.bind(InetSocketAddress(localAddress, 0))
                            NetworkInterface.getByInetAddress(localAddress)?.let {
                                socket.networkInterface = it
                            }
                        } catch (error: Exception) {
                            throw IllegalStateException(
                                "Vyhledávání LG televizoru se nepodařilo navázat na místní Wi-Fi nebo hotspot.",
                                error
                            )
                        }
                    }

                    socket.soTimeout = 250
                    val destination = InetAddress.getByName(SSDP_MULTICAST_ADDRESS)
                    val targets = listOf(SSDP_TARGET, "ssdp:all")
                    // Some older webOS builds occasionally miss the first M-SEARCH.
                    repeat(2) { round ->
                        targets.forEach { target ->
                            val request = (
                                "M-SEARCH * HTTP/1.1\r\n" +
                                    "HOST: $SSDP_MULTICAST_ADDRESS:1900\r\n" +
                                    "MAN: \"ssdp:discover\"\r\n" +
                                    "MX: 2\r\n" +
                                    "ST: $target\r\n\r\n"
                                ).toByteArray(Charsets.UTF_8)
                            socket.send(DatagramPacket(request, request.size, destination, SSDP_PORT))
                        }
                        if (round == 0) delay(180L)
                    }

                    val deadline = System.currentTimeMillis() + timeoutMs
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            val buffer = ByteArray(8_192)
                            val packet = DatagramPacket(buffer, buffer.size)
                            socket.receive(packet)
                            val response = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                            if (!WebOsDiscoveryPolicy.isTargetResponse(response)) continue
                            val host = WebOsDiscoveryPolicy.locationHost(response)
                                ?: (packet.address as? Inet4Address)?.hostAddress
                            if (!host.isNullOrBlank() && host != "0.0.0.0" && !host.equals("localhost", true)) {
                                found.add(host)
                            }
                        } catch (_: java.net.SocketTimeoutException) {
                            // Continue collecting responses until the search window expires.
                        }
                    }
                }
            } finally {
                if (multicastLock.isHeld) multicastLock.release()
            }
            found.map(::WebOsTv)
        }

    /**
     * Opens the PureCast player URL on the TV. Kept only as a compatibility fallback.
     */
    suspend fun openBrowser(tv: WebOsTv, playerUrl: String) {
        val uri = runCatching { URI(playerUrl) }.getOrNull()
        require(
            uri != null &&
                uri.scheme.equals("http", ignoreCase = true) &&
                !uri.host.isNullOrBlank() &&
                uri.userInfo == null
        ) {
            "Adresa přehrávače není platná lokální HTTP adresa."
        }
        sendSsapRequest(
            tv = tv,
            commandUri = OPEN_BROWSER_URI,
            payload = JSONObject().put("target", playerUrl),
            commandId = "purecast_open_browser"
        )
    }

    /**
     * Asks the TV's native Media Viewer to open a local image or video URL.
     * This does not open the web browser or the PureCast HTML player.
     */
    suspend fun openMediaViewer(
        tv: WebOsTv,
        mediaUrl: String,
        title: String,
        mimeType: String,
        loop: Boolean = false
    ): WebOsMediaViewerSession {
        require(WebOsMediaViewerPolicy.isAllowedMediaUrl(mediaUrl, mimeType)) {
            "LG Media Viewer přijímá pouze fotografie a videa z místní sítě PureCast."
        }
        val payload = JSONObject()
            .put("target", mediaUrl)
            .put("title", title.take(240))
            .put("description", "Přehráváno pomocí PureCast")
            .put("mimeType", mimeType.substringBefore(';').trim().lowercase())
        if (loop) payload.put("loop", true)
        val response = sendSsapRequest(
            tv = tv,
            commandUri = MEDIA_VIEWER_OPEN_URI,
            payload = payload,
            commandId = "purecast_open_media_viewer"
        )
        return WebOsMediaViewerSession(
            appId = response.optString("id").takeIf { it.isNotBlank() },
            sessionId = response.optString("sessionId").takeIf { it.isNotBlank() }
        )
    }

    suspend fun closeMediaViewer(tv: WebOsTv, sessionId: String) {
        require(sessionId.isNotBlank()) { "Televizor neposkytl ID relace Media Vieweru." }
        sendSsapRequest(
            tv = tv,
            commandUri = MEDIA_VIEWER_CLOSE_URI,
            payload = JSONObject().put("sessionId", sessionId),
            commandId = "purecast_close_media_viewer"
        )
    }

    suspend fun stopMediaViewer(tv: WebOsTv, sessionId: String?) {
        if (!sessionId.isNullOrBlank()) {
            closeMediaViewer(tv, sessionId)
        } else {
            sendSsapRequest(
                tv = tv,
                commandUri = MEDIA_CONTROLS_STOP_URI,
                payload = JSONObject(),
                commandId = "purecast_stop_media_viewer"
            )
        }
    }

    /**
     * Opens one authenticated SSAP websocket, reuses the saved pairing key and
     * waits for the actual command response. The URL and payload are chosen by
     * the caller; no browser-specific behavior is hidden in this transport.
     */
    private suspend fun sendSsapRequest(
        tv: WebOsTv,
        commandUri: String,
        payload: JSONObject,
        commandId: String
    ): JSONObject = withContext(Dispatchers.IO) {
        val tvAddress = runCatching { InetAddress.getByName(tv.host) }.getOrNull()
        val wifiNetwork = tvAddress?.let { WifiNetworkResolver.networkForAddress(appContext, it) }
            ?: WifiNetworkResolver.activeWifiNetwork(appContext)
        val clientBuilder = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
        wifiNetwork?.let { clientBuilder.socketFactory(it.socketFactory) }
        val client = clientBuilder.build()
        val incoming = Channel<String>(Channel.UNLIMITED)
        val opened = CompletableDeferred<Unit>()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened.complete(Unit)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                incoming.trySend(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!opened.isCompleted) opened.completeExceptionally(t)
                incoming.close(t)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                incoming.close()
            }
        }

        var webSocket: WebSocket? = null
        try {
            val request = Request.Builder().url("ws://${tv.host}:$WEBSOCKET_PORT").build()
            val socket = client.newWebSocket(request, listener)
            webSocket = socket
            withTimeout(10_000L) { opened.await() }

            val savedKey = preferences.getString(keyFor(tv), null)
            socket.send(registrationMessage(savedKey).toString())

            val clientKey = withTimeout(
                if (savedKey.isNullOrBlank()) FIRST_PAIR_TIMEOUT_MS else REGISTER_TIMEOUT_MS
            ) {
                while (true) {
                    val message = JSONObject(incoming.receive())
                    when (message.optString("type")) {
                        "registered" -> {
                            val newKey = message.optJSONObject("payload")?.optString("client-key")
                                ?.takeIf { it.isNotBlank() } ?: savedKey
                            require(!newKey.isNullOrBlank()) {
                                "Televizor nepotvrdil spárování PureCastu."
                            }
                            return@withTimeout newKey
                        }
                        "response" -> {
                            // On first use the TV sends PROMPT and waits for user approval.
                        }
                        "error" -> throw IllegalStateException(
                            message.optString("error").ifBlank { "LG televize odmítla připojení." }
                        )
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                ""
            }
            preferences.edit().putString(keyFor(tv), clientKey).apply()

            val command = JSONObject()
                .put("type", "request")
                .put("id", commandId)
                .put("uri", commandUri)
                .put("payload", payload)
            check(socket.send(command.toString())) {
                "Příkaz ${commandUri.removePrefix("ssap://")} se nepodařilo odeslat do LG televize."
            }

            withTimeout(COMMAND_TIMEOUT_MS) {
                while (true) {
                    val message = JSONObject(incoming.receive())
                    if (message.optString("id") != commandId) continue
                    if (message.optString("type") == "error") {
                        throw IllegalStateException(
                            message.optString("error").ifBlank { "LG televize odmítla příkaz." }
                        )
                    }
                    val responsePayload = message.optJSONObject("payload") ?: JSONObject()
                    if (responsePayload.has("returnValue") && !responsePayload.optBoolean("returnValue")) {
                        throw IllegalStateException(
                            responsePayload.optString("errorText")
                                .ifBlank { "LG televize nemohla spustit nativní přehrávač." }
                        )
                    }
                    return@withTimeout responsePayload
                }
                @Suppress("UNREACHABLE_CODE")
                JSONObject()
            }
        } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
            throw IllegalStateException(
                "LG televize neodpověděla včas. Zkontroluj, že je zapnutá, připojená ke stejné Wi-Fi a má povolené LG Connect Apps.",
                error
            )
        } finally {
            webSocket?.close(1000, "PureCast SSAP request complete")
            incoming.close()
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    private fun registrationMessage(clientKey: String?): JSONObject {
        val permissions = JSONArray()
            .put("LAUNCH")
            .put("LAUNCH_WEBAPP")
            .put("READ_APP_STATUS")
            .put("READ_RUNNING_APPS")
        val manifest = JSONObject()
            .put("manifestVersion", 1)
            .put("appVersion", APP_VERSION)
            .put("permissions", permissions)
        val payload = JSONObject()
            .put("forcePairing", false)
            .put("pairingType", "PROMPT")
            .put("manifest", manifest)
        if (!clientKey.isNullOrBlank()) payload.put("client-key", clientKey)
        return JSONObject()
            .put("type", "register")
            .put("id", "register_0")
            .put("payload", payload)
    }

    private fun parseLocationHost(response: String): String? {
        val location = response.lineSequence()
            .firstOrNull { it.substringBefore(':').equals("LOCATION", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?: return null
        return runCatching { URI(location).host }.getOrNull()
    }

    private fun keyFor(tv: WebOsTv): String = KEY_PREFIX + tv.host.replace('.', '_')

    companion object {
        private const val PREFERENCES_NAME = "purecast_lg_webos"
        private const val KEY_PREFIX = "client_key_"
        private const val SSDP_MULTICAST_ADDRESS = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val SSDP_TARGET = WebOsDiscoveryPolicy.SSDP_TARGET
        private const val WEBSOCKET_PORT = 3000
        private const val OPEN_BROWSER_URI = "ssap://system.launcher/open"
        private const val MEDIA_VIEWER_OPEN_URI = "ssap://media.viewer/open"
        private const val MEDIA_VIEWER_CLOSE_URI = "ssap://media.viewer/close"
        private const val MEDIA_CONTROLS_STOP_URI = "ssap://media.controls/stop"
        private const val APP_VERSION = "0.41.0"
        private const val DEFAULT_DISCOVERY_TIMEOUT_MS = 4_000L
        private const val REGISTER_TIMEOUT_MS = 12_000L
        private const val FIRST_PAIR_TIMEOUT_MS = 45_000L
        private const val COMMAND_TIMEOUT_MS = 12_000L
    }
}
