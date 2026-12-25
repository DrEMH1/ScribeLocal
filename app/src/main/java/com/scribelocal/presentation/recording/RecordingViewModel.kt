package com.scribelocal.presentation.recording

import android.content.Context
import androidx.lifecycle.ViewModel
import com.scribelocal.domain.model.RecordingPhase
import com.scribelocal.domain.model.RecordingSessionState
import com.scribelocal.service.AudioRecordingService
import com.scribelocal.service.RecordingSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class RecordingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionStore: RecordingSessionStore
) : ViewModel() {

    val state: StateFlow<RecordingSessionState> = sessionStore.state

    init {
        sessionStore.update { if (it.phase == RecordingPhase.IDLE) RecordingSessionState() else it }
    }

    fun start() {
        if (sessionStore.state.value.phase == RecordingPhase.IDLE) {
            AudioRecordingService.start(context)
        }
    }

    fun pause() = AudioRecordingService.pause(context)
    fun resume() = AudioRecordingService.resume(context)
    fun stop() = AudioRecordingService.stop(context)
}
