package io.github.mrlongnight.gainboy

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Repeatable source-level gates for the P0-P6 release audit. */
class GainBoyArchitectureAuditTest {
    @Test
    fun noKotlinSourceExceedsTheHardFourHundredLineLimit() {
        val root = projectRoot()
        val files = kotlinFiles(File(root, "app/src"))
        val oversized = files.mapNotNull { file ->
            val count = file.readLines().size
            if (count > HARD_FILE_LIMIT) file.relativeTo(root).invariantSeparatorsPath + " (" + count + ")" else null
        }
        assertTrue("Kotlin files above the hard 400-line limit: " + oversized, oversized.isEmpty())
    }

    @Test
    fun pureDspMathAndStagesDoNotImportPlatformLibraries() {
        val root = projectRoot()
        val packages = listOf(
            "app/src/main/java/io/github/mrlongnight/gainboy/dsp/math",
            "app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages"
        )
        val platformImport = Regex("""(?m)^\s*import\s+(android\.|androidx\.)""")
        val violations = packages.flatMap { relative ->
            kotlinFiles(File(root, relative)).filter { platformImport.containsMatchIn(it.readText()) }
                .map { it.relativeTo(root).invariantSeparatorsPath }
        }
        assertTrue("Platform imports found in pure DSP source: " + violations, violations.isEmpty())
    }

