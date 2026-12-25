package com.scribelocal.domain.repository

import com.scribelocal.domain.model.ProcessingStatus
import com.scribelocal.domain.model.Recording
import com.scribelocal.domain.model.Summary
import com.scribelocal.domain.model.Transcript
import kotlinx.coroutines.flow.Flow

interface NoteRepository {
    fun observeRecordings(query: String = ""): Flow<List<Recording>>
    fun observeRecording(id: Long): Flow<Recording?>
    fun observeTranscript(recordingId: Long): Flow<Transcript?>
    fun observeSummary(recordingId: Long): Flow<Summary?>
    suspend fun getRecording(id: Long): Recording?
    suspend fun getTranscript(recordingId: Long): Transcript?
    suspend fun createRecording(recording: Recording): Long
    suspend fun updateStatus(id: Long, status: ProcessingStatus, errorMessage: String? = null)
    suspend fun updateTitle(id: Long, title: String)
    suspend fun saveTranscript(recordingId: Long, text: String, language: String)
    suspend fun saveTranslation(recordingId: Long, text: String, language: String)
    suspend fun saveSummary(recordingId: Long, summary: String, keyPoints: List<String>)
    suspend fun replaceAiTasks(recordingId: Long, texts: List<String>)
    suspend fun deleteRecording(id: Long)
}
