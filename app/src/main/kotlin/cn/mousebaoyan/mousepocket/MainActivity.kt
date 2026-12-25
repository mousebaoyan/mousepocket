package cn.mousebaoyan.mousepocket

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.ui.PocketTheme
import cn.mousebaoyan.mousepocket.ui.Shell
import kotlinx.coroutines.channels.Channel

class MainActivity : Speaking() {
    /** What opened the app, or came while it was open, for the shell to go to. */
    private val arrivals = Channel<Intent>(Channel.UNLIMITED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            PocketTheme(dark, choices.wallpaper) { Shell(arrivals) }
        }
        pocket.start()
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
