package io.github.mrlongnight.gainboy.ui.state

/**
 * Decides whether the persisted queue may be applied during startup.
 * The first DataStore emission is authoritative; a queue chosen in the current session always wins.
 */
internal class SavedQueueRestorePolicy {
    private var resolved = false

    fun shouldRestore(savedUris: List<String>, userSelectedQueue: Boolean): Boolean {
        if (resolved) return false
        resolved = true
        return !userSelectedQueue && savedUris.isNotEmpty()
    }
}
