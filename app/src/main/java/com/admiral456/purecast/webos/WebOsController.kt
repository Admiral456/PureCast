package com.admiral456.purecast.webos

import android.content.Context
import android.net.wifi.WifiManager
import com.admiral456.purecast.network.WifiNetworkResolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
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
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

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
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val multicastLock = wifi.createMulticastLock("PureCast-webOS-SSDP").apply {
                setReferenceCounted(false)
                acquire()
            }
            val wifiNetwork = WifiNetworkResolver.activeWifiNetwork(appContext)
            val found = linkedSetOf<String>()
            try {
                DatagramSocket().use { socket ->
                    wifiNetwork?.let { network ->
                        try {
                            network.bindSocket(socket)
                        } catch (error: Exception) {
                            throw IllegalStateException(
                                "Vyhledávání LG televizoru se nepodařilo navázat na Wi-Fi síť.",
                                error
                            )
                        }
                    }
                    socket.soTimeout = 300
                    val destination = InetAddress.getByName(SSDP_MULTICAST_ADDRESS)
                    val request = (
                        "M-SEARCH * HTTP/1.1\r\n" +
                            "HOST: $SSDP_MULTICAST_ADDRESS:1900\r\n" +
                            "MAN: \"ssdp:discover\"\r\n" +
                            "MX: 2\r\n" +
                            "ST: $SSDP_TARGET\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8)
                    socket.send(DatagramPacket(request, request.size, destination, SSDP_PORT))

                    val deadline = System.currentTimeMillis() + timeoutMs
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            val buffer = ByteArray(8_192)
                            val packet = DatagramPacket(buffer, buffer.size)
                            socket.receive(packet)
                            val response = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                            if (!response.contains(SSDP_TARGET, ignoreCase = true)) continue
                            val host = parseLocationHost(response)
                                ?: (packet.address as? Inet4Address)?.hostAddress
                            if (!host.isNullOrBlank() && host != "0.0.0.0") found.add(host)
                        } catch (_: java.net.SocketTimeoutException) {
                            // Continue until the discovery window expires.
                        }
                    }
                }
            } finally {
                if (multicastLock.isHeld) multicastLock.release()
            }
            found.map(::WebOsTv)
        }

    /**
     * Opens the PureCast player URL on the TV. If this is the first connection,
     * a webOS approval prompt is shown and the function waits for the user to accept it.
     */
    suspend fun openBrowser(tv: WebOsTv, playerUrl: String) = withContext(Dispatchers.IO) {
        val uri = runCatching { URI(playerUrl) }.getOrNull()
        require(uri != null && uri.scheme.equals("http", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            "Adresa přehrávače není platná lokální HTTP adresa."
        }

        val wifiNetwork = WifiNetworkResolver.activeWifiNetwork(appContext)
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

            val clientKey = withTimeout(if (savedKey.isNullOrBlank()) FIRST_PAIR_TIMEOUT_MS else REGISTER_TIMEOUT_MS) {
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
                            // An unpaired TV announces PROMPT and then waits for approval on screen.
                            // The registered message arrives after the user accepts.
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

            val commandId = "purecast_open_browser"
            val command = JSONObject()
                .put("type", "request")
                .put("id", commandId)
                .put("uri", OPEN_BROWSER_URI)
                .put("payload", JSONObject().put("target", playerUrl))
            check(socket.send(command.toString())) {
                "Příkaz k otevření přehrávače se nepodařilo odeslat."
            }

            withTimeout(COMMAND_TIMEOUT_MS) {
                while (true) {
                    val message = JSONObject(incoming.receive())
                    if (message.optString("id") != commandId) continue
                    if (message.optString("type") == "error") {
                        throw IllegalStateException(
                            message.optString("error").ifBlank { "LG televize odmítla otevřít přehrávač." }
                        )
                    }
                    val payload = message.optJSONObject("payload")
                    if (payload?.has("returnValue") == true && !payload.optBoolean("returnValue")) {
                        throw IllegalStateException(
                            payload.optString("errorText").ifBlank { "LG televize nemohla otevřít přehrávač." }
                        )
                    }
                    return@withTimeout
                }
            }
        } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
            throw IllegalStateException(
                "LG televize neodpověděla včas. Zkontroluj, že je zapnutá, připojená ke stejné Wi-Fi a má povolené LG Connect Apps.",
                error
            )
        } finally {
            webSocket?.close(1000, "PureCast playback request complete")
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
        private const val SSDP_TARGET = "urn:lge-com:service:webos-second-screen:1"
        private const val WEBSOCKET_PORT = 3000
        private const val OPEN_BROWSER_URI = "ssap://system.launcher/open"
        private const val APP_VERSION = "0.29.0"
        private const val DEFAULT_DISCOVERY_TIMEOUT_MS = 4_000L
        private const val REGISTER_TIMEOUT_MS = 12_000L
        private const val FIRST_PAIR_TIMEOUT_MS = 45_000L
        private const val COMMAND_TIMEOUT_MS = 12_000L
    }
}
