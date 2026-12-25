package com.admiral456.purecast.server

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.admiral456.purecast.media.MediaFile
import com.admiral456.purecast.network.WifiNetworkResolver
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private data class PublishedMedia(
    val media: MediaFile,
    val expiresAtMillis: Long,
    val transferCoverage: MediaTransferCoverage = MediaTransferCoverage()
)

private data class AmbientMediaItem(
    val token: String,
    val title: String,
    val mimeType: String,
    val isVideo: Boolean
)

private data class PublishedAmbientSlideshow(
    val media: List<AmbientMediaItem>,
    val intervalSeconds: Int,
    val repeat: Boolean,
    val shuffle: Boolean,
    val style: String,
    val expiresAtMillis: Long
)

class LocalMediaServer(private val context: Context) : Closeable {
    private val mediaByToken = ConcurrentHashMap<String, PublishedMedia>()
    private val ambientSlideshows = ConcurrentHashMap<String, PublishedAmbientSlideshow>()
    private val tvPairingRegistry = TvPairingRegistry()
    private val clientSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val clientExecutor: ExecutorService = ThreadPoolExecutor(
        MIN_CLIENT_THREADS,
        MAX_CLIENT_THREADS,
        CLIENT_KEEP_ALIVE_SECONDS,
        TimeUnit.SECONDS,
        ArrayBlockingQueue(MAX_QUEUED_CLIENTS),
        ThreadFactory { task ->
            Thread(task, "PureCast-HTTP-client").apply { isDaemon = true }
        },
        ThreadPoolExecutor.AbortPolicy()
    )
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var acceptThread: Thread? = null
    @Volatile private var boundAddress: Inet4Address? = null

    @Synchronized
    fun publish(media: MediaFile): String {
        val address = findLocalIpv4()
            ?: throw IllegalStateException("Telefon není připojený k použitelné místní IPv4 síti.")
        val server = ensureServer(address)
        val token = MediaTokenGenerator.create()
        mediaByToken[token] = PublishedMedia(media, System.currentTimeMillis() + TOKEN_LIFETIME_MS)
        tvPairingRegistry.create(token)
        pruneExpiredTokens()
        return "http://" + address.hostAddress + ":" + server.localPort + "/media/" + token
    }

    @Synchronized
    fun publishAmbientSlideshow(
        media: List<MediaFile>,
        intervalSeconds: Int,
        repeat: Boolean,
        shuffle: Boolean,
        style: String
    ): String {
        require(media.isNotEmpty()) { "Pro prezentaci vyber alespoň jednu fotografii nebo video." }
        require(media.size <= MAX_AMBIENT_ITEMS) {
            "Prezentace může obsahovat nejvýše $MAX_AMBIENT_ITEMS položek."
        }
        require(media.all { it.isPlayableMedia }) {
            "Ambient prezentace přijímá pouze rozpoznané fotografie a videa."
        }
        require(intervalSeconds in MIN_AMBIENT_INTERVAL_SECONDS..MAX_AMBIENT_INTERVAL_SECONDS) {
            "Interval prezentace musí být mezi 3 a 60 sekundami."
        }
        val address = findLocalIpv4()
            ?: throw IllegalStateException("Telefon není připojený k použitelné místní IPv4 síti.")
        val server = ensureServer(address)
        val expiresAt = System.currentTimeMillis() + TOKEN_LIFETIME_MS
        val items = media.map { item ->
            val mediaToken = MediaTokenGenerator.create()
            mediaByToken[mediaToken] = PublishedMedia(item, expiresAt)
            AmbientMediaItem(
                token = mediaToken,
                title = item.displayName,
                mimeType = item.mimeType,
                isVideo = item.isVideo
            )
        }
        val slideshowToken = MediaTokenGenerator.create()
        val safeStyle = style.takeIf { it in AMBIENT_STYLES } ?: "minimal"
        ambientSlideshows[slideshowToken] = PublishedAmbientSlideshow(
            media = items,
            intervalSeconds = intervalSeconds,
            repeat = repeat,
            shuffle = shuffle,
            style = safeStyle,
            expiresAtMillis = expiresAt
        )
        pruneExpiredTokens()
        return "http://${address.hostAddress}:${server.localPort}/ambient/$slideshowToken"
    }

    fun browserPlayerUrl(mediaUrl: String): String {
        val parsed = Uri.parse(mediaUrl)
        val token = parsed.lastPathSegment ?: return mediaUrl
        return parsed.buildUpon().path("/tv/$token").build().toString()
    }

    /**
     * Waits until a TV has successfully received every byte of the published
     * media resource. This is used by photo presentations so the display timer
     * cannot expire before the TV has actually downloaded the image.
     */
    suspend fun awaitMediaDelivered(
        mediaUrl: String,
        timeoutMs: Long = MEDIA_DELIVERY_TIMEOUT_MS
    ): Boolean {
        require(timeoutMs in 1L..MAX_MEDIA_DELIVERY_TIMEOUT_MS) {
            "Časový limit přenosu média je mimo povolený rozsah."
        }
        val uri = Uri.parse(mediaUrl)
        if (!uri.path.orEmpty().startsWith("/media/")) return false
        val token = uri.lastPathSegment?.takeIf { it.matches(TOKEN_PATTERN) } ?: return false
        val published = mediaByToken[token] ?: return false
        return withTimeoutOrNull(timeoutMs) {
            while (!published.transferCoverage.isComplete()) {
                delay(MEDIA_DELIVERY_POLL_INTERVAL_MS)
            }
            true
        } ?: false
    }


