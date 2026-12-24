package cn.mousebaoyan.mousepocket.ui

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.navigation3.ui.LocalNavAnimatedContentScope

val LocalSharing = staticCompositionLocalOf<SharedTransitionScope?> { null }

private val SPRING = BoundsTransform { _, _ -> spring(dampingRatio = 0.86f, stiffness = 480f, visibilityThreshold = Rect.VisibilityThreshold) }

/**
 * What is on two pages under one [key] flies from one to the other, and back with it
 * (docs/experience.md §14). [words] grow on the way rather than being set anew at each size.
 */
@Composable
fun Modifier.flies(key: String, words: Boolean = false): Modifier {
    // Side by side both stay where they are.
    val sharing = LocalSharing.current?.takeIf { !LocalWide.current } ?: return this
    return with(sharing) {
        val state = rememberSharedContentState(key)
        val page = LocalNavAnimatedContentScope.current
        if (words) sharedBounds(state, page, boundsTransform = SPRING, resizeMode = ResizeMode.scaleToBounds(ContentScale.Fit, Alignment.TopStart))
        else sharedElement(state, page, boundsTransform = SPRING)
    }
}
