package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class JobStage(val stepIndex: Int, val label: String, val isTerminal: Boolean = false) {
    UPLOADING(0, "Uploading"),
    EXTRACTING_AUDIO(1, "Extracting Audio"),
    TRANSCRIBING(2, "Transcribing"),
    TRANSLATING(3, "Translating"),
    CREATING_SRT(4, "Creating SRT"),
    READY(5, "Ready", isTerminal = true),
    ERROR(-1, "Failed", isTerminal = true)
}

enum class MediaKind(val displayLabel: String) {
    VIDEO("Video"),
    AUDIO("Audio")
}

data class SubtitleCue(
    val id: String = UUID.randomUUID().toString(),
    val index: Int,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val originalText: String,
    val khmerText: String
)

@Entity(tableName = "fog_jobs")
data class FogJobEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val sourceUri: String,
    val cachedSourcePath: String?,
    val extractedAudioPath: String?,
    val mimeType: String,
    val mediaKind: String,
    val fileSizeBytes: Long,
    val bytesUploaded: Long,
    val chunkCount: Int,
    val chunksCompleted: Int,
    val durationMs: Long,
    val detectedLanguage: String,
    val stage: String,
    val stageProgress: Float,
    val statusDetail: String,
    val errorMessage: String?,
    val cuesJson: String,
    val srtContent: String,
    val exportedSrtPath: String?,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

data class FogJob(
    val id: String,
    val fileName: String,
    val sourceUri: String,
    val cachedSourcePath: String?,
    val extractedAudioPath: String?,
    val mimeType: String,
    val mediaKind: MediaKind,
    val fileSizeBytes: Long,
    val bytesUploaded: Long,
    val chunkCount: Int,
    val chunksCompleted: Int,
    val durationMs: Long,
    val detectedLanguage: String,
    val stage: JobStage,
    val stageProgress: Float,
    val statusDetail: String,
    val errorMessage: String?,
    val cues: List<SubtitleCue>,
    val srtContent: String,
    val exportedSrtPath: String?,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    val isActive: Boolean get() = !stage.isTerminal
    val baseNameWithoutExt: String
        get() = fileName.substringBeforeLast('.').ifBlank { "fog_subtitles" }
    val outputFileName: String
        get() = "${baseNameWithoutExt}_km.srt"
}

object CueJsonCodec {
    fun encode(cues: List<SubtitleCue>): String {
        val array = JSONArray()
        cues.forEachIndexed { idx, cue ->
            val obj = JSONObject()
                .put("id", cue.id)
                .put("index", idx + 1)
                .put("startTimeMs", cue.startTimeMs)
                .put("endTimeMs", cue.endTimeMs)
                .put("originalText", cue.originalText)
                .put("khmerText", cue.khmerText)
            array.put(obj)
        }
        return array.toString()
    }

    fun decode(json: String): List<SubtitleCue> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            List(array.length()) { i ->
                val obj = array.getJSONObject(i)
                SubtitleCue(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    index = obj.optInt("index", i + 1),
                    startTimeMs = obj.optLong("startTimeMs", 0L).coerceAtLeast(0L),
                    endTimeMs = obj.optLong("endTimeMs", 1000L).coerceAtLeast(0L),
                    originalText = obj.optString("originalText", ""),
                    khmerText = obj.optString("khmerText", "")
                )
            }
        }.getOrDefault(emptyList())
    }
}

fun FogJobEntity.toDomain(): FogJob {
    val parsedStage = runCatching { JobStage.valueOf(stage) }.getOrDefault(JobStage.ERROR)
    val parsedKind = runCatching { MediaKind.valueOf(mediaKind) }.getOrDefault(MediaKind.VIDEO)
    return FogJob(
        id = id,
        fileName = fileName,
        sourceUri = sourceUri,
        cachedSourcePath = cachedSourcePath,
        extractedAudioPath = extractedAudioPath,
        mimeType = mimeType,
        mediaKind = parsedKind,
        fileSizeBytes = fileSizeBytes,
        bytesUploaded = bytesUploaded,
        chunkCount = chunkCount,
        chunksCompleted = chunksCompleted,
        durationMs = durationMs,
        detectedLanguage = detectedLanguage,
        stage = parsedStage,
        stageProgress = stageProgress,
        statusDetail = statusDetail,
        errorMessage = errorMessage,
        cues = CueJsonCodec.decode(cuesJson),
        srtContent = srtContent,
        exportedSrtPath = exportedSrtPath,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )
}

fun FogJob.toEntity(): FogJobEntity = FogJobEntity(
    id = id,
    fileName = fileName,
    sourceUri = sourceUri,
    cachedSourcePath = cachedSourcePath,
    extractedAudioPath = extractedAudioPath,
    mimeType = mimeType,
    mediaKind = mediaKind.name,
    fileSizeBytes = fileSizeBytes,
    bytesUploaded = bytesUploaded,
    chunkCount = chunkCount,
    chunksCompleted = chunksCompleted,
    durationMs = durationMs,
    detectedLanguage = detectedLanguage,
    stage = stage.name,
    stageProgress = stageProgress,
    statusDetail = statusDetail,
    errorMessage = errorMessage,
    cuesJson = CueJsonCodec.encode(cues),
    srtContent = srtContent,
    exportedSrtPath = exportedSrtPath,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs
)
