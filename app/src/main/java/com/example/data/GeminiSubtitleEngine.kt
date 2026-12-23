package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "GeminiSubtitleEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val TRANSLATE_BATCH_SIZE = 25

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class TranscriptionResult(
    val detectedLanguage: String,
    val cues: List<SubtitleCue>
)

class GeminiSubtitleEngine {

    private val transcriptionSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string(description = "Detected primary spoken language name, e.g. English, Thai, Japanese, Khmer"),
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startTimeMs" to Schema.integer(description = "Segment start time in milliseconds from the beginning of this audio clip"),
                        "endTimeMs" to Schema.integer(description = "Segment end time in milliseconds from the beginning of this audio clip"),
                        "text" to Schema.string(description = "Verbatim spoken words for this subtitle line")
                    )
                ),
                description = "Ordered list of timed speech subtitle segments"
            )
        )
    )

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "translations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Exact segment id matching the input"),
                        "khmer" to Schema.string(description = "Natural, fluent, subtitle-friendly Khmer translation")
                    )
                ),
                description = "List of translated Khmer subtitle lines matching every input segment id"
            )
        )
    )

    private fun buildTranscribeModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = transcriptionSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun buildTranslateModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = translationSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTranscribeModel by lazy {
        buildTranscribeModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackTranscribeModel by lazy {
        buildTranscribeModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val primaryTranslateModel by lazy {
        buildTranslateModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackTranslateModel by lazy {
        buildTranslateModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun transcribeChunks(
        chunks: List<AudioChunk>,
        onProgress: suspend (Float, String) -> Unit
    ): TranscriptionResult {
        val allCues = mutableListOf<SubtitleCue>()
        var detectedLanguage = "Auto"

        chunks.forEachIndexed { chunkIdx, chunk ->
            currentCoroutineContext().ensureActive()
            val progressStart = chunkIdx.toFloat() / chunks.size.toFloat()
            onProgress(
                progressStart.coerceIn(0.05f, 0.95f),
                "Transcribing segment ${chunkIdx + 1}/${chunks.size}"
            )

            val bytes = chunk.file.readBytes()
            val durationHint = if (chunk.durationMs > 0L) {
                "Clip duration is approximately ${chunk.durationMs} ms."
            } else {
                "Transcribe the full duration of the clip."
            }

            val prompt = content {
                inlineData(bytes = bytes, mimeType = chunk.mimeType)
                text(
                    """
                    Transcribe all spoken dialogue accurately into concise subtitle segments.
                    $durationHint
                    Rules:
                    - Break naturally at pauses or sentence boundaries (typically 1.5 to 5 seconds per subtitle).
                    - Return accurate millisecond timestamps relative to the start of this clip (0 ms).
                    - Preserve the exact spoken language verbatim (do not translate yet).
                    - Omit pure silence; return an empty segments array if no speech is present.
                    """.trimIndent()
                )
            }

            val jsonText = runWithFallback(
                primary = primaryTranscribeModel,
                fallback = fallbackTranscribeModel
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { responseChunk ->
                    buffer.append(responseChunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonText.isBlank()) {
                throw IllegalStateException("Transcription returned an empty response for segment ${chunkIdx + 1}.")
            }

            val parsed = JSONObject(jsonText)
            val lang = parsed.optString("detectedLanguage", "").trim()
            if (lang.isNotBlank() && detectedLanguage == "Auto") {
                detectedLanguage = lang
            }

            val segments = parsed.optJSONArray("segments") ?: JSONArray()
            for (i in 0 until segments.length()) {
                val obj = segments.getJSONObject(i)
                val text = obj.optString("text", "").trim()
                if (text.isBlank()) continue
                val startMs = obj.optLong("startTimeMs", 0L).coerceAtLeast(0L) + chunk.offsetMs
                val endRaw = obj.optLong("endTimeMs", startMs - chunk.offsetMs + 2000L).coerceAtLeast(0L) + chunk.offsetMs
                val endMs = maxOf(endRaw, startMs + 400L)
                allCues.add(
                    SubtitleCue(
                        id = UUID.randomUUID().toString(),
                        index = allCues.size + 1,
                        startTimeMs = startMs,
                        endTimeMs = endMs,
                        originalText = text,
                        khmerText = ""
                    )
                )
            }

            val doneFraction = (chunkIdx + 1).toFloat() / chunks.size.toFloat()
            onProgress(doneFraction.coerceIn(0.1f, 1f), "Transcribed ${allCues.size} cues")
        }

        if (allCues.isEmpty()) {
            throw IllegalStateException("No clear speech was detected in this file. Please try another video or MP3.")
        }

        return TranscriptionResult(
            detectedLanguage = detectedLanguage,
            cues = SrtFormatter.normalizeCues(allCues)
        )
    }

    suspend fun translateToKhmer(
        cues: List<SubtitleCue>,
        detectedLanguage: String,
        onProgress: suspend (Float, String) -> Unit
    ): List<SubtitleCue> {
        val translatedMap = mutableMapOf<String, String>()
        val batches = cues.chunked(TRANSLATE_BATCH_SIZE)

        batches.forEachIndexed { batchIdx, batch ->
            currentCoroutineContext().ensureActive()
            val progressStart = batchIdx.toFloat() / batches.size.toFloat()
            onProgress(
                progressStart.coerceIn(0.05f, 0.95f),
                "Translating batch ${batchIdx + 1}/${batches.size} into natural Khmer"
            )

            val payloadArray = JSONArray()
            batch.forEach { cue ->
                payloadArray.put(
                    JSONObject()
                        .put("id", cue.id)
                        .put("text", cue.originalText)
                )
            }

            val promptText = """
                You are an expert Khmer subtitle translator and localization editor.
                Translate the following $detectedLanguage subtitle segments into natural, fluent, idiomatic **Khmer** (ភាសាខ្មែរ).
                Guidelines:
                - Sound natural to native Cambodian viewers (avoid robotic literal word-for-word phrasing).
                - Keep lines concise and easy to read as timed video subtitles.
                - Preserve the speaker's tone, emotion, names, and intent.
                - If a line is already in natural Khmer, polish grammar/spelling lightly while keeping meaning identical.
                - Return a translation entry for EVERY input id, using the exact same id.

                Input segments JSON:
                $payloadArray
            """.trimIndent()

            val jsonText = runWithFallback(
                primary = primaryTranslateModel,
                fallback = fallbackTranslateModel
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptText).collect { responseChunk ->
                    buffer.append(responseChunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonText.isBlank()) {
                throw IllegalStateException("Khmer translation returned an empty response.")
            }

            val parsed = JSONObject(jsonText)
            val translations = parsed.optJSONArray("translations") ?: JSONArray()
            for (i in 0 until translations.length()) {
                val obj = translations.getJSONObject(i)
                val id = obj.optString("id", "").trim()
                val khmer = obj.optString("khmer", "").trim()
                if (id.isNotBlank() && khmer.isNotBlank()) {
                    translatedMap[id] = khmer
                }
            }

            val doneFraction = (batchIdx + 1).toFloat() / batches.size.toFloat()
            onProgress(doneFraction.coerceIn(0.1f, 1f), "Translated ${translatedMap.size}/${cues.size} cues")
        }

        return cues.mapIndexed { idx, cue ->
            cue.copy(
                index = idx + 1,
                khmerText = translatedMap[cue.id] ?: cue.originalText
            )
        }
    }
}
