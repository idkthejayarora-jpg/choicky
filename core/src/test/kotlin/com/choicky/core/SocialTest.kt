package com.choicky.core

import com.choicky.core.social.Answer
import com.choicky.core.social.Cities
import com.choicky.core.social.Gender
import com.choicky.core.social.Hobbies
import com.choicky.core.social.Intent
import com.choicky.core.social.LikeTarget
import com.choicky.core.social.Matching
import com.choicky.core.social.PlanInput
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Prompts
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.Seeker
import com.choicky.core.social.problems
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SocialTest {
    private val today = LocalDate.of(2026, 12, 5)

    private fun input(
        birth: String = "1998-04-12",
        intent: Intent = Intent.FRIENDS,
        gender: Gender? = null,
        into: List<Gender> = emptyList(),
        hobbies: List<String> = listOf("running", "books", "pottery"),
    ) = ProfileInput("Arjun", birth, "bengaluru", intent, gender, into, hobbies, listOf(Answer("host", "Sunday 7am run")))

    @Test
    fun catalogue_has_eight_unique_hobbies_per_stat() {
        assertEquals(48, Hobbies.all.size)
        assertEquals(Hobbies.all.size, Hobbies.all.map { it.id }.toSet().size)
        Stat.entries.forEach { assertEquals(8, Hobbies.of(it).size, "hobbies for $it") }
        assertEquals(Prompts.all.size, Prompts.all.map { it.id }.toSet().size)
        assertEquals(Cities.all.size, Cities.all.map { it.id }.toSet().size)
    }

    @Test
    fun compatibility_is_symmetric_for_every_combination() {
        val genders = listOf(null) + Gender.entries
        val prefs = listOf(emptySet(), setOf(Gender.WOMAN), setOf(Gender.MAN), Gender.entries.toSet())
        val seekers = Intent.entries.flatMap { i -> genders.flatMap { g -> prefs.map { p -> Seeker(i, g, p) } } }
        for (a in seekers) for (b in seekers) {
            assertEquals(Matching.compatible(a, b), Matching.compatible(b, a), "$a vs $b")
        }
    }

    @Test
    fun friends_never_see_dating_only_and_dating_needs_mutual_fit() {
        val friend = Seeker(Intent.FRIENDS, null, emptySet())
        val womanIntoMen = Seeker(Intent.DATING, Gender.WOMAN, setOf(Gender.MAN))
        val manIntoWomen = Seeker(Intent.DATING, Gender.MAN, setOf(Gender.WOMAN))
        val manIntoMen = Seeker(Intent.DATING, Gender.MAN, setOf(Gender.MAN))
        val openMan = Seeker(Intent.BOTH, Gender.MAN, setOf(Gender.MAN))
        assertFalse(Matching.compatible(friend, womanIntoMen))
        assertTrue(Matching.compatible(womanIntoMen, manIntoWomen))
        assertFalse(Matching.compatible(womanIntoMen, manIntoMen))
        assertTrue(Matching.compatible(friend, openMan), "open-to-both meets friends")
        assertFalse(Matching.compatible(womanIntoMen, openMan), "his preference doesn't include her")
    }

    @Test
    fun profile_rules_enforce_adults_and_dating_fields() {
        assertEquals(emptyList(), input().problems(today))
        assertTrue(input(birth = "2009-01-01").problems(today).any { "18" in it })
        assertTrue(input(birth = "2008-12-06").problems(today).isNotEmpty(), "17 the day before an 18th birthday")
        assertEquals(emptyList(), input(birth = "2008-12-05").problems(today), "18 on the birthday")
        assertTrue(input(intent = Intent.DATING).problems(today).size == 2)
        assertEquals(emptyList(), input(intent = Intent.DATING, gender = Gender.MAN, into = listOf(Gender.WOMAN)).problems(today))
        assertTrue(input(hobbies = listOf("running", "books")).problems(today).isNotEmpty())
        assertTrue(input(hobbies = listOf("running", "books", "doomscrolling")).problems(today).isNotEmpty())
    }

    @Test
    fun plan_rules() {
        val now = Instant.parse("2026-12-05T10:00:00Z")
        val ok = PlanInput("bouldering", "Saturday bouldering", now.plus(Duration.ofDays(1)).toString(), "Indiranagar", "Boulder Box", 6)
        assertEquals(emptyList(), ok.problems(now))
        assertTrue(ok.copy(startsAt = now.minusSeconds(60).toString()).problems(now).isNotEmpty())
        assertTrue(ok.copy(startsAt = now.plus(Duration.ofDays(61)).toString()).problems(now).isNotEmpty())
        assertTrue(ok.copy(capacity = 1).problems(now).isNotEmpty())
        assertTrue(ok.copy(hobby = "nope").problems(now).isNotEmpty())
    }

    @Test
    fun like_targets_must_exist_on_the_profile() {
        val p = PublicProfile("u1", "Meera", 27, "bengaluru", Intent.FRIENDS, null, listOf("pottery"), listOf(Answer("made", "A wonky mug")))
        assertTrue(LikeTarget.valid(LikeTarget.hobby("pottery"), p))
        assertTrue(LikeTarget.valid(LikeTarget.answer("made"), p))
        assertFalse(LikeTarget.valid(LikeTarget.hobby("chess"), p))
        assertFalse(LikeTarget.valid("photo:1", p))
        assertEquals("Pottery", LikeTarget.label("hobby:pottery"))
    }
}
