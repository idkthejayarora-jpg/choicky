package com.choicky.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * The arithmetic of a clock set by hand. Once round is twelve hours, so a degree is two minutes,
 * and turning past twelve goes on into the other half of the day. Times are minutes from midnight.
 */
object ClockFace {
    private const val HALF = 12 * 60

    /** Degrees clockwise from twelve, 0 to 360, of a point [x] to the right of the middle and [y] below it. */
    fun angle(x: Float, y: Float): Float = ((atan2(x, -y) * 180f / PI.toFloat()) + 360f) % 360f

    /** The shorter way round from one angle to another: -180 to 180, clockwise positive. */
    fun turn(from: Float, to: Float): Float = (((to - from) % 360f) + 540f) % 360f - 180f

    /** The nearest whole [step], kept between [from] and [to]. */
    fun snap(minutes: Float, step: Int, from: Int, to: Int): Int = ((minutes / step).roundToInt() * step).coerceIn(from, to)

    /**
     * The time a tap at [angle] means. It's in the half of the day that's [showing], unless only
     * the other half is allowed; if neither is, it's the nearest time that is.
     */
    fun tapped(angle: Float, showing: Int, step: Int, from: Int, to: Int): Int {
        val onFace = (angle * 2f / step).roundToInt() * step % HALF
        val here = showing / HALF * HALF + onFace
        if (here in from..to) return here
        val there = other(here)
        return if (there in from..to) there else if (abs(here - from) <= abs(here - to)) from else to
    }

    /** The same place on the face in the other half of the day, or null where that isn't allowed. */
    fun otherHalf(minutes: Int, from: Int, to: Int): Int? = other(minutes).takeIf { it in from..to }

    private fun other(minutes: Int) = if (minutes >= HALF) minutes - HALF else minutes + HALF

    /** Whether any of the hour at [hour] (0 to 11 on the face), in the half of the day [showing], can be chosen. */
    fun open(hour: Int, showing: Int, from: Int, to: Int): Boolean {
        val start = showing / HALF * HALF + hour * 60
        return start + 59 >= from && start <= to
    }

    /** Of the [lengths] on offer, the one [minutes] round the hour is nearest. Right at the start it's the whole hour. */
    fun length(minutes: Float, lengths: List<Int>): Int {
        val round = if (minutes < lengths.first() / 2f) minutes + 60f else minutes
        return lengths.minBy { abs(it - round) }
    }
}
