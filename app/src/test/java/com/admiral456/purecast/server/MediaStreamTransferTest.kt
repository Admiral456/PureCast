package com.admiral456.purecast.server

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MediaStreamTransferTest {
    @Test
    fun copiesLargePayloadByteForByte() {
        val source = ByteArray(3 * 1024 * 1024) { (it * 31).toByte() }
        val output = ByteArrayOutputStream()

        MediaStreamTransfer.copyExactly(ByteArrayInputStream(source), output, source.size.toLong())

        assertArrayEquals(source, output.toByteArray())
    }

    @Test
    fun copiesOnlyTheRequestedRangeLength() {
        val output = ByteArrayOutputStream()

        val copied = MediaStreamTransfer.copyExactly(
            ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5)),
            output,
            3
        )

        assertEquals(3L, copied)
        assertArrayEquals(byteArrayOf(1, 2, 3), output.toByteArray())
    }

    @Test
    fun zeroLengthTransferReturnsZeroWithoutChangingOutput() {
        val output = ByteArrayOutputStream()
        val copied = MediaStreamTransfer.copyExactly(
            ByteArrayInputStream(byteArrayOf(1, 2, 3)),
            output,
            0
        )

        assertEquals(0L, copied)
        assertArrayEquals(byteArrayOf(), output.toByteArray())
    }

    @Test
    fun copyFailsWhenProviderEndsBeforeAdvertisedLength() {
        val output = ByteArrayOutputStream()

        assertThrows(IOException::class.java) {
            MediaStreamTransfer.copyExactly(ByteArrayInputStream(byteArrayOf(1, 2)), output, 3)
        }
    }

    @Test
    fun skipFallsBackToReadsWhenProviderCannotSkip() {
        val delegate = ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5))
        val input = object : InputStream() {
            override fun skip(n: Long): Long = 0
            override fun read(): Int = delegate.read()
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                delegate.read(buffer, offset, length)
        }
        val output = ByteArrayOutputStream()

        MediaStreamTransfer.skipExactly(input, 3)
        MediaStreamTransfer.copyExactly(input, output, 2)

        assertArrayEquals(byteArrayOf(4, 5), output.toByteArray())
        assertEquals(-1, input.read())
    }

    @Test
    fun copyFallsBackToSingleByteReadWhenBulkReadReturnsZero() {
        val delegate = ByteArrayInputStream(byteArrayOf(7, 8))
        var firstBulkRead = true
        val input = object : InputStream() {
            override fun read(): Int = delegate.read()
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (firstBulkRead) {
                    firstBulkRead = false
                    return 0
                }
                return delegate.read(buffer, offset, length)
            }
        }
        val output = ByteArrayOutputStream()

        MediaStreamTransfer.copyExactly(input, output, 2)

        assertArrayEquals(byteArrayOf(7, 8), output.toByteArray())
    }

    @Test
    fun skipFailsWhenProviderEndsBeforeRequestedOffset() {
        assertThrows(IOException::class.java) {
            MediaStreamTransfer.skipExactly(ByteArrayInputStream(byteArrayOf(1)), 2)
        }
    }
}

