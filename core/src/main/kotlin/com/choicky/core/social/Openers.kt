package com.choicky.core.social

/**
 * First lines for a new match, so a chat doesn't start with "hey": from a plan you were both at,
 * a hobby you share, or one of their answers. They fill the message box, to be edited, never
 * sent on their own.
 */
object Openers {
    fun suggest(other: PublicProfile): List<String> = buildList {
        other.metAt?.let { add("Good to meet you at $it! Up for the next one?") }
        other.sharedHobbies.firstNotNullOfOrNull { Hobbies[it] }?.let { h ->
            val name = h.name.lowercase()
            add("You're into $name too? How did you get started?")
            add("${name.replaceFirstChar { it.uppercase() }} this week? I'm in if you are.")
        }
        other.answers.firstOrNull()?.let { add(about(it)) }
    }.distinct().take(3)

    private fun about(a: Answer): String = when (a.prompt) {
        "host" -> "Your weekend plan sounds great. Can I come?"
        "swap" -> "I'd take that swap. What would you teach first?"
        "offline" -> "Your phone-free hour sounds perfect. Where is it?"
        "worst" -> "Bad at it and still love it is the best kind of hobby. How bad are we talking?"
        "made" -> "What you made sounds great. Was it your first go?"
        "spot" -> "I need to try that spot. When are you next going?"
        "hoping" -> "I liked what you're hoping for. What made you write it?"
        "win" -> "Nice win this week! What's next?"
        "learning" -> "How's the learning going so far?"
        "opinion" -> "I have thoughts on your hobby opinion. Defend it over chai?"
        "first_date" -> "That first date sounds good to me. When are you free?"
        "green_flag" -> "Good green flag. What's one of yours I should know about?"
        else -> Prompts[a.prompt]?.let { "I liked your answer to “${it.text}”. Tell me more?" } ?: "I liked your answers. Tell me more?"
    }
}
