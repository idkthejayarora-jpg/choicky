package com.choicky.server

import com.choicky.core.social.Cities
import com.choicky.core.social.Hobbies
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A plan as a shared link shows it: see [PlanStore.public] for what's left out and why. */
data class PublicPlan(
    val id: String,
    val hobby: String,
    val title: String,
    val startsAt: Instant,
    val city: String,
    val area: String,
    val capacity: Int,
    val going: Int,
    /** The host's first name only. */
    val host: String,
)

/**
 * The page behind a shared plan link (/p/{id}). It has to work as a WhatsApp preview (the Open
 * Graph tags) and for someone without the app: what the plan is, and how to get Choicky to join
 * it. "Open in Choicky" hands the plan to the app through its choicky://plan/{id} link. Kept out
 * of search engines: a plan is for the people it's shared with.
 */
object PlanPage {
    private val time = DateTimeFormatter.ofPattern("EEE d MMM · h:mm a", Locale.ENGLISH)

    fun html(p: PublicPlan, zone: ZoneId, origin: String): String {
        val hobby = Hobbies[p.hobby]?.name ?: p.hobby
        val city = Cities[p.city]?.name ?: p.city
        val `when` = time.format(p.startsAt.atZone(zone)).replace("AM", "am").replace("PM", "pm")
        val left = (p.capacity - p.going).coerceAtLeast(0)
        val spots = when (left) {
            0 -> "Full"
            1 -> "1 spot left"
            else -> "$left spots left"
        }
        val summary = "$hobby · $`when` · ${p.area}, $city · $spots"
        return page(
            title = p.title,
            description = "$summary · Hosted by ${p.host}",
            origin = origin,
            body = """
              <p class="eyebrow">${esc(hobby)}</p>
              <h1>${esc(p.title)}</h1>
              <dl>
                <div><dt>When</dt><dd>${esc(`when`)}</dd></div>
                <div><dt>Where</dt><dd>${esc(p.area)}, ${esc(city)}<small>The exact place is shown to people who join.</small></dd></div>
                <div><dt>Going</dt><dd>${p.going} of ${p.capacity} · ${esc(spots)}</dd></div>
                <div><dt>Host</dt><dd>${esc(p.host)}</dd></div>
              </dl>
              <a class="btn primary" href="choicky://plan/${esc(p.id)}">Open in Choicky</a>
              <a class="btn" href="/get.html">Get Choicky to join</a>
              <p class="fine">Choicky is for meeting people through the things you love doing. 18+.</p>
            """,
        )
    }

    fun missing(origin: String): String = page(
        title = "This plan isn't available",
        description = "It may have started, filled up or been cancelled. There are more on Choicky.",
        origin = origin,
        body = """
          <h1>This plan isn't available</h1>
          <p class="lede">It may have started or been cancelled. There are more plans on Choicky, every week.</p>
          <a class="btn primary" href="/get.html">Get Choicky</a>
        """,
    )

    private fun page(title: String, description: String, origin: String, body: String): String = """
        <!doctype html>
        <html lang="en">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1">
          <meta name="robots" content="noindex">
          <title>${esc(title)} · Choicky</title>
          <meta name="description" content="${esc(description)}">
          <meta property="og:type" content="website">
          <meta property="og:site_name" content="Choicky">
          <meta property="og:title" content="${esc(title)}">
          <meta property="og:description" content="${esc(description)}">
          <meta property="og:image" content="${esc(origin)}/video/choicky-film.jpg">
          <link rel="icon" href="/favicon.svg" type="image/svg+xml">
          <link rel="stylesheet" href="/site.css">
          <style>
            body { min-height: 100vh; display: grid; place-items: center; margin: 0; padding: 28px 18px; box-sizing: border-box; }
            main.plan { width: min(460px, 100%); padding: 30px 26px; border-radius: 30px; background: rgba(241,230,213,.06); border: 1px solid rgba(205,182,154,.22); }
            main.plan img.mark { width: 64px; height: auto; display: block; margin-bottom: 22px; }
            .eyebrow { margin: 0 0 6px; color: var(--sand); font-size: 14px; letter-spacing: .02em; }
            h1 { font-family: "Instrument Serif", Georgia, serif; font-weight: 400; font-size: clamp(34px, 8vw, 44px); line-height: 1.05; margin: 0 0 22px; color: var(--cream); }
            .lede { color: rgba(241,230,213,.7); margin: 0 0 24px; }
            dl { margin: 0 0 26px; display: grid; gap: 14px; }
            dl div { display: grid; grid-template-columns: 74px 1fr; gap: 12px; }
            dt { color: rgba(241,230,213,.5); font-size: 14px; }
            dd { margin: 0; color: var(--cream); }
            dd small { display: block; color: rgba(241,230,213,.5); font-size: 13px; margin-top: 2px; }
            .btn { display: block; text-align: center; padding: 15px 18px; border-radius: 999px; margin-top: 10px; text-decoration: none; color: var(--cream); border: 1px solid rgba(205,182,154,.35); font-weight: 600; }
            .btn.primary { background: linear-gradient(#e2cdb1, #cdb69a); color: #171615; border-color: transparent; }
            .fine { margin: 22px 0 0; color: rgba(241,230,213,.45); font-size: 13px; text-align: center; }
          </style>
        </head>
        <body>
          <main class="plan">
            <a href="/"><img class="mark" src="/mark.svg" alt="Choicky"></a>
            $body
          </main>
        </body>
        </html>
    """.trimIndent()

    /** Everything a person typed goes through here: titles, areas and names are theirs, not ours. */
    fun esc(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }
}
