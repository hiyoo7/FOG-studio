package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FogJob
import com.example.data.JobStage
import com.example.data.MediaKind
import com.example.data.SrtFormatter
import com.example.ui.components.FogPipelineStepper
import com.example.ui.components.FormatPill
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientActionButton
import com.example.ui.theme.FogBlue
import com.example.ui.theme.FogCoral
import com.example.ui.theme.FogPurple
import com.example.ui.theme.FogTeal
import com.example.ui.theme.FogTheme

private enum class QueueFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    READY("Ready"),
    FAILED("Failed")
}

@Composable
fun JobsQueueScreen(
    jobs: List<FogJob>,
    onBack: () -> Unit,
    onPickFiles: () -> Unit,
    onOpenEditor: (String) -> Unit,
    onDownloadSrt: (FogJob) -> Unit,
    onRetryJob: (String) -> Unit,
    onDeleteJob: (FogJob) -> Unit,
    onClearFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val palette = FogTheme.palette
    var filter by remember { mutableStateOf(QueueFilter.ALL) }

    val filteredJobs = remember(jobs, filter) {
        when (filter) {
            QueueFilter.ALL -> jobs
            QueueFilter.ACTIVE -> jobs.filter { it.isActive }
            QueueFilter.READY -> jobs.filter { it.stage == JobStage.READY }
            QueueFilter.FAILED -> jobs.filter { it.stage == JobStage.ERROR }
        }
    }

    val hasFinished = jobs.any { it.stage.isTerminal }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Background Queue",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "${jobs.size} total • Unlimited simultaneous uploads",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                    if (hasFinished) {
                        TextButton(
                            onClick = onClearFinished,
                            modifier = Modifier.testTag("clear_finished_jobs_button")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }
            }

            // Filter chips + Add button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(QueueFilter.entries) { item ->
                            val count = when (item) {
                                QueueFilter.ALL -> jobs.size
                                QueueFilter.ACTIVE -> jobs.count { it.isActive }
                                QueueFilter.READY -> jobs.count { it.stage == JobStage.READY }
                                QueueFilter.FAILED -> jobs.count { it.stage == JobStage.ERROR }
                            }
                            FilterChip(
                                selected = filter == item,
                                onClick = { filter = item },
                                label = { Text("${item.label} ($count)", maxLines = 1) },
                                modifier = Modifier.testTag("queue_filter_${item.name.lowercase()}")
                            )
                        }
                    }
                    IconButton(
                        onClick = onPickFiles,
                        modifier = Modifier.testTag("queue_add_files_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddCircleOutline,
                            contentDescription = "Add more files",
                            tint = FogTeal,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            if (filteredJobs.isEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp),
                        contentPadding = PaddingValues(28.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(FogPurple.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = FogPurple,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.empty_queue_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.textPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.empty_queue_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            GradientActionButton(
                                text = stringResource(R.string.upload_button_label),
                                icon = Icons.Rounded.AddCircleOutline,
                                onClick = onPickFiles
                            )
                        }
                    }
                }
            } else {
                items(filteredJobs, key = { it.id }) { job ->
                    QueueJobDetailCard(
                        job = job,
                        onOpenEditor = { onOpenEditor(job.id) },
                        onDownloadSrt = { onDownloadSrt(job) },
                        onRetry = { onRetryJob(job.id) },
                        onDelete = { onDeleteJob(job) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueJobDetailCard(
    job: FogJob,
    onOpenEditor: () -> Unit,
    onDownloadSrt: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = FogTheme.palette
    val accent = when (job.stage) {
        JobStage.READY -> FogTeal
        JobStage.ERROR -> FogCoral
        JobStage.UPLOADING -> FogPurple
        else -> FogBlue
    }

    GlassCard(
        strong = job.isActive,
        borderBrush = Brush.linearGradient(
            listOf(accent.copy(alpha = 0.55f), palette.glassBorder)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (job.mediaKind == MediaKind.VIDEO) Icons.Rounded.VideoFile else Icons.Rounded.AudioFile,
                    contentDescription = job.mediaKind.displayLabel,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.fileName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(SrtFormatter.formatFileSize(job.fileSizeBytes))
                        if (job.durationMs > 0L) append(" • ${SrtFormatter.formatDuration(job.durationMs)}")
                        if (job.chunkCount > 1) append(" • ${job.chunksCompleted}/${job.chunkCount} chunks")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FormatPill(label = job.stage.label, accent = accent)
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_job_${job.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.delete_job),
                    tint = palette.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        FogPipelineStepper(
            currentStage = job.stage,
            stageProgress = job.stageProgress
        )

        if (job.isActive) {
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { job.stageProgress.coerceIn(0.03f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = accent,
                trackColor = palette.textMuted.copy(alpha = 0.2f)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = job.statusDetail,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }

        if (job.stage == JobStage.ERROR && !job.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = job.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            GradientActionButton(
                text = stringResource(R.string.retry_job),
                icon = Icons.Rounded.Refresh,
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("retry_job_${job.id}"),
                brush = Brush.horizontalGradient(listOf(FogCoral, FogPurple))
            )
        }

        if (job.stage == JobStage.READY) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "${job.cues.size} timed cues • ${job.detectedLanguage} → Natural Khmer",
                style = MaterialTheme.typography.bodySmall,
                color = FogTeal
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenEditor,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_editor_${job.id}"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.open_editor), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                GradientActionButton(
                    text = "Download",
                    icon = Icons.Rounded.Download,
                    onClick = onDownloadSrt,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("download_srt_${job.id}"),
                    brush = Brush.horizontalGradient(listOf(FogTeal, FogBlue))
                )
            }
        }
    }
}
