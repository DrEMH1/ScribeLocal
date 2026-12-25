package com.scribelocal.engine

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class PcmWavReader(file: File) : Closeable {

    private val raf = RandomAccessFile(file, "r")
    private var remaining: Long = 0L
    private var scratch = ByteArray(0)

    init {
        try {
            val riff = readExact(12)
            require(riff.ascii(0) == "RIFF" && riff.ascii(8) == "WAVE") { "Not a RIFF/WAVE file" }

            var formatOk = false
            var dataStart = -1L
            var declaredBytes = 0L

            while (dataStart < 0) {
                val header = readExact(8)
                val id = header.ascii(0)
                val size = ByteBuffer.wrap(header, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL

                when (id) {
                    "fmt " -> {
                        val fmt = ByteBuffer.wrap(readExact(size.toInt())).order(ByteOrder.LITTLE_ENDIAN)
                        val audioFormat = fmt.getShort(0).toInt()
                        val channels = fmt.getShort(2).toInt()
                        val sampleRate = fmt.getInt(4)
                        val bits = fmt.getShort(14).toInt()
                        require(audioFormat == 1 && channels == 1 && sampleRate == 16_000 && bits == 16) {
                            "Expected 16 kHz mono 16-bit PCM, got format=$audioFormat ch=$channels rate=$sampleRate bits=$bits"
                        }
                        formatOk = true
                    }
                    "data" -> {
                        require(formatOk) { "data chunk before fmt chunk" }
                        dataStart = raf.filePointer
                        declaredBytes = size
                    }
                    else -> raf.seek(raf.filePointer + size)
                }
            }

            val available = raf.length() - dataStart
            remaining = if (declaredBytes == 0L || declaredBytes > available) available else declaredBytes
        } catch (e: Exception) {
            raf.close()
            throw e
        }
    }

    fun readFloats(out: FloatArray): Int {
        val frames = minOf(out.size.toLong(), remaining / 2).toInt()
        if (frames <= 0) return 0

        val byteCount = frames * 2
        if (scratch.size < byteCount) scratch = ByteArray(byteCount)
        raf.readFully(scratch, 0, byteCount)
        remaining -= byteCount

        val shorts = ByteBuffer.wrap(scratch, 0, byteCount).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        for (i in 0 until frames) {
            out[i] = shorts.get(i) / 32768f
        }
        return frames
    }

    override fun close() {
        raf.close()
    }

    private fun readExact(n: Int): ByteArray {
        val bytes = ByteArray(n)
        raf.readFully(bytes)
        return bytes
    }

    private fun ByteArray.ascii(offset: Int): String =
        String(this, offset, 4, Charsets.US_ASCII)
}
