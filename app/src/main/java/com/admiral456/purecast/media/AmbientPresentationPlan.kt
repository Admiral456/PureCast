package com.admiral456.purecast.media

import kotlin.random.Random

/**
 * Deterministic, testable ordering for an automatic presentation.
 * Every cycle contains each selected item exactly once.
 */
object AmbientPresentationPlan {
    fun initialOrder(itemCount: Int, shuffle: Boolean, random: Random = Random.Default): List<Int> {
        require(itemCount >= 0) { "Počet položek prezentace nesmí být záporný." }
        val ordered = (0 until itemCount).toList()
        return if (shuffle) ordered.shuffled(random) else ordered
    }

    /**
     * Starts the next repeat cycle. When shuffled, avoid showing the same item
     * on both sides of the cycle boundary whenever more than one item exists.
     */
    fun nextOrder(
        itemCount: Int,
        shuffle: Boolean,
        previousLastIndex: Int?,
        random: Random = Random.Default
    ): List<Int> {
        val next = initialOrder(itemCount, shuffle, random).toMutableList()
        if (shuffle && next.size > 1 && next.firstOrNull() == previousLastIndex) {
            val replacement = next.indexOfFirst { it != previousLastIndex }
            if (replacement > 0) {
                val first = next[0]
                next[0] = next[replacement]
                next[replacement] = first
            }
        }
        return next
    }

    fun nextPosition(currentPosition: Int, orderSize: Int, repeat: Boolean): Int? {
        require(orderSize >= 0) { "Počet položek prezentace nesmí být záporný." }
        if (orderSize == 0 || currentPosition !in 0 until orderSize) return null
        return when {
            currentPosition < orderSize - 1 -> currentPosition + 1
            repeat -> 0
            else -> null
        }
    }

    fun intervalMillis(seconds: Float): Long =
        (seconds * 1_000f).toLong().coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)

    /** Accumulates only active time, never time spent while the presentation is paused. */
    fun accumulateActiveTime(currentMillis: Long, elapsedSinceLastTickMillis: Long, isPaused: Boolean): Long {
        require(currentMillis >= 0L) { "Dosavadní čas prezentace nesmí být záporný." }
        return if (isPaused) currentMillis
        else currentMillis + elapsedSinceLastTickMillis.coerceAtLeast(0L)
    }

    private const val MIN_INTERVAL_MS = 3_000L
    private const val MAX_INTERVAL_MS = 60_000L
}
