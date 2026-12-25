package com.scribelocal.data.model

import android.content.Context
import com.scribelocal.domain.model.DownloadError
import com.scribelocal.domain.model.DownloadState
import com.scribelocal.domain.model.ModelSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val gate = Semaphore(1)

    fun download(spec: ModelSpec): Flow<DownloadState> = flow {
        if (!gate.tryAcquire()) {
            emit(DownloadState.Failed(DownloadError.BUSY))
            return@flow
        }
        try {
            fetch(spec)
        } finally {
            gate.release()
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun FlowCollector<DownloadState>.fetch(spec: ModelSpec) {
        val dir = ModelStorage.dir(context)
        val finalFile = File(dir, spec.fileName)
        val part = File(dir, "${spec.fileName}.part")
        var offset = if (part.exists()) part.length() else 0L

        val conn = (URL(spec.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            if (offset > 0) setRequestProperty("Range", "bytes=$offset-")
        }

        try {
            val code = conn.responseCode
            when (code) {
                206 -> Unit
                200 -> offset = 0L
                416 -> {
                    part.delete()
                    emit(DownloadState.Failed(DownloadError.HTTP_STATUS, "range not satisfiable"))
                    return
                }
                else -> {
                    emit(DownloadState.Failed(DownloadError.HTTP_STATUS, code.toString()))
                    return
                }
            }
            val resumed = code == 206

            val remaining = conn.contentLengthLong.takeIf { it > 0 }
            val total = remaining?.plus(offset) ?: spec.expectedBytes

            val needed = (total ?: 0L) - offset
            if (needed > 0 && ModelStorage.availableBytes(dir) < needed + ModelStorage.RESERVE_BYTES) {
                emit(DownloadState.Failed(DownloadError.INSUFFICIENT_STORAGE))
                return
            }

            var downloaded = offset
            var lastReport = offset
            emit(DownloadState.Downloading(downloaded, total))

            FileOutputStream(part, resumed).use { out ->
                conn.inputStream.use { input ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        downloaded += n
                        if (downloaded - lastReport >= REPORT_EVERY_BYTES) {
                            lastReport = downloaded
                            emit(DownloadState.Downloading(downloaded, total))
                        }
                    }
                }
            }

            if (total != null && downloaded != total) {
                emit(DownloadState.Failed(DownloadError.NETWORK, "incomplete body, will resume"))
                return
            }

            emit(DownloadState.Verifying)
            spec.expectedSha256?.let { expected ->
                val actual = sha256(part)
                if (!actual.equals(expected, ignoreCase = true)) {
                    part.delete()
                    emit(DownloadState.Failed(DownloadError.CHECKSUM_MISMATCH))
                    return
                }
            }

            finalFile.delete()
            if (!part.renameTo(finalFile)) {
                emit(DownloadState.Failed(DownloadError.IO, "could not move file into place"))
                return
            }
            emit(DownloadState.Completed(finalFile))
        } catch (e: IOException) {
            emit(DownloadState.Failed(DownloadError.NETWORK, e.message))
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 30_000
        const val BUFFER_BYTES = 64 * 1024
        const val REPORT_EVERY_BYTES = 256 * 1024L
    }
}
