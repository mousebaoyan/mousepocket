package cn.mousebaoyan.mousepocket.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.mousebaoyan.mousepocket.data.Kept
import cn.mousebaoyan.mousepocket.data.Key
import cn.mousebaoyan.mousepocket.pocket

/** What is kept under [key], at once when it is in memory, and whatever becomes of it. */
@Composable
fun <T> rememberKept(key: Key<T>): State<Kept<T>?> {
    val store = LocalContext.current.pocket.store
    val state = remember(key.name) { mutableStateOf(store.peek(key)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { store.watch(key).collect { state.value = it } } }
    return state
}
