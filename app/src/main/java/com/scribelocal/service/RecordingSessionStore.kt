package com.scribelocal.service

import com.scribelocal.domain.model.RecordingSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecordingSessionStore @Inject constructor() {
    private val _state = MutableStateFlow(RecordingSessionState())
    val state: StateFlow<RecordingSessionState> = _state.asStateFlow()

    fun update(transform: (RecordingSessionState) -> RecordingSessionState) {
        _state.update(transform)
    }
}
