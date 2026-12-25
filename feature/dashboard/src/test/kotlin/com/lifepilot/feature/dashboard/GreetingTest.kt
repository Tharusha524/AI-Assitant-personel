package com.lifepilot.feature.dashboard

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class GreetingTest {
    @Test
    fun greetingFollowsTimeOfDay() {
        assertEquals(Greeting.NIGHT, greetingFor(LocalTime.of(4, 59)))
        assertEquals(Greeting.MORNING, greetingFor(LocalTime.of(5, 0)))
        assertEquals(Greeting.MORNING, greetingFor(LocalTime.of(11, 59)))
        assertEquals(Greeting.AFTERNOON, greetingFor(LocalTime.of(12, 0)))
        assertEquals(Greeting.EVENING, greetingFor(LocalTime.of(17, 0)))
        assertEquals(Greeting.NIGHT, greetingFor(LocalTime.of(22, 0)))
        assertEquals(Greeting.NIGHT, greetingFor(LocalTime.MIDNIGHT))
    }
}
