package com.example.data

import java.util.Locale

object SrtFormatter {

    fun formatTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    fun parseTimestamp(raw: String): Long? {
        val cleaned = raw.trim().replace('.', ',')
        val regex = Regex("^(\\d{1,3}):([0-5]?\\d):([0-5]?\\d),(\\d{1,3})$")
        val match = regex.matchEntire(cleaned) ?: return null
        val h = match.groupValues[1].toLongOrNull() ?: return null
        val m = match.groupValues[2].toLongOrNull() ?: return null
        val s = match.groupValues[3].toLongOrNull() ?: return null
        val msRaw = match.groupValues[4].padEnd(3, '0').take(3)
        val ms = msRaw.toLongOrNull() ?: return null
        return (h * 3_600_000L) + (m * 60_000L) + (s * 1_000L) + ms
    }

    fun generateKhmerSrt(cues: List<SubtitleCue>): String {
        if (cues.isEmpty()) return ""
        val sorted = normalizeCues(cues)
        return buildString {
            sorted.forEachIndexed { idx, cue ->
                val text = cue.khmerText.trim().ifBlank { cue.originalText.trim() }
                append(idx + 1)
                append('\n')
                append(formatTimestamp(cue.startTimeMs))
                append(" --> ")
                append(formatTimestamp(cue.endTimeMs))
                append('\n')
                append(text)
                append("\n\n")
            }
        }
    }

    fun generateBilingualSrt(cues: List<SubtitleCue>): String {
        if (cues.isEmpty()) return ""
        val sorted = normalizeCues(cues)
        return buildString {
            sorted.forEachIndexed { idx, cue ->
                val khmer = cue.khmerText.trim()
                val original = cue.originalText.trim()
                append(idx + 1)
                append('\n')
                append(formatTimestamp(cue.startTimeMs))
                append(" --> ")
                append(formatTimestamp(cue.endTimeMs))
                append('\n')
                if (khmer.isNotBlank()) append(khmer)
                if (khmer.isNotBlank() && original.isNotBlank()) append('\n')
                if (original.isNotBlank()) append(original)
                append("\n\n")
            }
        }
    }

    fun normalizeCues(cues: List<SubtitleCue>): List<SubtitleCue> {
        return cues
            .sortedBy { it.startTimeMs }
            .mapIndexed { idx, cue ->
                val safeStart = cue.startTimeMs.coerceAtLeast(0L)
                val safeEnd = maxOf(cue.endTimeMs, safeStart + 250L)
                cue.copy(index = idx + 1, startTimeMs = safeStart, endTimeMs = safeEnd)
            }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "--:--"
        val totalSeconds = ms / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
