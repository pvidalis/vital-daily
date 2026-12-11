package com.vitalblue.vitaldaily.ui.journal

/** Session state is deliberately never restored from saved instance state. */
internal class JournalLockSession {
    var unlocked: Boolean = false
        private set

    private var stoppedAt: Long? = null

    fun onStart(now: Long, deviceLocked: Boolean) {
        if (deviceLocked || stoppedAt?.let { now - it >= RELOCK_AFTER_MS } == true) {
            lock()
        }
        stoppedAt = null
    }

    fun onStop(now: Long) {
        stoppedAt = now
    }

    fun unlock(now: Long) {
        unlocked = true
        // The system credential screen can temporarily stop the activity.
        if (stoppedAt != null) stoppedAt = now
    }

    fun lock() {
        unlocked = false
    }

    private companion object {
        const val RELOCK_AFTER_MS = 60_000L
    }
}
