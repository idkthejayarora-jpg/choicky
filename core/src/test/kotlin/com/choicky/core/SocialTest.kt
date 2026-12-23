package com.choicky.core

import com.choicky.core.social.Accounts
import com.choicky.core.social.Answer
import com.choicky.core.social.Attendance
import com.choicky.core.social.Cities
import com.choicky.core.social.Credit
import com.choicky.core.social.Discovery
import com.choicky.core.social.Filters
import com.choicky.core.social.Gender
import com.choicky.core.social.Geo
import com.choicky.core.social.Hobbies
import com.choicky.core.social.LookingFor
import com.choicky.core.social.PairFacts
import com.choicky.core.social.Person
import com.choicky.core.social.PlanInput
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Prompts
import com.choicky.core.social.Religion
import com.choicky.core.social.Tie
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.discoverMissing
import com.choicky.core.social.problems
import com.choicky.core.social.readyForDiscover
import com.choicky.core.social.startingAt
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SocialTest {
    private val today = LocalDate.of(2026, 12, 7)
    private val pune = Cities["pune"]!!
    private val now = 1_800_000_000_000L

    private fun input(
        birth: String = "1998-04-12",
        hobbies: List<String> = listOf("running", "chess", "books", "pottery", "cooking"),
        answers: List<Answer> = Prompts.all.take(3).map { Answer(it.id, "Something true") },
    ) = ProfileInput("Aarav", birth, Gender.MAN, LookingFor.RELATIONSHIP, null, "pune", hobbies, answers)

    private fun person(
        id: String,
        gender: Gender = Gender.WOMAN,
        age: Int = 27,
        looking: LookingFor = LookingFor.RELATIONSHIP,
        hobbies: List<String> = listOf("running"),
        filters: Filters = Filters(genders = listOf(Gender.MAN)),
        religion: Religion? = null,
        km: Double = 0.0,
        answers: List<Answer> = emptyList(),
        idleHours: Int = 1,
        credit: Double = Credit.NEUTRAL,
    ) = Person(
        id, age, gender, looking, religion, "pune",
        // About 1 km per 0.009 degrees of latitude.
        pune.lat + km * 0.009, pune.lng, hobbies, answers, filters, now - idleHours * 3_600_000L, credit,
    )

    private val viewer = person(
        "me", gender = Gender.MAN, age = 28,
        hobbies = listOf("bouldering", "pottery", "chess", "cafe_hopping", "books"),
        filters = Filters(genders = listOf(Gender.WOMAN), ageMin = 22, ageMax = 34),
    )

    @Test
    fun catalogue_has_unique_hobbies_and_enough_in_each_category() {
        assertEquals(52, Hobbies.all.map { it.id }.toSet().size)
        Stat.entries.forEach { assertTrue(Hobbies.of(it).size in 8..10, it.name) }
    }

    @Test
    fun profile_needs_an_adult_and_three_hobbies() {
        assertTrue(input().problems(today).isEmpty())
        assertTrue(input(birth = "2010-01-01").problems(today).any { "18" in it })
        assertTrue(input(hobbies = listOf("running", "chess")).problems(today).any { "at least 3" in it })
        assertTrue(input(hobbies = listOf("running", "chess", "books")).problems(today).none { "hobbies" in it }, "three is enough to start")
        assertTrue(input(answers = Prompts.all.take(4).map { Answer(it.id, "x") }).problems(today).any { "at most 3" in it })
        val repeated = List(3) { Answer("host", "x") }
        assertTrue(input(answers = repeated).problems(today).any { "once" in it })
    }

    @Test
    fun discover_needs_looking_for_three_answers_and_four_photos() {
        val short = ProfileInput("Aarav", "1998-04-12", Gender.MAN, null, null, "pune", listOf("running", "chess", "books"), emptyList())
        assertTrue(short.problems(today).isEmpty(), "a short profile is a valid profile")
        assertEquals(3, short.discoverMissing(photos = 0).size)
        assertFalse(short.readyForDiscover(photos = 6))
        assertTrue(input().readyForDiscover(photos = SocialLimits.PHOTOS_MIN))
        assertFalse(input().readyForDiscover(photos = SocialLimits.PHOTOS_MIN - 1))
        assertFalse(input(answers = Prompts.all.take(2).map { Answer(it.id, "x") }).readyForDiscover(photos = 6))
    }

    @Test
    fun accounts_check_email_and_password() {
        assertNull(Accounts.emailProblem(" Someone@Example.com "))
        assertEquals("someone@example.com", Accounts.normalizeEmail(" Someone@Example.com "))
        assertNotNull(Accounts.emailProblem("not-an-email"))
        assertNotNull(Accounts.passwordProblem("short"))
        assertNotNull(Accounts.passwordProblem("password123"))
        assertNotNull(Accounts.passwordProblem("aaaaaaaaaa"))
        assertNull(Accounts.passwordProblem("bouldering at 7"))
    }

    @Test
    fun filters_must_be_sane_and_start_near_your_age() {
        assertTrue(Filters().problems().isEmpty())
        assertFalse(Filters(genders = emptyList()).problems().isEmpty())
        assertFalse(Filters(ageMin = 40, ageMax = 30).problems().isEmpty())
        assertFalse(Filters(maxKm = 7).problems().isEmpty())
        val f = Filters.startingAt(20, listOf(Gender.WOMAN))
        assertEquals(18, f.ageMin)
        assertEquals(28, f.ageMax)
    }

    @Test
    fun visibility_is_symmetric_and_every_filter_works_both_ways() {
        val her = person("her", filters = Filters(genders = listOf(Gender.MAN), ageMin = 25, ageMax = 32))
        assertTrue(Discovery.mutual(viewer, her))
        assertTrue(Discovery.mutual(her, viewer))
        // She only wants women: neither sees the other.
        val notMe = her.copy(filters = her.filters.copy(genders = listOf(Gender.WOMAN)))
        assertFalse(Discovery.mutual(viewer, notMe))
        assertFalse(Discovery.mutual(notMe, viewer))
        // Too young for her filter.
        assertFalse(Discovery.mutual(viewer.copy(age = 24), her))
        // Outside his distance filter.
        val near = viewer.copy(filters = viewer.filters.copy(maxKm = 5))
        assertTrue(Discovery.mutual(near, her.copy(lat = pune.lat + 4 * 0.009)))
        assertFalse(Discovery.mutual(near, her.copy(lat = pune.lat + 9 * 0.009)))
        // A religion filter excludes people who didn't answer.
        val hindusOnly = her.copy(filters = her.filters.copy(religions = listOf(Religion.HINDU)))
        assertFalse(Discovery.mutual(viewer, hindusOnly))
        assertTrue(Discovery.mutual(viewer.copy(religion = Religion.HINDU), hindusOnly))
        // Different city.
        assertFalse(Discovery.mutual(viewer, her.copy(city = "mumbai")))
    }

    @Test
    fun friends_and_dating_only_never_meet_but_open_meets_both() {
        val friends = person("f", looking = LookingFor.FRIENDS)
        val casual = viewer.copy(lookingFor = LookingFor.CASUAL)
        assertFalse(Discovery.mutual(casual, friends))
        assertTrue(Discovery.mutual(casual.copy(lookingFor = LookingFor.NOT_SURE), friends))
        assertTrue(Discovery.mutual(casual, person("c", looking = LookingFor.RELATIONSHIP)))
    }

    @Test
    fun rare_shared_hobbies_outrank_common_ones() {
        // Everyone likes cafés; only one person also does pottery.
        val cafe = person("cafe", hobbies = listOf("cafe_hopping", "running"))
        val potter = person("potter", hobbies = listOf("pottery", "running"))
        val crowd = (1..6).map { person("c$it", hobbies = listOf("cafe_hopping"), filters = Filters(genders = listOf(Gender.WOMAN))) }
        val ranked = Discovery.rank(viewer, listOf(cafe, potter) + crowd, now)
        assertEquals(listOf("potter", "cafe"), ranked.map { it.person.id })
        assertEquals(listOf("pottery"), ranked.first().shared)
    }

    @Test
    fun a_like_lifts_someone_and_prompts_mentioning_your_hobbies_count() {
        val a = person("a", hobbies = listOf("chess", "books"))
        val b = person("b", hobbies = listOf("running"), answers = listOf(Answer("host", "Bouldering at the old mill, then chai")))
        val plain = Discovery.rank(viewer, listOf(a, b), now)
        assertEquals("a", plain.first().person.id)
        val liked = Discovery.rank(viewer, listOf(a, b), now) { if (it.id == "b") PairFacts(likedViewer = true) else PairFacts() }
        assertEquals("b", liked.first().person.id)
        assertEquals(1, Discovery.mentions(b.answers, viewer.hobbies.toSet()))
    }

    @Test
    fun nearness_and_recent_activity_break_ties() {
        val near = person("near", km = 1.0, hobbies = listOf("chess"))
        val far = person("far", km = 20.0, hobbies = listOf("chess"))
        // A month idle is probably gone: someone active further away comes first.
        val idle = person("idle", km = 1.0, hobbies = listOf("chess"), idleHours = 24 * 30)
        assertEquals(listOf("near", "far", "idle"), Discovery.rank(viewer, listOf(far, idle, near), now).map { it.person.id })
    }

    @Test
    fun distances_are_rounded_for_privacy() {
        assertEquals(18.52, Geo.coarse(18.5204))
        val km = Geo.km(pune.lat, pune.lng, Cities["mumbai"]!!.lat, Cities["mumbai"]!!.lng)
        assertTrue(km in 115.0..125.0, "$km")
        assertEquals("Under 1 km away", Geo.label(0.4))
        assertEquals("12 km away", Geo.label(11.6))
    }

    @Test
    fun plan_rules() {
        val now = Instant.parse("2026-12-07T10:00:00Z")
        val ok = PlanInput("bouldering", "Sunday bouldering", "2026-12-13T04:00:00Z", "Baner", "The Wall", 6)
        assertTrue(ok.problems(now).isEmpty())
        assertFalse(ok.copy(startsAt = "2026-12-01T04:00:00Z").problems(now).isEmpty())
        assertFalse(ok.copy(capacity = 1).problems(now).isEmpty())
        assertFalse(ok.copy(hobby = "nope").problems(now).isEmpty())
    }

    @Test
    fun attendance_needs_vouches_from_people_who_were_there() {
        val members = setOf("host", "a", "b", "c", "ghost")
        // Everyone who came ticks everyone they saw. The ghost didn't come but ticks a friend who also skipped.
        val came = listOf("host", "a", "b", "c")
        val honest = came.flatMap { v -> came.filter { it != v }.map { v to it } }
        val out = Attendance.settle(members + "friend", honest + ("ghost" to "friend") + ("friend" to "ghost"))
        assertEquals(came.toSet(), out.verified)
        assertEquals(4, out.voters)
        assertEquals(0, out.seenBy["ghost"] ?: 0, "a vouch from someone nobody saw doesn't count")

        // Five members need two vouches each, so one friend alone can't vouch a no-show in.
        val one = Attendance.settle(members, honest + ("a" to "ghost"))
        assertFalse("ghost" in one.verified)
        assertEquals(1, one.seenBy["ghost"])

        // Three or fewer need one vouch; self-vouches never count.
        assertEquals(setOf("x", "y"), Attendance.settle(setOf("x", "y", "z"), listOf("x" to "y", "y" to "x", "z" to "z")).verified)
        assertEquals(emptySet(), Attendance.settle(members, emptyList()).verified)
    }

    @Test
    fun credit_is_bounded_neutral_at_the_start_and_fades() {
        assertEquals(50.0, Credit.score(0.0))
        assertTrue(Credit.score(10_000.0) <= 100.0 && Credit.score(-10_000.0) >= 0.0)
        // One plan lifts a little; a weekly habit lifts a lot; one no-show costs more than one plan earns.
        val weekly = (0 until 52).sumOf { Credit.ATTENDED * Credit.decay(it * 7.0) }
        assertTrue(Credit.score(Credit.ATTENDED) in 53.0..55.0, "${Credit.score(Credit.ATTENDED)}")
        assertTrue(Credit.score(weekly) in 85.0..92.0, "${Credit.score(weekly)}")
        assertTrue(Credit.score(Credit.NO_SHOW) < 50 - (Credit.score(Credit.ATTENDED) - 50))
        assertEquals(0.5, Credit.decay(Credit.HALF_LIFE_DAYS), 1e-9)
        assertEquals(0.0, Credit.groupWeight(2))
        assertEquals(1.0, Credit.groupWeight(8))
        assertEquals(1.0, Credit.novelty(4, 0))
        assertEquals(0.5, Credit.novelty(4, 4))
        assertEquals(0.2, Credit.breadth(2), 1e-9, "a ring of three never gets far")
        assertEquals(1.0, Credit.breadth(40))
    }

    @Test
    fun meeting_at_a_plan_and_turning_up_move_people_up() {
        val a = person("a", hobbies = listOf("chess", "books", "pottery"))
        val b = person("b", hobbies = listOf("chess"))
        assertEquals("a", Discovery.rank(viewer, listOf(a, b), now).first().person.id)
        // Having met at a plan outweighs two more hobbies in common; merely going to the same one doesn't.
        val met = Discovery.rank(viewer, listOf(a, b), now) { if (it.id == "b") PairFacts(tie = Tie.MET) else PairFacts() }
        assertEquals("b", met.first().person.id)
        val going = Discovery.rank(viewer, listOf(a, b), now) { if (it.id == "b") PairFacts(tie = Tie.GOING) else PairFacts() }
        assertEquals("a", going.first().person.id)

        // Two people alike in every way: the one who turns up comes first, and by more for a viewer who turns up too.
        val reliable = person("reliable", hobbies = listOf("chess"), credit = 90.0)
        val flaky = person("flaky", hobbies = listOf("chess"), credit = 35.0)
        val forNewcomer = Discovery.rank(viewer, listOf(flaky, reliable), now)
        assertEquals(listOf("reliable", "flaky"), forNewcomer.map { it.person.id })
        val forRegular = Discovery.rank(viewer.copy(credit = 90.0), listOf(flaky, reliable), now)
        val gap = { r: List<com.choicky.core.social.Ranked> -> r[0].score - r[1].score }
        assertTrue(gap(forRegular) > gap(forNewcomer))
        // Credit scales what two people have in common; it can't make up for having nothing.
        val stranger = person("stranger", hobbies = listOf("running"), credit = 100.0)
        assertEquals("b", Discovery.rank(viewer.copy(credit = 100.0), listOf(stranger, b), now).first().person.id)
        assertEquals(1.0, Credit.multiplier(Credit.NEUTRAL, Credit.NEUTRAL))
        assertEquals(1.5, Credit.multiplier(100.0, 100.0))
        assertEquals(0.5, Credit.multiplier(100.0, 0.0))
    }
}
