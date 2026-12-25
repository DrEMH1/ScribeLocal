package com.scribelocal.presentation.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scribelocal.data.model.ModelCatalog
import com.scribelocal.data.model.ModelDownloadManager
import com.scribelocal.data.model.ModelImporter
import com.scribelocal.data.model.ModelStorage
import com.scribelocal.data.translation.LanguagePack
import com.scribelocal.data.translation.MlKitTranslationService
import com.scribelocal.domain.model.DownloadState
import com.scribelocal.domain.model.ModelKind
import com.scribelocal.domain.model.ModelSpec
import com.scribelocal.domain.repository.ModelRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelRegistry: ModelRegistry,
    private val downloadManager: ModelDownloadManager,
    private val importer: ModelImporter,
    private val translation: MlKitTranslationService
) : ViewModel() {

    private val _whisperFiles = MutableStateFlow<List<File>>(emptyList())
    val whisperFiles: StateFlow<List<File>> = _whisperFiles.asStateFlow()

    private val _llmFiles = MutableStateFlow<List<File>>(emptyList())
    val llmFiles: StateFlow<List<File>> = _llmFiles.asStateFlow()

    private val _activeWhisper = MutableStateFlow<String?>(null)
    val activeWhisper: StateFlow<String?> = _activeWhisper.asStateFlow()

    private val _activeLlm = MutableStateFlow<String?>(null)
    val activeLlm: StateFlow<String?> = _activeLlm.asStateFlow()

    private val _defaultLanguage = MutableStateFlow(modelRegistry.defaultLanguage())
    val defaultLanguage: StateFlow<String> = _defaultLanguage.asStateFlow()

    private val _downloadStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, DownloadState>> = _downloadStates.asStateFlow()

    private val _packs = MutableStateFlow<List<LanguagePack>>(emptyList())
    val packs: StateFlow<List<LanguagePack>> = _packs.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var downloadJob: Job? = null
    val catalog: List<ModelSpec> = ModelCatalog.all

    init {
        refreshFiles()
        refreshPacks()
    }

    fun refreshFiles() {
        _whisperFiles.value = ModelStorage.installed(context, ModelKind.WHISPER)
        _llmFiles.value = ModelStorage.installed(context, ModelKind.LLM)
        _activeWhisper.value = modelRegistry.activeWhisperModel()?.absolutePath
        _activeLlm.value = modelRegistry.activeLlmModel()?.absolutePath
    }

    fun refreshPacks() {
        viewModelScope.launch {
            runCatching { translation.packStatus() }
                .onSuccess { _packs.value = it }
                .onFailure { _message.value = it.message }
        }
    }

    fun downloadModel(spec: ModelSpec) {
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            downloadManager.download(spec).collect { state ->
                _downloadStates.value = _downloadStates.value + (spec.id to state)
                if (state is DownloadState.Completed) {
                    if (spec.kind == ModelKind.WHISPER) {
                        modelRegistry.setActiveWhisperModel(state.file)
                    } else {
                        modelRegistry.setActiveLlmModel(state.file)
                    }
                    refreshFiles()
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun importLocal(uri: Uri, kind: ModelKind) {
        viewModelScope.launch {
            importer.import(uri, kind)
                .onSuccess { file ->
                    if (kind == ModelKind.WHISPER) modelRegistry.setActiveWhisperModel(file)
                    else modelRegistry.setActiveLlmModel(file)
                    refreshFiles()
                }
                .onFailure { _message.value = it.message ?: "Import failed" }
        }
    }

    fun setActive(file: File, kind: ModelKind) {
        if (kind == ModelKind.WHISPER) modelRegistry.setActiveWhisperModel(file)
        else modelRegistry.setActiveLlmModel(file)
        refreshFiles()
    }

    fun deleteFile(file: File, kind: ModelKind) {
        if (kind == ModelKind.WHISPER && _activeWhisper.value == file.absolutePath) {
            modelRegistry.setActiveWhisperModel(null)
        }
        if (kind == ModelKind.LLM && _activeLlm.value == file.absolutePath) {
            modelRegistry.setActiveLlmModel(null)
        }
        file.delete()
        refreshFiles()
    }

    fun setDefaultLanguage(code: String) {
        modelRegistry.setDefaultLanguage(code)
        _defaultLanguage.value = code
    }

    fun downloadPack(code: String) {
        viewModelScope.launch {
            runCatching { translation.downloadPack(code, wifiOnly = false) }
                .onSuccess { refreshPacks() }
                .onFailure { _message.value = it.message }
        }
    }

    fun deletePack(code: String) {
        viewModelScope.launch {
            runCatching { translation.deletePack(code) }
                .onSuccess { refreshPacks() }
                .onFailure { _message.value = it.message }
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
