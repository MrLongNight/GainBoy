package io.github.mrlongnight.gainboy.ui.state

internal data class PendingAnalysisBannerMemory(
    val lastCount: Int? = null,
    val dismissedCount: Int? = null
)

internal object PendingAnalysisBannerPolicy {
    fun onCount(memory: PendingAnalysisBannerMemory, count: Int): PendingAnalysisBannerMemory =
        if (memory.lastCount == count) memory else memory.copy(lastCount = count, dismissedCount = null)

    fun dismiss(memory: PendingAnalysisBannerMemory): PendingAnalysisBannerMemory =
        memory.copy(dismissedCount = memory.lastCount)

    fun visibleCount(memory: PendingAnalysisBannerMemory): Int? =
        memory.lastCount?.takeIf { it > 0 && it != memory.dismissedCount }
}
