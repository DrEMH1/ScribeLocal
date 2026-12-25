package com.scribelocal.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.scribelocal.domain.model.ProcessingStatus
import com.scribelocal.domain.repository.ModelRegistry
import com.scribelocal.domain.repository.NoteRepository
import com.scribelocal.domain.usecase.TaskActions
import com.scribelocal.engine.EngineException
import com.scribelocal.engine.JsonOutputParser
import com.scribelocal.engine.LlamaEngine
import com.scribelocal.engine.ParsedNotes
import com.scribelocal.engine.PromptTemplates
import com.scribelocal.engine.SpeechLanguage
import com.scribelocal.engine.TranscriptionResult
import com.scribelocal.engine.WhisperEngine
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

@HiltWorker
class ProcessingWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val noteRepository: NoteRepository,
    private val modelRegistry: ModelRegistry,
    private val taskActions: TaskActions
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val recordingId = inputData.getLong(KEY_RECORDING_ID, -1L)
        if (recordingId < 0) return Result.failure()

        return pipelineMutex.withLock { runPipeline(recordingId) }
    }

    private suspend fun runPipeline(recordingId: Long): Result {
        val recording = noteRepository.getRecording(recordingId) ?: return Result.failure()
        if (recording.status == ProcessingStatus.COMPLETED) return Result.success()

        val whisperModel = modelRegistry.activeWhisperModel()
        val llmModel = modelRegistry.activeLlmModel()
        if (whisperModel == null || llmModel == null) {
            return fail(recordingId, "No active model. Download or import Whisper and LLM models in Settings.")
        }

        val audio = File(recording.audioPath)
        if (!audio.isFile) return fail(recordingId, "The audio file is missing.")

        val language = (recording.language ?: modelRegistry.defaultLanguage()).toSpeechLanguage()

        return try {
            val transcript = transcribe(recordingId, audio, whisperModel, language)
            if (transcript.text.isBlank()) return fail(recordingId, "No speech was detected.")

            val notes = summarize(recordingId, transcript, llmModel)
            persist(recordingId, notes)
            Result.success()
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                noteRepository.updateStatus(recordingId, ProcessingStatus.QUEUED, null)
            }
            throw e
        } catch (e: Exception) {
            fail(recordingId, e.message ?: "Processing failed.")
        }
    }

    private suspend fun transcribe(
        recordingId: Long,
        audio: File,
        model: File,
        language: SpeechLanguage
    ): TranscriptionResult {
        noteRepository.updateStatus(recordingId, ProcessingStatus.TRANSCRIBING, null)
        val whisper = WhisperEngine()
        try {
            whisper.load(model)
            val result = whisper.transcribe(audio, language)
            noteRepository.saveTranscript(recordingId, result.text, result.detectedLanguage)
            return result
        } finally {
            withContext(NonCancellable) { whisper.release() }
        }
    }

    private suspend fun summarize(
        recordingId: Long,
        transcript: TranscriptionResult,
        model: File
    ): ParsedNotes {
        noteRepository.updateStatus(recordingId, ProcessingStatus.SUMMARIZING, null)
        val llama = LlamaEngine()
        try {
            llama.load(model, LlamaEngine.DEFAULT_CONTEXT_TOKENS)
            val language = transcript.detectedLanguage
            val reduced = reduceTranscript(llama, transcript.text, language)
            val raw = llama.complete(
                systemPrompt = PromptTemplates.notesSystem(language),
                userPrompt = PromptTemplates.notesUser(reduced, language),
                maxNewTokens = LlamaEngine.DEFAULT_MAX_NEW_TOKENS
            )
            return JsonOutputParser.parse(raw)
        } finally {
            withContext(NonCancellable) { llama.release() }
        }
    }

    private suspend fun reduceTranscript(llama: LlamaEngine, transcript: String, language: String): String {
        var text = transcript
        var pass = 0
        while (text.length > INPUT_CHAR_BUDGET && pass < MAX_REDUCE_PASSES) {
            val parts = PromptTemplates.splitForContext(text, INPUT_CHAR_BUDGET)
            text = parts.map { part ->
                llama.complete(
                    systemPrompt = PromptTemplates.partialSystem(language),
                    userPrompt = PromptTemplates.partialUser(part),
                    maxNewTokens = PARTIAL_MAX_TOKENS
                ).trim()
            }.filter { it.isNotEmpty() }.joinToString("\n\n")
            pass++
        }
        return text.take(INPUT_CHAR_BUDGET)
    }

    private suspend fun persist(recordingId: Long, parsed: ParsedNotes) {
        val notes = parsed.notes
        val summary = notes.summary.ifBlank { notes.keyPoints.joinToString("\n") }

        if (summary.isBlank() && notes.keyPoints.isEmpty() && notes.actionItems.isEmpty()) {
            throw EngineException("The model returned no usable notes.")
        }

        notes.title?.let { noteRepository.updateTitle(recordingId, it) }
        noteRepository.saveSummary(recordingId, summary, notes.keyPoints)
        taskActions.replaceAiTasks(recordingId, notes.actionItems)
        noteRepository.updateStatus(recordingId, ProcessingStatus.COMPLETED, null)
    }

    private suspend fun fail(recordingId: Long, message: String): Result {
        withContext(NonCancellable) {
            noteRepository.updateStatus(recordingId, ProcessingStatus.FAILED, message)
        }
        return Result.failure()
    }

    private fun String.toSpeechLanguage(): SpeechLanguage = when (lowercase()) {
        "ar" -> SpeechLanguage.ARABIC
        "en" -> SpeechLanguage.ENGLISH
        else -> SpeechLanguage.AUTO
    }

    companion object {
        const val KEY_RECORDING_ID = "recording_id"
        const val WORK_TAG = "scribe-processing"
        private val pipelineMutex = Mutex()
        private const val INPUT_CHAR_BUDGET = 4_000
        private const val PARTIAL_MAX_TOKENS = 384
        private const val MAX_REDUCE_PASSES = 4
    }
}
