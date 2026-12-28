package com.admiral456.purecast.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaMediaCatalogTest {
    private val entries = listOf(
        DlnaCatalogEntry(
            id = "photo_1",
            parentId = "photos",
            title = "Dům & zahrada <léto>.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 2_048L,
            dateModifiedMillis = null,
            isImage = true,
            resourceUrl = "http://192.168.0.2:4567/dlna/media/key/photo_1"
        ),
        DlnaCatalogEntry(
            id = "video_1",
            parentId = "videos",
            title = "Video.mp4",
            mimeType = "video/mp4",
            sizeBytes = 8_192L,
            dateModifiedMillis = null,
            isImage = false,
            resourceUrl = "http://192.168.0.2:4567/dlna/media/key/video_1",
            durationMillis = 123_456L,
            width = 848,
            height = 478
        )
    )

    @Test
    fun rootListsPhotoAndVideoFolders() {
        val page = DlnaMediaCatalog.browse(entries, "0", "BrowseDirectChildren", 0, 0, "")!!
        assertEquals(2, page.numberReturned)
        assertEquals(2, page.totalMatches)
        assertTrue(page.didlXml.contains("id=\"photos\""))
        assertTrue(page.didlXml.contains("id=\"videos\""))
    }

    @Test
    fun photoFolderReturnsOriginalResourceUrlAndEscapesMetadata() {
        val page = DlnaMediaCatalog.browse(entries, "photos", "BrowseDirectChildren", 0, 0, "")!!
        assertEquals(1, page.numberReturned)
        assertTrue(page.didlXml.contains("Dům &amp; zahrada &lt;léto&gt;.jpg"))
        assertTrue(page.didlXml.contains("http://192.168.0.2:4567/dlna/media/key/photo_1"))
        assertTrue(page.didlXml.contains("DLNA.ORG_CI=0"))
        assertTrue(page.didlXml.contains("size=\"2048\""))
    }

    @Test
    fun browseSupportsPaginationAndMetadata() {
        val secondPhoto = entries.first().copy(id = "photo_2", title = "Zahrada.jpg")
        val photoEntries = listOf(entries.first(), secondPhoto)
        val page = DlnaMediaCatalog.browse(photoEntries, "photos", "BrowseDirectChildren", 1, 1, "")!!
        assertEquals(1, page.numberReturned)
        assertEquals(2, page.totalMatches)
        assertTrue(page.didlXml.contains("photo_2"))

        val metadata = DlnaMediaCatalog.browse(entries, "video_1", "BrowseMetadata", 0, 0, "")
        assertNotNull(metadata)
        assertTrue(metadata!!.didlXml.contains("object.item.videoItem"))
    }

    @Test
    fun videoResourceIncludesOriginalDurationAndResolutionMetadata() {
        val page = DlnaMediaCatalog.browse(entries, "videos", "BrowseDirectChildren", 0, 0, "")!!

        assertEquals(1, page.numberReturned)
        assertTrue(page.didlXml.contains("duration=\"0:02:03.456\""))
        assertTrue(page.didlXml.contains("resolution=\"848x478\""))
        assertTrue(page.didlXml.contains("size=\"8192\""))
        assertTrue(page.didlXml.contains("object.item.videoItem"))
        assertTrue(page.didlXml.contains("http-get:*:video/mp4:"))
    }

    @Test
    fun unknownObjectAndUnsupportedBrowseFlagAreRejected() {
        assertNull(DlnaMediaCatalog.browse(entries, "missing", "BrowseDirectChildren", 0, 0, ""))
        assertNull(DlnaMediaCatalog.browse(entries, "0", "BrowseSomethingElse", 0, 0, ""))
    }

    @Test
    fun protocolInfoAdvertisesEachDistinctOriginalMimeType() {
        val info = DlnaMediaCatalog.protocolInfo(entries)
        assertTrue(info.contains("http-get:*:image/jpeg:"))
        assertTrue(info.contains("http-get:*:video/mp4:"))
        assertEquals(2, info.split("http-get:").size - 1)
    }
}

class DlnaSsdpProtocolTest {
    private val udn = "uuid:9b2d8ab4-7f6d-4c0f-8c82-3bb56f2b3a5b"

    @Test
    fun ssdpAllReturnsAllDeviceAndServiceTargets() {
        assertEquals(5, DlnaSsdpProtocol.targetsForSearch("ssdp:all", udn).size)
    }

    @Test
    fun matchingIsCaseInsensitiveAndUnknownTargetsAreIgnored() {
        assertEquals(
            listOf(DlnaSsdpProtocol.DEVICE_TYPE),
            DlnaSsdpProtocol.targetsForSearch(DlnaSsdpProtocol.DEVICE_TYPE.uppercase(), udn)
        )
        assertTrue(DlnaSsdpProtocol.targetsForSearch("urn:unknown", udn).isEmpty())
    }

    @Test
    fun uuidUsnDoesNotRepeatTheUdn() {
        assertEquals(udn, DlnaSsdpProtocol.uniqueServiceName(udn, udn))
        assertEquals(
            "$udn::${DlnaSsdpProtocol.CONTENT_DIRECTORY}",
            DlnaSsdpProtocol.uniqueServiceName(udn, DlnaSsdpProtocol.CONTENT_DIRECTORY)
        )
    }
}
