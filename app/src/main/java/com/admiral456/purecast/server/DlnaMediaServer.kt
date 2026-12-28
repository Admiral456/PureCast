package com.admiral456.purecast.server

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.net.wifi.WifiManager
import android.os.Build
import android.os.ParcelFileDescriptor
import com.admiral456.purecast.BuildConfig
import com.admiral456.purecast.media.MediaFile
import com.admiral456.purecast.network.WifiNetworkResolver
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.File
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URI
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.ArrayDeque
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.w3c.dom.Element

/**
 * Publishes the selected PureCast library as a UPnP AV MediaServer.
 *
 * The TV is the control point and pulls original media bytes from this phone.
 * No cloud relay, browser page, screen mirroring or transcoding is involved.
 */
class DlnaMediaServer(private val context: Context) : Closeable {
    private val appContext = context.applicationContext
    private val stateLock = Any()
    private val mediaById = ConcurrentHashMap<String, MediaFile>()
    private val clientSockets = ConcurrentHashMap.newKeySet<Socket>()
    private data class EventSubscription(
        val callbackUri: URI,
        val serviceType: String,
        @Volatile var expiresAtMillis: Long,
        @Volatile var nextSequence: Long = 0L
    )
    private val subscriptions = ConcurrentHashMap<String, EventSubscription>()
    private val diagnosticEvents = ArrayDeque<String>()
    @Volatile private var httpServer: ServerSocket? = null
    @Volatile private var httpAcceptThread: Thread? = null
    @Volatile private var httpExecutor: ExecutorService? = null
    @Volatile private var ssdpSocket: MulticastSocket? = null
    @Volatile private var ssdpThread: Thread? = null
    @Volatile private var multicastLock: WifiManager.MulticastLock? = null
    @Volatile private var localAddress: Inet4Address? = null
    @Volatile private var httpBaseUrl: String? = null
    @Volatile private var deviceUdn: String? = null
    @Volatile private var sessionToken: String? = null

    val isRunning: Boolean
        get() = httpServer?.isClosed == false && ssdpSocket?.isClosed == false

    val baseUrl: String?
        get() = httpBaseUrl

    /** Recent LAN requests received from the TV, with media session tokens redacted. */
    fun diagnosticsText(): String = synchronized(diagnosticEvents) {
        diagnosticEvents.joinToString("\n").ifBlank {
            "Zatím nebyl přijat žádný požadavek od televizoru."
        }
    }

    private fun recordDiagnostic(message: String) {
        val line = "${java.time.LocalTime.now().withNano(0)} $message"
        synchronized(diagnosticEvents) {
            while (diagnosticEvents.size >= MAX_DIAGNOSTIC_ENTRIES) {
                diagnosticEvents.removeFirst()
            }
            diagnosticEvents.addLast(line)
        }
        android.util.Log.i(DIAGNOSTIC_TAG, message)
    }

    @Throws(IllegalStateException::class)
    fun start(media: List<MediaFile>): String = synchronized(stateLock) {
        val playable = media
            .filter { it.isPlayableMedia }
            .distinctBy { it.uri }
            .take(MAX_MEDIA_ITEMS)
        require(playable.isNotEmpty()) {
            "Nejdříve v PureCast načti galerii nebo vyber alespoň jednu fotografii či video."
        }
        stopLocked()

        val address = WifiNetworkResolver.activeWifiIpv4(appContext)
            ?: WifiNetworkResolver.localLanIpv4(appContext)
            ?: throw IllegalStateException(
                "Telefon nemá použitelnou místní IPv4 adresu. Připoj ho k domácí Wi-Fi síti."
            )
        if (!address.isSiteLocalAddress || address.isLoopbackAddress) {
            throw IllegalStateException("PureCast může sdílet obsah pouze v místní síti.")
        }

        val token = UUID.randomUUID().toString().replace("-", "")
        val udn = "uuid:" + UUID.randomUUID()
        val server = ServerSocket()
        server.reuseAddress = true
        try {
            server.bind(InetSocketAddress(address, 0), 24)
            localAddress = address
            httpBaseUrl = "http://${address.hostAddress}:${server.localPort}"
            deviceUdn = udn
            sessionToken = token
            playable.forEachIndexed { index, file ->
                val prefix = if (file.isImage) "photo" else "video"
                mediaById["${prefix}_${index + 1}"] = file
            }
            httpServer = server
            httpExecutor = newClientExecutor()
            httpAcceptThread = Thread({ acceptHttpClients(server) }, "PureCast-DLNA-HTTP").apply {
                isDaemon = true
                start()
            }
            startSsdp(address)
            announceAlive()
            recordDiagnostic("MediaServer spuštěn na $httpBaseUrl; ${playable.count { it.isImage }} fotografií, ${playable.count { !it.isImage }} videí.")
            httpBaseUrl!!
        } catch (error: Exception) {
            runCatching { server.close() }
            stopLocked()
            throw IllegalStateException(
                error.message?.takeIf { it.isNotBlank() }
                    ?: "DLNA MediaServer se nepodařilo spustit v místní síti.",
                error
            )
        }
    }

    fun stop() = synchronized(stateLock) { stopLocked() }

    private fun stopLocked() {
        announceByebye()
        ssdpSocket?.let { socket -> runCatching { socket.close() } }
        ssdpSocket = null
        ssdpThread = null
        multicastLock?.let { lock ->
            runCatching { if (lock.isHeld) lock.release() }
        }
        multicastLock = null

        httpServer?.let { runCatching { it.close() } }
        httpServer = null
        httpAcceptThread = null
        clientSockets.forEach { runCatching { it.close() } }
        clientSockets.clear()
        httpExecutor?.shutdownNow()
        httpExecutor = null

        mediaById.clear()
        subscriptions.clear()
        localAddress = null
        httpBaseUrl = null
        deviceUdn = null
        sessionToken = null
    }

