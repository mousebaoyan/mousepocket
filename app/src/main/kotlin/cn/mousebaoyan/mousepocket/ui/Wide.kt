package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/** Whether this page has another beside it. */
val LocalWide = staticCompositionLocalOf { false }

/** For what fills the whole window even when there is room for two. */
const val WHOLE = "whole"

/** Tablets, unfolded phones, and phones on their side. */
@Composable
fun isWide(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 600.dp

/** The four, down the side of both pages. */
@Composable
fun SideRail(here: Tab) {
    Column(Modifier.fillMaxHeight().width(76.dp).systemBarsPadding().verticalScroll(rememberScrollState()).padding(vertical = 12.dp), Arrangement.spacedBy(6.dp)) {
        for (tab in Tab.entries) TabItem(tab, tab == here, Modifier.fillMaxWidth())
    }
}
