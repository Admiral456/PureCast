package com.admiral456.purecast.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaEventingTest {
    @Test
    fun acceptsLocalHttpCallbackAndExtractsFirstCallback() {
        val callback = DlnaEventing.parseCallback(
            "<http://192.168.1.40:1400/event/subscriber> <http://192.168.1.41:1400/other>"
        )

        assertNotNull(callback)
        assertEquals("192.168.1.40", callback!!.host)
        assertEquals(1400, callback.port)
        assertEquals("/event/subscriber", callback.path)
    }

    @Test
    fun rejectsInvalidOrNonLocalCallbackTargets() {
        assertNull(DlnaEventing.parseCallback("not-a-callback"))
        assertNull(DlnaEventing.parseCallback("<https://192.168.1.40/event>"))
        assertNull(DlnaEventing.parseCallback("<http://8.8.8.8/event>"))
        assertNull(DlnaEventing.parseCallback("<http://user@192.168.1.40/event>"))
    }

    @Test
    fun requestedTimeoutIsParsedAndBounded() {
        assertEquals(1_800, DlnaEventing.timeoutSeconds(null))
        assertEquals(60, DlnaEventing.timeoutSeconds("Second-60"))
        assertEquals(1, DlnaEventing.timeoutSeconds("Second-0"))
        assertEquals(1_800, DlnaEventing.timeoutSeconds("Second-999999"))
        assertEquals(1_800, DlnaEventing.timeoutSeconds("Second-infinite"))
    }

    @Test
    fun contentDirectoryReceivesInitialSystemUpdateEvent() {
        val body = DlnaEventing.initialEventBody(DlnaSsdpProtocol.CONTENT_DIRECTORY)

        assertTrue(body.contains("urn:schemas-upnp-org:event-1-0"))
        assertTrue(body.contains("<SystemUpdateID>1</SystemUpdateID>"))
    }

    @Test
    fun connectionManagerInitialEventContainsAllEventedStateVariables() {
        val body = DlnaEventing.initialEventBody(
            DlnaSsdpProtocol.CONNECTION_MANAGER,
            "http-get:*:image/jpeg:*"
        )

        assertTrue(body.contains("<SourceProtocolInfo>http-get:*:image/jpeg:*</SourceProtocolInfo>"))
        assertTrue(body.contains("<SinkProtocolInfo></SinkProtocolInfo>"))
        assertTrue(body.contains("<CurrentConnectionIDs>0</CurrentConnectionIDs>"))
        assertTrue(!body.contains("SystemUpdateID"))
    }
}
