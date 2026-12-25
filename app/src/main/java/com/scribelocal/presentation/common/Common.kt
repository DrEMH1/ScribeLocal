package com.scribelocal.presentation.common

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.scribelocal.R
import com.scribelocal.domain.model.ProcessingStatus
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StatusBadge(status: ProcessingStatus, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (label, container) = when (status) {
        ProcessingStatus.RECORDING -> stringResource(R.string.status_recording) to colors.errorContainer
        ProcessingStatus.QUEUED -> stringResource(R.string.status_queued) to colors.surfaceVariant
        ProcessingStatus.TRANSCRIBING -> stringResource(R.string.status_transcribing) to colors.secondaryContainer
        ProcessingStatus.SUMMARIZING -> stringResource(R.string.status_summarizing) to colors.tertiaryContainer
        ProcessingStatus.COMPLETED -> stringResource(R.string.status_completed) to colors.primaryContainer
        ProcessingStatus.FAILED -> stringResource(R.string.status_failed) to colors.errorContainer
    }
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = container) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

fun formatDateTime(ms: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
        .format(Date(ms))
