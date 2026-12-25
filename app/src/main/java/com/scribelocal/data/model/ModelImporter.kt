package com.scribelocal.data.model

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.scribelocal.domain.model.ModelKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

class ModelImporter @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun import(uri: Uri, kind: ModelKind): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "model"
            var sizeBytes: Long? = null
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.let { displayName = it }
                        if (!cursor.isNull(1)) sizeBytes = cursor.getLong(1)
                    }
                }

            val expectedExt = if (kind == ModelKind.WHISPER) ".bin" else ".gguf"
            require(displayName.lowercase().endsWith(expectedExt)) {
                "Expected a $expectedExt file for this model type"
            }

            val dir = ModelStorage.dir(context)
            sizeBytes?.let { size ->
                require(ModelStorage.availableBytes(dir) >= size + ModelStorage.RESERVE_BYTES) {
                    "Not enough free storage for this model"
                }
            }

            val target = File(dir, sanitize(displayName))
            val part = File(dir, "${target.name}.part")

            val input = resolver.openInputStream(uri) ?: error("Cannot open the selected file")
            input.use { source ->
                val header = ByteArray(MAGIC_BYTES)
                val read = source.read(header)
                require(read == MAGIC_BYTES && magicMatches(kind, header)) {
                    "The file is not a valid ${if (kind == ModelKind.WHISPER) "GGML" else "GGUF"} model"
                }
                FileOutputStream(part).use { out ->
                    out.write(header, 0, read)
                    val buffer = ByteArray(COPY_BUFFER)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = source.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                }
            }

            target.delete()
            check(part.renameTo(target)) { "Could not move the imported model into place" }
            target
        }
    }

    private fun magicMatches(kind: ModelKind, header: ByteArray): Boolean = when (kind) {
        ModelKind.WHISPER -> header.contentEquals(byteArrayOf(0x6c, 0x6d, 0x67, 0x67))
        ModelKind.LLM -> header.contentEquals("GGUF".toByteArray(Charsets.US_ASCII))
    }

    private fun sanitize(name: String): String =
        name.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private companion object {
        const val MAGIC_BYTES = 4
        const val COPY_BUFFER = 64 * 1024
    }
}
