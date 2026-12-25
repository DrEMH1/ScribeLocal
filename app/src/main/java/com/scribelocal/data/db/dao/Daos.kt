package com.scribelocal.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.scribelocal.data.db.entity.NoteFtsEntity
import com.scribelocal.data.db.entity.RecordingEntity
import com.scribelocal.data.db.entity.SummaryEntity
import com.scribelocal.data.db.entity.TaskEntity
import com.scribelocal.data.db.entity.TranscriptEntity
import com.scribelocal.domain.model.ProcessingStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Insert
    suspend fun insert(entity: RecordingEntity): Long

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun getById(id: Long): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE id = :id")
    fun observeById(id: Long): Flow<RecordingEntity?>

    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query(
        """
        SELECT recordings.* FROM recordings
        INNER JOIN note_fts ON note_fts.rowid = recordings.id
        WHERE note_fts MATCH :match
        ORDER BY recordings.createdAt DESC
        """
    )
    fun search(match: String): Flow<List<RecordingEntity>>

    @Query("UPDATE recordings SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: Long, status: ProcessingStatus, errorMessage: String?)

    @Query("UPDATE recordings SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TranscriptDao {
    @Upsert
    suspend fun upsert(entity: TranscriptEntity)

    @Query("SELECT * FROM transcripts WHERE recordingId = :recordingId")
    suspend fun getByRecordingId(recordingId: Long): TranscriptEntity?

    @Query("SELECT * FROM transcripts WHERE recordingId = :recordingId")
    fun observe(recordingId: Long): Flow<TranscriptEntity?>

    @Query(
        "UPDATE transcripts SET translatedText = :text, translatedLanguage = :language " +
            "WHERE recordingId = :recordingId"
    )
    suspend fun updateTranslation(recordingId: Long, text: String?, language: String?)
}

@Dao
interface SummaryDao {
    @Upsert
    suspend fun upsert(entity: SummaryEntity)

    @Query("SELECT * FROM summaries WHERE recordingId = :recordingId")
    suspend fun getByRecordingId(recordingId: Long): SummaryEntity?

    @Query("SELECT * FROM summaries WHERE recordingId = :recordingId")
    fun observe(recordingId: Long): Flow<SummaryEntity?>
}

@Dao
interface TaskDao {
    @Insert
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE recordingId = :recordingId")
    suspend fun getAllForRecording(recordingId: Long): List<TaskEntity>

    @Query("UPDATE tasks SET isDone = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("UPDATE tasks SET reminderAt = :reminderAt WHERE id = :id")
    suspend fun setReminder(id: Long, reminderAt: Long?)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM tasks WHERE recordingId = :recordingId AND isFromAi = 1")
    suspend fun deleteAiTasks(recordingId: Long)

    @Query("SELECT * FROM tasks WHERE recordingId = :recordingId ORDER BY isDone ASC, createdAt ASC")
    fun observeForRecording(recordingId: Long): Flow<List<TaskEntity>>

    @Query(
        "SELECT * FROM tasks WHERE reminderAt IS NOT NULL AND isDone = 0 " +
            "AND reminderAt > :now ORDER BY reminderAt ASC"
    )
    suspend fun getUpcomingReminders(now: Long): List<TaskEntity>
}

@Dao
interface SearchIndexDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: NoteFtsEntity)

    @Query("DELETE FROM note_fts WHERE rowid = :rowid")
    suspend fun delete(rowid: Int)
}
