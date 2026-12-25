package com.scribelocal.domain.model

enum class ProcessingStatus {
    RECORDING,
    QUEUED,
    TRANSCRIBING,
    SUMMARIZING,
    COMPLETED,
    FAILED
}

data class Recording(
    val id: Long = 0L,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val audioPath: String,
    val status: ProcessingStatus,
    val language: String? = null,
    val errorMessage: String? = null
)

data class Transcript(
    val recordingId: Long,
    val text: String,
    val language: String,
    val translatedText: String?,
    val translatedLanguage: String?
)

data class Summary(
    val recordingId: Long,
    val summary: String,
    val keyPoints: List<String>
)

data class Task(
    val id: Long,
    val recordingId: Long,
    val text: String,
    val isDone: Boolean,
    val isFromAi: Boolean,
    val reminderAt: Long?,
    val createdAt: Long
)

enum class RecordingPhase { IDLE, RECORDING, PAUSED, SAVING }

enum class RecordingError {
    MIC_PERMISSION,
    MIC_UNAVAILABLE,
    FOREGROUND_START_FAILED,
    LOW_STORAGE,
    WRITE_FAILED,
    AUDIO_READ_FAILED
}

data class RecordingSessionState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val elapsedMs: Long = 0L,
    val amplitudes: List<Float> = emptyList(),
    val error: RecordingError? = null,
    val lastSavedRecordingId: Long? = null
)
