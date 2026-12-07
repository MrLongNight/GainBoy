package io.github.mrlongnight.gainboy

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class SetAnalysisArchitectureAuditTest {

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
            !screen.contains("SET ANALYSIEREN") &&
                !screen.contains("batchAnalysisController::start") &&
                !viewModel.contains("fun analyzeCurrentSet()"))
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
        val batchWork = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWork.kt").readText()
        val controller = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt").readText()
        val batchController = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisBatchController.kt").readText()
        val gradle = File(root, "app/build.gradle.kts").readText()

        assertTrue("Batch decoding must run inside a CoroutineWorker", worker.contains("CoroutineWorker"))
        assertTrue("Batch worker must preserve cancellation instead of recording it as a file error",
            worker.contains("catch (cancelled: CancellationException)"))
        assertTrue("Corrupt/unsupported media exceptions must be contained per track",
            worker.contains("catch (failure: Exception)"))
        val cache = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisCacheRepository.kt").readText()
        val reporter = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisLogReporter.kt").readText()
        assertTrue("Failed source URIs must be written to the Room cache and reported as persisted",
            worker.contains("AnalysisFailureStore.markNotAnalyzable") &&
                worker.contains("cache.saveFailure(item.track.uri, item.fingerprint, reason)") &&
                worker.contains("SetAnalysisLogReporter.cachePersisted(applicationContext, item.track.uri, \"batch\", \"failure\")") &&
                cache.contains("suspend fun saveFailure") &&
                cache.contains("persistAndVerify(") &&
                reporter.contains("\" kind=\" + kind.safeField()"))
        val saveLoudness = cache.substringAfter("suspend fun saveLoudness").substringBefore("suspend fun saveFailure")
        val persistAndVerify = cache.substringAfter("private suspend fun persistAndVerify").substringBefore("fun resultFrom")
        val loudnessWriteIndex = worker.indexOf("cache.saveLoudness(item.track.uri, item.fingerprint, result)")
        val loudnessPersistedIndex = worker.indexOf(
            "SetAnalysisLogReporter.cachePersisted(applicationContext, item.track.uri, \"batch\", \"loudness\")"
        )
        val succeededIndex = worker.indexOf("succeeded++", loudnessPersistedIndex)
        assertTrue("Every successful track result must be persisted and read back before it is counted",
            loudnessWriteIndex >= 0 &&
                loudnessPersistedIndex > loudnessWriteIndex &&
                succeededIndex > loudnessPersistedIndex &&
                saveLoudness.contains("persistAndVerify(") &&
                persistAndVerify.contains("dao.putLoudness(entry)") &&
                persistAndVerify.contains("dao.getLoudness(entry.uri) == entry") &&
                reporter.contains("\\" kind=\\" + kind.safeField()"))
        assertTrue("Normal startup scans preserve active work while forced settings scans replace it",
            batchWork.contains("ExistingWorkPolicy.KEEP") &&
                batchWork.contains("ExistingWorkPolicy.REPLACE") &&
                batchWork.contains("KEY_FORCE_REANALYSIS") &&
                worker.contains("forceReanalysis = forceReanalysis"))
        val viewModel = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt").readText()
        val settings = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt").readText()
        assertTrue("Startup analysis begins only after the permission-gated library load completes",
            viewModel.contains("batchAnalysisController.startMissingOnlyAfterLibraryLoad(audioLibraryState)") &&
                viewModel.contains("batchAnalysisController.startMissingOnlyAfterLibraryLoad(audioLibraryState)"))
        assertTrue("Settings offers a full re-analysis rather than a missing-only start",
            settings.contains("batchAnalysisController::forceReanalysis"))
        assertTrue("Queued and running states are distinct and failures are not counted as successes",
            batchController.contains("isQueued = queued") &&
                batchController.contains("isRunning = running") &&
                worker.contains("KEY_PROGRESS_SUCCEEDED") &&
                worker.contains("KEY_PROGRESS_FAILED"))
        assertTrue("Settings observe batch state through the unique-work Flow",
            batchController.contains("getWorkInfosForUniqueWorkFlow"))
        assertTrue("App must include WorkManager", gradle.contains("libs.androidx.work.runtime.ktx"))
        assertTrue("The current-track controller must only read cache and never decode or enqueue",
            controller.contains("audioCache.loudnessEntry(uri)") &&
                !controller.contains("SetAudioAnalyzer().analyze") &&
                !controller.contains("enqueueUniqueWork"))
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
        assertTrue("Batch worker must fail closed when Room cache initialization or reads fail",
            worker.contains("return Result.failure()") &&
                worker.contains("cache.loudnessEntry(track.uri)"))
        assertTrue("Cache writes must be read back and compared before the worker counts them",
            cache.contains("dao.putLoudness(entry)") &&
                cache.contains("dao.getLoudness(entry.uri) == entry"))
        assertTrue("Analysis controller must return only a fingerprint-matched Room cache result",
            controller.contains("audioCache.loudnessEntry(uri)") &&
                controller.contains("audioCache.resultFrom(cachedEntry)") &&
                !controller.contains("enqueueUniqueWork"))
        assertTrue("A broken Room database may fall back for waveform but must stop batch analysis",
            waveform.contains("AudioAnalysisCacheRepository(context)") &&
                waveform.contains("catch (_: Exception)") &&
                worker.contains("AudioAnalysisCacheRepository(applicationContext)") &&
                worker.contains("initialize_cache") &&
                worker.contains("cache.loudnessEntry(track.uri)") &&
                worker.contains("return Result.failure()"))
        assertTrue("Analysis controller must construct Room lazily inside its guarded request",
            controller.contains("private val audioCache by lazy"))
        assertTrue("Both analysis paths must read the source fingerprint",
            waveform.contains("MediaStoreAudioFingerprintReader.read(context, uri)") &&
                worker.contains("MediaStoreAudioFingerprintReader.read(applicationContext, track.uri)"))
    }

    @Test
    fun analyzerDiagnosticsAreRuntimeOnlyAndNotPartOfTheRoomSchema() {
        val root = projectRoot()
        val result = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisResult.kt").readText()
        val entity = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisEntities.kt").readText()
        val cache = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisCacheRepository.kt").readText()
        val worker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt").readText()

        assertTrue("Analysis diagnostics are attached to the runtime result with a default",
            result.contains("val diagnostics: SetAnalysisDiagnostics? = null"))
        assertTrue("Room cache entities do not persist timing or decoder diagnostics",
            !entity.contains("SetAnalysisDiagnostics") && !entity.contains("diagnostics"))
        assertTrue("The Room cache persists only stable loudness result fields",
            cache.contains("integratedLufs = result.integratedLufs") &&
                cache.contains("maxPeakDbfs = result.maxPeakDbfs") &&
                !cache.contains("diagnostics"))
        assertTrue("Successful writes read the exact LoudnessCacheEntity back from Room",
            cache.contains("dao.getLoudness(entry.uri) == entry") &&
                worker.contains("SetAnalysisLogReporter.cachePersisted"))
    }

    @Test
    fun analysisWorkersWriteSuccessfulDiagnosticsAndFailureReasonsToPipelineLog() {
        val root = projectRoot()
        val singleWorker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisWorker.kt").readText()
        val batchWorker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt").readText()
        val reporter = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisLogReporter.kt").readText()

        assertTrue("Single-set worker logs successful analysis diagnostics and causes",
            singleWorker.contains("SetAnalysisLogReporter.analysisSucceeded") &&
                singleWorker.contains("SetAnalysisLogReporter.analysisFailed"))
        assertTrue("Batch worker logs successful analysis diagnostics and causes",
            batchWorker.contains("SetAnalysisLogReporter.analysisSucceeded") &&
                batchWorker.contains("SetAnalysisLogReporter.analysisFailed"))
        assertTrue("The reporter writes only through the background PipelineLog facade",
            reporter.contains("PipelineLog.record(context") &&
                reporter.contains("analysis=failure") &&
                reporter.contains("analysis=success"))
    }

    @Test
    fun pipelineLogCapturesAnalysisLifecycleCacheMissesAndBatchOutcomes() {
        val root = projectRoot()
        val reporter = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisLogReporter.kt").readText()
        val batchWorker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt").readText()
        val controller = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt").readText()
        val batchController = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisBatchController.kt").readText()

        assertTrue("Analysis start, skip, cancellation and missing diagnostics must all produce records",
            reporter.contains("analysis=started") &&
                reporter.contains("analysis=skipped") &&
                reporter.contains("analysis=cancelled") &&
                reporter.contains("diagnostics=unavailable"))
        assertTrue("Failure records preserve exception type, cause and stack context",
            reporter.contains("PipelineLog.formatFailure(failure)") &&
                reporter.contains("analysis=failure"))
        assertTrue("Verified Room writes have an explicit pipeline event",
            reporter.contains("analysis=cache_persisted"))
        assertTrue("Batch logs its queue, scan, per-track and terminal states",
            batchWorker.contains("batchEvent(applicationContext, \"started\"") &&
                batchWorker.contains("\"scan_complete\"") &&
                batchWorker.contains("source = \"batch\"") &&
                batchWorker.contains("\"completed\"") &&
                batchWorker.contains("batchFailure("))
        assertTrue("Cache lookup logs distinct miss reasons and failures",
            controller.contains("analysis=cache_lookup status=") &&
                controller.contains("reason=cache_entry_missing") &&
                controller.contains("reason=fingerprint_mismatch") &&
                controller.contains("PipelineLog.formatFailure(failure)"))
        assertTrue("Startup wait is observable before WorkManager begins",
            batchController.contains("waiting_for_library") &&
                batchController.contains("library_ready_enqueue_missing"))
        assertTrue("Batch scan logs each phase and distinguishes eligible from fingerprinted tracks",
            batchWorker.contains("scan_started") &&
                batchWorker.contains("preferences_loaded") &&
                batchWorker.contains("library_loaded") &&
                batchWorker.contains("scan_source_fingerprint") &&
                batchWorker.contains("scan_cache_lookup") &&
                batchWorker.contains("fingerprintedTracks=") &&
                batchWorker.contains("source_fingerprint_unavailable") &&
                batchWorker.contains("cache_current") &&
                batchWorker.contains("cached_not_analyzable") &&
                batchWorker.contains("read_hidden_uris") &&
                batchWorker.contains("read_dsp_settings"))
    }

    @Test
    fun playbackLoggingIsViewModelPolledAndNeverRunsFromDspCallbacks() {
        val root = projectRoot()
        val viewModel = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt").readText()
        val logger = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlaybackPipelineLogger.kt").readText()
        val chain = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt").readText()

        assertTrue("Track analysis logs the URI only after the current cache lookup returns",
            viewModel.contains("pipelinePlaybackLogger.onTrackAnalysis(trackUri?.toString(), result)"))
        assertTrue("Limiter samples use the existing ViewModel polling loop",
            viewModel.contains("pipelinePlaybackLogger.onPlaybackSnapshot(") &&
                logger.contains("LIMITER_SAMPLE_INTERVAL_MS = 1_000L"))
        assertTrue("Background metering inactivity suppresses limiter samples",
            logger.contains("if (!isPlaying || !meteringActive)"))
        assertTrue("Player errors include error codes and exception details",
            viewModel.contains("override fun onPlayerError") &&
                logger.contains("playback=player_error") &&
                logger.contains("PipelineLog.formatFailure(error)"))
        assertTrue("Playback state changes are deduplicated and logged from ViewModel polling",
            logger.contains("playback=state_changed") &&
                logger.contains("playback=is_playing_changed") &&
                logger.contains("lastPlaybackState"))
        assertTrue("DSP audio processing does not call the log writer",
            !chain.contains("PipelineLog") && !chain.contains("PlaybackPipelineLogger"))
    }

    @Test
    fun playbackLoggerUsesTheExplicitEventWriterConstructorParameter() {
        val root = projectRoot()
        val viewModel = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt").readText()
        val logger = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlaybackPipelineLogger.kt").readText()

        assertTrue("The event writer must be bound by name so a trailing lambda cannot bind to the clock",
            viewModel.contains("PlaybackPipelineLogger(writeEvent = { event ->") &&
                logger.contains("private val writeEvent: (String) -> Unit") &&
                logger.contains("private val elapsedRealtimeMs: () -> Long"))
    }

    @Test
    fun analyzerDecodeLoopDrainsAvailableBuffersAndUsesOneBoundedIdleWait() {
        val root = projectRoot()
        val analyzer = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAudioAnalyzer.kt").readText()
        val decodeLoop = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalyzerDecodeLoop.kt").readText()

        assertTrue("SetAudioAnalyzer remains a small orchestration boundary",
            analyzer.lines().size < 200 &&
                analyzer.contains("SetAnalyzerDecodeLoop.decodeCodecStream"))
        assertTrue("All ready input and output buffers are drained without blocking",
            decodeLoop.contains("dequeueInputBuffer(0L)") &&
                decodeLoop.contains("dequeueOutputBuffer(info, 0L)") &&
                decodeLoop.contains("while (!inputEnded)") &&
                decodeLoop.contains("while (!outputEnded)"))
        assertTrue("An idle pass performs only one bounded blocking wait",
            decodeLoop.contains("if (madeProgress)") &&
                decodeLoop.contains("val blockForInput = !inputEnded && waitForInputNext") &&
                decodeLoop.contains("DEQUEUE_WAIT_TIMEOUT_US = 10_000L"))
        assertTrue("A stalled decoder is aborted by wall time, not an arbitrary poll count",
            decodeLoop.contains("SystemClock.elapsedRealtime()") &&
                decodeLoop.contains("IDLE_TIMEOUT_MS = 5_000L") &&
                !decodeLoop.contains("MAX_IDLE_POLLS"))
    }

    @Test
    fun analysisWorkersThrottleProgressByChangedPercentageAndWallTime() {
        val root = projectRoot()
        val batchWorker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt").readText()
        val singleWorker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisWorker.kt").readText()
        val throttler = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/AnalysisProgressThrottler.kt").readText()

        assertTrue("Both analysis workers use percentage-change throttling",
            batchWorker.contains("progressThrottler.shouldPublish(trackPercent)") &&
                singleWorker.contains("progressThrottler.shouldPublish(percent)"))
        assertTrue("Progress writes are separated by at least 500 ms of monotonic wall time",
            throttler.contains("MIN_INTERVAL_MS = 500L") &&
                throttler.contains("System.nanoTime()"))
    }

    @Test
    fun pcmDecoderFusesPcm16ConversionAndRetainsReusableFallbackBuffers() {
        val root = projectRoot()
        val accumulator = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/LoudnessAccumulator.kt").readText()
        val converter = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalyzerPcmAccumulator.kt").readText()
        val decodeLoop = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalyzerDecodeLoop.kt").readText()

        assertTrue("The accumulator exposes direct PCM16 and interleaved float paths",
            accumulator.contains("fun addInterleavedPcm16(") &&
                accumulator.contains("fun addInterleaved(samples: FloatArray, count: Int)"))
        assertTrue("PCM16 is accumulated directly without an intermediate FloatArray",
            converter.contains("sampleEncoding == PcmSampleEncoding.PCM_16_BIT") &&
                converter.contains("accumulator.addInterleavedPcm16(buffer)"))
        assertTrue("Other PCM formats retain the reusable conversion buffer fallback",
            converter.contains("private var samples = FloatArray(0)") &&
                converter.contains("PcmSampleConverter.convert(buffer, sampleEncoding, samples)") &&
                converter.contains("accumulator.addInterleaved(samples, convertedSamples)"))
        assertTrue("Each decode stream reuses one PCM converter across output buffers",
            decodeLoop.contains("val pcmAccumulator = SetAnalyzerPcmAccumulator()") &&
                decodeLoop.contains("pcmAccumulator.accumulate(output, pcmConfig[0], accumulator)"))
    }


    @Test
    fun pcm16ProfilingSamplesFilterAndEnergyWorkAtSparseFrameIntervals() {
        val root = projectRoot()
        val accumulator = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/LoudnessAccumulator.kt").readText()
        val profiler = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/PcmAccumulationProfiler.kt").readText()
        val decodeLoop = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalyzerDecodeLoop.kt").readText()
        val reporter = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisLogReporter.kt").readText()
        val filter = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/BiquadFilter.kt").readText()
        val analyzer = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAudioAnalyzer.kt").readText()

        assertTrue("API 33+ selects fused filter arithmetic while older Android retains the portable path",
            analyzer.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU") &&
                accumulator.contains("withFusedMultiplyAdd") && filter.contains("Math.fma"))
        assertTrue("PCM16 profiling samples the filter and energy-window stages separately",
            accumulator.contains("pcmProfiler.shouldSample(frameCount)") &&
                accumulator.contains("pcmProfiler.recordFilter") &&
                accumulator.contains("pcmProfiler.recordEnergy"))
        assertTrue("Profiling samples sparsely rather than timing every PCM frame",
            profiler.contains("DEFAULT_SAMPLE_INTERVAL_FRAMES = 4_096L"))
        assertTrue("Decode loop publishes snapshots after PCM buffers",
            decodeLoop.contains("diagnostics.recordPcmProfile(accumulator.pcmProfileSnapshot())"))
        assertTrue("Heartbeat and completion logs expose both sampled timing buckets",
            reporter.contains("pcmFilterSampledUs=") &&
                reporter.contains("pcmEnergySampledUs="))
    }

    @Test
    fun batchAnalysisUiExposesCurrentTrackProgressSeparatelyFromOverallBatchProgress() {
        val root = projectRoot()
        val controller = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisBatchController.kt").readText()
        val worker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt").readText()
        val settings = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt").readText()

        assertTrue("Batch UI state must expose and forward the current track percentage",
            controller.contains("val trackPercent: Int = 0") &&
                controller.contains("KEY_PROGRESS_TRACK_PERCENT") &&
                controller.contains("trackPercent = trackPercent.coerceIn(0, 100)"))
        assertTrue("The worker must publish current-track and overall batch percentages independently",
            worker.contains("KEY_PROGRESS_TRACK_PERCENT to trackPercent") &&
                worker.contains("KEY_PROGRESS_PERCENT to percent"))
        assertTrue("Settings must display current-track progress separately from overall batch progress",
            settings.contains("batchState.trackPercent") &&
                settings.contains("Aktueller Track") &&
                settings.contains("Gesamtfortschritt"))
    }


    @Test
    fun analysisSettingsSectionIsExpandedForImmediateProgressVisibility() {
        val root = projectRoot()
        val settings = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt").readText()
        val analysisSection = settings.substringAfter("title = \"ANALYSE & ANZEIGE\"")
            .substringBefore("LiveVisualizerHeader")

        assertTrue("Analysis settings must be expanded immediately so current-track progress is visible",
            analysisSection.contains("initiallyExpanded = true"))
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
}
