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
              <h1>${esc(p.title)}</h1>
              <p class="lede">${esc(hobby)}, hosted by ${esc(p.host)}</p>
              <dl>
                <div><dt>When</dt><dd>${esc(`when`)}</dd></div>
                <div><dt>Where</dt><dd>${esc(p.area)}, ${esc(city)}<small>The exact place is shown to people who join.</small></dd></div>
                <div><dt>Going</dt><dd>${p.going} of ${p.capacity} · ${esc(spots)}</dd></div>
              </dl>
              <a class="btn" href="choicky://plan/${esc(p.id)}">Open in Choicky</a>
              <a class="btn quiet" href="/get.html">Get Choicky to join</a>
              <p class="small">Choicky is for finding people to do things with. 18 and over.</p>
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
          <a class="btn" href="/get.html">Get Choicky</a>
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
          <meta property="og:image" content="${esc(origin)}/img/og.jpg">
          <link rel="icon" href="/favicon.svg" type="image/svg+xml">
          <meta name="theme-color" content="#0f0f0e">
          <link rel="stylesheet" href="/site.css?v=5">
          <style>
            main.plan { width: min(480px, 100% - 40px); margin: 0 auto; padding: 24px 0 56px; }
            h1 { font-size: clamp(36px, 9vw, 48px); line-height: 1.03; margin: 52px 0 10px; }
            dl { margin: 28px 0; }
            dl div { display: grid; grid-template-columns: 74px 1fr; gap: 12px; padding: 14px 0; border-top: 1px solid var(--line); }
            dl div:last-child { border-bottom: 1px solid var(--line); }
            dt { color: var(--ink3); }
            dd { margin: 0; }
            dd small { display: block; color: var(--ink3); font-size: 15px; }
            .btn { width: 100%; margin-top: 10px; }
            .small { margin-top: 22px; }
          </style>
        </head>
        <body>
          <main class="plan">
            <a class="brand" href="/"><img src="/mark.svg" alt="" width="40" height="28">Choicky</a>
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
