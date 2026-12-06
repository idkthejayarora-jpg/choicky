package com.choicky.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Injected time source so every rule is testable and timezone-correct. */
data class Clock(val nowMillis: Long, val zone: ZoneId = ZoneId.systemDefault()) {
    val dateTime: LocalDateTime get() = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDateTime()
    val date: LocalDate get() = dateTime.toLocalDate()
    val iso: String get() = date.toString()
    val hour: Int get() = dateTime.hour

    fun startOfDay(day: LocalDate = date): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()

    companion object {
        fun now(): Clock = Clock(System.currentTimeMillis())
    }
}
