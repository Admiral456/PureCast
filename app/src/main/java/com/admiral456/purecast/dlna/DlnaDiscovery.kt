package com.admiral456.purecast.dlna

import android.content.Context
import java.io.ByteArrayInputStream
import android.net.wifi.WifiManager
import android.net.Network
import com.admiral456.purecast.network.WifiNetworkResolver
import com.admiral456.purecast.network.readBytesLimited
import java.net.DatagramPacket
import java.net.MulticastSocket
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.InetAddress
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.NodeList

class DlnaDiscovery(context: Context) {
    private val appContext = context.applicationContext

    suspend fun discover(timeoutMs: Long = 5_000L): List<DlnaDevice> = withContext(Dispatchers.IO) {
        discoverBlocking(timeoutMs)
    }

    private fun discoverBlocking(timeoutMs: Long): List<DlnaDevice> {
        val activeWifiNetwork = WifiNetworkResolver.activeWifiNetwork(appContext)
        val localIpv4 = WifiNetworkResolver.localLanIpv4(appContext)
        // If a SoftAP address was selected, do not bind to an unrelated upstream
        // Wi-Fi network merely because it is active. Bind the socket to the AP
        // interface instead when Android does not expose a matching Network.
        val wifiNetwork = if (localIpv4 != null) {
            WifiNetworkResolver.networkForAddress(appContext, localIpv4)
        } else {
            activeWifiNetwork
        }
        if (wifiNetwork == null && localIpv4 == null) {
            throw IllegalStateException(
                "Pro místní připojení není dostupná Wi-Fi ani hotspot. Zapni hotspot telefonu a připoj k němu televizi, nebo připoj obě zařízení ke stejné Wi-Fi síti. Samotná mobilní data pro přímé DLNA spojení nestačí."
            )
        }
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val multicastLock = wifi.createMulticastLock("PureCast-SSDP").apply {
            setReferenceCounted(false)
            acquire()
        }
        val locations = linkedMapOf<String, InetAddress>()
        // Query the UPnP root device plus DLNA MediaRenderer and its core services.
        val searchTargets = listOf(
            "upnp:rootdevice",
            "urn:schemas-upnp-org:device:MediaRenderer:1",
            "urn:schemas-upnp-org:device:MediaRenderer:2",
            "urn:schemas-upnp-org:service:AVTransport:1",
            "urn:schemas-upnp-org:service:ConnectionManager:1",
            "ssdp:all"
        )

        try {
            MulticastSocket(null).use { socket ->
                socket.reuseAddress = true
                socket.soTimeout = 300
                if (localIpv4 != null) {
                    // Multicast traffic must leave through the same interface as the local TV subnet.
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
                            "Vyhledávání televizorů se nepodařilo navázat na Wi-Fi síť.",
                            error
                        )
                    }
                } else {
                    val localAddress = localIpv4
                        ?: throw IllegalStateException("Není dostupná místní IPv4 adresa pro vyhledání televizoru.")
                    try {
                        socket.bind(InetSocketAddress(localAddress, 0))
                    } catch (error: Exception) {
                        throw IllegalStateException(
                            "Vyhledávání televizorů se nepodařilo navázat na místní hotspot nebo síť.",
                            error
                        )
                    }
                }
                val destination = InetAddress.getByName("239.255.255.250")
                // Repeat a short discovery burst because older TVs can miss one query
                // while their network renderer service is waking up.
                repeat(2) { round ->
                    searchTargets.forEach { target ->
                        val message = (
                            "M-SEARCH * HTTP/1.1\r\n" +
                            "HOST: 239.255.255.250:1900\r\n" +
                            "MAN: \"ssdp:discover\"\r\n" +
                            "MX: 3\r\nST: $target\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8)
                        socket.send(DatagramPacket(message, message.size, destination, 1900))
                    }
                    if (round == 0) Thread.sleep(200L)
                }

                val deadline = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val buffer = ByteArray(8_192)
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val response = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                        val location = response.lineSequence().mapNotNull { line ->
                            val colon = line.indexOf(':')
                            if (colon <= 0) null else if (
                                line.substring(0, colon).trim().equals("LOCATION", ignoreCase = true)
                            ) line.substring(colon + 1).trim() else null
                        }.firstOrNull()?.let {
                            DlnaUrlPolicy.locationForSource(it, packet.address)
                        }
                        if (location != null) locations.putIfAbsent(location, packet.address)
                    } catch (_: java.net.SocketTimeoutException) {
                        // Continue collecting replies until the search window expires.
                    }
                }
            }
        } finally {
            if (multicastLock.isHeld) multicastLock.release()
        }
        return locations.mapNotNull { (location, sourceAddress) ->
            val targetNetwork = wifiNetwork ?: WifiNetworkResolver.networkForAddress(appContext, sourceAddress)
            loadRendererDescription(location, sourceAddress, targetNetwork)
        }.distinctBy { it.id }
    }

    private fun loadRendererDescription(location: String, sourceAddress: InetAddress, network: Network?): DlnaDevice? {
        if (!DlnaUrlPolicy.isLocationFromSource(location, sourceAddress)) return null
        val url = URL(location)
        val connection = try {
            (if (network != null) network.openConnection(url) else url.openConnection()) as java.net.HttpURLConnection
        } catch (_: Exception) {
            return null
        }
        connection.connectTimeout = 4_000
        connection.readTimeout = 4_000
        connection.requestMethod = "GET"
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Accept-Encoding", "identity")
        return try {
            if (connection.responseCode !in 200..299) return null
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                isXIncludeAware = false
                isExpandEntityReferences = false
            }
            val descriptionBytes = connection.inputStream.use {
                it.readBytesLimited(MAX_DEVICE_DESCRIPTION_BYTES)
            }
            val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(descriptionBytes))
            val allDevices = document.elementsByLocalName("device")
            var renderer: Element? = null
            for (index in 0 until allDevices.length) {
                val candidate = allDevices.item(index) as? Element ?: continue
                if (candidate.firstText("deviceType").contains("MediaRenderer", ignoreCase = true)) {
                    renderer = candidate
                    break
                }
            }
            val deviceElement = renderer ?: return null
            val services = deviceElement.elementsByLocalName("service")
            var serviceType: String? = null
            var controlPath: String? = null
            var connectionManagerType: String? = null
            var connectionManagerPath: String? = null
            for (index in 0 until services.length) {
                val service = services.item(index) as? Element ?: continue
                val type = service.firstText("serviceType")
                val control = service.firstText("controlURL")
                if (type.contains("AVTransport", ignoreCase = true) && control.isNotBlank()) {
                    serviceType = type
                    controlPath = control
                } else if (type.contains("ConnectionManager", ignoreCase = true) && control.isNotBlank()) {
                    connectionManagerType = type
                    connectionManagerPath = control
                }
            }
            if (serviceType == null || controlPath == null) return null
            val urlBaseNodes = document.elementsByLocalName("URLBase")
            val urlBaseText = urlBaseNodes.item(0)?.textContent?.trim().orEmpty()
            val controlBase = if (urlBaseText.isNotBlank()) {
                val advertisedBase = URL(URL(location), urlBaseText)
                val safeBase = DlnaUrlPolicy.locationForSource(advertisedBase.toExternalForm(), sourceAddress)
                    ?: return null
                URL(safeBase)
            } else {
                URL(location)
            }
            if (!DlnaUrlPolicy.isSameDeviceUrl(location, controlBase.toExternalForm())) return null
            val resolvedControlUrl = URL(controlBase, controlPath).toExternalForm()
            if (!DlnaUrlPolicy.isSameDeviceUrl(location, resolvedControlUrl)) return null
            val resolvedConnectionManagerUrl = connectionManagerPath?.let {
                URL(controlBase, it).toExternalForm()
            }
            if (resolvedConnectionManagerUrl != null &&
                !DlnaUrlPolicy.isSameDeviceUrl(location, resolvedConnectionManagerUrl)
            ) return null
            DlnaDevice(
                id = deviceElement.firstText("UDN").ifBlank { location },
                friendlyName = deviceElement.firstText("friendlyName").ifBlank { "DLNA televizor" },
                manufacturer = deviceElement.firstText("manufacturer").ifBlank { null },
                modelName = deviceElement.firstText("modelName").ifBlank { null },
                location = location,
                avTransportControlUrl = resolvedControlUrl,
                serviceType = serviceType,
                connectionManagerControlUrl = resolvedConnectionManagerUrl,
                connectionManagerServiceType = connectionManagerType
            )
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun Document.elementsByLocalName(tag: String): NodeList {
        val namespaced = getElementsByTagNameNS("*", tag)
        return if (namespaced.length > 0) namespaced else getElementsByTagName(tag)
    }

    private fun Element.elementsByLocalName(tag: String): NodeList {
        val namespaced = getElementsByTagNameNS("*", tag)
        return if (namespaced.length > 0) namespaced else getElementsByTagName(tag)
    }

    private fun Element.firstText(tag: String): String {
        val nodes = elementsByLocalName(tag)
        return if (nodes.length > 0) nodes.item(0).textContent?.trim().orEmpty() else ""
    }
}


private const val MAX_DEVICE_DESCRIPTION_BYTES = 1_048_576
