package io.github.mrlongnight.gainboy

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source-level checks for release media output and runtime permissions. */
class ReleaseArchitectureAuditTest {
    @Test
    fun media3OutputBufferIsLeasedFromAFlushPreallocatedSingleSlotPool() {
        val root = projectRoot()
        val processor = File(
            root,
            "app/src/main/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessor.kt"
        ).readText()
        val pool = File(
            root,
            "app/src/main/java/io/github/mrlongnight/gainboy/dsp/ReusableOutputBufferPool.kt"
        ).readText()

        assertTrue("The adapter must own a single-slot retained-buffer pool",
            processor.contains("ReusableOutputBufferPool()") &&
                pool.contains("internal class ReusableOutputBufferPool"))
        assertTrue("Flush must retain the direct buffer before real-time processing",
            processor.contains("outputBufferPool.retain(buffer)") &&
                processor.contains("private fun preallocateOutputBuffer()"))
        assertTrue("Both queueInput and EOS drain must acquire through the same pool",
            processor.contains("acquireOutputBuffer(outputFrames * bytesPerFrame)") &&
                processor.contains("acquireOutputBuffer(framesToDrain * bytesPerFrame)"))
        assertTrue("Pool lease must verify identity and capacity without growing in callbacks",
            pool.contains("candidate === retainedBuffer") &&
                pool.contains("requiredBytes in 0..retainedCapacityBytes"))
        assertTrue("Reset must release the retained reference before the next configure cycle",
            processor.contains("outputBufferPool.clear()"))
    }

    @Test
    fun releaseSourcesContainNoDebugLoggingCalls() {
        val root = projectRoot()
        val debugCall = Regex("""(?m)^\s*(?:Log\.[dv]\s*\(|println\s*\(|Timber\.(?:d|v)\s*\()""")
        val violations = kotlinFiles(File(root, "app/src/main/java"))
            .filter { debugCall.containsMatchIn(it.readText()) }
            .map { it.relativeTo(root).invariantSeparatorsPath }
        assertTrue("Debug logging calls found in release sources: " + violations, violations.isEmpty())
    }

    @Test
    fun appApksAreNamedAndSettingsDisplayTheSameVersion() {
        val root = projectRoot()
        val build = File(root, "app/build.gradle.kts").readText()
        val settings = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt").readText()
        val workflow = File(root, ".github/workflows/android.yml").readText()

        assertTrue("Build variants must expose BuildConfig version values",
            build.contains("buildConfig = true") &&
                build.contains("versionName = \"0.1.0\"") &&
                build.contains("versionCode = System.getenv(\"GITHUB_RUN_NUMBER\")"))
        assertTrue("Debug and release APKs must be copied with version name and code in their filename",
            build.contains("SingleArtifact.APK") &&
                build.contains("GainBoy-v") &&
                build.contains("VersionedApk"))
        assertTrue("Settings must display the installed version and build code",
            settings.contains("BuildConfig.VERSION_NAME") &&
                settings.contains("BuildConfig.VERSION_CODE"))
        assertTrue("CI must publish the versioned debug and release APKs",
            workflow.contains("outputs/versioned-apk/debug/GainBoy-*.apk") &&
                workflow.contains("outputs/versioned-apk/release/GainBoy-*.apk"))
    }

    @Test
    fun audioAndNotificationPermissionsUseResultAndResumedLifecycle() {
        val root = projectRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        val activity = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/MainActivity.kt").readText()
        val screen = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/PlayerScreen.kt").readText()

        assertTrue("Manifest must declare audio media permission", manifest.contains("READ_MEDIA_AUDIO"))
        assertTrue("Manifest must declare Android 13 notification permission", manifest.contains("POST_NOTIFICATIONS"))
        assertTrue("Player screen must use the runtime audio permission contract", screen.contains("ActivityResultContracts.RequestPermission()"))
        assertTrue("Audio permission result must update UI state immediately", screen.contains("viewModel.onAudioPermissionResult(granted)"))
        assertTrue("Notification permission must use Activity Result before analysis",
            activity.contains("registerForActivityResult") &&
                activity.contains("ActivityResultContracts.RequestPermission()") &&
                activity.contains("Manifest.permission.POST_NOTIFICATIONS") &&
                activity.contains("notificationPermissionLauncher.launch") &&
                activity.contains("Build.VERSION_CODES.TIRAMISU") &&
                activity.contains("onNotificationPermissionRequestResolved"))
        val policy = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt").readText()
        assertTrue("Cache lookup runs on track changes and does not depend on playback or notification permission",
            policy.contains("SetAnalysisTrackPolicy.shouldLookupCache(uriKey, observedUriKey)") &&
                !policy.contains("isPlaying") &&
                !policy.contains("notificationPermissionResolved") &&
                !policy.contains("SetAudioAnalyzer().analyze"))
        assertTrue("Permission refresh must be tied to the resumed lifecycle", activity.contains("repeatOnLifecycle(Lifecycle.State.RESUMED)"))
    }

