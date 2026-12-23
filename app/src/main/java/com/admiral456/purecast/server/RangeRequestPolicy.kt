package com.admiral456.purecast.server

/** Resolves whether a Range header can be served from the available resource length. */
internal data class RangeRequestPlan(
    val range: ByteRange?,
    val unsatisfiable: Boolean
)

internal object RangeRequestPolicy {
    fun resolve(rangeHeader: String?, totalLength: Long): RangeRequestPlan {
        val requestsBytes = rangeHeader?.startsWith("bytes=", ignoreCase = true) == true
        if (!requestsBytes || totalLength < 0L) {
            return RangeRequestPlan(range = null, unsatisfiable = false)
        }

        val range = RangeParser.parse(rangeHeader, totalLength)
        return RangeRequestPlan(range = range, unsatisfiable = range == null)
    }
}

