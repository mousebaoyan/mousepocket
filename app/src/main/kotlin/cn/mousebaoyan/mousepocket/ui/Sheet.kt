package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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

@Composable
fun Sheet(onClose: () -> Unit, title: String? = null, full: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberBottomSheetState(SheetValue.Hidden, if (full) setOf(SheetValue.Hidden, SheetValue.Expanded) else SheetValue.entries.toSet()), containerColor = colors.paper, contentColor = colors.ink) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            title?.let { Words(it, Modifier.padding(horizontal = 22.dp).padding(bottom = 6.dp), Type.title) }
            content()
        }
    }
}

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
    content()
}

/** Asks before something that can't be taken back. [onClose] is what passing it by does. */
@Composable
fun Ask(title: String, yes: String, onYes: () -> Unit, onClose: () -> Unit, text: String? = null, danger: Boolean = false, no: String = "取消", onNo: () -> Unit = onClose) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { Say(yes, onYes, if (danger) colors.red else colors.teal) },
        dismissButton = { Say(no, onNo, colors.soft) },
        title = { Words(title, style = Type.title) },
        text = text?.let { { Words(it, style = Type.small, color = colors.soft) } },
        containerColor = colors.paper,
    )
}

/** What can be said to a box that asks, at its foot. */
@Composable
fun Say(text: String, onClick: () -> Unit, color: Color = colors.teal, enabled: Boolean = true) =
    Press(onClick, CircleShape, enabled = enabled, inside = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) { Words(text, style = Type.button, color = if (enabled) color else colors.soft) }
