package com.scribelocal.data.repository

import androidx.room.withTransaction
import com.scribelocal.data.db.FtsQuery
import com.scribelocal.data.db.ScribeDatabase
import com.scribelocal.data.db.dao.RecordingDao
import com.scribelocal.data.db.dao.SearchIndexDao
import com.scribelocal.data.db.dao.SummaryDao
import com.scribelocal.data.db.dao.TaskDao
import com.scribelocal.data.db.dao.TranscriptDao
import com.scribelocal.data.db.entity.NoteFtsEntity
import com.scribelocal.data.db.entity.RecordingEntity
import com.scribelocal.data.db.entity.SummaryEntity
import com.scribelocal.data.db.entity.TaskEntity
import com.scribelocal.data.db.entity.TranscriptEntity
import com.scribelocal.domain.model.ProcessingStatus
import com.scribelocal.domain.model.Recording
import com.scribelocal.domain.model.Summary
import com.scribelocal.domain.model.Transcript
import com.scribelocal.domain.repository.NoteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import java.io.File
import javax.inject.Inject

class NoteRepositoryImpl @Inject constructor(
    private val database: ScribeDatabase,
    private val recordingDao: RecordingDao,
    private val transcriptDao: TranscriptDao,
    private val summaryDao: SummaryDao,
    private val taskDao: TaskDao,
    private val searchIndexDao: SearchIndexDao
) : NoteRepository {

    override fun observeRecordings(query: String): Flow<List<Recording>> {
        val match = FtsQuery.build(query)
        val source = if (match == null) recordingDao.observeAll() else recordingDao.search(match)
        return source.map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeRecording(id: Long): Flow<Recording?> =
        recordingDao.observeById(id).map { it?.toDomain() }

    override fun observeTranscript(recordingId: Long): Flow<Transcript?> =
        transcriptDao.observe(recordingId).map { it?.toDomain() }

    override fun observeSummary(recordingId: Long): Flow<Summary?> =
        summaryDao.observe(recordingId).map { row ->
            row?.let {
                Summary(
                    recordingId = it.recordingId,
                    summary = it.summary,
                    keyPoints = JSONArray(it.keyPointsJson).let { arr ->
                        (0 until arr.length()).map { i -> arr.getString(i) }
                    }
                )
            }
        }

    override suspend fun getRecording(id: Long): Recording? =
        recordingDao.getById(id)?.toDomain()

    override suspend fun getTranscript(recordingId: Long): Transcript? =
        transcriptDao.getByRecordingId(recordingId)?.toDomain()

    override suspend fun createRecording(recording: Recording): Long =
        database.withTransaction {
            val id = recordingDao.insert(recording.toEntity())
            refreshSearchIndex(id)
            id
        }

    override suspend fun updateStatus(id: Long, status: ProcessingStatus, errorMessage: String?) {
        recordingDao.updateStatus(id, status, errorMessage)
    }

    override suspend fun updateTitle(id: Long, title: String) {
        database.withTransaction {
            recordingDao.updateTitle(id, title)
            refreshSearchIndex(id)
        }
    }

    override suspend fun saveTranscript(recordingId: Long, text: String, language: String) {
        database.withTransaction {
            transcriptDao.upsert(
                TranscriptEntity(
                    recordingId = recordingId,
                    text = text,
                    language = language,
                    translatedText = null,
                    translatedLanguage = null,
                    updatedAt = System.currentTimeMillis()
                )
            )
            refreshSearchIndex(recordingId)
        }
    }

    override suspend fun saveTranslation(recordingId: Long, text: String, language: String) {
        transcriptDao.updateTranslation(recordingId, text, language)
    }

    override suspend fun saveSummary(recordingId: Long, summary: String, keyPoints: List<String>) {
        database.withTransaction {
            summaryDao.upsert(
                SummaryEntity(
                    recordingId = recordingId,
                    summary = summary,
                    keyPointsJson = JSONArray(keyPoints).toString(),
                    generatedAt = System.currentTimeMillis()
                )
            )
            refreshSearchIndex(recordingId)
        }
    }

    override suspend fun replaceAiTasks(recordingId: Long, texts: List<String>) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            taskDao.deleteAiTasks(recordingId)
            texts.forEach { text ->
                taskDao.insert(
                    TaskEntity(
                        recordingId = recordingId,
                        text = text,
                        isDone = false,
                        isFromAi = true,
                        reminderAt = null,
                        createdAt = now
                    )
                )
            }
        }
    }

    override suspend fun deleteRecording(id: Long) {
        val existing = recordingDao.getById(id)
        database.withTransaction {
            recordingDao.deleteById(id)
            searchIndexDao.delete(id.toInt())
        }
        existing?.let { File(it.audioPath).delete() }
    }

    private suspend fun refreshSearchIndex(recordingId: Long) {
        val recording = recordingDao.getById(recordingId) ?: return
        val transcript = transcriptDao.getByRecordingId(recordingId)?.text.orEmpty()
        val summary = summaryDao.getByRecordingId(recordingId)
            ?.let { "${it.summary} ${it.keyPointsJson}" }
            .orEmpty()

        searchIndexDao.upsert(
            NoteFtsEntity(
                rowid = recordingId.toInt(),
                title = recording.title,
                transcript = transcript,
                summary = summary
            )
        )
    }
}

private fun RecordingEntity.toDomain() = Recording(
    id = id,
    title = title,
    createdAt = createdAt,
    durationMs = durationMs,
    audioPath = audioPath,
    status = status,
    language = language,
    errorMessage = errorMessage
)

private fun Recording.toEntity() = RecordingEntity(
    id = id,
    title = title,
    createdAt = createdAt,
    durationMs = durationMs,
    audioPath = audioPath,
    status = status,
    language = language,
    errorMessage = errorMessage
)

private fun TranscriptEntity.toDomain() = Transcript(
    recordingId = recordingId,
    text = text,
    language = language,
    translatedText = translatedText,
    translatedLanguage = translatedLanguage
)
