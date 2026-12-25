package com.scribelocal.worker

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.scribelocal.domain.model.ProcessingStatus
import com.scribelocal.domain.repository.NoteRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProcessingScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val noteRepository: NoteRepository
) {
    fun enqueue(recordingId: Long) {
        val request = OneTimeWorkRequestBuilder<ProcessingWorker>()
            .setInputData(workDataOf(ProcessingWorker.KEY_RECORDING_ID to recordingId))
            .addTag(ProcessingWorker.WORK_TAG)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName(recordingId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    suspend fun retry(recordingId: Long) {
        noteRepository.updateStatus(recordingId, ProcessingStatus.QUEUED, null)
        enqueue(recordingId)
    }

    fun cancel(recordingId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueName(recordingId))
    }

    private fun uniqueName(recordingId: Long) = "process-recording-$recordingId"
}
