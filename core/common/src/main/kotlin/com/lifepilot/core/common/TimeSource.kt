package com.lifepilot.core.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The one place the app reads the current time. Code that needs "now" takes a [TimeSource]
 * so tests can use a fixed clock, and so a time-zone change is picked up on the next read.
 */
interface TimeSource {
    fun now(): Instant
    fun zone(): ZoneId

    fun zonedNow(): ZonedDateTime = now().atZone(zone())
    fun today(): LocalDate = zonedNow().toLocalDate()
}

class SystemTimeSource : TimeSource {
    override fun now(): Instant = Instant.now()

    // Read every time, never cached: the user may change time zone while the app runs.
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

class FixedTimeSource(
    private val instant: Instant,
    private val zoneId: ZoneId = ZoneId.of("UTC"),
) : TimeSource {
    override fun now(): Instant = instant
    override fun zone(): ZoneId = zoneId
}
