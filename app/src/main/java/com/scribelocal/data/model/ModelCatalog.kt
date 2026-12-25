package com.scribelocal.data.model

import com.scribelocal.domain.model.ModelKind
import com.scribelocal.domain.model.ModelSpec

object ModelCatalog {
    val whisperBase = ModelSpec(
        id = "whisper-base-q5",
        displayName = "Whisper base (q5_1)",
        kind = ModelKind.WHISPER,
        url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin",
        fileName = "ggml-base-q5_1.bin",
        expectedBytes = 60_000_000L
    )

    val whisperSmall = ModelSpec(
        id = "whisper-small-q5",
        displayName = "Whisper small (q5_1)",
        kind = ModelKind.WHISPER,
        url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin",
        fileName = "ggml-small-q5_1.bin",
        expectedBytes = 190_000_000L
    )

    val qwen15 = ModelSpec(
        id = "qwen2.5-1.5b-q4km",
        displayName = "Qwen2.5 1.5B Instruct (Q4_K_M)",
        kind = ModelKind.LLM,
        url = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
        fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
        expectedBytes = 1_120_000_000L
    )

    val all = listOf(whisperBase, whisperSmall, qwen15)
}
