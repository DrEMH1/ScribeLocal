package com.scribelocal.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scribelocal.domain.model.Recording
import com.scribelocal.domain.repository.NoteRepository
import com.scribelocal.domain.usecase.TaskActions
import com.scribelocal.worker.ProcessingScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val noteRepository: NoteRepository,
    private val taskActions: TaskActions,
    private val processingScheduler: ProcessingScheduler
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val recordings: StateFlow<List<Recording>> = _query
        .debounce(200)
        .distinctUntilChanged()
        .flatMapLatest { noteRepository.observeRecordings(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun delete(recordingId: Long) {
        viewModelScope.launch {
            processingScheduler.cancel(recordingId)
            taskActions.deleteRecording(recordingId)
        }
    }
}
