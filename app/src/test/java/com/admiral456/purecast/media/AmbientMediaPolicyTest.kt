package com.admiral456.purecast.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientMediaPolicyTest {
    @Test
    fun photoModeIncludesOnlyImages() {
        assertTrue(AmbientMediaModePolicy.includes(true, false, AmbientMediaMode.PHOTOS))
        assertFalse(AmbientMediaModePolicy.includes(false, true, AmbientMediaMode.PHOTOS))
        assertFalse(AmbientMediaModePolicy.includes(false, false, AmbientMediaMode.PHOTOS))
    }

    @Test
    fun videoModeIncludesOnlyVideos() {
        assertFalse(AmbientMediaModePolicy.includes(true, false, AmbientMediaMode.VIDEOS))
        assertTrue(AmbientMediaModePolicy.includes(false, true, AmbientMediaMode.VIDEOS))
        assertFalse(AmbientMediaModePolicy.includes(false, false, AmbientMediaMode.VIDEOS))
    }

    @Test
    fun mixedModeKeepsBothPhotosAndVideos() {
        assertTrue(AmbientMediaModePolicy.includes(true, false, AmbientMediaMode.MIXED))
        assertTrue(AmbientMediaModePolicy.includes(false, true, AmbientMediaMode.MIXED))
        assertFalse(AmbientMediaModePolicy.includes(false, false, AmbientMediaMode.MIXED))
    }

    @Test
    fun videoCompletesWhenTimelineReachesItsEnd() {
        assertTrue(
            AmbientVideoCompletionPolicy.isComplete(
                positionSeconds = 118L,
                durationSeconds = 120L,
                transportState = "PLAYING",
                playbackWasObserved = true
            )
        )
    }

    @Test
    fun videoDoesNotCompleteWhenPositionIsStillInTheMiddle() {
        assertFalse(
            AmbientVideoCompletionPolicy.isComplete(
                positionSeconds = 59L,
                durationSeconds = 120L,
                transportState = "PLAYING",
                playbackWasObserved = true
            )
        )
    }

    @Test
    fun stoppedStateCompletesOnlyAfterPlaybackWasObserved() {
        assertFalse(
            AmbientVideoCompletionPolicy.isComplete(
                positionSeconds = null,
                durationSeconds = null,
                transportState = "STOPPED",
                playbackWasObserved = false
            )
        )
        assertTrue(
            AmbientVideoCompletionPolicy.isComplete(
                positionSeconds = null,
                durationSeconds = null,
                transportState = "STOPPED",
                playbackWasObserved = true
            )
        )
    }

    @Test
    fun zeroOrUnknownDurationDoesNotPretendTheVideoEnded() {
        assertFalse(
            AmbientVideoCompletionPolicy.isComplete(
                positionSeconds = 0L,
                durationSeconds = 0L,
                transportState = "PLAYING",
                playbackWasObserved = true
            )
        )
        assertFalse(
            AmbientVideoCompletionPolicy.isComplete(
                positionSeconds = null,
                durationSeconds = null,
                transportState = "UNKNOWN",
                playbackWasObserved = true
            )
        )
    }
}
