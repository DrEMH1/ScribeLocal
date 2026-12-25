package com.scribelocal.data.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavWriter private constructor(private val raf: RandomAccessFile) : AutoCloseable {

    var framesWritten: Long = 0L
        private set

    private var scratch = ByteArray(0)
    private var closed = false

    fun writePcm(samples: ShortArray, count: Int) {
        val byteCount = count * BYTES_PER_SAMPLE
        if (scratch.size < byteCount) scratch = ByteArray(byteCount)
        ByteBuffer.wrap(scratch)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .put(samples, 0, count)
        raf.write(scratch, 0, byteCount)
        framesWritten += count
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            writeHeader(framesWritten * BYTES_PER_SAMPLE)
        } finally {
            raf.close()
        }
    }

    private fun writeHeader(dataBytes: Long) {
        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt((HEADER_SIZE - 8 + dataBytes).toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(CHANNELS.toShort())
            putInt(SAMPLE_RATE)
            putInt(SAMPLE_RATE * CHANNELS * BYTES_PER_SAMPLE)
            putShort((CHANNELS * BYTES_PER_SAMPLE).toShort())
            putShort(BITS_PER_SAMPLE.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes.toInt())
        }
        raf.seek(0)
        raf.write(header.array())
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val CHANNELS = 1
        const val BITS_PER_SAMPLE = 16
        private const val BYTES_PER_SAMPLE = 2
        private const val HEADER_SIZE = 44

        fun create(file: File): WavWriter {
            file.parentFile?.mkdirs()
            val raf = RandomAccessFile(file, "rw")
            raf.setLength(0)
            raf.write(ByteArray(HEADER_SIZE))
            return WavWriter(raf)
        }

        fun durationMs(frames: Long): Long = frames * 1000L / SAMPLE_RATE
    }
}
