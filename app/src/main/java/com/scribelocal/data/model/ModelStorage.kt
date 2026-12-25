package com.scribelocal.data.model

import android.content.Context
import android.os.StatFs
import com.scribelocal.domain.model.ModelKind
import java.io.File

object ModelStorage {
    const val RESERVE_BYTES = 256L * 1024 * 1024

    fun dir(context: Context): File = File(context.filesDir, "models").apply { mkdirs() }

    fun availableBytes(dir: File): Long = StatFs(dir.absolutePath).availableBytes

    fun installed(context: Context, kind: ModelKind): List<File> {
        val extension = if (kind == ModelKind.WHISPER) ".bin" else ".gguf"
        return dir(context).listFiles { f -> f.isFile && f.name.endsWith(extension) }
            ?.sortedBy { it.name }
            .orEmpty()
    }
}
