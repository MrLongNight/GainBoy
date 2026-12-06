package io.github.mrlongnight.gainboy.systemboost

data class SystemBoostPreferences(
    val enabled: Boolean = false,
    val gainDb: Float = DEFAULT_GAIN_DB
) {
    companion object {
        const val DEFAULT_GAIN_DB = 6f
    }
}
