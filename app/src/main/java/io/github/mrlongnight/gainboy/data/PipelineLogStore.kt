package io.github.mrlongnight.gainboy.data

import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant

/** Pure formatting helpers shared by the logger and JVM tests. */
internal object PipelineLogFormatter {
    fun formatHeader(
        versionName: String,
        versionCode: Int,
        device: String,
        androidVersion: String
    ): String = listOf(
        "GainBoy Pipeline Log",
        "version=" + clean(versionName),
        "versionCode=" + versionCode,
        "device=" + clean(device),
        "android=" + clean(androidVersion)
    ).joinToString(" | ")

    fun formatRecord(timestampEpochMs: Long, event: String): String =
        Instant.ofEpochMilli(timestampEpochMs).toString() + " | " + clean(event)

    fun uriHash(uri: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(uri.toByteArray(StandardCharsets.UTF_8))
        val alphabet = "0123456789abcdef"
        return bytes.take(8).joinToString("") { byte ->
            val value = byte.toInt() and 0xFF
            alphabet[value ushr 4].toString() + alphabet[value and 0x0F]
        }
    }

    fun formatFailure(failure: Throwable): String {
        val causes = generateSequence(failure) { it.cause }
            .take(4)
            .joinToString(" <- ") { cause ->
                cause.javaClass.name + ":" + clean(cause.message ?: "no-message").take(256)
            }
        val stack = failure.stackTrace.take(8).joinToString(";") { frame ->
            frame.className + "." + frame.methodName + ":" + frame.lineNumber
        }
        return "errorType=" + failure.javaClass.name +
            " causeChain=" + clean(causes).take(1_200) +
            " stackTop=" + clean(stack).take(2_000)
    }

    private fun clean(value: String): String =
        value.replace('\n', ' ').replace('\r', ' ')
}

/**
 * Rotates two bounded UTF-8 log files. The class has no Android dependency and is written
 * only by PipelineLog's single-threaded executor.
 */
internal class PipelineLogStore(
    private val directory: File,
    private val header: String,
    private val maxFileBytes: Long = MAX_FILE_BYTES
) {
    private val currentFile = File(directory, CURRENT_FILE_NAME)
    private val previousFile = File(directory, PREVIOUS_FILE_NAME)
    private val headerBytes = (header + "\n").toByteArray(StandardCharsets.UTF_8)

    init {
        require(maxFileBytes > headerBytes.size.toLong()) {
            "The log size limit must leave room for the header and at least one byte."
        }
        require(maxFileBytes <= Int.MAX_VALUE.toLong()) {
            "The log size limit must fit in a byte array."
        }
    }

    fun append(record: String) {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IllegalStateException("Could not create pipeline log directory.")
        }
        if (!currentFile.exists() || currentFile.length() == 0L) {
            appendBytes(currentFile, headerBytes)
        }

        val rawRecord = encodeRecord(record, Int.MAX_VALUE)
        if (currentFile.length() > headerBytes.size && currentFile.length() + rawRecord.size > maxFileBytes) {
            rotate()
            appendBytes(currentFile, headerBytes)
        }

        val remaining = (maxFileBytes - currentFile.length()).coerceAtLeast(0L).toInt()
        val boundedRecord = encodeRecord(record, remaining)
        if (boundedRecord.isNotEmpty()) appendBytes(currentFile, boundedRecord)
    }

    private fun rotate() {
        if (previousFile.exists() && !previousFile.delete()) {
            throw IllegalStateException("Could not remove the previous pipeline log.")
        }
        if (currentFile.exists() && !currentFile.renameTo(previousFile)) {
            currentFile.copyTo(previousFile, overwrite = true)
            if (!currentFile.delete()) {
                throw IllegalStateException("Could not rotate the current pipeline log.")
            }
        }
    }

    private fun appendBytes(file: File, bytes: ByteArray) {
        FileOutputStream(file, true).use { output -> output.write(bytes) }
    }

    private fun encodeRecord(record: String, maximumBytes: Int): ByteArray {
        if (maximumBytes <= 0) return ByteArray(0)
        var safeRecord = record.replace('\n', ' ').replace('\r', ' ').take(MAX_RECORD_CHARS)
        var encoded = (safeRecord + "\n").toByteArray(StandardCharsets.UTF_8)
        while (encoded.size > maximumBytes && safeRecord.isNotEmpty()) {
            safeRecord = safeRecord.dropLast(1)
            encoded = (safeRecord + "\n").toByteArray(StandardCharsets.UTF_8)
        }
        return if (encoded.size <= maximumBytes) encoded else ByteArray(0)
    }

    internal companion object {
        const val CURRENT_FILE_NAME = "gainboy-pipeline.log"
        const val PREVIOUS_FILE_NAME = "gainboy-pipeline.1.log"
        const val MAX_FILE_BYTES = 512L * 1024L
        private const val MAX_RECORD_CHARS = 8_192

        fun combineLogFiles(files: List<File>): String {
            check(files.isNotEmpty()) { "Noch keine Pipeline-Logs vorhanden." }
            return buildString {
                files.forEachIndexed { index, file ->
                    if (index > 0) append("\n\n--- aktuelle Logdatei ---\n")
                    append(file.readText(StandardCharsets.UTF_8))
                }
            }
        }
    }
}
