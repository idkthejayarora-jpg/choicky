package com.choicky.core

import com.choicky.core.social.Answer
import com.choicky.core.social.Discovery
import com.choicky.core.social.Filters
import com.choicky.core.social.Gender
import com.choicky.core.social.LookingFor
import com.choicky.core.social.PairFacts
import com.choicky.core.social.Person
import com.choicky.core.social.PlanCandidate
import com.choicky.core.social.PlanPicks
import com.choicky.core.social.Ranked
import com.choicky.core.social.Sparks
import com.choicky.core.social.Tie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Plan picks, sparks and how the deck is dealt. */
class PicksTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val day = 24 * hour

    private fun plan(id: String, hobby: String = "running", inDays: Double = 2.0, going: Int = 3, capacity: Int = 8) =
        PlanCandidate(id, hobby, now + (inDays * day).toLong(), capacity, going, hostName = "Ritu")

    private fun picks(vararg plans: PlanCandidate, hobbies: List<String> = listOf("bouldering", "pottery", "chess")) =
        PlanPicks.choose(plans.toList(), hobbies, now)

    // ------------------------------------------------------------ plans

    @Test
    fun knowing_someone_there_beats_a_shared_hobby_which_beats_a_similar_one() {
        val mine = setOf("bouldering", "pottery")
        fun score(p: PlanCandidate) = PlanPicks.score(p, mine, now)
        val hobby = plan("a", "bouldering")
        val similar = plan("b", "running") // also Active
        val other = plan("c", "museums")
        assertTrue(score(hobby) > score(similar) && score(similar) > score(other))
        assertTrue(score(similar.copy(met = 1)) > score(hobby), "someone you've met is there")
        // A crowd you know doesn't count for ever.
        assertEquals(score(hobby.copy(met = 2)), score(hobby.copy(met = 9)))
    }

    @Test
    fun picks_are_few_varied_and_never_full() {
        val chosen = picks(
            plan("climb1", "bouldering"), plan("climb2", "bouldering", inDays = 2.1), plan("climb3", "bouldering", inDays = 2.2),
            plan("clay", "pottery", inDays = 6.0), plan("full", "chess", going = 8), plan("museum", "museums", inDays = 9.0),
        )
        val picked = chosen.values.filter { it.pick }.map { it.id }
        assertEquals(setOf("climb1", "clay", "climb2"), picked.toSet(), "one of each hobby first, then the next best")
        assertFalse(chosen.getValue("full").pick)
        assertFalse(chosen.getValue("museum").pick, "nothing to do with them")
    }

    @Test
    fun a_short_list_isnt_split_up() {
        assertTrue(picks(plan("a", "bouldering"), plan("b", "pottery"), plan("c", "chess")).values.none { it.pick })
    }

    @Test
    fun reasons_are_true_specific_and_never_name_who_is_going() {
        val mine = setOf("running")
        assertEquals("Someone you've met is going", PlanPicks.why(plan("a").copy(met = 1), mine))
        assertEquals("One of your matches is going", PlanPicks.why(plan("a").copy(matched = 1), mine))
        assertEquals("One place left", PlanPicks.why(plan("a", going = 7), mine))
        assertEquals("One more makes it a group", PlanPicks.why(plan("a", going = 2), mine))
        assertEquals("Ritu's first plan", PlanPicks.why(plan("a").copy(hostFirst = true), mine))
        assertEquals("You're into running", PlanPicks.why(plan("a"), mine))
        assertNull(PlanPicks.why(plan("a", "museums"), mine), "nothing to say, so nothing is said")
        assertNull(PlanPicks.why(plan("a", going = 8).copy(met = 1), mine), "full")
    }

    // ------------------------------------------------------------ sparks

    @Test
    fun sparks_need_people_and_skip_hobbies_that_already_have_a_plan() {
        val locals = listOf(
            Sparks.Local("pottery", people = 6, interested = 0, mine = false),
            Sparks.Local("chess", people = 9, interested = 0, mine = false),
            Sparks.Local("bouldering", people = 2, interested = 0, mine = false),
            Sparks.Local("karaoke", people = 5, interested = 1, mine = false),
        )
        val out = Sparks.choose(locals, listOf("pottery", "chess", "bouldering"), covered = setOf("chess"))
        assertEquals(listOf("pottery"), out.map { it.hobby }, "chess has a plan, bouldering has too few people, karaoke isn't theirs")
        assertFalse(out.single().ready)
    }

    @Test
    fun a_spark_is_ready_at_three_and_yours_come_first() {
        val locals = listOf(
            Sparks.Local("pottery", 6, interested = 2, mine = false),
            Sparks.Local("chess", 9, interested = 3, mine = true),
            Sparks.Local("books", 12, interested = 1, mine = true),
            Sparks.Local("karaoke", 5, interested = 4, mine = false),
            Sparks.Local("yoga", 30, interested = 0, mine = false),
        )
        val out = Sparks.choose(locals, listOf("pottery", "chess", "books", "yoga"), emptySet())
        assertEquals(listOf("chess", "books", "karaoke"), out.map { it.hobby })
        assertTrue(out.first().ready && out.first().mine)
        assertFalse(out[1].ready)
    }

    // ------------------------------------------------------------ the deck

    private fun ranked(id: String, score: Double, lead: String?) = Ranked(
        Person(id, 27, Gender.WOMAN, LookingFor.RELATIONSHIP, null, "pune", 0.0, 0.0, listOfNotNull(lead), emptyList(), Filters(), now),
        score, 1.0, listOfNotNull(lead),
    )

    @Test
    fun the_deck_doesnt_deal_the_same_hobby_in_a_row() {
        val r = listOf(
            ranked("c1", 10.0, "bouldering"), ranked("c2", 9.8, "bouldering"), ranked("c3", 9.6, "bouldering"),
            ranked("p1", 9.0, "pottery"), ranked("b1", 8.9, "books"),
        )
        assertEquals(listOf("c1", "p1", "b1", "c2", "c3"), Discovery.deal(r, 5).map { it.person.id })
        assertEquals(r.map { it.person.id }.toSet(), Discovery.deal(r, 20).map { it.person.id }.toSet(), "nobody is lost")
        assertEquals(2, Discovery.deal(r, 2).size)
        assertTrue(Discovery.deal(emptyList(), 20).isEmpty())
    }

    @Test
    fun someone_who_liked_you_or_met_you_still_comes_first() {
        // +6 for a like is more than three repeats can cost.
        val r = listOf(ranked("l1", 16.0, "chess"), ranked("l2", 15.9, "chess"), ranked("l3", 15.8, "chess"), ranked("l4", 15.7, "chess"), ranked("x", 9.9, "books"))
        assertEquals("x", Discovery.deal(r, 5).last().person.id)
    }

    @Test
    fun every_fifth_card_is_someone_different() {
        val climbers = (1..12).map { ranked("c$it", 30.0 - it, "bouldering") }
        val potter = ranked("potter", 2.0, "pottery")
        assertEquals("potter", Discovery.deal(climbers + potter, 12)[Discovery.WILD_EVERY - 1].person.id)
    }

    private fun person(id: String, hobbies: List<String>, joinedDaysAgo: Int = 100, answers: List<Answer> = emptyList(), gender: Gender = Gender.WOMAN) = Person(
        id, 27, gender, LookingFor.RELATIONSHIP, null, "pune", 18.52, 73.85, hobbies, answers, Filters(), now - hour, joinedMillis = now - joinedDaysAgo * day,
    )

    private val me = person("me", listOf("pottery", "chess", "books", "running"), gender = Gender.MAN)

    @Test
    fun newcomers_get_a_hand_in_their_first_week() {
        val old = person("old", listOf("chess"), joinedDaysAgo = 8)
        val new = person("new", listOf("chess"), joinedDaysAgo = 6)
        val out = Discovery.rank(me, listOf(old, new), now)
        assertEquals("new", out.first().person.id)
        assertEquals(Discovery.NEWCOMER, out[0].score - out[1].score, 1e-9)
        assertEquals("New here this week", out[0].why)
        assertNull(out[1].why)
        // Not enough to pass someone they've met.
        assertEquals("old", Discovery.rank(me, listOf(old, new), now) { PairFacts(tie = if (it.id == "old") Tie.MET else Tie.NONE) }.first().person.id)
    }

    @Test
    fun cards_say_one_true_thing_about_the_two_of_you() {
        val crowd = (1..40).map { person("r$it", listOf("running", "gym")) }
        fun why(p: Person, pool: List<Person> = crowd) = Discovery.rank(me, pool + p, now).first { it.person.id == p.id }.why
        assertEquals("You're the only two here into pottery", why(person("a", listOf("running", "pottery"))))
        val three = crowd + person("b2", listOf("pottery")) + person("b3", listOf("pottery"))
        assertEquals("You're two of 4 people here into pottery", why(person("a", listOf("pottery")), three))
        // In a handful of people "rare" means nothing, so it isn't claimed.
        assertNull(why(person("a", listOf("pottery")), emptyList()))
        assertEquals("Wrote about chess, one of yours", why(person("a", listOf("running"), answers = listOf(Answer("host", "Sunday chess, then dosa")))))
        assertEquals("4 hobbies in common", why(person("a", me.hobbies), emptyList()))
        assertNull(why(person("a", listOf("running"))))
    }

    @Test
    fun shared_hobbies_come_rarest_first() {
        val crowd = (1..10).map { person("r$it", listOf("running")) }
        val r = Discovery.rank(me, crowd + person("a", listOf("running", "pottery")), now).first { it.person.id == "a" }
        assertEquals(listOf("pottery", "running"), r.shared)
        assertEquals("pottery", r.lead)
    }
}
