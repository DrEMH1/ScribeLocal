package com.scribelocal.engine

object LlamaNative {
    init {
        System.loadLibrary("scribe_llama")
    }

    external fun nativeInit(modelPath: String, nCtx: Int, nThreads: Int): Long
    external fun nativeGenerate(handle: Long, prompt: String, maxNewTokens: Int): String
    external fun nativeAbort(handle: Long)
    external fun nativeFree(handle: Long)
}
