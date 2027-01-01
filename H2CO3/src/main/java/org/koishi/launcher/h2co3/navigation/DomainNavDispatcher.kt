package org.koishi.launcher.h2co3.navigation

/**
 * Serializes non-composable navigation requests from Java/Kotlin callbacks so
 * they never run before a domain NavHost is ready (and never get dropped while a
 * tab is outside composition). Pure Kotlin, unit-testable on the JVM.
 *
 * All methods must be called on the main thread (callers crossing threads post
 * to the main handler first, matching previous Compose state mutation rules).
 */
class DomainNavDispatcher {

    private val pending = ArrayDeque<() -> Unit>()

    var isReady: Boolean = false
        private set

    fun dispatch(action: () -> Unit) {
        if (isReady) {
            action()
        } else {
            pending.addLast(action)
        }
    }

    /**
     * Marks the NavHost graph ready and flushes queued actions in FIFO order.
     * Actions enqueued during flush execute immediately after preceding ones.
     */
    fun markReady() {
        isReady = true
        while (pending.isNotEmpty()) {
            val next = pending.removeFirst()
            next()
        }
    }

    fun markNotReady() {
        isReady = false
    }

    fun clearPending() {
        pending.clear()
    }

    val pendingCount: Int
        get() = pending.size
}
