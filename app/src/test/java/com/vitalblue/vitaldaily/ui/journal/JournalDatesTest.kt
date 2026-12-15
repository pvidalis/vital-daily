package com.vitalblue.vitaldaily.ui.journal

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class JournalDatesTest {
    @Test
    fun greekHeadingAndShortDateOnlyIncludeClockWhenRequested() {
        val date = LocalDate.of(2026, 12, 15)
        val zone = ZoneId.of("Europe/Athens")
        val time = date.atTime(0, 5).atZone(zone).toInstant().toEpochMilli()
        assertEquals("Τρίτη, 15 Δεκεμβρίου 2026", date.heading())
        assertEquals("Τρι 15/12/26", time.displayDate(zone))
        assertEquals("Τρι 15/12/26 · 00:05", time.displayDate(zone, withTime = true))
        assertEquals("Δευ 14/12/26", time.displayDate(ZoneOffset.UTC))
    }
}
