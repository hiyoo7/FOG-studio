package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.SrtFormatter
import com.example.data.SubtitleCue
import com.example.ui.components.FormatPill
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientActionButton
import com.example.ui.theme.FogBlue
import com.example.ui.theme.FogCoral
import com.example.ui.theme.FogPurple
import com.example.ui.theme.FogTeal
import com.example.ui.theme.FogTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KhmerFontFamily

@Composable
fun TranscriptEditorScreen(
    allJobs: List<FogJob>,
    selectedJob: FogJob?,
    bilingualExport: Boolean,
    previewSrtContent: String,
    onBack: () -> Unit,
    onSelectJob: (String) -> Unit,
    onToggleBilingual: () -> Unit,
    onUpdateCue: (jobId: String, cueId: String, startMs: Long, endMs: Long, original: String, khmer: String) -> Unit,
    onAddCue: (String) -> Unit,
    onDeleteCue: (String, String) -> Unit,
    onRetranslateJob: (String) -> Unit,
    onDownloadSrt: (FogJob) -> Unit,
    onShareSrt: (FogJob) -> Unit,
    onCopySrt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val palette = FogTheme.palette
    val editableJobs = remember(allJobs) { allJobs.filter { it.cues.isNotEmpty() || it.stage == JobStage.READY } }
    var activeSubTab by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (selectedJob == null || (selectedJob.cues.isEmpty() && selectedJob.stage != JobStage.READY)) {
            GlassCard(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 32.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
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
                            .background(FogTeal.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Subtitles,
                            contentDescription = null,
                            tint = FogTeal,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.empty_editor_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.empty_editor_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return@Box
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Switch between finished files if multiple exist
                if (editableJobs.size > 1) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(editableJobs, key = { it.id }) { item ->
                                FilterChip(
                                    selected = item.id == selectedJob.id,
                                    onClick = { onSelectJob(item.id) },
                                    label = {
                                        Text(
                                            text = item.baseNameWithoutExt.take(18),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Transcript Metadata & Actions Header
                item {
                    GlassCard(
                        strong = true,
                        borderBrush = Brush.linearGradient(
                            listOf(FogPurple.copy(alpha = 0.5f), FogTeal.copy(alpha = 0.5f))
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedJob.fileName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${selectedJob.cues.size} cues • ${selectedJob.detectedLanguage} → Khmer • ${selectedJob.outputFileName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FormatPill(
                                label = if (selectedJob.stage == JobStage.READY) "Ready" else selectedJob.stage.label,
                                accent = if (selectedJob.stage == JobStage.READY) FogTeal else FogBlue
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = bilingualExport,
                                    onCheckedChange = { onToggleBilingual() },
                                    modifier = Modifier.testTag("bilingual_export_switch")
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (bilingualExport) "Khmer + Original" else "Khmer Only SRT",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textPrimary
                                )
                            }

                            TextButton(
                                onClick = { onRetranslateJob(selectedJob.id) },
                                enabled = selectedJob.stage == JobStage.READY,
                                modifier = Modifier.testTag("retranslate_button")
                            ) {
                                Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Re-translate")
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        TabRow(
                            selectedTabIndex = activeSubTab,
                            containerColor = palette.canvas.copy(alpha = 0.25f),
                            modifier = Modifier.clip(RoundedCornerShape(14.dp))
                        ) {
                            Tab(
                                selected = activeSubTab == 0,
                                onClick = { activeSubTab = 0 },
                                text = { Text(stringResource(R.string.tab_edit_cues)) },
                                modifier = Modifier.testTag("editor_tab_cues")
                            )
                            Tab(
                                selected = activeSubTab == 1,
                                onClick = { activeSubTab = 1 },
                                text = { Text(stringResource(R.string.tab_raw_srt)) },
                                modifier = Modifier.testTag("editor_tab_srt")
                            )
                        }
                    }
                }

                if (activeSubTab == 0) {
                    items(selectedJob.cues, key = { it.id }) { cue ->
                        EditableCueCard(
                            cue = cue,
                            onUpdate = { startMs, endMs, orig, khmer ->
                                onUpdateCue(selectedJob.id, cue.id, startMs, endMs, orig, khmer)
                            },
                            onDelete = { onDeleteCue(selectedJob.id, cue.id) }
                        )
                    }

                    item {
                        TextButton(
                            onClick = { onAddCue(selectedJob.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_cue_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.add_cue))
                        }
                    }
                } else {
                    item {
                        GlassCard(strong = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (bilingualExport) "${selectedJob.baseNameWithoutExt}_km_bilingual.srt" else selectedJob.outputFileName,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = FogTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onCopySrt(previewSrtContent) },
                                    modifier = Modifier.testTag("copy_raw_srt_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.copy_srt),
                                        tint = palette.textPrimary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            SelectionContainer {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.canvas.copy(alpha = 0.55f))
                                        .horizontalScroll(rememberScrollState())
                                        .padding(14.dp)
                                ) {
                                    Text(
                                        text = previewSrtContent.ifBlank { "No subtitle cues yet." },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                                        ),
                                        color = palette.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Export Action Bar
            Surface(
                color = palette.glassStrong,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GradientActionButton(
                        text = stringResource(R.string.download_srt),
                        icon = Icons.Rounded.Download,
                        onClick = { onDownloadSrt(selectedJob) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_download_srt_button"),
                        brush = Brush.horizontalGradient(listOf(FogPurple, FogBlue, FogTeal))
                    )
                    IconButton(
                        onClick = { onShareSrt(selectedJob) },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(FogTeal.copy(alpha = 0.16f))
                            .testTag("editor_share_srt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.share_srt),
                            tint = FogTeal
                        )
                    }
                    IconButton(
                        onClick = { onCopySrt(previewSrtContent) },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(FogCoral.copy(alpha = 0.16f))
                            .testTag("editor_copy_srt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.copy_srt),
                            tint = FogCoral
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditableCueCard(
    cue: SubtitleCue,
    onUpdate: (startMs: Long, endMs: Long, original: String, khmer: String) -> Unit,
    onDelete: () -> Unit
) {
    val palette = FogTheme.palette
    var originalDraft by remember(cue.id) { mutableStateOf(cue.originalText) }
    var khmerDraft by remember(cue.id) { mutableStateOf(cue.khmerText) }
    var startText by remember(cue.id) { mutableStateOf(SrtFormatter.formatTimestamp(cue.startTimeMs)) }
    var endText by remember(cue.id) { mutableStateOf(SrtFormatter.formatTimestamp(cue.endTimeMs)) }

    // Keep fields synchronized when re-translation completes externally
    LaunchedEffect(cue.khmerText) {
        if (cue.khmerText != khmerDraft) khmerDraft = cue.khmerText
    }
    LaunchedEffect(cue.startTimeMs, cue.endTimeMs) {
        startText = SrtFormatter.formatTimestamp(cue.startTimeMs)
        endText = SrtFormatter.formatTimestamp(cue.endTimeMs)
    }

    GlassCard(
        contentPadding = PaddingValues(14.dp),
        borderBrush = Brush.linearGradient(
            listOf(FogBlue.copy(alpha = 0.35f), FogTeal.copy(alpha = 0.35f))
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FormatPill(label = "#${cue.index}", accent = FogPurple)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${SrtFormatter.formatDuration(cue.endTimeMs - cue.startTimeMs)} duration",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = palette.textMuted,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_cue_${cue.index}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete cue ${cue.index}",
                    tint = palette.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Start & End editable timestamps
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = startText,
                onValueChange = { raw ->
                    startText = raw
                    val parsed = SrtFormatter.parseTimestamp(raw)
                    if (parsed != null) {
                        onUpdate(parsed, maxOf(cue.endTimeMs, parsed + 250L), originalDraft, khmerDraft)
                    }
                },
                label = { Text("Start") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = endText,
                onValueChange = { raw ->
                    endText = raw
                    val parsed = SrtFormatter.parseTimestamp(raw)
                    if (parsed != null) {
                        onUpdate(cue.startTimeMs, maxOf(parsed, cue.startTimeMs + 250L), originalDraft, khmerDraft)
                    }
                },
                label = { Text("End") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = originalDraft,
            onValueChange = { newText ->
                originalDraft = newText
                onUpdate(cue.startTimeMs, cue.endTimeMs, newText, khmerDraft)
            },
            label = { Text("Original Transcript") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cue_original_${cue.index}"),
            textStyle = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = khmerDraft,
            onValueChange = { newText ->
                khmerDraft = newText
                onUpdate(cue.startTimeMs, cue.endTimeMs, originalDraft, newText)
            },
            label = { Text("Khmer Translation (ភាសាខ្មែរ)") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cue_khmer_${cue.index}"),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = KhmerFontFamily,
                fontWeight = FontWeight.Medium
            )
        )
    }
}
