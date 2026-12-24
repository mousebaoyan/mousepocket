package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope

/** Whether this page has another beside it. */
val LocalWide = staticCompositionLocalOf { false }

/** For what fills the whole window even when there is room for two. */
const val WHOLE = "whole"

/** The four, by the key their pages are given. */
val ROOTS: Map<Any, Tab> = Tab.entries.associateBy { it.name }

/** Tablets, unfolded phones, and phones on their side. */
@Composable
fun isWide(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 600.dp

/** One of the four pages on the left, and on the right what was opened from it (docs/experience.md §16). */
class SideBySide : SceneStrategy<NavKey> {
    override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey>? {
        val root = entries.last { it.contentKey in ROOTS }
        val top = entries.last().takeIf { it !== root }
        return if (top?.metadata?.get(WHOLE) == true) null else Two(root, top, entries.dropLast(1))
    }
}

private class Two(private val root: NavEntry<NavKey>, private val top: NavEntry<NavKey>?, override val previousEntries: List<NavEntry<NavKey>>) : Scene<NavKey> {
    /** The same while only what is on the right changes. */
    override val key = root.contentKey
    override val entries = listOfNotNull(root, top)

    override val content = @Composable {
        val navigator = LocalNavigator.current
        CompositionLocalProvider(LocalWide provides true) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                SideRail(ROOTS.getValue(root.contentKey))
                VerticalDivider(color = colors.line)
                Box(Modifier.weight(0.42f)) {
                    CompositionLocalProvider(LocalNavigator provides remember(navigator) { navigator.besideWhatItOpens() }) { root.Content() }
                }
                VerticalDivider(color = colors.line)
                Box(Modifier.weight(0.58f)) {
                    if (top != null) key(top.contentKey) { top.Content() } else Box(Modifier.fillMaxSize(), Alignment.Center) { Mouse() }
                }
            }
        }
    }

    override fun equals(other: Any?) = other is Two && other.root == root && other.top == top && other.previousEntries == previousEntries
    override fun hashCode() = key.hashCode()
}

@Composable
private fun SideRail(here: Tab) {
    Column(Modifier.fillMaxHeight().width(76.dp).systemBarsPadding().verticalScroll(rememberScrollState()).padding(vertical = 12.dp), Arrangement.spacedBy(6.dp)) {
        for (tab in Tab.entries) TabItem(tab, tab == here, Modifier.fillMaxWidth())
    }
}