    private fun newClientExecutor(): ExecutorService =
        ThreadPoolExecutor(
            MIN_CLIENT_THREADS,
            MAX_CLIENT_THREADS,
            CLIENT_KEEP_ALIVE_SECONDS,
            TimeUnit.SECONDS,
            ArrayBlockingQueue(MAX_QUEUED_CLIENTS),
            ThreadFactory { task ->
                Thread(task, "PureCast-DLNA-client").apply { isDaemon = true }
            },
            ThreadPoolExecutor.AbortPolicy()
        )

    private fun acceptHttpClients(server: ServerSocket) {
        while (!server.isClosed) {
            try {
                val client = server.accept()
                clientSockets.add(client)
                try {
                    httpExecutor?.execute {
                        try {
                            handleHttpClient(client)
                        } catch (error: Exception) {
                            // A TV may close a video/range request early. An I/O exception
                            // on a pool thread must never terminate the Android process.
                            recordDiagnostic(
                                "HTTP klient ukončil požadavek s chybou: ${error.message ?: error.javaClass.simpleName}"
                            )
                        } finally {
                            clientSockets.remove(client)
                        }
                    } ?: run {
                        clientSockets.remove(client)
                        client.close()
                    }
                } catch (_: RejectedExecutionException) {
                    clientSockets.remove(client)
                    runCatching { writeResponse(client, 503, "Server Busy", "Server Busy") }
                    runCatching { client.close() }
                }
            } catch (_: SocketException) {
                if (server.isClosed) return
            } catch (_: Exception) {
                if (server.isClosed) return
            }
        }
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: ByteArray
    )

    private class HttpRequestException(val status: Int, val reason: String) : Exception(reason)

    private fun handleHttpClient(client: Socket) {
        client.use { socket ->
            socket.soTimeout = HTTP_READ_TIMEOUT_MS
            val request = try {
                readHttpRequest(socket)
            } catch (error: HttpRequestException) {
                recordDiagnostic("HTTP chyba ${error.status} od ${socket.inetAddress?.hostAddress ?: "?"}: ${error.reason}")
                writeResponse(socket, error.status, error.reason, error.reason)
                return
            } catch (error: Exception) {
                recordDiagnostic("HTTP požadavek selhal od ${socket.inetAddress?.hostAddress ?: "?"}: ${error.message ?: error.javaClass.simpleName}")
                writeResponse(socket, 400, "Bad Request", "Neplatný HTTP požadavek.")
                return
            } ?: return

            val remoteAddress = socket.inetAddress?.hostAddress ?: "?"
            val safePath = if (request.path.startsWith(MEDIA_PATH_PREFIX)) {
                "$MEDIA_PATH_PREFIX/[skryto]"
            } else {
                request.path
            }
            recordDiagnostic("HTTP ${request.method} $safePath od $remoteAddress")

            when {
                request.path == DEVICE_DESCRIPTION_PATH && request.method in GET_METHODS ->
                    writeResponse(socket, 200, "OK", deviceDescription(), XML_CONTENT_TYPE, request.method == "HEAD")
                request.path == CONTENT_DIRECTORY_SCPD_PATH && request.method in GET_METHODS ->
                    writeResponse(socket, 200, "OK", CONTENT_DIRECTORY_SCPD, XML_CONTENT_TYPE, request.method == "HEAD")
                request.path == CONNECTION_MANAGER_SCPD_PATH && request.method in GET_METHODS ->
                    writeResponse(socket, 200, "OK", CONNECTION_MANAGER_SCPD, XML_CONTENT_TYPE, request.method == "HEAD")
                request.path == CONTENT_DIRECTORY_CONTROL_PATH && request.method == "POST" ->
                    handleSoapRequest(socket, request, DlnaSsdpProtocol.CONTENT_DIRECTORY)
                request.path == CONNECTION_MANAGER_CONTROL_PATH && request.method == "POST" ->
                    handleSoapRequest(socket, request, DlnaSsdpProtocol.CONNECTION_MANAGER)
                request.path == CONTENT_DIRECTORY_EVENT_PATH && request.method in setOf("SUBSCRIBE", "UNSUBSCRIBE") ->
                    handleEventSubscription(socket, request, DlnaSsdpProtocol.CONTENT_DIRECTORY)
                request.path == CONNECTION_MANAGER_EVENT_PATH && request.method in setOf("SUBSCRIBE", "UNSUBSCRIBE") ->
                    handleEventSubscription(socket, request, DlnaSsdpProtocol.CONNECTION_MANAGER)
                request.path.startsWith(MEDIA_PATH_PREFIX) && request.method in GET_METHODS ->
                    handleMediaRequest(socket, request)
                else -> writeResponse(socket, 404, "Not Found", "Požadovaný DLNA prostředek nebyl nalezen.")
            }
        }
    }

    private fun readHttpRequest(socket: Socket): HttpRequest? {
        val input = socket.getInputStream()
        val headerBytes = ByteArrayOutputStream()
        val terminator = byteArrayOf(13, 10, 13, 10)
        var matched = 0
        while (headerBytes.size() < MAX_HEADER_BYTES) {
            val next = input.read()
            if (next < 0) return null
            headerBytes.write(next)
            matched = when {
                next == terminator[matched].toInt() -> matched + 1
                next == 13 -> 1
                else -> 0
            }
            if (matched == terminator.size) break
        }
        if (matched != terminator.size) throw HttpRequestException(431, "Request Header Fields Too Large")

        val lines = String(headerBytes.toByteArray(), Charsets.ISO_8859_1).split("\r\n")
        val requestLine = lines.firstOrNull()?.trim()?.split(Regex("\\s+")) ?: emptyList()
        if (requestLine.size < 2) throw HttpRequestException(400, "Bad Request")
        val headers = lines.drop(1).mapNotNull { line ->
            val colon = line.indexOf(':')
            if (colon <= 0) null
            else line.substring(0, colon).trim().lowercase() to line.substring(colon + 1).trim()
        }.toMap()
        val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
        if (contentLength < 0L || contentLength > MAX_SOAP_BODY_BYTES) {
            throw HttpRequestException(413, "Payload Too Large")
        }
        val body = ByteArray(contentLength.toInt())
        if (body.isNotEmpty()) DataInputStream(input).readFully(body)
        val target = requestLine[1]
        val targetUri = runCatching { URI(target) }.getOrNull()
        val path = if (targetUri?.isAbsolute == true) {
            targetUri.rawPath?.takeIf { it.isNotBlank() } ?: "/"
        } else {
            target.substringBefore('?').substringBefore('#')
        }
        return HttpRequest(requestLine[0].uppercase(), path, headers, body)
    }