    @Test
    fun processBlockBodiesAvoidKnownAllocationBlockingAndLoggingOperations() {
        val root = projectRoot()
        val sources = kotlinFiles(File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp"))
        val forbidden = listOf(
            Regex("""\b(?:FloatArray|IntArray|LongArray|BooleanArray|CharArray|Array|ArrayList|HashMap|HashSet|mutableListOf|mutableMapOf|mutableSetOf|listOf|mapOf|buildList|Pair|Triple)\s*\("""),
            Regex("""\.\s*(?:map|filter|forEach|toList|toMutableList|sortedBy)\s*(?:\(|\{)"""),
            Regex("""\b(?:synchronized|println)\s*\("""),
            Regex("""\bLog\.[A-Za-z]+\s*\(""")
        )
        val violations = mutableListOf<String>()
        sources.forEach { file ->
            val source = file.readText()
            extractFunctionBodies(source, Regex("""\bfun\s+processBlock\s*\([^)]*\)[^{]*\{""")).forEach { body ->
                if (forbidden.any { it.containsMatchIn(body) }) {
                    violations += file.relativeTo(root).invariantSeparatorsPath
                }
            }
        }
        assertTrue("Known allocation/blocking/logging patterns inside processBlock(): " + violations, violations.isEmpty())
    }

    @Test
    fun canvasDrawBodiesUsePreallocatedState() {
        val root = projectRoot()
        val sources = kotlinFiles(File(root, "app/src/main/java"))
        val forbidden = listOf(
            Regex("""\b(?:FloatArray|IntArray|LongArray|BooleanArray|CharArray|TextPaint|Paint|Path|Brush)\s*\("""),
            Regex("""\b(?:listOf|mapOf|buildList|mutableListOf|mutableMapOf)\s*\("""),
            Regex("""\.\s*(?:map|filter|forEach|toList|toMutableList)\s*(?:\(|\{)""")
        )
        val violations = mutableListOf<String>()
        sources.forEach { file ->
            val source = file.readText()
            extractCallBodies(source, Regex("""\bCanvas\s*\(""")).forEach { body ->
                if (forbidden.any { it.containsMatchIn(body) }) {
                    violations += file.relativeTo(root).invariantSeparatorsPath
                }
            }
        }
        assertTrue("Allocation patterns found in Canvas draw bodies: " + violations, violations.isEmpty())
    }

    @Test
    fun meteringIsReadOnlyInsideVisualizerDrawAndNeverCollectedByScreens() {
        val root = projectRoot()
        val visualizers = listOf(
            "app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/SpectrumVisualizer.kt",
            "app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/DynamicBalancerMeter.kt",
            "app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/OutputMeters.kt",
        )
        visualizers.forEach { relative ->
            val source = File(root, relative).readText()
            val canvases = extractCallBodies(source, Regex("""\bCanvas\s*\("""))
            assertTrue(relative + " must read metering inside Canvas", canvases.isNotEmpty() && canvases.any { it.contains("meteringProvider()") })
        }

        val screens = listOf("AppRoot.kt", "PlayerScreen.kt", "SettingsScreen.kt")
        screens.forEach { name ->
            val source = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/" + name).readText()
            assertTrue(name + " must not read meteringState directly", !source.contains("meteringState.value"))
            assertTrue(name + " must not collect high-frequency meteringState", !source.contains("meteringState.collectAsState"))
        }

        val activity = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/MainActivity.kt").readText()
        val viewModel = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt").readText()
        assertTrue("RESUMED lifecycle must enable foreground metering", activity.contains("repeatOnLifecycle(Lifecycle.State.RESUMED)") && activity.contains("setUiForeground(true)"))
        assertTrue("Lifecycle cancellation must disable foreground metering", activity.contains("finally") && activity.contains("setUiForeground(false)"))
        val meterController = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerMeteringController.kt").readText()
        assertTrue("Metering loop must remain independently throttled", meterController.contains("delay(METERING_INTERVAL_MS)") && meterController.contains("METERING_INTERVAL_MS = 16L"))
    }

    @Test
    fun mediaEngineAndReleaseConfigurationMeetP0P2P6Contracts() {
        val root = projectRoot()
        val gradle = File(root, "app/build.gradle.kts").readText()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        val service = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/service/PlaybackService.kt").readText()
        val processor = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessor.kt").readText()
        val proguard = File(root, "app/proguard-rules.pro").readText()

        assertTrue("minSdk must remain 26", Regex("""minSdk\s*=\s*26""").containsMatchIn(gradle))
        assertTrue("targetSdk must remain 35", Regex("""targetSdk\s*=\s*35""").containsMatchIn(gradle))
        assertTrue("Kotlin compilation must target JVM 17 through typed compilerOptions",
            gradle.contains("compilerOptions") &&
                gradle.contains("JvmTarget.fromTarget(\"17\")") &&
                !gradle.contains("kotlinOptions"))
        assertTrue("Release minification and resource shrinking must remain enabled",
            gradle.contains("isMinifyEnabled = true") && gradle.contains("isShrinkResources = true"))
        assertTrue("CI release version code must use the GitHub run number with a local fallback",
            gradle.contains("System.getenv(\"GITHUB_RUN_NUMBER\")?.toIntOrNull() ?: 1"))
        assertTrue("Release signing must be enabled only when all signing environment values are present",
            gradle.contains("releaseSigningConfigured") &&
                gradle.contains("RELEASE_STORE_FILE") &&
                gradle.contains("RELEASE_STORE_PASSWORD") &&
                gradle.contains("RELEASE_KEY_ALIAS") &&
                gradle.contains("RELEASE_KEY_PASSWORD"))
        assertTrue("Manifest must register the media playback service", manifest.contains("MediaSessionService") && manifest.contains("foregroundServiceType=\"mediaPlayback\""))
        assertTrue("Manifest must declare audio media permission", manifest.contains("READ_MEDIA_AUDIO"))
        val activity = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/MainActivity.kt").readText()
        assertTrue("Manifest must declare Android 13 notification permission", manifest.contains("POST_NOTIFICATIONS"))
        assertTrue(
            "Notification permission is requested through Activity Result before analysis",
            activity.contains("registerForActivityResult") &&
                activity.contains("ActivityResultContracts.RequestPermission()") &&
                activity.contains("Manifest.permission.POST_NOTIFICATIONS") &&
                activity.contains("Build.VERSION_CODES.TIRAMISU") &&
                activity.contains("notificationPermissionLauncher.launch") &&
                activity.contains("onNotificationPermissionRequestResolved")
        )
        val analysisController = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt").readText()
        assertTrue(
            "Current-track analysis is a fingerprint-matched cache lookup, independent of playback and notification permission",
            analysisController.contains("SetAnalysisTrackPolicy.shouldLookupCache(uriKey, observedUriKey)") &&
                !analysisController.contains("isPlaying") &&
                !analysisController.contains("notificationPermissionResolved") &&
                !analysisController.contains("SetAnalysisWorker") &&
                !analysisController.contains("enqueueUniqueWork")
        )
        assertTrue("Playback wake mode and wake-lock permission must be configured",
            service.contains("setWakeMode(C.WAKE_MODE_LOCAL)") && manifest.contains("android.permission.WAKE_LOCK"))
        assertTrue("Media3 audio offload must be explicitly disabled", service.contains("AUDIO_OFFLOAD_MODE_DISABLED"))
        assertTrue("PCM16 and Float must be accepted", processor.contains("ENCODING_PCM_16BIT") && processor.contains("ENCODING_PCM_FLOAT"))
        assertTrue("Seeking/flush must reset DSP state", processor.contains("override fun onFlush()") && processor.contains("chain.reset()"))
        assertTrue("R8 rules must keep serialization models and Media3 service", proguard.contains("kotlinx.serialization") && proguard.contains("androidx.media3.session.MediaSessionService"))
    }

    @Test
    fun routingMapCoversSourceDirectoriesAndMirroredTests() {
        val root = projectRoot()
        val map = File(root, "AGENTS.md").readText()
        val requiredDirectories = listOf(
            "dsp/math",
            "dsp/stages",
            "dsp/model",
            "service",
            "worker",
            "data",
            "ui/state",
            "ui/screens",
            "ui/controls",
            "ui/visualizer"
        )
        assertTrue(
            "AGENTS.md must describe source directories rather than individual Kotlin files",
            requiredDirectories.all { map.contains(it) } &&
                map.contains("Tests mirror the source package structure")
        )
    }

    @Test
    fun setAnalyzerIsReachableFromPlayerAndTrimIsAppliedOnce() {
        val root = projectRoot()
        val viewModel = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt").readText()
        val screen = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/PlayerScreen.kt").readText()
        val analysisController = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt").readText()

        assertTrue("PlayerViewModel must own the current-track cache controller",
            viewModel.contains("SetAnalysisController(application, viewModelScope)"))
        assertTrue("Track changes must be forwarded to the cache controller",
            viewModel.contains("setAnalysisController.onTrackChanged("))
        assertTrue("The controller only looks up matching cached analysis and never auto-starts decoding",
            analysisController.contains("SetAnalysisTrackPolicy.shouldLookupCache(uriKey, observedUriKey)") &&
                analysisController.contains("audioCache.loudnessEntry(uri)") &&
                !analysisController.contains("SetAudioAnalyzer().analyze"))
        assertTrue("Manual set-analysis UI and ViewModel action must be removed",
            !screen.contains("SET ANALYSIEREN") && !viewModel.contains("fun analyzeCurrentSet()"))
        assertTrue("Cached results apply the static trim automatically",
            viewModel.contains("result?.let(::applyAutomaticAnalysisTrim)") &&
                viewModel.contains("private fun applyAutomaticAnalysisTrim(result: SetAnalysisResult): Float"))
        assertTrue("Automatic trim is derived from cached raw analysis and current settings",
            viewModel.contains("automaticTrimState.applyAnalysis(trackUri, result, _uiState.value.dspSettings)") &&
                viewModel.contains("settings.copy(automaticTrimDb = automaticTrimState.trimDb)"))
        assertTrue("Automatic trim resets when the active track changes",
            viewModel.contains("automaticTrimState.resetForTrack(uriKey)"))
        assertTrue("Automatic trim is not persisted into the user's base pre-gain",
            !viewModel.contains("repository.saveDspSettingsDebounced(updated)"))
        assertTrue("Player UI must not expose a manual trim action",
            !screen.contains("viewModel::applyAnalysisTrim"))
    }

    @Test
    fun batchAnalysisRunsInForegroundWorkManagerAndPersistsNonAnalyzableFailures() {
        val root = projectRoot()
        val worker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt").readText()
        val controller = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt").readText()
        val batchController = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisBatchController.kt").readText()
        val gradle = File(root, "app/build.gradle.kts").readText()

        assertTrue("Batch decoding must run inside a CoroutineWorker", worker.contains("CoroutineWorker"))
        assertTrue("Batch worker must preserve cancellation instead of recording it as a file error",
            worker.contains("catch (cancelled: CancellationException)"))
        assertTrue("Corrupt/unsupported media exceptions must be contained per track",
            worker.contains("catch (failure: Exception)"))
        assertTrue("Failed source URIs must be marked persistently",
            worker.contains("AnalysisFailureStore.markNotAnalyzable") &&
                worker.contains("cache.saveFailure(item.track.uri, item.fingerprint, reason)"))
        assertTrue("Every successful track result is persisted immediately",
            worker.contains("cache.saveLoudness(item.track.uri, item.fingerprint, result)"))
        assertTrue("Batch work is unique and keeps an already-running request",
            worker.contains("enqueueUniqueWork") && worker.contains("ExistingWorkPolicy.KEEP"))
        assertTrue("Settings observe batch state through the unique-work Flow",
            batchController.contains("getWorkInfosForUniqueWorkFlow"))
        assertTrue("App must include WorkManager", gradle.contains("libs.androidx.work.runtime.ktx"))
        assertTrue("The current-track controller must only read cache and never decode or enqueue",
            controller.contains("audioCache.loudnessEntry(uri)") &&
                !controller.contains("SetAudioAnalyzer().analyze") &&
                !controller.contains("enqueueUniqueWork"))
    }

    @Test
    fun advancedDspStagesRequireExplicitOptInAndAreCreatedOutsideAudioProcessing() {
        val root = projectRoot()
        val settings = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspSettings.kt").readText()
        val chain = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt").readText()
        val repository = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/data/DspPreferencesRepository.kt").readText()

        assertTrue("Advanced DSP is disabled by default", settings.contains("advancedDspEnabled: Boolean = false"))
        assertTrue("Advanced processors are nullable and lazy", chain.contains("private var staticEq: StaticEqStage? = null") && chain.contains("private var balancer: DynamicBalancerStage? = null") && chain.contains("private var agc: SidechainAgcStage? = null"))
        assertTrue("Advanced stages are created only from the opt-in settings path", chain.contains("if (frozen.advancedDspEnabled)") && chain.contains("ensureAdvancedStages()"))
        assertTrue("The real-time callback gates advanced processing with the feature flag", chain.contains("if (current.advancedDspEnabled)"))
        assertTrue("The default path has no live loudness regulation and keeps the limiter last",
            !chain.contains("AutoLevelStage") &&
                !chain.contains("autoLevel.processBlock(") &&
                chain.contains("limiter.processBlock(left, right, frameCount, current)"))
        assertTrue("The repository must preserve every persisted DSP field without rewriting child enable flags",
            repository.contains("DspPresetSerializer::decodeSettings") &&
                !repository.contains("stored.advancedDspEnabled && stored.staticEq.enabled") &&
                !repository.contains("stored.advancedDspEnabled && stored.dynamicBalancer.enabled") &&
                !repository.contains("stored.advancedDspEnabled && stored.sidechainAgc.enabled"))
        assertTrue("The processing boundary, not persistence, gates advanced child modules",
            chain.contains("if (current.advancedDspEnabled)") && chain.contains("if (frozen.advancedDspEnabled)"))
    }

    @Test
    fun calibrationBuildsNineReferenceTonesAndLogsMeasuredGainOutsideAudioThread() {
        val root = projectRoot()
        val controller = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/CalibrationController.kt").readText()
        val viewModel = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt").readText()
        val settings = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt").readText()

        assertTrue("Calibration disables static set trim and preserves the -0.1 dBTP limiter",
            controller.contains("automaticTrimDb = 0f") &&
                controller.contains("ceilingDbtp = -0.1f") &&
                controller.contains("advancedDspEnabled = false") &&
                !controller.contains("autoLevel = settings.autoLevel"))
        assertTrue("Gain and post-limiter output peak are sampled outside the DSP audio callback",
            controller.contains("SAMPLE_INTERVAL_MILLIS = 50L") &&
                controller.contains("meter.agcGainDb") &&
                controller.contains("meter.outputPeakL") &&
                controller.contains("Dispatchers.IO"))
        assertTrue("Calibration report is written locally and to Logcat",
            controller.contains("gainboy-calibration-log.txt") && controller.contains("Log.i(LOG_TAG"))
        assertTrue("Settings expose the nine-tone developer calibration action",
            settings.contains("TESTTON-KALIBRIERUNG STARTEN") && settings.contains("10 kHz"))
        assertTrue("Calibration media must not be sent to automatic set analysis",
            viewModel.contains("isCalibrationTrack") && viewModel.contains("setAnalysisController.onTrackChanged"))
        assertTrue("Calibration restores prior DSP settings and reapplies the active per-track trim overlay",
            viewModel.contains("calibrationController.finish()") &&
                viewModel.contains("DspEngineBridge.setSettings(engineSettings(restore))") &&
                viewModel.contains("finishCalibrationSession()"))
    }

    @Test
    fun mediaStoreContentChangesDebounceLibraryReloadAndObserverIsReleased() {
        val root = projectRoot()
        val controller = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/AudioLibraryController.kt").readText()

        assertTrue("The library controller must observe MediaStore audio changes",
            controller.contains("ContentObserver") && controller.contains("registerContentObserver"))
        assertTrue("Observer callbacks must debounce bursts before refreshing the library",
            controller.contains("scheduleObservedRefresh()") &&
                controller.contains("delay(OBSERVER_DEBOUNCE_MILLIS)") &&
                controller.contains("OBSERVER_DEBOUNCE_MILLIS = 350L"))
        assertTrue("Observer registration must watch both indexed audio and general media-file inserts",
            controller.contains("MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)") &&
                controller.contains("MediaStore.Audio.Media.EXTERNAL_CONTENT_URI") &&
                controller.contains("MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)") &&
                controller.contains("MediaStore.Files.getContentUri(\"external\")"))
        assertTrue("The observer must unregister during controller cleanup",
            controller.contains("unregisterContentObserver(mediaStoreObserver)") &&
                controller.contains("fun stop()") && controller.contains("unregisterObserver()"))
    }

    @Test
    fun roomCachesWaveformAndLoudnessOnlyForMatchingMediaStoreFingerprints() {
        val root = projectRoot()
        val waveform = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/data/AudioWaveformRepository.kt").readText()
        val worker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt").readText()
        val controller = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt").readText()
        val cache = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisCacheRepository.kt").readText()
        val entity = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisEntities.kt").readText()
        val database = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisDatabase.kt").readText()

        assertTrue("Waveform generation must read and write Room cache entries",
            (waveform.contains("cache?.waveform(uri, fingerprint, requestedBars)") ||
                waveform.contains("cache.waveform(uri, fingerprint, requestedBars)")) &&
                waveform.contains("cache.saveWaveform(uri, fingerprint, requestedBars, normalized)"))
        assertTrue("Waveform cache must distinguish requested and actual peak counts",
            entity.contains("@ColumnInfo(defaultValue = \"144\") val requestedBars: Int") &&
                entity.contains("val barCount: Int") &&
                cache.contains("cached.requestedBars != requestedBars"))
        assertTrue("The cache-only Room database may discard old entries for the raw loudness schema",
            database.contains("version = 3") &&
                database.contains(".fallbackToDestructiveMigration()") &&
                !database.contains("addMigrations("))
        assertTrue("Batch worker must cache each raw loudness result and non-analyzable failure",
            worker.contains("cache.saveLoudness(item.track.uri, item.fingerprint, result)") &&
                worker.contains("cache.saveFailure(item.track.uri, item.fingerprint, reason)"))
        assertTrue("Analysis controller must return only a fingerprint-matched Room cache result",
            controller.contains("audioCache.loudnessEntry(uri)") &&
                controller.contains("audioCache.resultFrom(cachedEntry)") &&
                !controller.contains("enqueueUniqueWork"))
        assertTrue("A broken Room database must not abort waveform or worker analysis",
            waveform.contains("AudioAnalysisCacheRepository(context)") &&
                waveform.contains("catch (_: Exception)") &&
                worker.contains("AudioAnalysisCacheRepository(applicationContext)") &&
                worker.contains("catch (_: Exception)"))
        assertTrue("Analysis controller must construct Room lazily inside its guarded request",
            controller.contains("private val audioCache by lazy"))
        assertTrue("Both analysis paths must read the source fingerprint",
            waveform.contains("MediaStoreAudioFingerprintReader.read(context, uri)") &&
                worker.contains("MediaStoreAudioFingerprintReader.read(applicationContext, track.uri)"))
    }

    private fun projectRoot(): File {
        var current = File(System.getProperty("user.dir")).canonicalFile
        while (!File(current, "settings.gradle.kts").isFile && current.parentFile != null) {
            current = current.parentFile
        }
        check(File(current, "settings.gradle.kts").isFile) { "Could not locate repository settings.gradle.kts from " + System.getProperty("user.dir") }
        return current
    }

    private fun kotlinFiles(directory: File): List<File> =
        if (!directory.exists()) emptyList() else directory.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun extractFunctionBodies(source: String, signature: Regex): List<String> {
        val bodies = mutableListOf<String>()
        signature.findAll(source).forEach { match ->
            val open = source.indexOf('{', match.range.first)
            val close = findMatching(source, open, '{', '}')
            if (open >= 0 && close > open) bodies += source.substring(open + 1, close)
        }
        return bodies
    }

    private fun extractCallBodies(source: String, call: Regex): List<String> {
        val bodies = mutableListOf<String>()
        call.findAll(source).forEach { match ->
            val openParen = source.indexOf('(', match.range.first)
            val closeParen = findMatching(source, openParen, '(', ')')
            if (closeParen < 0) return@forEach
            val openBrace = source.indexOf('{', closeParen + 1)
            if (openBrace < 0) return@forEach
            val closeBrace = findMatching(source, openBrace, '{', '}')
            if (closeBrace > openBrace) bodies += source.substring(openBrace + 1, closeBrace)
        }
        return bodies
    }

    private fun findMatching(source: String, openIndex: Int, opening: Char, closing: Char): Int {
        if (openIndex < 0) return -1
        var depth = 0
        var index = openIndex
        while (index < source.length) {
            when (source[index]) {
                opening -> depth++
                closing -> {
                    depth--
                    if (depth == 0) return index
                }
            }
            index++
        }
        return -1
    }

    private fun assertBelow(counts: Map<String, Int>, path: String, limit: Int) {
        val count = counts[path] ?: error("Missing source file in line-count audit: " + path)
        assertTrue(path + " has " + count + " lines; expected fewer than " + limit, count < limit)
    }

    private companion object {
        const val HARD_FILE_LIMIT = 400
    }
}
