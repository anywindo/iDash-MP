package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged

/** Tracks whether a text input or slider owns focus, so screen-wide shortcuts can step aside. */
class InputFocus {
    private var owner: Any? = null
    val active get() = owner != null
    internal fun update(who: Any, focused: Boolean) {
        if (focused) owner = who else if (owner === who) owner = null
    }
}

val LocalInputFocus = staticCompositionLocalOf<InputFocus?> { null }

/** Registers this input with the enclosing [LocalInputFocus], if any. */
@Composable
fun Modifier.trackInputFocus(): Modifier {
    val tracker = LocalInputFocus.current ?: return this
    val who = remember { Any() }
    DisposableEffect(tracker) { onDispose { tracker.update(who, false) } }
    return onFocusChanged { tracker.update(who, it.hasFocus) }
}