    private fun handleSoapRequest(
        socket: Socket,
        request: HttpRequest,
        serviceType: String
    ) {
        val parsed = try {
            parseSoapAction(request.body)
        } catch (error: Exception) {
            recordDiagnostic("SOAP tělo nelze zpracovat: ${error.message ?: error.javaClass.simpleName}")
            writeSoapFault(socket, 402, "Invalid Args")
            return
        }
        val soapHeaderAction = request.headers["soapaction"]
            ?.trim()
            ?.trim('"')
            ?.substringAfterLast('#')
            ?.takeIf { it.isNotBlank() }
        val actionName = soapHeaderAction ?: parsed.first
        if (actionName != parsed.first) {
            writeSoapFault(socket, 401, "Invalid Action")
            return
        }
        val args = parsed.second
        recordDiagnostic(
            "SOAP $actionName (${if (serviceType == DlnaSsdpProtocol.CONTENT_DIRECTORY) "ContentDirectory" else "ConnectionManager"})"
        )
        try {
            val responseFields = when (serviceType) {
                DlnaSsdpProtocol.CONTENT_DIRECTORY -> when (actionName) {
                    "Browse" -> {
                        val page = DlnaMediaCatalog.browse(
                            entries = catalogEntries(),
                            objectId = args["ObjectID"].orEmpty(),
                            browseFlag = args["BrowseFlag"].orEmpty(),
                            startingIndex = args["StartingIndex"]?.toIntOrNull() ?: 0,
                            requestedCount = args["RequestedCount"]?.toIntOrNull() ?: 0,
                            sortCriteria = args["SortCriteria"].orEmpty()
                        ) ?: throw UpnpActionException(701, "No Such Object")
                        listOf(
                            "Result" to page.didlXml,
                            "NumberReturned" to page.numberReturned.toString(),
                            "TotalMatches" to page.totalMatches.toString(),
                            "UpdateID" to page.updateId.toString()
                        )
                    }
                    "GetSystemUpdateID" -> listOf("Id" to "1")
                    "GetSearchCapabilities" -> listOf("SearchCaps" to "")
                    "GetSortCapabilities" -> listOf("SortCaps" to "dc:title")
                    else -> throw UpnpActionException(401, "Invalid Action")
                }
                DlnaSsdpProtocol.CONNECTION_MANAGER -> when (actionName) {
                    "GetProtocolInfo" -> {
                        val source = DlnaMediaCatalog.protocolInfo(catalogEntries())
                        recordDiagnostic("ConnectionManager SourceProtocolInfo: $source")
                        listOf("Source" to source, "Sink" to "")
                    }
                    "GetCurrentConnectionIDs" -> listOf("ConnectionIDs" to "0")
                    "GetCurrentConnectionInfo" -> {
                        val connectionId = args["ConnectionID"]?.toIntOrNull()
                            ?: throw UpnpActionException(402, "Invalid Args")
                        if (connectionId != 0) {
                            throw UpnpActionException(706, "Invalid Connection Reference")
                        }
                        listOf(
                            "RcsID" to "-1",
                            "AVTransportID" to "-1",
                            "ProtocolInfo" to "",
                            "PeerConnectionManager" to "",
                            "PeerConnectionID" to "-1",
                            "Direction" to "Output",
                            "Status" to "OK"
                        )
                    }
                    else -> throw UpnpActionException(401, "Invalid Action")
                }
                else -> throw UpnpActionException(401, "Invalid Action")
            }
            if (actionName == "Browse") {
                val objectId = args["ObjectID"] ?: "?"
                recordDiagnostic(
                    "Browse $objectId: ${responseFields.getOrNull(1)?.second ?: "?"}/${responseFields.getOrNull(2)?.second ?: "?"} položek"
                )
                if (serviceType == DlnaSsdpProtocol.CONTENT_DIRECTORY && objectId == "videos") {
                    catalogEntries().filterNot { it.isImage }.forEach { entry ->
                        val resolution = if ((entry.width ?: 0) > 0 && (entry.height ?: 0) > 0) {
                            "${entry.width}x${entry.height}"
                        } else {
                            "neuvedeno"
                        }
                        recordDiagnostic(
                            "Video položka TV: ${entry.title.take(70)}; MIME=${entry.mimeType}; " +
                                "velikost=${entry.sizeBytes ?: "?"} B; rozlišení=$resolution; " +
                                "délka=${entry.durationMillis?.let { "${it} ms" } ?: "neuvedena"}; URL=HTTP lokální"
                        )
                    }
                }
            }
            writeResponse(
                socket,
                200,
                "OK",
                soapResponse(actionName, serviceType, responseFields),
                SOAP_CONTENT_TYPE,
                extraHeaders = listOf("EXT:")
            )
        } catch (error: UpnpActionException) {
            recordDiagnostic("SOAP $actionName chyba ${error.code}: ${error.message}")
            writeSoapFault(socket, error.code, error.message)
        } catch (error: Exception) {
            recordDiagnostic("SOAP $actionName selhal: ${error.message ?: error.javaClass.simpleName}")
            writeSoapFault(socket, 501, "Action Failed")
        }
    }

    private data class UpnpActionException(val code: Int, override val message: String) : Exception(message)

