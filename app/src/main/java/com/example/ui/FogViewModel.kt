package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AudioExtractor
import com.example.data.FogDatabase
import com.example.data.FogJob
import com.example.data.FogRepository
import com.example.data.GeminiSubtitleEngine
import com.example.data.JobStage
import com.example.data.SrtFormatter
import com.example.data.SubtitleCue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val TAG = "FogViewModel"
private const val MAX_CONCURRENT_JOBS = 2

enum class FogTab(val label: String) {
    STUDIO("Studio"),
    QUEUE("Jobs"),
    EDITOR("Editor")
}

data class FogUiState(
    val jobs: List<FogJob> = emptyList(),
    val selectedTab: FogTab = FogTab.STUDIO,
    val selectedJobId: String? = null,
    val isDarkTheme: Boolean = true,
    val bilingualExport: Boolean = false,
    val snackbarMessage: String? = null
) {
    val selectedJob: FogJob?
        get() = jobs.firstOrNull { it.id == selectedJobId }
            ?: jobs.firstOrNull { it.stage == JobStage.READY }
            ?: jobs.firstOrNull()

    val activeJobsCount: Int get() = jobs.count { it.isActive }
    val readyJobsCount: Int get() = jobs.count { it.stage == JobStage.READY }
}

class FogViewModel(application: Application) : AndroidViewModel(application) {

    private val database = FogDatabase.getInstance(application)
    private val repository = FogRepository(application, database.fogJobDao())
    private val audioExtractor = AudioExtractor(application)
    private val subtitleEngine = GeminiSubtitleEngine()

    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrencyGate = Semaphore(MAX_CONCURRENT_JOBS)
    private val runningTasks = mutableMapOf<String, Job>()

