package com.admiral456.purecast.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RangeRequestPolicyTest {
    @Test
    fun validByteRangeProducesPartialResponsePlan() {
        assertEquals(
            RangeRequestPlan(ByteRange(10, 19), unsatisfiable = false),
            RangeRequestPolicy.resolve("bytes=10-19", totalLength = 100)
        )
    }

    @Test
    fun malformedAndOutOfBoundsByteRangesAreUnsatisfiableWhenLengthIsKnown() {
        assertTrue(RangeRequestPolicy.resolve("bytes=100-", totalLength = 100).unsatisfiable)
        assertTrue(RangeRequestPolicy.resolve("bytes=bad", totalLength = 100).unsatisfiable)
    }

    @Test
    fun byteRangeOnKnownEmptyResourceIsUnsatisfiable() {
        val plan = RangeRequestPolicy.resolve("bytes=0-", totalLength = 0)

        assertEquals(null, plan.range)
        assertTrue(plan.unsatisfiable)
    }

    @Test
    fun unknownResourceLengthDoesNotClaimTheRangeIsUnsatisfiable() {
        val plan = RangeRequestPolicy.resolve("bytes=10-19", totalLength = -1)

        assertEquals(null, plan.range)
        assertFalse(plan.unsatisfiable)
    }

    @Test
    fun absentOrUnsupportedRangeUsesAFullResponse() {
        assertEquals(RangeRequestPlan(null, false), RangeRequestPolicy.resolve(null, 100))
        assertEquals(RangeRequestPlan(null, false), RangeRequestPolicy.resolve("items=1-2", 100))
    }
}