    private fun parseSoapAction(body: ByteArray): Pair<String, Map<String, String>> {
        require(body.isNotEmpty()) { "Empty SOAP body" }
        val document = DlnaSoapXml.parseDocument(body)
        val bodies = document.getElementsByTagNameNS(SOAP_NAMESPACE, "Body")
        val bodyElement = bodies.item(0) as? Element ?: error("SOAP Body missing")
        val actionElement = bodyElement.childElements().firstOrNull() ?: error("SOAP action missing")
        val actionName = actionElement.localName ?: actionElement.nodeName.substringAfter(':')
        val args = actionElement.childElements().associate { element ->
            (element.localName ?: element.nodeName.substringAfter(':')) to element.textContent.orEmpty().trim()
        }
        return actionName to args
    }

    private fun Element.childElements(): List<Element> = buildList {
        val nodes = childNodes
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            if (node is Element) add(node)
        }
    }

    private fun soapResponse(
        action: String,
        serviceType: String,
        fields: List<Pair<String, String>>
    ): String {
        val body = fields.joinToString("") { (name, value) ->
            "<$name>${DlnaMediaCatalog.xmlEscape(value)}</$name>"
        }
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<s:Envelope xmlns:s=\"$SOAP_NAMESPACE\" " +
            "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
            "<s:Body><u:${action}Response xmlns:u=\"$serviceType\">$body</u:${action}Response></s:Body></s:Envelope>"
    }

    private fun writeSoapFault(socket: Socket, code: Int, description: String) {
        val body = "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<s:Envelope xmlns:s=\"$SOAP_NAMESPACE\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
            "<s:Body><s:Fault><faultcode>s:Client</faultcode><faultstring>UPnPError</faultstring>" +
            "<detail><UPnPError xmlns=\"urn:schemas-upnp-org:control-1-0\">" +
            "<errorCode>$code</errorCode><errorDescription>${DlnaMediaCatalog.xmlEscape(description)}</errorDescription>" +
            "</UPnPError></detail></s:Fault></s:Body></s:Envelope>"
        writeResponse(socket, 500, "Internal Server Error", body, SOAP_CONTENT_TYPE)
    }

    private fun handleEventSubscription(
        socket: Socket,
        request: HttpRequest,
        serviceType: String
    ) {
        pruneSubscriptions()
        val sid = request.headers["sid"]

        if (request.method == "UNSUBSCRIBE") {
            val existing = sid?.let(subscriptions::remove)
            if (existing == null || existing.serviceType != serviceType) {
                writeResponse(socket, 412, "Precondition Failed", "")
            } else {
                writeResponse(socket, 200, "OK", "")
            }
            return
        }

        val timeoutSeconds = DlnaEventing.timeoutSeconds(request.headers["timeout"])
        if (sid.isNullOrBlank()) {
            val callback = DlnaEventing.parseCallback(request.headers["callback"].orEmpty())
            val nt = request.headers["nt"]
            if (callback == null || !nt.equals("upnp:event", ignoreCase = true)) {
                writeResponse(socket, 412, "Precondition Failed", "")
                return
            }

            val subscriptionId = "uuid:${UUID.randomUUID()}"
            val subscription = EventSubscription(
                callbackUri = callback,
                serviceType = serviceType,
                expiresAtMillis = System.currentTimeMillis() + timeoutSeconds * 1_000L
            )
            subscriptions[subscriptionId] = subscription
            recordDiagnostic("Přijato GENA SUBSCRIBE pro ${if (serviceType == DlnaSsdpProtocol.CONTENT_DIRECTORY) "ContentDirectory" else "ConnectionManager"}.")
            writeResponse(
                socket,
                200,
                "OK",
                "",
                extraHeaders = listOf(
                    "SID: $subscriptionId",
                    "TIMEOUT: Second-$timeoutSeconds"
                )
            )

            // GENA requires an initial event after a new subscription is accepted.
            // Send it only after the SUBSCRIBE response has been flushed to the TV.
            sendInitialEvent(subscriptionId, subscription)
            return
        }

        val existing = subscriptions[sid]
        if (existing == null || existing.serviceType != serviceType) {
            writeResponse(socket, 412, "Precondition Failed", "")
            return
        }

        existing.expiresAtMillis = System.currentTimeMillis() + timeoutSeconds * 1_000L
        writeResponse(
            socket,
            200,
            "OK",
            "",
            extraHeaders = listOf("SID: $sid", "TIMEOUT: Second-$timeoutSeconds")
        )
    }

    private fun sendInitialEvent(sid: String, subscription: EventSubscription) {
        val callback = subscription.callbackUri
        val body = DlnaEventing.initialEventBody(
            serviceType = subscription.serviceType,
            sourceProtocolInfo = DlnaMediaCatalog.protocolInfo(catalogEntries())
        ).toByteArray(Charsets.UTF_8)
        val sequence = synchronized(subscription) {
            val current = subscription.nextSequence
            subscription.nextSequence =
                if (current >= GENA_MAX_SEQUENCE) 1L else current + 1L
            current
        }
        val port = if (callback.port >= 0) callback.port else 80
        val host = callback.host?.removePrefix("[")?.removeSuffix("]") ?: return
        val hostAndPort = callback.rawAuthority ?: host
        val target = callback.rawPath?.takeIf { it.isNotBlank() } ?: "/"
        val requestTarget = target + callback.rawQuery?.let { "?$it" }.orEmpty()

        runCatching {
            Socket().use { client ->
                client.tcpNoDelay = true
                client.connect(InetSocketAddress(host, port), GENA_CONNECT_TIMEOUT_MS)
                client.soTimeout = GENA_READ_TIMEOUT_MS
                val output = BufferedOutputStream(client.getOutputStream())
                val headers = buildString {
                    append("NOTIFY ").append(requestTarget).append(" HTTP/1.1\r\n")
                    append("HOST: ").append(hostAndPort).append("\r\n")
                    append("CONTENT-TYPE: text/xml; charset=\"utf-8\"\r\n")
                    append("CONTENT-LENGTH: ").append(body.size).append("\r\n")
                    append("NT: upnp:event\r\n")
                    append("NTS: upnp:propchange\r\n")
                    append("SID: ").append(sid).append("\r\n")
                    append("SEQ: ").append(sequence).append("\r\n")
                    append("CONNECTION: close\r\n\r\n")
                }
                output.write(headers.toByteArray(Charsets.US_ASCII))
                output.write(body)
                output.flush()
            }
        }
    }

    private fun handleMediaRequest(socket: Socket, request: HttpRequest) {
        val prefix = "$MEDIA_PATH_PREFIX/"
        val remainder = request.path.removePrefix(prefix)
        val parts = remainder.split('/')
        if (parts.size != 2 || parts[0] != sessionToken) {
            writeResponse(socket, 404, "Not Found", "")
            return
        }
        val media = mediaById[parts[1]]
        if (media == null) {
            writeResponse(socket, 404, "Media Not Found", "")
            return
        }
        val descriptorResult = runCatching { openMediaDescriptor(media) }
        val descriptor = descriptorResult.getOrNull()
        if (descriptor == null) {
            recordDiagnostic(
                "Zdroj média nelze otevřít (${media.displayName.take(80)}): ${descriptorResult.exceptionOrNull()?.message ?: "poskytovatel vrátil prázdný descriptor"}"
            )
            writeResponse(socket, 404, "Media Not Available", "")
            return
        }

        descriptor.use { asset ->
            val descriptorLength = asset.length
            val totalLength = descriptorLength.takeIf { it >= 0L } ?: media.sizeBytes ?: -1L
            val rangeHeader = request.headers["range"]
            recordDiagnostic(
                "TV požádala o ${if (media.isImage) "fotografii" else "video"} ${media.displayName.take(80)}; " +
                    "metadata=${media.sizeBytes ?: "?"} B, descriptor=${descriptorLength} B, " +
                    "offset=${asset.startOffset} B, range=${rangeHeader ?: "celý soubor"}"
            )
            val rangePlan = RangeRequestPolicy.resolve(rangeHeader, totalLength)
            if (rangePlan.unsatisfiable) {
                val output = BufferedOutputStream(socket.getOutputStream())
                output.write(
                    ("HTTP/1.1 416 Range Not Satisfiable\r\n" +
                        "Content-Range: bytes */$totalLength\r\n" +
                        "Content-Length: 0\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                )
                output.flush()
                return
            }
            val range = rangePlan.range
            val start = range?.start ?: 0L
            val length = range?.length ?: totalLength
            val status = if (range != null) 206 else 200
            val output = BufferedOutputStream(socket.getOutputStream())
            val headers = StringBuilder()
                .append("HTTP/1.1 ").append(status).append(if (status == 206) " Partial Content\r\n" else " OK\r\n")
                .append("Content-Type: ").append(safeContentType(media.mimeType)).append("\r\n")
                .append("Accept-Ranges: ").append(if (totalLength > 0L) "bytes" else "none").append("\r\n")
                .append("transferMode.dlna.org: ").append(if (media.isImage) "Interactive" else "Streaming").append("\r\n")
                .append("contentFeatures.dlna.org: ").append(DLNA_FEATURES).append("\r\n")
                .append("Cache-Control: no-store\r\n")
                .append("Connection: close\r\n")
            if (length >= 0L) headers.append("Content-Length: ").append(length).append("\r\n")
            if (range != null) {
                headers.append("Content-Range: bytes ").append(range.start).append("-")
                    .append(range.endInclusive).append("/").append(totalLength).append("\r\n")
            }
            headers.append("\r\n")
            output.write(headers.toString().toByteArray(Charsets.US_ASCII))
            output.flush()
            if (request.method == "HEAD") return

            val transferredBytes = try {
                val input = asset.createInputStream()
                input.use { stream ->
                    MediaStreamTransfer.skipExactly(stream, start)
                    if (length >= 0L) {
                        MediaStreamTransfer.copyExactly(stream, output, length)
                    } else {
                        stream.copyTo(output, STREAM_BUFFER_SIZE)
                    }
                }
            } catch (error: Exception) {
                recordDiagnostic(
                    "Přenos ${media.displayName.take(60)} přerušen po odeslání hlaviček: " +
                        "${error.message ?: error.javaClass.simpleName}"
                )
                throw error
            }
            output.flush()
            recordDiagnostic(
                "Přenos dokončen: ${media.displayName.take(60)}, odesláno $transferredBytes B, " +
                    "celkem ${totalLength.takeIf { it >= 0L } ?: "neznámá délka"} B, HTTP $status"
            )
        }
    }

    private fun openMediaDescriptor(media: MediaFile): AssetFileDescriptor? {
        if (media.uri.scheme.equals("file", ignoreCase = true)) {
            val file = media.uri.path?.let(::File) ?: return null
            if (!file.isFile) return null
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            return AssetFileDescriptor(descriptor, 0L, file.length())
        }
        return appContext.contentResolver.openAssetFileDescriptor(media.uri, "r")
    }

    private fun catalogEntries(): List<DlnaCatalogEntry> {
        val base = httpBaseUrl ?: return emptyList()
        val token = sessionToken ?: return emptyList()
        val photos = mutableListOf<DlnaCatalogEntry>()
        val videos = mutableListOf<DlnaCatalogEntry>()
        mediaById.entries
            .sortedBy { it.key.substringAfterLast('_').toIntOrNull() ?: Int.MAX_VALUE }
            .forEach { (id, media) ->
            val parentId = if (media.isImage) "photos" else "videos"
            val entry = DlnaCatalogEntry(
                id = id,
                parentId = parentId,
                title = media.displayName,
                mimeType = media.mimeType,
                sizeBytes = media.sizeBytes,
                dateModifiedMillis = media.dateModifiedMillis,
                isImage = media.isImage,
                resourceUrl = "$base$MEDIA_PATH_PREFIX/$token/$id",
                durationMillis = media.durationMillis,
                width = media.width,
                height = media.height
            )
            if (media.isImage) photos += entry else videos += entry
        }
        return photos + videos
    }

    private fun deviceDescription(): String {
        val base = httpBaseUrl ?: error("MediaServer is not running")
        val udn = deviceUdn ?: error("MediaServer is not running")
        val address = localAddress?.hostAddress.orEmpty()
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<root xmlns=\"urn:schemas-upnp-org:device-1-0\" xmlns:dlna=\"urn:schemas-dlna-org:device-1-0\">" +
            "<specVersion><major>1</major><minor>0</minor></specVersion>" +
            "<URLBase>$base/</URLBase>" +
            "<device><deviceType>${DlnaSsdpProtocol.DEVICE_TYPE}</deviceType>" +
            "<dlna:X_DLNADOC>DMS-1.50</dlna:X_DLNADOC><dlna:X_DLNACAP/>" +
            "<friendlyName>PureCast – telefon</friendlyName>" +
            "<manufacturer>PureCast</manufacturer><manufacturerURL>https://github.com/Admiral456/PureCast</manufacturerURL>" +
            "<modelDescription>Lokální knihovna fotografií a videí z telefonu</modelDescription>" +
            "<modelName>PureCast DLNA MediaServer</modelName><modelNumber>1</modelNumber>" +
            "<serialNumber>${DlnaMediaCatalog.xmlEscape(address)}</serialNumber>" +
            "<UDN>$udn</UDN>" +
            "<serviceList>" +
            serviceDescription(
                DlnaSsdpProtocol.CONTENT_DIRECTORY,
                "urn:upnp-org:serviceId:ContentDirectory",
                CONTENT_DIRECTORY_SCPD_PATH,
                CONTENT_DIRECTORY_CONTROL_PATH,
                CONTENT_DIRECTORY_EVENT_PATH
            ) +
            serviceDescription(
                DlnaSsdpProtocol.CONNECTION_MANAGER,
                "urn:upnp-org:serviceId:ConnectionManager",
                CONNECTION_MANAGER_SCPD_PATH,
                CONNECTION_MANAGER_CONTROL_PATH,
                CONNECTION_MANAGER_EVENT_PATH
            ) +
            "</serviceList></device></root>"
    }

    private fun serviceDescription(
        type: String,
        id: String,
        scpd: String,
        control: String,
        event: String
    ): String =
        "<service><serviceType>$type</serviceType><serviceId>$id</serviceId>" +
            "<SCPDURL>$scpd</SCPDURL><controlURL>$control</controlURL><eventSubURL>$event</eventSubURL></service>"

    private fun writeResponse(
        socket: Socket,
        status: Int,
        reason: String,
        body: String,
        contentType: String = TEXT_CONTENT_TYPE,
        headOnly: Boolean = false,
        extraHeaders: List<String> = emptyList()
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val output = BufferedOutputStream(socket.getOutputStream())
        val response = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            if (contentType.isNotBlank()) append("Content-Type: $contentType\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Connection: close\r\n")
            append("Cache-Control: no-store\r\n")
            extraHeaders.forEach { append(it).append("\r\n") }
            append("\r\n")
        }
        output.write(response.toByteArray(Charsets.US_ASCII))
        if (!headOnly) output.write(bytes)
        output.flush()
    }

    private fun startSsdp(address: Inet4Address) {
        val networkInterface = NetworkInterface.getByInetAddress(address)
            ?: throw IllegalStateException("Pro Wi-Fi rozhraní telefonu nebylo možné spustit DLNA vyhledávání.")
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifi != null && wifi.isWifiEnabled) {
            multicastLock = wifi.createMulticastLock("PureCast-DLNA-MediaServer").apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        val socket = MulticastSocket(null)
        try {
            socket.reuseAddress = true
            WifiNetworkResolver.networkForAddress(appContext, address)?.let { network ->
                network.bindSocket(socket)
            }
            socket.bind(InetSocketAddress(SSDP_PORT))
            socket.networkInterface = networkInterface
            socket.timeToLive = SSDP_TTL
            socket.soTimeout = SSDP_RECEIVE_TIMEOUT_MS
            val group = InetAddress.getByName(SSDP_GROUP)
            socket.joinGroup(InetSocketAddress(group, SSDP_PORT), networkInterface)
            ssdpSocket = socket
            ssdpThread = Thread({ ssdpLoop(socket) }, "PureCast-SSDP").apply {
                isDaemon = true
                start()
            }
        } catch (error: Exception) {
            runCatching { socket.close() }
            multicastLock?.let { lock -> runCatching { if (lock.isHeld) lock.release() } }
            multicastLock = null
            throw IllegalStateException(
                "Nepodařilo se spustit DLNA/SSDP multicast. Zkontroluj, zda je telefon připojený k domácí Wi-Fi.",
                error
            )
        }
    }

    private fun ssdpLoop(socket: MulticastSocket) {
        var nextAliveAt = System.currentTimeMillis() + SSDP_ALIVE_INTERVAL_MS
        while (!socket.isClosed) {
            try {
                val buffer = ByteArray(MAX_SSDP_PACKET_BYTES)
                val packet = DatagramPacket(buffer, buffer.size)
                socket.receive(packet)
                val message = String(packet.data, packet.offset, packet.length, Charsets.US_ASCII)
                handleMSearch(socket, packet, message)
            } catch (_: SocketTimeoutException) {
                // Periodically refresh ssdp:alive advertisements.
            } catch (_: SocketException) {
                if (socket.isClosed) return
            } catch (_: Exception) {
                if (socket.isClosed) return
            }
            if (!socket.isClosed && System.currentTimeMillis() >= nextAliveAt) {
                sendNotifications(socket, "ssdp:alive")
                nextAliveAt = System.currentTimeMillis() + SSDP_ALIVE_INTERVAL_MS
            }
        }
    }

    private fun handleMSearch(socket: MulticastSocket, packet: DatagramPacket, message: String) {
        val firstLine = message.lineSequence().firstOrNull().orEmpty()
        if (!firstLine.startsWith("M-SEARCH ", ignoreCase = true)) return
        val headers = parseSsdpHeaders(message)
        if (!headers["man"].orEmpty().contains("ssdp:discover", ignoreCase = true)) return
        val searchTarget = headers["st"]?.trim().orEmpty()
        val udn = deviceUdn ?: return
        val targets = DlnaSsdpProtocol.targetsForSearch(searchTarget, udn)
        if (targets.isEmpty()) return
        val mxSeconds = headers["mx"]?.toIntOrNull()?.coerceIn(0, 3) ?: 1
        if (mxSeconds > 0) Thread.sleep(minOf(180L, mxSeconds * 60L))
        targets.forEach { target ->
            val response = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("CACHE-CONTROL: max-age=$SSDP_MAX_AGE_SECONDS\r\n")
                append("DATE: ").append(java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(
                    java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC)
                )).append("\r\n")
                append("EXT:\r\n")
                append("LOCATION: ").append(deviceLocation()).append("\r\n")
                append("SERVER: ").append(serverHeader()).append("\r\n")
                append("ST: ").append(target).append("\r\n")
                append("USN: ").append(DlnaSsdpProtocol.uniqueServiceName(udn, target)).append("\r\n")
                append("BOOTID.UPNP.ORG: 1\r\n")
                append("CONFIGID.UPNP.ORG: 1\r\n\r\n")
            }.toByteArray(Charsets.US_ASCII)
            runCatching {
                socket.send(DatagramPacket(response, response.size, packet.address, packet.port))
            }
        }
    }

    private fun parseSsdpHeaders(message: String): Map<String, String> =
        message.lineSequence().drop(1).mapNotNull { line ->
            val colon = line.indexOf(':')
            if (colon <= 0) null
            else line.substring(0, colon).trim().lowercase() to line.substring(colon + 1).trim()
        }.toMap()

    private fun announceAlive() {
        ssdpSocket?.let { sendNotifications(it, "ssdp:alive") }
    }

    private fun announceByebye() {
        ssdpSocket?.let { sendNotifications(it, "ssdp:byebye") }
    }

    private fun sendNotifications(socket: MulticastSocket, nts: String) {
        val address = localAddress ?: return
        val udn = deviceUdn ?: return
        val location = deviceLocation()
        val group = runCatching { InetAddress.getByName(SSDP_GROUP) }.getOrNull() ?: return
        val targets = DlnaSsdpProtocol.targetsForSearch("ssdp:all", udn)
        targets.forEach { target ->
            val message = buildString {
                append("NOTIFY * HTTP/1.1\r\n")
                append("HOST: $SSDP_GROUP:$SSDP_PORT\r\n")
                append("CACHE-CONTROL: max-age=$SSDP_MAX_AGE_SECONDS\r\n")
                append("LOCATION: ").append(location).append("\r\n")
                append("NT: ").append(target).append("\r\n")
                append("NTS: ").append(nts).append("\r\n")
                append("SERVER: ").append(serverHeader()).append("\r\n")
                append("USN: ").append(DlnaSsdpProtocol.uniqueServiceName(udn, target)).append("\r\n")
                append("BOOTID.UPNP.ORG: 1\r\n")
                append("CONFIGID.UPNP.ORG: 1\r\n\r\n")
            }.toByteArray(Charsets.US_ASCII)
            runCatching {
                socket.send(DatagramPacket(message, message.size, group, SSDP_PORT))
            }
        }
    }

    private fun deviceLocation(): String {
        val base = httpBaseUrl ?: return ""
        return base + DEVICE_DESCRIPTION_PATH
    }

    private fun serverHeader(): String =
        "Android/${Build.VERSION.RELEASE} UPnP/1.0 DLNADOC/1.50 PureCast/${BuildConfig.VERSION_NAME}"

    private fun pruneSubscriptions() {
        val now = System.currentTimeMillis()
        subscriptions.entries.removeIf { it.value.expiresAtMillis <= now }
    }

    private fun safeContentType(value: String): String {
        val normalized = value.substringBefore(';').trim().lowercase()
        val slash = normalized.indexOf('/')
        if (slash <= 0 || slash != normalized.lastIndexOf('/')) return "application/octet-stream"
        val valid = normalized.indices.all { index ->
            val character = normalized[index]
            index == slash || character in 'a'..'z' || character in '0'..'9' ||
                character in "!#&^_.+-"
        }
        return if (valid) normalized else "application/octet-stream"
    }

    override fun close() = stop()

    companion object {
        private const val MAX_MEDIA_ITEMS = 150
        private const val MAX_DIAGNOSTIC_ENTRIES = 60
        private const val DIAGNOSTIC_TAG = "PureCast-DLNA"
        private const val MAX_HEADER_BYTES = 16_384
        private const val MAX_SOAP_BODY_BYTES = 1_048_576
        private const val HTTP_READ_TIMEOUT_MS = 20_000
        private const val MIN_CLIENT_THREADS = 2
        private const val MAX_CLIENT_THREADS = 8
        private const val MAX_QUEUED_CLIENTS = 32
        private const val CLIENT_KEEP_ALIVE_SECONDS = 30L
        private const val STREAM_BUFFER_SIZE = 64 * 1024
        private const val SSDP_GROUP = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val SSDP_TTL = 2
        private const val SSDP_MAX_AGE_SECONDS = 1800
        private const val SSDP_RECEIVE_TIMEOUT_MS = 1000
        private const val SSDP_ALIVE_INTERVAL_MS = 900_000L
        private const val MAX_SSDP_PACKET_BYTES = 8_192
        private const val GENA_MAX_SEQUENCE = 4_294_967_295L
        private const val GENA_CONNECT_TIMEOUT_MS = 1_500
        private const val GENA_READ_TIMEOUT_MS = 1_500
        private const val SOAP_NAMESPACE = "http://schemas.xmlsoap.org/soap/envelope/"
        private const val XML_CONTENT_TYPE = "text/xml; charset=\"utf-8\""
        private const val SOAP_CONTENT_TYPE = "text/xml; charset=\"utf-8\""
        private const val TEXT_CONTENT_TYPE = "text/plain; charset=utf-8"
        private const val DEVICE_DESCRIPTION_PATH = "/dlna/device.xml"
        private const val CONTENT_DIRECTORY_SCPD_PATH = "/dlna/content-directory.xml"
        private const val CONNECTION_MANAGER_SCPD_PATH = "/dlna/connection-manager.xml"
        private const val CONTENT_DIRECTORY_CONTROL_PATH = "/dlna/control/content-directory"
        private const val CONNECTION_MANAGER_CONTROL_PATH = "/dlna/control/connection-manager"
        private const val CONTENT_DIRECTORY_EVENT_PATH = "/dlna/event/content-directory"
        private const val CONNECTION_MANAGER_EVENT_PATH = "/dlna/event/connection-manager"
        private const val MEDIA_PATH_PREFIX = "/dlna/media"
        private val GET_METHODS = setOf("GET", "HEAD")
        private val DLNA_FEATURES =
            "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"

        private const val CONTENT_DIRECTORY_SCPD = """<?xml version="1.0" encoding="utf-8"?>
<scpd xmlns="urn:schemas-upnp-org:service-1-0">
 <specVersion><major>1</major><minor>0</minor></specVersion>
 <actionList>
  <action><name>Browse</name><argumentList>
   <argument><name>ObjectID</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_ObjectID</relatedStateVariable></argument>
   <argument><name>BrowseFlag</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_BrowseFlag</relatedStateVariable></argument>
   <argument><name>Filter</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_Filter</relatedStateVariable></argument>
   <argument><name>StartingIndex</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_Index</relatedStateVariable></argument>
   <argument><name>RequestedCount</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_Count</relatedStateVariable></argument>
   <argument><name>SortCriteria</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_SortCriteria</relatedStateVariable></argument>
   <argument><name>Result</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Result</relatedStateVariable></argument>
   <argument><name>NumberReturned</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Count</relatedStateVariable></argument>
   <argument><name>TotalMatches</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Count</relatedStateVariable></argument>
   <argument><name>UpdateID</name><direction>out</direction><relatedStateVariable>SystemUpdateID</relatedStateVariable></argument>
  </argumentList></action>
  <action><name>GetSystemUpdateID</name><argumentList>
   <argument><name>Id</name><direction>out</direction><relatedStateVariable>SystemUpdateID</relatedStateVariable></argument>
  </argumentList></action>
  <action><name>GetSearchCapabilities</name><argumentList>
   <argument><name>SearchCaps</name><direction>out</direction><relatedStateVariable>SearchCapabilities</relatedStateVariable></argument>
  </argumentList></action>
  <action><name>GetSortCapabilities</name><argumentList>
   <argument><name>SortCaps</name><direction>out</direction><relatedStateVariable>SortCapabilities</relatedStateVariable></argument>
  </argumentList></action>
 </actionList>
 <serviceStateTable>
  <stateVariable sendEvents="yes"><name>SystemUpdateID</name><dataType>ui4</dataType><defaultValue>1</defaultValue></stateVariable>
  <stateVariable sendEvents="no"><name>SearchCapabilities</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>SortCapabilities</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_ObjectID</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="no">
   <name>A_ARG_TYPE_BrowseFlag</name><dataType>string</dataType>
   <allowedValueList>
    <allowedValue>BrowseMetadata</allowedValue>
    <allowedValue>BrowseDirectChildren</allowedValue>
   </allowedValueList>
  </stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_Filter</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_Index</name><dataType>ui4</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_Count</name><dataType>ui4</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_SortCriteria</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_Result</name><dataType>string</dataType></stateVariable>
 </serviceStateTable>
</scpd>"""

        private const val CONNECTION_MANAGER_SCPD = """<?xml version="1.0" encoding="utf-8"?>
<scpd xmlns="urn:schemas-upnp-org:service-1-0">
 <specVersion><major>1</major><minor>0</minor></specVersion>
 <actionList>
  <action><name>GetProtocolInfo</name><argumentList>
   <argument><name>Source</name><direction>out</direction><relatedStateVariable>SourceProtocolInfo</relatedStateVariable></argument>
   <argument><name>Sink</name><direction>out</direction><relatedStateVariable>SinkProtocolInfo</relatedStateVariable></argument>
  </argumentList></action>
  <action><name>GetCurrentConnectionIDs</name><argumentList>
   <argument><name>ConnectionIDs</name><direction>out</direction><relatedStateVariable>CurrentConnectionIDs</relatedStateVariable></argument>
  </argumentList></action>
  <action><name>GetCurrentConnectionInfo</name><argumentList>
   <argument><name>ConnectionID</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_ConnectionID</relatedStateVariable></argument>
   <argument><name>RcsID</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_RcsID</relatedStateVariable></argument>
   <argument><name>AVTransportID</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_AVTransportID</relatedStateVariable></argument>
   <argument><name>ProtocolInfo</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_ProtocolInfo</relatedStateVariable></argument>
   <argument><name>PeerConnectionManager</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_ConnectionManager</relatedStateVariable></argument>
   <argument><name>PeerConnectionID</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_ConnectionID</relatedStateVariable></argument>
   <argument><name>Direction</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Direction</relatedStateVariable></argument>
   <argument><name>Status</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_ConnectionStatus</relatedStateVariable></argument>
  </argumentList></action>
 </actionList>
 <serviceStateTable>
  <stateVariable sendEvents="yes"><name>SourceProtocolInfo</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="yes"><name>SinkProtocolInfo</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="yes"><name>CurrentConnectionIDs</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_ConnectionID</name><dataType>i4</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_RcsID</name><dataType>i4</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_AVTransportID</name><dataType>i4</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_ProtocolInfo</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_ConnectionManager</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_Direction</name><dataType>string</dataType></stateVariable>
  <stateVariable sendEvents="no"><name>A_ARG_TYPE_ConnectionStatus</name><dataType>string</dataType></stateVariable>
 </serviceStateTable>
</scpd>"""
    }
}
