package com.example.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.math.max

data class MediaFileInfo(
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val mediaKind: MediaKind
)

data class AudioChunk(
    val file: File,
    val mimeType: String,
    val offsetMs: Long,
    val durationMs: Long
)

data class ExtractedAudioResult(
    val primaryFile: File,
    val mimeType: String,
    val durationMs: Long,
    val chunks: List<AudioChunk>,
    val extractionNote: String
)

class AudioExtractor(private val context: Context) {

    companion object {
        private const val UPLOAD_CHUNK_SIZE_BYTES = 1024 * 1024 // 1 MB chunks
        private const val MAX_INLINE_AUDIO_BYTES = 10L * 1024L * 1024L // Safe margin under 20 MB limit
        private const val MUX_BUFFER_SIZE = 1024 * 1024
        private const val MIN_CHUNK_DURATION_US = 15_000_000L // 15 seconds min per split chunk
    }

    fun inspectUri(uri: Uri): MediaFileInfo {
        var name = "media_${System.currentTimeMillis()}"
        var size = -1L

        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        val queriedName = cursor.getString(nameIdx)
                        if (!queriedName.isNullOrBlank()) name = queriedName
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val resolvedMime = context.contentResolver.getType(uri)
            ?.takeIf { it.isNotBlank() }
            ?: guessMimeFromFileName(name)

        val ext = name.substringAfterLast('.', "").lowercase()
        val isAudio = resolvedMime.startsWith("audio/") ||
            ext in setOf("mp3", "m4a", "wav", "aac", "ogg", "flac", "opus")

        return MediaFileInfo(
            displayName = name,
            mimeType = resolvedMime,
            sizeBytes = max(size, 0L),
            mediaKind = if (isAudio) MediaKind.AUDIO else MediaKind.VIDEO
        )
    }