    fun verifyBrowserPairing(browserUrl: String, code: String): TvPairingResult {
        val token = tokenFromUrl(browserUrl) ?: return TvPairingResult.NOT_FOUND
        return tvPairingRegistry.verify(token, code)
    }

    fun queueBrowserCommand(
        browserUrl: String,
        action: TvRemoteAction,
        positionSeconds: Long? = null
    ): Boolean {
        val token = tokenFromUrl(browserUrl) ?: return false
        return tvPairingRegistry.enqueue(token, action, positionSeconds)
    }

    private fun tokenFromUrl(value: String): String? =
        Uri.parse(value).lastPathSegment?.takeIf { it.matches(TOKEN_PATTERN) }

    @Synchronized
    private fun ensureServer(address: Inet4Address): ServerSocket {
        serverSocket?.takeIf { !it.isClosed && boundAddress == address }?.let { return it }
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        if (boundAddress != null && boundAddress != address) {
            tvPairingRegistry.clear()
            clientSockets.forEach { client ->
                try {
                    client.close()
                } catch (_: Exception) {
                }
            }
            clientSockets.clear()
            mediaByToken.clear()
            ambientSlideshows.clear()
        }
        val socket = ServerSocket()
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(address, 0))
        serverSocket = socket
        boundAddress = address
        acceptThread = Thread({ acceptLoop(socket) }, "PureCast-HTTP").apply {
            isDaemon = true
            start()
        }
        return socket
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            try {
                val client = server.accept()
                clientSockets.add(client)
                try {
                    clientExecutor.execute {
                        try {
                            handleClient(client)
                        } finally {
                            clientSockets.remove(client)
                        }
                    }
                } catch (_: RejectedExecutionException) {
                    clientSockets.remove(client)
                    try {
                        writeSimpleResponse(client, 503, "Server Busy")
                    } catch (_: Exception) {
                    } finally {
                        try {
                            client.close()
                        } catch (_: Exception) {
                        }
                    }
                }
            } catch (_: Exception) {
                if (!server.isClosed) continue
                return
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 20_000
            val headerBytes = ByteArrayOutputStream()
            var matched = 0
            val terminator = byteArrayOf(13, 10, 13, 10)
            val input = client.getInputStream()

            while (headerBytes.size() < MAX_HEADER_BYTES) {
                val next = input.read()
                if (next < 0) return
                headerBytes.write(next)
                matched = when {
                    next == terminator[matched].toInt() -> matched + 1
                    next == 13 -> 1
                    else -> 0
                }
                if (matched == terminator.size) break
            }
            if (matched != terminator.size) {
                writeSimpleResponse(client, 431, "Request Header Fields Too Large")
                return
            }

            val lines = String(headerBytes.toByteArray(), Charsets.ISO_8859_1).split("\r\n")
            val request = lines.firstOrNull()?.split(' ') ?: return
            val method = request.getOrNull(0)?.uppercase().orEmpty()
            val target = request.getOrNull(1).orEmpty()
            if (method != "GET" && method != "HEAD") {
                writeSimpleResponse(client, 405, "Method Not Allowed")
                return
            }

            val path = target.substringBefore('?')
            val match = MEDIA_PATH.matchEntire(path) ?: run {
                writeSimpleResponse(client, 404, "Not Found")
                return
            }
            val route = match.groupValues[1]
            val token = match.groupValues[2]
            if (route == "ambient") {
                val slideshow = ambientSlideshows[token]
                if (slideshow == null || slideshow.expiresAtMillis < System.currentTimeMillis()) {
                    ambientSlideshows.remove(token)
                    writeSimpleResponse(client, 404, "Slideshow Link Expired")
                } else {
                    writeAmbientSlideshow(client, method, slideshow)
                }
                return
            }
            val published = mediaByToken[token]
            if (published == null || published.expiresAtMillis < System.currentTimeMillis()) {
                mediaByToken.remove(token)
                tvPairingRegistry.remove(token)
                writeSimpleResponse(client, 404, "Media Link Expired")
                return
            }

            if (route == "pair-qr") {
                writePairingQr(client, method, token)
                return
            }
            if (route == "tv") {
                val ticket = tvPairingRegistry.ticket(token)
                writeBrowserPlayer(client, method, token, published.media, ticket?.code.orEmpty())
                return
            }
            if (route == "control") {
                if (method != "GET") {
                    writeSimpleResponse(client, 405, "Method Not Allowed")
                    return
                }
                writeBrowserCommands(client, token)
                return
            }

            val headers = lines.drop(1).mapNotNull { line ->
                val colon = line.indexOf(':')
                if (colon <= 0) null else {
                    line.substring(0, colon).trim().lowercase() to line.substring(colon + 1).trim()
                }
            }.toMap()

            val asset = try {
                openMediaDescriptor(published.media.uri)
            } catch (_: Exception) {
                null
            }
            if (asset == null) {
                writeSimpleResponse(client, 404, "Media Not Available")
                return
            }

            asset.use { descriptor ->
                val totalLength = if (descriptor.length >= 0L) {
                    descriptor.length
                } else {
                    published.media.sizeBytes ?: -1L
                }
                val rangeHeader = headers["range"]
                val rangePlan = RangeRequestPolicy.resolve(rangeHeader, totalLength)
                val range = rangePlan.range

                if (rangePlan.unsatisfiable) {
                    val output = BufferedOutputStream(client.getOutputStream())
                    output.write(
                        ("HTTP/1.1 416 Range Not Satisfiable\r\n" +
                            "Content-Range: bytes */$totalLength\r\n" +
                            "Content-Length: 0\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                    )
                    output.flush()
                    return
                }

                val start = range?.start ?: 0L
                val contentLength = range?.length ?: totalLength
                val status = if (range != null) "206 Partial Content" else "200 OK"
                val output = BufferedOutputStream(client.getOutputStream())
                val response = StringBuilder()
                    .append("HTTP/1.1 ").append(status).append("\r\n")
                    .append("Content-Type: ").append(safeContentType(published.media.mimeType)).append("\r\n")
                    .append("Content-Disposition: inline\r\n")
                    .append("Accept-Ranges: ").append(if (totalLength > 0L) "bytes" else "none").append("\r\n")
                    .append(
                        "transferMode.dlna.org: " +
                            (if (published.media.isImage) "Interactive" else "Streaming") + "\r\n"
                    )
                    .append("Cache-Control: no-store\r\n")
                    .append("X-Content-Type-Options: nosniff\r\n")
                    .append("Connection: close\r\n")
                if (headers["getcontentfeatures.dlna.org"]?.trim() == "1") {
                    response.append(
                        "contentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0;" +
                            "DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n"
                    )
                }
                if (contentLength >= 0L) {
                    response.append("Content-Length: ").append(contentLength).append("\r\n")
                }
                if (range != null) {
                    response.append("Content-Range: bytes ").append(range.start).append("-")
                        .append(range.endInclusive).append("/").append(totalLength).append("\r\n")
                }
                response.append("\r\n")
                output.write(response.toString().toByteArray(Charsets.US_ASCII))
                output.flush()

                if (method == "HEAD") return
                val bytesTransferred = descriptor.createInputStream().use { stream ->
                    MediaStreamTransfer.skipExactly(stream, start)
                    if (contentLength >= 0L) {
                        MediaStreamTransfer.copyExactly(stream, output, contentLength)
                        contentLength
                    } else {
                        stream.copyTo(output, BUFFER_SIZE)
                    }
                }
                output.flush()
                val deliveredLength = totalLength.takeIf { it > 0L } ?: bytesTransferred
                if (bytesTransferred > 0L && deliveredLength > 0L) {
                    published.transferCoverage.record(
                        start = start,
                        endInclusive = start + bytesTransferred - 1L,
                        totalLength = deliveredLength
                    )
                }
            }
        }
    }

    private fun openMediaDescriptor(uri: Uri): AssetFileDescriptor? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val file = uri.path?.let(::File) ?: return null
            if (!file.isFile) return null
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            return AssetFileDescriptor(descriptor, 0L, file.length())
        }
        return context.contentResolver.openAssetFileDescriptor(uri, "r")
    }

    private fun writeBrowserPlayer(socket: Socket, method: String, token: String, media: MediaFile, pairingCode: String) {
        val escapedName = htmlEscape(media.displayName)
        val safeMime = htmlEscape(safeContentType(media.mimeType))
        val mediaPath = "/media/$token"
        val controlPath = "/control/$token"
        val content = if (media.isImage) {
            "<img id=\"picture\" data-mime=\"$safeMime\" src=\"$mediaPath\" alt=\"$escapedName\">"
        } else if (media.isVideo) {
            "<video id=\"player\" controls autoplay playsinline preload=\"metadata\">" +
                "<source src=\"$mediaPath\" type=\"$safeMime\">" +
                "Tento prohlížeč neumí přehrát vložené video. " +
                "<a href=\"$mediaPath\">Zkusit otevřít originální soubor</a></video>"
        } else {
            "<p>Televizor neumí rozpoznat typ tohoto souboru: $escapedName</p>" +
                "<a href=\"$mediaPath\">Otevřít originální soubor</a>"
        }
        val script = when {
            media.isImage -> {
                """
                <script>
                  (() => {
                    const picture = document.getElementById('picture');
                    const result = document.getElementById('compatibility');
                    if (!picture || !result) return;
                    const mime = picture.getAttribute('data-mime') || 'obrazový soubor';
                    const loaded = () => {
                      const dimensions = picture.naturalWidth && picture.naturalHeight
                        ? ' Rozlišení: ' + picture.naturalWidth + ' × ' + picture.naturalHeight + '.'
                        : '';
                      result.textContent = 'Televizor zobrazil originální obrázek (' + mime + ').' + dimensions;
                    };
                    const failed = () => {
                      result.textContent = 'Prohlížeč televize nedokázal zobrazit ' + mime + '. Soubor zůstal beze změny; tento model možná nepodporuje jeho formát.';
                    };
                    picture.addEventListener('error', failed, { once: true });
                    if (picture.complete) {
                      if (picture.naturalWidth > 0) loaded(); else failed();
                    } else {
                      picture.addEventListener('load', loaded, { once: true });
                    }
                  })();
                </script>
                """.trimIndent()
            }
            media.isVideo -> {
                val retryDelays = (1..BrowserPlaybackRecoveryPolicy.MAX_RETRIES)
                    .joinToString(",") { BrowserPlaybackRecoveryPolicy.delayMillis(it).toString() }
                """
                <script>
                  (() => {
                    const player = document.getElementById('player');
                    const result = document.getElementById('compatibility');
                    if (!player || !result) return;
                    const mime = player.querySelector('source')?.type || '';
                    const controlUrl = '$controlPath';
                    const support = player.canPlayType(mime);
                    const retryDelays = [$retryDelays];
                    const maxRetries = ${BrowserPlaybackRecoveryPolicy.MAX_RETRIES};
                    let retryCount = 0;
                    let retryPending = false;
                    result.textContent = support === 'probably'
                      ? 'Prohlížeč pravděpodobně podporuje typ ' + mime + '. Konkrétní kodek a HDR se ověřují až při přehrávání.'
                      : support === 'maybe'
                        ? 'Prohlížeč uvádí možnou podporu ' + mime + '. Přesná kompatibilita není zaručena.'
                        : 'Prohlížeč nepotvrdil podporu ' + mime + '. PureCast soubor nepřevádí.';
                    player.addEventListener('waiting', () => {
                      result.textContent = 'Čekám na další data z telefonu. Původní soubor se nepřevádí.';
                    });
                    player.addEventListener('error', () => {
                      const networkFailure = player.error?.code === 2;
                      if (networkFailure && retryCount < maxRetries && !retryPending) {
                        const retryIndex = retryCount;
                        retryCount += 1;
                        retryPending = true;
                        const resumeAt = Number.isFinite(player.currentTime) ? player.currentTime : 0;
                        const shouldResume = !player.paused;
                        result.textContent = 'Síťové spojení se přerušilo. Obnovuji přehrávání (' +
                          retryCount + '/' + maxRetries + ')…';
                        window.setTimeout(() => {
                          player.addEventListener('loadedmetadata', () => {
                            if (resumeAt > 0 && Number.isFinite(player.duration)) {
                              try {
                                player.currentTime = Math.min(resumeAt, player.duration);
                              } catch (_) {
                                // Some TV browser engines do not allow seeking immediately.
                              }
                            }
                            if (shouldResume) player.play().catch(() => {});
                          }, { once: true });
                          retryPending = false;
                          player.load();
                        }, retryDelays[retryIndex]);
                        return;
                      }
                      result.textContent = networkFailure
                        ? 'Přehrávání se nepodařilo obnovit po několika pokusech. Zkontroluj Wi-Fi telefonu a znovu odešli soubor do televize.'
                        : 'Přehrávání selhalo. Televizor pravděpodobně nepodporuje tento formát nebo kodek. PureCast kvalitu nesnižuje.';
                    });
                    player.addEventListener('playing', () => {
                      retryCount = 0;
                      retryPending = false;
                    });
                    player.addEventListener('loadedmetadata', () => {
                      if (player.videoWidth && player.videoHeight) {
                        result.textContent = 'Přehrávač načetl video. Rozlišení: ' +
                          player.videoWidth + ' × ' + player.videoHeight + '. Zdroj zůstává originální.';
                      }
                    });
                    const applyCommand = command => {
                      switch (command.action) {
                        case 'play': player.play().catch(() => {}); break;
                        case 'pause': player.pause(); break;
                        case 'stop': player.pause(); try { player.currentTime = 0; } catch (_) {} break;
                        case 'seek':
                          if (Number.isFinite(command.positionSeconds) && Number.isFinite(player.duration)) {
                            try { player.currentTime = Math.max(0, Math.min(command.positionSeconds, player.duration)); } catch (_) {}
                          }
                          break;
                      }
                    };
                    const pollRemoteCommands = async () => {
                      try {
                        const response = await fetch(controlUrl, { cache: 'no-store' });
                        if (response.ok) {
                          const payload = await response.json();
                          if (payload.paired) {
                            const pairingPanel = document.querySelector('.pairing');
                            if (pairingPanel) pairingPanel.innerHTML = '<span>Televizor je spárovaný s telefonem.</span>';
                            if (Array.isArray(payload.commands)) payload.commands.forEach(applyCommand);
                          }
                        }
                      } catch (_) {
                        // A temporary lost poll must not interrupt direct media playback.
                      } finally {
                        window.setTimeout(pollRemoteCommands, 900);
                      }
                    };
                    window.setTimeout(pollRemoteCommands, 900);
                  })();
                </script>
                """.trimIndent()
            }
            else -> ""
        }
        val pairingQrPath = "/pair-qr/$token"
        val pairingPanel = if (pairingCode.isNotBlank() && media.isVideo) {
            """<section class="pairing"><div class="pairing-content"><div class="pairing-code"><span>Jednorázový kód pro PureCast</span><strong>$pairingCode</strong><small>Zadej tento kód v aplikaci PureCast v telefonu. QR kód můžeš naskenovat fotoaparátem. Platí 5 minut.</small></div><img class="pairing-qr" src="$pairingQrPath" alt="QR kód pro spárování s PureCast"></div><small>Naskenuj QR kód fotoaparátem telefonu. Otevře se aplikace PureCast a televizor se spáruje automaticky.</small></section>"""
        } else {
            ""
        }
        val pageClass = if (media.isImage) "photo-mode" else "media-mode"
        val compatibilityPanel = if (media.isImage || media.isVideo) {
            "<p id=\"compatibility\" class=\"compatibility\">Ověřuji zobrazení originálního souboru v televizoru…</p>"
        } else {
            "<p class=\"compatibility\">Televizor nemusí tento typ souboru podporovat.</p>"
        }
        val html = """
            <!doctype html>
            <html lang="cs">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <meta name="color-scheme" content="dark">
              <title>PureCast – $escapedName</title>
              <style>
                *{box-sizing:border-box}
                html,body{margin:0;width:100%;height:100%;min-height:100%;background:#080b13;color:#fff;font-family:system-ui,-apple-system,sans-serif}
                body{display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:100vh;padding:76px 22px 26px;gap:18px}
                header{position:fixed;top:0;left:0;right:0;display:flex;align-items:center;gap:12px;padding:18px 24px;background:rgba(8,11,19,.94);border-bottom:1px solid #20283a}
                .logo{width:34px;height:34px;border-radius:11px;display:grid;place-items:center;background:linear-gradient(135deg,#4059d6,#087f8c);font-weight:800}
                h1{font-size:16px;font-weight:650;margin:0;overflow-wrap:anywhere}
                .subtitle{font-size:12px;color:#9eabc5;margin-top:3px}
                main{width:min(100%,1400px);display:flex;flex-direction:column;align-items:center;gap:14px}
                .frame{display:flex;align-items:center;justify-content:center;width:100%;min-height:42vh;max-height:75vh;background:#000;border:1px solid #293248;border-radius:18px;overflow:hidden}
                img{max-width:100%;max-height:72vh;object-fit:contain}
                video{width:100%;height:auto;max-height:75vh;object-fit:contain;background:#000}
                .compatibility{width:100%;margin:0;padding:12px 15px;border:1px solid #293248;border-radius:12px;color:#bdc9e0;font-size:13px;line-height:1.5;background:#121a2a}
                .pairing{width:100%;display:flex;flex-direction:column;align-items:center;gap:12px;padding:14px;border:1px solid #4059d6;border-radius:14px;background:#121a2a;text-align:center}.pairing-content{display:flex;align-items:center;justify-content:center;gap:22px;flex-wrap:wrap}.pairing-code{display:flex;flex-direction:column;align-items:center;gap:5px}.pairing span{font-size:12px;color:#bdc9e0}.pairing strong{font-size:36px;letter-spacing:9px;color:#fff;font-variant-numeric:tabular-nums}.pairing small{font-size:11px;line-height:1.4;color:#9eabc5}.pairing-qr{width:190px;height:190px;max-width:42vw;max-height:42vw;padding:7px;border-radius:10px;background:#fff;image-rendering:pixelated}
                .quality{font-size:12px;color:#8592ac;text-align:center}
                a{color:#aebeff}
                body.photo-mode{display:block;width:100vw;height:100vh;height:100dvh;min-height:0;padding:0;gap:0;overflow:hidden;background:#000}
                body.photo-mode header,body.photo-mode .compatibility,body.photo-mode .quality{display:none}
                body.photo-mode main{display:block;width:100vw;height:100vh;height:100dvh;margin:0;padding:0;gap:0}
                body.photo-mode .frame{display:block;width:100%;height:100%;min-height:100%;max-height:none;border:0;border-radius:0;background:#000}
                body.photo-mode .frame img{display:block;width:100%;height:100%;max-width:none;max-height:none;object-fit:contain;object-position:center;background:#000}
              </style>
            </head>
            <body class="$pageClass">
              <header>
                <div class="logo">PC</div>
                <div><h1>PureCast · $escapedName</h1><div class="subtitle">Přehrávání originálního souboru v místní síti</div></div>
              </header>
              <main>
                <div class="frame">$content</div>
                $compatibilityPanel
                $pairingPanel
                <div class="quality">Bez cloudu · Bez překódování · Původní soubor</div>
              </main>
              $script
            </body>
            </html>
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val output = BufferedOutputStream(socket.getOutputStream())
        output.write(
            ("HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${html.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
        )
        if (method != "HEAD") output.write(html)
        output.flush()
    }

    private fun writeAmbientSlideshow(
        socket: Socket,
        method: String,
        slideshow: PublishedAmbientSlideshow
    ) {
        val itemsJson = JSONArray().apply {
            slideshow.media.forEach { item ->
                put(JSONObject()
                    .put("url", "/media/${item.token}")
                    .put("title", item.title)
                    .put("mimeType", item.mimeType)
                    .put("isVideo", item.isVideo))
            }
        }.toString()
            .replace("<", "\\u003c")
            .replace(">", "\\u003e")
            .replace("&", "\\u0026")
        val repeatValue = if (slideshow.repeat) "true" else "false"
        val shuffleValue = if (slideshow.shuffle) "true" else "false"
        val html = """
            <!doctype html>
            <html lang="cs">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <meta name="color-scheme" content="dark">
              <title>PureCast – Ambient Mode</title>
              <style>
                *{box-sizing:border-box}
                html,body{margin:0;width:100%;height:100%;overflow:hidden;background:#05070d;color:#fff;font-family:system-ui,-apple-system,sans-serif}
                body{display:flex;flex-direction:column;justify-content:space-between}
                header{position:absolute;z-index:2;top:0;left:0;right:0;display:flex;justify-content:space-between;align-items:center;padding:18px 24px;color:#c5cde0;background:linear-gradient(180deg,rgba(0,0,0,.68),transparent);font-size:13px;letter-spacing:.08em}
                main{position:absolute;inset:0;display:grid;place-items:center;padding:0}
                #photo,#video{display:block;max-width:100vw;max-height:100vh;width:100vw;height:100vh;object-fit:contain;object-position:center;opacity:0;transition:opacity .7s ease;background:#000}
                #photo.shown,#video.shown{opacity:1}
                #photo{display:block}
                #video{display:none;background:#000}
                .cinematic #photo,.cinematic #video{object-fit:cover}
                .gallery main,.elegant main{padding:0}
                #overlay{position:absolute;z-index:2;left:0;right:0;bottom:0;padding:64px 32px 28px;background:linear-gradient(transparent,rgba(0,0,0,.72));opacity:0;transition:opacity .25s}
                .elegant #overlay,.gallery #overlay,.cinematic #overlay{opacity:1}
                #title{font-size:clamp(15px,2.2vw,28px);font-weight:600;overflow-wrap:anywhere}
                #clock{margin-top:5px;color:#d4d9e5;font-size:clamp(12px,1.3vw,17px)}
                #counter{font-variant-numeric:tabular-nums}
                footer{position:absolute;z-index:3;bottom:14px;left:0;right:0;display:flex;justify-content:center;gap:12px;opacity:0;transition:opacity .2s}
                body:focus-within footer,body:hover footer{opacity:1}
                button{border:1px solid rgba(255,255,255,.25);border-radius:999px;background:rgba(13,20,34,.9);color:#fff;padding:11px 18px;font:inherit;cursor:pointer}
                button:disabled{opacity:.4}
                #notice{position:absolute;z-index:4;top:50%;left:50%;transform:translate(-50%,-50%);padding:14px 18px;border-radius:12px;background:rgba(13,20,34,.9);display:none;text-align:center;max-width:min(82vw,720px)}
                #notice.visible{display:block}
              </style>
            </head>
            <body class="${slideshow.style}">
              <header><strong>PURECAST · AMBIENT</strong><span id="counter"></span></header>
              <main>
                <img id="photo" alt="Fotografie v prezentaci">
                <video id="video" controls playsinline preload="auto"></video>
                <section id="overlay"><div id="title"></div><div id="clock"></div></section>
                <div id="notice">Prezentace pozastavena</div>
              </main>
              <footer>
                <button id="previous" type="button">Předchozí</button>
                <button id="toggle" type="button">Pozastavit</button>
                <button id="next" type="button">Další</button>
                <button id="stop" type="button">Ukončit</button>
              </footer>
              <script>
                (() => {
                  const originalItems = $itemsJson;
                  let items = originalItems.slice();
                  const intervalMs = ${slideshow.intervalSeconds * 1000};
                  const repeat = $repeatValue;
                  const shuffle = $shuffleValue;
                  const photo = document.getElementById('photo');
                  const video = document.getElementById('video');
                  const title = document.getElementById('title');
                  const counter = document.getElementById('counter');
                  const clock = document.getElementById('clock');
                  const notice = document.getElementById('notice');
                  const toggle = document.getElementById('toggle');
                  let index = 0;
                  let paused = false;
                  let stopped = false;
                  let timer = null;
                  let lastItemToken = null;

                  const updateClock = () => {
                    const now = new Date();
                    clock.textContent = now.toLocaleDateString('cs-CZ') + ' · ' +
                      now.toLocaleTimeString('cs-CZ', { hour: '2-digit', minute: '2-digit' });
                  };
                  const clearTimer = () => {
                    if (timer !== null) window.clearTimeout(timer);
                    timer = null;
                  };
                  const releaseVideo = () => {
                    video.pause();
                    video.onended = null;
                    video.onerror = null;
                    video.onloadeddata = null;
                    video.onplay = null;
                    video.removeAttribute('src');
                    video.load();
                    video.classList.remove('shown');
                    video.style.display = 'none';
                  };
                  const shuffledItems = (source) => {
                    const result = source.slice();
                    for (let i = result.length - 1; i > 0; i--) {
                      const j = Math.floor(Math.random() * (i + 1));
                      const temp = result[i];
                      result[i] = result[j];
                      result[j] = temp;
                    }
                    if (result.length > 1 && lastItemToken !== null &&
                        result[0].url.endsWith(lastItemToken)) {
                      const swapIndex = result.findIndex((entry, itemIndex) =>
                        itemIndex > 0 && !entry.url.endsWith(lastItemToken));
                      if (swapIndex > 0) {
                        const temp = result[0];
                        result[0] = result[swapIndex];
                        result[swapIndex] = temp;
                      }
                    }
                    return result;
                  };
                  const render = () => {
                    clearTimer();
                    const item = items[index];
                    lastItemToken = item.url.substring(item.url.lastIndexOf('/') + 1);
                    title.textContent = item.title;
                    counter.textContent = (index + 1) + ' / ' + items.length;
                    notice.classList.remove('visible');
                    updateClock();

                    if (item.isVideo) {
                      photo.classList.remove('shown');
                      photo.style.display = 'none';
                      releaseVideo();
                      video.style.display = 'block';
                      video.onloadeddata = () => {
                        video.classList.add('shown');
                        notice.classList.remove('visible');
                      };
                      video.onplay = () => {
                        notice.classList.remove('visible');
                        paused = false;
                        toggle.textContent = 'Pozastavit';
                      };
                      video.onerror = () => {
                        notice.textContent = 'Toto video se v televizoru nepodařilo přehrát. Zkouším další položku…';
                        notice.classList.add('visible');
                        clearTimer();
                        timer = window.setTimeout(advance, 7_000);
                      };
                      video.onended = () => advance();
                      video.src = item.url;
                      video.load();
                      const playResult = video.play();
                      if (playResult && typeof playResult.catch === 'function') {
                        playResult.catch(() => {
                          notice.textContent = 'Televizor blokuje automatické spuštění. Spusť video ovládáním přehrávače.';
                          notice.classList.add('visible');
                        });
                      }
                    } else {
                      releaseVideo();
                      photo.style.display = 'block';
                      photo.classList.remove('shown');
                      photo.onload = () => {
                        photo.classList.add('shown');
                        // Start the interval only after the TV has actually loaded
                        // the full-resolution image; slow Wi-Fi must not skip photos.
                        schedule();
                      };
                      photo.onerror = () => {
                        notice.textContent = 'Tuto fotografii se nepodařilo načíst. Přeskakuji na další položku…';
                        notice.classList.add('visible');
                        clearTimer();
                        timer = window.setTimeout(advance, 7_000);
                      };
                      photo.src = item.url;
                      photo.alt = item.title;
                    }
                  };
                  const schedule = () => {
                    clearTimer();
                    if (!paused && !stopped && !items[index].isVideo && items.length > 1) {
                      timer = window.setTimeout(advance, intervalMs);
                    }
                  };
                  const finish = () => {
                    paused = true;
                    clearTimer();
                    releaseVideo();
                    toggle.textContent = 'Dokončeno';
                    toggle.disabled = true;
                    notice.textContent = 'Prezentace dokončena.';
                    notice.classList.add('visible');
                  };
                  const advance = () => {
                    if (stopped) return;
                    clearTimer();
                    if (index + 1 < items.length) {
                      index += 1;
                    } else if (repeat) {
                      if (shuffle) items = shuffledItems(originalItems);
                      index = 0;
                    } else {
                      finish();
                      return;
                    }
                    paused = false;
                    toggle.textContent = 'Pozastavit';
                    render();
                  };
                  const previous = () => {
                    if (stopped) return;
                    if (index > 0) index -= 1;
                    else if (repeat) index = items.length - 1;
                    paused = false;
                    toggle.textContent = 'Pozastavit';
                    render();
                  };
                  document.getElementById('previous').addEventListener('click', previous);
                  document.getElementById('next').addEventListener('click', advance);
                  toggle.addEventListener('click', () => {
                    if (stopped || toggle.disabled) return;
                    paused = !paused;
                    toggle.textContent = paused ? 'Pokračovat' : 'Pozastavit';
                    if (items[index].isVideo) {
                      if (paused) {
                        video.pause();
                      } else {
                        const result = video.play();
                        if (result && typeof result.catch === 'function') {
                          result.catch(() => {
                            notice.textContent = 'Stiskni Přehrát v ovládání videa.';
                            notice.classList.add('visible');
                          });
                        }
                      }
                    }
                    notice.textContent = paused ? 'Prezentace pozastavena.' : '';
                    notice.classList.toggle('visible', paused);
                    schedule();
                  });
                  document.getElementById('stop').addEventListener('click', () => {
                    stopped = true;
                    paused = true;
                    clearTimer();
                    releaseVideo();
                    notice.textContent = 'Prezentace ukončena. Můžeš zavřít tuto stránku.';
                    notice.classList.add('visible');
                    toggle.disabled = true;
                  });
                  window.setInterval(updateClock, 30_000);
                  if (shuffle) items = shuffledItems(items);
                  render();
                })();
              </script>
            </body>
            </html>
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val output = BufferedOutputStream(socket.getOutputStream())
        output.write(
            ("HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${html.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
        )
        if (method != "HEAD") output.write(html)
        output.flush()
    }

    private fun writeBrowserCommands(socket: Socket, token: String) {
        val paired = tvPairingRegistry.isPaired(token)
        val commands = if (paired) tvPairingRegistry.drain(token) else emptyList()
        val payload = JSONObject()
            .put("paired", paired)
            .put("commands", JSONArray().apply {
                commands.forEach { command ->
                    put(JSONObject()
                        .put("action", command.action.wireValue)
                        .put("positionSeconds", command.positionSeconds ?: JSONObject.NULL))
                }
            })
            .toString()
            .toByteArray(Charsets.UTF_8)
        val output = BufferedOutputStream(socket.getOutputStream())
        output.write(
            ("HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${payload.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
        )
        output.write(payload)
        output.flush()
    }

    private fun writePairingQr(socket: Socket, method: String, token: String) {
        val ticket = tvPairingRegistry.ticket(token)
        if (ticket == null) {
            writeSimpleResponse(socket, 410, "Gone")
            return
        }
        val address = boundAddress?.hostAddress
        val port = serverSocket?.localPort
        if (address.isNullOrBlank() || port == null || port <= 0) {
            writeSimpleResponse(socket, 503, "Service Unavailable")
            return
        }

        try {
            val browserUrl = "http://$address:$port/tv/$token"
            val deepLink = TvPairingDeepLink.create(browserUrl, ticket.code)
            val matrix = MultiFormatWriter().encode(
                deepLink,
                BarcodeFormat.QR_CODE,
                QR_IMAGE_SIZE,
                QR_IMAGE_SIZE,
                mapOf(
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                    EncodeHintType.MARGIN to 2,
                    EncodeHintType.CHARACTER_SET to "UTF-8"
                )
            )
            val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) {
                    bitmap.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            val imageBytes = ByteArrayOutputStream().use { buffer ->
                val compressed = bitmap.compress(Bitmap.CompressFormat.PNG, 100, buffer)
                bitmap.recycle()
                if (!compressed) {
                    writeSimpleResponse(socket, 500, "QR Encoding Failed")
                    return
                }
                buffer.toByteArray()
            }
            val output = BufferedOutputStream(socket.getOutputStream())
            output.write(
                ("HTTP/1.1 200 OK\r\n" +
                    "Content-Type: image/png\r\n" +
                    "Content-Length: ${imageBytes.size}\r\n" +
                    "Cache-Control: no-store\r\n" +
                    "X-Content-Type-Options: nosniff\r\n" +
                    "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
            )
            if (method != "HEAD") output.write(imageBytes)
            output.flush()
        } catch (_: Exception) {
            writeSimpleResponse(socket, 500, "QR Encoding Failed")
        }
    }

    private fun writeSimpleResponse(socket: Socket, status: Int, reason: String) {
        val output = BufferedOutputStream(socket.getOutputStream())
        val response = "HTTP/1.1 $status $reason" +
            "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(response.toByteArray(Charsets.US_ASCII))
        output.flush()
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

    private fun htmlEscape(value: String): String =
        value.replace("&", "&amp;").replace("<", "&lt;")
            .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

    private fun pruneExpiredTokens() {
        val now = System.currentTimeMillis()
        val expiredTokens = mediaByToken.entries
            .filter { it.value.expiresAtMillis < now }
            .map { it.key }
        expiredTokens.forEach { token ->
            mediaByToken.remove(token)
            tvPairingRegistry.remove(token)
        }
        ambientSlideshows.entries
            .filter { it.value.expiresAtMillis < now }
            .map { it.key }
            .forEach(ambientSlideshows::remove)
    }

    private fun findLocalIpv4(): Inet4Address? {
        WifiNetworkResolver.activeWifiIpv4(context)?.let { return it }
        val candidates = mutableListOf<Pair<Int, Inet4Address>>()
        val interfaces = NetworkInterface.getNetworkInterfaces()
        if (interfaces != null) {
            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()
                if (!networkInterface.isUp || networkInterface.isLoopback) continue
                val preference = when {
                    networkInterface.name.startsWith("wlan", true) -> 0
                    networkInterface.name.startsWith("wifi", true) -> 1
                    networkInterface.name.startsWith("ap", true) -> 2
                    networkInterface.name.startsWith("eth", true) -> 3
                    else -> 5
                }
                if (networkInterface.name.startsWith("tun", true) ||
                    networkInterface.name.startsWith("ppp", true) ||
                    networkInterface.name.startsWith("rmnet", true)
                ) continue
                val addresses = networkInterface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (address is Inet4Address && address.isSiteLocalAddress && !address.isLoopbackAddress) {
                        candidates.add(preference to address)
                    }
                }
            }
        }
        candidates.minByOrNull { it.first }?.second?.let { return it }

        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val properties = connectivity.activeNetwork?.let(connectivity::getLinkProperties)
        return properties?.linkAddresses
            ?.asSequence()
            ?.map { it.address }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { it.isSiteLocalAddress && !it.isLoopbackAddress }
    }

    override fun close() {
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        acceptThread = null
        boundAddress = null
        mediaByToken.clear()
        ambientSlideshows.clear()
        tvPairingRegistry.clear()
        clientSockets.forEach { client ->
            try {
                client.close()
            } catch (_: Exception) {
            }
        }
        clientSockets.clear()
        clientExecutor.shutdownNow()
    }

    companion object {
        private const val MAX_HEADER_BYTES = 16_384
        private const val BUFFER_SIZE = 64 * 1024
        private const val MIN_CLIENT_THREADS = 2
        private const val MAX_CLIENT_THREADS = 8
        private const val MAX_QUEUED_CLIENTS = 32
        private const val CLIENT_KEEP_ALIVE_SECONDS = 30L
        private const val TOKEN_LIFETIME_MS = 6 * 60 * 60 * 1_000L
        private const val MEDIA_DELIVERY_TIMEOUT_MS = 20_000L
        private const val MAX_MEDIA_DELIVERY_TIMEOUT_MS = 60_000L
        private const val MEDIA_DELIVERY_POLL_INTERVAL_MS = 100L
        private val TOKEN_PATTERN = Regex("^[A-Za-z0-9_-]{43}$")
        private const val QR_IMAGE_SIZE = 320
        private const val MAX_AMBIENT_ITEMS = 150
        private const val MIN_AMBIENT_INTERVAL_SECONDS = 3
        private const val MAX_AMBIENT_INTERVAL_SECONDS = 60
        private val AMBIENT_STYLES = setOf("minimal", "elegant", "gallery", "cinematic")
        private val MEDIA_PATH = Regex("^/(media|tv|control|pair-qr|ambient)/([A-Za-z0-9_-]{43})$")
    }
}

