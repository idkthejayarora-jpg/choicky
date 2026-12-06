package com.choicky.core

import kotlinx.serialization.Serializable

/**
 * The six hobby categories. They group the hobby catalogue, colour avatars
 * and filter Plans. The name `Stat` and the wire value (`?stat=vitality`)
 * date from the app's first version and are kept so older clients keep working.
 */
@Serializable
enum class Stat(val label: String, val blurb: String) {
    FOCUS("Mind", "Games and deep work"),
    INTELLECT("Learning", "Books, talks and ideas"),
    VITALITY("Active", "Sport and movement"),
    SPIRIT("Calm", "Slow, quiet and outdoors"),
    CRAFT("Making", "Skills you build by hand"),
    BOND("Going out", "Shows, food and nights out"),
}
