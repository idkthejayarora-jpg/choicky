package com.choicky.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Injected time source so every rule is testable and timezone-correct. */
data class Clock(val nowMillis: Long, val zone: ZoneId = ZoneId.systemDefault()) {
    val dateTime: LocalDateTime get() = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDateTime()
    val date: LocalDate get() = dateTime.toLocalDate()
    val iso: String get() = date.toString()
    val hour: Int get() = dateTime.hour
    val weekStart: LocalDate get() = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weekStartIso: String get() = weekStart.toString()

    fun startOfDay(day: LocalDate = date): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()
    fun endOfDay(day: LocalDate = date): Long = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    companion object {
        fun now(): Clock = Clock(System.currentTimeMillis())
    }
}
