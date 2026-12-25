@file:OptIn(ExperimentalMaterial3Api::class)

package com.scribelocal.presentation.recording

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scribelocal.LocalPermissionRequester
import com.scribelocal.R
import com.scribelocal.domain.model.RecordingError
import com.scribelocal.domain.model.RecordingPhase
import com.scribelocal.presentation.common.formatDuration

@Composable
fun RecordingScreen(
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    vm: RecordingViewModel = hiltViewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val requester = LocalPermissionRequester.current
    var denied by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            vm.start()
        } else {
            requester.request(Manifest.permission.RECORD_AUDIO) { result ->
                if (result) vm.start() else denied = true
            }
        }
    }

    LaunchedEffect(state.lastSavedRecordingId) {
        state.lastSavedRecordingId?.let(onSaved)
    }

    val controlsEnabled = state.phase == RecordingPhase.RECORDING || state.phase == RecordingPhase.PAUSED

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.recording_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.recording_back_cd)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (denied) {
                Text(
                    text = stringResource(R.string.error_mic_permission),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
                return@Column
            }

            Text(
                text = formatDuration(state.elapsedMs),
                style = MaterialTheme.typography.displayLarge
            )
            Text(
                text = stringResource(
                    when (state.phase) {
                        RecordingPhase.PAUSED -> R.string.recording_state_paused
                        RecordingPhase.SAVING -> R.string.recording_saving
                        else -> R.string.recording_state_recording
                    }
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(16.dp))
            AmplitudeWaveform(
                amplitudes = state.amplitudes,
                modifier = Modifier.fillMaxWidth().height(140.dp)
            )
            Spacer(Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.phase == RecordingPhase.PAUSED) {
                    FilledTonalIconButton(onClick = vm::resume, enabled = controlsEnabled) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.recording_resume))
                    }
                } else {
                    FilledTonalIconButton(onClick = vm::pause, enabled = controlsEnabled) {
                        Icon(Icons.Filled.Pause, contentDescription = stringResource(R.string.recording_pause))
                    }
                }
                Button(onClick = vm::stop, enabled = controlsEnabled) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.recording_stop_save))
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.recording_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            state.error?.let { error ->
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(error.labelRes()),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun AmplitudeWaveform(amplitudes: List<Float>, modifier: Modifier = Modifier) {
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier) {
        drawRect(color = trackColor, size = size)
        if (amplitudes.isEmpty()) return@Canvas
        val slots = 80
        val slotWidth = size.width / slots
        val mid = size.height / 2f
        amplitudes.takeLast(slots).forEachIndexed { index, level ->
            val h = level.coerceIn(0.02f, 1f) * size.height
            drawRect(
                color = barColor,
                topLeft = Offset(index * slotWidth + slotWidth * 0.2f, mid - h / 2f),
                size = Size(slotWidth * 0.6f, h)
            )
        }
    }
}

private fun RecordingError.labelRes(): Int = when (this) {
    RecordingError.MIC_PERMISSION -> R.string.error_mic_permission
    RecordingError.MIC_UNAVAILABLE -> R.string.error_mic_unavailable
    RecordingError.FOREGROUND_START_FAILED -> R.string.error_foreground_start_failed
    RecordingError.LOW_STORAGE -> R.string.error_low_storage
    RecordingError.WRITE_FAILED -> R.string.error_write_failed
    RecordingError.AUDIO_READ_FAILED -> R.string.error_audio_read_failed
}
