package com.admiral456.purecast.server

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTransferCoverageTest {
    @Test
    fun oneCompleteRequestMarksTheWholeMediaDelivered() {
        val coverage = MediaTransferCoverage()
        assertTrue(coverage.record(0L, 999L, 1_000L))
        assertTrue(coverage.isComplete(1_000L))
    }

    @Test
    fun multipleAdjacentRangesCompleteTheMedia() {
        val coverage = MediaTransferCoverage()
        assertFalse(coverage.record(0L, 399L, 1_000L))
        assertFalse(coverage.isComplete(1_000L))
        assertTrue(coverage.record(400L, 999L, 1_000L))
        assertTrue(coverage.isComplete(1_000L))
    }

    @Test
    fun overlappingRangesAreMergedWithoutDoubleCounting() {
        val coverage = MediaTransferCoverage()
        assertFalse(coverage.record(0L, 599L, 1_000L))
        assertTrue(coverage.record(500L, 999L, 1_000L))
        assertTrue(coverage.isComplete(1_000L))
    }

    @Test
    fun aGapPreventsEarlyCompletion() {
        val coverage = MediaTransferCoverage()
        assertFalse(coverage.record(0L, 399L, 1_000L))
        assertFalse(coverage.record(500L, 999L, 1_000L))
        assertFalse(coverage.isComplete(1_000L))
    }

    @Test
    fun invalidRangesAreIgnored() {
        val coverage = MediaTransferCoverage()
        assertFalse(coverage.record(-1L, 10L, 100L))
        assertFalse(coverage.record(10L, 9L, 100L))
        assertFalse(coverage.record(0L, 100L, 100L))
        assertFalse(coverage.isComplete(100L))
    }
}
