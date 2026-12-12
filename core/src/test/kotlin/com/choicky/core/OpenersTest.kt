package com.choicky.core

import com.choicky.core.social.Answer
import com.choicky.core.social.Gender
import com.choicky.core.social.Openers
import com.choicky.core.social.Prompts
import com.choicky.core.social.PublicProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OpenersTest {
    private fun them(shared: List<String> = emptyList(), answers: List<Answer> = emptyList(), metAt: String? = null) = PublicProfile(
        id = "u", name = "Riya", age = 28, city = "pune", gender = Gender.WOMAN, hobbies = shared,
        answers = answers, photos = emptyList(), sharedHobbies = shared, metAt = metAt,
    )

    @Test
    fun built_from_what_you_share_and_what_they_wrote() {
        val lines = Openers.suggest(them(shared = listOf("chess"), answers = listOf(Answer("host", "Chess at a cafe"))))
        assertEquals(3, lines.size)
        assertTrue(lines.any { "chess" in it.lowercase() })
        assertEquals("Your weekend plan sounds great. Can I come?", lines.last())
    }

    @Test
    fun a_plan_you_met_at_comes_first() {
        assertEquals("Good to meet you at Thursday bouldering! Up for the next one?", Openers.suggest(them(metAt = "Thursday bouldering")).first())
    }

    @Test
    fun every_prompt_has_a_line_and_nothing_is_empty() {
        Prompts.all.forEach { p ->
            val line = Openers.suggest(them(answers = listOf(Answer(p.id, "x")))).single()
            assertTrue(line.isNotBlank(), p.id)
        }
        assertEquals(emptyList(), Openers.suggest(them()), "nothing to go on: no made-up lines")
    }
}
