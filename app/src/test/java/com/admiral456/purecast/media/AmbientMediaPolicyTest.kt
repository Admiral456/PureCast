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
                positionSeconds = 120L,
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
    @Test
    fun localDurationFallbackCompletesOnlyAfterObservedPlaybackAndGracePeriod() {
        assertFalse(
            AmbientVideoCompletionPolicy.isCompleteByLocalDuration(
                activeElapsedMillis = 30_000L,
                localDurationMillis = 20_000L,
                playbackWasObserved = false,
                isPaused = false
            )
        )
        assertFalse(
            AmbientVideoCompletionPolicy.isCompleteByLocalDuration(
                activeElapsedMillis = 22_000L,
                localDurationMillis = 20_000L,
                playbackWasObserved = true,
                isPaused = false
            )
        )
        assertTrue(
            AmbientVideoCompletionPolicy.isCompleteByLocalDuration(
                activeElapsedMillis = 22_500L,
                localDurationMillis = 20_000L,
                playbackWasObserved = true,
                isPaused = false
            )
        )
    }

    @Test
    fun localDurationFallbackDoesNotAdvanceWhilePausedOrWithoutKnownDuration() {
        assertFalse(
            AmbientVideoCompletionPolicy.isCompleteByLocalDuration(
                activeElapsedMillis = 60_000L,
                localDurationMillis = 10_000L,
                playbackWasObserved = true,
                isPaused = true
            )
        )
        assertFalse(
            AmbientVideoCompletionPolicy.isCompleteByLocalDuration(
                activeElapsedMillis = 60_000L,
                localDurationMillis = null,
                playbackWasObserved = true,
                isPaused = false
            )
        )
    }

    @Test
    fun observedStateOrProgressCountsAsPlaybackEvidence() {
        assertTrue(AmbientVideoCompletionPolicy.hasObservedPlayback("PLAYING", null))
        assertTrue(AmbientVideoCompletionPolicy.hasObservedPlayback("PAUSED_PLAYBACK", 0L))
        assertFalse(AmbientVideoCompletionPolicy.hasObservedPlayback("UNKNOWN", 0L))
        assertFalse(AmbientVideoCompletionPolicy.hasObservedPlayback("STOPPED", 0L))
        assertTrue(AmbientVideoCompletionPolicy.hasObservedPlayback("UNKNOWN", 1L))
    }

}
