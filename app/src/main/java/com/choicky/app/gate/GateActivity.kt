package com.choicky.app.gate

import dev.chrisbanes.haze.HazeState
import com.choicky.app.ui.components.LocalGlassBackdrop
import com.choicky.app.platform.HazeGlass
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.choicky.app.ChoickyApp
import com.choicky.app.choicky
import com.choicky.app.platform.AppCatalog
import com.choicky.app.ui.AppInfo
import com.choicky.app.ui.screens.GateScreen
import com.choicky.app.ui.theme.ChoickyTheme
import com.choicky.app.ui.theme.Palette
import com.choicky.core.Clock
import com.choicky.core.GameEngine
import com.choicky.core.Outcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen interception shown over a Hollow app. Lives in its own task
 * (see manifest) so finishing it returns the user to whatever was underneath.
 */
class GateActivity : ComponentActivity() {
    private var pkg by mutableStateOf("")
    private var app by mutableStateOf<AppInfo?>(null)
    private var opensBefore by mutableIntStateOf(0)
    private var appMinutes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Always dark UI: pin light status and navigation icons, whatever the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        handle(intent)
        val store = choicky.store
        setContent {
            val haze = remember { HazeGlass(HazeState()) }
            ChoickyTheme(fonts = ChoickyApp.fonts) {
                CompositionLocalProvider(LocalGlassBackdrop provides haze) {
                    val state by store.state.collectAsState()
                    val now by produceState(System.currentTimeMillis()) {
                        while (true) {
                            delay(1000)
                            value = System.currentTimeMillis()
                        }
                    }
                    BackHandler { resist() }
                    Box(Modifier.fillMaxSize().background(Palette.Base)) {
                        Box(Modifier.safeDrawingPadding()) {
                            GateScreen(
                                state = state,
                                clock = Clock(now),
                                app = app,
                                appMinutesToday = appMinutes,
                                opensBefore = opensBefore,
                                onResist = ::resist,
                                onMicroDone = ::micro,
                                onBuy = ::buy,
                                onOverride = ::breakSeal,
                                onAbandonFocus = ::abandonFocus,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        isShowing = true
    }

    override fun onPause() {
        isShowing = false
        super.onPause()
    }

    private fun handle(intent: Intent?) {
        val target = intent?.getStringExtra(EXTRA_PKG) ?: run {
            finish()
            return
        }
        pkg = target
        val ctx = choicky
        lifecycleScope.launch {
            ctx.store.commit(celebrateSmall = false) { s ->
                val (next, before) = GameEngine.gateEncounter(s, target)
                opensBefore = before
                Outcome(next)
            }
            withContext(Dispatchers.IO) {
                app = AppCatalog.app(ctx, target)
                val now = System.currentTimeMillis()
                val snap = runCatching { ctx.reader.snapshot(Clock(now).startOfDay(), now, setOf(target), ctx.excluded) }.getOrNull()
                appMinutes = ((snap?.perApp?.get(target) ?: 0L) / 60_000L).toInt()
            }
        }
    }

    private fun resist() {
        choicky.store.dispatch(celebrateSmall = false) { GameEngine.resist(it) }
        goHome()
    }

    private fun micro(id: String) {
        choicky.store.dispatch(celebrateSmall = false) { GameEngine.completeMicro(it, id) }
        goHome()
    }

    private fun buy(minutes: Int) {
        val target = pkg
        lifecycleScope.launch {
            val out = choicky.store.commit(celebrateSmall = false) { s ->
                GameEngine.buyAllowance(s, target, minutes, Clock.now()) ?: Outcome(s)
            }
            if (GameEngine.isAllowed(out.state, target, System.currentTimeMillis())) finish()
        }
    }

    private fun breakSeal() {
        val target = pkg
        lifecycleScope.launch {
            choicky.store.commit(celebrateSmall = false) { GameEngine.override(it, target, Clock.now()) }
            finish()
        }
    }

    private fun abandonFocus() {
        choicky.store.dispatch { GameEngine.finishFocus(it, Clock.now(), abandoned = true) }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        private const val EXTRA_PKG = "pkg"

        @Volatile
        var isShowing = false

        fun launch(context: Context, pkg: String) {
            context.startActivity(
                Intent(context, GateActivity::class.java)
                    .putExtra(EXTRA_PKG, pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        }
    }
}
