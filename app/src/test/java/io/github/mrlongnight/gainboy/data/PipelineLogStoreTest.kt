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
    fun combinedLogTextKeepsRotatedFilesChronologicalAndCopiesOnlyTheirContents() {
        val directory = Files.createTempDirectory("gainboy-pipeline-log-combined").toFile()
        try {
            val previous = File(directory, PipelineLogStore.PREVIOUS_FILE_NAME)
            val current = File(directory, PipelineLogStore.CURRENT_FILE_NAME)
            previous.writeText("older entry\n")
            current.writeText("newer entry\n")

            val combined = PipelineLogStore.combineLogFiles(listOf(previous, current))

            assertEquals(
                "older entry\nnewer entry\n",
                combined
            )
            assertTrue(combined.contains("older entry") && combined.contains("newer entry"))
            assertTrue(!combined.contains(directory.absolutePath))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun combiningNoLogFilesReturnsEmptyText() {
        assertEquals("", PipelineLogStore.combineLogFiles(emptyList()))
    }

    @Test
    fun failureFormattingIncludesExceptionCauseAndStackContext() {
        val failure = IllegalStateException("decoder failed", IllegalArgumentException("unsupported PCM"))

        val formatted = PipelineLogFormatter.formatFailure(failure)

        assertTrue(formatted.contains("errorType=java.lang.IllegalStateException"))
        assertTrue(formatted.contains("java.lang.IllegalArgumentException:unsupported PCM"))
        assertTrue(formatted.contains("stackTop="))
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
