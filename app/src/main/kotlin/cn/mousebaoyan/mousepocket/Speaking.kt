package cn.mousebaoyan.mousepocket

import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import java.util.Locale

/** The app only speaks Chinese; so should its calendars, and its characters take their Chinese shapes, on any phone. */
abstract class Speaking : ComponentActivity() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applyOverrideConfiguration(Configuration().apply { setLocale(Locale.SIMPLIFIED_CHINESE) })
    }
}
