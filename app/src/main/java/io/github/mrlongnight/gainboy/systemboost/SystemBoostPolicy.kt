package io.github.mrlongnight.gainboy.systemboost

object SystemBoostPolicy {
    fun shouldBoost(
        enabled: Boolean,
        headphonesConnected: Boolean,
        gainBoyPlaying: Boolean
    ): Boolean = enabled && headphonesConnected && !gainBoyPlaying
}
