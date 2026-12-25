package com.scribelocal.data.audio

import android.content.Context
import java.io.File
import java.util.UUID

object RecordingFiles {
    fun newRecordingFile(context: Context): File {
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        return File(dir, "rec_${UUID.randomUUID()}.wav")
    }
}
