package com.example

import com.example.service.AiQuotaCooldown
import com.example.service.DEFAULT_QUOTA_COOLDOWN_SECONDS
import com.example.service.formatQuotaCooldownMessage
import com.example.service.parseRetryAfterSeconds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AiQuotaCooldownTest {

    @Before
    fun setUp() {
        AiQuotaCooldown.clear()
    }

    @After
    fun tearDown() {
        AiQuotaCooldown.clear()
    }

    @Test
    fun `parseRetryAfterSeconds extracts integer and fractional seconds and clamps bounds`() {
        assertEquals(42L, parseRetryAfterSeconds("HTTP 429 Retry-After: 42"))
        assertEquals(13L, parseRetryAfterSeconds("Please retry in 12.3s"))
        assertEquals(5L, parseRetryAfterSeconds("retry_after=1s"))
        assertEquals(600L, parseRetryAfterSeconds("Retry-After: 3600"))
        assertNull(parseRetryAfterSeconds("RESOURCE_EXHAUSTED quota exceeded"))
        assertNull(parseRetryAfterSeconds(null))
    }

    @Test
    fun `activateFromError falls back to default 60s when Retry-After missing`() {
        val now = 1_000_000L
        val seconds = AiQuotaCooldown.activateFromError("429 RESOURCE_EXHAUSTED", nowMs = now)
        assertEquals(DEFAULT_QUOTA_COOLDOWN_SECONDS.toInt(), seconds)
        assertTrue(AiQuotaCooldown.isCoolingDown(nowMs = now))
        assertEquals(60, AiQuotaCooldown.remainingSeconds(nowMs = now))
        assertEquals(30, AiQuotaCooldown.remainingSeconds(nowMs = now + 30_000L))
        assertFalse(AiQuotaCooldown.isCoolingDown(nowMs = now + 60_000L))
        assertEquals(0, AiQuotaCooldown.remainingSeconds(nowMs = now + 60_000L))
    }

    @Test
    fun `activateFromError honors Retry-After and keeps longer active cooldown`() {
        val now = 2_000_000L
        val first = AiQuotaCooldown.activateFromError("429 Retry-After: 90s", nowMs = now)
        assertEquals(90, first)

        // Shorter subsequent error must not shrink the already active cooldown
        val second = AiQuotaCooldown.activateFromError("429 Retry-After: 15", nowMs = now + 5_000L)
        assertEquals(85, second)

        AiQuotaCooldown.clear()
        assertFalse(AiQuotaCooldown.isCoolingDown(nowMs = now))
        assertEquals(0, AiQuotaCooldown.remainingSeconds(nowMs = now))
    }

    @Test
    fun `formatQuotaCooldownMessage formats Polish fallback banner with countdown`() {
        assertEquals(
            "Chmura AI chwilowo zajęta — działa lokalny odczyt (45 s)",
            formatQuotaCooldownMessage(45)
        )
        assertEquals(
            "Chmura AI chwilowo zajęta — działa lokalny odczyt (1 s)",
            formatQuotaCooldownMessage(0)
        )
    }
}
