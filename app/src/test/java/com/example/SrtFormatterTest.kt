package com.example

import com.example.data.SrtFormatter
import com.example.data.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SrtFormatterTest {

    @Test
    fun formatTimestamp_handlesHoursMinutesSecondsAndMillis() {
        assertEquals("00:00:00,000", SrtFormatter.formatTimestamp(0L))
        assertEquals("00:00:04,250", SrtFormatter.formatTimestamp(4_250L))
        assertEquals("01:02:03,009", SrtFormatter.formatTimestamp(3_723_009L))
    }

    @Test
    fun parseTimestamp_parsesCommaAndDotFormats() {
        assertEquals(4_250L, SrtFormatter.parseTimestamp("00:00:04,250"))
        assertEquals(3_723_009L, SrtFormatter.parseTimestamp("01:02:03.009"))
        assertNull(SrtFormatter.parseTimestamp("invalid"))
    }

    @Test
    fun generateKhmerSrt_ordersIndexesAndUsesKhmerText() {
        val cues = listOf(
            SubtitleCue(
                id = "b",
                index = 99,
                startTimeMs = 5_000L,
                endTimeMs = 8_500L,
                originalText = "Welcome to Cambodia.",
                khmerText = "សូមស្វាគមន៍មកកាន់កម្ពុជា។"
            ),
            SubtitleCue(
                id = "a",
                index = 42,
                startTimeMs = 1_000L,
                endTimeMs = 3_200L,
                originalText = "Hello everyone.",
                khmerText = "សួស្តីអ្នកទាំងអស់គ្នា។"
            )
        )

        val srt = SrtFormatter.generateKhmerSrt(cues)
        val expected = """
            1
            00:00:01,000 --> 00:00:03,200
            សួស្តីអ្នកទាំងអស់គ្នា។

            2
            00:00:05,000 --> 00:00:08,500
            សូមស្វាគមន៍មកកាន់កម្ពុជា។


        """.trimIndent()

        assertEquals(expected, srt)
    }
}
