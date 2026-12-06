package io.github.mrlongnight.gainboy.ui.state

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
import io.github.mrlongnight.gainboy.systemboost.SystemBoostPreferences
import io.github.mrlongnight.gainboy.systemboost.SystemBoostService
import io.github.mrlongnight.gainboy.systemboost.SystemBoostServiceCommands
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SystemBoostUiState(
    val enabled: Boolean = false,
    val gainDb: Float = SystemBoostPreferences.DEFAULT_GAIN_DB,
    val status: String = SystemBoostService.STATUS_OFF
)

/** Persists user choices and bridges player state to the isolated global-effect service. */
class SystemBoostController(
    context: Context,
    private val repository: DspPreferencesRepository,
    private val scope: CoroutineScope,
    playerState: StateFlow<PlayerUiState>
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(SystemBoostUiState())
    val state: StateFlow<SystemBoostUiState> = _state.asStateFlow()
    private var serviceRequested = false
    private var lastPlaying = playerState.value.isPlaying

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val serviceStatus = intent?.getStringExtra(SystemBoostService.EXTRA_STATUS)
                ?: SystemBoostService.STATUS_OFF
            serviceRequested = serviceStatus != SystemBoostService.STATUS_OFF
            val displayStatus = if (
                serviceStatus == SystemBoostService.STATUS_OFF && _state.value.enabled
            ) {
                SystemBoostService.STATUS_NOT_ACTIVE
            } else {
                serviceStatus
            }
            _state.update { it.copy(status = displayStatus) }
        }
    }

    init {
        ContextCompat.registerReceiver(
            appContext,
            statusReceiver,
            IntentFilter(SystemBoostService.ACTION_STATUS),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        if (SystemBoostService.isServiceActive) {
            serviceRequested = true
            _state.update { it.copy(status = SystemBoostService.currentStatusSnapshot) }
        }
        scope.launch {
            repository.systemBoostPreferences.collect { preferences ->
                _state.update { current ->
                    val status = when {
                        preferences.enabled &&
                            !serviceRequested &&
                            current.status == SystemBoostService.STATUS_OFF -> {
                            SystemBoostService.STATUS_NOT_ACTIVE
                        }
                        !preferences.enabled && current.status == SystemBoostService.STATUS_NOT_ACTIVE -> {
                            SystemBoostService.STATUS_OFF
                        }
                        else -> current.status
                    }
                    current.copy(
                        enabled = preferences.enabled,
                        gainDb = preferences.gainDb,
                        status = status
                    )
                }
                if (serviceRequested) {
                    SystemBoostServiceCommands.update(appContext, preferences.gainDb, lastPlaying)
                }
            }
        }
        scope.launch {
            playerState.map { it.isPlaying }
                .distinctUntilChanged()
                .collect(::updatePlaybackState)
        }
        scope.coroutineContext[Job]?.invokeOnCompletion {
            runCatching { appContext.unregisterReceiver(statusReceiver) }
        }
    }

    fun setEnabled(enabled: Boolean) {
        val preferences = SystemBoostPreferences(enabled, _state.value.gainDb)
        _state.update {
            it.copy(
                enabled = enabled,
                status = if (enabled) "Wird aktiviert" else SystemBoostService.STATUS_OFF
            )
        }
        scope.launch { repository.updateSystemBoostPreferences(preferences) }
        if (enabled) {
            serviceRequested = true
            if (!SystemBoostServiceCommands.start(appContext, preferences.gainDb, lastPlaying)) {
                serviceRequested = false
                _state.update { it.copy(status = SystemBoostService.STATUS_NOT_ACTIVE) }
            }
        } else {
            serviceRequested = false
            SystemBoostServiceCommands.stop(appContext)
        }
    }

    fun setGainDb(value: Float) {
        val gainDb = (if (value.isFinite()) value else SystemBoostPreferences.DEFAULT_GAIN_DB)
            .coerceIn(0f, 12f)
        val preferences = SystemBoostPreferences(_state.value.enabled, gainDb)
        _state.update { it.copy(gainDb = gainDb) }
        scope.launch { repository.updateSystemBoostPreferences(preferences) }
        if (serviceRequested && !SystemBoostServiceCommands.update(appContext, gainDb, lastPlaying)) {
            serviceRequested = false
            _state.update { it.copy(status = SystemBoostService.STATUS_NOT_ACTIVE) }
        }
    }

    private fun updatePlaybackState(isPlaying: Boolean) {
        if (lastPlaying == isPlaying) return
        lastPlaying = isPlaying
        if (serviceRequested && !SystemBoostServiceCommands.update(appContext, _state.value.gainDb, isPlaying)) {
            serviceRequested = false
            _state.update { it.copy(status = SystemBoostService.STATUS_NOT_ACTIVE) }
        }
    }
}
