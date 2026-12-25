package com.admiral456.purecast.server

/**
 * Tracks completed byte ranges requested by a DLNA renderer. A still image is
 * ready for its presentation interval only after the renderer has received all
 * bytes, including when it downloads the resource in multiple Range requests.
 */
internal class MediaTransferCoverage {
    private val completedRanges = mutableListOf<LongRange>()

    @Synchronized
    fun record(start: Long, endInclusive: Long, totalLength: Long): Boolean {
        if (totalLength <= 0L || start < 0L || endInclusive < start || endInclusive >= totalLength) {
            return false
        }
        completedRanges += start..endInclusive
        return isCompleteLocked(totalLength)
    }

    @Synchronized
    fun isComplete(totalLength: Long): Boolean =
        totalLength > 0L && isCompleteLocked(totalLength)

    private fun isCompleteLocked(totalLength: Long): Boolean {
        var nextRequiredByte = 0L
        completedRanges.sortedBy { it.first }.forEach { range ->
            if (range.first > nextRequiredByte) return false
            if (range.last >= nextRequiredByte) {
                nextRequiredByte = range.last + 1L
            }
            if (nextRequiredByte >= totalLength) return true
        }
        return false
    }
}
