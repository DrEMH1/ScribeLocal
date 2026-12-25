@file:OptIn(ExperimentalMaterial3Api::class)

package com.scribelocal.presentation.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scribelocal.R
import com.scribelocal.domain.model.DownloadState
import com.scribelocal.domain.model.ModelKind
import com.scribelocal.domain.model.ModelSpec
import java.io.File

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = hiltViewModel()
) {
    val whisperFiles by vm.whisperFiles.collectAsStateWithLifecycle()
    val llmFiles by vm.llmFiles.collectAsStateWithLifecycle()
    val activeWhisper by vm.activeWhisper.collectAsStateWithLifecycle()
    val activeLlm by vm.activeLlm.collectAsStateWithLifecycle()
    val defaultLang by vm.defaultLanguage.collectAsStateWithLifecycle()
    val downloadStates by vm.downloadStates.collectAsStateWithLifecycle()
    val packs by vm.packs.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    val importWhisper = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importLocal(it, ModelKind.WHISPER) }
    }
    val importLlm = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importLocal(it, ModelKind.LLM) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.recording_back_cd))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(stringResource(R.string.settings_default_language), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to R.string.lang_auto, "ar" to R.string.lang_ar, "en" to R.string.lang_en).forEach { (code, label) ->
                    FilterChip(
                        selected = defaultLang == code,
                        onClick = { vm.setDefaultLanguage(code) },
                        label = { Text(stringResource(label)) }
                    )
                }
            }

            ModelSection(
                title = stringResource(R.string.settings_whisper_models),
                catalog = vm.catalog.filter { it.kind == ModelKind.WHISPER },
                installed = whisperFiles,
                activePath = activeWhisper,
                downloadStates = downloadStates,
                onDownload = vm::downloadModel,
                onCancel = vm::cancelDownload,
                onImport = { importWhisper.launch(arrayOf("*/*")) },
                onUse = { vm.setActive(it, ModelKind.WHISPER) },
                onDelete = { vm.deleteFile(it, ModelKind.WHISPER) }
            )

            ModelSection(
                title = stringResource(R.string.settings_llm_models),
                catalog = vm.catalog.filter { it.kind == ModelKind.LLM },
                installed = llmFiles,
                activePath = activeLlm,
                downloadStates = downloadStates,
                onDownload = vm::downloadModel,
                onCancel = vm::cancelDownload,
                onImport = { importLlm.launch(arrayOf("*/*")) },
                onUse = { vm.setActive(it, ModelKind.LLM) },
                onDelete = { vm.deleteFile(it, ModelKind.LLM) }
            )

            Text(stringResource(R.string.settings_translation_packs), style = MaterialTheme.typography.titleMedium)
            packs.forEach { pack ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(12.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(if (pack.code == "ar") R.string.lang_ar else R.string.lang_en))
                        if (pack.installed) {
                            TextButton(onClick = { vm.deletePack(pack.code) }) {
                                Text(stringResource(R.string.btn_delete))
                            }
                        } else {
                            Button(onClick = { vm.downloadPack(pack.code) }) {
                                Text(stringResource(R.string.btn_download))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelSection(
    title: String,
    catalog: List<ModelSpec>,
    installed: List<File>,
    activePath: String?,
    downloadStates: Map<String, DownloadState>,
    onDownload: (ModelSpec) -> Unit,
    onCancel: () -> Unit,
    onImport: () -> Unit,
    onUse: (File) -> Unit,
    onDelete: (File) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onImport) {
                Text(stringResource(R.string.btn_import_local))
            }
        }

        catalog.forEach { spec ->
            val state = downloadStates[spec.id]
            val existing = installed.firstOrNull { it.name == spec.fileName }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(spec.displayName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        when {
                            state is DownloadState.Downloading || state is DownloadState.Verifying -> {
                                TextButton(onClick = onCancel) { Text(stringResource(R.string.btn_cancel)) }
                            }
                            existing != null -> {
                                val isActive = existing.absolutePath == activePath
                                Row {
                                    TextButton(onClick = { onUse(existing) }, enabled = !isActive) {
                                        Text(stringResource(if (isActive) R.string.btn_active else R.string.btn_use))
                                    }
                                    TextButton(onClick = { onDelete(existing) }) {
                                        Text(stringResource(R.string.btn_delete))
                                    }
                                }
                            }
                            else -> {
                                Button(onClick = { onDownload(spec) }) {
                                    Text(stringResource(R.string.btn_download))
                                }
                            }
                        }
                    }
                    if (state is DownloadState.Downloading) {
                        val frac = state.fraction
                        if (frac != null) LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (state is DownloadState.Failed) {
                        Text(state.detail ?: state.error.name, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
