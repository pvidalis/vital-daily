package com.vitalblue.vitaldaily.ui.journal

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalLockSessionTest {
    @Test
    fun newSessionIsLocked() {
        val session = JournalLockSession()
        session.onStart(now = 100, deviceLocked = false)
        assertFalse(session.unlocked)
    }

    @Test
    fun briefSwitchPreservesSessionButSixtySecondsRelocks() {
        val session = JournalLockSession()
        session.unlock(now = 100)
        session.onStop(now = 200)
        session.onStart(now = 60_199, deviceLocked = false)
        assertTrue(session.unlocked)
        session.onStop(now = 70_000)
        session.onStart(now = 130_000, deviceLocked = false)
        assertFalse(session.unlocked)
    }

    @Test
    fun deviceLockOverridesShortBackgroundGracePeriod() {
        val session = JournalLockSession()
        session.unlock(now = 100)
        session.onStop(now = 200)
        session.onStart(now = 201, deviceLocked = true)
        assertFalse(session.unlocked)
    }

    @Test
    fun screenOffInvalidatesWithoutWaitingForBackgroundTimeout() {
        val session = JournalLockSession()
        session.unlock(now = 100)
        session.lock()
        session.onStart(now = 101, deviceLocked = false)
        assertFalse(session.unlocked)
    }

    @Test
    fun slowSystemCredentialPromptDoesNotImmediatelyRelock() {
        val session = JournalLockSession()
        session.onStop(now = 100)
        session.unlock(now = 70_000)
        session.onStart(now = 70_001, deviceLocked = false)
        assertTrue(session.unlocked)
    }
}
