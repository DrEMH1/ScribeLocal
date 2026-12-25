package com.scribelocal.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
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

@Database(
    entities = [
        RecordingEntity::class,
        TranscriptEntity::class,
        SummaryEntity::class,
        TaskEntity::class,
        NoteFtsEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class ScribeDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun transcriptDao(): TranscriptDao
    abstract fun summaryDao(): SummaryDao
    abstract fun taskDao(): TaskDao
    abstract fun searchIndexDao(): SearchIndexDao

    companion object {
        const val NAME = "scribe.db"
    }
}
