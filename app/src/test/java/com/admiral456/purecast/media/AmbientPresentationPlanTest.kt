package com.admiral456.purecast.media

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientPresentationPlanTest {
    @Test
    fun sequentialOrderKeepsTheOriginalSelectionOrder() {
        assertEquals(listOf(0, 1, 2, 3), AmbientPresentationPlan.initialOrder(4, shuffle = false))
    }

    @Test
    fun shuffleContainsEverySelectedItemExactlyOnce() {
        val order = AmbientPresentationPlan.initialOrder(20, shuffle = true, random = Random(42))
        assertEquals(20, order.size)
        assertEquals((0 until 20).toSet(), order.toSet())
    }

    @Test
    fun nextShuffledCycleDoesNotRepeatThePreviousLastItemAtTheBoundary() {
        val order = AmbientPresentationPlan.nextOrder(
            itemCount = 4,
            shuffle = true,
            previousLastIndex = 2,
            random = Random(3)
        )
        assertEquals((0 until 4).toSet(), order.toSet())
        assertFalse(order.first() == 2)
    }

    @Test
    fun oneItemShuffleRemainsValidAcrossRepeatCycles() {
        assertEquals(
            listOf(0),
            AmbientPresentationPlan.nextOrder(1, shuffle = true, previousLastIndex = 0, random = Random(1))
        )
    }

    @Test
    fun nextPositionAdvancesAndRepeatsOnlyWhenEnabled() {
        assertEquals(1, AmbientPresentationPlan.nextPosition(0, 3, repeat = false))
        assertEquals(2, AmbientPresentationPlan.nextPosition(1, 3, repeat = false))
        assertNull(AmbientPresentationPlan.nextPosition(2, 3, repeat = false))
        assertEquals(0, AmbientPresentationPlan.nextPosition(2, 3, repeat = true))
    }

    @Test
    fun intervalIsClampedToThreeThroughSixtySeconds() {
        assertEquals(3_000L, AmbientPresentationPlan.intervalMillis(0f))
        assertEquals(5_000L, AmbientPresentationPlan.intervalMillis(5f))
        assertEquals(60_000L, AmbientPresentationPlan.intervalMillis(90f))
    }
    @Test
    fun pausedTimeDoesNotAdvanceThePresentationClock() {
        val elapsed = AmbientPresentationPlan.accumulateActiveTime(
            currentMillis = 4_000L,
            elapsedSinceLastTickMillis = 10_000L,
            isPaused = true
        )
        assertEquals(4_000L, elapsed)
    }

    @Test
    fun resumedPresentationAccumulatesOnlyNewActiveTime() {
        val elapsed = AmbientPresentationPlan.accumulateActiveTime(
            currentMillis = 4_000L,
            elapsedSinceLastTickMillis = 500L,
            isPaused = false
        )
        assertEquals(4_500L, elapsed)
    }

    @Test
    fun negativeClockDeltaDoesNotReduceElapsedTime() {
        assertEquals(
            4_000L,
            AmbientPresentationPlan.accumulateActiveTime(4_000L, -500L, isPaused = false)
        )
    }

}
