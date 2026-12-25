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

class LlamaEngine(private val threads: Int = defaultThreadCount()) {

    private val callMutex = Mutex()
    private val stateLock = Any()

    @Volatile private var handle: Long = 0L
    @Volatile private var contextTokens: Int = 0

    fun isLoaded(): Boolean = handle != 0L

    suspend fun load(modelFile: File, contextTokens: Int = DEFAULT_CONTEXT_TOKENS) {
        require(modelFile.isFile && modelFile.canRead()) {
            "LLM model is not readable: ${modelFile.path}"
        }
        require(contextTokens in MIN_CONTEXT_TOKENS..MAX_CONTEXT_TOKENS) {
            "contextTokens must be in $MIN_CONTEXT_TOKENS..$MAX_CONTEXT_TOKENS"
        }
        withContext(Dispatchers.IO) {
            callMutex.withLock {
                if (isLoaded()) throw EngineException("LlamaEngine is already loaded")

                NativeEngineSlot.acquire(OWNER)
                try {
                    val nativeHandle = LlamaNative.nativeInit(modelFile.absolutePath, contextTokens, threads)
                    synchronized(stateLock) {
                        handle = nativeHandle
                        this@LlamaEngine.contextTokens = contextTokens
                    }
                } catch (e: RuntimeException) {
                    NativeEngineSlot.release(OWNER)
                    throw EngineException("LLM model failed to load: ${modelFile.name}", e)
                }
            }
        }
    }

    suspend fun complete(
        systemPrompt: String,
        userPrompt: String,
        maxNewTokens: Int = DEFAULT_MAX_NEW_TOKENS
    ): String = withContext(Dispatchers.Default) {
        callMutex.withLock {
            val nativeHandle = currentHandle()
            require(maxNewTokens in 1..contextTokens) { "maxNewTokens out of range" }

            val cancelHook = currentCoroutineContext()[Job]?.invokeOnCompletion(onCancelling = true) { cause ->
                if (cause is CancellationException) requestAbort()
            }
            try {
                LlamaNative.nativeGenerate(nativeHandle, chatMlPrompt(systemPrompt, userPrompt), maxNewTokens)
            } catch (e: RuntimeException) {
                currentCoroutineContext().ensureActive()
                throw EngineException("LLM generation failed", e)
            } finally {
                cancelHook?.dispose()
            }
        }
    }

    fun requestAbort() {
        synchronized(stateLock) {
            if (handle != 0L) LlamaNative.nativeAbort(handle)
        }
    }

    suspend fun release() {
        requestAbort()
        withContext(Dispatchers.IO) {
            callMutex.withLock {
                synchronized(stateLock) {
                    if (handle != 0L) {
                        LlamaNative.nativeFree(handle)
                        handle = 0L
                        contextTokens = 0
                        NativeEngineSlot.release(OWNER)
                    }
                }
            }
        }
    }

    private fun currentHandle(): Long {
        synchronized(stateLock) {
            if (handle == 0L) throw EngineException("LlamaEngine is not loaded")
            return handle
        }
    }

    private fun chatMlPrompt(system: String, user: String): String =
        "<|im_start|>system\n$system<|im_end|>\n" +
            "<|im_start|>user\n$user<|im_end|>\n" +
            "<|im_start|>assistant\n"

    companion object {
        private const val OWNER = "llama"
        const val DEFAULT_CONTEXT_TOKENS = 4096
        const val DEFAULT_MAX_NEW_TOKENS = 1024
        private const val MIN_CONTEXT_TOKENS = 512
        private const val MAX_CONTEXT_TOKENS = 16384
    }
}
