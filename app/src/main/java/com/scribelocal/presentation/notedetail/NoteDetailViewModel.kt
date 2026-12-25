package com.scribelocal.presentation.notedetail

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.scribelocal.data.translation.MlKitTranslationService
import com.scribelocal.domain.model.Recording
import com.scribelocal.domain.model.Summary
import com.scribelocal.domain.model.Task
import com.scribelocal.domain.model.Transcript
import com.scribelocal.domain.repository.NoteRepository
import com.scribelocal.domain.repository.TaskRepository
import com.scribelocal.domain.usecase.TaskActions
import com.scribelocal.presentation.navigation.Routes
import com.scribelocal.worker.ProcessingScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class NoteDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext context: Context,
    private val noteRepository: NoteRepository,
    taskRepository: TaskRepository,
    private val taskActions: TaskActions,
    private val translation: MlKitTranslationService,
    private val processingScheduler: ProcessingScheduler
) : ViewModel() {

    val recordingId: Long = checkNotNull(savedStateHandle.get<Long>(Routes.ARG_ID))

    val recording: StateFlow<Recording?> = noteRepository.observeRecording(recordingId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val transcript: StateFlow<Transcript?> = noteRepository.observeTranscript(recordingId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val summary: StateFlow<Summary?> = noteRepository.observeSummary(recordingId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tasks: StateFlow<List<Task>> = taskRepository.observeTasks(recordingId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _showTranslated = MutableStateFlow(false)
    val showTranslated: StateFlow<Boolean> = _showTranslated.asStateFlow()

    private val _translating = MutableStateFlow(false)
    val translating: StateFlow<Boolean> = _translating.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val player = ExoPlayer.Builder(context).build().apply {
        addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                _isPlaying.value = playing
            }
        })
    }

    init {
        viewModelScope.launch {
            recording.filterNotNull()
                .map { it.audioPath }
                .distinctUntilChanged()
                .collect { path ->
                    val file = File(path)
                    if (file.isFile) {
                        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                        player.prepare()
                    }
                }
        }
        viewModelScope.launch {
            while (isActive) {
                _positionMs.value = player.currentPosition.coerceAtLeast(0L)
                delay(250)
            }
        }
    }

    fun togglePlayback() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(ms: Long) {
        player.seekTo(ms)
        _positionMs.value = ms
    }

    fun toggleTranslate() {
        val current = transcript.value ?: return
        if (_showTranslated.value) {
            _showTranslated.value = false
            return
        }
        if (!current.translatedText.isNullOrBlank()) {
            _showTranslated.value = true
            return
        }
        viewModelScope.launch {
            _translating.value = true
            translation.translateAndSave(recordingId)
                .onSuccess { _showTranslated.value = true }
                .onFailure { _message.value = it.message ?: "Translation failed" }
            _translating.value = false
        }
    }

    fun retryProcessing() {
        viewModelScope.launch {
            processingScheduler.retry(recordingId)
        }
    }

    fun addTask(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            taskActions.addTask(recordingId, trimmed)
        }
    }

    fun setTaskDone(taskId: Long, done: Boolean) {
        viewModelScope.launch {
            taskActions.setDone(taskId, done)
        }
    }

    fun setTaskReminder(taskId: Long, atMillis: Long?) {
        viewModelScope.launch {
            taskActions.setReminder(taskId, atMillis)
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            taskActions.deleteTask(taskId)
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    override fun onCleared() {
        player.release()
        super.onCleared()
    }
}
