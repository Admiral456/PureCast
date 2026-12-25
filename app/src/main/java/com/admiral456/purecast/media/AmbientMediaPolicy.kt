package com.admiral456.purecast.media

/**
 * Selects which media types participate in an automatic TV presentation.
 */
enum class AmbientMediaMode(val title: String) {
    PHOTOS("Fotografie"),
    VIDEOS("Videa"),
    MIXED("Fotografie + videa")
}

object AmbientMediaModePolicy {
    fun includes(isImage: Boolean, isVideo: Boolean, mode: AmbientMediaMode): Boolean =
        when (mode) {
            AmbientMediaMode.PHOTOS -> isImage
            AmbientMediaMode.VIDEOS -> isVideo
            AmbientMediaMode.MIXED -> isImage || isVideo
        }
}

/**
 * A video is complete when its timeline reaches the end, or when a renderer
 * that was observed playing subsequently reports a stopped/no-media state.
 */
object AmbientVideoCompletionPolicy {
    private val completedStates = setOf("STOPPED", "NO_MEDIA_PRESENT")

    fun isComplete(
        positionSeconds: Long?,
        durationSeconds: Long?,
        transportState: String?,
        playbackWasObserved: Boolean
    ): Boolean {
        if (positionSeconds != null && durationSeconds != null && durationSeconds > 0L) {
            val remaining = durationSeconds - positionSeconds
            if (remaining <= VIDEO_END_TOLERANCE_SECONDS) return true
        }
        return playbackWasObserved &&
            transportState?.trim()?.uppercase() in completedStates
    }

    fun hasObservedPlayback(
        transportState: String?,
        positionSeconds: Long?,
        durationSeconds: Long?
    ): Boolean =
        transportState?.trim()?.uppercase() in setOf("PLAYING", "PAUSED_PLAYBACK") ||
            (positionSeconds ?: 0L) > 0L ||
            (durationSeconds ?: 0L) > 0L

    /**
     * Fallback for renderers that report PLAYING but omit their track duration
     * and never transition to STOPPED. The local file duration is read from the
     * original media on the phone; a small grace period covers renderer buffering.
     */
    fun isCompleteByLocalDuration(
        activeElapsedMillis: Long,
        localDurationMillis: Long?,
        playbackWasObserved: Boolean,
        isPaused: Boolean
    ): Boolean {
        if (!playbackWasObserved || isPaused || activeElapsedMillis < 0L) return false
        val duration = localDurationMillis?.takeIf { it > 0L } ?: return false
        return activeElapsedMillis >= duration + LOCAL_DURATION_END_GRACE_MILLIS
    }

    private const val VIDEO_END_TOLERANCE_SECONDS = 1L
    private const val LOCAL_DURATION_END_GRACE_MILLIS = 2_500L
}
