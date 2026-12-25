package com.scribelocal.domain.repository

import com.scribelocal.domain.model.Task
import kotlinx.coroutines.flow.Flow

interface TaskRepository {
    fun observeTasks(recordingId: Long): Flow<List<Task>>
    suspend fun getTask(id: Long): Task?
    suspend fun tasksForRecording(recordingId: Long): List<Task>
    suspend fun upcomingReminders(now: Long): List<Task>
    suspend fun insert(recordingId: Long, text: String, reminderAt: Long?): Long
    suspend fun setDone(id: Long, done: Boolean)
    suspend fun setReminder(id: Long, reminderAt: Long?)
    suspend fun delete(id: Long)
}
