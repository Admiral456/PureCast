package com.admiral456.purecast.server

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Bounded stream operations used to serve an original media file or a byte range. */
internal object MediaStreamTransfer {
    fun skipExactly(input: InputStream, byteCount: Long) {
        var remaining = byteCount
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                if (input.read() < 0) throw IOException("Soubor skončil před požadovaným rozsahem.")
                remaining--
            }
        }
    }

    fun copyExactly(input: InputStream, output: OutputStream, byteCount: Long): Long {
        require(byteCount >= 0L) { "Počet bajtů nesmí být záporný." }
        var remaining = byteCount
        var copied = 0L
        val buffer = ByteArray(BUFFER_SIZE)
        while (remaining > 0L) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read < 0) throw IOException("Zdrojový soubor skončil před koncem přenosu.")
            if (read == 0) {
                val nextByte = input.read()
                if (nextByte < 0) throw IOException("Zdrojový soubor skončil před koncem přenosu.")
                output.write(nextByte)
                remaining--
                copied++
            } else {
                output.write(buffer, 0, read)
                remaining -= read
                copied += read
            }
        }
        return copied
    }

    private const val BUFFER_SIZE = 64 * 1024
}