    @Test
    fun systemBoostForegroundServiceDeclaresSpecialUseAndItsManifestSubtype() {
        val root = projectRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        val service = File(
            root,
            "app/src/main/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostService.kt"
        ).readText()

        assertTrue("The system boost service must be registered as a non-exported special-use FGS",
            manifest.contains("android:name=\".systemboost.SystemBoostService\"") &&
                manifest.contains("android:exported=\"false\"") &&
                manifest.contains("android:foregroundServiceType=\"specialUse\""))
        assertTrue("Special-use FGS permission and reviewable subtype must be declared",
            manifest.contains("FOREGROUND_SERVICE_SPECIAL_USE") &&
                manifest.contains("android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"))
        assertTrue("The service must start with the matching Android special-use type",
            service.contains("ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE"))
    }

    @Test
    fun pipelineLogUsesARestrictedFileProviderAndUriOnlyShareIntent() {
        val root = projectRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        val paths = File(root, "app/src/main/res/xml/file_paths.xml").readText()
        val panel = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/PipelineLogExportPanel.kt").readText()
        val log = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/data/PipelineLog.kt").readText()

        assertTrue("The FileProvider is private and grants temporary read access",
            manifest.contains("androidx.core.content.FileProvider") &&
                manifest.contains("\${applicationId}.fileprovider") &&
                manifest.contains("android:exported=\"false\"") &&
                manifest.contains("android:grantUriPermissions=\"true\""))
        assertTrue("Only the dedicated pipeline export cache directory is shared",
            paths.contains("cache-path") && paths.contains("path=\"pipeline-logs/\""))
        assertTrue("The share action carries a stream URI and no text payload",
            panel.contains("Intent.ACTION_SEND") &&
                panel.contains("Intent.EXTRA_STREAM") &&
                panel.contains("FLAG_GRANT_READ_URI_PERMISSION") &&
                !panel.contains("Intent.EXTRA_TEXT"))
        assertTrue("The system tab has a separate log-text-only clipboard action",
            panel.contains("NUR LOG-INHALT KOPIEREN") &&
                panel.contains("PipelineLog.readLogText(context)") &&
                panel.contains("ClipboardManager") &&
                panel.contains("ClipData.newPlainText"))
        assertTrue("Both export and clipboard reads wait behind queued log writes",
            log.contains("writer.submit(Callable<File>") &&
                log.contains("writer.submit(Callable<String>") &&
                log.contains("PipelineLogStore.combineLogFiles(logFiles(context))"))
        assertTrue("Copy and export requests and failures are recorded in the pipeline log",
            panel.contains("pipeline=clipboard_copy_requested") &&
                panel.contains("pipeline=log_export_requested") &&
                panel.contains("PipelineLog.formatFailure(failure)") &&
                panel.contains("showLogError(context, \"clipboard_copy\"") &&
                panel.contains("showLogError(context, \"log_export\"") &&
                panel.contains("_failure "))
    }

    private fun projectRoot(): File {
        var current = File(System.getProperty("user.dir")).canonicalFile
        while (!File(current, "settings.gradle.kts").isFile && current.parentFile != null) {
            current = current.parentFile
        }
        check(File(current, "settings.gradle.kts").isFile) {
            "Could not locate repository settings.gradle.kts from " + System.getProperty("user.dir")
        }
        return current
    }

    private fun kotlinFiles(directory: File): List<File> =
        if (!directory.exists()) emptyList()
        else directory.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
}
