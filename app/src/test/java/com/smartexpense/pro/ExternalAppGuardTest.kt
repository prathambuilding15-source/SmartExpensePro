package com.smartexpense.pro

import com.smartexpense.pro.ui.ExternalAppGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalAppGuardTest {
    @Test fun staysSignedInOnceAfterPickerWithinLimit() {
        ExternalAppGuard.begin(now = 1_000)
        assertTrue(ExternalAppGuard.consume(now = 1_000 + 5 * 60_000)) // 5 minutes choosing a Drive account
        assertFalse(ExternalAppGuard.consume(now = 1_000 + 5 * 60_000)) // only once
    }
    @Test fun expiresAfterLimit() {
        ExternalAppGuard.begin(now = 0)
        assertFalse(ExternalAppGuard.consume(now = ExternalAppGuard.MAX_MS + 1))
    }
    @Test fun noPickerNoBypass() = assertFalse(ExternalAppGuard.consume(now = 10))
}
