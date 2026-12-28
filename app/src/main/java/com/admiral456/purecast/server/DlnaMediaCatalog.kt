package com.admiral456.purecast.server

import java.time.Instant
import java.time.format.DateTimeFormatter

internal data class DlnaCatalogEntry(
    val id: String,
    val parentId: String,
    val title: String,
    val mimeType: String,
    val sizeBytes: Long?,
    val dateModifiedMillis: Long?,
    val isImage: Boolean,
    val resourceUrl: String,
    val durationMillis: Long? = null,
    val width: Int? = null,
    val height: Int? = null
)

internal data class DlnaBrowsePage(
    val didlXml: String,
    val numberReturned: Int,
    val totalMatches: Int,
    val updateId: Int = 1
)

/**
 * The browse tree exposed to a DLNA control point.
 *
 * Object 0 is the root. It contains two stable folders: photos and videos.
 * Items are returned as original HTTP resources; this layer never transcodes media.
 */
internal object DlnaMediaCatalog {
    fun browse(
        entries: List<DlnaCatalogEntry>,
        objectId: String,
        browseFlag: String,
        startingIndex: Int,
        requestedCount: Int,
        sortCriteria: String
    ): DlnaBrowsePage? {
        val safeStart = startingIndex.coerceAtLeast(0)
        if (browseFlag == "BrowseMetadata") {
            val didl = when (objectId) {
                "0" -> rootContainer()
                "photos" -> folderContainer("photos", "0", "Fotografie", entries.count { it.isImage })
                "videos" -> folderContainer("videos", "0", "Videa", entries.count { !it.isImage })
                else -> entries.firstOrNull { it.id == objectId }?.let(::mediaItem) ?: return null
            }
            return DlnaBrowsePage(wrap(didl), 1, 1)
        }
        if (browseFlag != "BrowseDirectChildren") return null

        val children = when (objectId) {
            "0" -> listOf(
                folderContainer("photos", "0", "Fotografie", entries.count { it.isImage }),
                folderContainer("videos", "0", "Videa", entries.count { !it.isImage })
            )
            "photos" -> sorted(entries.filter { it.isImage }, sortCriteria).map(::mediaItem)
            "videos" -> sorted(entries.filterNot { it.isImage }, sortCriteria).map(::mediaItem)
            else -> return null
        }
        val from = safeStart.coerceAtMost(children.size)
        val until = if (requestedCount <= 0) children.size
        else (from + requestedCount).coerceAtMost(children.size)
        val page = children.subList(from, until)
        return DlnaBrowsePage(
            didlXml = wrap(page.joinToString("")),
            numberReturned = page.size,
            totalMatches = children.size
        )
    }

    fun protocolInfo(entries: List<DlnaCatalogEntry>): String {
        val mimeTypes = entries.map { safeMimeType(it.mimeType) }.distinct().ifEmpty {
            listOf("image/jpeg", "video/mp4")
        }
        return mimeTypes.joinToString(",") { mime ->
            "http-get:*:$mime:$DLNA_FEATURES"
        }
    }

    internal fun xmlEscape(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun sorted(
        entries: List<DlnaCatalogEntry>,
        sortCriteria: String
    ): List<DlnaCatalogEntry> {
        if (!sortCriteria.contains("dc:title")) return entries
        val sorted = entries.sortedBy { it.title.lowercase() }
        return if (sortCriteria.contains("-dc:title")) sorted.asReversed() else sorted
    }

    private fun rootContainer(): String =
        "<container id=\"0\" parentID=\"-1\" restricted=\"1\" searchable=\"0\" childCount=\"2\">" +
            "<dc:title>PureCast</dc:title>" +
            "<upnp:class>object.container.storageFolder</upnp:class>" +
            "</container>"

    private fun folderContainer(
        id: String,
        parentId: String,
        title: String,
        childCount: Int
    ): String =
        "<container id=\"$id\" parentID=\"$parentId\" restricted=\"1\" " +
            "searchable=\"0\" childCount=\"$childCount\">" +
            "<dc:title>${xmlEscape(title)}</dc:title>" +
            "<upnp:class>object.container.storageFolder</upnp:class>" +
            "</container>"

    private fun mediaItem(entry: DlnaCatalogEntry): String {
        val mime = safeMimeType(entry.mimeType)
        val itemClass = if (entry.isImage) "object.item.imageItem.photo" else "object.item.videoItem"
        val size = entry.sizeBytes?.takeIf { it >= 0L }?.let { " size=\"$it\"" }.orEmpty()
        val duration = entry.durationMillis
            ?.takeIf { it > 0L }
            ?.let(::formatDuration)
            ?.let { " duration=\"$it\"" }
            .orEmpty()
        val resolution = if ((entry.width ?: 0) > 0 && (entry.height ?: 0) > 0) {
            " resolution=\"${entry.width}x${entry.height}\""
        } else {
            ""
        }
        val date = entry.dateModifiedMillis?.takeIf { it > 0L }?.let {
            "<dc:date>${DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(it))}</dc:date>"
        }.orEmpty()
        return "<item id=\"${xmlEscape(entry.id)}\" parentID=\"${xmlEscape(entry.parentId)}\" restricted=\"1\">" +
            "<dc:title>${xmlEscape(entry.title)}</dc:title>" +
            date +
            "<upnp:class>$itemClass</upnp:class>" +
            "<res protocolInfo=\"http-get:*:$mime:$DLNA_FEATURES\"$size$duration$resolution>" +
            "${xmlEscape(entry.resourceUrl)}</res>" +
            "</item>"
    }

    private fun formatDuration(durationMillis: Long): String {
        val totalSeconds = durationMillis / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        val millis = durationMillis % 1_000L
        return "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}.${millis.toString().padStart(3, '0')}"
    }

    private fun wrap(objects: String): String =
        "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
            "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\" " +
            "xmlns:dlna=\"urn:schemas-dlna-org:metadata-1-0/\">" +
            objects +
            "</DIDL-Lite>"

    private fun safeMimeType(value: String): String {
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

    private const val DLNA_FEATURES =
        "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
}

/** Small pure helper so SSDP target matching can be covered without Android networking. */
internal object DlnaSsdpProtocol {
    const val DEVICE_TYPE = "urn:schemas-upnp-org:device:MediaServer:1"
    const val CONTENT_DIRECTORY = "urn:schemas-upnp-org:service:ContentDirectory:1"
    const val CONNECTION_MANAGER = "urn:schemas-upnp-org:service:ConnectionManager:1"

    fun targetsForSearch(searchTarget: String, udn: String): List<String> {
        val supported = listOf(
            "upnp:rootdevice",
            udn,
            DEVICE_TYPE,
            CONTENT_DIRECTORY,
            CONNECTION_MANAGER
        )
        return when {
            searchTarget.equals("ssdp:all", ignoreCase = true) -> supported
            else -> supported.filter { it.equals(searchTarget.trim(), ignoreCase = true) }
        }
    }

    fun uniqueServiceName(udn: String, target: String): String =
        if (target.equals(udn, ignoreCase = true)) udn else "$udn::$target"
}
