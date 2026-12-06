package com.choicky.app

import android.app.Application
import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.choicky.app.net.SocialController
import com.choicky.app.net.SocialPhase
import com.choicky.app.platform.AndroidSocialPrefs
import com.choicky.app.platform.NudgePrefs
import com.choicky.app.ui.theme.ChoickyFonts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

class ChoickyApp : Application() {
    /** Lives as long as the process. Network calls inside the controller move to the IO dispatcher. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * Created on first use by the UI, not in [onCreate]: the nudge alarm also
     * starts this process, and it shouldn't sign in to the server every 15 minutes.
     */
    val social: SocialController by lazy {
        SocialController(BuildConfig.SOCIAL_API_URL, AndroidSocialPrefs(this), scope).also { controller ->
            val nudge = NudgePrefs(this)
            // Keep the next plan on the phone so the nudge can name it without a network call.
            scope.launch {
                controller.state
                    .mapNotNull { s ->
                        when {
                            s.ready -> Wrapped(s.nextPlan?.let { it.title to it.startsAt })
                            s.phase == SocialPhase.SignedOut || s.phase == SocialPhase.Unavailable -> Wrapped(null)
                            else -> null
                        }
                    }
                    .distinctUntilChanged()
                    .collect { nudge.nextPlan = it.value }
            }
        }
    }

    private data class Wrapped(val value: Pair<String, String>?)

    companion object {
        /** Inter, Text cut for body sizes and Display cut for large titles and numerals. */
        val fonts = ChoickyFonts(
            text = FontFamily(
                Font(R.font.inter_regular, FontWeight.Normal),
                Font(R.font.inter_medium, FontWeight.Medium),
                Font(R.font.inter_semibold, FontWeight.SemiBold),
                Font(R.font.inter_bold, FontWeight.Bold),
            ),
            display = FontFamily(
                Font(R.font.inter_display_semibold, FontWeight.SemiBold),
                Font(R.font.inter_display_bold, FontWeight.Bold),
            ),
        )
    }
}

val Context.choicky: ChoickyApp get() = applicationContext as ChoickyApp
