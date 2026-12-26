package com.lifepilot.feature.focus

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration

class CountdownTextTest {
    @Test
    fun roundsUpSoZeroShowsOnlyAtTheEnd() {
        assertEquals("25:00", countdownText(Duration.ofMinutes(25)))
        assertEquals("00:01", countdownText(Duration.ofMillis(1)))
        assertEquals("00:00", countdownText(Duration.ZERO))
        assertEquals("01:30", countdownText(Duration.ofSeconds(90)))
    }

    @Test
    fun hoursAppearForLongSessions() {
        assertEquals("1:30:00", countdownText(Duration.ofMinutes(90)))
        assertEquals("59:59", countdownText(Duration.ofSeconds(3599)))
    }
}
