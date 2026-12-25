package com.scribelocal.engine

object WhisperNative {
    init {
        System.loadLibrary("scribe_whisper")
    }

    external fun nativeInit(modelPath: String): Long
    external fun nativeTranscribe(handle: Long, samples: FloatArray, language: String, nThreads: Int): String
    external fun nativeDetectedLanguage(handle: Long): String
    external fun nativeAbort(handle: Long)
    external fun nativeFree(handle: Long)
}
