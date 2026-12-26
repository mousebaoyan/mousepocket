package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowInsetsControllerCompat
import cn.mousebaoyan.mousepocket.core.ApiException
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What is said in passing (Pocket.say), for whatever is over the page to show as well: behind it nobody would see it. */
val LocalPassing = staticCompositionLocalOf<SnackbarHostState?> { null }

@Composable
fun Passing(modifier: Modifier) {
    val said = LocalPassing.current ?: return
    SnackbarHost(said, modifier) { Snackbar(it, containerColor = colors.ink, contentColor = colors.paper, actionColor = colors.apricot, shape = RoundedCornerShape(16.dp)) }
}

/**
 * What comes up from the foot of the screen. Everything on it can be reached on the smallest screen and with the largest letters:
 * [content] scrolls, and [foot], what is pressed at the end, stays in sight under it and above the keyboard. A [lazy] list scrolls by itself.
 * Without [onClose] it stays.
 */
@Composable
fun Sheet(onClose: (() -> Unit)?, title: String? = null, lazy: Boolean = false, foot: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val closes = onClose != null
    ModalBottomSheet(
        onClose ?: {}, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)) { closes || it != SheetValue.Hidden },
        containerColor = colors.paper, contentColor = colors.ink, properties = ModalBottomSheetProperties(shouldDismissOnBackPress = closes, shouldDismissOnClickOutside = closes),
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(bottom = 12.dp)) {
            title?.let { Words(it, Modifier.padding(horizontal = 22.dp).padding(bottom = 6.dp), Type.title) }
            Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().then(if (lazy) Modifier else Modifier.verticalScroll(rememberScrollState())), content = content)
                Passing(Modifier.align(Alignment.BottomCenter))
            }
            foot?.let { Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 12.dp), content = it) }
        }
    }
}

/** A box in the middle of the screen, for one thing: what it holds scrolls, and the [answers] to it stay in sight under it, the one to go on with last. */
@Composable
fun AskBox(onClose: () -> Unit, answers: @Composable () -> Unit, title: String? = null, content: (@Composable ColumnScope.() -> Unit)?) = AlertDialog(
    onClose, { FlowRow(horizontalArrangement = Arrangement.End) { answers() } }, containerColor = colors.paper,
    title = title?.let { { Words(it, style = Type.title) } },
    text = content?.let { { Column(Modifier.verticalScroll(rememberScrollState()), content = it) } },
)

/** One of the things a sheet offers. */
@Composable
fun SheetItem(text: String, onClick: () -> Unit, icon: ImageVector? = null, note: String? = null, on: Boolean = false, danger: Boolean = false, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 22.dp, vertical = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        val color = if (danger) colors.red else if (enabled) colors.ink else colors.soft
        icon?.let { Mark(it, 21.dp, color) }
        Column(Modifier.weight(1f)) {
            Words(text, color = color)
            note?.let { Words(it, style = Type.small, color = colors.soft) }
        }
        if (on) Mark(Icons.Check, 20.dp, colors.teal, "已选")
    }
}

/** One of several in a sheet, of which one holds. */
@Composable
fun SheetPick(text: String, on: Boolean, onClick: () -> Unit, note: String? = null) = Row(
    Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 22.dp, vertical = 8.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Tick(on)
    Column(Modifier.weight(1f)) {
        Words(text)
        note?.let { Words(it, style = Type.small, color = colors.soft) }
    }
}

/** What a form has on its way to a site. The form stays until it is taken, and says with [error] why it wasn't; closing it calls that off. */
@Stable
class Sending(private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun go(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                work()
            } catch (_: IOException) {
                error = "网络未连接"
            } catch (e: ApiException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun rememberSending(): Sending {
    val scope = rememberCoroutineScope()
    return remember { Sending(scope) }
}

/** Over the whole screen, with the phone's own bars still to be read on it. */
@Composable
fun Whole(onClose: () -> Unit, content: @Composable () -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val window = (LocalView.current.parent as DialogWindowProvider).window
    val light = !colors.dark
    SideEffect {
        val bars = WindowInsetsControllerCompat(window, window.decorView)
        bars.isAppearanceLightStatusBars = light
        bars.isAppearanceLightNavigationBars = light
    }
    Box {
        content()
        Passing(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = 64.dp))
    }
}

/** Asks before something that can't be taken back. [onClose] is what passing it by does. */
@Composable
fun Ask(title: String, yes: String, onYes: () -> Unit, onClose: () -> Unit, text: String? = null, danger: Boolean = false, no: String = "取消", onNo: () -> Unit = onClose) {
    AskBox(onClose, {
        Say(no, onNo, colors.soft)
        Say(yes, onYes, if (danger) colors.red else colors.teal)
    }, title, text?.let { { Words(it, style = Type.small, color = colors.soft) } })
}

/** What can be said to a box that asks, at its foot. */
@Composable
fun Say(text: String, onClick: () -> Unit, color: Color = colors.teal, enabled: Boolean = true) =
    Press(onClick, CircleShape, enabled = enabled, inside = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) { Words(text, style = Type.button, color = if (enabled) color else colors.soft) }
