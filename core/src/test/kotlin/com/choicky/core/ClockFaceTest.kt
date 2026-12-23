package com.choicky.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClockFaceTest {
    private fun at(h: Int, m: Int = 0) = h * 60 + m
    private val last = at(23, 45)

    @Test
    fun angles_run_clockwise_from_twelve() {
        assertEquals(0f, ClockFace.angle(0f, -10f), 0.01f)
        assertEquals(90f, ClockFace.angle(10f, 0f), 0.01f)
        assertEquals(180f, ClockFace.angle(0f, 10f), 0.01f)
        assertEquals(270f, ClockFace.angle(-10f, 0f), 0.01f)
    }

    @Test
    fun a_turn_takes_the_short_way_over_twelve() {
        assertEquals(20f, ClockFace.turn(350f, 10f), 0.01f)
        assertEquals(-20f, ClockFace.turn(10f, 350f), 0.01f)
        assertEquals(-20f, ClockFace.turn(730f, 350f), 0.01f)
    }

    @Test
    fun winding_past_twelve_goes_on_into_the_afternoon() {
        // From 11:30 am, a finger moving an hour's worth clockwise, in small steps.
        var raw = at(11, 30).toFloat()
        var angle = 345f
        repeat(30) {
            val next = (angle + 1f) % 360f
            raw += ClockFace.turn(angle, next) * 2f
            angle = next
        }
        assertEquals(at(12, 30), ClockFace.snap(raw, 15, 0, last))
    }

    @Test
    fun a_tap_stays_in_the_half_of_the_day_showing() {
        assertEquals(at(15), ClockFace.tapped(90f, at(18, 30), 15, 0, last))
        assertEquals(at(3), ClockFace.tapped(90f, at(9), 15, 0, last))
        assertEquals(at(12), ClockFace.tapped(359f, at(18, 30), 15, 0, last), "just before twelve is twelve, not one in the morning")
        assertEquals(at(18, 15), ClockFace.tapped(187f, at(18, 30), 15, 0, last))
    }

    @Test
    fun a_tap_never_lands_outside_whats_allowed() {
        // Today, from five in the afternoon.
        val from = at(17)
        assertEquals(at(21), ClockFace.tapped(270f, at(18), 15, from, last))
        assertEquals(from, ClockFace.tapped(120f, at(18), 15, from, last), "four has gone, both of them")
        // Trains run from six to half past nine at night: seven in the morning, shown at night, is seven at night.
        assertEquals(at(19), ClockFace.tapped(210f, at(20), 30, at(6), at(21, 30)))
        assertEquals(at(11), ClockFace.tapped(330f, at(20), 30, at(6), at(21, 30)), "eleven at night isn't offered, so it's the morning")
        for (showing in listOf(at(6), at(12), at(21))) for (a in 0 until 360) {
            assertTrue(ClockFace.tapped(a.toFloat(), showing, 15, at(6), at(21, 45)) in at(6)..at(21, 45))
        }
    }

    @Test
    fun the_other_half_of_the_day_is_offered_only_when_it_can_be_had() {
        assertEquals(at(18, 30), ClockFace.otherHalf(at(6, 30), 0, last))
        assertEquals(at(0, 15), ClockFace.otherHalf(at(12, 15), 0, last))
        assertNull(ClockFace.otherHalf(at(17), at(16), last))
    }

    @Test
    fun hours_that_have_gone_are_shown_as_gone() {
        assertFalse(ClockFace.open(3, at(18), at(17), last))
        assertTrue(ClockFace.open(5, at(18), at(17, 45), last), "some of five o'clock is left")
        assertTrue(ClockFace.open(9, at(9), at(6), at(21)))
        assertFalse(ClockFace.open(10, at(18), at(6), at(21, 45)))
    }

    @Test
    fun a_length_is_the_nearest_on_offer_and_the_full_circle_is_the_hour() {
        val offer = listOf(15, 30, 45, 60)
        assertEquals(15, ClockFace.length(12f, offer))
        assertEquals(30, ClockFace.length(33f, offer))
        assertEquals(60, ClockFace.length(58f, offer))
        assertEquals(60, ClockFace.length(2f, offer))
    }
}
