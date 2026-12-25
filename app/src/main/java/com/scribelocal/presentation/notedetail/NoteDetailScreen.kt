@file:OptIn(ExperimentalMaterial3Api::class)

package com.scribelocal.presentation.notedetail

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scribelocal.R
import com.scribelocal.domain.model.Summary
import com.scribelocal.domain.model.Task
import com.scribelocal.domain.model.Transcript
import com.scribelocal.presentation.common.StatusBadge
import com.scribelocal.presentation.common.formatDateTime
import com.scribelocal.presentation.common.formatDuration
import java.util.Calendar

@Composable
fun NoteDetailScreen(
    onBack: () -> Unit,
    vm: NoteDetailViewModel = hiltViewModel()
) {
    val recording by vm.recording.collectAsStateWithLifecycle()
    val transcript by vm.transcript.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()
    val positionMs by vm.positionMs.collectAsStateWithLifecycle()
    val showTranslated by vm.showTranslated.collectAsStateWithLifecycle()
    val translating by vm.translating.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = recording?.title ?: stringResource(R.string.app_name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.recording_back_cd))
                    }
                },
                actions = {
                    recording?.let { StatusBadge(it.status, Modifier.padding(end = 12.dp)) }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val durationMs = recording?.durationMs ?: 0L
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(onClick = vm::togglePlayback) {
                        Icon(
                            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Slider(
                            value = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f,
                            onValueChange = { vm.seekTo((it * durationMs).toLong()) }
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatDuration(positionMs), style = MaterialTheme.typography.labelSmall)
                            Text(formatDuration(durationMs), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(stringResource(R.string.tab_transcript)) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(stringResource(R.string.tab_summary)) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(stringResource(R.string.tab_tasks)) })
            }

            when (selectedTab) {
                0 -> TranscriptTab(transcript, showTranslated, translating, vm::toggleTranslate)
                1 -> SummaryTab(summary, recording?.errorMessage, vm::retryProcessing)
                2 -> TasksTab(tasks, vm::addTask, vm::setTaskDone, vm::setTaskReminder, vm::deleteTask)
            }
        }
    }
}

@Composable
private fun TranscriptTab(
    transcript: Transcript?,
    showTranslated: Boolean,
    translating: Boolean,
    onToggleTranslate: () -> Unit
) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (transcript == null) {
            Text(stringResource(R.string.empty_transcript), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        val displayText = if (showTranslated && !transcript.translatedText.isNullOrBlank()) {
            transcript.translatedText
        } else {
            transcript.text
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onToggleTranslate, enabled = !translating) {
                if (translating) {
                    CircularProgressIndicator(Modifier.height(16.dp).width(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Translate, contentDescription = null)
                }
                Spacer(Modifier.width(6.dp))
                Text(stringResource(if (showTranslated) R.string.action_show_original else R.string.action_translate))
            }
            IconButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("transcript", displayText))
            }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.action_copy))
            }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, displayText)
                }
                context.startActivity(Intent.createChooser(send, null))
            }) {
                Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
            }
        }
        Text(displayText, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SummaryTab(
    summary: Summary?,
    errorMessage: String?,
    onRegenerate: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(onClick = onRegenerate) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_regenerate))
        }
        if (!errorMessage.isNullOrBlank()) {
            Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        if (summary == null) {
            Text(stringResource(R.string.empty_summary), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Text(summary.summary, style = MaterialTheme.typography.bodyLarge)
        if (summary.keyPoints.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            summary.keyPoints.forEach { point ->
                Text("• $point", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun TasksTab(
    tasks: List<Task>,
    onAdd: (String) -> Unit,
    onToggleDone: (Long, Boolean) -> Unit,
    onSetReminder: (Long, Long?) -> Unit,
    onDelete: (Long) -> Unit
) {
    val context = LocalContext.current
    var newTask by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newTask,
                onValueChange = { newTask = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.task_hint)) },
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                onAdd(newTask)
                newTask = ""
            }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_add_task))
            }
        }

        if (tasks.isEmpty()) {
            Text(stringResource(R.string.empty_tasks), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tasks, key = { it.id }) { task ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = task.isDone,
                                onCheckedChange = { onToggleDone(task.id, it) }
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = task.text,
                                    textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None
                                )
                                task.reminderAt?.let {
                                    Text(
                                        text = formatDateTime(it),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(onClick = { pickDateTime(context) { ts -> onSetReminder(task.id, ts) } }) {
                                Icon(Icons.Filled.Alarm, contentDescription = null)
                            }
                            IconButton(onClick = { onDelete(task.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun pickDateTime(context: Context, onPicked: (Long) -> Unit) {
    val cal = Calendar.getInstance()
    DatePickerDialog(context, { _, y, m, d ->
        TimePickerDialog(context, { _, h, min ->
            cal.set(y, m, d, h, min, 0)
            onPicked(cal.timeInMillis)
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show()
    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
}
