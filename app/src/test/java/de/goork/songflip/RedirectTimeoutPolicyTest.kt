package de.goork.songflip

import de.goork.songflip.ui.viewmodel.shouldEnterOfflineWaiting
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedirectTimeoutPolicyTest {

    @Test
    fun timeoutWhileOnlineDoesNotTriggerOfflineWaiting() {
        assertFalse(shouldEnterOfflineWaiting(isTimeout = true, hasNetwork = true))
    }

    @Test
    fun timeoutWhileOfflineTriggersOfflineWaiting() {
        assertTrue(shouldEnterOfflineWaiting(isTimeout = true, hasNetwork = false))
    }

    @Test
    fun nonTimeoutDoesNotTriggerOfflineWaiting() {
        assertFalse(shouldEnterOfflineWaiting(isTimeout = false, hasNetwork = false))
        assertFalse(shouldEnterOfflineWaiting(isTimeout = false, hasNetwork = true))
    }
}
