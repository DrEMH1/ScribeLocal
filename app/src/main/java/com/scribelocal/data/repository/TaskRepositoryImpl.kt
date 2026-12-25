package com.scribelocal.data.repository

import com.scribelocal.data.db.dao.TaskDao
import com.scribelocal.data.db.entity.TaskEntity
import com.scribelocal.domain.model.Task
import com.scribelocal.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class TaskRepositoryImpl @Inject constructor(
    private val taskDao: TaskDao
) : TaskRepository {

    override fun observeTasks(recordingId: Long): Flow<List<Task>> =
        taskDao.observeForRecording(recordingId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getTask(id: Long): Task? = taskDao.getById(id)?.toDomain()

    override suspend fun tasksForRecording(recordingId: Long): List<Task> =
        taskDao.getAllForRecording(recordingId).map { it.toDomain() }

    override suspend fun upcomingReminders(now: Long): List<Task> =
        taskDao.getUpcomingReminders(now).map { it.toDomain() }

    override suspend fun insert(recordingId: Long, text: String, reminderAt: Long?): Long =
        taskDao.insert(
            TaskEntity(
                recordingId = recordingId,
                text = text,
                isDone = false,
                isFromAi = false,
                reminderAt = reminderAt,
                createdAt = System.currentTimeMillis()
            )
        )

    override suspend fun setDone(id: Long, done: Boolean) = taskDao.setDone(id, done)

    override suspend fun setReminder(id: Long, reminderAt: Long?) =
        taskDao.setReminder(id, reminderAt)

    override suspend fun delete(id: Long) = taskDao.deleteById(id)

    private fun TaskEntity.toDomain() = Task(
        id = id,
        recordingId = recordingId,
        text = text,
        isDone = isDone,
        isFromAi = isFromAi,
        reminderAt = reminderAt,
        createdAt = createdAt
    )
}
