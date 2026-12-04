package io.github.mrlongnight.gainboy.data

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PipelineLogStoreTest {
    @Test
    fun headerContainsBuildAndDeviceMetadataWithoutLineBreaks() {
        val header = PipelineLogFormatter.formatHeader(
            versionName = "1.2.3",
            versionCode = 42,
            device = "Example Device\nModel",
            androidVersion = "16"
        )

        assertEquals(
            "GainBoy Pipeline Log | version=1.2.3 | versionCode=42 | device=Example Device Model | android=16",
            header
        )
    }

    @Test
    fun recordUsesStableIsoTimestampAndSanitizesLineBreaks() {
        assertEquals(
            "1970-01-01T00:00:01Z | track changed",
            PipelineLogFormatter.formatRecord(1_000L, "track\nchanged")
        )
    }

    @Test
    fun rotationKeepsOnlyTwoFilesAndNeverExceedsTheConfiguredSize() {
        val directory = Files.createTempDirectory("gainboy-pipeline-log").toFile()
        try {
            val limit = 80L
            val store = PipelineLogStore(directory, "header", limit)
            repeat(12) { index ->
                store.append("event-" + index + "-" + "x".repeat(16))
            }

            val current = File(directory, PipelineLogStore.CURRENT_FILE_NAME)
            val previous = File(directory, PipelineLogStore.PREVIOUS_FILE_NAME)
            assertTrue(current.isFile)
            assertTrue(previous.isFile)
            assertTrue(current.length() <= limit)
            assertTrue(previous.length() <= limit)
            assertTrue(current.readText().startsWith("header\n"))
            assertTrue(previous.readText().startsWith("header\n"))
            assertEquals(2, directory.listFiles()?.size)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun oversizedRecordIsTruncatedToKeepTheFileWithinItsLimit() {
        val directory = Files.createTempDirectory("gainboy-pipeline-log-large").toFile()
        try {
            val limit = 64L
            val store = PipelineLogStore(directory, "header", limit)
            store.append("x".repeat(1_000))

            val current = File(directory, PipelineLogStore.CURRENT_FILE_NAME)
            assertTrue(current.length() <= limit)
            assertTrue(current.readText().startsWith("header\n"))
        } finally {
            directory.deleteRecursively()
        }
    }
}
