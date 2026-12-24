package cn.mousebaoyan.mousepocket

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.data.Theme
import cn.mousebaoyan.mousepocket.ui.PocketTheme
import cn.mousebaoyan.mousepocket.ui.Shell
import java.util.Locale
import kotlinx.coroutines.channels.Channel

class MainActivity : ComponentActivity() {
    /** What opened the app, or came while it was open, for the shell to go to. */
    private val arrivals = Channel<Intent>(Channel.UNLIMITED)

    /** The app only speaks Chinese; so should its calendars, and its characters take their Chinese shapes, on any phone. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applyOverrideConfiguration(Configuration().apply { setLocale(Locale.SIMPLIFIED_CHINESE) })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) arrivals.trySend(intent)
        pocket.context.warmed()
        setContent {
            val choices by pocket.choices.flow.collectAsStateWithLifecycle()
            val dark = when (choices.theme) {
                Theme.SYSTEM -> isSystemInDarkTheme()
                Theme.LIGHT -> false
                Theme.DARK -> true
            }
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
