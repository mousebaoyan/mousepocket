package cn.mousebaoyan.mousepocket

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.ui.PocketTheme
import cn.mousebaoyan.mousepocket.ui.Shell
import cn.mousebaoyan.mousepocket.update.RescueActivity
import kotlinx.coroutines.channels.Channel

/** The slowest phones take a few seconds until there is a page to put together. */
private const val JUST_NOW = 10_000L
private var begun = false

class MainActivity : Speaking() {
    /** What opened the app, or came while it was open, for the shell to go to. */
    private val arrivals = Channel<Intent>(Channel.UNLIMITED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Journal.falling) {
            startActivity(Intent(this, RescueActivity::class.java))
            return finish()
        }
        enableEdgeToEdge()
        if (savedInstanceState == null) arrivals.trySend(intent)
        pocket.context.warmed()
        setContent {
            val choices by pocket.choices.flow.collectAsStateWithLifecycle()
            val dark = choices.theme.isDark()
            LaunchedEffect(dark) {
                val clear = Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(bars, bars)
                // Where the phone has three buttons there, what scrolls past would make them hard to tell.
                window.isNavigationBarContrastEnforced = true
            }
            PocketTheme(dark) { Shell(arrivals) }
        }
        measureStart()
        pocket.start()
    }

    /** From the process being asked for to the first page, unless the process was there already, as the service keeps it. */
    private fun measureStart() {
        val began = if (Build.VERSION.SDK_INT >= 33) Process.getStartRequestedElapsedRealtime() else Process.getStartElapsedRealtime()
        if (begun || SystemClock.elapsedRealtime() - began > JUST_NOW) return
        begun = true
        window.decorView.doOnPreDraw { pocket.usage.took("start", SystemClock.elapsedRealtime() - began) }
    }

    override fun onResume() {
        super.onResume()
        pocket.looked()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        arrivals.trySend(intent)
    }
}
