package com.scribelocal.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

enum class SpeechLanguage(val code: String) {
    AUTO("auto"),
    ARABIC("ar"),
    ENGLISH("en")
}

data class TranscriptionResult(
    val text: String,
    val detectedLanguage: String
)

class WhisperEngine(private val threads: Int = defaultThreadCount()) {

    private val callMutex = Mutex()
    private val stateLock = Any()

    @Volatile private var handle: Long = 0L

    fun isLoaded(): Boolean = handle != 0L

    suspend fun load(modelFile: File) {
        require(modelFile.isFile && modelFile.canRead()) {
            "Whisper model is not readable: ${modelFile.path}"
        }
        withContext(Dispatchers.IO) {
            callMutex.withLock {
                if (isLoaded()) throw EngineException("WhisperEngine is already loaded")

                NativeEngineSlot.acquire(OWNER)
                try {
                    val nativeHandle = WhisperNative.nativeInit(modelFile.absolutePath)
                    synchronized(stateLock) { handle = nativeHandle }
                } catch (e: RuntimeException) {
                    NativeEngineSlot.release(OWNER)
                    throw EngineException("Whisper model failed to load: ${modelFile.name}", e)
                }
            }
        }
    }

    suspend fun transcribe(wavFile: File, language: SpeechLanguage): TranscriptionResult =
        withContext(Dispatchers.Default) {
            callMutex.withLock {
                val nativeHandle = currentHandle()

                val cancelHook = currentCoroutineContext()[Job]?.invokeOnCompletion(onCancelling = true) { cause ->
                    if (cause is CancellationException) requestAbort()
                }
                try {
                    transcribeChunks(nativeHandle, wavFile, language)
                } catch (e: RuntimeException) {
                    currentCoroutineContext().ensureActive()
                    throw EngineException("Whisper transcription failed for ${wavFile.name}", e)
                } finally {
                    cancelHook?.dispose()
                }
            }
        }

    fun requestAbort() {
        synchronized(stateLock) {
            if (handle != 0L) WhisperNative.nativeAbort(handle)
        }
    }

    suspend fun release() {
        requestAbort()
        withContext(Dispatchers.IO) {
            callMutex.withLock {
                synchronized(stateLock) {
                    if (handle != 0L) {
                        WhisperNative.nativeFree(handle)
                        handle = 0L
                        NativeEngineSlot.release(OWNER)
                    }
                }
            }
        }
    }

    private fun currentHandle(): Long {
        synchronized(stateLock) {
            if (handle == 0L) throw EngineException("WhisperEngine is not loaded")
            return handle
        }
    }

    private suspend fun transcribeChunks(
        nativeHandle: Long,
        wavFile: File,
        language: SpeechLanguage
    ): TranscriptionResult {
        val text = StringBuilder()
        var detected = language.code

        PcmWavReader(wavFile).use { reader ->
            val buffer = FloatArray(CHUNK_SAMPLES)
            while (true) {
                currentCoroutineContext().ensureActive()

                val read = reader.readFloats(buffer)
                if (read == 0) break

                val chunk = if (read == buffer.size) buffer else buffer.copyOf(read)
                val part = WhisperNative.nativeTranscribe(nativeHandle, chunk, language.code, threads).trim()

                if (part.isNotEmpty()) {
                    if (text.isNotEmpty()) text.append(' ')
                    text.append(part)
                }
                detected = WhisperNative.nativeDetectedLanguage(nativeHandle)
            }
        }
        return TranscriptionResult(text.toString(), detected)
    }

    private companion object {
        const val OWNER = "whisper"
        const val SAMPLE_RATE = 16_000
        const val CHUNK_SAMPLES = SAMPLE_RATE * 60
    }
}
