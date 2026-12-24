package com.admiral456.purecast.group

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupQueueMediaUrlPolicyTest {
    private val source = "192.168.1.20"
    private val token = "A".repeat(43)

    @Test
    fun acceptsOnlyTheParticipantOwnLocalMediaAddress() {
        assertTrue(GroupQueueMediaUrlPolicy.isValid("http://192.168.1.20:8080/media/$token", source))
        assertFalse(GroupQueueMediaUrlPolicy.isValid("http://192.168.1.21:8080/media/$token", source))
        assertFalse(GroupQueueMediaUrlPolicy.isValid("http://8.8.8.8:8080/media/$token", source))
    }

    @Test
    fun rejectsNonUnicastAndMalformedDestinations() {
        listOf(
            "http://127.0.0.1:8080/media/$token",
            "http://169.254.1.2:8080/media/$token",
            "http://224.0.0.1:8080/media/$token",
            "http://255.255.255.255:8080/media/$token",
            "http://192.168.1.20:8080/other/$token",
            "http://user@192.168.1.20:8080/media/$token",
            "https://192.168.1.20:8080/media/$token"
        ).forEach { assertFalse(it, GroupQueueMediaUrlPolicy.isValid(it, source)) }
        assertFalse(GroupQueueMediaUrlPolicy.isValid("http://192.168.1.20:8080/media/$token", null))
    }
}
