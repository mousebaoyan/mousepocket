package cn.mousebaoyan.mousepocket.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import cn.mousebaoyan.mousepocket.pocket

/**
 * What takes an account: signed out, signing in comes up over the page, and goes on with what was
 * asked for once done (docs/experience.md §15).
 */
@Stable
class SignIn {
    /** The account's ID, as what one was shown isn't for the next. */
    var who by mutableStateOf<Int?>(null)
        private set
    val signedIn get() = who != null
    /** What waits for someone to sign in; null when nothing does. */
    var waiting by mutableStateOf<(() -> Unit)?>(null)
    /** Goes up as someone leaves this phone: pages start anew then, as what they hold was theirs. */
    var left by mutableIntStateOf(0)
        private set

    /** From the account: this one is signed in, or nobody any more. */
    fun know(who: Int?) {
        this.who = who
        if (who != null) waiting?.let { waiting = null; it() }
    }

    /** From the account: whoever was here isn't any more. */
    fun leave() {
        waiting = null
        left++
    }

    fun then(action: () -> Unit) {
        if (signedIn) action() else waiting = action
    }
}

@Composable
fun rememberSignIn(): SignIn = LocalContext.current.pocket.signIn
