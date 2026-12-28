package com.admiral456.purecast.media

import org.junit.Assert.assertEquals
import org.junit.Test

class TvCompatibleVideoCopyTest {
    @Test
    fun fullUhdUsesConfiguredMaximumBitrate() {
        assertEquals(
            TvCompatibleVideoCopy.TARGET_4K_BITRATE_BITS_PER_SECOND,
            TvCompatibleVideoCopy.targetBitrate(3840, 2160)
        )
    }

    @Test
    fun lowerResolutionUsesProportionallyLowerBitrate() {
        assertEquals(
            8_750_000,
            TvCompatibleVideoCopy.targetBitrate(1920, 1080)
        )
    }

    @Test
    fun targetBitrateDoesNotExceedSourceBitrate() {
        assertEquals(
            18_000_000,
            TvCompatibleVideoCopy.targetBitrate(3840, 2160, 18_000_000L)
        )
    }

    @Test
    fun unknownDimensionsAssumeFullUhdInsteadOfUpscalingOrFailing() {
        assertEquals(
            TvCompatibleVideoCopy.TARGET_4K_BITRATE_BITS_PER_SECOND,
            TvCompatibleVideoCopy.targetBitrate(null, null)
        )
    }

    @Test
    fun veryLowSourceBitrateUsesSafeMinimum() {
        assertEquals(
            5_000_000,
            TvCompatibleVideoCopy.targetBitrate(3840, 2160, 2_000_000L)
        )
    }
}
