package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.UploadDropZone
import com.example.ui.theme.FogBlue
import com.example.ui.theme.FogCoral
import com.example.ui.theme.FogPurple
import com.example.ui.theme.FogTeal
import com.example.ui.theme.FogTheme
import com.example.ui.theme.KhmerFontFamily

@Composable
fun HomeStudioScreen(
    jobs: List<FogJob>,
    onPickFiles: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEditor: (String) -> Unit,
    onDownloadJobSrt: (FogJob) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = FogTheme.palette
    val activeJobs = jobs.filter { it.isActive }
    val readyJobs = jobs.filter { it.stage == JobStage.READY }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Banner with generated abstract waveform glass art
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFF120F28))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_fog_hero_1797954015146),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(216.dp)
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x450B0A1A),
                                        Color(0xCC0B0A1A)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp)
                            .align(Alignment.BottomStart)
                    ) {
                        FormatPill(
                            label = stringResource(R.string.brand_part_badge),
                            accent = Color(0xFF5EEAD4)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.hero_tagline),
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "វីដេអូ និងសំឡេង → អក្សររត់ខ្មែរ SRT ត្រឹមត្រូវតាមពេលវេលា",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = KhmerFontFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            color = Color(0xFFE0E7FF)
                        )
                    }
                }
            }

            // Live stats row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioMetricTile(
                        label = "Active",
                        value = "${activeJobs.size}",
                        accent = FogBlue,
                        modifier = Modifier.weight(1f)
                    )
                    StudioMetricTile(
                        label = "Ready",
                        value = "${readyJobs.size}",
                        accent = FogTeal,
                        modifier = Modifier.weight(1f)
                    )
                    StudioMetricTile(
                        label = "Uploads",
                        value = "∞",
                        accent = FogCoral,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Upload Drop Zone
            item {
                UploadDropZone(onPickFiles = onPickFiles)
            }

            // Live Active Jobs section
            item {
                AnimatedVisibility(visible = activeJobs.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.pipeline_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary
                        )
                        TextButton(onClick = onOpenQueue) {
                            Text("View All (${jobs.size})")
                        }
                    }
                }
            }

            items(activeJobs.take(3), key = { "active_${it.id}" }) { job ->
                ActiveJobPreviewCard(job = job, onClick = onOpenQueue)
            }

            // Ready Exports section
            if (readyJobs.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ready Khmer SRT Files",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary
                        )
                        TextButton(onClick = onOpenQueue) {
                            Text("Manage")
                        }
                    }
                }

                items(readyJobs.take(3), key = { "ready_${it.id}" }) { job ->
                    ReadyJobCompactCard(
                        job = job,
                        onOpenEditor = { onOpenEditor(job.id) },
                        onDownload = { onDownloadJobSrt(job) }
                    )
                }
            }

            // Workflow guide card
            item {
                GlassCard(
                    contentPadding = PaddingValues(20.dp),
                    borderBrush = palette.surfaceGlowBrush
                ) {
                    Text(
                        text = "How FOG Turns Media Into Khmer SRT",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    WorkflowStepRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Extract & Stage Audio",
                        subtitle = "Chunked staging handles large files; video audio tracks are extracted automatically.",
                        accent = FogPurple
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    WorkflowStepRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Timestamped Transcription",
                        subtitle = "Speech-to-text detects spoken language and aligns accurate millisecond cues.",
                        accent = FogBlue
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    WorkflowStepRow(
                        icon = Icons.Rounded.Translate,
                        title = "Natural Khmer Translation",
                        subtitle = "Second-pass localization produces idiomatic, subtitle-friendly ភាសាខ្មែរ phrasing.",
                        accent = FogTeal
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    WorkflowStepRow(
                        icon = Icons.Rounded.Subtitles,
                        title = "Edit & Download .SRT",
                        subtitle = "Fine-tune cues side-by-side before saving or sharing your final timed SRT.",
                        accent = FogCoral
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val palette = FogTheme.palette
    GlassCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        borderBrush = Brush.linearGradient(
            listOf(accent.copy(alpha = 0.55f), palette.glassBorder)
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = palette.textPrimary
        )
    }
}

@Composable
private fun ActiveJobPreviewCard(
    job: FogJob,
    onClick: () -> Unit
) {
    val palette = FogTheme.palette
    GlassCard(
        onClick = onClick,
        strong = true,
        borderBrush = Brush.linearGradient(
            listOf(FogPurple.copy(alpha = 0.5f), FogBlue.copy(alpha = 0.5f), FogTeal.copy(alpha = 0.4f))
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(FogBlue.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (job.mediaKind == MediaKind.VIDEO) Icons.Rounded.VideoFile else Icons.Rounded.AudioFile,
                    contentDescription = job.mediaKind.displayLabel,
                    tint = FogBlue
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${job.stage.label} • ${job.statusDetail}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FormatPill(
                label = "${(job.stageProgress * 100).toInt()}%",
                accent = FogTeal
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { job.stageProgress.coerceIn(0.03f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
            color = FogTeal,
            trackColor = palette.textMuted.copy(alpha = 0.2f)
        )
        Spacer(modifier = Modifier.height(14.dp))
        FogPipelineStepper(
            currentStage = job.stage,
            stageProgress = job.stageProgress
        )
    }
}

@Composable
private fun ReadyJobCompactCard(
    job: FogJob,
    onOpenEditor: () -> Unit,
    onDownload: () -> Unit
) {
    val palette = FogTheme.palette
    GlassCard(
        borderBrush = Brush.linearGradient(
            listOf(FogTeal.copy(alpha = 0.55f), FogCoral.copy(alpha = 0.45f))
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Ready",
                tint = FogTeal,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${job.cues.size} cues • ${SrtFormatter.formatDuration(job.durationMs)} • ${job.detectedLanguage} → Khmer",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenEditor,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("home_edit_job_${job.id}"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Edit", maxLines = 1)
            }
            GradientActionButton(
                text = "SRT",
                icon = Icons.Rounded.Download,
                onClick = onDownload,
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_download_job_${job.id}"),
                brush = Brush.horizontalGradient(listOf(FogTeal, FogBlue))
            )
        }
    }
}

@Composable
private fun WorkflowStepRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color
) {
    val palette = FogTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }
    }
}
