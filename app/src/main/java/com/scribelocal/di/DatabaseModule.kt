package com.scribelocal.di

import android.content.Context
import androidx.room.Room
import com.scribelocal.data.db.ScribeDatabase
import com.scribelocal.data.db.dao.RecordingDao
import com.scribelocal.data.db.dao.SearchIndexDao
import com.scribelocal.data.db.dao.SummaryDao
import com.scribelocal.data.db.dao.TaskDao
import com.scribelocal.data.db.dao.TranscriptDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ScribeDatabase =
        Room.databaseBuilder(context, ScribeDatabase::class.java, ScribeDatabase.NAME).build()

    @Provides fun provideRecordingDao(db: ScribeDatabase): RecordingDao = db.recordingDao()
    @Provides fun provideTranscriptDao(db: ScribeDatabase): TranscriptDao = db.transcriptDao()
    @Provides fun provideSummaryDao(db: ScribeDatabase): SummaryDao = db.summaryDao()
    @Provides fun provideTaskDao(db: ScribeDatabase): TaskDao = db.taskDao()
    @Provides fun provideSearchIndexDao(db: ScribeDatabase): SearchIndexDao = db.searchIndexDao()
}
