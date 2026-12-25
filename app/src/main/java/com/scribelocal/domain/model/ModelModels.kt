package com.scribelocal.domain.model

import java.io.File

enum class ModelKind { WHISPER, LLM }

data class ModelSpec(
    val id: String,
    val displayName: String,
    val kind: ModelKind,
    val url: String,
    val fileName: String,
    val expectedBytes: Long? = null,
    val expectedSha256: String? = null
)

enum class DownloadError { BUSY, INSUFFICIENT_STORAGE, NETWORK, HTTP_STATUS, CHECKSUM_MISMATCH, IO }

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long?) : DownloadState {
        val fraction: Float?
            get() = totalBytes?.takeIf { it > 0 }?.let { downloadedBytes.toFloat() / it }
    }
    data object Verifying : DownloadState
    data class Completed(val file: File) : DownloadState
    data class Failed(val error: DownloadError, val detail: String? = null) : DownloadState
}