    private val _uiState = MutableStateFlow(FogUiState())
    val uiState: StateFlow<FogUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            var initializedRecovery = false
            repository.allJobs.collect { jobList ->
                if (!initializedRecovery) {
                    initializedRecovery = true
                    markStaleActiveJobsRetryable(jobList)
                }
                _uiState.update { state ->
                    val resolvedSelectedId = state.selectedJobId
                        ?.takeIf { id -> jobList.any { it.id == id } }
                        ?: jobList.firstOrNull { it.stage == JobStage.READY }?.id
                        ?: jobList.firstOrNull()?.id
                    state.copy(
                        jobs = jobList,
                        selectedJobId = resolvedSelectedId
                    )
                }
            }
        }
    }

    private suspend fun markStaleActiveJobsRetryable(jobs: List<FogJob>) {
        jobs.filter { it.isActive && !runningTasks.containsKey(it.id) }.forEach { stale ->
            repository.saveJob(
                stale.copy(
                    stage = JobStage.ERROR,
                    statusDetail = "Paused after app restart",
                    errorMessage = "Processing was interrupted when the app closed. Tap Retry to resume from staged files."
                )
            )
        }
    }

    fun selectTab(tab: FogTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun toggleBilingualExport() {
        _uiState.update { it.copy(bilingualExport = !it.bilingualExport) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun openJobInEditor(jobId: String) {
        _uiState.update {
            it.copy(
                selectedJobId = jobId,
                selectedTab = FogTab.EDITOR
            )
        }
    }

    fun enqueueUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        // Unlimited uploads: take persistable read permission when available and enqueue every file.
        val resolver = getApplication<Application>().contentResolver
        uris.forEach { uri ->
            runCatching {
                resolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }

        viewModelScope.launch {
            val createdIds = mutableListOf<String>()
            uris.forEach { uri ->
                val info = withContext(Dispatchers.IO) { audioExtractor.inspectUri(uri) }
                val jobId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val initialJob = FogJob(
                    id = jobId,
                    fileName = info.displayName,
                    sourceUri = uri.toString(),
                    cachedSourcePath = null,
                    extractedAudioPath = null,
                    mimeType = info.mimeType,
                    mediaKind = info.mediaKind,
                    fileSizeBytes = info.sizeBytes,
                    bytesUploaded = 0L,
                    chunkCount = 1,
                    chunksCompleted = 0,
                    durationMs = 0L,
                    detectedLanguage = "Auto",
                    stage = JobStage.UPLOADING,
                    stageProgress = 0.04f,
                    statusDetail = "Queued for background processing",
                    errorMessage = null,
                    cues = emptyList(),
                    srtContent = "",
                    exportedSrtPath = null,
                    createdAtMs = now,
                    updatedAtMs = now
                )
                repository.saveJob(initialJob)
                createdIds.add(jobId)
                launchJobPipeline(jobId)
            }

            val message = if (createdIds.size == 1) {
                "Added 1 file to FOG pipeline"
            } else {
                "Added ${createdIds.size} files to background queue"
            }
            _uiState.update {
                it.copy(
                    selectedJobId = createdIds.firstOrNull() ?: it.selectedJobId,
                    snackbarMessage = message
                )
            }
        }
    }

    fun retryJob(jobId: String) {
        if (runningTasks[jobId]?.isActive == true) return
        viewModelScope.launch {
            val existing = repository.getJob(jobId) ?: return@launch
            repository.saveJob(
                existing.copy(
                    stage = JobStage.UPLOADING,
                    stageProgress = 0.05f,
                    statusDetail = "Resuming pipeline",
                    errorMessage = null
                )
            )
            launchJobPipeline(jobId)
        }
    }

    fun retranslateJob(jobId: String) {
        if (runningTasks[jobId]?.isActive == true) return
        val task = workerScope.launch {
            val job = repository.getJob(jobId) ?: return@launch
            if (job.cues.isEmpty()) return@launch
            var latest = job
            try {
                concurrencyGate.withPermit {
                    latest = latest.copy(
                        stage = JobStage.TRANSLATING,
                        stageProgress = 0.1f,
                        statusDetail = "Re-translating edited cues into natural Khmer",
                        errorMessage = null
                    )
                    repository.saveJob(latest)

                    val translated = subtitleEngine.translateToKhmer(
                        cues = latest.cues,
                        detectedLanguage = latest.detectedLanguage
                    ) { progress, detail ->
                        latest = latest.copy(
                            stage = JobStage.TRANSLATING,
                            stageProgress = progress,
                            statusDetail = detail
                        )
                        repository.saveJob(latest)
                    }

                    latest = finalizeSrt(latest.copy(cues = translated))
                    repository.saveJob(latest)
                    showMessage("Updated natural Khmer translation")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Retranslation failed for $jobId", e)
                repository.saveJob(
                    latest.copy(
                        stage = JobStage.ERROR,
                        errorMessage = e.localizedMessage ?: "Khmer translation failed."
                    )
                )
            } finally {
                runningTasks.remove(jobId)
            }
        }
        runningTasks[jobId] = task
    }

    fun deleteJob(job: FogJob) {
        runningTasks.remove(job.id)?.cancel()
        viewModelScope.launch {
            repository.deleteJob(job)
            showMessage("Removed ${job.fileName}")
        }
    }

    fun clearFinishedJobs() {
        val currentJobs = _uiState.value.jobs
        viewModelScope.launch {
            repository.clearFinishedJobs(currentJobs)
            showMessage("Cleared finished jobs")
        }
    }

    fun updateCue(
        jobId: String,
        cueId: String,
        startTimeMs: Long,
        endTimeMs: Long,
        originalText: String,
        khmerText: String
    ) {
        viewModelScope.launch {
            val job = repository.getJob(jobId) ?: return@launch
            val updatedCues = job.cues.map { cue ->
                if (cue.id == cueId) {
                    val safeStart = startTimeMs.coerceAtLeast(0L)
                    val safeEnd = maxOf(endTimeMs, safeStart + 250L)
                    cue.copy(
                        startTimeMs = safeStart,
                        endTimeMs = safeEnd,
                        originalText = originalText,
                        khmerText = khmerText
                    )
                } else cue
            }
            val normalized = SrtFormatter.normalizeCues(updatedCues)
            val srt = SrtFormatter.generateKhmerSrt(normalized)
            val exportFile = repository.writeExportedSrt(job.id, job.outputFileName, srt)
            repository.saveJob(
                job.copy(
                    cues = normalized,
                    srtContent = srt,
                    exportedSrtPath = exportFile.absolutePath,
                    stage = if (job.stage == JobStage.READY) JobStage.READY else job.stage
                )
            )
        }
    }

    fun addCue(jobId: String) {
        viewModelScope.launch {
            val job = repository.getJob(jobId) ?: return@launch
            val lastEnd = job.cues.maxOfOrNull { it.endTimeMs } ?: 0L
            val newCue = SubtitleCue(
                index = job.cues.size + 1,
                startTimeMs = lastEnd + 250L,
                endTimeMs = lastEnd + 3250L,
                originalText = "",
                khmerText = ""
            )
            val updated = SrtFormatter.normalizeCues(job.cues + newCue)
            val srt = SrtFormatter.generateKhmerSrt(updated)
            val exportFile = repository.writeExportedSrt(job.id, job.outputFileName, srt)
            repository.saveJob(
                job.copy(
                    cues = updated,
                    srtContent = srt,
                    exportedSrtPath = exportFile.absolutePath
                )
            )
        }
    }

    fun deleteCue(jobId: String, cueId: String) {
        viewModelScope.launch {
            val job = repository.getJob(jobId) ?: return@launch
            val updated = SrtFormatter.normalizeCues(job.cues.filterNot { it.id == cueId })
            val srt = SrtFormatter.generateKhmerSrt(updated)
            val exportFile = repository.writeExportedSrt(job.id, job.outputFileName, srt)
            repository.saveJob(
                job.copy(
                    cues = updated,
                    srtContent = srt,
                    exportedSrtPath = exportFile.absolutePath
                )
            )
        }
    }

    fun buildExportContent(job: FogJob, bilingual: Boolean): String {
        return if (bilingual) {
            SrtFormatter.generateBilingualSrt(job.cues)
        } else {
            job.srtContent.ifBlank { SrtFormatter.generateKhmerSrt(job.cues) }
        }
    }

    fun writeSrtToUri(targetUri: Uri, content: String, fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(targetUri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: throw IllegalStateException("Unable to open output location.")
            }.onSuccess {
                showMessage("Saved $fileName")
            }.onFailure { err ->
                Log.e(TAG, "Failed writing SRT to $targetUri", err)
                showMessage("Could not save SRT: ${err.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun prepareShareUri(job: FogJob, bilingual: Boolean): Uri? {
        return runCatching {
            val content = buildExportContent(job, bilingual)
            val name = if (bilingual) "${job.baseNameWithoutExt}_km_bilingual.srt" else job.outputFileName
            val file = repository.writeExportedSrt(job.id, name, content)
            val app = getApplication<Application>()
            FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        }.onFailure { err ->
            Log.e(TAG, "Failed to prepare share URI", err)
            showMessage("Could not share SRT file")
        }.getOrNull()
    }

    private fun launchJobPipeline(jobId: String) {
        runningTasks[jobId]?.cancel()
        val task = workerScope.launch {
            var current = repository.getJob(jobId) ?: return@launch
            try {
                concurrencyGate.withPermit {
                    val workDir = repository.getJobWorkDir(jobId)
                    val ext = current.fileName.substringAfterLast('.', "").takeIf { it.isNotBlank() }
                        ?: if (current.mediaKind.name == "AUDIO") "mp3" else "mp4"
                    val stagedFile = current.cachedSourcePath
                        ?.let { File(it) }
                        ?.takeIf { it.exists() }
                        ?: File(workDir, "source.$ext")

                    // Step 1: Chunked resumable upload/staging
                    current = current.copy(
                        stage = JobStage.UPLOADING,
                        stageProgress = 0.05f,
                        statusDetail = "Staging file in chunks",
                        errorMessage = null
                    )
                    repository.saveJob(current)

                    val uri = Uri.parse(current.sourceUri)
                    val totalCopied = audioExtractor.copyWithChunkedProgress(
                        uri = uri,
                        destinationFile = stagedFile,
                        expectedSizeBytes = current.fileSizeBytes,
                        resumeFromExisting = true
                    ) { written, total, doneChunks, totalChunks ->
                        val frac = if (total > 0L) (written.toFloat() / total.toFloat()) else 1f
                        current = current.copy(
                            bytesUploaded = written,
                            fileSizeBytes = maxOf(current.fileSizeBytes, total),
                            chunkCount = totalChunks,
                            chunksCompleted = doneChunks,
                            cachedSourcePath = stagedFile.absolutePath,
                            stageProgress = frac.coerceIn(0.05f, 1f),
                            statusDetail = "Chunk $doneChunks/$totalChunks (${SrtFormatter.formatFileSize(written)})"
                        )
                        repository.saveJob(current)
                    }

                    current = current.copy(
                        bytesUploaded = totalCopied,
                        fileSizeBytes = maxOf(current.fileSizeBytes, totalCopied),
                        cachedSourcePath = stagedFile.absolutePath
                    )

                    // Step 2: Audio extraction (or direct audio prep) + automatic chunking for large files
                    current = current.copy(
                        stage = JobStage.EXTRACTING_AUDIO,
                        stageProgress = 0.08f,
                        statusDetail = if (current.mediaKind.name == "VIDEO") "Extracting audio track" else "Preparing MP3 audio"
                    )
                    repository.saveJob(current)

                    val extracted = audioExtractor.extractAndPrepareAudio(
                        sourceFile = stagedFile,
                        originalMimeType = current.mimeType,
                        mediaKind = current.mediaKind,
                        workDir = workDir
                    ) { progress, detail ->
                        current = current.copy(
                            stage = JobStage.EXTRACTING_AUDIO,
                            stageProgress = progress,
                            statusDetail = detail
                        )
                        repository.saveJob(current)
                    }

                    current = current.copy(
                        extractedAudioPath = extracted.primaryFile.absolutePath,
                        durationMs = extracted.durationMs,
                        stage = JobStage.TRANSCRIBING,
                        stageProgress = 0.08f,
                        statusDetail = "Transcribing speech with timestamps"
                    )
                    repository.saveJob(current)

                    // Step 3: Speech-to-Text transcription via Firebase AI Logic
                    val transcription = subtitleEngine.transcribeChunks(
                        chunks = extracted.chunks
                    ) { progress, detail ->
                        current = current.copy(
                            stage = JobStage.TRANSCRIBING,
                            stageProgress = progress,
                            statusDetail = detail
                        )
                        repository.saveJob(current)
                    }

                    current = current.copy(
                        detectedLanguage = transcription.detectedLanguage,
                        cues = transcription.cues,
                        stage = JobStage.TRANSLATING,
                        stageProgress = 0.08f,
                        statusDetail = "Translating ${transcription.cues.size} cues into natural Khmer"
                    )
                    repository.saveJob(current)

                    // Step 4: Natural Khmer translation refinement via Firebase AI Logic
                    val translatedCues = subtitleEngine.translateToKhmer(
                        cues = transcription.cues,
                        detectedLanguage = transcription.detectedLanguage
                    ) { progress, detail ->
                        current = current.copy(
                            stage = JobStage.TRANSLATING,
                            stageProgress = progress,
                            statusDetail = detail
                        )
                        repository.saveJob(current)
                    }

                    // Step 5: Creating timed Khmer SRT
                    current = current.copy(
                        cues = translatedCues,
                        stage = JobStage.CREATING_SRT,
                        stageProgress = 0.5f,
                        statusDetail = "Building timed Khmer SRT"
                    )
                    repository.saveJob(current)

                    current = finalizeSrt(current)
                    repository.saveJob(current)
                    showMessage("${current.fileName} is ready to download!")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Pipeline failed for job $jobId", e)
                val friendlyError = when {
                    e.message?.contains("403", ignoreCase = true) == true ||
                        e.message?.contains("app check", ignoreCase = true) == true ->
                        "AI service attestation failed (HTTP 403). Please relaunch the app and try again."
                    e.message?.contains("timeout", ignoreCase = true) == true ->
                        "AI processing timed out. Tap Retry to resume from staged audio."
                    else -> e.localizedMessage ?: "An unexpected error occurred during processing."
                }
                repository.saveJob(
                    current.copy(
                        stage = JobStage.ERROR,
                        statusDetail = "Processing paused",
                        errorMessage = friendlyError
                    )
                )
            } finally {
                runningTasks.remove(jobId)
            }
        }
        runningTasks[jobId] = task
    }

    private fun finalizeSrt(job: FogJob): FogJob {
        val normalized = SrtFormatter.normalizeCues(job.cues)
        val srt = SrtFormatter.generateKhmerSrt(normalized)
        val exportFile = repository.writeExportedSrt(job.id, job.outputFileName, srt)
        return job.copy(
            cues = normalized,
            srtContent = srt,
            exportedSrtPath = exportFile.absolutePath,
            stage = JobStage.READY,
            stageProgress = 1f,
            statusDetail = "${normalized.size} timed Khmer cues ready",
            errorMessage = null
        )
    }
}
