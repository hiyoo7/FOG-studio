package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.FogJob
import com.example.ui.FogTab
import com.example.ui.FogViewModel
import com.example.ui.components.FogAuroraBackground
import com.example.ui.screens.HomeStudioScreen
import com.example.ui.screens.JobsQueueScreen
import com.example.ui.screens.TranscriptEditorScreen
import com.example.ui.theme.FogStudioTheme
import com.example.ui.theme.FogTeal
import com.example.ui.theme.FogTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or AI calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: FogViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            FogStudioTheme(darkTheme = uiState.isDarkTheme) {
                FogAppRoot(
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
private fun FogAppRoot(viewModel: FogViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val palette = FogTheme.palette

    var pendingExportContent by remember { mutableStateOf("") }
    var pendingExportFileName by remember { mutableStateOf("fog_km.srt") }

    // Zero-permission multi-file picker for Video (MP4, MOV, MKV, AVI, WebM) and Audio (MP3, M4A, etc.)
    val pickMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.enqueueUris(uris)
        }
    }

    // Zero-permission Save/Download SRT launcher via Storage Access Framework
    val saveSrtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { targetUri ->
        if (targetUri != null && pendingExportContent.isNotBlank()) {
            viewModel.writeSrtToUri(targetUri, pendingExportContent, pendingExportFileName)
        }
    }

    val openPicker: () -> Unit = {
        pickMediaLauncher.launch(
            arrayOf(
                "video/*",
                "audio/*",
                "application/octet-stream"
            )
        )
    }

    val triggerDownload: (FogJob) -> Unit = { job ->
        val content = viewModel.buildExportContent(job, uiState.bilingualExport)
        val fileName = if (uiState.bilingualExport) {
            "${job.baseNameWithoutExt}_km_bilingual.srt"
        } else {
            job.outputFileName
        }
        if (content.isBlank()) {
            viewModel.showMessage("No subtitle text available to export yet.")
        } else {
            pendingExportContent = content
            pendingExportFileName = fileName
            saveSrtLauncher.launch(fileName)
        }
    }

    val triggerShare: (FogJob) -> Unit = { job ->
        val uri = viewModel.prepareShareUri(job, uiState.bilingualExport)
        if (uri != null) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/x-subrip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TITLE, job.outputFileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Khmer SRT"))
        }
    }

    val triggerCopy: (String) -> Unit = { content ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Khmer SRT", content))
        viewModel.showMessage("Copied Khmer SRT to clipboard")
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    FogAuroraBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    FogTopAppBar(
                        isDarkTheme = uiState.isDarkTheme,
                        activeJobsCount = uiState.activeJobsCount,
                        onToggleTheme = viewModel::toggleTheme
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = palette.glassStrong,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            FogTab.entries.forEach { tab ->
                                val selected = uiState.selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                    icon = {
                                        TabIcon(
                                            tab = tab,
                                            selected = selected,
                                            activeJobsCount = uiState.activeJobsCount
                                        )
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = palette.glassStrong.copy(alpha = 0.72f),
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            FogTab.entries.forEach { tab ->
                                val selected = uiState.selectedTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                                    icon = {
                                        TabIcon(
                                            tab = tab,
                                            selected = selected,
                                            activeJobsCount = uiState.activeJobsCount
                                        )
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Crossfade(
                            targetState = uiState.selectedTab,
                            label = "fog_tab_transition"
                        ) { tab ->
                            when (tab) {
                                FogTab.STUDIO -> HomeStudioScreen(
                                    jobs = uiState.jobs,
                                    onPickFiles = openPicker,
                                    onOpenQueue = { viewModel.selectTab(FogTab.QUEUE) },
                                    onOpenEditor = viewModel::openJobInEditor,
                                    onDownloadJobSrt = triggerDownload
                                )

                                FogTab.QUEUE -> JobsQueueScreen(
                                    jobs = uiState.jobs,
                                    onBack = { viewModel.selectTab(FogTab.STUDIO) },
                                    onPickFiles = openPicker,
                                    onOpenEditor = viewModel::openJobInEditor,
                                    onDownloadSrt = triggerDownload,
                                    onRetryJob = viewModel::retryJob,
                                    onDeleteJob = viewModel::deleteJob,
                                    onClearFinished = viewModel::clearFinishedJobs
                                )

                                FogTab.EDITOR -> {
                                    val selected = uiState.selectedJob
                                    val preview = selected?.let {
                                        viewModel.buildExportContent(it, uiState.bilingualExport)
                                    }.orEmpty()
                                    TranscriptEditorScreen(
                                        allJobs = uiState.jobs,
                                        selectedJob = selected,
                                        bilingualExport = uiState.bilingualExport,
                                        previewSrtContent = preview,
                                        onBack = { viewModel.selectTab(FogTab.STUDIO) },
                                        onSelectJob = viewModel::openJobInEditor,
                                        onToggleBilingual = viewModel::toggleBilingualExport,
                                        onUpdateCue = viewModel::updateCue,
                                        onAddCue = viewModel::addCue,
                                        onDeleteCue = viewModel::deleteCue,
                                        onRetranslateJob = viewModel::retranslateJob,
                                        onDownloadSrt = triggerDownload,
                                        onShareSrt = triggerShare,
                                        onCopySrt = triggerCopy
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FogTopAppBar(
    isDarkTheme: Boolean,
    activeJobsCount: Int,
    onToggleTheme: () -> Unit
) {
    val palette = FogTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(palette.spectrumBrush),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "FOG Logo",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "FOG",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    ),
                    color = palette.textPrimary
                )
                Text(
                    text = if (activeJobsCount > 0) "$activeJobsCount running in background" else "Part 1 • Khmer SRT Studio",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (activeJobsCount > 0) FogTeal else palette.textMuted
                )
            }
        }

        IconButton(
            onClick = onToggleTheme,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.glassFill)
                .testTag("theme_toggle_button")
        ) {
            Icon(
                imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = stringResource(R.string.toggle_theme),
                tint = palette.textPrimary
            )
        }
    }
}

@Composable
private fun TabIcon(
    tab: FogTab,
    selected: Boolean,
    activeJobsCount: Int
) {
    val icon = when (tab) {
        FogTab.STUDIO -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
        FogTab.QUEUE -> if (selected) Icons.Rounded.ListAlt else Icons.Outlined.ListAlt
        FogTab.EDITOR -> if (selected) Icons.Rounded.Subtitles else Icons.Outlined.Subtitles
    }
    if (tab == FogTab.QUEUE && activeJobsCount > 0) {
        BadgedBox(badge = { Badge { Text("$activeJobsCount") } }) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
