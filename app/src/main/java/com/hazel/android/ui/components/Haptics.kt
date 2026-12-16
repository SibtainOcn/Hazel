package com.hazel.android.ui.components

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import com.hazel.android.util.HapticSwitch

/**
 * The app's haptic moments, one effect per kind of action. Each plays only while Haptic feedback
 * is on in App settings, and through the view so the system's touch feedback setting applies.
 */
@Stable
class Haptics internal constructor(private val view: View) {
    fun longPress() = play(HapticFeedbackConstantsCompat.LONG_PRESS)
    fun toggle(on: Boolean) = play(if (on) HapticFeedbackConstantsCompat.TOGGLE_ON else HapticFeedbackConstantsCompat.TOGGLE_OFF)
    fun pick() = play(HapticFeedbackConstantsCompat.SEGMENT_TICK)
    fun confirm() = play(HapticFeedbackConstantsCompat.CONFIRM)
    fun reject() = play(HapticFeedbackConstantsCompat.REJECT)
    fun threshold() = play(HapticFeedbackConstantsCompat.GESTURE_THRESHOLD_ACTIVATE)

    /** [onChange] followed by the on or off tick, so turning haptics on is felt at once. */
    fun toggled(onChange: (Boolean) -> Unit): (Boolean) -> Unit = { on -> onChange(on); toggle(on) }

    private fun play(type: Int) {
        if (HapticSwitch.on) ViewCompat.performHapticFeedback(view, type)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

/**
 * Makes the haptics Compose plays by itself, such as a long press, follow the App settings switch.
 * Sheets and dialogs are windows of their own that start from the plain platform haptics again.
 */
@Composable
fun HapticGate(content: @Composable () -> Unit) {
    val platform = LocalHapticFeedback.current
    val gated = remember(platform) { platform as? GatedHapticFeedback ?: GatedHapticFeedback(platform) }
    CompositionLocalProvider(LocalHapticFeedback provides gated, content = content)
}

private class GatedHapticFeedback(private val platform: HapticFeedback) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (HapticSwitch.on) platform.performHapticFeedback(hapticFeedbackType)
    }
}
