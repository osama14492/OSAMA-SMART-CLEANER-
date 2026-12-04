package com.example

import com.example.data.model.FileCategory
import com.example.ui.util.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `file category detects mime types and extensions`() {
        assertEquals(FileCategory.IMAGES, FileCategory.fromMimeAndName("image/jpeg", "photo.jpg"))
        assertEquals(FileCategory.VIDEOS, FileCategory.fromMimeAndName("video/mp4", "clip.mp4"))
        assertEquals(FileCategory.AUDIO, FileCategory.fromMimeAndName("audio/mpeg", "voice.mp3"))
        assertEquals(FileCategory.DOCUMENTS, FileCategory.fromMimeAndName("application/pdf", "invoice.pdf"))
        assertEquals(
            FileCategory.ARCHIVES_APK,
            FileCategory.fromMimeAndName("application/octet-stream", "app-release.apk")
        )
    }

    @Test
    fun `remaining days count handles 7 day window and expiry`() {
        val now = 1_700_000_000_000L
        val sixDaysHalf = now + (6L * 24L + 12L) * 60L * 60L * 1000L
        assertEquals(6, FormatUtils.remainingDaysCount(sixDaysHalf, now))

        val expired = now - 1000L
        assertEquals(-1, FormatUtils.remainingDaysCount(expired, now))
    }
}
