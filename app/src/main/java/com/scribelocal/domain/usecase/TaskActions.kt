package com.scribelocal.domain.usecase

import com.scribelocal.domain.repository.NoteRepository
import com.scribelocal.domain.repository.TaskRepository
import com.scribelocal.worker.ReminderScheduler
import com.scribelocal.worker.ScheduleResult
import javax.inject.Inject

class TaskActions @Inject constructor(
    private val taskRepository: TaskRepository,
    private val noteRepository: NoteRepository,
    private val scheduler: ReminderScheduler
) {
    suspend fun addTask(recordingId: Long, text: String, reminderAt: Long? = null): Long {
        val id = taskRepository.insert(recordingId, text, reminderAt)
        reminderAt?.takeIf { it > System.currentTimeMillis() }?.let { scheduler.schedule(id, it) }
        return id
    }

    suspend fun setReminder(taskId: Long, reminderAt: Long?): ScheduleResult? {
        scheduler.cancel(taskId)
        val valid = reminderAt?.takeIf { it > System.currentTimeMillis() }
        taskRepository.setReminder(taskId, valid)
        return valid?.let { scheduler.schedule(taskId, it) }
    }

    suspend fun setDone(taskId: Long, done: Boolean) {
        if (done) scheduler.cancel(taskId)
        taskRepository.setDone(taskId, done)
    }

    suspend fun deleteTask(taskId: Long) {
        scheduler.cancel(taskId)
        taskRepository.delete(taskId)
    }

    suspend fun replaceAiTasks(recordingId: Long, texts: List<String>) {
        taskRepository.tasksForRecording(recordingId)
            .filter { it.isFromAi }
            .forEach { scheduler.cancel(it.id) }
        noteRepository.replaceAiTasks(recordingId, texts)
    }

    suspend fun deleteRecording(recordingId: Long) {
        taskRepository.tasksForRecording(recordingId)
            .forEach { scheduler.cancel(it.id) }
        noteRepository.deleteRecording(recordingId)
    }
}
