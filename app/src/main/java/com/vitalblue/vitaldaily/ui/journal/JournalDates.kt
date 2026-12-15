package com.vitalblue.vitaldaily.ui.journal

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val greek = Locale.forLanguageTag("el-GR")
private val headingFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", greek)
private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/yy", greek)
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", greek)
private val weekdays = listOf("Δευ", "Τρι", "Τετ", "Πεμ", "Παρ", "Σαβ", "Κυρ")

internal fun LocalDate.heading(): String = format(headingFormat).replaceFirstChar { it.titlecase(greek) }

internal fun Long.displayDate(zone: ZoneId, withTime: Boolean = false): String {
    val local = Instant.ofEpochMilli(this).atZone(zone)
    val date = "${weekdays[local.dayOfWeek.value - 1]} ${local.format(dateFormat)}"
    return if (withTime) "$date · ${local.format(clockFormat)}" else date
}