    suspend fun copyWithChunkedProgress(
        uri: Uri,
        destinationFile: File,
        expectedSizeBytes: Long,
        resumeFromExisting: Boolean = true,
        onProgress: suspend (bytesWritten: Long, totalBytes: Long, completedChunks: Int, totalChunks: Int) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val totalChunks = if (expectedSizeBytes > 0L) {
            ((expectedSizeBytes + UPLOAD_CHUNK_SIZE_BYTES - 1L) / UPLOAD_CHUNK_SIZE_BYTES).toInt().coerceAtLeast(1)
        } else 1

        // Resumable safeguard: if a complete staged file already exists, skip re-copying.
        if (resumeFromExisting && destinationFile.exists() && expectedSizeBytes > 0L && destinationFile.length() == expectedSizeBytes) {
            onProgress(expectedSizeBytes, expectedSizeBytes, totalChunks, totalChunks)
            return@withContext expectedSizeBytes
        }

        val existingLength = if (resumeFromExisting && destinationFile.exists() && expectedSizeBytes > 0L && destinationFile.length() < expectedSizeBytes) {
            destinationFile.length()
        } else 0L

        destinationFile.parentFile?.mkdirs()

        context.contentResolver.openInputStream(uri)?.use { input ->
            if (existingLength > 0L) {
                var skipped = 0L
                while (skipped < existingLength) {
                    val step = input.skip(existingLength - skipped)
                    if (step <= 0L) break
                    skipped += step
                }
            }

            FileOutputStream(destinationFile, existingLength > 0L).use { output ->
                val buffer = ByteArray(UPLOAD_CHUNK_SIZE_BYTES)
                var totalRead = existingLength
                var lastChunkIndex = (totalRead / UPLOAD_CHUNK_SIZE_BYTES).toInt()

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    totalRead += read

                    val completedChunks = ((totalRead + UPLOAD_CHUNK_SIZE_BYTES - 1L) / UPLOAD_CHUNK_SIZE_BYTES)
                        .toInt()
                        .coerceAtMost(max(totalChunks, 1))
                    if (completedChunks != lastChunkIndex || totalRead == expectedSizeBytes) {
                        lastChunkIndex = completedChunks
                        onProgress(
                            totalRead,
                            max(expectedSizeBytes, totalRead),
                            completedChunks,
                            max(totalChunks, completedChunks)
                        )
                    }
                }
                output.flush()
                onProgress(
                    totalRead,
                    max(expectedSizeBytes, totalRead),
                    max(totalChunks, 1),
                    max(totalChunks, 1)
                )
                return@withContext totalRead
            }
        } ?: throw IllegalStateException("Could not open the selected file. Please choose it again.")
    }

    suspend fun extractAndPrepareAudio(
        sourceFile: File,
        originalMimeType: String,
        mediaKind: MediaKind,
        workDir: File,
        onProgress: suspend (Float, String) -> Unit
    ): ExtractedAudioResult = withContext(Dispatchers.IO) {
        val durationMs = readMediaDurationMs(sourceFile)

        if (mediaKind == MediaKind.AUDIO) {
            onProgress(0.55f, "Using audio stream directly (${SrtFormatter.formatDuration(durationMs)})")
            val normalizedMime = normalizeAudioMime(originalMimeType, sourceFile.name)
            val chunks = if (sourceFile.length() <= MAX_INLINE_AUDIO_BYTES) {
                listOf(AudioChunk(sourceFile, normalizedMime, 0L, durationMs))
            } else {
                splitAudioFileIfPossible(sourceFile, normalizedMime, durationMs, workDir, onProgress)
            }
            onProgress(1f, "Prepared ${chunks.size} audio segment${if (chunks.size == 1) "" else "s"}")
            return@withContext ExtractedAudioResult(
                primaryFile = sourceFile,
                mimeType = normalizedMime,
                durationMs = durationMs,
                chunks = chunks,
                extractionNote = "Direct audio ready"
            )
        }

        // Video file -> try extracting audio track with MediaExtractor + MediaMuxer
        onProgress(0.15f, "Scanning video container for audio track")
        val extractedM4a = File(workDir, "extracted_audio.m4a")
        val extractedOk = runCatching {
            muxAudioTrackToM4a(sourceFile, extractedM4a, onProgress)
        }.getOrElse { false }

        if (extractedOk && extractedM4a.exists() && extractedM4a.length() > 0L) {
            val audioDuration = readMediaDurationMs(extractedM4a).takeIf { it > 0L } ?: durationMs
            val chunks = if (extractedM4a.length() <= MAX_INLINE_AUDIO_BYTES) {
                listOf(AudioChunk(extractedM4a, "audio/mp4", 0L, audioDuration))
            } else {
                splitAudioTrackWithMuxer(extractedM4a, audioDuration, workDir, onProgress)
            }
            onProgress(1f, "Extracted ${SrtFormatter.formatFileSize(extractedM4a.length())} audio")
            return@withContext ExtractedAudioResult(
                primaryFile = extractedM4a,
                mimeType = "audio/mp4",
                durationMs = audioDuration,
                chunks = chunks,
                extractionNote = "Audio track extracted to AAC"
            )
        }

        // Fallback for containers like AVI/MKV/WebM where MediaMuxer cannot remux the codec directly
        if (sourceFile.length() <= 14L * 1024L * 1024L) {
            onProgress(1f, "Container audio passed directly for transcription")
            return@withContext ExtractedAudioResult(
                primaryFile = sourceFile,
                mimeType = normalizeVideoMime(originalMimeType, sourceFile.name),
                durationMs = durationMs,
                chunks = listOf(
                    AudioChunk(
                        file = sourceFile,
                        mimeType = normalizeVideoMime(originalMimeType, sourceFile.name),
                        offsetMs = 0L,
                        durationMs = durationMs
                    )
                ),
                extractionNote = "Direct container stream"
            )
        }

        throw IllegalStateException(
            "Unable to extract audio from this large ${sourceFile.extension.uppercase()} container on-device. Please convert it to MP4 or MP3 and retry."
        )
    }

    private suspend fun muxAudioTrackToM4a(
        videoFile: File,
        outputM4a: File,
        onProgress: suspend (Float, String) -> Unit
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(videoFile.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return false

            val mime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            // MediaMuxer MPEG_4 natively supports AAC (mp4a-latm) and select audio codecs.
            if (mime != MediaFormat.MIMETYPE_AUDIO_AAC && !mime.contains("mp4a")) {
                return false
            }

            if (outputM4a.exists()) outputM4a.delete()
            extractor.selectTrack(audioTrackIndex)
            val totalDurationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else 1L

            muxer = MediaMuxer(outputM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(MUX_BUFFER_SIZE)
            val info = android.media.MediaCodec.BufferInfo()
            var lastReported = 0f

            while (true) {
                currentCoroutineContext().ensureActive()
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, info)
                extractor.advance()

                val progress = (info.presentationTimeUs.toFloat() / totalDurationUs.toFloat()).coerceIn(0f, 0.98f)
                if (progress - lastReported >= 0.08f) {
                    lastReported = progress
                    onProgress(0.15f + progress * 0.75f, "Extracting audio track ${(progress * 100).toInt()}%")
                }
            }
            return outputM4a.length() > 0L
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun splitAudioTrackWithMuxer(
        audioFile: File,
        totalDurationMs: Long,
        workDir: File,
        onProgress: suspend (Float, String) -> Unit
    ): List<AudioChunk> {
        val partCount = ((audioFile.length() + MAX_INLINE_AUDIO_BYTES - 1L) / MAX_INLINE_AUDIO_BYTES)
            .toInt()
            .coerceAtLeast(2)
        val totalDurationUs = totalDurationMs.coerceAtLeast(1L) * 1000L
        val chunkDurationUs = max(totalDurationUs / partCount, MIN_CHUNK_DURATION_US)

        val chunks = mutableListOf<AudioChunk>()
        var startUs = 0L
        var chunkIndex = 0

        while (startUs < totalDurationUs) {
            currentCoroutineContext().ensureActive()
            val endUs = (startUs + chunkDurationUs).coerceAtMost(totalDurationUs)
            val partFile = File(workDir, "audio_part_$chunkIndex.m4a")
            val ok = runCatching {
                writeTimeWindowM4a(audioFile, partFile, startUs, endUs)
            }.getOrDefault(false)

            if (ok && partFile.exists() && partFile.length() > 0L) {
                chunks.add(
                    AudioChunk(
                        file = partFile,
                        mimeType = "audio/mp4",
                        offsetMs = startUs / 1000L,
                        durationMs = (endUs - startUs) / 1000L
                    )
                )
            }
            onProgress(
                0.7f + 0.3f * (endUs.toFloat() / totalDurationUs.toFloat()),
                "Splitting segment ${chunkIndex + 1}/$partCount"
            )
            startUs = endUs
            chunkIndex++
        }

        return chunks.ifEmpty {
            listOf(AudioChunk(audioFile, "audio/mp4", 0L, totalDurationMs))
        }
    }

    private fun writeTimeWindowM4a(
        source: File,
        dest: File,
        startUs: Long,
        endUs: Long
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(source.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) return false
            if (dest.exists()) dest.delete()
            extractor.selectTrack(trackIndex)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            muxer = MediaMuxer(dest.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(format)
            muxer.start()

            val buffer = ByteBuffer.allocate(MUX_BUFFER_SIZE)
            val info = android.media.MediaCodec.BufferInfo()
            while (true) {
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                val sampleTime = extractor.sampleTime
                if (sampleTime > endUs) break
                if (sampleTime >= startUs) {
                    info.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrack, buffer, info)
                }
                extractor.advance()
            }
            return dest.length() > 0L
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun splitAudioFileIfPossible(
        sourceFile: File,
        mimeType: String,
        durationMs: Long,
        workDir: File,
        onProgress: suspend (Float, String) -> Unit
    ): List<AudioChunk> {
        // For M4A/AAC containers, use accurate MediaMuxer time-window splitting.
        if (mimeType == "audio/mp4" || mimeType == "audio/aac" || sourceFile.extension.lowercase() == "m4a") {
            return splitAudioTrackWithMuxer(sourceFile, durationMs, workDir, onProgress)
        }

        // For MP3, byte-level slicing works cleanly across standard CBR/VBR decoders with proportional offsets.
        if (mimeType == "audio/mpeg" || sourceFile.extension.lowercase() == "mp3") {
            val totalSize = sourceFile.length().coerceAtLeast(1L)
            val partCount = ((totalSize + MAX_INLINE_AUDIO_BYTES - 1L) / MAX_INLINE_AUDIO_BYTES)
                .toInt()
                .coerceAtLeast(2)
            val partBytes = (totalSize / partCount).coerceAtLeast(1024L * 1024L)
            val chunks = mutableListOf<AudioChunk>()

            sourceFile.inputStream().use { input ->
                var index = 0
                var bytesReadSoFar = 0L
                while (bytesReadSoFar < totalSize) {
                    currentCoroutineContext().ensureActive()
                    val target = minOf(partBytes, totalSize - bytesReadSoFar)
                    val partFile = File(workDir, "mp3_part_$index.mp3")
                    FileOutputStream(partFile).use { out ->
                        var remaining = target
                        val buf = ByteArray(256 * 1024)
                        while (remaining > 0) {
                            val toRead = minOf(buf.size.toLong(), remaining).toInt()
                            val n = input.read(buf, 0, toRead)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            remaining -= n
                        }
                    }
                    val startRatio = bytesReadSoFar.toDouble() / totalSize.toDouble()
                    val endRatio = (bytesReadSoFar + partFile.length()).toDouble() / totalSize.toDouble()
                    val offsetMs = (startRatio * durationMs).toLong()
                    val chunkDurMs = ((endRatio - startRatio) * durationMs).toLong().coerceAtLeast(1000L)
                    chunks.add(AudioChunk(partFile, "audio/mpeg", offsetMs, chunkDurMs))
                    bytesReadSoFar += partFile.length()
                    index++
                    onProgress(
                        0.6f + 0.4f * (bytesReadSoFar.toFloat() / totalSize.toFloat()),
                        "Prepared MP3 segment $index/$partCount"
                    )
                }
            }
            return chunks.ifEmpty { listOf(AudioChunk(sourceFile, mimeType, 0L, durationMs)) }
        }

        // If oversized non-splittable audio format, raise clear actionable error
        if (sourceFile.length() > 16L * 1024L * 1024L) {
            throw IllegalStateException(
                "This ${sourceFile.extension.uppercase()} file exceeds the 16 MB inline processing limit. Please convert to MP3 or M4A for automatic chunked processing."
            )
        }
        return listOf(AudioChunk(sourceFile, mimeType, 0L, durationMs))
    }

    private fun readMediaDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun guessMimeFromFileName(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "wav" -> "audio/wav"
            "ogg", "opus" -> "audio/ogg"
            "flac" -> "audio/flac"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "avi" -> "video/x-msvideo"
            "webm" -> "video/webm"
            else -> "application/octet-stream"
        }
    }

    private fun normalizeAudioMime(mime: String, fileName: String): String {
        if (mime.startsWith("audio/") && mime != "audio/x-mpeg") return mime
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "aac" -> "audio/aac"
            "ogg", "opus" -> "audio/ogg"
            "flac" -> "audio/flac"
            else -> "audio/mpeg"
        }
    }

    private fun normalizeVideoMime(mime: String, fileName: String): String {
        if (mime.startsWith("video/")) return mime
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "avi" -> "video/x-msvideo"
            "webm" -> "video/webm"
            else -> "video/mp4"
        }
    }
}
